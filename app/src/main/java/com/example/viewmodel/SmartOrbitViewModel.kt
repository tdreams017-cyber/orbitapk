package com.example.viewmodel

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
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
import com.example.engine.ntn.NtnServiceEngine
import com.example.engine.satellite.SatelliteConnectivityEngine
import com.example.engine.satellite.SatelliteLinkObservation
import com.example.model.ConnectPipelineState
import com.example.model.CoverageIntelligenceState
import com.example.model.DeviceCompatibilityReport
import com.example.model.HandoverState
import com.example.model.LiveTelemetry
import com.example.model.NetworkPreferences
import com.example.model.NetworkRoutingMode
import com.example.model.NtnServiceState
import com.example.model.SatelliteProviderIntegration
import com.example.model.SpeedTestResult
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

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
    private val appContext: Context,
    private val currentUserId: String,
    private val userDisplayName: String,
    private val orbitRepository: OrbitRepository,
    private val preferencesRepository: PreferencesRepository,
    private val compatibilityEngine: DeviceCompatibilityEngine,
    private val satelliteEngine: SatelliteConnectivityEngine,
    private val fiveGEngine: Orbit5gEngine,
    private val ntnEngine: NtnServiceEngine,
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

    private val _ntnState = MutableStateFlow(
        ntnEngine.buildNtnServiceState(
            compatibility = _compatibility.value,
            observation = _latestObservation.value,
            dataSaverOnConstrained = preferences.value.dataSaverOnConstrained
        )
    )
    val ntnState: StateFlow<NtnServiceState> = _ntnState.asStateFlow()

    private val _providers = MutableStateFlow<List<SatelliteProviderIntegration>>(emptyList())
    val providers: StateFlow<List<SatelliteProviderIntegration>> = _providers.asStateFlow()

    private val _connectPipeline = MutableStateFlow(ConnectPipelineState())
    val connectPipeline: StateFlow<ConnectPipelineState> = _connectPipeline.asStateFlow()

    private val _speedTestState = MutableStateFlow<SpeedTestResult?>(null)
    val speedTestState: StateFlow<SpeedTestResult?> = _speedTestState.asStateFlow()

    private val _isRunningSpeedTest = MutableStateFlow(false)
    val isRunningSpeedTest: StateFlow<Boolean> = _isRunningSpeedTest.asStateFlow()

    private val _isSwitchingTransport = MutableStateFlow(false)
    val isSwitchingTransport: StateFlow<Boolean> = _isSwitchingTransport.asStateFlow()

    private val _aiAnalysisState = MutableStateFlow<AiAnalysisUiState>(AiAnalysisUiState.Idle)
    val aiAnalysisState: StateFlow<AiAnalysisUiState> = _aiAnalysisState.asStateFlow()

    private val _aiChatState = MutableStateFlow<AiChatUiState>(AiChatUiState.Idle)
    val aiChatState: StateFlow<AiChatUiState> = _aiChatState.asStateFlow()

    private val _coverageState = MutableStateFlow(CoverageIntelligenceState())
    val coverageState: StateFlow<CoverageIntelligenceState> = _coverageState.asStateFlow()

    private val _actionBanner = MutableStateFlow<String?>(null)
    val actionBanner: StateFlow<String?> = _actionBanner.asStateFlow()

    val connectionLogs: StateFlow<DataUiState<List<ConnectionLogDoc>>> =
        orbitRepository.observeConnectionLogs().toUiStateFlow("تعذّر تحميل سجل الاتصالات")

    val registeredDevices: StateFlow<DataUiState<List<RegisteredDeviceDoc>>> =
        orbitRepository.observeDevices().toUiStateFlow("تعذّر تحميل قائمة الأجهزة")

    val aiReports: StateFlow<DataUiState<List<AiNetworkReportDoc>>> =
        orbitRepository.observeAiReports().toUiStateFlow("تعذّر تحميل تقارير الذكاء الاصطناعي")

    val auditEvents: StateFlow<DataUiState<List<SecurityAuditEventDoc>>> =
        orbitRepository.observeAuditEvents().toUiStateFlow("تعذّر تحميل سجل الأمان")

    init {
        bootstrapSession()
        observeNetworkUpdates()
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            refreshCoverageLocation(appContext)
        }
    }

    private fun bootstrapSession() {
        viewModelScope.launch {
            orbitRepository.ensureUserProfile(
                displayName = userDisplayName,
                anonymizeTelemetry = preferences.value.anonymizeTelemetry
            )
            orbitRepository.upsertCurrentDevice(_compatibility.value)
            orbitRepository.logAuditEvent(
                eventType = "بدء_الجلسة",
                severity = "INFO",
                detail = "تم التحقق من جلسة Google وأمان App Check للجهاز ${_compatibility.value.model}"
            )
        }
    }

    private fun observeNetworkUpdates() {
        viewModelScope.launch {
            satelliteEngine.observeConstrainedAndActiveNetworks().collectLatest { obs ->
                _latestObservation.value = obs
                refreshDerivedStates(obs)
            }
        }
    }

    private fun refreshDerivedStates(
        obs: SatelliteLinkObservation = _latestObservation.value,
        note: String? = _ntnState.value.lastErrorOrNote
    ) {
        fiveGEngine.refreshTelephonyListeners()
        ntnEngine.refreshListeners()
        val report = compatibilityEngine.inspectDevice()
        _compatibility.value = report
        val satActive = obs.isSatelliteTransport || report.isServiceStateNtnActive
        _providers.value = satelliteEngine.getProviderIntegrations(
            carrierName = report.carrierName,
            supportsAndroidSatelliteFramework = report.supportsAndroidSatelliteFramework,
            hasLiveSatelliteTransport = satActive
        )
        val current = _telemetry.value
        _telemetry.value = fiveGEngine.readCurrentTelemetry(
            satelliteObs = obs,
            measuredDownloadMbps = current.downloadMbps.takeIf { it > 0.0 },
            measuredUploadMbps = current.uploadMbps.takeIf { it > 0.0 },
            measuredLatencyMs = current.latencyMs,
            measuredDnsLatencyMs = current.dnsLatencyMs,
            measuredJitterMs = current.jitterMs,
            measuredPacketLoss = current.packetLossPercent
        )
        _ntnState.value = ntnEngine.buildNtnServiceState(
            compatibility = report,
            observation = obs,
            dataSaverOnConstrained = preferences.value.dataSaverOnConstrained,
            lastProbe = _ntnState.value.lastProbe,
            isProbing = _ntnState.value.isProbing,
            lastNote = note
        )
    }

    fun selectRoutingMode(mode: NetworkRoutingMode) {
        if (_isSwitchingTransport.value) return
        viewModelScope.launch {
            _isSwitchingTransport.value = true
            try {
                preferencesRepository.updatePreferences { it.copy(preferredRoutingMode = mode) }
                val bindResult = satelliteEngine.bindPreferredTransport(mode)
                _latestObservation.value = bindResult.observation
                refreshDerivedStates(bindResult.observation, bindResult.message)
                val updated = _telemetry.value
                _actionBanner.value = bindResult.message
                orbitRepository.logAuditEvent(
                    eventType = "تغيير_المسار",
                    severity = if (bindResult.boundToRequestedTransport) "INFO" else "WARN",
                    detail = "المسار المطلوب=${mode.shortLabel}، النتيجة=${updated.networkType.displayName}"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "selectRoutingMode error", e)
                _actionBanner.value = "تعذّر تبديل المسار: ${e.localizedMessage ?: "خطأ غير متوقع"}"
            } finally {
                _isSwitchingTransport.value = false
            }
        }
    }

    fun requestNtnHandover() {
        if (_isSwitchingTransport.value || _ntnState.value.isProbing) return
        viewModelScope.launch {
            _isSwitchingTransport.value = true
            _ntnState.value = _ntnState.value.copy(isProbing = true)
            try {
                preferencesRepository.updatePreferences {
                    it.copy(preferredRoutingMode = NetworkRoutingMode.SATELLITE_CONSTRAINED)
                }
                val bindResult = satelliteEngine.bindPreferredTransport(NetworkRoutingMode.SATELLITE_CONSTRAINED)
                _latestObservation.value = bindResult.observation
                val probe = ntnEngine.runNtnDiagnosticProbe()
                val note = "${bindResult.message} • ${probe.diagnosticMessage}"
                refreshDerivedStates(bindResult.observation, note)
                _ntnState.value = _ntnState.value.copy(
                    lastProbe = probe,
                    isProbing = false,
                    lastErrorOrNote = note
                )
                _actionBanner.value = bindResult.message
                orbitRepository.logAuditEvent(
                    eventType = "طلب_تسليم_NTN",
                    severity = if (bindResult.boundToRequestedTransport) "INFO" else "WARN",
                    detail = note
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "requestNtnHandover failed", e)
                _ntnState.value = _ntnState.value.copy(
                    isProbing = false,
                    lastErrorOrNote = e.localizedMessage ?: "تعذّر فحص مسار NTN"
                )
                _actionBanner.value = "تعذّر فحص NTN: ${e.localizedMessage ?: "حاول مجدداً"}"
            } finally {
                _isSwitchingTransport.value = false
            }
        }
    }

    fun runNtnDiagnosticProbe() {
        if (_ntnState.value.isProbing) return
        viewModelScope.launch {
            _ntnState.value = _ntnState.value.copy(isProbing = true)
            try {
                val probe = ntnEngine.runNtnDiagnosticProbe()
                refreshDerivedStates(_latestObservation.value, probe.diagnosticMessage)
                _ntnState.value = _ntnState.value.copy(
                    lastProbe = probe,
                    isProbing = false,
                    lastErrorOrNote = probe.diagnosticMessage
                )
                _actionBanner.value = probe.diagnosticMessage
                orbitRepository.logAuditEvent(
                    eventType = "فحص_بروتوكول_NTN",
                    severity = if (probe.http204Success) "INFO" else "WARN",
                    detail = probe.diagnosticMessage
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "NTN probe failed", e)
                _ntnState.value = _ntnState.value.copy(
                    isProbing = false,
                    lastErrorOrNote = e.localizedMessage ?: "تعذّر فحص بروتوكول NTN"
                )
            }
        }
    }

    fun onRuntimePermissionsUpdated() {
        refreshDerivedStates(_latestObservation.value)
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            refreshCoverageLocation(appContext)
        }
        viewModelScope.launch {
            orbitRepository.upsertCurrentDevice(_compatibility.value)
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
                    _ntnState.value = ntnEngine.buildNtnServiceState(
                        compatibility = deviceReport,
                        observation = _latestObservation.value,
                        dataSaverOnConstrained = preferences.value.dataSaverOnConstrained,
                        lastProbe = _ntnState.value.lastProbe,
                        isProbing = _ntnState.value.isProbing
                    )
                    viewModelScope.launch {
                        orbitRepository.upsertCurrentDevice(deviceReport)
                        val logRes = orbitRepository.saveConnectionLog(
                            telemetry = liveTelemetry,
                            tierCode = deviceReport.tier.code,
                            summary = "اتصال فوري فعلي عبر ${liveTelemetry.networkType.displayName} (${liveTelemetry.interfaceName})"
                        )
                        if (logRes.isFailure) {
                            _actionBanner.value = "تنبيه مزامنة السحابة: ${logRes.exceptionOrNull()?.localizedMessage}"
                        }
                        orbitRepository.logAuditEvent(
                            eventType = "تنفيذ_اتصال_فعلي",
                            severity = "INFO",
                            detail = "الشبكة=${liveTelemetry.networkType.displayName}، الفئة=${deviceReport.tier.code}"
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
            statusHeadline = "تم رفض التحويل الأرضي — في وضع الاستعداد"
        )
    }

    fun runCompatibilityScan() {
        viewModelScope.launch {
            refreshDerivedStates(_latestObservation.value)
            val report = _compatibility.value
            val res = orbitRepository.upsertCurrentDevice(report)
            _actionBanner.value = if (res.isSuccess) {
                "تم فحص الجهاز: الفئة ${report.tier.code} (${report.tier.label})"
            } else {
                "تم الفحص؛ تعذّرت المزامنة السحابية: ${res.exceptionOrNull()?.localizedMessage}"
            }
        }
    }

    fun runSpeedTest() {
        if (_isRunningSpeedTest.value) return
        viewModelScope.launch {
            _isRunningSpeedTest.value = true
            try {
                val result = fiveGEngine.runRealSpeedAndLatencyTest(preferences.value.dataSaverOnConstrained)
                _speedTestState.value = result
                val updatedTelemetry = _telemetry.value.copy(
                    downloadMbps = result.downloadMbps,
                    uploadMbps = result.uploadMbps,
                    latencyMs = result.latencyMs,
                    dnsLatencyMs = result.dnsLatencyMs,
                    jitterMs = result.jitterMs,
                    packetLossPercent = result.packetLossPercent,
                    timestampEpochMs = result.timestampEpochMs
                )
                _telemetry.value = updatedTelemetry
                orbitRepository.saveConnectionLog(
                    telemetry = updatedTelemetry,
                    tierCode = _compatibility.value.tier.code,
                    summary = "اختبار سرعة فعلي (${result.probeEndpoint})"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Speed test failed", e)
                _actionBanner.value = "تعذّر قياس السرعة: ${e.localizedMessage ?: "تأكد من الاتصال بالإنترنت"}"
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
                    simulatedInput = false
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI analysis timed out", e)
                _aiAnalysisState.value = AiAnalysisUiState.Error("انتهت مهلة تحليل Gemini AI. يرجى المحاولة مرة أخرى.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI analysis failed", e)
                _aiAnalysisState.value = AiAnalysisUiState.Error(
                    e.localizedMessage ?: "تعذّر تشغيل تحليل Gemini للشبكة."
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
                    _aiChatState.value = AiChatUiState.Error("أعاد Gemini استجابة فارغة.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI advisor timed out", e)
                _aiChatState.value = AiChatUiState.Error("انتهت مهلة مستشار الذكاء الاصطناعي. يرجى المحاولة مجدداً.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI advisor failed", e)
                _aiChatState.value = AiChatUiState.Error(e.localizedMessage ?: "تعذّر التواصل مع مستشار الذكاء الاصطناعي.")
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
                areaLabel = "يتطلب إذن الموقع التقريبي لتحديد المنطقة الفعلية"
            )
            return
        }

        viewModelScope.launch {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            val freshLoc = resolveCurrentLocation(context, lm)
            if (freshLoc != null) {
                val locality = resolveLocalityArabic(context, freshLoc.latitude, freshLoc.longitude)
                val coordText = "%.4f°, %.4f°".format(Locale.US, freshLoc.latitude, freshLoc.longitude)
                val carrier = _compatibility.value.carrierName
                val activeNet = _telemetry.value.networkType.displayName
                _coverageState.value = CoverageIntelligenceState(
                    hasLocationPermission = true,
                    latitude = freshLoc.latitude,
                    longitude = freshLoc.longitude,
                    areaLabel = locality?.let { "$it ($coordText)" } ?: coordText,
                    localityName = locality,
                    satelliteCoverageStatus = if (_telemetry.value.isSatelliteActive) {
                        "اتصال فضائي NTN نشط في موقعك الحالي عبر $carrier"
                    } else {
                        "تم تحديد قطاع الشبكة الأرضية الفعلي ($activeNet • $carrier). بث القمر الصناعي يتطلب تفعيل خدمة NTN من المشغّل."
                    }
                )
            } else {
                _coverageState.value = CoverageIntelligenceState(
                    hasLocationPermission = true,
                    areaLabel = "تم منح الإذن — فعّل خدمة الموقع (GPS/الشبكة) في الهاتف للحصول على الإحداثيات",
                    satelliteCoverageStatus = "تعذّر الحصول على إحداثي حديث من مزود الموقع بالهاتف"
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun resolveCurrentLocation(context: Context, lm: LocationManager?): Location? {
        if (lm == null) return null
        val fallback = runCatching {
            lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
        }.getOrNull()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val provider = when {
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                else -> null
            }
            if (provider != null) {
                val live = withTimeoutOrNull(4000L) {
                    suspendCancellableCoroutine<Location?> { cont ->
                        val signal = CancellationSignal()
                        cont.invokeOnCancellation { signal.cancel() }
                        runCatching {
                            lm.getCurrentLocation(provider, signal, context.mainExecutor) { loc ->
                                if (cont.isActive) cont.resume(loc)
                            }
                        }.onFailure {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                }
                if (live != null) return live
            }
        }
        return fallback
    }

    @Suppress("DEPRECATION")
    private suspend fun resolveLocalityArabic(context: Context, lat: Double, lon: Double): String? = withContext(Dispatchers.IO) {
        runCatching {
            val geocoder = Geocoder(context, Locale("ar"))
            val addresses = geocoder.getFromLocation(lat, lon, 1)
            val addr = addresses?.firstOrNull() ?: return@runCatching null
            listOfNotNull(addr.locality ?: addr.subAdminArea ?: addr.adminArea, addr.countryName)
                .distinct()
                .joinToString("، ")
                .ifBlank { null }
        }.getOrNull()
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
                eventType = "تحديث_الخصوصية",
                severity = "INFO",
                detail = "إخفاء هوية قياسات الشبكة: ${if (enabled) "مفعّل" else "معطّل"}"
            )
        }
    }

    fun toggleDarkTheme(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updatePreferences { it.copy(darkTheme = enabled) }
        }
    }

    fun deleteConnectionLog(logId: String) {
        viewModelScope.launch {
            val res = orbitRepository.deleteConnectionLog(logId)
            if (res.isFailure) {
                _actionBanner.value = "تعذّر الحذف: ${res.exceptionOrNull()?.localizedMessage}"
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
