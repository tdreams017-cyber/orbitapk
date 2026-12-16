package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ai.OrbitAiNetworkManager
import com.example.auth.signOutUser
import com.example.data.OrbitRepository
import com.example.data.PreferencesRepository
import com.example.engine.OneTapConnectOrchestrator
import com.example.engine.compatibility.DeviceCompatibilityEngine
import com.example.engine.fiveg.Orbit5gEngine
import com.example.engine.ntn.NtnServiceEngine
import com.example.engine.satellite.SatelliteConnectivityEngine
import com.example.model.NetworkRoutingMode
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.AiManagerScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CoverageScreen
import com.example.ui.screens.DevicesScreen
import com.example.ui.screens.FiveGScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LogsScreen
import com.example.ui.screens.SatelliteScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SpeedTestScreen
import com.example.ui.theme.SmartOrbitTheme
import com.example.viewmodel.SmartOrbitViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

object OrbitRoutes {
    const val HOME = "home"
    const val SATELLITES = "satellites"
    const val FIVE_G = "fiveg"
    const val AI = "ai"
    const val COVERAGE = "coverage"
    const val SPEED_TEST = "speedtest"
    const val DEVICES = "devices"
    const val LOGS = "logs"
    const val SETTINGS = "settings"
    const val ACCOUNT = "account"
}

data class OrbitNavDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val isPrimaryBar: Boolean = false
)

val ALL_ORBIT_DESTINATIONS = listOf(
    OrbitNavDestination(OrbitRoutes.HOME, "الرئيسية", Icons.Filled.Home, isPrimaryBar = true),
    OrbitNavDestination(OrbitRoutes.SATELLITES, "خدمة NTN", Icons.Filled.SatelliteAlt, isPrimaryBar = true),
    OrbitNavDestination(OrbitRoutes.FIVE_G, "محرك 5G", Icons.Filled.NetworkCheck, isPrimaryBar = true),
    OrbitNavDestination(OrbitRoutes.AI, "الذكاء AI", Icons.Filled.AutoAwesome, isPrimaryBar = true),
    OrbitNavDestination(OrbitRoutes.COVERAGE, "التغطية", Icons.Filled.Map),
    OrbitNavDestination(OrbitRoutes.SPEED_TEST, "السرعة", Icons.Filled.Speed),
    OrbitNavDestination(OrbitRoutes.DEVICES, "الأجهزة", Icons.Filled.Devices),
    OrbitNavDestination(OrbitRoutes.LOGS, "السجلات", Icons.Filled.History),
    OrbitNavDestination(OrbitRoutes.SETTINGS, "الإعدادات", Icons.Filled.Settings),
    OrbitNavDestination(OrbitRoutes.ACCOUNT, "الحساب", Icons.Filled.Security, isPrimaryBar = true)
)

@Composable
fun SmartOrbitApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        SmartOrbitTheme(darkTheme = true) {
            AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
        }
    } else {
        key(user.uid) {
            AuthenticatedOrbitShell(
                currentUserId = user.uid,
                userEmail = user.email,
                userDisplayName = user.displayName ?: "مشغّل سمارت أوربت"
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedOrbitShell(
    currentUserId: String,
    userEmail: String?,
    userDisplayName: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: SmartOrbitViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val compatEngine = DeviceCompatibilityEngine(app)
                val satEngine = SatelliteConnectivityEngine(app)
                val fiveGEngine = Orbit5gEngine(app)
                val ntnEngine = NtnServiceEngine(app)
                val orchestrator = OneTapConnectOrchestrator(compatEngine, satEngine, fiveGEngine)
                SmartOrbitViewModel(
                    appContext = app,
                    currentUserId = currentUserId,
                    userDisplayName = userDisplayName,
                    orbitRepository = OrbitRepository(db),
                    preferencesRepository = PreferencesRepository(app),
                    compatibilityEngine = compatEngine,
                    satelliteEngine = satEngine,
                    fiveGEngine = fiveGEngine,
                    ntnEngine = ntnEngine,
                    oneTapOrchestrator = orchestrator,
                    aiNetworkManager = OrbitAiNetworkManager()
                )
            }
        }
    )

    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val compatibility by viewModel.compatibility.collectAsStateWithLifecycle()
    val ntnState by viewModel.ntnState.collectAsStateWithLifecycle()
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val connectPipeline by viewModel.connectPipeline.collectAsStateWithLifecycle()
    val speedResult by viewModel.speedTestState.collectAsStateWithLifecycle()
    val isRunningSpeed by viewModel.isRunningSpeedTest.collectAsStateWithLifecycle()
    val isSwitchingTransport by viewModel.isSwitchingTransport.collectAsStateWithLifecycle()
    val aiAnalysisState by viewModel.aiAnalysisState.collectAsStateWithLifecycle()
    val aiChatState by viewModel.aiChatState.collectAsStateWithLifecycle()
    val coverageState by viewModel.coverageState.collectAsStateWithLifecycle()
    val logsState by viewModel.connectionLogs.collectAsStateWithLifecycle()
    val devicesState by viewModel.registeredDevices.collectAsStateWithLifecycle()
    val aiReportsState by viewModel.aiReports.collectAsStateWithLifecycle()
    val auditEventsState by viewModel.auditEvents.collectAsStateWithLifecycle()
    val banner by viewModel.actionBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(banner) {
        val msg = banner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: OrbitRoutes.HOME

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    SmartOrbitTheme(darkTheme = preferences.darkTheme) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideScreen = maxWidth >= 700.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    Column {
                        TopAppBar(
                            title = {
                                Text(
                                    text = "سمارت أوربت",
                                    style = MaterialTheme.typography.titleLarge
                                )
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            )
                        )
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(ALL_ORBIT_DESTINATIONS, key = { it.route }) { dest ->
                                FilterChip(
                                    selected = currentRoute == dest.route,
                                    onClick = { navigateTo(dest.route) },
                                    label = { Text(dest.label) },
                                    modifier = Modifier.testTag("chip_nav_${dest.route}")
                                )
                            }
                        }
                    }
                },
                bottomBar = {
                    if (!isWideScreen) {
                        NavigationBar(windowInsets = WindowInsets.navigationBars) {
                            ALL_ORBIT_DESTINATIONS.filter { it.isPrimaryBar }.forEach { dest ->
                                NavigationBarItem(
                                    selected = currentRoute == dest.route,
                                    onClick = { navigateTo(dest.route) },
                                    icon = { Icon(dest.icon, contentDescription = dest.label) },
                                    label = { Text(dest.label, maxLines = 1) },
                                    modifier = Modifier.testTag("bottom_nav_${dest.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isWideScreen) {
                        NavigationRail(modifier = Modifier.fillMaxHeight()) {
                            ALL_ORBIT_DESTINATIONS.filter { it.isPrimaryBar }.forEach { dest ->
                                NavigationRailItem(
                                    selected = currentRoute == dest.route,
                                    onClick = { navigateTo(dest.route) },
                                    icon = { Icon(dest.icon, contentDescription = dest.label) },
                                    label = { Text(dest.label) }
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = OrbitRoutes.HOME,
                            modifier = Modifier
                                .widthIn(max = 760.dp)
                                .fillMaxSize()
                        ) {
                            composable(OrbitRoutes.HOME) {
                                HomeScreen(
                                    telemetry = telemetry,
                                    compatibility = compatibility,
                                    pipeline = connectPipeline,
                                    coverage = coverageState,
                                    preferences = preferences,
                                    isSwitchingTransport = isSwitchingTransport,
                                    onConnectNow = { viewModel.onConnectNowClicked() },
                                    onSelectRoutingMode = viewModel::selectRoutingMode,
                                    onApproveFallback = { viewModel.approveFallbackAndConnect() },
                                    onDismissFallback = { viewModel.dismissFallbackConsent() },
                                    onNavigateRoute = ::navigateTo
                                )
                            }
                            composable(OrbitRoutes.SATELLITES) {
                                SatelliteScreen(
                                    telemetry = telemetry,
                                    compatibility = compatibility,
                                    ntnState = ntnState,
                                    providers = providers,
                                    isSwitchingTransport = isSwitchingTransport,
                                    onRequestSatelliteLink = viewModel::requestNtnHandover,
                                    onRunNtnProbe = viewModel::runNtnDiagnosticProbe,
                                    onToggleConstrainedOptimization = viewModel::toggleDataSaver,
                                    onPermissionsGranted = viewModel::onRuntimePermissionsUpdated
                                )
                            }
                            composable(OrbitRoutes.FIVE_G) {
                                FiveGScreen(
                                    telemetry = telemetry,
                                    compatibility = compatibility,
                                    onRunProbe = viewModel::runSpeedTest
                                )
                            }
                            composable(OrbitRoutes.AI) {
                                AiManagerScreen(
                                    aiAnalysisState = aiAnalysisState,
                                    aiChatState = aiChatState,
                                    savedReports = aiReportsState,
                                    onRunAnalysis = viewModel::runAiNetworkAnalysis,
                                    onAskAdvisor = viewModel::askAiAdvisor
                                )
                            }
                            composable(OrbitRoutes.COVERAGE) {
                                CoverageScreen(
                                    coverage = coverageState,
                                    onRefreshLocation = { viewModel.refreshCoverageLocation(context) }
                                )
                            }
                            composable(OrbitRoutes.SPEED_TEST) {
                                SpeedTestScreen(
                                    speedResult = speedResult,
                                    isRunning = isRunningSpeed,
                                    telemetry = telemetry,
                                    onRunSpeedTest = viewModel::runSpeedTest
                                )
                            }
                            composable(OrbitRoutes.DEVICES) {
                                DevicesScreen(
                                    compatibility = compatibility,
                                    registeredDevices = devicesState,
                                    onRescanDevice = {
                                        viewModel.onRuntimePermissionsUpdated()
                                        viewModel.runCompatibilityScan()
                                    }
                                )
                            }
                            composable(OrbitRoutes.LOGS) {
                                LogsScreen(
                                    logsState = logsState,
                                    onDeleteLog = viewModel::deleteConnectionLog
                                )
                            }
                            composable(OrbitRoutes.SETTINGS) {
                                SettingsScreen(
                                    preferences = preferences,
                                    onToggleDataSaver = viewModel::toggleDataSaver,
                                    onToggleBatteryConservation = viewModel::toggleBatteryConservation,
                                    onToggleAutoFallback = viewModel::toggleAutoFallbackConsent,
                                    onToggleAnonymize = viewModel::toggleAnonymizeTelemetry,
                                    onToggleDarkTheme = viewModel::toggleDarkTheme
                                )
                            }
                            composable(OrbitRoutes.ACCOUNT) {
                                AccountScreen(
                                    userEmail = userEmail,
                                    userDisplayName = userDisplayName,
                                    userId = currentUserId,
                                    auditEvents = auditEventsState,
                                    onSignOut = {
                                        signOutUser(credentialManager, scope)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
