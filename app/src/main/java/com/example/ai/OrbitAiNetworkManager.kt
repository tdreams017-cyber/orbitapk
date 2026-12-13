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
            "recommendedNetwork" to Schema.string(description = "Best network transport for current link telemetry"),
            "healthScore" to Schema.integer(description = "Overall link health score from 0 to 100"),
            "anomalyStatus" to Schema.string(description = "Detected connection faults, congestion, or Nominal"),
            "powerProfile" to Schema.string(description = "Recommended modem power and battery profile"),
            "satelliteWindow" to Schema.string(description = "Satellite NTN pass window or readiness assessment"),
            "appOptimizationTip" to Schema.string(description = "Concrete app data and buffering setting for this link"),
            "summary" to Schema.string(description = "Concise engineering report summarizing telemetry and next actions")
        )
    )

    private val systemPrompt = content {
        text(
            "You are ORBIT AI NETWORK MANAGER inside SMART ORBIT INTERNET. " +
                "Analyze ONLY anonymized network telemetry and device compatibility metadata. " +
                "Never fabricate live satellite links when hardware or carrier NTN is unavailable; " +
                "clearly mark any simulated telemetry as SIMULATED. Provide precise, actionable telecom & 5G/NTN engineering guidance."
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
        val anonymizedCarrier = if (anonymizeTelemetry) "Redacted-Carrier" else compatibility.carrierName
        val prompt = """
            Analyze this anonymized Smart Orbit telemetry snapshot and produce an optimization report:
            - Active Network Type: ${telemetry.networkType.displayName}
            - Connection Source: ${telemetry.connectionSource.displayName}
            - Validated Internet: ${telemetry.isValidatedInternet}
            - Bandwidth Constrained: ${telemetry.isBandwidthConstrained}
            - Verified 5G: ${telemetry.is5gVerified}
            - Live Satellite Active: ${telemetry.isSatelliteActive}
            - SIMULATED Mode: ${telemetry.isSimulated}
            - Download Mbps: ${telemetry.downloadMbps}
            - Upload Mbps: ${telemetry.uploadMbps}
            - Latency ms: ${telemetry.latencyMs ?: -1}
            - Jitter ms: ${telemetry.jitterMs ?: -1}
            - Packet Loss %: ${telemetry.packetLossPercent}
            - Signal dBm: ${telemetry.signalDbm ?: 0} (${telemetry.signalQualityLabel})
            - Device Tier: ${compatibility.tier.code} (${compatibility.tier.label})
            - Supports 5G Hardware: ${compatibility.supports5gHardware}
            - Supports Android Satellite Framework: ${compatibility.supportsAndroidSatelliteFramework}
            - Carrier Context: $anonymizedCarrier
        """.trimIndent()

        val jsonString = runWithFallback(primaryStructuredModel, fallbackStructuredModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Gemini returned an empty optimization payload.")
        }

        val obj = JSONObject(jsonString)
        return AiOptimizationReport(
            recommendedNetwork = obj.optString("recommendedNetwork", telemetry.networkType.displayName),
            healthScore = obj.optInt("healthScore", 70).coerceIn(0, 100),
            anomalyStatus = obj.optString("anomalyStatus", "Nominal"),
            powerProfile = obj.optString("powerProfile", "Balanced Modem Power"),
            satelliteWindow = obj.optString("satelliteWindow", "Awaiting Carrier NTN Provisioning"),
            appOptimizationTip = obj.optString("appOptimizationTip", "Use burst transfers on constrained links."),
            summary = obj.optString("summary", "Telemetry analyzed cleanly.")
        )
    }

    suspend fun streamEngineeringAdvice(
        question: String,
        telemetry: LiveTelemetry,
        compatibility: DeviceCompatibilityReport,
        onChunk: (String) -> Unit
    ): String {
        val prompt = """
            Telemetry context:
            Network=${telemetry.networkType.displayName}, Source=${telemetry.connectionSource.displayName},
            DL=${telemetry.downloadMbps}Mbps, RTT=${telemetry.latencyMs ?: -1}ms, Loss=${telemetry.packetLossPercent}%,
            DeviceTier=${compatibility.tier.code} (${compatibility.tier.label}), Simulated=${telemetry.isSimulated}.
            
            Engineering question from operator:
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
