package com.example.engine.satellite

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.model.ConnectionSource
import com.example.model.HandoverState
import com.example.model.LiveTelemetry
import com.example.model.NetworkType
import com.example.model.SatelliteProviderId
import com.example.model.SatelliteProviderIntegration
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class SatelliteConnectivityEngine(private val context: Context) {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    fun getProviderIntegrations(
        carrierName: String,
        supportsAndroidSatelliteFramework: Boolean,
        hasLiveSatelliteTransport: Boolean
    ): List<SatelliteProviderIntegration> = listOf(
        SatelliteProviderIntegration(
            id = SatelliteProviderId.ANDROID_SATELLITE_OS,
            name = "Android Satellite Framework & Constrained NTN",
            technology = "TRANSPORT_SATELLITE / PROPERTY_SATELLITE_DATA_OPTIMIZED",
            partnershipModel = "Google Android OS Platform API (API 35+)",
            statusLabel = when {
                hasLiveSatelliteTransport -> "Live Satellite Transport Active"
                supportsAndroidSatelliteFramework -> "OS Framework Ready (No Active Satellite Modem Link)"
                else -> "Requires Android 15+ (API 35+)"
            },
            requiresOfficialCredentials = false,
            isLiveConnected = hasLiveSatelliteTransport,
            integrationNotes = "Real ConnectivityManager constrained-network callback active; manifest self-identified for satellite data optimization."
        ),
        SatelliteProviderIntegration(
            id = SatelliteProviderId.AST_SPACEMOBILE,
            name = "AST SpaceMobile Direct-to-Device",
            technology = "3GPP Band n5/n25/n66 Cellular Broadband from LEO",
            partnershipModel = "MNO Spectrum Sharing & Google Strategic Investment",
            statusLabel = "Adapter Ready — Carrier Roaming Provisioning Required",
            requiresOfficialCredentials = true,
            isLiveConnected = false,
            integrationNotes = "Unmodified smartphone 4G/5G baseband compatible via partner MNO ($carrierName). No synthetic link fabricated."
        ),
        SatelliteProviderIntegration(
            id = SatelliteProviderId.STARLINK_D2C,
            name = "Starlink Direct-to-Cell",
            technology = "LEO eNodeB/gNodeB in Space (LTE/5G PCS Spectrum)",
            partnershipModel = "Carrier Roaming Partner Agreement",
            statusLabel = "Adapter Ready — Operator Entitlement Required",
            requiresOfficialCredentials = true,
            isLiveConnected = false,
            integrationNotes = "Requires MNO roaming agreement and SIM entitlement for Direct-to-Cell handoff."
        ),
        SatelliteProviderIntegration(
            id = SatelliteProviderId.CARRIER_3GPP_NTN,
            name = "3GPP Rel-17 / Rel-18 NTN Gateway",
            technology = "5G NR-NTN / NB-IoT NTN Regenerated Payload",
            partnershipModel = "Telecom Operator + Cloud 5GC Interconnect",
            statusLabel = "Standby — Awaiting PLMN NTN Core",
            requiresOfficialCredentials = true,
            isLiveConnected = false,
            integrationNotes = "Cloud Core / UPF handover adapter configured for Google Cloud Run control plane."
        )
    )

    fun observeConstrainedAndActiveNetworks(): Flow<SatelliteLinkObservation> = callbackFlow {
        val mainHandler = Handler(Looper.getMainLooper())
        val request = buildConstrainedAwareNetworkRequest()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val caps = connectivityManager.getNetworkCapabilities(network)
                trySend(evaluateCapabilities(caps))
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                trySend(evaluateCapabilities(networkCapabilities))
            }

            override fun onLost(network: Network) {
                val activeCaps = connectivityManager.activeNetwork?.let {
                    connectivityManager.getNetworkCapabilities(it)
                }
                trySend(evaluateCapabilities(activeCaps))
            }
        }

        // Emit immediate snapshot
        val initialCaps = connectivityManager.activeNetwork?.let {
            connectivityManager.getNetworkCapabilities(it)
        }
        trySend(evaluateCapabilities(initialCaps))

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                connectivityManager.registerNetworkCallback(request, callback, mainHandler)
            } else {
                connectivityManager.registerNetworkCallback(request, callback)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to register satellite-aware network callback", e)
        }

        awaitClose {
            runCatching { connectivityManager.unregisterNetworkCallback(callback) }
        }
    }

    private fun buildConstrainedAwareNetworkRequest(): NetworkRequest {
        val builder = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        // Per official Android Satellite docs (kb://android/develop/connectivity/satellite/constrained-networks):
        // Remove NET_CAPABILITY_NOT_BANDWIDTH_CONSTRAINED (value 37 on API 36+) to allow constrained satellite links.
        if (Build.VERSION.SDK_INT >= 36) {
            runCatching {
                builder.removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_BANDWIDTH_CONSTRAINED)
            }
        }
        return builder.build()
    }

    fun evaluateCapabilities(caps: NetworkCapabilities?): SatelliteLinkObservation {
        if (caps == null) {
            return SatelliteLinkObservation(
                hasInternet = false,
                isValidated = false,
                isSatelliteTransport = false,
                isBandwidthConstrained = false,
                isMetered = false,
                downstreamKbps = 0,
                upstreamKbps = 0,
                handoverState = HandoverState.IDLE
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

        val isBandwidthConstrained = if (Build.VERSION.SDK_INT >= 36) {
            runCatching {
                !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_BANDWIDTH_CONSTRAINED)
            }.getOrDefault(isSatellite)
        } else {
            isSatellite
        }

        val handoverState = when {
            isSatellite -> HandoverState.SATELLITE_ACTIVE
            hasInternet -> HandoverState.TERRESTRIAL_ACTIVE
            else -> HandoverState.HANDOVER_READY_AWAITING_CARRIER
        }

        return SatelliteLinkObservation(
            hasInternet = hasInternet,
            isValidated = isValidated,
            isSatelliteTransport = isSatellite,
            isBandwidthConstrained = isBandwidthConstrained,
            isMetered = isMetered,
            downstreamKbps = caps.linkDownstreamBandwidthKbps,
            upstreamKbps = caps.linkUpstreamBandwidthKbps,
            handoverState = handoverState
        )
    }

    /**
     * Separate engineering simulation harness. Every emitted state is explicitly stamped
     * isSimulated = true and labeled SIMULATED so it can never be mistaken for real satellite hardware.
     */
    fun createSimulatedNtnTelemetry(baseBytes: Long): LiveTelemetry {
        return LiveTelemetry(
            isConnected = true,
            isValidatedInternet = true,
            isBandwidthConstrained = true,
            isMetered = false,
            networkType = NetworkType.SIMULATED_SATELLITE_NTN,
            connectionSource = ConnectionSource.SIMULATED_ORBIT_SANDBOX,
            signalDbm = -94,
            signalQualityLabel = "SIMULATED (-94 dBm LEO)",
            signalLevelBars = 3,
            latencyMs = 42L,
            jitterMs = 7L,
            packetLossPercent = 0.4,
            downloadMbps = 28.4,
            uploadMbps = 6.2,
            dataUsedBytes = baseBytes,
            carrierName = "SIMULATED NTN Sandbox",
            is5gVerified = false,
            isSatelliteActive = false, // Never false-claim real satellite hardware
            isSimulated = true,
            handoverState = HandoverState.SIMULATED_HANDOVER,
            activeRadioDetail = "SIMULATED: 3GPP Rel-17 5G NTN Test Harness (Band n256 / 20MHz)",
            timestampEpochMs = System.currentTimeMillis()
        )
    }

    private companion object {
        const val TAG = "SatelliteEngine"
    }
}

data class SatelliteLinkObservation(
    val hasInternet: Boolean,
    val isValidated: Boolean,
    val isSatelliteTransport: Boolean,
    val isBandwidthConstrained: Boolean,
    val isMetered: Boolean,
    val downstreamKbps: Int,
    val upstreamKbps: Int,
    val handoverState: HandoverState
)
