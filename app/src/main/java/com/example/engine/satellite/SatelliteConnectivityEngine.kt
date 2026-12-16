package com.example.engine.satellite

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.model.HandoverState
import com.example.model.NetworkRoutingMode
import com.example.model.SatelliteProviderId
import com.example.model.SatelliteProviderIntegration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class TransportBindResult(
    val success: Boolean,
    val boundToRequestedTransport: Boolean,
    val activeMode: NetworkRoutingMode,
    val message: String,
    val observation: SatelliteLinkObservation
)

data class SatelliteLinkObservation(
    val hasInternet: Boolean,
    val isValidated: Boolean,
    val isSatelliteTransport: Boolean,
    val isBandwidthConstrained: Boolean,
    val isMetered: Boolean,
    val downstreamKbps: Int,
    val upstreamKbps: Int,
    val handoverState: HandoverState,
    val signalStrengthDbm: Int? = null,
    val interfaceName: String = "—",
    val localIpAddress: String = "—",
    val dnsServers: List<String> = emptyList(),
    val privateDnsStatus: String = "قياسي",
    val mtu: Int? = null,
    val availableTransports: List<String> = emptyList(),
    val activeRouteMode: NetworkRoutingMode = NetworkRoutingMode.AUTO
)

class SatelliteConnectivityEngine(private val context: Context) {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    @Volatile
    private var activeBoundNetworkCallback: ConnectivityManager.NetworkCallback? = null

    @Volatile
    private var currentRoutingMode: NetworkRoutingMode = NetworkRoutingMode.AUTO

    fun getProviderIntegrations(
        carrierName: String,
        supportsAndroidSatelliteFramework: Boolean,
        hasLiveSatelliteTransport: Boolean
    ): List<SatelliteProviderIntegration> = listOf(
        SatelliteProviderIntegration(
            id = SatelliteProviderId.ANDROID_SATELLITE_OS,
            name = "إطار أندرويد للأقمار الصناعية (Android Satellite OS)",
            technology = "TRANSPORT_SATELLITE / PROPERTY_SATELLITE_DATA_OPTIMIZED",
            partnershipModel = "واجهة نظام أندرويد الرسمية (API 35+)",
            statusLabel = when {
                hasLiveSatelliteTransport -> "الاتصال الفضائي المباشر نشط الآن"
                supportsAndroidSatelliteFramework -> "إطار النظام جاهز (لا توجد إشارة قمر صناعي نشطة حالياً)"
                else -> "يتطلب نظام أندرويد 15 (API 35) أو أحدث"
            },
            requiresOfficialCredentials = false,
            isLiveConnected = hasLiveSatelliteTransport,
            integrationNotes = "مراقب الشبكات المقيدة ConnectivityManager يعمل فعلياً؛ والتطبيق معرّف في النظام لاستقبال بيانات القمر الصناعي."
        ),
        SatelliteProviderIntegration(
            id = SatelliteProviderId.AST_SPACEMOBILE,
            name = "AST SpaceMobile للاتصال المباشر بالهاتف",
            technology = "نطاقات 3GPP الخلوية من المدار المنخفض (LEO)",
            partnershipModel = "مشاركة طيف مشغّلي الاتصالات وشراكة Google",
            statusLabel = "المحول جاهز — يتطلب تفعيل تجوال المشغّل ($carrierName)",
            requiresOfficialCredentials = true,
            isLiveConnected = false,
            integrationNotes = "متوافق مع الهواتف القياسية 4G/5G عبر مشغّل الاتصالات الداعم للتجوال الفضائي."
        ),
        SatelliteProviderIntegration(
            id = SatelliteProviderId.STARLINK_D2C,
            name = "Starlink Direct-to-Cell",
            technology = "أبراج LTE / 5G مدارية في الفضاء",
            partnershipModel = "اتفاقية تجوال مع مشغّل الاتصالات المحلي",
            statusLabel = "المحول جاهز — يتطلب صلاحية الشريحة من المشغّل",
            requiresOfficialCredentials = true,
            isLiveConnected = false,
            integrationNotes = "يتطلب تفعيل خدمة Direct-to-Cell على شريحة SIM من المشغّل المزود."
        ),
        SatelliteProviderIntegration(
            id = SatelliteProviderId.CARRIER_3GPP_NTN,
            name = "بوابة الجيل الخامس الفضائية (3GPP Rel-17 / Rel-18 NTN)",
            technology = "5G NR-NTN / NB-IoT NTN",
            partnershipModel = "ربط شبكة المشغّل الأساسية مع السحابة",
            statusLabel = "في وضع الاستعداد — بانتظار شبكة PLMN NTN",
            requiresOfficialCredentials = true,
            isLiveConnected = false,
            integrationNotes = "واجهة ربط مسارات التسليم بين الأبراج الأرضية والأقمار الصناعية."
        )
    )

    fun observeConstrainedAndActiveNetworks(): Flow<SatelliteLinkObservation> = callbackFlow {
        val mainHandler = Handler(Looper.getMainLooper())
        val request = buildConstrainedAwareNetworkRequest()

        fun emitCurrentSnapshot(overrideNetwork: Network? = null, overrideCaps: NetworkCapabilities? = null) {
            val targetNet = overrideNetwork ?: connectivityManager.boundNetworkForProcess ?: connectivityManager.activeNetwork
            val caps = overrideCaps ?: targetNet?.let { runCatching { connectivityManager.getNetworkCapabilities(it) }.getOrNull() }
            val linkProps = targetNet?.let { runCatching { connectivityManager.getLinkProperties(it) }.getOrNull() }
            trySend(evaluateCapabilities(caps, linkProps))
        }

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                emitCurrentSnapshot()
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                emitCurrentSnapshot()
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                emitCurrentSnapshot()
            }

            override fun onLost(network: Network) {
                emitCurrentSnapshot()
            }
        }

        emitCurrentSnapshot()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                connectivityManager.registerNetworkCallback(request, callback, mainHandler)
            } else {
                connectivityManager.registerNetworkCallback(request, callback)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to register network callback", e)
        }

        awaitClose {
            runCatching { connectivityManager.unregisterNetworkCallback(callback) }
        }
    }

    suspend fun bindPreferredTransport(mode: NetworkRoutingMode): TransportBindResult = withContext(Dispatchers.Main) {
        releasePreviousBoundCallback()

        if (mode == NetworkRoutingMode.AUTO) {
            currentRoutingMode = NetworkRoutingMode.AUTO
            runCatching { connectivityManager.bindProcessToNetwork(null) }
            val active = connectivityManager.activeNetwork
            val obs = evaluateCapabilities(
                active?.let { runCatching { connectivityManager.getNetworkCapabilities(it) }.getOrNull() },
                active?.let { runCatching { connectivityManager.getLinkProperties(it) }.getOrNull() }
            )
            return@withContext TransportBindResult(
                success = obs.hasInternet,
                boundToRequestedTransport = true,
                activeMode = NetworkRoutingMode.AUTO,
                message = if (obs.hasInternet) {
                    "تم التحويل للوضع التلقائي وربط أفضل شبكة متاحة (${obs.interfaceName})"
                } else {
                    "الوضع التلقائي مفعّل — لا يوجد اتصال إنترنت نشط حالياً"
                },
                observation = obs
            )
        }

        if (mode == NetworkRoutingMode.SATELLITE_CONSTRAINED && Build.VERSION.SDK_INT < 35) {
            val active = connectivityManager.activeNetwork
            val obs = evaluateCapabilities(
                active?.let { runCatching { connectivityManager.getNetworkCapabilities(it) }.getOrNull() },
                active?.let { runCatching { connectivityManager.getLinkProperties(it) }.getOrNull() }
            )
            return@withContext TransportBindResult(
                success = false,
                boundToRequestedTransport = false,
                activeMode = currentRoutingMode,
                message = "طلب مسار القمر الصناعي المباشر يتطلب أندرويد 15 (API 35) فأعلى؛ الهاتف يعمل على النظام الحالي.",
                observation = obs
            )
        }

        val builder = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)

        when (mode) {
            NetworkRoutingMode.CELLULAR_PREFERRED ->
                builder.addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
            NetworkRoutingMode.WIFI_PREFERRED ->
                builder.addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            NetworkRoutingMode.SATELLITE_CONSTRAINED -> {
                if (Build.VERSION.SDK_INT >= 35) {
                    builder.addTransportType(NetworkCapabilities.TRANSPORT_SATELLITE)
                }
                if (Build.VERSION.SDK_INT >= 36) {
                    runCatching {
                        builder.removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_BANDWIDTH_CONSTRAINED)
                    }
                }
            }
            NetworkRoutingMode.AUTO -> Unit
        }

        val networkDeferred = CompletableDeferred<Network?>()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (!networkDeferred.isCompleted) networkDeferred.complete(network)
            }

            override fun onUnavailable() {
                if (!networkDeferred.isCompleted) networkDeferred.complete(null)
            }
        }

        try {
            connectivityManager.requestNetwork(builder.build(), cb)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w(TAG, "requestNetwork failed for $mode", e)
            val active = connectivityManager.activeNetwork
            val obs = evaluateCapabilities(
                active?.let { runCatching { connectivityManager.getNetworkCapabilities(it) }.getOrNull() },
                active?.let { runCatching { connectivityManager.getLinkProperties(it) }.getOrNull() }
            )
            return@withContext TransportBindResult(
                success = false,
                boundToRequestedTransport = false,
                activeMode = currentRoutingMode,
                message = "تعذّر طلب مسار ${mode.shortLabel}: ${e.localizedMessage ?: "الصلاحية أو الشبكة غير متاحة"}",
                observation = obs
            )
        }

        val timeoutMs = if (mode == NetworkRoutingMode.SATELLITE_CONSTRAINED) 2500L else 4000L
        val targetNetwork = withTimeoutOrNull(timeoutMs) { networkDeferred.await() }

        if (targetNetwork != null) {
            val boundOk = runCatching { connectivityManager.bindProcessToNetwork(targetNetwork) }.getOrDefault(false)
            if (boundOk) {
                activeBoundNetworkCallback = cb
                currentRoutingMode = mode
                val obs = evaluateCapabilities(
                    runCatching { connectivityManager.getNetworkCapabilities(targetNetwork) }.getOrNull(),
                    runCatching { connectivityManager.getLinkProperties(targetNetwork) }.getOrNull()
                )
                return@withContext TransportBindResult(
                    success = true,
                    boundToRequestedTransport = true,
                    activeMode = mode,
                    message = "تم ربط التطبيق فعلياً بمسار ${mode.shortLabel} (${obs.interfaceName})",
                    observation = obs
                )
            }
        }

        runCatching { connectivityManager.unregisterNetworkCallback(cb) }
        val active = connectivityManager.boundNetworkForProcess ?: connectivityManager.activeNetwork
        val obs = evaluateCapabilities(
            active?.let { runCatching { connectivityManager.getNetworkCapabilities(it) }.getOrNull() },
            active?.let { runCatching { connectivityManager.getLinkProperties(it) }.getOrNull() }
        )
        val failReason = when (mode) {
            NetworkRoutingMode.SATELLITE_CONSTRAINED ->
                "لا توجد إشارة قمر صناعي NTN مفعّلة من المشغّل والمودم حالياً — تم الإبقاء على الشبكة المتاحة."
            NetworkRoutingMode.CELLULAR_PREFERRED ->
                "بيانات الجوال غير مفعّلة أو خارج التغطية حالياً — تم الإبقاء على المسار الحالي."
            NetworkRoutingMode.WIFI_PREFERRED ->
                "شبكة Wi-Fi غير متصلة بالإنترنت حالياً — تم الإبقاء على المسار الحالي."
            NetworkRoutingMode.AUTO -> ""
        }
        TransportBindResult(
            success = false,
            boundToRequestedTransport = false,
            activeMode = currentRoutingMode,
            message = failReason,
            observation = obs
        )
    }

    private fun releasePreviousBoundCallback() {
        val prev = activeBoundNetworkCallback
        activeBoundNetworkCallback = null
        if (prev != null) {
            runCatching { connectivityManager.unregisterNetworkCallback(prev) }
        }
    }

    private fun buildConstrainedAwareNetworkRequest(): NetworkRequest {
        val builder = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (Build.VERSION.SDK_INT >= 36) {
            runCatching {
                builder.removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_BANDWIDTH_CONSTRAINED)
            }
        }
        return builder.build()
    }

    fun evaluateCapabilities(
        caps: NetworkCapabilities?,
        linkProps: LinkProperties? = null
    ): SatelliteLinkObservation {
        val transports = scanAvailableTransports()

        if (caps == null) {
            return SatelliteLinkObservation(
                hasInternet = false,
                isValidated = false,
                isSatelliteTransport = false,
                isBandwidthConstrained = false,
                isMetered = false,
                downstreamKbps = 0,
                upstreamKbps = 0,
                handoverState = HandoverState.IDLE,
                availableTransports = transports,
                activeRouteMode = currentRoutingMode
            )
        }

        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val isMetered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)

        val isSatellite = if (Build.VERSION.SDK_INT >= 35) {
            runCatching { caps.hasTransport(NetworkCapabilities.TRANSPORT_SATELLITE) }.getOrDefault(false)
        } else {
            false
        }

        val isBandwidthConstrained = isSatellite || if (Build.VERSION.SDK_INT >= 36) {
            runCatching {
                !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_BANDWIDTH_CONSTRAINED)
            }.getOrDefault(false)
        } else {
            false
        }

        val handoverState = when {
            isSatellite -> HandoverState.SATELLITE_ACTIVE
            hasInternet -> HandoverState.TERRESTRIAL_ACTIVE
            else -> HandoverState.HANDOVER_READY_AWAITING_CARRIER
        }

        val rawSignal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val s = runCatching { caps.signalStrength }.getOrDefault(NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED)
            if (s != NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED && s in -140..-1) s else null
        } else {
            null
        }

        val iface = linkProps?.interfaceName ?: "—"
        val dnsList = linkProps?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty()
        val localIp = linkProps?.linkAddresses
            ?.mapNotNull { it.address?.hostAddress }
            ?.firstOrNull { !it.startsWith("fe80") }
            ?: "—"
        val privateDns = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            when {
                linkProps?.isPrivateDnsActive == true ->
                    linkProps.privateDnsServerName?.takeIf { it.isNotBlank() }?.let { "DoT: $it" } ?: "DNS خاص مفعّل"
                else -> "قياسي (ISP/Router)"
            }
        } else {
            "قياسي"
        }
        val mtuValue = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            linkProps?.mtu?.takeIf { it > 0 }
        } else {
            null
        }

        return SatelliteLinkObservation(
            hasInternet = hasInternet,
            isValidated = isValidated,
            isSatelliteTransport = isSatellite,
            isBandwidthConstrained = isBandwidthConstrained,
            isMetered = isMetered,
            downstreamKbps = caps.linkDownstreamBandwidthKbps,
            upstreamKbps = caps.linkUpstreamBandwidthKbps,
            handoverState = handoverState,
            signalStrengthDbm = rawSignal,
            interfaceName = iface,
            localIpAddress = localIp,
            dnsServers = dnsList,
            privateDnsStatus = privateDns,
            mtu = mtuValue,
            availableTransports = transports,
            activeRouteMode = currentRoutingMode
        )
    }

    @Suppress("DEPRECATION")
    private fun scanAvailableTransports(): List<String> {
        return runCatching {
            val found = linkedSetOf<String>()
            val nets = connectivityManager.allNetworks
            for (net in nets) {
                val c = connectivityManager.getNetworkCapabilities(net) ?: continue
                if (!c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue
                if (Build.VERSION.SDK_INT >= 35 && runCatching { c.hasTransport(NetworkCapabilities.TRANSPORT_SATELLITE) }.getOrDefault(false)) {
                    found.add("قمر صناعي NTN")
                }
                if (c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                    found.add("خلوي (5G/4G)")
                }
                if (c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    found.add("Wi-Fi")
                }
                if (c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
                    found.add("إيثرنت")
                }
            }
            found.toList()
        }.getOrDefault(emptyList())
    }

    private companion object {
        const val TAG = "SatelliteEngine"
    }
}
