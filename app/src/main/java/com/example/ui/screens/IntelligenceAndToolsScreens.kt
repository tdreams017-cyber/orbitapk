package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AiNetworkReportDoc
import com.example.model.CoverageIntelligenceState
import com.example.model.LiveTelemetry
import com.example.model.SpeedTestResult
import com.example.ui.components.MetricCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.FiveGIndigo
import com.example.ui.theme.OrbitalCyan
import com.example.ui.theme.TelemetryAmber
import com.example.ui.theme.TelemetryEmerald
import com.example.viewmodel.AiAnalysisUiState
import com.example.viewmodel.AiChatUiState
import com.example.viewmodel.DataUiState

@Composable
fun AiManagerScreen(
    aiAnalysisState: AiAnalysisUiState,
    aiChatState: AiChatUiState,
    savedReports: DataUiState<List<AiNetworkReportDoc>>,
    onRunAnalysis: () -> Unit,
    onAskAdvisor: (String) -> Unit
) {
    var questionText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                overline = "مدير الشبكات الذكي ORBIT AI",
                title = "تحليل الشبكة بالذكاء الاصطناعي",
                subtitle = "يعمل عبر Gemini (Firebase AI Logic) بتحليل قياسات الشبكة الفعلية فقط دون الوصول لمحتوى التصفح أو كلمات المرور."
            )
        }

        item {
            Button(
                onClick = onRunAnalysis,
                enabled = aiAnalysisState !is AiAnalysisUiState.Loading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("ai_analyze_button")
            ) {
                if (aiAnalysisState is AiAnalysisUiState.Loading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("جاري تحليل الشبكة عبر Gemini...")
                } else {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = "تحليل الشبكة بالذكاء الاصطناعي")
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("تشغيل تحليل وتحسين الشبكة الآن")
                }
            }
        }

        item {
            when (aiAnalysisState) {
                AiAnalysisUiState.Idle -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = "اضغط على «تشغيل تحليل وتحسين الشبكة الآن» للحصول على توصيات فورية لاختيار المسار، توفير الطاقة، كشف الأعطال، وجاهزية القمر الصناعي.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                AiAnalysisUiState.Loading -> Unit
                is AiAnalysisUiState.Error -> {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = aiAnalysisState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
                is AiAnalysisUiState.Success -> {
                    val report = aiAnalysisState.report
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, OrbitalCyan.copy(alpha = 0.6f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "تقرير Gemini المباشر",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = OrbitalCyan
                                )
                                Text(
                                    text = "الجودة ${report.healthScore}/100",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TelemetryEmerald,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text("الشبكة الموصى بها: ${report.recommendedNetwork}", style = MaterialTheme.typography.titleMedium)
                            Text("حالة الاستقرار: ${report.anomalyStatus}", style = MaterialTheme.typography.bodyMedium)
                            Text("ملف الطاقة: ${report.powerProfile}", style = MaterialTheme.typography.bodyMedium)
                            Text("نافذة القمر الصناعي: ${report.satelliteWindow}", style = MaterialTheme.typography.bodyMedium)
                            Text("توصية التطبيق: ${report.appOptimizationTip}", style = MaterialTheme.typography.bodyMedium)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(report.summary, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "اسأل مهندس الشبكات الذكي",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = questionText,
                            onValueChange = { questionText = it },
                            placeholder = { Text("مثال: كيف أقلل التأخير أو استهلاك البطارية؟") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ai_question_input"),
                            singleLine = true
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = {
                                val q = questionText.trim()
                                if (q.isNotEmpty()) {
                                    onAskAdvisor(q)
                                    questionText = ""
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("ai_ask_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال السؤال", tint = OrbitalCyan)
                        }
                    }
                    when (aiChatState) {
                        AiChatUiState.Idle -> Unit
                        AiChatUiState.Loading -> CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        is AiChatUiState.Streaming -> Text(aiChatState.text, style = MaterialTheme.typography.bodyMedium)
                        is AiChatUiState.Success -> Text(aiChatState.text, style = MaterialTheme.typography.bodyMedium)
                        is AiChatUiState.Error -> Text(aiChatState.message, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        item {
            SectionHeader(
                overline = "الأرشيف السحابي",
                title = "التقارير المحفوظة"
            )
        }

        when (savedReports) {
            DataUiState.Loading -> item { CircularProgressIndicator() }
            is DataUiState.Error -> item {
                Text(savedReports.message, color = MaterialTheme.colorScheme.error)
            }
            is DataUiState.Success -> {
                if (savedReports.data.isEmpty()) {
                    item {
                        Text(
                            text = "لا توجد تقارير محفوظة بعد. شغّل التحليل أعلاه لحفظ التقرير في السحابة.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(savedReports.data, key = { it.id.ifBlank { it.hashCode().toString() } }) { item ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = item.recommendedNetwork,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = OrbitalCyan
                                    )
                                    Text(
                                        text = "${item.healthScore}/100",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TelemetryEmerald
                                    )
                                }
                                Text(item.summary, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CoverageScreen(
    coverage: CoverageIntelligenceState,
    onRefreshLocation: () -> Unit
) {
    val context = LocalContext.current
    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onRefreshLocation()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                overline = "استخبارات التغطية والموقع",
                title = "الموقع الجغرافي والقطاع اللاسلكي",
                subtitle = "يستخدم الموقع التقريبي بالنظام (GPS / الشبكة) واسم المدينة الفعلي لتحديد التغطية."
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val maxR = size.minDimension * 0.44f
                            listOf(1f, 0.72f, 0.44f).forEach { factor ->
                                drawCircle(
                                    color = OrbitalCyan.copy(alpha = 0.25f),
                                    radius = maxR * factor,
                                    center = center,
                                    style = Stroke(width = 2f)
                                )
                            }
                            drawLine(
                                color = OrbitalCyan.copy(alpha = 0.2f),
                                start = Offset(center.x - maxR, center.y),
                                end = Offset(center.x + maxR, center.y),
                                strokeWidth = 1.5f
                            )
                            drawLine(
                                color = OrbitalCyan.copy(alpha = 0.2f),
                                start = Offset(center.x, center.y - maxR),
                                end = Offset(center.x, center.y + maxR),
                                strokeWidth = 1.5f
                            )
                            drawCircle(
                                color = if (coverage.latitude != null) TelemetryEmerald else TelemetryAmber,
                                radius = 11f,
                                center = center
                            )
                        }
                    }

                    Text("المنطقة: ${coverage.areaLabel}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = coverage.satelliteCoverageStatus,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (coverage.hasLocationPermission) {
                                    onRefreshLocation()
                                } else {
                                    locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                }
                            },
                            modifier = Modifier.testTag("coverage_location_button")
                        ) {
                            Icon(Icons.Filled.LocationOn, contentDescription = "تحديد الموقع")
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (coverage.hasLocationPermission) "تحديث الموقع الفعلي" else "منح إذن الموقع")
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                        ) {
                            Text("إعدادات GPS")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SpeedTestScreen(
    speedResult: SpeedTestResult?,
    isRunning: Boolean,
    telemetry: LiveTelemetry,
    onRunSpeedTest: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                overline = "اختبار السرعة الفعلي",
                title = "قياس التنزيل والرفع والاستجابة",
                subtitle = "ينفّذ فحص DNS حقيقي + 4 حزم RTT + قياس تنزيل ورفع HTTPS فعلي عبر الشبكة المربوطة."
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val dl = speedResult?.downloadMbps ?: telemetry.downloadMbps
                    val sweep = ((dl / 150.0).coerceIn(0.05, 1.0) * 240.0).toFloat()
                    Box(
                        modifier = Modifier.size(190.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawArc(
                                color = Color(0xFF1D2A47),
                                startAngle = 150f,
                                sweepAngle = 240f,
                                useCenter = false,
                                style = Stroke(width = 18f, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = OrbitalCyan,
                                startAngle = 150f,
                                sweepAngle = sweep,
                                useCenter = false,
                                style = Stroke(width = 18f, cap = StrokeCap.Round)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "%.1f".format(dl),
                                style = MaterialTheme.typography.displayLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Mbps تنزيل",
                                style = MaterialTheme.typography.labelMedium,
                                color = OrbitalCyan
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onRunSpeedTest,
                        enabled = !isRunning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("run_speed_test_button")
                    ) {
                        if (isRunning) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("جاري القياس الفعلي...")
                        } else {
                            Icon(Icons.Filled.Speed, contentDescription = "بدء اختبار السرعة")
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("بدء اختبار السرعة والاستجابة الفعلي")
                        }
                    }
                }
            }
        }

        if (speedResult != null) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricCard(
                            title = "سرعة التنزيل",
                            value = "${speedResult.downloadMbps} Mbps",
                            subtitle = speedResult.networkTypeLabel,
                            icon = Icons.Filled.Speed,
                            accent = OrbitalCyan,
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            title = "سرعة الرفع",
                            value = "${speedResult.uploadMbps} Mbps",
                            subtitle = speedResult.probeEndpoint,
                            icon = Icons.Filled.Speed,
                            accent = FiveGIndigo,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricCard(
                            title = "متوسط الاستجابة RTT",
                            value = "${speedResult.latencyMs} ms",
                            subtitle = "DNS: ${speedResult.dnsLatencyMs} ms • تذبذب: ${speedResult.jitterMs} ms",
                            icon = Icons.Filled.Speed,
                            accent = TelemetryEmerald,
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            title = "فقدان الحزم",
                            value = "${speedResult.packetLossPercent}%",
                            subtitle = "فحص فعلي موثّق",
                            icon = Icons.Filled.Speed,
                            accent = if (speedResult.packetLossPercent == 0.0) TelemetryEmerald else TelemetryAmber,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
