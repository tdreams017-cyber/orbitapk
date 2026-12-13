package com.example.model

enum class CompatibilityTier(val code: String, val label: String, val description: String) {
    A_DIRECT_SATELLITE(
        "A",
        "Direct Satellite Compatible",
        "Hardware, OS Satellite Framework, and carrier NTN entitlement support Direct-to-Device satellite links."
    ),
    B_CARRIER_SATELLITE(
        "B",
        "Satellite Compatible Through Carrier",
        "Modem and OS support satellite/NTN via compatible carrier provisioning."
    ),
    C_SATELLITE_MESSAGING_ONLY(
        "C",
        "Satellite Messaging Only",
        "Device supports constrained SOS or satellite messaging without broadband NTN data."
    ),
    D_TERRESTRIAL_ONLY(
        "D",
        "Terrestrial Networks Only",
        "Device supports 4G/5G/Wi-Fi terrestrial networks; no active Direct-to-Device satellite data capability detected."
    ),
    E_EXTERNAL_HARDWARE_REQUIRED(
        "E",
        "External Satellite Hardware Required",
        "Device lacks cellular/NTN satellite radio hardware and requires an external terminal."
    )
}

data class DeviceCompatibilityReport(
    val androidVersion: String,
    val apiLevel: Int,
    val manufacturer: String,
    val model: String,
    val hardware: String,
    val abis: List<String>,
    val hasCellularTelephony: Boolean,
    val supports5gHardware: Boolean,
    val supportsNtn: Boolean,
    val supportsAndroidSatelliteFramework: Boolean,
    val satelliteHardwareReported: Boolean,
    val carrierName: String,
    val carrierPlmn: String,
    val supportedBandsSummary: String,
    val oemRestrictions: List<String>,
    val tier: CompatibilityTier,
    val canActivateDirectSatellite: Boolean,
    val diagnosticSummary: String
)

enum class NetworkType(val displayName: String) {
    SATELLITE_NTN("Satellite NTN"),
    FIVE_G_NR_SA("5G NR SA"),
    FIVE_G_NR_NSA("5G NR NSA"),
    FIVE_G_ADVANCED("5G Advanced"),
    FOUR_G_LTE("4G LTE"),
    WIFI("Wi-Fi"),
    ETHERNET("Ethernet"),
    OFFLINE("Offline"),
    SIMULATED_SATELLITE_NTN("SIMULATED 5G NTN")
}

enum class ConnectionSource(val displayName: String) {
    DIRECT_TO_DEVICE_SATELLITE("Direct-to-Device LEO Satellite"),
    CARRIER_NTN_ROAMING("Carrier NTN Roaming Gateway"),
    TERRESTRIAL_5G("Terrestrial 5G gNodeB"),
    TERRESTRIAL_4G("Terrestrial 4G eNodeB"),
    WIFI_BACKHAUL("Wi-Fi Backhaul"),
    SIMULATED_ORBIT_SANDBOX("SIMULATED LEO Orbit Sandbox"),
    DISCONNECTED("Disconnected")
}

enum class SatelliteProviderId {
    AST_SPACEMOBILE,
    STARLINK_D2C,
    CARRIER_3GPP_NTN,
    ANDROID_SATELLITE_OS
}

data class SatelliteProviderIntegration(
    val id: SatelliteProviderId,
    val name: String,
    val technology: String,
    val partnershipModel: String,
    val statusLabel: String,
    val requiresOfficialCredentials: Boolean,
    val isLiveConnected: Boolean,
    val integrationNotes: String
)

enum class HandoverState(val label: String) {
    IDLE("Idle"),
    TERRESTRIAL_ACTIVE("Terrestrial Primary"),
    EVALUATING_NTN("Evaluating NTN Handover"),
    SATELLITE_ACTIVE("Satellite NTN Active"),
    HANDOVER_READY_AWAITING_CARRIER("Ready — Awaiting Carrier NTN"),
    SIMULATED_HANDOVER("SIMULATED LEO Handover")
}

data class LiveTelemetry(
    val isConnected: Boolean = false,
    val isValidatedInternet: Boolean = false,
    val isBandwidthConstrained: Boolean = false,
    val isMetered: Boolean = false,
    val networkType: NetworkType = NetworkType.OFFLINE,
    val connectionSource: ConnectionSource = ConnectionSource.DISCONNECTED,
    val signalDbm: Int? = null,
    val signalQualityLabel: String = "Unavailable",
    val signalLevelBars: Int = 0,
    val latencyMs: Long? = null,
    val jitterMs: Long? = null,
    val packetLossPercent: Double = 0.0,
    val downloadMbps: Double = 0.0,
    val uploadMbps: Double = 0.0,
    val dataUsedBytes: Long = 0L,
    val carrierName: String = "No Carrier",
    val is5gVerified: Boolean = false,
    val isSatelliteActive: Boolean = false,
    val isSimulated: Boolean = false,
    val handoverState: HandoverState = HandoverState.IDLE,
    val activeRadioDetail: String = "Not inspected",
    val timestampEpochMs: Long = System.currentTimeMillis()
)

data class SpeedTestResult(
    val downloadMbps: Double,
    val uploadMbps: Double,
    val latencyMs: Long,
    val jitterMs: Long,
    val packetLossPercent: Double,
    val networkTypeLabel: String,
    val probeEndpoint: String,
    val isSimulated: Boolean,
    val timestampEpochMs: Long = System.currentTimeMillis()
)

enum class ConnectStepStatus {
    PENDING,
    RUNNING,
    PASSED,
    WARNING,
    BLOCKED
}

data class OneTapStep(
    val number: Int,
    val title: String,
    val detail: String,
    val status: ConnectStepStatus = ConnectStepStatus.PENDING
)

data class ConnectPipelineState(
    val isRunning: Boolean = false,
    val steps: List<OneTapStep> = defaultConnectSteps(),
    val awaitingFallbackConsent: Boolean = false,
    val fallbackCandidateLabel: String? = null,
    val statusHeadline: String = "Ready to evaluate orbital and terrestrial links",
    val completedSuccessfully: Boolean = false
)

fun defaultConnectSteps(): List<OneTapStep> = listOf(
    OneTapStep(1, "Inspect Device & Modem", "Pending hardware and OS capability scan"),
    OneTapStep(2, "Discover Networks", "Pending Satellite & Terrestrial discovery"),
    OneTapStep(3, "Verify Satellite Eligibility", "Pending A–E compatibility classification"),
    OneTapStep(4, "Verify Auth & Security", "Pending Google Sign-In & App Check verification"),
    OneTapStep(5, "Bind Best Supported Link", "Pending link selection"),
    OneTapStep(6, "Verify Real Internet", "Pending HTTP 204 reachability probe"),
    OneTapStep(7, "Measure Link Performance", "Pending RTT & throughput baseline"),
    OneTapStep(8, "Publish Live Telemetry", "Pending status synchronization")
)

data class NetworkPreferences(
    val dataSaverOnConstrained: Boolean = true,
    val batteryConservationMode: Boolean = false,
    val autoFallbackWithConsent: Boolean = true,
    val anonymizeTelemetry: Boolean = true,
    val simulatedSandboxEnabled: Boolean = false,
    val darkTheme: Boolean = true,
    val arabicLabelsEnabled: Boolean = false
)

data class CoverageIntelligenceState(
    val hasLocationPermission: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val areaLabel: String = "Location permission required for local cell positioning",
    val estimatedElevationDeg: Int? = null,
    val satelliteCoverageStatus: String = "Carrier NTN footprint data requires official operator ephemeris",
    val isSimulatedOverlayActive: Boolean = false
)
