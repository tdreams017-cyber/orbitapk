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
                overline = "محرك توافق الأجهزة",
                title = "فحص العتاد والمودم الفعلي",
                subtitle = "يصنّف الجهاز إلى الفئات A–E بناءً على الفحص الحقيقي للنظام والمودم والشريحة."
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
                    SpecRow("نظام التشغيل", compatibility.androidVersion)
                    SpecRow("العتاد / المعالج", "${compatibility.hardware} • ${compatibility.abis.firstOrNull() ?: "غير متاح"}")
                    SpecRow("المودم الخلوي", if (compatibility.hasCellularTelephony) "متوفر" else "غير متوفر")
                    SpecRow("حالة شريحة SIM", compatibility.simStateLabel)
                    SpecRow("بيانات الجوال", if (compatibility.mobileDataEnabled) "مفعّلة" else "معطّلة / غير مقروءة")
                    SpecRow("دعم مودم 5G", if (compatibility.supports5gHardware) "مدعوم" else "غير متوفر")
                    SpecRow("إطار أندرويد الفضائي", if (compatibility.supportsAndroidSatelliteFramework) "جاهز (API 35+)" else "غير متاح (< API 35)")
                    SpecRow("قدرة NTN", if (compatibility.supportsNtn) "مدعوم بالنظام" else "أرضي فقط")
                    SpecRow("المشغّل / PLMN", "${compatibility.carrierName} (${compatibility.carrierPlmn})")
                    SpecRow("النطاقات المدعومة", compatibility.supportedBandsSummary)

                    if (compatibility.oemRestrictions.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("ملاحظات النظام والأذونات:", style = MaterialTheme.typography.labelMedium, color = TelemetryAmber)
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
                            Icon(Icons.Filled.Refresh, contentDescription = "إعادة فحص الجهاز")
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("إعادة الفحص والمزامنة")
                        }
                        OutlinedButton(
                            onClick = {
                                phonePermissionLauncher.launch(Manifest.permission.READ_PHONE_STATE)
                            }
                        ) {
                            Text("منح إذن فحص المودم")
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(
                overline = "الأسطول المتزامن",
                title = "الأجهزة المفحوصة في السحابة"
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
                                    text = "الفئة ${device.compatibilityTier}",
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
                overline = "سجل الاتصالات الفعلي",
                title = "القياسات وحالات التسليم",
                subtitle = "سجلات فورية محفوظة في Firestore ومقيدة حصراً بحسابك."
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
                                text = "لا توجد سجلات اتصال بعد. اضغط «اتصل الآن» في الرئيسية أو شغّل اختبار السرعة لتسجيل القياسات الفعلية.",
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
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(log.networkType, style = MaterialTheme.typography.titleMedium)
                                    Text(log.connectionSource, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = "تنزيل ${log.downloadMbps} Mbps • رفع ${log.uploadMbps} Mbps • استجابة ${log.latencyMs} ms • الفئة ${log.compatibilityTier}",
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
                                    Icon(Icons.Filled.Delete, contentDescription = "حذف السجل", tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
    onToggleDarkTheme: (Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                overline = "تفضيلات الشبكة",
                title = "إعدادات الاتصال والخصوصية",
                subtitle = "تُحفظ محلياً عبر Jetpack DataStore وتتم مزامنتها مع ملفك الأمني."
            )
        }

        item {
            SettingSwitchCard(
                title = "موفر البيانات على الشبكات المقيدة",
                subtitle = "تقليل حجم حزم الاختبار وضغط الطلبات على روابط الأقمار الصناعية المقيدة.",
                checked = preferences.dataSaverOnConstrained,
                onCheckedChange = onToggleDataSaver,
                tag = "setting_data_saver"
            )
        }
        item {
            SettingSwitchCard(
                title = "الحفاظ على بطارية المودم",
                subtitle = "تقليل تكرار الفحوصات الخلفية لإطالة عمر البطارية.",
                checked = preferences.batteryConservationMode,
                onCheckedChange = onToggleBatteryConservation,
                tag = "setting_battery"
            )
        }
        item {
            SettingSwitchCard(
                title = "التحويل التلقائي للشبكة الأرضية (بموافقة مسبقة)",
                subtitle = "الاتصال التلقائي بشبكة 5G أو 4G أو Wi-Fi الفعلية عند عدم توفر قمر صناعي.",
                checked = preferences.autoFallbackWithConsent,
                onCheckedChange = onToggleAutoFallback,
                tag = "setting_auto_fallback"
            )
        }
        item {
            SettingSwitchCard(
                title = "إخفاء هوية القياسات عن الذكاء الاصطناعي",
                subtitle = "حذف اسم المشغّل ومعرّفات الجهاز قبل إرسال القياسات لمحرك Gemini.",
                checked = preferences.anonymizeTelemetry,
                onCheckedChange = onToggleAnonymize,
                tag = "setting_anonymize"
            )
        }
        item {
            SettingSwitchCard(
                title = "الوضع الليلي العميق",
                subtitle = "واجهة فضائية عالية التباين لراحة العين وتوفير طاقة الشاشة.",
                checked = preferences.darkTheme,
                onCheckedChange = onToggleDarkTheme,
                tag = "setting_dark_theme"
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
                overline = "الحساب والأمان والبنية التحتية",
                title = "نموذج الثقة الصفرية والوصول المجاني"
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(userDisplayName ?: "مشغّل أوربت", style = MaterialTheme.typography.titleLarge)
                    Text(userEmail ?: "حساب Google موثّق", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("المعرّف UID: $userId", style = MaterialTheme.typography.labelMedium, color = OrbitalCyan)
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = onSignOut,
                        colors = ButtonDefaults.buttonColors(containerColor = TelemetryCrimson),
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "تسجيل الخروج")
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("تسجيل الخروج")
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
                        text = "بنية الاتصال المجانية للمستخدم (0$ اشتراك)",
                        style = MaterialTheme.typography.labelMedium,
                        color = TelemetryEmerald
                    )
                    Text(
                        text = "• لا توجد رسوم اشتراك شهرية على المستخدم النهائي.\n" +
                            "• التمويل عبر منح الاتصال الشامل، وشراكات التغطية المجانية مع المشغّلين (Zero-Rating)، وحصص المؤسسات المدعومة.\n" +
                            "• فصل واضح بين: البنية السحابية (Google Cloud / Firebase) والقطاع الفضائي (AST SpaceMobile / Starlink D2C) ومشغّلي الاتصالات وواجهات أندرويد.",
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
                        Icon(Icons.Filled.Security, contentDescription = "حالة الأمان", tint = OrbitalCyan)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("ضمانات الخصوصية والأمان", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "• تشفير TLS 1.3 والتحقق عبر Firebase App Check.\n" +
                            "• عدم جمع محتوى التصفح أو كلمات مرور شبكات Wi-Fi نهائياً.\n" +
                            "• عدم تضمين أي مفاتيح أو أسرار فضائية حساسة داخل التطبيق.\n" +
                            "• سجل تدقيق أمني غير قابل للتعديل مقيد بمعرّف حسابك فقط.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            SectionHeader(
                overline = "سجل التدقيق الأمني",
                title = "أحداث الأمان والمصادقة"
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
