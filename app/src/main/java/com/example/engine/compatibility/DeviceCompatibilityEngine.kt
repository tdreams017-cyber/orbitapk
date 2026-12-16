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
        val androidVersion = "أندرويد ${Build.VERSION.RELEASE} (API $apiLevel)"
        val supportsAndroidSatelliteFramework = apiLevel >= 35

        var satelliteSupportedByOs = false
        val oemRestrictions = mutableListOf<String>()
        val hasSatelliteFeature = runCatching {
            pm.hasSystemFeature("android.hardware.telephony.satellite")
        }.getOrDefault(false)

        if (supportsAndroidSatelliteFramework) {
            try {
                val satelliteManagerClass = Class.forName("android.telephony.satellite.SatelliteManager")
                val service = context.getSystemService(satelliteManagerClass)
                if (service != null) {
                    satelliteSupportedByOs = true
                } else {
                    oemRestrictions.add("خدمة SatelliteManager غير مفعّلة في هذا البناء من الشركة المصنّعة")
                }
            } catch (_: Throwable) {
                oemRestrictions.add("واجهة SatelliteManager غير متاحة في نظام التشغيل الحالي")
            }
        } else {
            oemRestrictions.add("يتطلب إطار الاتصال الفضائي الأصلي نظام أندرويد 15 (API 35) أو أحدث")
        }

        val hasPhoneStatePermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        val hasLocationPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val simStateLabel = when (runCatching { telephony?.simState }.getOrNull()) {
            TelephonyManager.SIM_STATE_READY -> "شريحة SIM جاهزة"
            TelephonyManager.SIM_STATE_ABSENT -> "لا توجد شريحة SIM"
            TelephonyManager.SIM_STATE_PIN_REQUIRED -> "الشريحة مقفلة برمز PIN"
            TelephonyManager.SIM_STATE_PUK_REQUIRED -> "الشريحة مقفلة برمز PUK"
            TelephonyManager.SIM_STATE_NOT_READY -> "الشريحة قيد التهيئة"
            else -> "حالة الشريحة غير معروفة"
        }

        val mobileDataEnabled = if (hasPhoneStatePermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { telephony?.isDataEnabled == true }.getOrDefault(false)
        } else {
            false
        }

        val isServiceStateNtnActive = if (apiLevel >= 35 && hasPhoneStatePermission && hasLocationPermission) {
            runCatching { telephony?.serviceState?.isUsingNonTerrestrialNetwork == true }.getOrDefault(false)
        } else {
            false
        }

        val carrierName = runCatching {
            val raw = telephony?.networkOperatorName?.takeIf { it.isNotBlank() }
                ?: telephony?.simOperatorName?.takeIf { it.isNotBlank() }
            raw ?: "لا يوجد مشغّل نشط"
        }.getOrDefault("غير متاح")

        val carrierPlmn = runCatching {
            telephony?.networkOperator?.takeIf { it.isNotBlank() }
                ?: telephony?.simOperator?.takeIf { it.isNotBlank() }
                ?: "غير متاح"
        }.getOrDefault("غير متاح")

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
            oemRestrictions.add("لم يُمنح إذن READ_PHONE_STATE؛ امنحه لقراءة تفاصيل المودم وحالة NTN الفعلية")
        }
        if (!hasLocationPermission) {
            oemRestrictions.add("لم يُمنح إذن الموقع التقريبي؛ امنحه لقراءة ServiceState والقطاع اللاسلكي")
        }
        if (!hasTelephony) {
            oemRestrictions.add("الجهاز لا يحتوي على مودم اتصال خلوي (FEATURE_TELEPHONY)")
        }

        val supportsNtn = hasTransportSatellite || isServiceStateNtnActive || hasSatelliteFeature || (satelliteSupportedByOs && hasTelephony)

        val tier = when {
            !hasTelephony -> CompatibilityTier.E_EXTERNAL_HARDWARE_REQUIRED
            (hasTransportSatellite || isServiceStateNtnActive) && satelliteSupportedByOs -> CompatibilityTier.A_DIRECT_SATELLITE
            (satelliteSupportedByOs || hasSatelliteFeature) && carrierPlmn != "غير متاح" -> CompatibilityTier.B_CARRIER_SATELLITE
            satelliteSupportedByOs || hasSatelliteFeature -> CompatibilityTier.C_SATELLITE_MESSAGING_ONLY
            else -> CompatibilityTier.D_TERRESTRIAL_ONLY
        }

        val canActivateDirectSatellite = tier == CompatibilityTier.A_DIRECT_SATELLITE ||
            (tier == CompatibilityTier.B_CARRIER_SATELLITE && (hasTransportSatellite || isServiceStateNtnActive))

        val bandsSummary = buildString {
            if (hasTelephony) {
                append("4G LTE / ")
                append(if (supports5gModem) "5G NR Sub-6" else "3G / 4G قياسي")
                if (supportsNtn) append(" / 3GPP NTN (n255/n256)")
            } else {
                append("Wi-Fi / إيثرنت فقط")
            }
        }

        val diagnosticSummary = when (tier) {
            CompatibilityTier.A_DIRECT_SATELLITE ->
                "تم رصد قناة اتصال فضائي مباشر NTN نشطة عبر إطار أندرويد للأقمار الصناعية."
            CompatibilityTier.B_CARRIER_SATELLITE ->
                "نظام أندرويد 15+ والمودم جاهزان لـ NTN؛ تفعيل بيانات الأقمار الصناعية يعتمد على إشارة وتجوال المشغّل ($carrierName)."
            CompatibilityTier.C_SATELLITE_MESSAGING_ONLY ->
                "إطار الأقمار الصناعية متاح بالنظام بدون تفعيل باقة NTN من مشغّل الاتصالات."
            CompatibilityTier.D_TERRESTRIAL_ONLY ->
                "الجهاز مصنّف للشبكات الأرضية (5G / 4G / Wi-Fi). يعمل التطبيق فعلياً عبر ربط وقياس الشبكات المتاحة مع جاهزية إدارة النطاق المقيد."
            CompatibilityTier.E_EXTERNAL_HARDWARE_REQUIRED ->
                "لا يوجد مودم خلوي مدمج؛ يعمل الجهاز فعلياً عبر Wi-Fi أو الإيثرنت أو محطة فضائية خارجية."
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
            hasTelephonySatelliteFeature = hasSatelliteFeature,
            isServiceStateNtnActive = isServiceStateNtnActive,
            satelliteHardwareReported = hasTransportSatellite || hasSatelliteFeature,
            simStateLabel = simStateLabel,
            mobileDataEnabled = mobileDataEnabled,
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
