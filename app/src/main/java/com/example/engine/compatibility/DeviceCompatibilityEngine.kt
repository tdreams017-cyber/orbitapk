package com.example.engine.compatibility

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.model.CompatibilityTier
import com.example.model.DeviceCompatibilityReport

class DeviceCompatibilityEngine(private val context: Context) {

    fun inspectDevice(): DeviceCompatibilityReport {
        val pm = context.packageManager
        val hasTelephony = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
        val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

        val apiLevel = Build.VERSION.SDK_INT
        val androidVersion = "Android ${Build.VERSION.RELEASE} (API $apiLevel)"
        val supportsAndroidSatelliteFramework = apiLevel >= 35

        var satelliteSupportedByOs = false
        val oemRestrictions = mutableListOf<String>()

        if (supportsAndroidSatelliteFramework) {
            try {
                val satelliteManagerClass = Class.forName("android.telephony.satellite.SatelliteManager")
                val service = context.getSystemService(satelliteManagerClass)
                if (service != null) {
                    satelliteSupportedByOs = true
                } else {
                    oemRestrictions.add("SatelliteManager system service returned null on this build/OEM")
                }
            } catch (_: Throwable) {
                oemRestrictions.add("SatelliteManager class unavailable on current firmware")
            }
        } else {
            oemRestrictions.add("Android 15+ (API 35+) is required for native SatelliteManager APIs")
        }

        val hasPhoneStatePermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        val carrierName = runCatching {
            val raw = telephony?.networkOperatorName?.takeIf { it.isNotBlank() }
                ?: telephony?.simOperatorName?.takeIf { it.isNotBlank() }
            raw ?: "No Active SIM / Carrier"
        }.getOrDefault("Unavailable")

        val carrierPlmn = runCatching {
            telephony?.networkOperator?.takeIf { it.isNotBlank() }
                ?: telephony?.simOperator?.takeIf { it.isNotBlank() }
                ?: "N/A"
        }.getOrDefault("N/A")

        val activeNetwork = connectivity?.activeNetwork
        val caps = activeNetwork?.let { connectivity.getNetworkCapabilities(it) }
        val hasTransportSatellite = if (apiLevel >= 35 && caps != null) {
            runCatching { caps.hasTransport(NetworkCapabilities.TRANSPORT_SATELLITE) }.getOrDefault(false)
        } else {
            false
        }

        val supports5gModem = if (apiLevel >= Build.VERSION_CODES.Q && hasTelephony) {
            runCatching {
                if (hasPhoneStatePermission && telephony != null) {
                    val dataType = telephony.dataNetworkType
                    dataType == TelephonyManager.NETWORK_TYPE_NR ||
                        (telephony.supportedRadioAccessFamily and TelephonyManager.NETWORK_TYPE_BITMASK_NR) != 0L
                } else {
                    apiLevel >= Build.VERSION_CODES.R
                }
            }.getOrDefault(apiLevel >= Build.VERSION_CODES.R)
        } else {
            false
        }

        if (!hasPhoneStatePermission) {
            oemRestrictions.add("READ_PHONE_STATE not granted; deep modem radio-access bitmask inspection limited")
        }
        if (!hasTelephony) {
            oemRestrictions.add("Device reports no FEATURE_TELEPHONY cellular baseband")
        }

        val supportsNtn = hasTransportSatellite || (satelliteSupportedByOs && hasTelephony)

        val tier = when {
            !hasTelephony -> CompatibilityTier.E_EXTERNAL_HARDWARE_REQUIRED
            hasTransportSatellite && satelliteSupportedByOs -> CompatibilityTier.A_DIRECT_SATELLITE
            satelliteSupportedByOs && carrierPlmn != "N/A" -> CompatibilityTier.B_CARRIER_SATELLITE
            satelliteSupportedByOs -> CompatibilityTier.C_SATELLITE_MESSAGING_ONLY
            else -> CompatibilityTier.D_TERRESTRIAL_ONLY
        }

        val canActivateDirectSatellite = tier == CompatibilityTier.A_DIRECT_SATELLITE ||
            (tier == CompatibilityTier.B_CARRIER_SATELLITE && hasTransportSatellite)

        val bandsSummary = buildString {
            if (hasTelephony) {
                append("4G LTE / ")
                append(if (supports5gModem) "5G NR Sub-6" else "Legacy 3G/4G")
                if (supportsNtn) append(" / 3GPP NTN Capable")
            } else {
                append("Wi-Fi / Ethernet Only")
            }
        }

        val diagnosticSummary = when (tier) {
            CompatibilityTier.A_DIRECT_SATELLITE ->
                "Active Direct-to-Device satellite transport detected via Android Satellite Framework."
            CompatibilityTier.B_CARRIER_SATELLITE ->
                "Android 15+ Satellite Framework present; live NTN data depends on carrier entitlement ($carrierName)."
            CompatibilityTier.C_SATELLITE_MESSAGING_ONLY ->
                "Satellite Framework detected without active carrier NTN data provisioning."
            CompatibilityTier.D_TERRESTRIAL_ONLY ->
                "Classified Terrestrial Only (4G/5G/Wi-Fi). Direct satellite activation is disabled to prevent false claims."
            CompatibilityTier.E_EXTERNAL_HARDWARE_REQUIRED ->
                "No cellular modem detected; external satellite terminal or Wi-Fi backhaul is required."
        }

        return DeviceCompatibilityReport(
            androidVersion = androidVersion,
            apiLevel = apiLevel,
            manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
            model = Build.MODEL,
            hardware = Build.HARDWARE,
            abis = Build.SUPPORTED_ABIS.toList(),
            hasCellularTelephony = hasTelephony,
            supports5gHardware = supports5gModem,
            supportsNtn = supportsNtn,
            supportsAndroidSatelliteFramework = supportsAndroidSatelliteFramework,
            satelliteHardwareReported = hasTransportSatellite,
            carrierName = carrierName,
            carrierPlmn = carrierPlmn,
            supportedBandsSummary = bandsSummary,
            oemRestrictions = oemRestrictions,
            tier = tier,
            canActivateDirectSatellite = canActivateDirectSatellite,
            diagnosticSummary = diagnosticSummary
        )
    }
}
