package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ConnectionLogDoc
import com.example.data.RegisteredDeviceDoc
import com.example.data.SecurityAuditEventDoc
import com.example.model.DeviceCompatibilityReport
import com.example.model.NetworkPreferences
import com.example.ui.components.CompatibilityTierBadge
import com.example.ui.components.SectionHeader
import com.example.ui.theme.OrbitalCyan
import com.example.ui.theme.TelemetryAmber
import com.example.ui.theme.TelemetryCrimson
import com.example.ui.theme.TelemetryEmerald
import com.example.viewmodel.DataUiState

@Composable
fun DevicesScreen(
    compatibility: DeviceCompatibilityReport,
    registeredDevices: DataUiState<List<RegisteredDeviceDoc>>,
    onRescanDevice: () -> Unit
) {
    val phonePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onRescanDevice()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                overline = "DEVICE COMPATIBILITY ENGINE",
                title = "Hardware & Modem Audit",
                subtitle = "Classifies smartphones into Tiers A–E based on real Android OS, baseband, carrier, and SatelliteManager checks."
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompatibilityTierBadge(tier = compatibility.tier)
                    Text(
                        text = "${compatibility.manufacturer} ${compatibility.model}",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = compatibility.diagnosticSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SpecRow("Android OS", compatibility.androidVersion)
                    SpecRow("Hardware / ABI", "${compatibility.hardware} • ${compatibility.abis.firstOrNull() ?: "N/A"}")
                    SpecRow("Cellular Baseband", if (compatibility.hasCellularTelephony) "Present" else "Absent")
                    SpecRow("5G Modem Support", if (compatibility.supports5gHardware) "Supported" else "Not Reported")
                    SpecRow("Android Satellite Framework", if (compatibility.supportsAndroidSatelliteFramework) "API 35+ Ready" else "Unavailable (< API 35)")
                    SpecRow("NTN Capability", if (compatibility.supportsNtn) "Capable" else "Terrestrial Only")
                    SpecRow("Carrier / PLMN", "${compatibility.carrierName} (${compatibility.carrierPlmn})")
                    SpecRow("Bands", compatibility.supportedBandsSummary)

                    if (compatibility.oemRestrictions.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("OEM / Permission Findings:", style = MaterialTheme.typography.labelMedium, color = TelemetryAmber)
                        compatibility.oemRestrictions.forEach { restriction ->
                            Text("• $restriction", style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onRescanDevice,
                            modifier = Modifier.testTag("rescan_device_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Rescan Device")
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Rescan & Sync")
                        }
                        OutlinedButton(
                            onClick = {
                                phonePermissionLauncher.launch(Manifest.permission.READ_PHONE_STATE)
                            }
                        ) {
                            Text("Inspect Modem")
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(
                overline = "SYNCED FLEET",
                title = "Audited Devices (Cloud)"
            )
        }

        when (registeredDevices) {
            DataUiState.Loading -> item { CircularProgressIndicator() }
            is DataUiState.Error -> item {
                Text(registeredDevices.message, color = MaterialTheme.colorScheme.error)
            }
            is DataUiState.Success -> {
                items(registeredDevices.data, key = { it.id.ifBlank { it.deviceModel } }) { device ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${device.manufacturer} ${device.deviceModel}", style = MaterialTheme.typography.titleMedium)
                                Text("${device.androidVersion} • ${device.carrierName}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Surface(
                                color = OrbitalCyan.copy(alpha = 0.16f),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = "Tier ${device.compatibilityTier}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = OrbitalCyan,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LogsScreen(
    logsState: DataUiState<List<ConnectionLogDoc>>,
    onDeleteLog: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                overline = "CONNECTION HISTORY",
                title = "Telemetry & Handover Logs",
                subtitle = "Real-time Firestore records scoped strictly to your authenticated Google UID."
            )
        }

        when (logsState) {
            DataUiState.Loading -> item { CircularProgressIndicator() }
            is DataUiState.Error -> item {
                Text(logsState.message, color = MaterialTheme.colorScheme.error)
            }
            is DataUiState.Success -> {
                if (logsState.data.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = "No connection logs yet. Tap CONNECT NOW on Home or run a Speed Test to record telemetry.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(logsState.data, key = { it.id.ifBlank { it.hashCode().toString() } }) { log ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(
                                1.dp,
                                if (log.simulated) TelemetryAmber.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(log.networkType, style = MaterialTheme.typography.titleMedium)
                                        if (log.simulated) {
                                            Text(
                                                text = "SIMULATED",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TelemetryAmber
                                            )
                                        }
                                    }
                                    Text(log.connectionSource, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = "DL ${log.downloadMbps} Mbps • UL ${log.uploadMbps} Mbps • RTT ${log.latencyMs} ms • Tier ${log.compatibilityTier}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = OrbitalCyan
                                    )
                                    if (log.handoverSummary.isNotBlank()) {
                                        Text(log.handoverSummary, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                                IconButton(
                                    onClick = { onDeleteLog(log.id) },
                                    modifier = Modifier.testTag("delete_log_${log.id}")
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete log entry", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    preferences: NetworkPreferences,
    onToggleDataSaver: (Boolean) -> Unit,
    onToggleBatteryConservation: (Boolean) -> Unit,
    onToggleAutoFallback: (Boolean) -> Unit,
    onToggleAnonymize: (Boolean) -> Unit,
    onToggleSimulated: (Boolean) -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onToggleArabicLabels: (Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                overline = "NETWORK PREFERENCES",
                title = "Connection & Privacy Controls",
                subtitle = "Persisted locally via Jetpack DataStore and synced to your security profile."
            )
        }

        item {
            SettingSwitchCard(
                title = "Constrained Satellite Data Saver",
                subtitle = "Burst transfers and compress payloads on bandwidth-constrained NTN links.",
                checked = preferences.dataSaverOnConstrained,
                onCheckedChange = onToggleDataSaver,
                tag = "setting_data_saver"
            )
        }
        item {
            SettingSwitchCard(
                title = "Modem Battery Conservation",
                subtitle = "Reduce background telemetry probe frequency to preserve device battery.",
                checked = preferences.batteryConservationMode,
                onCheckedChange = onToggleBatteryConservation,
                tag = "setting_battery"
            )
        }
        item {
            SettingSwitchCard(
                title = "Auto-Fallback to Terrestrial (with Consent)",
                subtitle = "Automatically connect to verified 5G/4G/Wi-Fi when satellite is unavailable.",
                checked = preferences.autoFallbackWithConsent,
                onCheckedChange = onToggleAutoFallback,
                tag = "setting_auto_fallback"
            )
        }
        item {
            SettingSwitchCard(
                title = "Anonymize AI Telemetry",
                subtitle = "Strip carrier/device identifiers before sending metrics to Orbit AI Manager.",
                checked = preferences.anonymizeTelemetry,
                onCheckedChange = onToggleAnonymize,
                tag = "setting_anonymize"
            )
        }
        item {
            SettingSwitchCard(
                title = "SIMULATED Satellite Sandbox Mode",
                subtitle = "Test NTN handover and constrained bandwidth behavior (always marked SIMULATED).",
                checked = preferences.simulatedSandboxEnabled,
                onCheckedChange = onToggleSimulated,
                tag = "setting_simulated"
            )
        }
        item {
            SettingSwitchCard(
                title = "Deep Orbital Dark Theme",
                subtitle = "High-contrast obsidian aerospace UI palette.",
                checked = preferences.darkTheme,
                onCheckedChange = onToggleDarkTheme,
                tag = "setting_dark_theme"
            )
        }
        item {
            SettingSwitchCard(
                title = "Bilingual Arabic Action Labels",
                subtitle = "Display Arabic labels alongside English aerospace telemetry.",
                checked = preferences.arabicLabelsEnabled,
                onCheckedChange = onToggleArabicLabels,
                tag = "setting_arabic_labels"
            )
        }
    }
}

@Composable
fun AccountScreen(
    userEmail: String?,
    userDisplayName: String?,
    userId: String,
    auditEvents: DataUiState<List<SecurityAuditEventDoc>>,
    onSignOut: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                overline = "ACCOUNT, SECURITY & INFRASTRUCTURE",
                title = "Zero-Trust & Free Access Model"
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(userDisplayName ?: "Orbit Operator", style = MaterialTheme.typography.titleLarge)
                    Text(userEmail ?: "Google Authenticated Account", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("UID: $userId", style = MaterialTheme.typography.labelMedium, color = OrbitalCyan)
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = onSignOut,
                        colors = ButtonDefaults.buttonColors(containerColor = TelemetryCrimson),
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign Out")
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sign Out")
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "FREE CONNECTIVITY INFRASTRUCTURE ($0 USER SUBSCRIPTION)",
                        style = MaterialTheme.typography.labelMedium,
                        color = TelemetryEmerald
                    )
                    Text(
                        text = "• No consumer subscription fees.\n" +
                            "• Funded via Universal Connectivity Grants, NGO/Public-Sector Sponsorships, MNO Zero-Rating Agreements, and Sponsored Enterprise Data Pools.\n" +
                            "• Strict separation: Cloud Control Plane (Google Cloud Run / GKE / BigQuery / Firebase) vs Space Segment (LEO Constellations / AST SpaceMobile / Starlink D2C) vs Telecom Carriers vs Android Satellite APIs.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Security, contentDescription = "Security Posture", tint = OrbitalCyan)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Zero-Trust Privacy Guarantees", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "• TLS 1.3 transport encryption & Firebase App Check attestation.\n" +
                            "• Zero collection of browsing traffic content or Wi-Fi passwords.\n" +
                            "• No Cloud/Satellite API keys embedded inside APK.\n" +
                            "• Immutable Firestore security audit trail scoped to owner UID.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            SectionHeader(
                overline = "IMMUTABLE AUDIT TRAIL",
                title = "Security & Auth Events"
            )
        }

        when (auditEvents) {
            DataUiState.Loading -> item { CircularProgressIndicator() }
            is DataUiState.Error -> item {
                Text(auditEvents.message, color = MaterialTheme.colorScheme.error)
            }
            is DataUiState.Success -> {
                items(auditEvents.data, key = { it.id.ifBlank { it.hashCode().toString() } }) { evt ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(evt.eventType, style = MaterialTheme.typography.labelMedium, color = OrbitalCyan)
                                Text(evt.detail, style = MaterialTheme.typography.bodyMedium)
                            }
                            Text(
                                text = evt.severity,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (evt.severity == "WARN") TelemetryAmber else TelemetryEmerald,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpecRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun SettingSwitchCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.testTag(tag)
            )
        }
    }
}
