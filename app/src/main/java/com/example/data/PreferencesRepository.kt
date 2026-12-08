package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "tournegar_settings")

data class StudioPreferences(
    val darkTheme: Boolean = true,
    val autoOptimizeCamera: Boolean = true,
    val defaultCameraPreset: CameraPreset = CameraPreset.AUTO_PRO,
    val gridOverlayEnabled: Boolean = true,
    val gyroMagicWindowDefault: Boolean = true,
    val hapticSnapFeedback: Boolean = true
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val AUTO_OPTIMIZE_CAMERA = booleanPreferencesKey("auto_optimize_camera")
        val DEFAULT_PRESET = stringPreferencesKey("default_preset")
        val GRID_OVERLAY = booleanPreferencesKey("grid_overlay")
        val GYRO_MAGIC_WINDOW = booleanPreferencesKey("gyro_magic_window")
        val HAPTIC_SNAP = booleanPreferencesKey("haptic_snap")
    }

    val preferencesFlow: Flow<StudioPreferences> = context.studioDataStore.data.map { prefs ->
        StudioPreferences(
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            autoOptimizeCamera = prefs[Keys.AUTO_OPTIMIZE_CAMERA] ?: true,
            defaultCameraPreset = CameraPreset.fromRaw(prefs[Keys.DEFAULT_PRESET] ?: CameraPreset.AUTO_PRO.name),
            gridOverlayEnabled = prefs[Keys.GRID_OVERLAY] ?: true,
            gyroMagicWindowDefault = prefs[Keys.GYRO_MAGIC_WINDOW] ?: true,
            hapticSnapFeedback = prefs[Keys.HAPTIC_SNAP] ?: true
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setAutoOptimizeCamera(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.AUTO_OPTIMIZE_CAMERA] = enabled }
    }

    suspend fun setDefaultCameraPreset(preset: CameraPreset) {
        context.studioDataStore.edit { it[Keys.DEFAULT_PRESET] = preset.name }
    }

    suspend fun setGridOverlay(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.GRID_OVERLAY] = enabled }
    }

    suspend fun setGyroMagicWindow(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.GYRO_MAGIC_WINDOW] = enabled }
    }

    suspend fun setHapticSnap(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.HAPTIC_SNAP] = enabled }
    }
}
