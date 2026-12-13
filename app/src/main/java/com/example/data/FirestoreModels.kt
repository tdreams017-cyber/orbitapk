package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val planTier: String = "FREE_SPONSORED",
    val anonymizeTelemetry: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConnectionLogDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val networkType: String = "",
    val connectionSource: String = "",
    val downloadMbps: Double = 0.0,
    val uploadMbps: Double = 0.0,
    val latencyMs: Long = 0L,
    val packetLossPercent: Double = 0.0,
    val compatibilityTier: String = "D",
    val simulated: Boolean = false,
    val handoverSummary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RegisteredDeviceDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceModel: String = "",
    val manufacturer: String = "",
    val androidVersion: String = "",
    val compatibilityTier: String = "D",
    val supports5g: Boolean = false,
    val supportsNtn: Boolean = false,
    val carrierName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AiNetworkReportDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val recommendedNetwork: String = "",
    val healthScore: Long = 0L,
    val anomalyStatus: String = "",
    val powerProfile: String = "",
    val satelliteWindow: String = "",
    val summary: String = "",
    val simulatedInput: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SecurityAuditEventDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val eventType: String = "",
    val severity: String = "INFO",
    val detail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)
