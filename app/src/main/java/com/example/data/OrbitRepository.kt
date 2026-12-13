package com.example.data

import android.content.Context
import com.example.R
import com.example.model.DeviceCompatibilityReport
import com.example.model.LiveTelemetry
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class OrbitRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeUserProfile(): Flow<UserProfileDoc?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    handleStreamError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeConnectionLogs(): Flow<List<ConnectionLogDoc>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/connection_logs"
        emitAll(
            db.collection("users").document(uid).collection("connection_logs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ConnectionLogDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeDevices(): Flow<List<RegisteredDeviceDoc>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/devices"
        emitAll(
            db.collection("users").document(uid).collection("devices")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(20)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(RegisteredDeviceDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAiReports(): Flow<List<AiNetworkReportDoc>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/ai_reports"
        emitAll(
            db.collection("users").document(uid).collection("ai_reports")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(20)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(AiNetworkReportDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAuditEvents(): Flow<List<SecurityAuditEventDoc>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/audit_events"
        emitAll(
            db.collection("users").document(uid).collection("audit_events")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(30)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(SecurityAuditEventDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(displayName: String, anonymizeTelemetry: Boolean): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            val safeName = displayName.trim().ifBlank { "Orbit Pilot" }.take(80)
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "planTier" to "FREE_SPONSORED",
                        "anonymizeTelemetry" to anonymizeTelemetry,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "displayName" to safeName,
                        "anonymizeTelemetry" to anonymizeTelemetry,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTelemetryPrivacy(anonymizeTelemetry: Boolean): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            db.collection("users").document(uid).update(
                mapOf(
                    "anonymizeTelemetry" to anonymizeTelemetry,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveConnectionLog(
        telemetry: LiveTelemetry,
        tierCode: String,
        summary: String
    ): Result<Unit> {
        var path = "users/unknown/connection_logs"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("connection_logs").document()
            path = docRef.path
            val safeTier = if (tierCode in listOf("A", "B", "C", "D", "E")) tierCode else "D"
            val payload = mapOf(
                "userId" to uid,
                "networkType" to telemetry.networkType.displayName.take(60).ifBlank { "Unknown" },
                "connectionSource" to telemetry.connectionSource.displayName.take(80).ifBlank { "Unknown" },
                "downloadMbps" to telemetry.downloadMbps.coerceIn(0.0, 50000.0),
                "uploadMbps" to telemetry.uploadMbps.coerceIn(0.0, 50000.0),
                "latencyMs" to (telemetry.latencyMs ?: 0L).coerceIn(0L, 60000L),
                "packetLossPercent" to telemetry.packetLossPercent.coerceIn(0.0, 100.0),
                "compatibilityTier" to safeTier,
                "simulated" to telemetry.isSimulated,
                "handoverSummary" to summary.take(180),
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteConnectionLog(logId: String): Result<Unit> {
        var path = "users/unknown/connection_logs/$logId"
        return try {
            val uid = requireUserId()
            require(logId.isNotBlank()) { "Log ID cannot be blank" }
            val docRef = db.collection("users").document(uid).collection("connection_logs").document(logId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertCurrentDevice(report: DeviceCompatibilityReport): Result<Unit> {
        var path = "users/unknown/devices"
        return try {
            val uid = requireUserId()
            val sanitizedId = "${report.manufacturer}_${report.model}"
                .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                .take(64)
                .ifBlank { "primary_device" }
            val docRef = db.collection("users").document(uid).collection("devices").document(sanitizedId)
            path = docRef.path
            val snap = docRef.get().await()
            val safeTier = if (report.tier.code in listOf("A", "B", "C", "D", "E")) report.tier.code else "D"
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "deviceModel" to report.model.take(80).ifBlank { "Android Device" },
                        "manufacturer" to report.manufacturer.take(60).ifBlank { "Android" },
                        "androidVersion" to report.androidVersion.take(50).ifBlank { "Android" },
                        "compatibilityTier" to safeTier,
                        "supports5g" to report.supports5gHardware,
                        "supportsNtn" to report.supportsNtn,
                        "carrierName" to report.carrierName.take(80).ifBlank { "Unknown" },
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "deviceModel" to report.model.take(80).ifBlank { "Android Device" },
                        "manufacturer" to report.manufacturer.take(60).ifBlank { "Android" },
                        "androidVersion" to report.androidVersion.take(50).ifBlank { "Android" },
                        "compatibilityTier" to safeTier,
                        "supports5g" to report.supports5gHardware,
                        "supportsNtn" to report.supportsNtn,
                        "carrierName" to report.carrierName.take(80).ifBlank { "Unknown" },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveAiReport(
        recommendedNetwork: String,
        healthScore: Int,
        anomalyStatus: String,
        powerProfile: String,
        satelliteWindow: String,
        summary: String,
        simulatedInput: Boolean
    ): Result<Unit> {
        var path = "users/unknown/ai_reports"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("ai_reports").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "recommendedNetwork" to recommendedNetwork.take(80).ifBlank { "5G/Wi-Fi" },
                    "healthScore" to healthScore.coerceIn(0, 100),
                    "anomalyStatus" to anomalyStatus.take(120).ifBlank { "Nominal" },
                    "powerProfile" to powerProfile.take(80).ifBlank { "Balanced" },
                    "satelliteWindow" to satelliteWindow.take(120).ifBlank { "Awaiting Carrier NTN" },
                    "summary" to summary.take(1000).ifBlank { "Analysis complete." },
                    "simulatedInput" to simulatedInput,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun logAuditEvent(eventType: String, severity: String, detail: String): Result<Unit> {
        var path = "users/unknown/audit_events"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("audit_events").document()
            path = docRef.path
            val safeSeverity = if (severity in listOf("INFO", "WARN", "ALERT")) severity else "INFO"
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "eventType" to eventType.take(60).ifBlank { "EVENT" },
                    "severity" to safeSeverity,
                    "detail" to detail.take(240).ifBlank { "Security event recorded" },
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private fun handleStreamError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        uid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}
