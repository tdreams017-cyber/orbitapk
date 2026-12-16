package com.example.model

enum class CompatibilityTier(val code: String, val label: String, val description: String) {
    A_DIRECT_SATELLITE(
        "A",
        "متوافق مع القمر الصناعي المباشر",
        "العتاد وإطار أندرويد الفضائي ومشغّل الشبكة يدعمون الاتصال الفضائي المباشر بالهاتف (Direct-to-Device)."
    ),
    B_CARRIER_SATELLITE(
        "B",
        "متوافق فضائياً عبر مشغّل الاتصالات",
        "المودم والنظام يدعمان شبكات NTN الفضائية عند تفعيل خدمة التجوال الفضائي من مشغّل الاتصالات."
    ),
    C_SATELLITE_MESSAGING_ONLY(
        "C",
        "رسائل وطوارئ فضائية فقط",
        "الجهاز يدعم إطار الأقمار الصناعية للرسائل المحدودة أو الطوارئ دون بيانات NTN واسعة النطاق."
    ),
    D_TERRESTRIAL_ONLY(
        "D",
        "شبكات أرضية فقط (5G / 4G / Wi-Fi)",
        "الجهاز يدعم الشبكات الأرضية عالية السرعة؛ لا توجد حالياً قناة بيانات فضائية مباشرة مفعّلة في العتاد."
    ),
    E_EXTERNAL_HARDWARE_REQUIRED(
        "E",
        "يتطلب جهاز استقبال فضائي خارجي",
        "الجهاز يفتقر إلى مودم خلوي/NTN مدمج ويعتمد على Wi-Fi أو محطة فضائية خارجية."
    )
}

enum class NetworkRoutingMode(val label: String, val shortLabel: String) {
    AUTO("الربط الذكي التلقائي (أفضل مسار متاح)", "تلقائي"),
    CELLULAR_PREFERRED("تفضيل شبكة الجوال (5G / 4G LTE)", "جوال 5G/4G"),
    WIFI_PREFERRED("تفضيل شبكة واي فاي (Wi-Fi)", "Wi-Fi"),
    SATELLITE_CONSTRAINED("طلب مسار القمر الصناعي (NTN)", "قمر صناعي")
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
    val hasTelephonySatelliteFeature: Boolean = false,
    val isServiceStateNtnActive: Boolean = false,
    val satelliteHardwareReported: Boolean,
    val simStateLabel: String,
    val mobileDataEnabled: Boolean,
    val carrierName: String,
    val carrierPlmn: String,
    val supportedBandsSummary: String,
    val oemRestrictions: List<String>,
    val tier: CompatibilityTier,
    val canActivateDirectSatellite: Boolean,
    val diagnosticSummary: String
)

enum class NetworkType(val displayName: String) {
    SATELLITE_NTN("أقمار صناعية NTN"),
    FIVE_G_NR_SA("5G NR مستقل"),
    FIVE_G_NR_NSA("5G NR غير مستقل"),
    FIVE_G_ADVANCED("5G مطوّر"),
    FOUR_G_LTE("4G LTE"),
    WIFI("واي فاي Wi-Fi"),
    ETHERNET("إيثرنت"),
    OFFLINE("غير متصل")
}

enum class ConnectionSource(val displayName: String) {
    DIRECT_TO_DEVICE_SATELLITE("قمر صناعي LEO مباشر للهاتف"),
    CARRIER_NTN_ROAMING("بوابة تجوال NTN للمشغّل"),
    TERRESTRIAL_5G("برج جوال 5G أرضي"),
    TERRESTRIAL_4G("برج جوال 4G أرضي"),
    WIFI_BACKHAUL("شبكة واي فاي (Wi-Fi)"),
    ETHERNET_BACKHAUL("اتصال إيثرنت سلكي"),
    DISCONNECTED("غير متصل")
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

data class NtnSpectrumBand(
    val bandCode: String,
    val spectrumName: String,
    val frequencyRange: String,
    val orbitRegime: String,
    val expectedRttMs: String,
    val targetProviders: String,
    val readinessLabel: String,
    val isDeviceEligible: Boolean
)

data class NtnDiagnosticProbeResult(
    val isNetworkAvailable: Boolean,
    val dnsResolved: Boolean,
    val dnsLatencyMs: Long?,
    val tlsHandshakeSuccess: Boolean,
    val tlsLatencyMs: Long?,
    val http204Success: Boolean,
    val http204LatencyMs: Long?,
    val ipv4Address: String,
    val ipv6Address: String,
    val mtu: Int?,
    val isConstrainedCompliant: Boolean,
    val diagnosticMessage: String,
    val timestampEpochMs: Long = System.currentTimeMillis()
)

data class NtnServiceState(
    val isAndroid15Plus: Boolean = false,
    val hasTelephonySatelliteFeature: Boolean = false,
    val hasSatelliteManagerService: Boolean = false,
    val isServiceStateNtnActive: Boolean = false,
    val isTransportSatelliteActive: Boolean = false,
    val isBandwidthConstrained: Boolean = false,
    val hasPhoneStatePermission: Boolean = false,
    val hasCoarseLocationPermission: Boolean = false,
    val carrierName: String = "غير متاح",
    val carrierPlmn: String = "غير متاح",
    val simStateLabel: String = "غير معروف",
    val isRoaming: Boolean = false,
    val ntnSignalDbm: Int? = null,
    val ntnSignalBars: Int = 0,
    val ntnSessionStatusLabel: String = "بانتظار فحص NTN",
    val handoverState: HandoverState = HandoverState.IDLE,
    val ipv4Address: String = "—",
    val ipv6Address: String = "—",
    val mtu: Int? = null,
    val privateDnsStatus: String = "قياسي",
    val constrainedBurstOptimization: Boolean = true,
    val readinessScore: Int = 0,
    val spectrumBands: List<NtnSpectrumBand> = emptyList(),
    val lastProbe: NtnDiagnosticProbeResult? = null,
    val isProbing: Boolean = false,
    val lastErrorOrNote: String? = null
)

enum class HandoverState(val label: String) {
    IDLE("خامل — في وضع الاستعداد"),
    TERRESTRIAL_ACTIVE("الشبكة الأرضية نشطة"),
    EVALUATING_NTN("جاري فحص مسار القمر الصناعي NTN"),
    SATELLITE_ACTIVE("الاتصال الفضائي NTN نشط فعلياً"),
    HANDOVER_READY_AWAITING_CARRIER("جاهز — بانتظار إشارة NTN من المشغّل")
}

data class LiveTelemetry(
    val isConnected: Boolean = false,
    val isValidatedInternet: Boolean = false,
    val isBandwidthConstrained: Boolean = false,
    val isMetered: Boolean = false,
    val networkType: NetworkType = NetworkType.OFFLINE,
    val connectionSource: ConnectionSource = ConnectionSource.DISCONNECTED,
    val signalDbm: Int? = null,
    val signalQualityLabel: String = "غير متاح",
    val signalLevelBars: Int = 0,
    val latencyMs: Long? = null,
    val dnsLatencyMs: Long? = null,
    val jitterMs: Long? = null,
    val packetLossPercent: Double = 0.0,
    val downloadMbps: Double = 0.0,
    val uploadMbps: Double = 0.0,
    val dataUsedBytes: Long = 0L,
    val carrierName: String = "لا توجد شريحة",
    val interfaceName: String = "—",
    val localIpAddress: String = "—",
    val dnsServers: List<String> = emptyList(),
    val privateDnsStatus: String = "قياسي",
    val mtu: Int? = null,
    val availableTransports: List<String> = emptyList(),
    val activeRouteMode: NetworkRoutingMode = NetworkRoutingMode.AUTO,
    val is5gVerified: Boolean = false,
    val isSatelliteActive: Boolean = false,
    val handoverState: HandoverState = HandoverState.IDLE,
    val activeRadioDetail: String = "بانتظار الفحص",
    val timestampEpochMs: Long = System.currentTimeMillis()
)

data class SpeedTestResult(
    val downloadMbps: Double,
    val uploadMbps: Double,
    val latencyMs: Long,
    val dnsLatencyMs: Long,
    val jitterMs: Long,
    val packetLossPercent: Double,
    val networkTypeLabel: String,
    val probeEndpoint: String,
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
    val statusHeadline: String = "جاهز لفحص الشبكات والربط الفعلي",
    val completedSuccessfully: Boolean = false
)

fun defaultConnectSteps(): List<OneTapStep> = listOf(
    OneTapStep(1, "فحص الجهاز والمودم", "بانتظار فحص العتاد ونظام أندرويد"),
    OneTapStep(2, "اكتشاف الشبكات المتاحة", "بانتظار مسح الشبكات الفضائية والأرضية"),
    OneTapStep(3, "تقييم أهلية القمر الصناعي", "بانتظار التصنيف الفعلي (A–E)"),
    OneTapStep(4, "التحقق من الهوية والأمان", "بانتظار التحقق من حساب Google و App Check"),
    OneTapStep(5, "ربط أفضل مسار فعلي", "بانتظار ربط الشبكة المختارة عبر النظام"),
    OneTapStep(6, "اختبار الوصول الحقيقي للإنترنت", "بانتظار فحص DNS و HTTP 204"),
    OneTapStep(7, "قياس الأداء الفعلي", "بانتظار قياس التنزيل والرفع والاستجابة"),
    OneTapStep(8, "مزامنة القياسات السحابية", "بانتظار حفظ السجل في Firestore")
)

data class NetworkPreferences(
    val dataSaverOnConstrained: Boolean = true,
    val batteryConservationMode: Boolean = false,
    val autoFallbackWithConsent: Boolean = true,
    val anonymizeTelemetry: Boolean = true,
    val darkTheme: Boolean = true,
    val preferredRoutingMode: NetworkRoutingMode = NetworkRoutingMode.AUTO
)

data class CoverageIntelligenceState(
    val hasLocationPermission: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val areaLabel: String = "يتطلب إذن الموقع التقريبي لتحديد المنطقة الفعلية",
    val localityName: String? = null,
    val satelliteCoverageStatus: String = "تم ربط القطاع الأرضي؛ مسار NTN يعتمد على إشارة المشغّل الفضائي الفعلية"
)
