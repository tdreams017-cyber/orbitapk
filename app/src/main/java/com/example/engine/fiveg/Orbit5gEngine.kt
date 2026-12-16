package com.example.engine.fiveg

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.Build
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.engine.satellite.SatelliteLinkObservation
import com.example.model.ConnectionSource
import com.example.model.HandoverState
import com.example.model.LiveTelemetry
import com.example.model.NetworkType
import com.example.model.SpeedTestResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

class Orbit5gEngine(private val context: Context) {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val telephonyManager =
        context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager

    @Volatile
    private var latestOverrideNetworkType: Int = TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NONE

    @Volatile
    private var latestSignalBars: Int = -1

    @Volatile
    private var latestSignalDbm: Int? = null

    @Volatile
    private var latestServiceStateNtn: Boolean = false

    @Volatile
    private var telephonyCallbackRegistered: Boolean = false

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    init {
        refreshTelephonyListeners()
    }

    fun refreshTelephonyListeners() {
        if (telephonyCallbackRegistered) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && telephonyManager != null) {
            val hasPhoneState = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_PHONE_STATE
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPhoneState) {
                runCatching {
                    val cb = object : android.telephony.TelephonyCallback(),
                        android.telephony.TelephonyCallback.DisplayInfoListener,
                        android.telephony.TelephonyCallback.SignalStrengthsListener,
                        android.telephony.TelephonyCallback.ServiceStateListener {
                        override fun onDisplayInfoChanged(displayInfo: TelephonyDisplayInfo) {
                            latestOverrideNetworkType = displayInfo.overrideNetworkType
                        }

                        override fun onSignalStrengthsChanged(signalStrength: android.telephony.SignalStrength) {
                            latestSignalBars = signalStrength.level.coerceIn(0, 4)
                            latestSignalDbm = signalStrength.cellSignalStrengths
                                .firstOrNull()
                                ?.dbm
                                ?.takeIf { it in -145..-30 }
                        }

                        override fun onServiceStateChanged(serviceState: android.telephony.ServiceState) {
                            if (Build.VERSION.SDK_INT >= 35) {
                                latestServiceStateNtn = runCatching {
                                    serviceState.isUsingNonTerrestrialNetwork
                                }.getOrDefault(false)
                            }
                        }
                    }
                    telephonyManager?.registerTelephonyCallback(context.mainExecutor, cb)
                    telephonyCallbackRegistered = true
                }
            }
        }
    }

    fun readCurrentTelemetry(
        satelliteObs: SatelliteLinkObservation,
        measuredDownloadMbps: Double? = null,
        measuredUploadMbps: Double? = null,
        measuredLatencyMs: Long? = null,
        measuredDnsLatencyMs: Long? = null,
        measuredJitterMs: Long? = null,
        measuredPacketLoss: Double = 0.0
    ): LiveTelemetry {
        val activeNet = connectivityManager.boundNetworkForProcess ?: connectivityManager.activeNetwork
        val caps = activeNet?.let { runCatching { connectivityManager.getNetworkCapabilities(it) }.getOrNull() }

        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        val carrierName = runCatching {
            telephonyManager?.networkOperatorName?.takeIf { it.isNotBlank() }
                ?: telephonyManager?.simOperatorName?.takeIf { it.isNotBlank() }
                ?: "غير متاح"
        }.getOrDefault("غير متاح")

        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val isCellular = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val isEthernet = caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        val isSatellite = satelliteObs.isSatelliteTransport || latestServiceStateNtn

        val (networkType, source, is5gVerified) = when {
            isSatellite -> Triple(
                NetworkType.SATELLITE_NTN,
                ConnectionSource.DIRECT_TO_DEVICE_SATELLITE,
                false
            )
            isCellular -> detectVerifiedCellularGeneration(hasPhoneState)
            isWifi -> Triple(NetworkType.WIFI, ConnectionSource.WIFI_BACKHAUL, false)
            isEthernet -> Triple(NetworkType.ETHERNET, ConnectionSource.ETHERNET_BACKHAUL, false)
            else -> Triple(NetworkType.OFFLINE, ConnectionSource.DISCONNECTED, false)
        }

        val signalStrengthObj = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { telephonyManager?.signalStrength }.getOrNull()
        } else {
            null
        }
        val realCellDbm = latestSignalDbm ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                signalStrengthObj?.cellSignalStrengths
                    ?.firstOrNull()
                    ?.dbm
                    ?.takeIf { it in -145..-30 }
            }.getOrNull()
        } else {
            null
        }

        val bars = when {
            isWifi && satelliteObs.signalStrengthDbm != null -> dbmToBars(satelliteObs.signalStrengthDbm)
            isCellular || isSatellite -> when {
                latestSignalBars >= 0 -> latestSignalBars
                signalStrengthObj != null -> signalStrengthObj.level
                satelliteObs.hasInternet -> 3
                else -> 0
            }
            caps != null && satelliteObs.hasInternet -> 4
            else -> 0
        }

        val effectiveDbm = when {
            isWifi -> satelliteObs.signalStrengthDbm
            isCellular || isSatellite -> realCellDbm ?: satelliteObs.signalStrengthDbm
            else -> null
        }

        val dlMbps = measuredDownloadMbps
            ?: if (satelliteObs.downstreamKbps > 0) (satelliteObs.downstreamKbps / 1000.0) else 0.0
        val ulMbps = measuredUploadMbps
            ?: if (satelliteObs.upstreamKbps > 0) (satelliteObs.upstreamKbps / 1000.0) else 0.0

        val totalBytes = runCatching {
            val rx = TrafficStats.getUidRxBytes(android.os.Process.myUid()).coerceAtLeast(0L)
            val tx = TrafficStats.getUidTxBytes(android.os.Process.myUid()).coerceAtLeast(0L)
            rx + tx
        }.getOrDefault(0L)

        val qualityLabel = when {
            !satelliteObs.hasInternet && !isSatellite -> "لا يوجد اتصال"
            bars >= 4 -> "ممتاز"
            bars == 3 -> "جيد"
            bars == 2 -> "متوسط"
            else -> "ضعيف"
        }

        val radioDetail = buildString {
            append(networkType.displayName)
            if (satelliteObs.interfaceName != "—") append(" • ${satelliteObs.interfaceName}")
            if (satelliteObs.isBandwidthConstrained || isSatellite) append(" • نطاق NTN مقيد")
            if (satelliteObs.isValidated) append(" • إنترنت موثّق")
            else if (satelliteObs.hasInternet) append(" • بانتظار التحقق")
        }

        return LiveTelemetry(
            isConnected = satelliteObs.hasInternet,
            isValidatedInternet = satelliteObs.isValidated,
            isBandwidthConstrained = satelliteObs.isBandwidthConstrained || isSatellite,
            isMetered = satelliteObs.isMetered,
            networkType = networkType,
            connectionSource = source,
            signalDbm = effectiveDbm,
            signalQualityLabel = qualityLabel,
            signalLevelBars = bars,
            latencyMs = measuredLatencyMs,
            dnsLatencyMs = measuredDnsLatencyMs,
            jitterMs = measuredJitterMs,
            packetLossPercent = measuredPacketLoss,
            downloadMbps = (dlMbps * 100.0).roundToInt() / 100.0,
            uploadMbps = (ulMbps * 100.0).roundToInt() / 100.0,
            dataUsedBytes = totalBytes,
            carrierName = if (isWifi) "Wi-Fi ($carrierName)" else carrierName,
            interfaceName = satelliteObs.interfaceName,
            localIpAddress = satelliteObs.localIpAddress,
            dnsServers = satelliteObs.dnsServers,
            privateDnsStatus = satelliteObs.privateDnsStatus,
            mtu = satelliteObs.mtu,
            availableTransports = satelliteObs.availableTransports,
            activeRouteMode = satelliteObs.activeRouteMode,
            is5gVerified = is5gVerified,
            isSatelliteActive = isSatellite,
            handoverState = if (isSatellite) HandoverState.SATELLITE_ACTIVE else satelliteObs.handoverState,
            activeRadioDetail = radioDetail,
            timestampEpochMs = System.currentTimeMillis()
        )
    }

    private fun dbmToBars(dbm: Int): Int = when {
        dbm >= -60 -> 4
        dbm >= -72 -> 3
        dbm >= -85 -> 2
        else -> 1
    }

    private fun detectVerifiedCellularGeneration(hasPhoneState: Boolean): Triple<NetworkType, ConnectionSource, Boolean> {
        if (!hasPhoneState || telephonyManager == null) {
            return Triple(NetworkType.FOUR_G_LTE, ConnectionSource.TERRESTRIAL_4G, false)
        }
        val dataType = runCatching { telephonyManager?.dataNetworkType ?: TelephonyManager.NETWORK_TYPE_UNKNOWN }
            .getOrDefault(TelephonyManager.NETWORK_TYPE_UNKNOWN)
        return when {
            latestOverrideNetworkType == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED ->
                Triple(NetworkType.FIVE_G_ADVANCED, ConnectionSource.TERRESTRIAL_5G, true)
            latestOverrideNetworkType == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA ->
                Triple(NetworkType.FIVE_G_NR_NSA, ConnectionSource.TERRESTRIAL_5G, true)
            dataType == TelephonyManager.NETWORK_TYPE_NR ->
                Triple(NetworkType.FIVE_G_NR_SA, ConnectionSource.TERRESTRIAL_5G, true)
            dataType == TelephonyManager.NETWORK_TYPE_LTE ->
                Triple(NetworkType.FOUR_G_LTE, ConnectionSource.TERRESTRIAL_4G, false)
            else ->
                Triple(NetworkType.FOUR_G_LTE, ConnectionSource.TERRESTRIAL_4G, false)
        }
    }

    suspend fun verifyRealInternetReachability(): Triple<Boolean, Long?, Long?> = withContext(Dispatchers.IO) {
        val activeNet = connectivityManager.boundNetworkForProcess ?: connectivityManager.activeNetwork
        val caps = activeNet?.let { runCatching { connectivityManager.getNetworkCapabilities(it) }.getOrNull() }
        if (activeNet == null || caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) != true) {
            return@withContext Triple(false, null, null)
        }
        val dnsMs = measureDnsLookupMs("connectivitycheck.gstatic.com")
        val start = System.nanoTime()
        return@withContext try {
            val req = Request.Builder()
                .url("https://connectivitycheck.gstatic.com/generate_204")
                .head()
                .build()
            probeClient.newCall(req).execute().use { resp ->
                val elapsedMs = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
                val ok = resp.code in 200..299
                Triple(ok, elapsedMs, dnsMs)
            }
        } catch (_: Exception) {
            Triple(false, null, dnsMs)
        }
    }

    private fun measureDnsLookupMs(host: String): Long? {
        return try {
            val start = System.nanoTime()
            InetAddress.getAllByName(host)
            ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun runRealSpeedAndLatencyTest(dataSaverOnConstrained: Boolean = true): SpeedTestResult = withContext(Dispatchers.IO) {
        val activeNet = connectivityManager.boundNetworkForProcess ?: connectivityManager.activeNetwork
        val caps = activeNet?.let { runCatching { connectivityManager.getNetworkCapabilities(it) }.getOrNull() }
        if (activeNet == null || caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) != true) {
            return@withContext SpeedTestResult(
                downloadMbps = 0.0,
                uploadMbps = 0.0,
                latencyMs = 0L,
                dnsLatencyMs = 0L,
                jitterMs = 0L,
                packetLossPercent = 100.0,
                networkTypeLabel = NetworkType.OFFLINE.displayName,
                probeEndpoint = "لا يوجد اتصال بالإنترنت"
            )
        }

        val isSat = (Build.VERSION.SDK_INT >= 35 &&
            runCatching { caps.hasTransport(NetworkCapabilities.TRANSPORT_SATELLITE) }.getOrDefault(false)) ||
            latestServiceStateNtn
        val constrained = isSat || (Build.VERSION.SDK_INT >= 36 &&
            runCatching { !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_BANDWIDTH_CONSTRAINED) }.getOrDefault(false))

        val dnsMs = measureDnsLookupMs("connectivitycheck.gstatic.com") ?: 0L
        val samples = mutableListOf<Long>()
        var failures = 0
        val probeCount = if (constrained && dataSaverOnConstrained) 2 else 4
        val endpoint = "https://connectivitycheck.gstatic.com/generate_204"

        repeat(probeCount) {
            val start = System.nanoTime()
            val ok = try {
                val req = Request.Builder().url(endpoint).get().build()
                probeClient.newCall(req).execute().use { it.code in 200..299 }
            } catch (_: Exception) {
                false
            }
            val elapsedMs = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
            if (ok) samples.add(elapsedMs) else failures++
        }

        val avgLatency = if (samples.isNotEmpty()) samples.average().roundToInt().toLong() else 0L
        val jitter = if (samples.size >= 2) {
            samples.zipWithNext { a, b -> abs(a - b) }.average().roundToInt().toLong()
        } else {
            0L
        }
        val packetLoss = (failures.toDouble() / probeCount.toDouble()) * 100.0

        val dlBytes = if ((constrained || isSat) && dataSaverOnConstrained) 65_536 else 1_048_576
        val (dlMbps, probeUsed) = measureHttpsDownloadMbps(dlBytes)

        val ulBytes = if ((constrained || isSat) && dataSaverOnConstrained) 32_768 else 262_144
        val measuredUl = measureHttpsUploadMbps(ulBytes)
        val ulMbps = measuredUl ?: ((caps.linkUpstreamBandwidthKbps / 1000.0).coerceAtLeast(0.0))

        val obs = SatelliteLinkObservation(
            hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
            isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            isSatelliteTransport = isSat,
            isBandwidthConstrained = constrained,
            isMetered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
            downstreamKbps = caps.linkDownstreamBandwidthKbps,
            upstreamKbps = caps.linkUpstreamBandwidthKbps,
            handoverState = if (isSat) HandoverState.SATELLITE_ACTIVE else HandoverState.TERRESTRIAL_ACTIVE
        )
        val telemetry = readCurrentTelemetry(obs)

        SpeedTestResult(
            downloadMbps = (dlMbps * 100.0).roundToInt() / 100.0,
            uploadMbps = (ulMbps * 100.0).roundToInt() / 100.0,
            latencyMs = avgLatency,
            dnsLatencyMs = dnsMs,
            jitterMs = jitter,
            packetLossPercent = (packetLoss * 10.0).roundToInt() / 10.0,
            networkTypeLabel = telemetry.networkType.displayName,
            probeEndpoint = probeUsed
        )
    }

    private fun measureHttpsDownloadMbps(targetBytes: Int): Pair<Double, String> {
        val candidates = listOf(
            "https://speed.cloudflare.com/__down?bytes=$targetBytes" to "speed.cloudflare.com",
            "https://www.google.com/images/branding/googlelogo/2x/googlelogo_color_272x92dp.png" to "google.com (احتياطي)"
        )
        for ((url, label) in candidates) {
            try {
                val req = Request.Builder().url(url).get().build()
                val startNs = System.nanoTime()
                var totalBytes = 0L
                probeClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val body = resp.body ?: return@use
                    val buf = ByteArray(16384)
                    body.byteStream().use { stream ->
                        while (true) {
                            val read = stream.read(buf)
                            if (read == -1) break
                            totalBytes += read
                        }
                    }
                }
                if (totalBytes > 0L) {
                    val elapsedSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.005)
                    val mbps = ((totalBytes * 8.0) / elapsedSec) / 1_000_000.0
                    return mbps to label
                }
            } catch (_: Exception) {
                // Try fallback
            }
        }
        val caps = connectivityManager.activeNetwork?.let { connectivityManager.getNetworkCapabilities(it) }
        return ((caps?.linkDownstreamBandwidthKbps ?: 0) / 1000.0) to "تقدير النظام"
    }

    private fun measureHttpsUploadMbps(payloadBytes: Int): Double? {
        return try {
            val data = ByteArray(payloadBytes) { 0x4F }
            val body = data.toRequestBody("application/octet-stream".toMediaType())
            val req = Request.Builder()
                .url("https://speed.cloudflare.com/__up")
                .post(body)
                .build()
            val startNs = System.nanoTime()
            probeClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val elapsedSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.005)
                ((payloadBytes * 8.0) / elapsedSec) / 1_000_000.0
            }
        } catch (_: Exception) {
            null
        }
    }
}
