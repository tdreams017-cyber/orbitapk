package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.NetworkPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.orbitPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "smart_orbit_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val DATA_SAVER_CONSTRAINED = booleanPreferencesKey("data_saver_constrained")
        val BATTERY_CONSERVATION = booleanPreferencesKey("battery_conservation")
        val AUTO_FALLBACK_CONSENT = booleanPreferencesKey("auto_fallback_consent")
        val ANONYMIZE_TELEMETRY = booleanPreferencesKey("anonymize_telemetry")
        val SIMULATED_SANDBOX = booleanPreferencesKey("simulated_sandbox")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val ARABIC_LABELS = booleanPreferencesKey("arabic_labels")
    }

    val preferencesFlow: Flow<NetworkPreferences> = context.orbitPrefsDataStore.data.map { prefs ->
        NetworkPreferences(
            dataSaverOnConstrained = prefs[Keys.DATA_SAVER_CONSTRAINED] ?: true,
            batteryConservationMode = prefs[Keys.BATTERY_CONSERVATION] ?: false,
            autoFallbackWithConsent = prefs[Keys.AUTO_FALLBACK_CONSENT] ?: true,
            anonymizeTelemetry = prefs[Keys.ANONYMIZE_TELEMETRY] ?: true,
            simulatedSandboxEnabled = prefs[Keys.SIMULATED_SANDBOX] ?: false,
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            arabicLabelsEnabled = prefs[Keys.ARABIC_LABELS] ?: false
        )
    }

    suspend fun updatePreferences(transform: (NetworkPreferences) -> NetworkPreferences) {
        context.orbitPrefsDataStore.edit { prefs ->
            val current = NetworkPreferences(
                dataSaverOnConstrained = prefs[Keys.DATA_SAVER_CONSTRAINED] ?: true,
                batteryConservationMode = prefs[Keys.BATTERY_CONSERVATION] ?: false,
                autoFallbackWithConsent = prefs[Keys.AUTO_FALLBACK_CONSENT] ?: true,
                anonymizeTelemetry = prefs[Keys.ANONYMIZE_TELEMETRY] ?: true,
                simulatedSandboxEnabled = prefs[Keys.SIMULATED_SANDBOX] ?: false,
                darkTheme = prefs[Keys.DARK_THEME] ?: true,
                arabicLabelsEnabled = prefs[Keys.ARABIC_LABELS] ?: false
            )
            val updated = transform(current)
            prefs[Keys.DATA_SAVER_CONSTRAINED] = updated.dataSaverOnConstrained
            prefs[Keys.BATTERY_CONSERVATION] = updated.batteryConservationMode
            prefs[Keys.AUTO_FALLBACK_CONSENT] = updated.autoFallbackWithConsent
            prefs[Keys.ANONYMIZE_TELEMETRY] = updated.anonymizeTelemetry
            prefs[Keys.SIMULATED_SANDBOX] = updated.simulatedSandboxEnabled
            prefs[Keys.DARK_THEME] = updated.darkTheme
            prefs[Keys.ARABIC_LABELS] = updated.arabicLabelsEnabled
        }
    }
}
