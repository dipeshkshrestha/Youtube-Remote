package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppSettings
import java.security.SecureRandom
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.remoteDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "youtube_remote_settings")

class SettingsRepository(private val context: Context) {

  private object Keys {
    val EXTENSION_HOST_TOKEN = stringPreferencesKey("extension_host_token")

    val SEEK_STEP_SECONDS = intPreferencesKey("seek_step_seconds")
    val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
    val DARK_THEME_ONLY = booleanPreferencesKey("dark_theme_only")
    val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
    val HARDWARE_VOLUME_CONTROL = booleanPreferencesKey("hardware_volume_control")
    val MEDIA_NOTIFICATION_ENABLED = booleanPreferencesKey("media_notification_enabled")
  }

  val appSettings: Flow<AppSettings> =
    context.remoteDataStore.data.map { prefs ->
      AppSettings(
        seekStepSeconds = (prefs[Keys.SEEK_STEP_SECONDS] ?: 10).coerceIn(5, 60),
        hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
        darkThemeOnly = prefs[Keys.DARK_THEME_ONLY] ?: true,
        keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: false,
        hardwareVolumeControl = prefs[Keys.HARDWARE_VOLUME_CONTROL] ?: true,
        mediaNotificationEnabled = prefs[Keys.MEDIA_NOTIFICATION_ENABLED] ?: true,
      )
    }

  suspend fun getOrCreateExtensionHostToken(): String {
    val existing = context.remoteDataStore.data.first()[Keys.EXTENSION_HOST_TOKEN]?.trim().orEmpty()
    if (existing.length >= 32) return existing
    val bytes = ByteArray(32)
    SecureRandom().nextBytes(bytes)
    val generated = bytes.joinToString("") { "%02x".format(it) }
    context.remoteDataStore.edit { prefs -> prefs[Keys.EXTENSION_HOST_TOKEN] = generated }
    return generated
  }

  suspend fun rotateExtensionHostToken(): String {
    val bytes = ByteArray(32)
    SecureRandom().nextBytes(bytes)
    val generated = bytes.joinToString("") { "%02x".format(it) }
    context.remoteDataStore.edit { prefs -> prefs[Keys.EXTENSION_HOST_TOKEN] = generated }
    return generated
  }

  suspend fun updateSeekStep(seconds: Int) {
    context.remoteDataStore.edit { prefs ->
      prefs[Keys.SEEK_STEP_SECONDS] = seconds.coerceIn(5, 60)
    }
  }

  suspend fun updateHapticsEnabled(enabled: Boolean) {
    context.remoteDataStore.edit { prefs -> prefs[Keys.HAPTICS_ENABLED] = enabled }
  }

  suspend fun updateDarkThemeOnly(enabled: Boolean) {
    context.remoteDataStore.edit { prefs -> prefs[Keys.DARK_THEME_ONLY] = enabled }
  }

  suspend fun updateKeepScreenOn(enabled: Boolean) {
    context.remoteDataStore.edit { prefs -> prefs[Keys.KEEP_SCREEN_ON] = enabled }
  }

  suspend fun updateHardwareVolumeControl(enabled: Boolean) {
    context.remoteDataStore.edit { prefs -> prefs[Keys.HARDWARE_VOLUME_CONTROL] = enabled }
  }

  suspend fun updateMediaNotificationEnabled(enabled: Boolean) {
    context.remoteDataStore.edit { prefs -> prefs[Keys.MEDIA_NOTIFICATION_ENABLED] = enabled }
  }
}
