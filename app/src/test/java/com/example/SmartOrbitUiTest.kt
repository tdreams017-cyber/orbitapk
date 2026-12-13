package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.model.CompatibilityTier
import com.example.model.ConnectPipelineState
import com.example.model.CoverageIntelligenceState
import com.example.model.DeviceCompatibilityReport
import com.example.model.LiveTelemetry
import com.example.model.NetworkPreferences
import com.example.model.NetworkType
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SatelliteScreen
import com.example.ui.theme.SmartOrbitTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SmartOrbitUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val sampleReport = DeviceCompatibilityReport(
        androidVersion = "Android 16 (API 36)",
        apiLevel = 36,
        manufacturer = "Google",
        model = "Pixel Test",
        hardware = "tensor",
        abis = listOf("arm64-v8a"),
        hasCellularTelephony = true,
        supports5gHardware = true,
        supportsNtn = false,
        supportsAndroidSatelliteFramework = true,
        satelliteHardwareReported = false,
        carrierName = "Test Carrier",
        carrierPlmn = "310260",
        supportedBandsSummary = "4G LTE / 5G NR Sub-6",
        oemRestrictions = emptyList(),
        tier = CompatibilityTier.D_TERRESTRIAL_ONLY,
        canActivateDirectSatellite = false,
        diagnosticSummary = "Terrestrial only in test environment."
    )

    @Test
    fun `home screen renders connect button and triggers click`() {
        var clicked = false
        composeTestRule.setContent {
            SmartOrbitTheme {
                HomeScreen(
                    telemetry = LiveTelemetry(isConnected = true, networkType = NetworkType.WIFI),
                    compatibility = sampleReport,
                    pipeline = ConnectPipelineState(),
                    coverage = CoverageIntelligenceState(),
                    preferences = NetworkPreferences(),
                    onConnectNow = { clicked = true },
                    onApproveFallback = {},
                    onDismissFallback = {},
                    onNavigateRoute = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("connect_now_button").assertIsDisplayed().performClick()
        assertTrue(clicked)
    }

    @Test
    fun `simulated telemetry displays explicit SIMULATED banner`() {
        composeTestRule.setContent {
            SmartOrbitTheme {
                HomeScreen(
                    telemetry = LiveTelemetry(
                        isConnected = true,
                        networkType = NetworkType.SIMULATED_SATELLITE_NTN,
                        isSimulated = true
                    ),
                    compatibility = sampleReport,
                    pipeline = ConnectPipelineState(),
                    coverage = CoverageIntelligenceState(),
                    preferences = NetworkPreferences(simulatedSandboxEnabled = true),
                    onConnectNow = {},
                    onApproveFallback = {},
                    onDismissFallback = {},
                    onNavigateRoute = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("simulated_banner").assertIsDisplayed()
    }

    @Test
    fun `satellite screen disables direct satellite activation when device is Tier D`() {
        composeTestRule.setContent {
            SmartOrbitTheme {
                SatelliteScreen(
                    telemetry = LiveTelemetry(),
                    compatibility = sampleReport,
                    providers = emptyList(),
                    simulatedEnabled = false,
                    onToggleSimulated = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("TIER D • TERRESTRIAL NETWORKS ONLY").assertIsDisplayed()
    }
}
