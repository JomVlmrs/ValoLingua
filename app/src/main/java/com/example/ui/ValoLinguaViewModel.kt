package com.example.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ValoLinguaApp
import com.example.data.EngineTelemetry
import com.example.data.FpsGuardProfile
import com.example.data.HudOverlayMode
import com.example.data.HudSettings
import com.example.data.LanguagePackInfo
import com.example.data.OcrScriptMode
import com.example.data.ScanAreaMode
import com.example.data.TranslatedCallout
import com.example.data.TranslationSource
import com.example.engine.VoiceCommsTranslator
import com.example.service.LiveHudOverlayService
import com.example.service.MediaProjectionTokenHolder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PermissionReadiness(
  val overlayGranted: Boolean = false,
  val micGranted: Boolean = false,
  val notificationsGranted: Boolean = false,
  val screenCaptureReady: Boolean = false,
)

data class ValoUiState(
  val settings: HudSettings = HudSettings(),
  val telemetry: EngineTelemetry = EngineTelemetry(),
  val feedHistory: List<TranslatedCallout> = emptyList(),
  val hudLines: List<TranslatedCallout> = emptyList(),
  val languagePacks: List<LanguagePackInfo> = emptyList(),
  val permissions: PermissionReadiness = PermissionReadiness(),
  val testInputText: String = "",
  val latestTestResult: TranslatedCallout? = null,
  val isInAppMicTesting: Boolean = false,
  val selectedPackRegionFilter: String = "ALL",
  val statusToast: String? = null,
)

class ValoLinguaViewModel(application: Application) : AndroidViewModel(application) {

  private val app = application as ValoLinguaApp
  private val settingsRepo = app.settingsRepository
  private val engine = app.translationEngine
  private val feedBus = app.feedBus

  private val permissionsFlow = MutableStateFlow(readPermissions())
  private val downloadedCodesFlow = MutableStateFlow<Set<String>>(emptySet())
  private val downloadingCodesFlow = MutableStateFlow<Set<String>>(emptySet())
  private val packErrorsFlow = MutableStateFlow<Map<String, String>>(emptyMap())
  private val testInputFlow = MutableStateFlow("")
  private val latestTestFlow = MutableStateFlow<TranslatedCallout?>(null)
  private val inAppMicTestingFlow = MutableStateFlow(false)
  private val regionFilterFlow = MutableStateFlow("ALL")
  private val toastFlow = MutableStateFlow<String?>(null)

  private var inAppVoiceTester: VoiceCommsTranslator? = null

  private data class LocalExtras(
    val permissions: PermissionReadiness,
    val downloaded: Set<String>,
    val downloading: Set<String>,
    val errors: Map<String, String>,
    val testInput: String,
    val latestTest: TranslatedCallout?,
    val inAppMic: Boolean,
    val regionFilter: String,
    val toast: String?,
  )

  private val extrasFlow =
    combine(
      combine(permissionsFlow, downloadedCodesFlow, downloadingCodesFlow, packErrorsFlow) {
        perms,
        dl,
        dlIng,
        errs ->
        Quad(perms, dl, dlIng, errs)
      },
      combine(
        testInputFlow,
        latestTestFlow,
        inAppMicTestingFlow,
        regionFilterFlow,
        toastFlow,
      ) { input, latest, mic, region, toast ->
        Quint(input, latest, mic, region, toast)
      },
    ) { q, qi ->
      LocalExtras(
        permissions = q.first,
        downloaded = q.second,
        downloading = q.third,
        errors = q.fourth,
        testInput = qi.first,
        latestTest = qi.second,
        inAppMic = qi.third,
        regionFilter = qi.fourth,
        toast = qi.fifth,
      )
    }

  val uiState: StateFlow<ValoUiState> =
    combine(
      settingsRepo.settingsFlow,
      feedBus.telemetry,
      feedBus.feedHistory,
      feedBus.hudLines,
      extrasFlow,
    ) { settings, telemetry, history, hudLines, extras ->
      val packs =
        engine.supportedPacksCatalog.map { pack ->
          pack.copy(
            isDownloaded = extras.downloaded.contains(pack.mlKitCode),
            isDownloading = extras.downloading.contains(pack.mlKitCode),
            errorMessage = extras.errors[pack.mlKitCode],
          )
        }
      ValoUiState(
        settings = settings,
        telemetry = telemetry,
        feedHistory = history,
        hudLines = hudLines,
        languagePacks = packs,
        permissions = extras.permissions,
        testInputText = extras.testInput,
        latestTestResult = extras.latestTest,
        isInAppMicTesting = extras.inAppMic,
        selectedPackRegionFilter = extras.regionFilter,
        statusToast = extras.toast,
      )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ValoUiState())

  init {
    refreshPermissions()
    refreshLanguagePacks()
  }

  fun refreshPermissions() {
    permissionsFlow.value = readPermissions()
    feedBus.updateTelemetry { it.copy(isDeviceOnline = engine.isNetworkAvailable()) }
  }

  private fun readPermissions(): PermissionReadiness {
    val ctx = getApplication<Application>()
    val overlay = Settings.canDrawOverlays(ctx)
    val mic =
      ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    val notif =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      } else {
        true
      }
    val screen = MediaProjectionTokenHolder.hasToken()
    return PermissionReadiness(
      overlayGranted = overlay,
      micGranted = mic,
      notificationsGranted = notif,
      screenCaptureReady = screen,
    )
  }

  fun refreshLanguagePacks() {
    viewModelScope.launch {
      downloadedCodesFlow.value = engine.refreshDownloadedModels()
      engine.prewarmInstalledTranslators()
    }
  }

  fun downloadLanguagePack(mlKitCode: String) {
    if (downloadingCodesFlow.value.contains(mlKitCode)) return
    viewModelScope.launch {
      downloadingCodesFlow.update { it + mlKitCode }
      packErrorsFlow.update { it - mlKitCode }
      val result = engine.downloadLanguagePack(mlKitCode, uiState.value.settings.wifiOnlyModelDownload)
      downloadingCodesFlow.update { it - mlKitCode }
      if (result.isSuccess) {
        downloadedCodesFlow.value = engine.refreshDownloadedModels()
        toastFlow.value = "${engine.displayNameForTag(mlKitCode)} offline pack ready"
      } else {
        packErrorsFlow.update {
          it + (mlKitCode to (result.exceptionOrNull()?.localizedMessage ?: "Download failed"))
        }
      }
    }
  }

  fun deleteLanguagePack(mlKitCode: String) {
    viewModelScope.launch {
      engine.deleteLanguagePack(mlKitCode)
      downloadedCodesFlow.value = engine.refreshDownloadedModels()
    }
  }

  fun downloadApacStarterBundle() {
    val apacCodes = listOf("tl", "id", "vi", "ja", "ko", "zh")
    apacCodes.forEach { code ->
      if (!downloadedCodesFlow.value.contains(code)) {
        downloadLanguagePack(code)
      }
    }
  }

  fun onTestInputChanged(text: String) {
    testInputFlow.value = text
  }

  fun runInstantTranslation(text: String = testInputFlow.value) {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return
    viewModelScope.launch {
      val result =
        engine.translateToEnglish(
          rawText = trimmed,
          source = TranslationSource.MANUAL_TEST,
          wifiOnlyDownloads = uiState.value.settings.wifiOnlyModelDownload,
        )
      latestTestFlow.value = result
    }
  }

  fun toggleInAppVoiceTest() {
    val ctx = getApplication<Application>()
    if (!readPermissions().micGranted) {
      toastFlow.value = "Grant Microphone permission first to test voice auto-detect"
      return
    }
    if (inAppMicTestingFlow.value) {
      inAppVoiceTester?.stop()
      inAppMicTestingFlow.value = false
    } else {
      if (inAppVoiceTester == null) {
        inAppVoiceTester =
          VoiceCommsTranslator(
            context = ctx,
            engine = engine,
            feedBus = feedBus,
            scope = viewModelScope,
            wifiOnlyProvider = { uiState.value.settings.wifiOnlyModelDownload },
          )
      }
      inAppVoiceTester?.start()
      inAppMicTestingFlow.value = true
    }
  }

  fun toggleHudService() {
    val ctx = getApplication<Application>()
    if (uiState.value.telemetry.isHudRunning) {
      val stopIntent =
        Intent(ctx, LiveHudOverlayService::class.java).apply {
          action = LiveHudOverlayService.ACTION_STOP
        }
      ctx.startService(stopIntent)
    } else {
      // Stop in-app tester if running so the service owns the microphone cleanly
      if (inAppMicTestingFlow.value) {
        inAppVoiceTester?.stop()
        inAppMicTestingFlow.value = false
      }
      val startIntent =
        Intent(ctx, LiveHudOverlayService::class.java).apply {
          action = LiveHudOverlayService.ACTION_START
        }
      ContextCompat.startForegroundService(ctx, startIntent)
    }
  }

  fun notifyServiceRefreshPipelines() {
    if (!uiState.value.telemetry.isHudRunning) return
    val ctx = getApplication<Application>()
    val intent =
      Intent(ctx, LiveHudOverlayService::class.java).apply {
        action = LiveHudOverlayService.ACTION_REFRESH_PIPELINES
      }
    ctx.startService(intent)
  }

  fun setOverlayMode(mode: HudOverlayMode) {
    viewModelScope.launch { settingsRepo.updateOverlayMode(mode) }
  }

  fun setScanAreaMode(mode: ScanAreaMode) {
    viewModelScope.launch { settingsRepo.updateScanAreaMode(mode) }
  }

  fun activateEnglishClientPreset() {
    viewModelScope.launch {
      settingsRepo.updateOverlayMode(HudOverlayMode.IN_PLACE_ENGLISH_CLIENT)
      settingsRepo.updateScanAreaMode(ScanAreaMode.FULL_SCREEN_UI)
      settingsRepo.updateFpsProfile(FpsGuardProfile.INSTANT_REALTIME)
      settingsRepo.updateOcrScriptMode(OcrScriptMode.CHINESE)
      settingsRepo.updateVoiceEnabled(false)
      settingsRepo.updateScreenOcrEnabled(true)
      if (engine.isNetworkAvailable()) {
        toastFlow.value = "Offline English Client armed — downloading CN/JP/KR packs"
        listOf("zh", "ja", "ko").forEach { code ->
          if (!downloadedCodesFlow.value.contains(code)) {
            downloadLanguagePack(code)
          }
        }
      } else {
        toastFlow.value = "Offline Mode active — using installed packs & built-in glossary"
      }
    }
  }

  fun setVoiceEnabled(enabled: Boolean) {
    viewModelScope.launch {
      settingsRepo.updateVoiceEnabled(enabled)
      notifyServiceRefreshPipelines()
    }
  }

  fun setScreenOcrEnabled(enabled: Boolean) {
    viewModelScope.launch {
      settingsRepo.updateScreenOcrEnabled(enabled)
      notifyServiceRefreshPipelines()
    }
  }

  fun setGhostTap(enabled: Boolean) {
    viewModelScope.launch { settingsRepo.updateGhostTap(enabled) }
  }

  fun setHudOpacity(value: Float) {
    viewModelScope.launch { settingsRepo.updateHudOpacity(value) }
  }

  fun setHudFontSize(sizeSp: Float) {
    viewModelScope.launch { settingsRepo.updateHudFontSize(sizeSp) }
  }

  fun setAutoFadeSeconds(seconds: Int) {
    viewModelScope.launch { settingsRepo.updateAutoFadeSeconds(seconds) }
  }

  fun setFpsProfile(profile: FpsGuardProfile) {
    viewModelScope.launch { settingsRepo.updateFpsProfile(profile) }
  }

  fun setOcrScriptMode(mode: OcrScriptMode) {
    viewModelScope.launch { settingsRepo.updateOcrScriptMode(mode) }
  }

  fun setWifiOnlyDownload(wifiOnly: Boolean) {
    viewModelScope.launch { settingsRepo.updateWifiOnlyDownload(wifiOnly) }
  }

  fun setChatRoi(left: Float, top: Float, right: Float, bottom: Float) {
    viewModelScope.launch { settingsRepo.updateChatRoi(left, top, right, bottom) }
  }

  fun setRegionFilter(filter: String) {
    regionFilterFlow.value = filter
  }

  fun clearFeed() {
    feedBus.clearFeed()
    latestTestFlow.value = null
  }

  fun consumeToast() {
    toastFlow.value = null
  }

  override fun onCleared() {
    inAppVoiceTester?.stop()
    super.onCleared()
  }

  private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

  private data class Quint<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E,
  )
}
