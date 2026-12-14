package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.NetworkPreferences
import com.example.model.NetworkRoutingMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.orbitPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "smart_orbit_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val DATA_SAVER_CONSTRAINED = booleanPreferencesKey("data_saver_constrained")
        val BATTERY_CONSERVATION = booleanPreferencesKey("battery_conservation")
        val AUTO_FALLBACK_CONSENT = booleanPreferencesKey("auto_fallback_consent")
        val ANONYMIZE_TELEMETRY = booleanPreferencesKey("anonymize_telemetry")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val ROUTING_MODE = stringPreferencesKey("routing_mode")
    }

    val preferencesFlow: Flow<NetworkPreferences> = context.orbitPrefsDataStore.data.map { prefs ->
        val mode = prefs[Keys.ROUTING_MODE]?.let { raw ->
            runCatching { NetworkRoutingMode.valueOf(raw) }.getOrNull()
        } ?: NetworkRoutingMode.AUTO
        NetworkPreferences(
            dataSaverOnConstrained = prefs[Keys.DATA_SAVER_CONSTRAINED] ?: true,
            batteryConservationMode = prefs[Keys.BATTERY_CONSERVATION] ?: false,
            autoFallbackWithConsent = prefs[Keys.AUTO_FALLBACK_CONSENT] ?: true,
            anonymizeTelemetry = prefs[Keys.ANONYMIZE_TELEMETRY] ?: true,
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            preferredRoutingMode = mode
        )
    }

    suspend fun updatePreferences(transform: (NetworkPreferences) -> NetworkPreferences) {
        context.orbitPrefsDataStore.edit { prefs ->
            val currentMode = prefs[Keys.ROUTING_MODE]?.let { raw ->
                runCatching { NetworkRoutingMode.valueOf(raw) }.getOrNull()
            } ?: NetworkRoutingMode.AUTO
            val current = NetworkPreferences(
                dataSaverOnConstrained = prefs[Keys.DATA_SAVER_CONSTRAINED] ?: true,
                batteryConservationMode = prefs[Keys.BATTERY_CONSERVATION] ?: false,
                autoFallbackWithConsent = prefs[Keys.AUTO_FALLBACK_CONSENT] ?: true,
                anonymizeTelemetry = prefs[Keys.ANONYMIZE_TELEMETRY] ?: true,
                darkTheme = prefs[Keys.DARK_THEME] ?: true,
                preferredRoutingMode = currentMode
            )
            val updated = transform(current)
            prefs[Keys.DATA_SAVER_CONSTRAINED] = updated.dataSaverOnConstrained
            prefs[Keys.BATTERY_CONSERVATION] = updated.batteryConservationMode
            prefs[Keys.AUTO_FALLBACK_CONSENT] = updated.autoFallbackWithConsent
            prefs[Keys.ANONYMIZE_TELEMETRY] = updated.anonymizeTelemetry
            prefs[Keys.DARK_THEME] = updated.darkTheme
            prefs[Keys.ROUTING_MODE] = updated.preferredRoutingMode.name
        }
    }
}
