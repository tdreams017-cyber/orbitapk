package com.example

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import com.example.engine.OneTapConnectOrchestrator
import com.example.engine.compatibility.DeviceCompatibilityEngine
import com.example.engine.fiveg.Orbit5gEngine
import com.example.engine.satellite.SatelliteConnectivityEngine
import com.example.engine.satellite.SatelliteLinkObservation
import com.example.model.CompatibilityTier
import com.example.model.ConnectStepStatus
import com.example.model.HandoverState
import com.example.model.NetworkPreferences
import com.example.model.NetworkType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SmartOrbitEnginesTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `compatibility engine classifies non-satellite Robolectric device conservatively`() {
        val engine = DeviceCompatibilityEngine(context)
        val report = engine.inspectDevice()
        assertEquals(36, report.apiLevel)
        assertFalse(report.canActivateDirectSatellite)
        assertTrue(
            report.tier == CompatibilityTier.B_CARRIER_SATELLITE ||
                report.tier == CompatibilityTier.C_SATELLITE_MESSAGING_ONLY ||
                report.tier == CompatibilityTier.D_TERRESTRIAL_ONLY ||
                report.tier == CompatibilityTier.E_EXTERNAL_HARDWARE_REQUIRED
        )
    }

    @Test
    fun `satellite engine tags simulated telemetry explicitly as SIMULATED`() {
        val engine = SatelliteConnectivityEngine(context)
        val sim = engine.createSimulatedNtnTelemetry(baseBytes = 2048L)
        assertTrue(sim.isSimulated)
        assertFalse(sim.isSatelliteActive)
        assertEquals(NetworkType.SIMULATED_SATELLITE_NTN, sim.networkType)
        assertTrue(sim.signalQualityLabel.contains("SIMULATED"))
        assertTrue(sim.activeRadioDetail.contains("SIMULATED"))
    }

    @Test
    fun `satellite engine detects TRANSPORT_SATELLITE when OS reports satellite capability`() {
        val engine = SatelliteConnectivityEngine(context)
        val caps = ShadowNetworkCapabilities.newInstance()
        val shadowCaps = shadowOf(caps)
        shadowCaps.addTransportType(NetworkCapabilities.TRANSPORT_SATELLITE)
        shadowCaps.addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        shadowCaps.addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

        val obs = engine.evaluateCapabilities(caps)
        assertTrue(obs.hasInternet)
        assertTrue(obs.isValidated)
        assertTrue(obs.isSatelliteTransport)
        assertEquals(HandoverState.SATELLITE_ACTIVE, obs.handoverState)
    }

    @Test
    fun `5g engine never displays 5G on Wi-Fi or offline link`() {
        val engine = Orbit5gEngine(context)
        val obs = SatelliteLinkObservation(
            hasInternet = false,
            isValidated = false,
            isSatelliteTransport = false,
            isBandwidthConstrained = false,
            isMetered = false,
            downstreamKbps = 0,
            upstreamKbps = 0,
            handoverState = HandoverState.IDLE
        )
        val telemetry = engine.readCurrentTelemetry(obs)
        assertFalse(telemetry.is5gVerified)
        assertFalse(telemetry.isSatelliteActive)
    }

    @Test
    fun `one-tap orchestrator blocks unauthenticated connect at step 4`() = runTest {
        val compat = DeviceCompatibilityEngine(context)
        val sat = SatelliteConnectivityEngine(context)
        val fiveG = Orbit5gEngine(context)
        val orchestrator = OneTapConnectOrchestrator(compat, sat, fiveG)

        var lastState = com.example.model.ConnectPipelineState()
        var telemetryPublished = false
        orchestrator.executeOneTapConnect(
            isAuthenticated = false,
            preferences = NetworkPreferences(),
            currentObservation = SatelliteLinkObservation(false, false, false, false, false, 0, 0, HandoverState.IDLE),
            fallbackConsentGranted = false,
            onProgress = { lastState = it },
            onTelemetryReady = { _, _ -> telemetryPublished = true }
        )

        assertFalse(telemetryPublished)
        assertFalse(lastState.completedSuccessfully)
        assertEquals(ConnectStepStatus.BLOCKED, lastState.steps[3].status)
    }

    @Test
    fun `one-tap orchestrator awaits user consent when auto-fallback disabled and satellite unavailable`() = runTest {
        val compat = DeviceCompatibilityEngine(context)
        val sat = SatelliteConnectivityEngine(context)
        val fiveG = Orbit5gEngine(context)
        val orchestrator = OneTapConnectOrchestrator(compat, sat, fiveG)

        var lastState = com.example.model.ConnectPipelineState()
        orchestrator.executeOneTapConnect(
            isAuthenticated = true,
            preferences = NetworkPreferences(autoFallbackWithConsent = false, simulatedSandboxEnabled = false),
            currentObservation = SatelliteLinkObservation(true, true, false, false, false, 15000, 5000, HandoverState.TERRESTRIAL_ACTIVE),
            fallbackConsentGranted = false,
            onProgress = { lastState = it },
            onTelemetryReady = { _, _ -> }
        )

        assertTrue(lastState.awaitingFallbackConsent)
        assertEquals(ConnectStepStatus.WARNING, lastState.steps[4].status)
    }

    @Test
    fun `one-tap orchestrator connects in SIMULATED sandbox mode when enabled`() = runTest {
        val compat = DeviceCompatibilityEngine(context)
        val sat = SatelliteConnectivityEngine(context)
        val fiveG = Orbit5gEngine(context)
        val orchestrator = OneTapConnectOrchestrator(compat, sat, fiveG)

        var lastState = com.example.model.ConnectPipelineState()
        var capturedSimulated = false
        orchestrator.executeOneTapConnect(
            isAuthenticated = true,
            preferences = NetworkPreferences(simulatedSandboxEnabled = true),
            currentObservation = SatelliteLinkObservation(false, false, false, false, false, 0, 0, HandoverState.IDLE),
            fallbackConsentGranted = false,
            onProgress = { lastState = it },
            onTelemetryReady = { telemetry, _ -> capturedSimulated = telemetry.isSimulated }
        )

        assertTrue(capturedSimulated)
        assertTrue(lastState.completedSuccessfully)
        assertTrue(lastState.statusHeadline.contains("SIMULATED"))
    }
}
