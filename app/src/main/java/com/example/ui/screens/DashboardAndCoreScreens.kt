package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.example.model.SatelliteProviderIntegration
import com.example.ui.components.CompatibilityTierBadge
import com.example.ui.components.ConnectNowHeroButton
import com.example.ui.components.EightStepPipelineCard
import com.example.ui.components.MetricCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SimulatedBanner
import com.example.ui.theme.FiveGIndigo
import com.example.ui.theme.OrbitalCyan
import com.example.ui.theme.TelemetryAmber
import com.example.ui.theme.TelemetryEmerald

@Composable
fun HomeScreen(
    telemetry: LiveTelemetry,
    compatibility: DeviceCompatibilityReport,
    pipeline: ConnectPipelineState,
    coverage: CoverageIntelligenceState,
    preferences: NetworkPreferences,
    onConnectNow: () -> Unit,
    onApproveFallback: () -> Unit,
    onDismissFallback: () -> Unit,
    onNavigateRoute: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp)
                    .clip(RoundedCornerShape(22.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_orbital_banner_1797166275374),
                    contentDescription = "Smart Orbit LEO Constellation",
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
                                    telemetry.isSimulated -> "SIMULATED SANDBOX"
                                    telemetry.isSatelliteActive -> "DIRECT SATELLITE ACTIVE"
                                    telemetry.isConnected -> "CONNECTED • ${telemetry.networkType.displayName}"
                                    else -> "DISCONNECTED"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (telemetry.isSimulated) TelemetryAmber else if (telemetry.isConnected) TelemetryEmerald else TelemetryAmber,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            color = OrbitalCyan.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "FREE SPONSORED",
                                style = MaterialTheme.typography.labelSmall,
                                color = OrbitalCyan,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "SMART ORBIT INTERNET",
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

        if (telemetry.isSimulated) {
            item { SimulatedBanner() }
        }

        item {
            ConnectNowHeroButton(
                isRunning = pipeline.isRunning,
                isConnected = telemetry.isConnected,
                isSimulated = telemetry.isSimulated,
                arabicLabels = preferences.arabicLabelsEnabled,
                onClick = onConnectNow
            )
        }

        if (pipeline.awaitingFallbackConsent) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    border = BorderStroke(1.5.dp, TelemetryAmber)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Direct Satellite Unavailable — Approve Fallback?",
                            style = MaterialTheme.typography.titleMedium,
                            color = TelemetryAmber
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Your device is classified Tier ${compatibility.tier.code} (${compatibility.tier.label}). Connect via ${pipeline.fallbackCandidateLabel ?: "available terrestrial network"} instead?",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onApproveFallback,
                                modifier = Modifier.testTag("approve_fallback_button")
                            ) {
                                Text("Approve & Connect")
                            }
                            OutlinedButton(onClick = onDismissFallback) {
                                Text("Cancel")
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
                overline = if (preferences.arabicLabelsEnabled) "القياس المباشر" else "LIVE LINK TELEMETRY",
                title = if (preferences.arabicLabelsEnabled) "حالة الشبكة والأداء" else "Real-Time Telemetry"
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        title = "CONNECTION",
                        value = if (telemetry.isConnected) "Online" else "Offline",
                        subtitle = telemetry.connectionSource.displayName,
                        icon = Icons.Filled.CloudDone,
                        accent = if (telemetry.isConnected) TelemetryEmerald else TelemetryAmber,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        title = "NETWORK TYPE",
                        value = telemetry.networkType.displayName,
                        subtitle = telemetry.carrierName,
                        icon = Icons.Filled.CellTower,
                        accent = OrbitalCyan,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        title = "DOWNLOAD",
                        value = "${telemetry.downloadMbps} Mbps",
                        subtitle = "Measured / Link Cap",
                        icon = Icons.Filled.Download,
                        accent = OrbitalCyan,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        title = "UPLOAD",
                        value = "${telemetry.uploadMbps} Mbps",
                        subtitle = "Uplink Estimate",
                        icon = Icons.Filled.Upload,
                        accent = FiveGIndigo,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        title = "LATENCY",
                        value = telemetry.latencyMs?.let { "$it ms" } ?: "-- ms",
                        subtitle = "Loss: ${telemetry.packetLossPercent}%",
                        icon = Icons.Filled.Timer,
                        accent = TelemetryEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        title = "SIGNAL",
                        value = telemetry.signalQualityLabel,
                        subtitle = telemetry.signalDbm?.let { "$it dBm (${telemetry.signalLevelBars}/4)" } ?: "No RF lock",
                        icon = Icons.Filled.SignalCellularAlt,
                        accent = OrbitalCyan,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        title = "SATELLITE",
                        value = when {
                            telemetry.isSimulated -> "SIMULATED"
                            telemetry.isSatelliteActive -> "Active NTN"
                            else -> "Tier ${compatibility.tier.code}"
                        },
                        subtitle = compatibility.tier.label,
                        icon = Icons.Filled.SatelliteAlt,
                        accent = if (telemetry.isSatelliteActive) TelemetryEmerald else TelemetryAmber,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        title = "5G STATUS",
                        value = if (telemetry.is5gVerified) "Verified 5G" else "Not 5G",
                        subtitle = telemetry.activeRadioDetail,
                        icon = Icons.Filled.NetworkCheck,
                        accent = if (telemetry.is5gVerified) TelemetryEmerald else FiveGIndigo,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        title = "DATA USAGE",
                        value = formatBytes(telemetry.dataUsedBytes),
                        subtitle = if (telemetry.isBandwidthConstrained) "Constrained Profile" else "Standard Profile",
                        icon = Icons.Filled.DataUsage,
                        accent = OrbitalCyan,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        title = "COVERAGE",
                        value = if (coverage.hasLocationPermission) "Positioned" else "Sector Ready",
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
                overline = "PLATFORM MODULES (10/10)",
                title = "All Command Centers"
            )
        }

        item {
            val modules = listOf(
                Triple("satellites", "Satellites & NTN", Icons.Filled.SatelliteAlt),
                Triple("fiveg", "ORBIT 5G Engine", Icons.Filled.NetworkCheck),
                Triple("ai", "Orbit AI Manager", Icons.Filled.AutoAwesome),
                Triple("coverage", "Coverage Map", Icons.Filled.Map),
                Triple("speedtest", "Speed Test", Icons.Filled.Speed),
                Triple("devices", "Device Audit", Icons.Filled.Devices),
                Triple("logs", "Connection Logs", Icons.Filled.History),
                Triple("settings", "Network Settings", Icons.Filled.Settings),
                Triple("account", "Account & Security", Icons.Filled.Security)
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
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .height(82.dp)
            .clickable(onClick = onClick)
            .testTag("nav_tile_$label"),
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

@Composable
fun SatelliteScreen(
    telemetry: LiveTelemetry,
    compatibility: DeviceCompatibilityReport,
    providers: List<SatelliteProviderIntegration>,
    simulatedEnabled: Boolean,
    onToggleSimulated: (Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                overline = "SATELLITE CONNECTIVITY ENGINE",
                title = "Direct-to-Device & 3GPP NTN",
                subtitle = "Genuine Android Satellite Framework inspection with carrier-ready adapter interfaces."
            )
        }

        if (telemetry.isSimulated) {
            item { SimulatedBanner() }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CompatibilityTierBadge(tier = compatibility.tier)
                    Text(
                        text = "Handover State: ${telemetry.handoverState.label}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = compatibility.diagnosticSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!compatibility.canActivateDirectSatellite) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = "Direct Satellite Internet Activation is hidden/locked because this device reports Tier ${compatibility.tier.code} (${compatibility.tier.label}). No synthetic satellite connection will be claimed.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TelemetryAmber,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        Surface(
                            color = TelemetryEmerald.copy(alpha = 0.14f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = "Direct Satellite Transport Active via Android Satellite Framework.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TelemetryEmerald,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, TelemetryAmber.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SIMULATED LEO NTN Sandbox",
                            style = MaterialTheme.typography.titleMedium,
                            color = TelemetryAmber
                        )
                        Text(
                            text = "Enable isolated test harness for handover and constrained NTN testing (all records tagged SIMULATED).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = simulatedEnabled,
                        onCheckedChange = onToggleSimulated,
                        modifier = Modifier.testTag("satellite_simulated_switch")
                    )
                }
            }
        }

        item {
            SectionHeader(
                overline = "PROVIDER INTEGRATION ADAPTERS",
                title = "Space & Carrier Interfaces"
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
                                text = if (provider.isLiveConnected) "LIVE" else if (provider.requiresOfficialCredentials) "ADAPTER READY" else "OS API",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (provider.isLiveConnected) TelemetryEmerald else OrbitalCyan,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Text(
                        text = "Tech: ${provider.technology}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Status: ${provider.statusLabel}",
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
fun FiveGScreen(
    telemetry: LiveTelemetry,
    compatibility: DeviceCompatibilityReport,
    onRunProbe: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                overline = "ORBIT 5G ENGINE",
                title = "5G NTN & Terrestrial Performance",
                subtitle = "Strict network verification — 5G is displayed only when confirmed by Android Telephony APIs."
            )
        }

        if (telemetry.isSimulated) {
            item { SimulatedBanner() }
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
                        text = if (telemetry.is5gVerified) "VERIFIED 5G ACTIVE" else "CURRENT LINK: ${telemetry.networkType.displayName}",
                        style = MaterialTheme.typography.titleLarge,
                        color = if (telemetry.is5gVerified) TelemetryEmerald else OrbitalCyan
                    )
                    Text(
                        text = "5G Hardware Support: ${if (compatibility.supports5gHardware) "Supported" else "Not Reported"} • NTN Support: ${if (compatibility.supportsNtn) "Capable" else "Terrestrial Only"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = "Radio Detail: ${telemetry.activeRadioDetail}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Button(
                        onClick = onRunProbe,
                        modifier = Modifier.testTag("fiveg_probe_button")
                    ) {
                        Text("Measure RTT & Packet Loss")
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        title = "LATENCY (RTT)",
                        value = telemetry.latencyMs?.let { "$it ms" } ?: "-- ms",
                        subtitle = "Target 5G: < 25 ms",
                        icon = Icons.Filled.Timer,
                        accent = OrbitalCyan,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        title = "JITTER",
                        value = telemetry.jitterMs?.let { "$it ms" } ?: "-- ms",
                        subtitle = "Packet variance",
                        icon = Icons.Filled.NetworkCheck,
                        accent = FiveGIndigo,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        title = "PACKET LOSS",
                        value = "${telemetry.packetLossPercent}%",
                        subtitle = "4-probe HTTP 204 burst",
                        icon = Icons.Filled.SignalCellularAlt,
                        accent = if (telemetry.packetLossPercent == 0.0) TelemetryEmerald else TelemetryAmber,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        title = "LINK CAPACITY",
                        value = "${telemetry.downloadMbps} Mbps",
                        subtitle = "UL: ${telemetry.uploadMbps} Mbps",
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
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return if (mb >= 1.0) "%.2f MB".format(mb) else "%.0f KB".format(kb)
}
