package com.example.viewmodel

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiOptimizationReport
import com.example.ai.OrbitAiNetworkManager
import com.example.data.AiNetworkReportDoc
import com.example.data.ConnectionLogDoc
import com.example.data.OrbitRepository
import com.example.data.PreferencesRepository
import com.example.data.RegisteredDeviceDoc
import com.example.data.SecurityAuditEventDoc
import com.example.engine.OneTapConnectOrchestrator
import com.example.engine.compatibility.DeviceCompatibilityEngine
import com.example.engine.fiveg.Orbit5gEngine
import com.example.engine.satellite.SatelliteConnectivityEngine
import com.example.engine.satellite.SatelliteLinkObservation
import com.example.model.ConnectPipelineState
import com.example.model.CoverageIntelligenceState
import com.example.model.DeviceCompatibilityReport
import com.example.model.HandoverState
import com.example.model.LiveTelemetry
import com.example.model.NetworkPreferences
import com.example.model.SatelliteProviderIntegration
import com.example.model.SpeedTestResult
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

sealed interface AiAnalysisUiState {
    data object Idle : AiAnalysisUiState
    data object Loading : AiAnalysisUiState
    data class Success(val report: AiOptimizationReport) : AiAnalysisUiState
    data class Error(val message: String) : AiAnalysisUiState
}

sealed interface AiChatUiState {
    data object Idle : AiChatUiState
    data object Loading : AiChatUiState
    data class Streaming(val text: String) : AiChatUiState
    data class Success(val text: String) : AiChatUiState
    data class Error(val message: String) : AiChatUiState
}

class SmartOrbitViewModel(
    private val currentUserId: String,
    private val userDisplayName: String,
    private val orbitRepository: OrbitRepository,
    private val preferencesRepository: PreferencesRepository,
    private val compatibilityEngine: DeviceCompatibilityEngine,
    private val satelliteEngine: SatelliteConnectivityEngine,
    private val fiveGEngine: Orbit5gEngine,
    private val oneTapOrchestrator: OneTapConnectOrchestrator,
    private val aiNetworkManager: OrbitAiNetworkManager
) : ViewModel() {

    val preferences: StateFlow<NetworkPreferences> = preferencesRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = NetworkPreferences()
        )

    private val _compatibility = MutableStateFlow(compatibilityEngine.inspectDevice())
    val compatibility: StateFlow<DeviceCompatibilityReport> = _compatibility.asStateFlow()

    private val _latestObservation = MutableStateFlow(
        SatelliteLinkObservation(
            hasInternet = false,
            isValidated = false,
            isSatelliteTransport = false,
            isBandwidthConstrained = false,
            isMetered = false,
            downstreamKbps = 0,
            upstreamKbps = 0,
            handoverState = HandoverState.IDLE
        )
    )

    private val _telemetry = MutableStateFlow(fiveGEngine.readCurrentTelemetry(_latestObservation.value))
    val telemetry: StateFlow<LiveTelemetry> = _telemetry.asStateFlow()

    private val _providers = MutableStateFlow<List<SatelliteProviderIntegration>>(emptyList())
    val providers: StateFlow<List<SatelliteProviderIntegration>> = _providers.asStateFlow()

    private val _connectPipeline = MutableStateFlow(ConnectPipelineState())
    val connectPipeline: StateFlow<ConnectPipelineState> = _connectPipeline.asStateFlow()

    private val _speedTestState = MutableStateFlow<SpeedTestResult?>(null)
    val speedTestState: StateFlow<SpeedTestResult?> = _speedTestState.asStateFlow()

    private val _isRunningSpeedTest = MutableStateFlow(false)
    val isRunningSpeedTest: StateFlow<Boolean> = _isRunningSpeedTest.asStateFlow()

    private val _aiAnalysisState = MutableStateFlow<AiAnalysisUiState>(AiAnalysisUiState.Idle)
    val aiAnalysisState: StateFlow<AiAnalysisUiState> = _aiAnalysisState.asStateFlow()

    private val _aiChatState = MutableStateFlow<AiChatUiState>(AiChatUiState.Idle)
    val aiChatState: StateFlow<AiChatUiState> = _aiChatState.asStateFlow()

    private val _coverageState = MutableStateFlow(CoverageIntelligenceState())
    val coverageState: StateFlow<CoverageIntelligenceState> = _coverageState.asStateFlow()

    private val _actionBanner = MutableStateFlow<String?>(null)
    val actionBanner: StateFlow<String?> = _actionBanner.asStateFlow()

    val connectionLogs: StateFlow<DataUiState<List<ConnectionLogDoc>>> =
        orbitRepository.observeConnectionLogs().toUiStateFlow("Failed to observe connection logs")

    val registeredDevices: StateFlow<DataUiState<List<RegisteredDeviceDoc>>> =
        orbitRepository.observeDevices().toUiStateFlow("Failed to observe registered devices")

    val aiReports: StateFlow<DataUiState<List<AiNetworkReportDoc>>> =
        orbitRepository.observeAiReports().toUiStateFlow("Failed to observe AI reports")

    val auditEvents: StateFlow<DataUiState<List<SecurityAuditEventDoc>>> =
        orbitRepository.observeAuditEvents().toUiStateFlow("Failed to observe audit trail")

    init {
        bootstrapSession()
        observeNetworkUpdates()
    }

    private fun bootstrapSession() {
        viewModelScope.launch {
            orbitRepository.ensureUserProfile(
                displayName = userDisplayName,
                anonymizeTelemetry = preferences.value.anonymizeTelemetry
            )
            orbitRepository.upsertCurrentDevice(_compatibility.value)
            orbitRepository.logAuditEvent(
                eventType = "SESSION_INIT",
                severity = "INFO",
                detail = "Verified Google Auth & App Check session for ${_compatibility.value.model}"
            )
        }
    }

    private fun observeNetworkUpdates() {
        viewModelScope.launch {
            satelliteEngine.observeConstrainedAndActiveNetworks().collectLatest { obs ->
                _latestObservation.value = obs
                val prefs = preferences.value
                val report = compatibilityEngine.inspectDevice()
                _compatibility.value = report
                _providers.value = satelliteEngine.getProviderIntegrations(
                    carrierName = report.carrierName,
                    supportsAndroidSatelliteFramework = report.supportsAndroidSatelliteFramework,
                    hasLiveSatelliteTransport = obs.isSatelliteTransport
                )
                if (prefs.simulatedSandboxEnabled && !obs.isSatelliteTransport) {
                    val base = fiveGEngine.readCurrentTelemetry(obs)
                    _telemetry.value = satelliteEngine.createSimulatedNtnTelemetry(base.dataUsedBytes)
                } else {
                    val current = _telemetry.value
                    _telemetry.value = fiveGEngine.readCurrentTelemetry(
                        satelliteObs = obs,
                        measuredDownloadMbps = current.downloadMbps.takeIf { it > 0.0 && !current.isSimulated },
                        measuredUploadMbps = current.uploadMbps.takeIf { it > 0.0 && !current.isSimulated },
                        measuredLatencyMs = current.latencyMs.takeIf { !current.isSimulated },
                        measuredJitterMs = current.jitterMs.takeIf { !current.isSimulated },
                        measuredPacketLoss = current.packetLossPercent
                    )
                }
            }
        }
    }

    fun onConnectNowClicked(fallbackConsentGranted: Boolean = false) {
        if (_connectPipeline.value.isRunning) return
        viewModelScope.launch {
            oneTapOrchestrator.executeOneTapConnect(
                isAuthenticated = currentUserId.isNotBlank(),
                preferences = preferences.value,
                currentObservation = _latestObservation.value,
                fallbackConsentGranted = fallbackConsentGranted,
                onProgress = { state -> _connectPipeline.value = state },
                onTelemetryReady = { liveTelemetry, deviceReport ->
                    _telemetry.value = liveTelemetry
                    _compatibility.value = deviceReport
                    viewModelScope.launch {
                        orbitRepository.upsertCurrentDevice(deviceReport)
                        val logRes = orbitRepository.saveConnectionLog(
                            telemetry = liveTelemetry,
                            tierCode = deviceReport.tier.code,
                            summary = if (liveTelemetry.isSimulated) {
                                "SIMULATED LEO NTN Sandbox session"
                            } else {
                                "One-Tap Connect via ${liveTelemetry.networkType.displayName}"
                            }
                        )
                        if (logRes.isFailure) {
                            _actionBanner.value = "Telemetry sync warning: ${logRes.exceptionOrNull()?.localizedMessage}"
                        }
                        orbitRepository.logAuditEvent(
                            eventType = if (liveTelemetry.isSimulated) "CONNECT_SIMULATED" else "CONNECT_EXECUTED",
                            severity = "INFO",
                            detail = "Link=${liveTelemetry.networkType.displayName}, Tier=${deviceReport.tier.code}"
                        )
                    }
                }
            )
        }
    }

    fun approveFallbackAndConnect() {
        onConnectNowClicked(fallbackConsentGranted = true)
    }

    fun dismissFallbackConsent() {
        _connectPipeline.value = _connectPipeline.value.copy(
            awaitingFallbackConsent = false,
            fallbackCandidateLabel = null,
            statusHeadline = "Fallback declined by user — standing by"
        )
    }

    fun runCompatibilityScan() {
        viewModelScope.launch {
            val report = compatibilityEngine.inspectDevice()
            _compatibility.value = report
            _providers.value = satelliteEngine.getProviderIntegrations(
                carrierName = report.carrierName,
                supportsAndroidSatelliteFramework = report.supportsAndroidSatelliteFramework,
                hasLiveSatelliteTransport = _latestObservation.value.isSatelliteTransport
            )
            val res = orbitRepository.upsertCurrentDevice(report)
            _actionBanner.value = if (res.isSuccess) {
                "Device scanned: Tier ${report.tier.code} (${report.tier.label})"
            } else {
                "Scan complete; cloud sync failed: ${res.exceptionOrNull()?.localizedMessage}"
            }
        }
    }

    fun runSpeedTest() {
        if (_isRunningSpeedTest.value) return
        viewModelScope.launch {
            _isRunningSpeedTest.value = true
            try {
                val result = if (preferences.value.simulatedSandboxEnabled && !_latestObservation.value.isSatelliteTransport) {
                    SpeedTestResult(
                        downloadMbps = 31.6,
                        uploadMbps = 7.4,
                        latencyMs = 39L,
                        jitterMs = 6L,
                        packetLossPercent = 0.2,
                        networkTypeLabel = "SIMULATED 5G NTN",
                        probeEndpoint = "SIMULATED LEO Test Harness",
                        isSimulated = true
                    )
                } else {
                    fiveGEngine.runRealSpeedAndLatencyTest()
                }
                _speedTestState.value = result
                val updatedTelemetry = _telemetry.value.copy(
                    downloadMbps = result.downloadMbps,
                    uploadMbps = result.uploadMbps,
                    latencyMs = result.latencyMs,
                    jitterMs = result.jitterMs,
                    packetLossPercent = result.packetLossPercent,
                    timestampEpochMs = result.timestampEpochMs
                )
                _telemetry.value = updatedTelemetry
                orbitRepository.saveConnectionLog(
                    telemetry = updatedTelemetry,
                    tierCode = _compatibility.value.tier.code,
                    summary = if (result.isSimulated) "SIMULATED speed probe" else "Speed Test (${result.probeEndpoint})"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Speed test failed", e)
                _actionBanner.value = "Speed test error: ${e.localizedMessage}"
            } finally {
                _isRunningSpeedTest.value = false
            }
        }
    }

    fun runAiNetworkAnalysis() {
        if (_aiAnalysisState.value is AiAnalysisUiState.Loading) return
        viewModelScope.launch {
            _aiAnalysisState.value = AiAnalysisUiState.Loading
            try {
                val currentTelemetry = _telemetry.value
                val currentReport = _compatibility.value
                val aiReport = aiNetworkManager.analyzeNetworkTelemetry(
                    telemetry = currentTelemetry,
                    compatibility = currentReport,
                    anonymizeTelemetry = preferences.value.anonymizeTelemetry
                )
                _aiAnalysisState.value = AiAnalysisUiState.Success(aiReport)
                orbitRepository.saveAiReport(
                    recommendedNetwork = aiReport.recommendedNetwork,
                    healthScore = aiReport.healthScore,
                    anomalyStatus = aiReport.anomalyStatus,
                    powerProfile = aiReport.powerProfile,
                    satelliteWindow = aiReport.satelliteWindow,
                    summary = aiReport.summary,
                    simulatedInput = currentTelemetry.isSimulated
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI analysis timed out", e)
                _aiAnalysisState.value = AiAnalysisUiState.Error("Gemini AI analysis timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI analysis failed", e)
                _aiAnalysisState.value = AiAnalysisUiState.Error(
                    e.localizedMessage ?: "Failed to run Gemini network analysis."
                )
            }
        }
    }

    fun askAiAdvisor(question: String) {
        if (question.isBlank()) return
        viewModelScope.launch {
            _aiChatState.value = AiChatUiState.Loading
            try {
                val reply = aiNetworkManager.streamEngineeringAdvice(
                    question = question,
                    telemetry = _telemetry.value,
                    compatibility = _compatibility.value,
                    onChunk = { partial ->
                        _aiChatState.value = AiChatUiState.Streaming(partial)
                    }
                )
                if (reply.isNotBlank()) {
                    _aiChatState.value = AiChatUiState.Success(reply)
                } else {
                    _aiChatState.value = AiChatUiState.Error("Gemini returned an empty response.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI advisor timed out", e)
                _aiChatState.value = AiChatUiState.Error("Gemini advisor timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI advisor failed", e)
                _aiChatState.value = AiChatUiState.Error(e.localizedMessage ?: "AI advisor request failed.")
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshCoverageLocation(context: Context) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!granted) {
            _coverageState.value = CoverageIntelligenceState(
                hasLocationPermission = false,
                areaLabel = "Coarse location permission needed to plot local cell sector",
                isSimulatedOverlayActive = preferences.value.simulatedSandboxEnabled
            )
            return
        }

        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val loc = runCatching {
            lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
        }.getOrNull()

        val simActive = preferences.value.simulatedSandboxEnabled
        _coverageState.value = if (loc != null) {
            CoverageIntelligenceState(
                hasLocationPermission = true,
                latitude = loc.latitude,
                longitude = loc.longitude,
                areaLabel = "Approx. %.3f°, %.3f°".format(loc.latitude, loc.longitude),
                estimatedElevationDeg = if (simActive) 48 else null,
                satelliteCoverageStatus = if (simActive) {
                    "SIMULATED: LEO beam coverage active (48° elevation)"
                } else {
                    "Local cell sector positioned; live LEO ephemeris requires carrier NTN feed"
                },
                isSimulatedOverlayActive = simActive
            )
        } else {
            CoverageIntelligenceState(
                hasLocationPermission = true,
                areaLabel = "Permission granted — waiting for OS network location fix",
                isSimulatedOverlayActive = simActive
            )
        }
    }

    fun toggleDataSaver(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updatePreferences { it.copy(dataSaverOnConstrained = enabled) }
        }
    }

    fun toggleBatteryConservation(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updatePreferences { it.copy(batteryConservationMode = enabled) }
        }
    }

    fun toggleAutoFallbackConsent(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updatePreferences { it.copy(autoFallbackWithConsent = enabled) }
        }
    }

    fun toggleAnonymizeTelemetry(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updatePreferences { it.copy(anonymizeTelemetry = enabled) }
            orbitRepository.updateTelemetryPrivacy(enabled)
            orbitRepository.logAuditEvent(
                eventType = "PRIVACY_UPDATED",
                severity = "INFO",
                detail = "Telemetry anonymization set to $enabled"
            )
        }
    }

    fun toggleSimulatedSandbox(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updatePreferences { it.copy(simulatedSandboxEnabled = enabled) }
            if (enabled && !_latestObservation.value.isSatelliteTransport) {
                _telemetry.value = satelliteEngine.createSimulatedNtnTelemetry(_telemetry.value.dataUsedBytes)
            } else {
                _telemetry.value = fiveGEngine.readCurrentTelemetry(_latestObservation.value)
            }
            _coverageState.value = _coverageState.value.copy(isSimulatedOverlayActive = enabled)
            orbitRepository.logAuditEvent(
                eventType = "SIMULATION_MODE",
                severity = if (enabled) "WARN" else "INFO",
                detail = "SIMULATED satellite sandbox ${if (enabled) "ENABLED" else "DISABLED"}"
            )
        }
    }

    fun toggleDarkTheme(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updatePreferences { it.copy(darkTheme = enabled) }
        }
    }

    fun toggleArabicLabels(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updatePreferences { it.copy(arabicLabelsEnabled = enabled) }
        }
    }

    fun deleteConnectionLog(logId: String) {
        viewModelScope.launch {
            val res = orbitRepository.deleteConnectionLog(logId)
            if (res.isFailure) {
                _actionBanner.value = "Delete failed: ${res.exceptionOrNull()?.localizedMessage}"
            }
        }
    }

    fun clearBanner() {
        _actionBanner.value = null
    }

    private fun <T> Flow<T>.toUiStateFlow(errorMsg: String): StateFlow<DataUiState<T>> =
        this.map<T, DataUiState<T>> { DataUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, errorMsg, rootError)
                emit(DataUiState.Error(rootError.message ?: errorMsg))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = DataUiState.Loading
            )

    private companion object {
        const val TAG = "SmartOrbitVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
