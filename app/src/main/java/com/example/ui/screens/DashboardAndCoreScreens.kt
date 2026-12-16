package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ConnectPipelineState
import com.example.model.CoverageIntelligenceState
import com.example.model.DeviceCompatibilityReport
import com.example.model.LiveTelemetry
import com.example.model.NetworkPreferences
import com.example.model.NetworkRoutingMode
import com.example.model.NtnServiceState
import com.example.model.SatelliteProviderIntegration
import com.example.ui.components.CompatibilityTierBadge
import com.example.ui.components.ConnectNowHeroButton
import com.example.ui.components.EightStepPipelineCard
import com.example.ui.components.MetricCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.FiveGIndigo
import com.example.ui.theme.OrbitalCyan
import com.example.ui.theme.TelemetryAmber
import com.example.ui.theme.TelemetryCrimson
import com.example.ui.theme.TelemetryEmerald

fun openSystemInternetPanel(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
    } else {
        Intent(Settings.ACTION_WIRELESS_SETTINGS)
    }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }.onFailure {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

fun openSystemWirelessSettings(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

fun openSystemDataRoamingSettings(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_DATA_ROAMING_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure {
        openSystemWirelessSettings(context)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    telemetry: LiveTelemetry,
    compatibility: DeviceCompatibilityReport,
    pipeline: ConnectPipelineState,
    coverage: CoverageIntelligenceState,
    preferences: NetworkPreferences,
    isSwitchingTransport: Boolean,
    onConnectNow: () -> Unit,
    onSelectRoutingMode: (NetworkRoutingMode) -> Unit,
    onApproveFallback: () -> Unit,
    onDismissFallback: () -> Unit,
    onNavigateRoute: (String) -> Unit
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(178.dp)
                    .clip(RoundedCornerShape(22.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_orbital_banner_1797166275374),
                    contentDescription = "منظومة سمارت أوربت الفضائية",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0x33070B14), Color(0xE6070B14))
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = (if (telemetry.isConnected) TelemetryEmerald else TelemetryAmber).copy(alpha = 0.22f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = when {
                                    telemetry.isSatelliteActive -> "قمر صناعي مباشر نشط"
                                    telemetry.isConnected -> "متصل فعلياً • ${telemetry.networkType.displayName}"
                                    else -> "غير متصل"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (telemetry.isConnected) TelemetryEmerald else TelemetryAmber,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            color = OrbitalCyan.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "مجاني بدون اشتراك",
                                style = MaterialTheme.typography.labelSmall,
                                color = OrbitalCyan,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "سمارت أوربت للإنترنت",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "الإنترنت في كل مكان، بلا حدود.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = OrbitalCyan
                    )
                }
            }
        }

        item {
            ConnectNowHeroButton(
                isRunning = pipeline.isRunning,
                isConnected = telemetry.isConnected,
                onClick = onConnectNow
            )
        }

        // Real Android Transport Routing & System Panel Control
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "التحكم الفعلي بمسار الشبكة",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OutlinedButton(
                            onClick = { openSystemInternetPanel(context) },
                            modifier = Modifier.testTag("open_system_internet_panel")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SettingsInputAntenna,
                                contentDescription = "لوحة الإنترنت بالنظام",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("إعدادات الشبكة")
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        NetworkRoutingMode.entries.forEach { mode ->
                            FilterChip(
                                selected = preferences.preferredRoutingMode == mode,
                                enabled = !isSwitchingTransport,
                                onClick = { onSelectRoutingMode(mode) },
                                label = { Text(mode.shortLabel) },
                                modifier = Modifier.testTag("route_chip_${mode.name}")
                            )
                        }
                    }

                    val activeTransportsText = telemetry.availableTransports
                        .joinToString(" • ")
                        .ifBlank { "لا توجد واجهات نشطة حالياً" }
                    Text(
                        text = "المسارات المكتشفة: $activeTransportsText | الواجهة المربوطة: ${telemetry.interfaceName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (pipeline.awaitingFallbackConsent) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    border = BorderStroke(1.5.dp, TelemetryAmber)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "القمر الصناعي المباشر غير متاح — تأكيد الاتصال الأرضي؟",
                            style = MaterialTheme.typography.titleMedium,
                            color = TelemetryAmber
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "جهازك مصنّف في الفئة ${compatibility.tier.code} (${compatibility.tier.label}). هل تريد ربط الاتصال عبر ${pipeline.fallbackCandidateLabel ?: "الشبكة الأرضية المتاحة"} الآن؟",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onApproveFallback,
                                modifier = Modifier.testTag("approve_fallback_button")
                            ) {
                                Text("موافقة واتصال")
                            }
                            OutlinedButton(onClick = onDismissFallback) {
                                Text("إلغاء")
                            }
                        }
                    }
                }
            }
        }

        item {
            EightStepPipelineCard(pipeline = pipeline)
        }

        item {
            SectionHeader(
                overline = "القياسات الفعلية المباشرة",
                title = "حالة الشبكة والأداء الحقيقي"
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        title = "حالة الاتصال",
                        value = if (telemetry.isConnected) "متصل" else "غير متصل",
                        subtitle = telemetry.connectionSource.displayName,
                        icon = Icons.Filled.CloudDone,
                        accent = if (telemetry.isConnected) TelemetryEmerald else TelemetryAmber,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        title = "نوع الشبكة",
                        value = telemetry.networkType.displayName,
                        subtitle = telemetry.carrierName,
                        icon = Icons.Filled.CellTower,
                        accent = OrbitalCyan,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        title = "سرعة التنزيل",
                        value = "${telemetry.downloadMbps} Mbps",
                        subtitle = "قياس فعلي / سعة الرابط",
                        icon = Icons.Filled.Download,
                        accent = OrbitalCyan,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        title = "سرعة الرفع",
                        value = "${telemetry.uploadMbps} Mbps",
                        subtitle = "قياس الرفع الفعلي",
                        icon = Icons.Filled.Upload,
                        accent = FiveGIndigo,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        title = "زمن الاستجابة",
                        value = telemetry.latencyMs?.let { "$it ms" } ?: "-- ms",
                        subtitle = "DNS: ${telemetry.dnsLatencyMs ?: "--"} ms • فقدان: ${telemetry.packetLossPercent}%",
                        icon = Icons.Filled.Timer,
                        accent = TelemetryEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        title = "قوة الإشارة",
                        value = telemetry.signalQualityLabel,
                        subtitle = telemetry.signalDbm?.let { "$it dBm (${telemetry.signalLevelBars}/4)" } ?: "لا توجد قراءة RF",
                        icon = Icons.Filled.SignalCellularAlt,
                        accent = OrbitalCyan,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        title = "القمر الصناعي",
                        value = if (telemetry.isSatelliteActive) "NTN نشط" else "الفئة ${compatibility.tier.code}",
                        subtitle = compatibility.tier.label,
                        icon = Icons.Filled.SatelliteAlt,
                        accent = if (telemetry.isSatelliteActive) TelemetryEmerald else TelemetryAmber,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        title = "حالة 5G",
                        value = if (telemetry.is5gVerified) "5G موثّق" else "غير نشط",
                        subtitle = telemetry.activeRadioDetail,
                        icon = Icons.Filled.NetworkCheck,
                        accent = if (telemetry.is5gVerified) TelemetryEmerald else FiveGIndigo,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        title = "استهلاك التطبيق",
                        value = formatBytes(telemetry.dataUsedBytes),
                        subtitle = if (telemetry.isBandwidthConstrained) "وضع نطاق مقيد" else "وضع قياسي",
                        icon = Icons.Filled.DataUsage,
                        accent = OrbitalCyan,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        title = "التغطية والموقع",
                        value = if (coverage.hasLocationPermission) "محدّد" else "يتطلب إذن",
                        subtitle = coverage.areaLabel,
                        icon = Icons.Filled.Map,
                        accent = TelemetryEmerald,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onNavigateRoute("coverage") }
                    )
                }
            }
        }

        item {
            SectionHeader(
                overline = "وحدات المنصة (10/10)",
                title = "مراكز التحكم والأدوات"
            )
        }

        item {
            val modules = listOf(
                Triple("satellites", "الأقمار و NTN", Icons.Filled.SatelliteAlt),
                Triple("fiveg", "محرك 5G", Icons.Filled.NetworkCheck),
                Triple("ai", "مدير الذكاء AI", Icons.Filled.AutoAwesome),
                Triple("coverage", "خريطة التغطية", Icons.Filled.Map),
                Triple("speedtest", "اختبار السرعة", Icons.Filled.Speed),
                Triple("devices", "فحص الجهاز", Icons.Filled.Devices),
                Triple("logs", "سجل الاتصالات", Icons.Filled.History),
                Triple("settings", "إعدادات الشبكة", Icons.Filled.Settings),
                Triple("account", "الحساب والأمان", Icons.Filled.Security)
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                modules.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { (route, label, icon) ->
                            QuickModuleTile(
                                label = label,
                                icon = icon,
                                route = route,
                                onClick = { onNavigateRoute(route) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickModuleTile(
    label: String,
    icon: ImageVector,
    route: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .height(82.dp)
            .clickable(onClick = onClick)
            .testTag("nav_tile_$route"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SatelliteScreen(
    telemetry: LiveTelemetry,
    compatibility: DeviceCompatibilityReport,
    ntnState: NtnServiceState = NtnServiceState(),
    providers: List<SatelliteProviderIntegration>,
    isSwitchingTransport: Boolean,
    onRequestSatelliteLink: () -> Unit,
    onRunNtnProbe: () -> Unit = {},
    onToggleConstrainedOptimization: (Boolean) -> Unit = {},
    onPermissionsGranted: () -> Unit = {}
) {
    val context = LocalContext.current
    val ntnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onPermissionsGranted()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                overline = "مركز خدمة 3GPP NTN الكاملة",
                title = "الاتصال الفضائي والشبكات المقيدة",
                subtitle = "فحص مباشر لواجهات أندرويد 15+ الفضائية (ServiceState NTN و TRANSPORT_SATELLITE) وبروتوكول النطاق المقيد."
            )
        }

        // Main NTN Readiness & Control Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(
                    1.dp,
                    if (ntnState.isTransportSatelliteActive || ntnState.isServiceStateNtnActive) TelemetryEmerald
                    else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompatibilityTierBadge(tier = compatibility.tier)
                        Surface(
                            color = OrbitalCyan.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "جاهزية NTN: ${ntnState.readinessScore}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = OrbitalCyan,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Text(
                        text = ntnState.ntnSessionStatusLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (ntnState.isTransportSatelliteActive || ntnState.isServiceStateNtnActive) TelemetryEmerald else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "حالة التسليم الفضائي: ${ntnState.handoverState.label}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = compatibility.diagnosticSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    NtnFlagRow("إطار النظام الفضائي (Android 15+)", ntnState.isAndroid15Plus)
                    NtnFlagRow("ميزة العتاد (telephony.satellite)", ntnState.hasTelephonySatelliteFeature)
                    NtnFlagRow("خدمة SatelliteManager", ntnState.hasSatelliteManagerService)
                    NtnFlagRow("حالة المودم NTN (ServiceState)", ntnState.isServiceStateNtnActive)
                    NtnFlagRow("قناة البيانات TRANSPORT_SATELLITE", ntnState.isTransportSatelliteActive)
                    NtnFlagRow("إدارة النطاق المقيد (Constrained)", ntnState.isBandwidthConstrained || ntnState.constrainedBurstOptimization)

                    Text(
                        text = "المشغّل: ${ntnState.carrierName} (${ntnState.carrierPlmn}) • ${ntnState.simStateLabel}" +
                            if (ntnState.isRoaming) " • تجوال نشط" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (!ntnState.lastErrorOrNote.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = ntnState.lastErrorOrNote,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (ntnState.isTransportSatelliteActive) TelemetryEmerald else TelemetryAmber,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onRequestSatelliteLink,
                            enabled = !isSwitchingTransport && !ntnState.isProbing,
                            modifier = Modifier.testTag("request_satellite_link_button")
                        ) {
                            if (isSwitchingTransport || ntnState.isProbing) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(if (isSwitchingTransport || ntnState.isProbing) "جاري فحص NTN..." else "تفعيل وفحص مسار NTN")
                        }

                        OutlinedButton(
                            onClick = onRunNtnProbe,
                            enabled = !ntnState.isProbing,
                            modifier = Modifier.testTag("run_ntn_probe_button")
                        ) {
                            Text("فحص بروتوكول DNS / TLS / MTU")
                        }
                    }

                    if (!ntnState.hasPhoneStatePermission || !ntnState.hasCoarseLocationPermission) {
                        OutlinedButton(
                            onClick = {
                                ntnPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.READ_PHONE_STATE,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("grant_ntn_permissions_button")
                        ) {
                            Text("منح أذونات المودم والموقع لقراءة إشارة NTN الفعلية")
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = { openSystemDataRoamingSettings(context) }) {
                            Text("إعدادات التجوال والبيانات")
                        }
                        OutlinedButton(onClick = { openSystemWirelessSettings(context) }) {
                            Text("إعدادات الشريحة والشبكة")
                        }
                        OutlinedButton(onClick = { openSystemInternetPanel(context) }) {
                            Text("لوحة الإنترنت بالنظام")
                        }
                    }
                }
            }
        }

        // Constrained Mode & Protocol Diagnostics Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "تحليل الرابط المقيد وبروتوكول IP",
                        style = MaterialTheme.typography.titleMedium,
                        color = OrbitalCyan
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "وضع التراسل المتقطع NTN Burst",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = "تقليص حجم حزم الاختبار والطلبات تلقائياً عند الاتصال برابط فضائي مقيد.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = ntnState.constrainedBurstOptimization,
                            onCheckedChange = onToggleConstrainedOptimization,
                            modifier = Modifier.testTag("ntn_constrained_switch")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "IPv4: ${ntnState.ipv4Address} • MTU: ${ntnState.mtu ?: "--"}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "IPv6: ${ntnState.ipv6Address}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "نظام DNS الخاص: ${ntnState.privateDnsStatus} • إشارة الراديو: ${ntnState.ntnSignalDbm?.let { "$it dBm (${ntnState.ntnSignalBars}/4)" } ?: telemetry.signalQualityLabel}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val probe = ntnState.lastProbe
                    if (probe != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ntn_probe_result_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "نتائج آخر فحص فعلي لبروتوكول NTN",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (probe.http204Success) TelemetryEmerald else TelemetryAmber
                                )
                                Text(
                                    text = "DNS: ${if (probe.dnsResolved) "ناجح (${probe.dnsLatencyMs ?: "--"} ms)" else "متعذّر"} • " +
                                        "TLS 1.3: ${if (probe.tlsHandshakeSuccess) "ناجح (${probe.tlsLatencyMs ?: "--"} ms)" else "متعذّر"}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = "HTTP 204: ${if (probe.http204Success) "ناجح (${probe.http204LatencyMs ?: "--"} ms)" else "غير متاح"} • " +
                                        "توافق النطاق المقيد: ${if (probe.isConstrainedCompliant) "مؤهّل" else "غير مكتمل"}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = probe.diagnosticMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3GPP Rel-17/Rel-18 NTN Spectrum Matrix
        item {
            SectionHeader(
                overline = "نطاقات 3GPP Rel-17 / Rel-18 NTN",
                title = "مصفوفة الترددات والمدارات الفضائية",
                modifier = Modifier.testTag("ntn_spectrum_section")
            )
        }

        items(ntnState.spectrumBands.size) { index ->
            val band = ntnState.spectrumBands[index]
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${band.bandCode} — ${band.spectrumName}",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            color = (if (band.isDeviceEligible) TelemetryEmerald else TelemetryAmber).copy(alpha = 0.16f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = band.readinessLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (band.isDeviceEligible) TelemetryEmerald else TelemetryAmber,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Text(
                        text = "التردد: ${band.frequencyRange}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = OrbitalCyan
                    )
                    Text(
                        text = "المدار: ${band.orbitRegime} • زمن الرحلة المتوقع RTT: ${band.expectedRttMs}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "المشغّلون المستهدفون: ${band.targetProviders}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            SectionHeader(
                overline = "موفرو الشبكات الفضائية",
                title = "واجهات التكامل مع المشغّلين والفضاء"
            )
        }

        items(providers.size) { index ->
            val provider = providers[index]
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = provider.name,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            color = (if (provider.isLiveConnected) TelemetryEmerald else OrbitalCyan).copy(alpha = 0.16f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = if (provider.isLiveConnected) "متصل الآن" else if (provider.requiresOfficialCredentials) "بانتظار المشغّل" else "واجهة النظام",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (provider.isLiveConnected) TelemetryEmerald else OrbitalCyan,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Text(
                        text = "التقنية: ${provider.technology}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "الحالة: ${provider.statusLabel}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = provider.integrationNotes,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun NtnFlagRow(label: String, active: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (active) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                contentDescription = if (active) "متوفر" else "غير نشط",
                tint = if (active) TelemetryEmerald else TelemetryAmber,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (active) "متوفر" else "غير نشط",
                style = MaterialTheme.typography.labelMedium,
                color = if (active) TelemetryEmerald else TelemetryAmber
            )
        }
    }
}

@Composable
fun FiveGScreen(
    telemetry: LiveTelemetry,
    compatibility: DeviceCompatibilityReport,
    onRunProbe: () -> Unit
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                overline = "محرك الجيل الخامس ORBIT 5G",
                title = "أداء 5G والتشخيص الفعلي للشبكة",
                subtitle = "رصد حقيقي لإشارة الجوال والـ Wi-Fi وخصائص LinkProperties وDNS الفعلية على الهاتف."
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(
                    1.dp,
                    if (telemetry.is5gVerified) TelemetryEmerald else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (telemetry.is5gVerified) "اتصال 5G موثّق نشط" else "الشبكة النشطة: ${telemetry.networkType.displayName}",
                        style = MaterialTheme.typography.titleLarge,
                        color = if (telemetry.is5gVerified) TelemetryEmerald else OrbitalCyan
                    )
                    Text(
                        text = "دعم مودم 5G: ${if (compatibility.supports5gHardware) "مدعوم" else "غير متوفر"} • قابلية NTN: ${if (compatibility.supportsNtn) "مدعوم بالنظام" else "أرضي فقط"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = "تفاصيل الراديو: ${telemetry.activeRadioDetail}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "واجهة الشبكة: ${telemetry.interfaceName} • IP المحلي: ${telemetry.localIpAddress} • MTU: ${telemetry.mtu ?: "--"}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "خوادم DNS: ${telemetry.dnsServers.joinToString("، ").ifBlank { "غير متاح" }} (${telemetry.privateDnsStatus})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onRunProbe,
                            modifier = Modifier.testTag("fiveg_probe_button")
                        ) {
                            Text("قياس السرعة وفقدان الحزم")
                        }
                        OutlinedButton(onClick = { openSystemInternetPanel(context) }) {
                            Text("إعدادات الاتصال")
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        title = "زمن الاستجابة (RTT)",
                        value = telemetry.latencyMs?.let { "$it ms" } ?: "-- ms",
                        subtitle = "DNS: ${telemetry.dnsLatencyMs ?: "--"} ms",
                        icon = Icons.Filled.Timer,
                        accent = OrbitalCyan,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        title = "التذبذب (Jitter)",
                        value = telemetry.jitterMs?.let { "$it ms" } ?: "-- ms",
                        subtitle = "تباين الحزم الفعلي",
                        icon = Icons.Filled.NetworkCheck,
                        accent = FiveGIndigo,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        title = "فقدان الحزم",
                        value = "${telemetry.packetLossPercent}%",
                        subtitle = "اختبار 4 حزم HTTP 204",
                        icon = Icons.Filled.SignalCellularAlt,
                        accent = if (telemetry.packetLossPercent == 0.0) TelemetryEmerald else TelemetryAmber,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        title = "السرعة الفعلية",
                        value = "${telemetry.downloadMbps} Mbps",
                        subtitle = "الرفع: ${telemetry.uploadMbps} Mbps",
                        icon = Icons.Filled.Speed,
                        accent = TelemetryEmerald,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 ك.ب"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return if (mb >= 1.0) "%.2f م.ب".format(mb) else "%.0f ك.ب".format(kb)
}
