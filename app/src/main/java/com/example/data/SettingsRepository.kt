package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppSettings
import com.example.model.PairedComputer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.remoteDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "youtube_remote_settings")

class SettingsRepository(private val context: Context) {

  private object Keys {
    val PAIRED_HOST = stringPreferencesKey("paired_host")
    val PAIRED_PORT = intPreferencesKey("paired_port")
    val PAIRED_TOKEN = stringPreferencesKey("paired_token")
    val PAIRED_SERVER_NAME = stringPreferencesKey("paired_server_name")
    val PAIRED_LAST_CONNECTED = longPreferencesKey("paired_last_connected")

    val SEEK_STEP_SECONDS = intPreferencesKey("seek_step_seconds")
    val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
    val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
    val DARK_THEME_ONLY = booleanPreferencesKey("dark_theme_only")
    val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
    val HARDWARE_VOLUME_CONTROL = booleanPreferencesKey("hardware_volume_control")
    val MEDIA_NOTIFICATION_ENABLED = booleanPreferencesKey("media_notification_enabled")
  }

  val pairedComputer: Flow<PairedComputer?> =
    context.remoteDataStore.data.map { prefs ->
      val host = prefs[Keys.PAIRED_HOST]?.trim().orEmpty()
      val port = prefs[Keys.PAIRED_PORT] ?: 0
      val token = prefs[Keys.PAIRED_TOKEN]?.trim().orEmpty()
      if (host.isEmpty() || port !in 1..65535 || token.isEmpty()) {
        null
      } else {
        PairedComputer(
          host = host,
          port = port,
          token = token,
          serverName = prefs[Keys.PAIRED_SERVER_NAME] ?: "Desktop",
          lastConnectedAtMs = prefs[Keys.PAIRED_LAST_CONNECTED] ?: 0L,
        )
      }
    }

  val appSettings: Flow<AppSettings> =
    context.remoteDataStore.data.map { prefs ->
      AppSettings(
        seekStepSeconds = (prefs[Keys.SEEK_STEP_SECONDS] ?: 10).coerceIn(5, 60),
        autoReconnect = prefs[Keys.AUTO_RECONNECT] ?: true,
        hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
        darkThemeOnly = prefs[Keys.DARK_THEME_ONLY] ?: true,
        keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: false,
        hardwareVolumeControl = prefs[Keys.HARDWARE_VOLUME_CONTROL] ?: true,
        mediaNotificationEnabled = prefs[Keys.MEDIA_NOTIFICATION_ENABLED] ?: true,
      )
    }

  suspend fun savePairedComputer(computer: PairedComputer) {
    context.remoteDataStore.edit { prefs ->
      prefs[Keys.PAIRED_HOST] = computer.host
      prefs[Keys.PAIRED_PORT] = computer.port
      prefs[Keys.PAIRED_TOKEN] = computer.token
      prefs[Keys.PAIRED_SERVER_NAME] = computer.serverName
      prefs[Keys.PAIRED_LAST_CONNECTED] = computer.lastConnectedAtMs
    }
  }

  suspend fun clearPairedComputer() {
    context.remoteDataStore.edit { prefs ->
      prefs.remove(Keys.PAIRED_HOST)
      prefs.remove(Keys.PAIRED_PORT)
      prefs.remove(Keys.PAIRED_TOKEN)
      prefs.remove(Keys.PAIRED_SERVER_NAME)
      prefs.remove(Keys.PAIRED_LAST_CONNECTED)
    }
  }

  suspend fun updateSeekStep(seconds: Int) {
    context.remoteDataStore.edit { prefs ->
      prefs[Keys.SEEK_STEP_SECONDS] = seconds.coerceIn(5, 60)
    }
  }

  suspend fun updateAutoReconnect(enabled: Boolean) {
    context.remoteDataStore.edit { prefs -> prefs[Keys.AUTO_RECONNECT] = enabled }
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
