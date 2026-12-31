package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.example.MainActivity
import com.example.R
import com.example.ValoLinguaApp
import com.example.data.HudOverlayMode
import com.example.data.HudSettings
import com.example.data.ScanAreaMode
import com.example.data.TranslatedCallout
import com.example.engine.ScreenChatOcrProcessor
import com.example.engine.VoiceCommsTranslator
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Lightweight ForegroundService driving both:
 * 1. Touch-passthrough In-Place English Client Canvas Overlay (replaces foreign UI text directly)
 * 2. Compact floating quick-control pill + live voice subtitle rows
 */
class LiveHudOverlayService : Service() {

  companion object {
    const val ACTION_START = "com.example.action.START_HUD"
    const val ACTION_STOP = "com.example.action.STOP_HUD"
    const val ACTION_TOGGLE_GHOST = "com.example.action.TOGGLE_GHOST"
    const val ACTION_REFRESH_PIPELINES = "com.example.action.REFRESH_PIPELINES"
    private const val NOTIFICATION_ID = 7041
    private const val CHANNEL_ID = "valolingua_hud_channel"
  }

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private lateinit var appContainer: ValoLinguaApp
  private lateinit var windowManager: WindowManager

  private var voiceTranslator: VoiceCommsTranslator? = null
  private var screenOcrProcessor: ScreenChatOcrProcessor? = null

  private var inPlaceCanvasView: InPlaceEnglishCanvasView? = null
  private var rootOverlayView: LinearLayout? = null
  private var latencyPillView: TextView? = null
  private var modeToggleView: TextView? = null
  private var scanToggleView: TextView? = null
  private var ghostPillView: TextView? = null
  private var linesContainer: LinearLayout? = null
  private var layoutParams: WindowManager.LayoutParams? = null

  private var latestSettings = HudSettings()
  private var latestLines: List<TranslatedCallout> = emptyList()

  override fun onCreate() {
    super.onCreate()
    appContainer = application as ValoLinguaApp
    windowManager = getSystemService(WindowManager::class.java)
    createNotificationChannel()

    voiceTranslator =
      VoiceCommsTranslator(
        context = applicationContext,
        engine = appContainer.translationEngine,
        feedBus = appContainer.feedBus,
        scope = serviceScope,
        wifiOnlyProvider = { latestSettings.wifiOnlyModelDownload },
      )

    screenOcrProcessor =
      ScreenChatOcrProcessor(
        context = applicationContext,
        engine = appContainer.translationEngine,
        feedBus = appContainer.feedBus,
        scope = serviceScope,
        settingsProvider = { latestSettings },
      )

    observeState()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP -> {
        stopAllAndSelf()
        return START_NOT_STICKY
      }
      ACTION_TOGGLE_GHOST -> {
        serviceScope.launch {
          appContainer.settingsRepository.updateGhostTap(!latestSettings.ghostTapPassthrough)
        }
      }
      ACTION_REFRESH_PIPELINES -> {
        promoteForeground()
        syncPipelines()
      }
      else -> {
        promoteForeground()
        ensureOverlayAttached()
        serviceScope.launch(Dispatchers.IO) {
          appContainer.translationEngine.prewarmInstalledTranslators()
        }
        syncPipelines()
        appContainer.feedBus.updateTelemetry {
          it.copy(
            isHudRunning = true,
            statusBanner = "Instant English HUD live over Valorant Mobile",
          )
        }
      }
    }
    return START_STICKY
  }

  private fun promoteForeground() {
    val hasMic =
      ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    val hasProjection = MediaProjectionTokenHolder.hasToken()

    var fgsType =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
      } else {
        0
      }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasMic && latestSettings.voiceAutoDetectEnabled) {
      fgsType = fgsType or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
    }
    if (
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
        hasProjection &&
        latestSettings.screenChatOcrEnabled
    ) {
      fgsType = fgsType or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
    }

    ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), fgsType)
  }

  private fun observeState() {
    serviceScope.launch {
      appContainer.settingsRepository.settingsFlow.collectLatest { settings ->
        val pipelineChanged =
          settings.voiceAutoDetectEnabled != latestSettings.voiceAutoDetectEnabled ||
            settings.screenChatOcrEnabled != latestSettings.screenChatOcrEnabled
        latestSettings = settings
        applyOverlayStyle(settings)
        appContainer.feedBus.updateTelemetry {
          it.copy(isGhostTapActive = settings.ghostTapPassthrough)
        }
        if (settings.overlayMode != HudOverlayMode.IN_PLACE_ENGLISH_CLIENT) {
          inPlaceCanvasView?.updateBlocks(emptyList(), settings.hudOpacity)
        }
        if (pipelineChanged && rootOverlayView != null) {
          promoteForeground()
          syncPipelines()
        }
      }
    }

    serviceScope.launch {
      appContainer.feedBus.hudLines.collectLatest { lines ->
        latestLines = lines
        renderHudLines(lines)
      }
    }

    serviceScope.launch {
      appContainer.feedBus.inPlaceBlocks.collectLatest { blocks ->
        if (latestSettings.overlayMode == HudOverlayMode.IN_PLACE_ENGLISH_CLIENT) {
          inPlaceCanvasView?.updateBlocks(blocks, latestSettings.hudOpacity)
        } else {
          inPlaceCanvasView?.updateBlocks(emptyList(), latestSettings.hudOpacity)
        }
      }
    }

    serviceScope.launch {
      appContainer.feedBus.telemetry.collectLatest { telemetry ->
        latencyPillView?.text =
          if (telemetry.lastLatencyMs > 0) "${telemetry.lastLatencyMs}ms" else "0ms"
      }
    }

    serviceScope.launch {
      while (isActive) {
        delay(1000L)
        if (latestLines.isNotEmpty()) {
          appContainer.feedBus.pruneExpiredHudLines(latestSettings.autoFadeSeconds)
        }
      }
    }
  }

  private fun syncPipelines() {
    val hasMic =
      ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    if (latestSettings.voiceAutoDetectEnabled && hasMic) {
      voiceTranslator?.start()
    } else {
      voiceTranslator?.stop()
    }

    if (latestSettings.screenChatOcrEnabled && MediaProjectionTokenHolder.hasToken()) {
      if (appContainer.feedBus.telemetry.value.isScreenOcrActive.not()) {
        val mgr = getSystemService(MediaProjectionManager::class.java)
        val data = MediaProjectionTokenHolder.dataIntent
        if (data != null) {
          runCatching {
            val projection = mgr.getMediaProjection(MediaProjectionTokenHolder.resultCode, data)
            if (projection != null) {
              screenOcrProcessor?.start(projection)
            }
          }
        }
      }
    } else {
      screenOcrProcessor?.stop()
    }
  }

  private fun ensureOverlayAttached() {
    if (rootOverlayView != null) return
    if (!Settings.canDrawOverlays(this)) {
      appContainer.feedBus.updateTelemetry {
        it.copy(
          isHudRunning = true,
          statusBanner = "In-app engine live (grant Floating HUD permission for game overlay)",
        )
      }
      return
    }

    val overlayType =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
      } else {
        @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
      }

    // 1. Attach full-screen touch-passthrough In-Place English Canvas
    val canvasView = InPlaceEnglishCanvasView(this)
    val canvasParams =
      WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        overlayType,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
          WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
          WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
          WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
          WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT,
      )
    runCatching {
      windowManager.addView(canvasView, canvasParams)
      inPlaceCanvasView = canvasView
    }

    // 2. Attach compact floating control pill + live voice subtitles
    val dm = resources.displayMetrics
    val dp = { v: Float ->
      TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, dm).roundToInt()
    }

    val container =
      LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(10f), dp(7f), dp(10f), dp(7f))
      }

    val headerRow =
      LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
      }

    val titleBadge =
      TextView(this).apply {
        text = "EN"
        setTextColor(Color.parseColor("#FF4655"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
      }

    val latencyPill =
      TextView(this).apply {
        text = "0ms"
        setTextColor(Color.parseColor("#00E5FF"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        typeface = Typeface.MONOSPACE
        setPadding(dp(6f), dp(2f), dp(6f), dp(2f))
      }
    latencyPillView = latencyPill

    val modeBtn =
      TextView(this).apply {
        text = "PATCH"
        setTextColor(Color.parseColor("#00E676"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        typeface = Typeface.MONOSPACE
        setPadding(dp(6f), dp(4f), dp(6f), dp(4f))
        setOnClickListener {
          val next =
            if (latestSettings.overlayMode == HudOverlayMode.IN_PLACE_ENGLISH_CLIENT) {
              HudOverlayMode.FLOATING_SUBTITLE_BAR
            } else {
              HudOverlayMode.IN_PLACE_ENGLISH_CLIENT
            }
          serviceScope.launch { appContainer.settingsRepository.updateOverlayMode(next) }
        }
      }
    modeToggleView = modeBtn

    val scanBtn =
      TextView(this).apply {
        text = "FULL"
        setTextColor(Color.parseColor("#C7D1DE"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        typeface = Typeface.MONOSPACE
        setPadding(dp(6f), dp(4f), dp(6f), dp(4f))
        setOnClickListener {
          val next =
            if (latestSettings.scanAreaMode == ScanAreaMode.FULL_SCREEN_UI) {
              ScanAreaMode.CHAT_AND_KILLFEED_ROI
            } else {
              ScanAreaMode.FULL_SCREEN_UI
            }
          serviceScope.launch { appContainer.settingsRepository.updateScanAreaMode(next) }
        }
      }
    scanToggleView = scanBtn

    val ghostBtn =
      TextView(this).apply {
        text = "GHOST"
        setTextColor(Color.parseColor("#F2F5F9"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        typeface = Typeface.MONOSPACE
        setPadding(dp(6f), dp(4f), dp(6f), dp(4f))
        setOnClickListener {
          serviceScope.launch {
            appContainer.settingsRepository.updateGhostTap(!latestSettings.ghostTapPassthrough)
          }
        }
      }
    ghostPillView = ghostBtn

    val closeBtn =
      TextView(this).apply {
        text = "✕"
        setTextColor(Color.parseColor("#9AA7B8"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setPadding(dp(6f), dp(2f), dp(2f), dp(2f))
        setOnClickListener { stopAllAndSelf() }
      }

    val spacer = View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) }

    headerRow.addView(titleBadge)
    headerRow.addView(latencyPill)
    headerRow.addView(modeBtn)
    headerRow.addView(scanBtn)
    headerRow.addView(spacer)
    headerRow.addView(ghostBtn)
    headerRow.addView(closeBtn)

    val subtitleBox =
      LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(4f), 0, 0)
      }
    linesContainer = subtitleBox

    container.addView(headerRow)
    container.addView(subtitleBox)

    val params =
      WindowManager.LayoutParams(
        dp(292f),
        WindowManager.LayoutParams.WRAP_CONTENT,
        overlayType,
        buildWindowFlags(latestSettings.ghostTapPassthrough),
        PixelFormat.TRANSLUCENT,
      ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = dp(14f)
        y = dp(48f)
      }

    installDragHandler(container, params)

    runCatching {
      windowManager.addView(container, params)
      rootOverlayView = container
      layoutParams = params
      applyOverlayStyle(latestSettings)
      renderHudLines(latestLines)
    }
  }

  private fun buildWindowFlags(ghostTap: Boolean): Int {
    var flags =
      WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
        WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
    if (ghostTap) {
      flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
    }
    return flags
  }

  private fun applyOverlayStyle(settings: HudSettings) {
    val root = rootOverlayView ?: return
    val params = layoutParams ?: return
    val alphaByte = (settings.hudOpacity * 255f).roundToInt().coerceIn(60, 245)
    val bgColor = ColorUtils.setAlphaComponent(Color.parseColor("#0B1018"), alphaByte)
    val borderColor =
      if (settings.ghostTapPassthrough) Color.parseColor("#5500E5FF")
      else Color.parseColor("#88FF4655")

    val bg =
      GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius =
          TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            10f,
            resources.displayMetrics,
          )
        setColor(bgColor)
        setStroke(2, borderColor)
      }
    root.background = bg

    modeToggleView?.apply {
      val isPatch = settings.overlayMode == HudOverlayMode.IN_PLACE_ENGLISH_CLIENT
      text = if (isPatch) "PATCH" else "SUBS"
      setTextColor(if (isPatch) Color.parseColor("#00E676") else Color.parseColor("#00E5FF"))
    }

    scanToggleView?.apply {
      val isFull = settings.scanAreaMode == ScanAreaMode.FULL_SCREEN_UI
      text = if (isFull) "FULL" else "CHAT"
      setTextColor(if (isFull) Color.parseColor("#00E5FF") else Color.parseColor("#FFB300"))
    }

    ghostPillView?.apply {
      text = if (settings.ghostTapPassthrough) "GHOST ON" else "GHOST"
      setTextColor(
        if (settings.ghostTapPassthrough) Color.parseColor("#00E5FF")
        else Color.parseColor("#C7D1DE")
      )
    }

    val desiredFlags = buildWindowFlags(settings.ghostTapPassthrough)
    if (params.flags != desiredFlags) {
      params.flags = desiredFlags
      runCatching { windowManager.updateViewLayout(root, params) }
    }
  }

  private fun renderHudLines(lines: List<TranslatedCallout>) {
    val box = linesContainer ?: return
    box.removeAllViews()

    if (lines.isEmpty()) {
      box.visibility = View.GONE
      return
    }
    box.visibility = View.VISIBLE

    lines.forEachIndexed { index, item ->
      val row =
        LinearLayout(this).apply {
          orientation = LinearLayout.VERTICAL
          setPadding(0, if (index == 0) 0 else 5, 0, 0)
        }

      val enText =
        TextView(this).apply {
          text = "[${item.detectedLangCode.uppercase()}] ${item.englishText}"
          setTextColor(if (index == 0) Color.parseColor("#FFFFFF") else Color.parseColor("#CBD5E1"))
          setTextSize(TypedValue.COMPLEX_UNIT_SP, latestSettings.hudFontSizeSp)
          typeface = Typeface.DEFAULT_BOLD
          maxLines = 2
          ellipsize = TextUtils.TruncateAt.END
        }

      val origText =
        TextView(this).apply {
          text = "${item.originalText}  (${item.latencyMs}ms)"
          setTextColor(Color.parseColor("#7D8B99"))
          setTextSize(
            TypedValue.COMPLEX_UNIT_SP,
            (latestSettings.hudFontSizeSp - 3.5f).coerceAtLeast(9.5f),
          )
          maxLines = 1
          ellipsize = TextUtils.TruncateAt.END
        }

      row.addView(enText)
      row.addView(origText)
      box.addView(row)
    }
  }

  private fun installDragHandler(view: View, params: WindowManager.LayoutParams) {
    var initX = 0
    var initY = 0
    var touchX = 0f
    var touchY = 0f

    view.setOnTouchListener { _, event ->
      if (latestSettings.ghostTapPassthrough) return@setOnTouchListener false
      when (event.action) {
        MotionEvent.ACTION_DOWN -> {
          initX = params.x
          initY = params.y
          touchX = event.rawX
          touchY = event.rawY
          true
        }
        MotionEvent.ACTION_MOVE -> {
          params.x = initX + (event.rawX - touchX).roundToInt()
          params.y = initY + (event.rawY - touchY).roundToInt()
          runCatching { windowManager.updateViewLayout(view, params) }
          true
        }
        else -> false
      }
    }
  }

  private fun buildNotification(): Notification {
    val openIntent =
      PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )

    val stopIntent =
      PendingIntent.getService(
        this,
        1,
        Intent(this, LiveHudOverlayService::class.java).setAction(ACTION_STOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )

    val ghostIntent =
      PendingIntent.getService(
        this,
        2,
        Intent(this, LiveHudOverlayService::class.java).setAction(ACTION_TOGGLE_GHOST),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(getString(R.string.hud_notification_title))
      .setContentText(getString(R.string.hud_notification_text))
      .setContentIntent(openIntent)
      .setOngoing(true)
      .setSilent(true)
      .addAction(0, getString(R.string.hud_ghost_toggle), ghostIntent)
      .addAction(0, getString(R.string.hud_stop_action), stopIntent)
      .build()
  }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val mgr = getSystemService(NotificationManager::class.java)
      val channel =
        NotificationChannel(
          CHANNEL_ID,
          getString(R.string.hud_notification_channel_name),
          NotificationManager.IMPORTANCE_LOW,
        ).apply {
          description = getString(R.string.hud_notification_channel_desc)
          setShowBadge(false)
        }
      mgr.createNotificationChannel(channel)
    }
  }

  private fun stopAllAndSelf() {
    voiceTranslator?.stop()
    screenOcrProcessor?.stop()
    inPlaceCanvasView?.let { runCatching { windowManager.removeView(it) } }
    inPlaceCanvasView = null
    rootOverlayView?.let { runCatching { windowManager.removeView(it) } }
    rootOverlayView = null
    appContainer.feedBus.clearInPlaceBlocks()
    appContainer.feedBus.updateTelemetry {
      it.copy(
        isHudRunning = false,
        isVoiceListening = false,
        isScreenOcrActive = false,
        statusBanner = "Overlay HUD stopped",
      )
    }
    stopForeground(STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  override fun onDestroy() {
    voiceTranslator?.stop()
    screenOcrProcessor?.stop()
    inPlaceCanvasView?.let { runCatching { windowManager.removeView(it) } }
    inPlaceCanvasView = null
    rootOverlayView?.let { runCatching { windowManager.removeView(it) } }
    rootOverlayView = null
    appContainer.feedBus.clearInPlaceBlocks()
    appContainer.feedBus.updateTelemetry {
      it.copy(isHudRunning = false, isVoiceListening = false, isScreenOcrActive = false)
    }
    serviceScope.cancel()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null
}
