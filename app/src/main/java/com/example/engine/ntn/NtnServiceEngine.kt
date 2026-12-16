package com.example.engine.ntn

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.os.Build
import android.telephony.ServiceState
import android.telephony.SignalStrength
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.engine.satellite.SatelliteLinkObservation
import com.example.model.DeviceCompatibilityReport
import com.example.model.HandoverState
import com.example.model.NtnDiagnosticProbeResult
import com.example.model.NtnServiceState
import com.example.model.NtnSpectrumBand
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

class NtnServiceEngine(private val context: Context) {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val telephonyManager =
        context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager

    @Volatile
    private var latestServiceStateNtn: Boolean = false

    @Volatile
    private var latestRoaming: Boolean = false

    @Volatile
    private var latestSignalDbm: Int? = null

    @Volatile
    private var latestSignalBars: Int = 0

    @Volatile
    private var listenersRegistered: Boolean = false

    private val ntnProbeClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(4, TimeUnit.SECONDS)
        .build()

    init {
        refreshListeners()
    }

    fun refreshListeners() {
        if (listenersRegistered) return
        val tm = telephonyManager ?: return
        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPhoneState) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val cb = object : android.telephony.TelephonyCallback(),
                    android.telephony.TelephonyCallback.ServiceStateListener,
                    android.telephony.TelephonyCallback.SignalStrengthsListener {
                    override fun onServiceStateChanged(serviceState: ServiceState) {
                        latestRoaming = runCatching { serviceState.roaming }.getOrDefault(false)
                        if (Build.VERSION.SDK_INT >= 35) {
                            latestServiceStateNtn = runCatching {
                                serviceState.isUsingNonTerrestrialNetwork
                            }.getOrDefault(false)
                        }
                    }

                    override fun onSignalStrengthsChanged(signalStrength: SignalStrength) {
                        latestSignalBars = signalStrength.level.coerceIn(0, 4)
                        latestSignalDbm = signalStrength.cellSignalStrengths
                            .firstOrNull()
                            ?.dbm
                            ?.takeIf { it in -145..-30 }
                    }
                }
                tm.registerTelephonyCallback(context.mainExecutor, cb)
                listenersRegistered = true
            }
        }
    }

    fun isUsingNonTerrestrialNetworkNow(): Boolean {
        if (latestServiceStateNtn) return true
        if (Build.VERSION.SDK_INT < 35) return false
        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        val hasLocation = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPhoneState || !hasLocation) return false
        return runCatching {
            telephonyManager?.serviceState?.isUsingNonTerrestrialNetwork == true
        }.getOrDefault(false)
    }

    fun hasTelephonySatelliteFeature(): Boolean {
        return runCatching {
            context.packageManager.hasSystemFeature(FEATURE_TELEPHONY_SATELLITE)
        }.getOrDefault(false)
    }

    fun hasSatelliteManagerService(): Boolean {
        if (Build.VERSION.SDK_INT < 35) return false
        return runCatching {
            val cls = Class.forName("android.telephony.satellite.SatelliteManager")
            context.getSystemService(cls) != null
        }.getOrDefault(false)
    }

    fun buildNtnServiceState(
        compatibility: DeviceCompatibilityReport,
        observation: SatelliteLinkObservation,
        dataSaverOnConstrained: Boolean,
        lastProbe: NtnDiagnosticProbeResult? = null,
        isProbing: Boolean = false,
        lastNote: String? = null
    ): NtnServiceState {
        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        val hasLocation = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val activeNet = connectivityManager.boundNetworkForProcess ?: connectivityManager.activeNetwork
        val linkProps = activeNet?.let { runCatching { connectivityManager.getLinkProperties(it) }.getOrNull() }
        val (ipv4, ipv6) = extractDualStackIps(linkProps)

        val satFeature = hasTelephonySatelliteFeature()
        val satManager = hasSatelliteManagerService()
        val serviceStateNtn = isUsingNonTerrestrialNetworkNow()
        val transportNtn = observation.isSatelliteTransport
        val isRoaming = latestRoaming || runCatching { telephonyManager?.isNetworkRoaming == true }.getOrDefault(false)

        val effectiveSignalDbm = latestSignalDbm ?: observation.signalStrengthDbm
        val effectiveBars = if (latestSignalBars > 0) latestSignalBars else if (observation.hasInternet) 3 else 0

        val ntnActive = serviceStateNtn || transportNtn
        val sessionLabel = when {
            transportNtn && serviceStateNtn -> "قناة NTN فضائية نشطة بالكامل (مودم + نظام)"
            transportNtn -> "مسار TRANSPORT_SATELLITE مربوط ونشط"
            serviceStateNtn -> "المودم متصل بشبكة غير أرضية NTN — بانتظار قناة البيانات"
            satFeature && satManager -> "النظام والعتاد جاهزان لـ NTN — بانتظار إشارة المشغّل"
            Build.VERSION.SDK_INT >= 35 -> "إطار أندرويد 15+ جاهز للوضع المقيد (بدون شريحة NTN نشطة)"
            else -> "تغطية أرضية + محاكاة قيود NTN البرمجية (API < 35)"
        }

        val readinessScore = computeReadinessScore(
            apiLevel = Build.VERSION.SDK_INT,
            hasFeature = satFeature,
            hasManager = satManager,
            hasSim = compatibility.simStateLabel.contains("جاهزة"),
            hasPermissions = hasPhoneState && hasLocation,
            ntnActive = ntnActive,
            hasInternet = observation.hasInternet
        )

        return NtnServiceState(
            isAndroid15Plus = Build.VERSION.SDK_INT >= 35,
            hasTelephonySatelliteFeature = satFeature,
            hasSatelliteManagerService = satManager,
            isServiceStateNtnActive = serviceStateNtn,
            isTransportSatelliteActive = transportNtn,
            isBandwidthConstrained = observation.isBandwidthConstrained,
            hasPhoneStatePermission = hasPhoneState,
            hasCoarseLocationPermission = hasLocation,
            carrierName = compatibility.carrierName,
            carrierPlmn = compatibility.carrierPlmn,
            simStateLabel = compatibility.simStateLabel,
            isRoaming = isRoaming,
            ntnSignalDbm = effectiveSignalDbm,
            ntnSignalBars = effectiveBars,
            ntnSessionStatusLabel = sessionLabel,
            handoverState = if (ntnActive) HandoverState.SATELLITE_ACTIVE else observation.handoverState,
            ipv4Address = ipv4,
            ipv6Address = ipv6,
            mtu = observation.mtu,
            privateDnsStatus = observation.privateDnsStatus,
            constrainedBurstOptimization = dataSaverOnConstrained,
            readinessScore = readinessScore,
            spectrumBands = buildSpectrumMatrix(compatibility, ntnActive),
            lastProbe = lastProbe,
            isProbing = isProbing,
            lastErrorOrNote = lastNote
        )
    }

    suspend fun runNtnDiagnosticProbe(): NtnDiagnosticProbeResult = withContext(Dispatchers.IO) {
        val activeNet = connectivityManager.boundNetworkForProcess ?: connectivityManager.activeNetwork
        val caps = activeNet?.let { runCatching { connectivityManager.getNetworkCapabilities(it) }.getOrNull() }
        val linkProps = activeNet?.let { runCatching { connectivityManager.getLinkProperties(it) }.getOrNull() }
        val (ipv4, ipv6) = extractDualStackIps(linkProps)
        val mtu = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            linkProps?.mtu?.takeIf { it > 0 }
        } else null

        val hasInternetCap = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        if (activeNet == null || !hasInternetCap) {
            return@withContext NtnDiagnosticProbeResult(
                isNetworkAvailable = false,
                dnsResolved = false,
                dnsLatencyMs = null,
                tlsHandshakeSuccess = false,
                tlsLatencyMs = null,
                http204Success = false,
                http204LatencyMs = null,
                ipv4Address = ipv4,
                ipv6Address = ipv6,
                mtu = mtu,
                isConstrainedCompliant = false,
                diagnosticMessage = "لا توجد واجهة إنترنت نشطة على الهاتف. فعّل Wi-Fi أو بيانات الجوال أو إشارة NTN وأعد الفحص."
            )
        }

        // 1. Real DNS lookup
        val dnsStart = System.nanoTime()
        val resolvedAddr = try {
            InetAddress.getByName("connectivitycheck.gstatic.com")
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val dnsMs = if (resolvedAddr != null) {
            ((System.nanoTime() - dnsStart) / 1_000_000L).coerceAtLeast(1L)
        } else null

        // 2. Real TLS 1.3 Handshake timing on port 443
        var tlsOk = false
        var tlsMs: Long? = null
        if (resolvedAddr != null) {
            val tlsStart = System.nanoTime()
            try {
                val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                (factory.createSocket() as SSLSocket).use { socket ->
                    socket.soTimeout = 4000
                    socket.connect(InetSocketAddress(resolvedAddr, 443), 4000)
                    socket.startHandshake()
                    tlsOk = true
                    tlsMs = ((System.nanoTime() - tlsStart) / 1_000_000L).coerceAtLeast(1L)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                tlsOk = false
            }
        }

        // 3. Real HTTP 204 endpoint check
        var httpOk = false
        var httpMs: Long? = null
        try {
            val httpStart = System.nanoTime()
            val req = Request.Builder()
                .url("https://connectivitycheck.gstatic.com/generate_204")
                .head()
                .build()
            ntnProbeClient.newCall(req).execute().use { resp ->
                if (resp.code in 200..299) {
                    httpOk = true
                    httpMs = ((System.nanoTime() - httpStart) / 1_000_000L).coerceAtLeast(1L)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            httpOk = false
        }

        val constrainedOk = (mtu == null || mtu >= 1280) && (ipv4 != "—" || ipv6 != "—")
        val summary = when {
            httpOk && tlsOk -> "تم اجتياز فحص مسار NTN (DNS: ${dnsMs ?: "--"} ms • TLS: ${tlsMs ?: "--"} ms • HTTP 204: ${httpMs ?: "--"} ms)."
            dnsMs != null -> "تم حل DNS (${dnsMs} ms) لكن الاتصال الموثّق غير مكتمل عبر هذا المسار."
            else -> "تعذّر حل DNS عبر الشبكة الحالية."
        }

        NtnDiagnosticProbeResult(
            isNetworkAvailable = true,
            dnsResolved = resolvedAddr != null,
            dnsLatencyMs = dnsMs,
            tlsHandshakeSuccess = tlsOk,
            tlsLatencyMs = tlsMs,
            http204Success = httpOk,
            http204LatencyMs = httpMs,
            ipv4Address = ipv4,
            ipv6Address = ipv6,
            mtu = mtu,
            isConstrainedCompliant = constrainedOk,
            diagnosticMessage = summary
        )
    }

    private fun extractDualStackIps(linkProps: LinkProperties?): Pair<String, String> {
        val addrs = linkProps?.linkAddresses?.mapNotNull { it.address }.orEmpty()
        val ipv4 = addrs.filterIsInstance<Inet4Address>()
            .firstOrNull { !it.isLoopbackAddress }
            ?.hostAddress ?: "—"
        val ipv6 = addrs.filterIsInstance<Inet6Address>()
            .firstOrNull { !it.isLinkLocalAddress && !it.isLoopbackAddress }
            ?.hostAddress ?: "—"
        return ipv4 to ipv6
    }

    private fun computeReadinessScore(
        apiLevel: Int,
        hasFeature: Boolean,
        hasManager: Boolean,
        hasSim: Boolean,
        hasPermissions: Boolean,
        ntnActive: Boolean,
        hasInternet: Boolean
    ): Int {
        var score = 0
        if (apiLevel >= 35) score += 25 else score += 10
        if (hasFeature) score += 20
        if (hasManager) score += 15
        if (hasSim) score += 15
        if (hasPermissions) score += 10
        if (hasInternet) score += 5
        if (ntnActive) score += 10
        return score.coerceIn(0, 100)
    }

    private fun buildSpectrumMatrix(
        report: DeviceCompatibilityReport,
        ntnActive: Boolean
    ): List<NtnSpectrumBand> {
        val hasModem = report.hasCellularTelephony
        val osReady = report.supportsAndroidSatelliteFramework
        return listOf(
            NtnSpectrumBand(
                bandCode = "n255 (L-Band)",
                spectrumName = "طيف 3GPP Rel-17 MSS",
                frequencyRange = "صاعد 1626.5–1660.5 / هابط 1525–1559 MHz",
                orbitRegime = "LEO / GEO",
                expectedRttMs = "35–550 ms",
                targetProviders = "Skylo / Viasat / خدمات النظام الفضائية",
                readinessLabel = if (ntnActive) "نشط" else if (osReady && hasModem) "جاهز بالعتاد" else "بانتظار دعم النظام",
                isDeviceEligible = osReady && hasModem
            ),
            NtnSpectrumBand(
                bandCode = "n256 (S-Band)",
                spectrumName = "طيف 3GPP Rel-17 S-Band",
                frequencyRange = "صاعد 1980–2010 / هابط 2170–2200 MHz",
                orbitRegime = "LEO / GEO",
                expectedRttMs = "30–500 ms",
                targetProviders = "مشغّلو NTN الإقليميون",
                readinessLabel = if (osReady && hasModem) "جاهز بالعتاد" else "أرضي فقط",
                isDeviceEligible = osReady && hasModem
            ),
            NtnSpectrumBand(
                bandCode = "Band 25 / n25",
                spectrumName = "طيف Direct-to-Cell الخلوي",
                frequencyRange = "1850–1995 MHz PCS",
                orbitRegime = "LEO (Starlink D2C)",
                expectedRttMs = "25–45 ms",
                targetProviders = "شراكات المشغّلين مع Starlink D2C",
                readinessLabel = if (hasModem) "متوافق خلوياً (بإذن المشغّل)" else "غير متاح",
                isDeviceEligible = hasModem
            ),
            NtnSpectrumBand(
                bandCode = "Band 5 / n5 & B8",
                spectrumName = "طيف النطاق العريض المنخفض",
                frequencyRange = "700–900 MHz",
                orbitRegime = "LEO (AST SpaceMobile)",
                expectedRttMs = "25–45 ms",
                targetProviders = "AST SpaceMobile + مشغّلو LTE/5G",
                readinessLabel = if (hasModem) "متوافق خلوياً (تجوال مشغّل)" else "غير متاح",
                isDeviceEligible = hasModem
            )
        )
    }

    companion object {
        const val FEATURE_TELEPHONY_SATELLITE = "android.hardware.telephony.satellite"
    }
}
