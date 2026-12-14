package com.example.ai

import android.util.Log
import com.example.model.DeviceCompatibilityReport
import com.example.model.LiveTelemetry
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class AiOptimizationReport(
    val recommendedNetwork: String,
    val healthScore: Int,
    val anomalyStatus: String,
    val powerProfile: String,
    val satelliteWindow: String,
    val appOptimizationTip: String,
    val summary: String
)

class OrbitAiNetworkManager {

    private val reportSchema = Schema.obj(
        properties = mapOf(
            "recommendedNetwork" to Schema.string(description = "أفضل شبكة أو مسار اتصال موصى به باللغة العربية"),
            "healthScore" to Schema.integer(description = "تقييم جودة الاتصال من 0 إلى 100"),
            "anomalyStatus" to Schema.string(description = "حالة الأعطال أو الازدحام أو سليم باللغة العربية"),
            "powerProfile" to Schema.string(description = "وضع الطاقة الموصى به للمودم باللغة العربية"),
            "satelliteWindow" to Schema.string(description = "تقييم جاهزية القمر الصناعي NTN باللغة العربية"),
            "appOptimizationTip" to Schema.string(description = "نصيحة عملية لتحسين الأداء والبيانات باللغة العربية"),
            "summary" to Schema.string(description = "ملخص هندسي دقيق باللغة العربية لحالة الشبكة والخطوات التالية")
        )
    )

    private val systemPrompt = content {
        text(
            "أنت مدير الشبكات الذكي (ORBIT AI) داخل منصة سمارت أوربت للإنترنت الفضائي وشبكات 5G. " +
                "حلّل فقط قياسات الشبكة الفعلية المجهولة الهوية وبيانات توافق الجهاز. " +
                "التزم تماماً بالصدق التقني: لا تدّعِ وجود اتصال قمر صناعي فعلي إذا كان العتاد أو المشغّل لا يدعمه حالياً. " +
                "أجب دائماً باللغة العربية الفصحى التقنية الواضحة والدقيقة."
        )
    }

    private fun structuredConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = reportSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun textConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryStructuredModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = structuredConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackStructuredModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = structuredConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private val primaryTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = textConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = textConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(message) ||
                TRANSIENT_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Gemini model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary Gemini model transient failure; failing over to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun analyzeNetworkTelemetry(
        telemetry: LiveTelemetry,
        compatibility: DeviceCompatibilityReport,
        anonymizeTelemetry: Boolean
    ): AiOptimizationReport {
        val carrierContext = if (anonymizeTelemetry) "مشغّل محجوب للخصوصية" else compatibility.carrierName
        val prompt = """
            حلّل قياسات الشبكة الفعلية التالية وأصدر تقريراً هندسياً باللغة العربية بالكامل:
            - نوع الشبكة النشطة: ${telemetry.networkType.displayName}
            - مصدر الاتصال: ${telemetry.connectionSource.displayName}
            - إنترنت موثّق فعلياً: ${telemetry.isValidatedInternet}
            - واجهة الشبكة: ${telemetry.interfaceName} (MTU=${telemetry.mtu ?: -1})
            - حالة DNS: ${telemetry.privateDnsStatus} (زمن DNS=${telemetry.dnsLatencyMs ?: -1} ms)
            - نطاق ترددي مقيد: ${telemetry.isBandwidthConstrained}
            - اتصال 5G موثّق: ${telemetry.is5gVerified}
            - قمر صناعي فعلي نشط: ${telemetry.isSatelliteActive}
            - سرعة التنزيل Mbps: ${telemetry.downloadMbps}
            - سرعة الرفع Mbps: ${telemetry.uploadMbps}
            - زمن الاستجابة RTT ms: ${telemetry.latencyMs ?: -1}
            - التذبذب Jitter ms: ${telemetry.jitterMs ?: -1}
            - فقدان الحزم %: ${telemetry.packetLossPercent}
            - قوة الإشارة dBm: ${telemetry.signalDbm ?: 0} (${telemetry.signalQualityLabel})
            - فئة الجهاز: ${compatibility.tier.code} (${compatibility.tier.label})
            - يدعم عتاد 5G: ${compatibility.supports5gHardware}
            - يدعم إطار أندرويد للأقمار الصناعية: ${compatibility.supportsAndroidSatelliteFramework}
            - سياق المشغّل: $carrierContext
        """.trimIndent()

        val jsonString = runWithFallback(primaryStructuredModel, fallbackStructuredModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("أعاد محرك Gemini استجابة فارغة.")
        }

        val obj = JSONObject(jsonString)
        return AiOptimizationReport(
            recommendedNetwork = obj.optString("recommendedNetwork", telemetry.networkType.displayName),
            healthScore = obj.optInt("healthScore", 75).coerceIn(0, 100),
            anomalyStatus = obj.optString("anomalyStatus", "الحالة طبيعية ومستقرة"),
            powerProfile = obj.optString("powerProfile", "وضع الطاقة المتوازن"),
            satelliteWindow = obj.optString("satelliteWindow", "بانتظار توفر إشارة NTN من المشغّل"),
            appOptimizationTip = obj.optString("appOptimizationTip", "استمر على المسار الأرضي النشط لتحقيق أقل تأخير."),
            summary = obj.optString("summary", "تم تحليل القياسات الفعلية للشبكة بنجاح.")
        )
    }

    suspend fun streamEngineeringAdvice(
        question: String,
        telemetry: LiveTelemetry,
        compatibility: DeviceCompatibilityReport,
        onChunk: (String) -> Unit
    ): String {
        val prompt = """
            بيانات الاتصال الفعلية الحالية:
            الشبكة=${telemetry.networkType.displayName}، المصدر=${telemetry.connectionSource.displayName}،
            الواجهة=${telemetry.interfaceName}، التنزيل=${telemetry.downloadMbps} Mbps، الرفع=${telemetry.uploadMbps} Mbps،
            الاستجابة=${telemetry.latencyMs ?: -1} ms، فقدان الحزم=${telemetry.packetLossPercent}%،
            فئة الجهاز=${compatibility.tier.code} (${compatibility.tier.label}).
            
            سؤال المستخدم (أجب بالعربية بوضوح ودقة):
            $question
        """.trimIndent()

        return runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }

    private companion object {
        const val TAG = "OrbitAiManager"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L
        val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }
}
