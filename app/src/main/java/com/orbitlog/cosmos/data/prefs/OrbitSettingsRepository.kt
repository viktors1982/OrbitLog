package com.orbitlog.cosmos.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.orbitlog.cosmos.data.model.AppThemeMode
import com.orbitlog.cosmos.data.model.ObserverLocation
import com.orbitlog.cosmos.data.model.SensorPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.orbitSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "orbitlog_settings"
)

data class OrbitSettings(
    val themeMode: AppThemeMode = AppThemeMode.OLED_BLACK,
    val observerLatDeg: Double = ObserverLocation.DEFAULT_LAT,
    val observerLonDeg: Double = ObserverLocation.DEFAULT_LON,
    val observerLabel: String = ObserverLocation.DEFAULT_LABEL,
    val networkOptInEnabled: Boolean = false,
    val sqmCalibrationOffset: Double = 0.0,
    val manualBortleClass: Int = 6,
    val sensorPreset: SensorPreset = SensorPreset.FULL_FRAME,
    val focalLengthMm: Int = 24,
    val apertureFStop: Double = 1.8,
    val demoModeActive: Boolean = false
) {
    val observerLocation: ObserverLocation
        get() = ObserverLocation(observerLatDeg, observerLonDeg, observerLabel)
}

class OrbitSettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val OBSERVER_LAT = doublePreferencesKey("observer_lat")
        val OBSERVER_LON = doublePreferencesKey("observer_lon")
        val OBSERVER_LABEL = stringPreferencesKey("observer_label")
        val NETWORK_OPT_IN = booleanPreferencesKey("network_opt_in")
        val SQM_OFFSET = doublePreferencesKey("sqm_offset")
        val MANUAL_BORTLE = intPreferencesKey("manual_bortle")
        val SENSOR_PRESET = stringPreferencesKey("sensor_preset")
        val FOCAL_LENGTH_MM = intPreferencesKey("focal_length_mm")
        val APERTURE_FSTOP = doublePreferencesKey("aperture_fstop")
        val DEMO_MODE_ACTIVE = booleanPreferencesKey("demo_mode_active")
    }

    val settingsFlow: Flow<OrbitSettings> = context.orbitSettingsDataStore.data.map { prefs ->
        OrbitSettings(
            themeMode = prefs[Keys.THEME_MODE]
                ?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
                ?: AppThemeMode.OLED_BLACK,
            observerLatDeg = (prefs[Keys.OBSERVER_LAT] ?: ObserverLocation.DEFAULT_LAT).coerceIn(-90.0, 90.0),
            observerLonDeg = (prefs[Keys.OBSERVER_LON] ?: ObserverLocation.DEFAULT_LON).coerceIn(-180.0, 180.0),
            observerLabel = prefs[Keys.OBSERVER_LABEL]?.ifBlank { ObserverLocation.DEFAULT_LABEL }
                ?: ObserverLocation.DEFAULT_LABEL,
            networkOptInEnabled = prefs[Keys.NETWORK_OPT_IN] ?: false,
            sqmCalibrationOffset = (prefs[Keys.SQM_OFFSET] ?: 0.0).coerceIn(-3.0, 3.0),
            manualBortleClass = (prefs[Keys.MANUAL_BORTLE] ?: 6).coerceIn(1, 9),
            sensorPreset = prefs[Keys.SENSOR_PRESET]
                ?.let { runCatching { SensorPreset.valueOf(it) }.getOrNull() }
                ?: SensorPreset.FULL_FRAME,
            focalLengthMm = (prefs[Keys.FOCAL_LENGTH_MM] ?: 24).coerceIn(8, 2000),
            apertureFStop = (prefs[Keys.APERTURE_FSTOP] ?: 1.8).coerceIn(1.0, 22.0),
            demoModeActive = prefs[Keys.DEMO_MODE_ACTIVE] ?: false
        )
    }

    suspend fun getSnapshot(): OrbitSettings = settingsFlow.first()

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.orbitSettingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setObserverLocation(latDeg: Double, lonDeg: Double, label: String) {
        context.orbitSettingsDataStore.edit {
            it[Keys.OBSERVER_LAT] = latDeg.coerceIn(-90.0, 90.0)
            it[Keys.OBSERVER_LON] = lonDeg.coerceIn(-180.0, 180.0)
            it[Keys.OBSERVER_LABEL] = label.trim().ifEmpty { ObserverLocation.DEFAULT_LABEL }
        }
    }

    suspend fun setNetworkOptIn(enabled: Boolean) {
        context.orbitSettingsDataStore.edit { it[Keys.NETWORK_OPT_IN] = enabled }
    }

    suspend fun setSqmCalibration(offsetMag: Double, bortleClass: Int) {
        context.orbitSettingsDataStore.edit {
            it[Keys.SQM_OFFSET] = offsetMag.coerceIn(-3.0, 3.0)
            it[Keys.MANUAL_BORTLE] = bortleClass.coerceIn(1, 9)
        }
    }

    suspend fun setAstroPhotoDefaults(preset: SensorPreset, focalMm: Int, aperture: Double) {
        context.orbitSettingsDataStore.edit {
            it[Keys.SENSOR_PRESET] = preset.name
            it[Keys.FOCAL_LENGTH_MM] = focalMm.coerceIn(8, 2000)
            it[Keys.APERTURE_FSTOP] = aperture.coerceIn(1.0, 22.0)
        }
    }

    suspend fun setDemoModeActive(active: Boolean) {
        context.orbitSettingsDataStore.edit { it[Keys.DEMO_MODE_ACTIVE] = active }
    }
}
