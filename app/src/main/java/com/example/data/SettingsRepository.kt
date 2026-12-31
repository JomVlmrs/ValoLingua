package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.hudDataStore: DataStore<Preferences> by preferencesDataStore(name = "valolingua_hud_prefs")

class SettingsRepository(private val context: Context) {

  private object Keys {
    val OVERLAY_MODE = stringPreferencesKey("overlay_mode")
    val SCAN_AREA_MODE = stringPreferencesKey("scan_area_mode")
    val HUD_OPACITY = floatPreferencesKey("hud_opacity")
    val HUD_FONT_SIZE = floatPreferencesKey("hud_font_size")
    val GHOST_TAP = booleanPreferencesKey("ghost_tap_passthrough")
    val FPS_PROFILE = stringPreferencesKey("fps_profile")
    val VOICE_ENABLED = booleanPreferencesKey("voice_enabled")
    val SCREEN_OCR_ENABLED = booleanPreferencesKey("screen_ocr_enabled")
    val OCR_SCRIPT_MODE = stringPreferencesKey("ocr_script_mode")
    val AUTO_FADE_SECONDS = intPreferencesKey("auto_fade_seconds")
    val WIFI_ONLY = booleanPreferencesKey("wifi_only_download")
    val ROI_LEFT = floatPreferencesKey("roi_left")
    val ROI_TOP = floatPreferencesKey("roi_top")
    val ROI_RIGHT = floatPreferencesKey("roi_right")
    val ROI_BOTTOM = floatPreferencesKey("roi_bottom")
  }

  val settingsFlow: Flow<HudSettings> =
    context.hudDataStore.data.map { prefs ->
      val overlayName = prefs[Keys.OVERLAY_MODE] ?: HudOverlayMode.IN_PLACE_ENGLISH_CLIENT.name
      val scanAreaName = prefs[Keys.SCAN_AREA_MODE] ?: ScanAreaMode.FULL_SCREEN_UI.name
      val fpsProfileName = prefs[Keys.FPS_PROFILE] ?: FpsGuardProfile.INSTANT_REALTIME.name
      val ocrScriptName = prefs[Keys.OCR_SCRIPT_MODE] ?: OcrScriptMode.CHINESE.name
      HudSettings(
        overlayMode =
          runCatching { HudOverlayMode.valueOf(overlayName) }
            .getOrDefault(HudOverlayMode.IN_PLACE_ENGLISH_CLIENT),
        scanAreaMode =
          runCatching { ScanAreaMode.valueOf(scanAreaName) }
            .getOrDefault(ScanAreaMode.FULL_SCREEN_UI),
        hudOpacity = prefs[Keys.HUD_OPACITY] ?: 0.88f,
        hudFontSizeSp = prefs[Keys.HUD_FONT_SIZE] ?: 14f,
        ghostTapPassthrough = prefs[Keys.GHOST_TAP] ?: false,
        fpsProfile =
          runCatching { FpsGuardProfile.valueOf(fpsProfileName) }
            .getOrDefault(FpsGuardProfile.INSTANT_REALTIME),
        voiceAutoDetectEnabled = prefs[Keys.VOICE_ENABLED] ?: false,
        screenChatOcrEnabled = prefs[Keys.SCREEN_OCR_ENABLED] ?: true,
        ocrScriptMode =
          runCatching { OcrScriptMode.valueOf(ocrScriptName) }
            .getOrDefault(OcrScriptMode.CHINESE),
        autoFadeSeconds = prefs[Keys.AUTO_FADE_SECONDS] ?: 7,
        wifiOnlyModelDownload = prefs[Keys.WIFI_ONLY] ?: false,
        chatRoiLeft = prefs[Keys.ROI_LEFT] ?: 0.02f,
        chatRoiTop = prefs[Keys.ROI_TOP] ?: 0.52f,
        chatRoiRight = prefs[Keys.ROI_RIGHT] ?: 0.44f,
        chatRoiBottom = prefs[Keys.ROI_BOTTOM] ?: 0.86f,
      )
    }

  suspend fun updateOverlayMode(mode: HudOverlayMode) {
    context.hudDataStore.edit { it[Keys.OVERLAY_MODE] = mode.name }
  }

  suspend fun updateScanAreaMode(mode: ScanAreaMode) {
    context.hudDataStore.edit { it[Keys.SCAN_AREA_MODE] = mode.name }
  }

  suspend fun updateHudOpacity(opacity: Float) {
    context.hudDataStore.edit { it[Keys.HUD_OPACITY] = opacity.coerceIn(0.30f, 0.96f) }
  }

  suspend fun updateHudFontSize(fontSizeSp: Float) {
    context.hudDataStore.edit { it[Keys.HUD_FONT_SIZE] = fontSizeSp.coerceIn(11f, 20f) }
  }

  suspend fun updateGhostTap(enabled: Boolean) {
    context.hudDataStore.edit { it[Keys.GHOST_TAP] = enabled }
  }

  suspend fun updateFpsProfile(profile: FpsGuardProfile) {
    context.hudDataStore.edit { it[Keys.FPS_PROFILE] = profile.name }
  }

  suspend fun updateVoiceEnabled(enabled: Boolean) {
    context.hudDataStore.edit { it[Keys.VOICE_ENABLED] = enabled }
  }

  suspend fun updateScreenOcrEnabled(enabled: Boolean) {
    context.hudDataStore.edit { it[Keys.SCREEN_OCR_ENABLED] = enabled }
  }

  suspend fun updateOcrScriptMode(mode: OcrScriptMode) {
    context.hudDataStore.edit { it[Keys.OCR_SCRIPT_MODE] = mode.name }
  }

  suspend fun updateAutoFadeSeconds(seconds: Int) {
    context.hudDataStore.edit { it[Keys.AUTO_FADE_SECONDS] = seconds.coerceIn(3, 20) }
  }

  suspend fun updateWifiOnlyDownload(wifiOnly: Boolean) {
    context.hudDataStore.edit { it[Keys.WIFI_ONLY] = wifiOnly }
  }

  suspend fun updateChatRoi(left: Float, top: Float, right: Float, bottom: Float) {
    context.hudDataStore.edit {
      it[Keys.ROI_LEFT] = left.coerceIn(0f, 0.85f)
      it[Keys.ROI_TOP] = top.coerceIn(0f, 0.85f)
      it[Keys.ROI_RIGHT] = right.coerceIn(0.15f, 1f)
      it[Keys.ROI_BOTTOM] = bottom.coerceIn(0.15f, 1f)
    }
  }
}
