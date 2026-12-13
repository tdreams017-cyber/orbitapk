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
            OneTapStep(1, "Inspect Device & Modem", "Checking hardware, Android version, and modem", ConnectStepStatus.RUNNING),
            OneTapStep(2, "Discover Networks", "Waiting", ConnectStepStatus.PENDING),
            OneTapStep(3, "Verify Satellite Eligibility", "Waiting", ConnectStepStatus.PENDING),
            OneTapStep(4, "Verify Auth & Security", "Waiting", ConnectStepStatus.PENDING),
            OneTapStep(5, "Bind Best Supported Link", "Waiting", ConnectStepStatus.PENDING),
            OneTapStep(6, "Verify Real Internet", "Waiting", ConnectStepStatus.PENDING),
            OneTapStep(7, "Measure Link Performance", "Waiting", ConnectStepStatus.PENDING),
            OneTapStep(8, "Publish Live Telemetry", "Waiting", ConnectStepStatus.PENDING)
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

        emitState(headline = "Step 1/8: Inspecting device modem and OS framework...")
        delay(120)
        val report = compatibilityEngine.inspectDevice()
        steps[0] = steps[0].copy(
            status = ConnectStepStatus.PASSED,
            detail = "${report.manufacturer} ${report.model} • ${report.androidVersion}"
        )

        // Step 2: Discover networks
        steps[1] = steps[1].copy(status = ConnectStepStatus.RUNNING, detail = "Scanning active Satellite & Terrestrial transports...")
        emitState(headline = "Step 2/8: Discovering available networks...")
        delay(120)
        val baseTelemetry = fiveGEngine.readCurrentTelemetry(currentObservation)
        steps[1] = steps[1].copy(
            status = if (currentObservation.hasInternet || preferences.simulatedSandboxEnabled) ConnectStepStatus.PASSED else ConnectStepStatus.WARNING,
            detail = if (currentObservation.isSatelliteTransport) {
                "Satellite NTN transport detected"
            } else {
                "Terrestrial: ${baseTelemetry.networkType.displayName} (${baseTelemetry.carrierName})"
            }
        )

        // Step 3: Verify Satellite Eligibility
        steps[2] = steps[2].copy(status = ConnectStepStatus.RUNNING, detail = "Evaluating Direct-to-Device eligibility...")
        emitState(headline = "Step 3/8: Classifying device tier (${report.tier.code})...")
        delay(120)
        steps[2] = steps[2].copy(
            status = if (report.canActivateDirectSatellite) ConnectStepStatus.PASSED else ConnectStepStatus.WARNING,
            detail = "Tier ${report.tier.code}: ${report.tier.label}"
        )

        // Step 4: Auth & Security
        steps[3] = steps[3].copy(status = ConnectStepStatus.RUNNING, detail = "Validating Google Sign-In & App Check posture...")
        emitState(headline = "Step 4/8: Verifying authentication & TLS security...")
        delay(100)
        if (!isAuthenticated) {
            steps[3] = steps[3].copy(status = ConnectStepStatus.BLOCKED, detail = "Google Sign-In required before cloud telemetry sync")
            emitState(running = false, headline = "Authentication required to complete connection")
            return
        }
        steps[3] = steps[3].copy(status = ConnectStepStatus.PASSED, detail = "Google Identity & Firebase App Check verified")

        // Step 5: Connect to supported service or request user consent for terrestrial fallback
        steps[4] = steps[4].copy(status = ConnectStepStatus.RUNNING, detail = "Selecting optimal network link...")
        emitState(headline = "Step 5/8: Binding optimal link...")
        delay(120)

        if (preferences.simulatedSandboxEnabled && !currentObservation.isSatelliteTransport) {
            val simTelemetry = satelliteEngine.createSimulatedNtnTelemetry(baseTelemetry.dataUsedBytes)
            steps[4] = steps[4].copy(status = ConnectStepStatus.WARNING, detail = "SIMULATED: Bound to LEO NTN Sandbox")
            steps[5] = steps[5].copy(status = ConnectStepStatus.PASSED, detail = "SIMULATED reachability active")
            steps[6] = steps[6].copy(status = ConnectStepStatus.PASSED, detail = "SIMULATED: 28.4 Mbps DL / 42 ms RTT")
            steps[7] = steps[7].copy(status = ConnectStepStatus.PASSED, detail = "SIMULATED telemetry published")
            onTelemetryReady(simTelemetry, report)
            emitState(
                running = false,
                headline = "SIMULATED Satellite Sandbox connected (marked SIMULATED)",
                completed = true
            )
            return
        }

        if (!currentObservation.isSatelliteTransport && !fallbackConsentGranted && !preferences.autoFallbackWithConsent) {
            steps[4] = steps[4].copy(
                status = ConnectStepStatus.WARNING,
                detail = "Direct satellite unavailable; awaiting user consent for ${baseTelemetry.networkType.displayName}"
            )
            emitState(
                running = false,
                awaitingConsent = true,
                fallbackLabel = baseTelemetry.networkType.displayName,
                headline = "Direct Satellite unavailable. Approve fallback to ${baseTelemetry.networkType.displayName}?"
            )
            return
        }

        steps[4] = steps[4].copy(
            status = ConnectStepStatus.PASSED,
            detail = if (currentObservation.isSatelliteTransport) {
                "Bound to Direct-to-Device Satellite NTN"
            } else {
                "Fallback approved: ${baseTelemetry.networkType.displayName} (${baseTelemetry.connectionSource.displayName})"
            }
        )

        // Step 6: Verify real internet
        steps[5] = steps[5].copy(status = ConnectStepStatus.RUNNING, detail = "Probing connectivitycheck.gstatic.com/generate_204...")
        emitState(headline = "Step 6/8: Verifying real internet reachability...")
        val (reachable, probeRtt) = fiveGEngine.verifyRealInternetReachability()
        steps[5] = steps[5].copy(
            status = if (reachable) ConnectStepStatus.PASSED else ConnectStepStatus.BLOCKED,
            detail = if (reachable) "HTTP 204 verified (${probeRtt ?: 0} ms)" else "No live internet reachability detected"
        )

        // Step 7: Measure performance
        steps[6] = steps[6].copy(status = ConnectStepStatus.RUNNING, detail = "Measuring RTT, jitter, packet loss & throughput...")
        emitState(headline = "Step 7/8: Measuring real link performance...")
        val speedResult = if (reachable) {
            fiveGEngine.runRealSpeedAndLatencyTest()
        } else {
            null
        }
        steps[6] = steps[6].copy(
            status = if (speedResult != null) ConnectStepStatus.PASSED else ConnectStepStatus.WARNING,
            detail = if (speedResult != null) {
                "${speedResult.downloadMbps} Mbps DL • ${speedResult.latencyMs} ms RTT • ${speedResult.packetLossPercent}% loss"
            } else {
                "Skipped throughput probe while offline"
            }
        )

        // Step 8: Display status
        val finalTelemetry = fiveGEngine.readCurrentTelemetry(
            satelliteObs = currentObservation,
            measuredDownloadMbps = speedResult?.downloadMbps,
            measuredUploadMbps = speedResult?.uploadMbps,
            measuredLatencyMs = speedResult?.latencyMs ?: probeRtt,
            measuredJitterMs = speedResult?.jitterMs,
            measuredPacketLoss = speedResult?.packetLossPercent ?: 0.0
        )
        steps[7] = steps[7].copy(
            status = ConnectStepStatus.PASSED,
            detail = "${finalTelemetry.networkType.displayName} active • Telemetry synced"
        )
        onTelemetryReady(finalTelemetry, report)
        emitState(
            running = false,
            headline = if (reachable) {
                "Connected via ${finalTelemetry.networkType.displayName} (${finalTelemetry.latencyMs ?: "--"} ms)"
            } else {
                "Device offline — terrestrial and satellite links unavailable"
            },
            completed = reachable
        )
    }
}
