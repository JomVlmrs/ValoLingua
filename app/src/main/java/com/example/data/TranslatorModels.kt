package com.example.data

enum class TranslationSource(val label: String) {
  VOICE_MIC("VOICE"),
  SCREEN_CHAT_OCR("SCREEN OCR"),
  MANUAL_TEST("TESTER"),
}

enum class HudOverlayMode(val label: String, val subtitle: String) {
  IN_PLACE_ENGLISH_CLIENT(
    label = "English Client Overlay",
    subtitle = "Replaces foreign menus, shop & chat right over screen text",
  ),
  FLOATING_SUBTITLE_BAR(
    label = "Floating Subtitle Box",
    subtitle = "Compact corner HUD for voice comms & chat lines",
  ),
}

enum class ScanAreaMode(val label: String, val subtitle: String) {
  FULL_SCREEN_UI(
    label = "Full-Screen Game UI",
    subtitle = "Translates lobby, buy menu, settings, killfeed & chat",
  ),
  CHAT_AND_KILLFEED_ROI(
    label = "Chat Zone Only",
    subtitle = "Scans only your configured chat corner during matches",
  ),
}

enum class FpsGuardProfile(
  val label: String,
  val subtitle: String,
  val sampleIntervalMs: Long,
  val ocrMaxDimensionPx: Int,
) {
  INSTANT_REALTIME(
    label = "Instant Real-Time",
    subtitle = "160ms adaptive scan • Luma-diff skip • Native English feel",
    sampleIntervalMs = 160L,
    ocrMaxDimensionPx = 960,
  ),
  BALANCED(
    label = "Balanced 60 FPS",
    subtitle = "350ms adaptive scan • Luma-diff skip • Low thermal load",
    sampleIntervalMs = 350L,
    ocrMaxDimensionPx = 768,
  ),
  ULTRA_LOW_CPU(
    label = "Battery Saver Guard",
    subtitle = "700ms adaptive scan • Luma-diff skip • Minimal battery",
    sampleIntervalMs = 700L,
    ocrMaxDimensionPx = 640,
  ),
}

enum class OcrScriptMode(val label: String, val hint: String) {
  CHINESE("Chinese + EN", "Simplified & Traditional Chinese + English"),
  JAPANESE("Japanese + EN", "Kanji, Hiragana, Katakana + English"),
  KOREAN("Korean + EN", "Hangul + English"),
  LATIN("SEA / EU / LATAM", "EN, ES, PT, TL, ID, VI, FR, DE, TR"),
  DEVANAGARI("South Asia", "Hindi, Marathi + English"),
}

data class NormalizedRect(
  val left: Float,
  val top: Float,
  val right: Float,
  val bottom: Float,
)

data class InPlaceOverlayBlock(
  val id: Long,
  val rect: NormalizedRect,
  val originalText: String,
  val englishText: String,
  val detectedLangCode: String,
  val latencyMs: Long,
  val isFastPath: Boolean,
  val timestampMs: Long,
)

data class HudSettings(
  val overlayMode: HudOverlayMode = HudOverlayMode.IN_PLACE_ENGLISH_CLIENT,
  val scanAreaMode: ScanAreaMode = ScanAreaMode.FULL_SCREEN_UI,
  val hudOpacity: Float = 0.88f,
  val hudFontSizeSp: Float = 14f,
  val ghostTapPassthrough: Boolean = false,
  val fpsProfile: FpsGuardProfile = FpsGuardProfile.INSTANT_REALTIME,
  val voiceAutoDetectEnabled: Boolean = false,
  val screenChatOcrEnabled: Boolean = true,
  val ocrScriptMode: OcrScriptMode = OcrScriptMode.CHINESE,
  val autoFadeSeconds: Int = 7,
  val wifiOnlyModelDownload: Boolean = false,
  val chatRoiLeft: Float = 0.02f,
  val chatRoiTop: Float = 0.52f,
  val chatRoiRight: Float = 0.44f,
  val chatRoiBottom: Float = 0.86f,
)

data class TranslatedCallout(
  val id: Long,
  val originalText: String,
  val englishText: String,
  val detectedLangCode: String,
  val detectedLangName: String,
  val confidence: Float,
  val latencyMs: Long,
  val source: TranslationSource,
  val timestampMs: Long,
  val isFastPath: Boolean = false,
  val isPartial: Boolean = false,
)

data class LanguagePackInfo(
  val mlKitCode: String,
  val displayName: String,
  val regionTag: String,
  val sampleCallout: String,
  val isDownloaded: Boolean = false,
  val isDownloading: Boolean = false,
  val errorMessage: String? = null,
)

data class EngineTelemetry(
  val isHudRunning: Boolean = false,
  val isVoiceListening: Boolean = false,
  val isScreenOcrActive: Boolean = false,
  val isGhostTapActive: Boolean = false,
  val isDeviceOnline: Boolean = true,
  val offlinePackCount: Int = 0,
  val lastLatencyMs: Long = 0L,
  val averageLatencyMs: Long = 0L,
  val totalTranslatedCount: Int = 0,
  val skippedUnchangedFrames: Long = 0L,
  val activeLanguageLabel: String = "AUTO",
  val statusBanner: String = "Ready — Offline-capable English Game HUD",
)
