package com.example.network

import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class CloudRunHealthResponse(
    val status: String,
    val service: String,
    val region: String,
    val ntnAdaptersReady: Boolean
)

@JsonClass(generateAdapter = true)
data class TelemetryBatchPayload(
    val anonymizedSessionId: String,
    val networkType: String,
    val compatibilityTier: String,
    val latencyMs: Long,
    val downloadMbps: Double,
    val packetLossPercent: Double,
    val simulated: Boolean
)

@JsonClass(generateAdapter = true)
data class TelemetryIngestAck(
    val accepted: Boolean,
    val pubsubMessageId: String,
    val sponsorshipPoolStatus: String
)

interface SmartOrbitControlPlaneApi {
    @GET("healthz")
    suspend fun getHealth(): CloudRunHealthResponse

    @POST("v1/telemetry/ingest")
    suspend fun ingestTelemetry(@Body payload: TelemetryBatchPayload): TelemetryIngestAck
}

object ControlPlaneClientFactory {
    fun create(baseUrl: String): SmartOrbitControlPlaneApi? {
        if (baseUrl.isBlank()) return null
        val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        val client = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(SmartOrbitControlPlaneApi::class.java)
    }
}
