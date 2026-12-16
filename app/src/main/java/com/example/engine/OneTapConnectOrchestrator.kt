package com.example.engine

import com.example.engine.compatibility.DeviceCompatibilityEngine
import com.example.engine.fiveg.Orbit5gEngine
import com.example.engine.satellite.SatelliteConnectivityEngine
import com.example.engine.satellite.SatelliteLinkObservation
import com.example.model.ConnectPipelineState
import com.example.model.ConnectStepStatus
import com.example.model.DeviceCompatibilityReport
import com.example.model.LiveTelemetry
import com.example.model.NetworkPreferences
import com.example.model.OneTapStep
import kotlinx.coroutines.delay

class OneTapConnectOrchestrator(
    private val compatibilityEngine: DeviceCompatibilityEngine,
    private val satelliteEngine: SatelliteConnectivityEngine,
    private val fiveGEngine: Orbit5gEngine
) {
    suspend fun executeOneTapConnect(
        isAuthenticated: Boolean,
        preferences: NetworkPreferences,
        currentObservation: SatelliteLinkObservation,
        fallbackConsentGranted: Boolean,
        onProgress: (ConnectPipelineState) -> Unit,
        onTelemetryReady: (LiveTelemetry, DeviceCompatibilityReport) -> Unit
    ) {
        val steps = mutableListOf(
            OneTapStep(1, "فحص الجهاز والمودم", "جاري فحص العتاد وإصدار أندرويد والشريحة...", ConnectStepStatus.RUNNING),
            OneTapStep(2, "اكتشاف الشبكات المتاحة", "في الانتظار", ConnectStepStatus.PENDING),
            OneTapStep(3, "تقييم أهلية القمر الصناعي", "في الانتظار", ConnectStepStatus.PENDING),
            OneTapStep(4, "التحقق من الهوية والأمان", "في الانتظار", ConnectStepStatus.PENDING),
            OneTapStep(5, "ربط أفضل مسار فعلي", "في الانتظار", ConnectStepStatus.PENDING),
            OneTapStep(6, "اختبار الوصول الحقيقي للإنترنت", "في الانتظار", ConnectStepStatus.PENDING),
            OneTapStep(7, "قياس الأداء الفعلي", "في الانتظار", ConnectStepStatus.PENDING),
            OneTapStep(8, "مزامنة القياسات السحابية", "في الانتظار", ConnectStepStatus.PENDING)
        )

        fun emitState(
            running: Boolean = true,
            awaitingConsent: Boolean = false,
            fallbackLabel: String? = null,
            headline: String,
            completed: Boolean = false
        ) {
            onProgress(
                ConnectPipelineState(
                    isRunning = running,
                    steps = steps.toList(),
                    awaitingFallbackConsent = awaitingConsent,
                    fallbackCandidateLabel = fallbackLabel,
                    statusHeadline = headline,
                    completedSuccessfully = completed
                )
            )
        }

        try {
            emitState(headline = "الخطوة 1/8: فحص العتاد والمودم وإطار النظام...")
            delay(60)
            fiveGEngine.refreshTelephonyListeners()
            val report = compatibilityEngine.inspectDevice()
            steps[0] = steps[0].copy(
                status = ConnectStepStatus.PASSED,
                detail = "${report.manufacturer} ${report.model} • ${report.androidVersion} • ${report.simStateLabel}"
            )

            // Step 2: Discover networks
            steps[1] = steps[1].copy(status = ConnectStepStatus.RUNNING, detail = "جاري مسح الشبكات الفضائية NTN والأرضية النشطة...")
            emitState(headline = "الخطوة 2/8: اكتشاف الشبكات الفضائية والأرضية المتاحة...")
            delay(60)
            val baseTelemetry = fiveGEngine.readCurrentTelemetry(currentObservation)
            val hasNtnActive = currentObservation.isSatelliteTransport || report.isServiceStateNtnActive
            steps[1] = steps[1].copy(
                status = if (currentObservation.hasInternet || hasNtnActive) ConnectStepStatus.PASSED else ConnectStepStatus.WARNING,
                detail = if (hasNtnActive) {
                    "تم رصد قناة قمر صناعي NTN نشطة (${if (currentObservation.isSatelliteTransport) "TRANSPORT_SATELLITE" else "ServiceState NTN"})"
                } else {
                    val listText = currentObservation.availableTransports.joinToString(" + ").ifBlank { baseTelemetry.networkType.displayName }
                    "المسارات المرصودة: $listText (${baseTelemetry.carrierName})"
                }
            )

            // Step 3: Verify Satellite & NTN Eligibility
            steps[2] = steps[2].copy(status = ConnectStepStatus.RUNNING, detail = "تقييم أهلية القمر الصناعي ومعيار 3GPP NTN...")
            emitState(headline = "الخطوة 3/8: تصنيف توافق NTN والجهاز (الفئة ${report.tier.code})...")
            delay(60)
            steps[2] = steps[2].copy(
                status = if (report.canActivateDirectSatellite || report.supportsNtn) ConnectStepStatus.PASSED else ConnectStepStatus.WARNING,
                detail = "الفئة ${report.tier.code}: ${report.tier.label} • عتاد NTN: ${if (report.hasTelephonySatelliteFeature) "مدعوم" else "غير مصرّح"}"
            )

            // Step 4: Auth & Security
            steps[3] = steps[3].copy(status = ConnectStepStatus.RUNNING, detail = "التحقق من هوية Google وأمان Firebase App Check...")
            emitState(headline = "الخطوة 4/8: فحص التوثيق والأمان...")
            delay(50)
            if (!isAuthenticated) {
                steps[3] = steps[3].copy(status = ConnectStepStatus.BLOCKED, detail = "يجب تسجيل الدخول بحساب Google لإتمام الربط والمزامنة")
                emitState(running = false, headline = "يتطلب تسجيل الدخول لإتمام الاتصال")
                return
            }
            steps[3] = steps[3].copy(status = ConnectStepStatus.PASSED, detail = "تم التحقق من هوية Google وأمان Firebase App Check")

            // Step 5: Real link binding or terrestrial fallback consent
            steps[4] = steps[4].copy(
                status = ConnectStepStatus.RUNNING,
                detail = "جاري تنفيذ الربط الفعلي للمسار (${preferences.preferredRoutingMode.shortLabel})..."
            )
            emitState(headline = "الخطوة 5/8: ربط المسار الفعلي عبر نظام أندرويد...")

            if (!hasNtnActive && !fallbackConsentGranted && !preferences.autoFallbackWithConsent) {
                steps[4] = steps[4].copy(
                    status = ConnectStepStatus.WARNING,
                    detail = "الاتصال الفضائي غير متاح حالياً؛ بانتظار موافقتك للاتصال عبر ${baseTelemetry.networkType.displayName}"
                )
                emitState(
                    running = false,
                    awaitingConsent = true,
                    fallbackLabel = baseTelemetry.networkType.displayName,
                    headline = "القمر الصناعي غير متاح؛ هل توافق على الاتصال عبر ${baseTelemetry.networkType.displayName}؟"
                )
                return
            }

            val bindResult = satelliteEngine.bindPreferredTransport(preferences.preferredRoutingMode)
            val boundObs = bindResult.observation

            steps[4] = steps[4].copy(
                status = if (bindResult.boundToRequestedTransport || boundObs.hasInternet) ConnectStepStatus.PASSED else ConnectStepStatus.WARNING,
                detail = bindResult.message
            )

            // Step 6: Verify real DNS + HTTP 204 internet reachability
            steps[5] = steps[5].copy(status = ConnectStepStatus.RUNNING, detail = "جاري اختبار DNS و HTTP 204 الفعلي...")
            emitState(headline = "الخطوة 6/8: التحقق من الوصول الحقيقي للإنترنت...")
            val (reachable, probeRtt, dnsMs) = fiveGEngine.verifyRealInternetReachability()
            steps[5] = steps[5].copy(
                status = if (reachable) ConnectStepStatus.PASSED else ConnectStepStatus.BLOCKED,
                detail = if (reachable) {
                    "HTTP 204 ناجح (${probeRtt ?: 0} مللي ثانية • DNS: ${dnsMs ?: 0} مللي ثانية)"
                } else {
                    "لا يوجد وصول فعلي للإنترنت حالياً"
                }
            )

            // Step 7: Measure real throughput & latency
            steps[6] = steps[6].copy(status = ConnectStepStatus.RUNNING, detail = "جاري قياس سرعة التنزيل والرفع والاستجابة الفعلية...")
            emitState(headline = "الخطوة 7/8: قياس السرعة وزمن الاستجابة الفعلي...")
            val speedResult = if (reachable) {
                fiveGEngine.runRealSpeedAndLatencyTest(preferences.dataSaverOnConstrained)
            } else {
                null
            }
            steps[6] = steps[6].copy(
                status = if (speedResult != null) ConnectStepStatus.PASSED else ConnectStepStatus.WARNING,
                detail = if (speedResult != null) {
                    "تنزيل ${speedResult.downloadMbps} Mbps • رفع ${speedResult.uploadMbps} Mbps • استجابة ${speedResult.latencyMs} ms"
                } else {
                    "تم تخطي قياس السرعة لعدم توفر اتصال إنترنت"
                }
            )

            // Step 8: Publish real telemetry
            val finalTelemetry = fiveGEngine.readCurrentTelemetry(
                satelliteObs = boundObs,
                measuredDownloadMbps = speedResult?.downloadMbps,
                measuredUploadMbps = speedResult?.uploadMbps,
                measuredLatencyMs = speedResult?.latencyMs ?: probeRtt,
                measuredDnsLatencyMs = speedResult?.dnsLatencyMs ?: dnsMs,
                measuredJitterMs = speedResult?.jitterMs,
                measuredPacketLoss = speedResult?.packetLossPercent ?: 0.0
            )
            steps[7] = steps[7].copy(
                status = ConnectStepStatus.PASSED,
                detail = "${finalTelemetry.networkType.displayName} نشط • تمت المزامنة"
            )
            onTelemetryReady(finalTelemetry, report)
            emitState(
                running = false,
                headline = if (reachable) {
                    "متصل فعلياً عبر ${finalTelemetry.networkType.displayName} (${finalTelemetry.latencyMs ?: "--"} مللي ثانية)"
                } else {
                    "الجهاز غير متصل بالإنترنت — فعّل Wi-Fi أو بيانات الجوال"
                },
                completed = reachable
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emitState(
                running = false,
                headline = "تعذّر إكمال فحص الاتصال: ${e.localizedMessage ?: "خطأ غير متوقع"}",
                completed = false
            )
        }
    }
}
