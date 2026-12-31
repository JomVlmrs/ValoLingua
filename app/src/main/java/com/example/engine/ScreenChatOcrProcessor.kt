package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.SystemClock
import android.view.WindowManager
import com.example.data.HudOverlayMode
import com.example.data.HudSettings
import com.example.data.NormalizedRect
import com.example.data.OcrScriptMode
import com.example.data.ScanAreaMode
import com.example.data.TranslationSource
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Zero-FPS-drop screen translator supporting both Full-Screen English Client Overlay
 * (bounding-box replacement of foreign menus, buy screen, settings, killfeed, chat)
 * and focused Chat ROI mode.
 */
class ScreenChatOcrProcessor(
  private val context: Context,
  private val engine: ZeroLagTranslationEngine,
  private val feedBus: LiveFeedBus,
  private val scope: CoroutineScope,
  private val settingsProvider: () -> HudSettings,
) {
  private var mediaProjection: MediaProjection? = null
  private var virtualDisplay: VirtualDisplay? = null
  private var imageReader: ImageReader? = null
  private var ocrThread: HandlerThread? = null
  private var ocrHandler: Handler? = null

  private val isProcessingFrame = AtomicBoolean(false)
  private var lastSampleElapsedMs = 0L
  private var lastRoiSignature = 0L
  private var captureWidth = 1280
  private var captureHeight = 720
  private var densityDpi = 320

  private val recentChatLinesSeenAt = ConcurrentHashMap<String, Long>()

  private val latinRecognizer by lazy {
    TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
  }
  private val chineseRecognizer by lazy {
    TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
  }
  private val japaneseRecognizer by lazy {
    TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
  }
  private val koreanRecognizer by lazy {
    TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
  }
  private val devanagariRecognizer by lazy {
    TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
  }

  private val projectionCallback =
    object : MediaProjection.Callback() {
      override fun onStop() {
        stop()
        feedBus.updateTelemetry {
          it.copy(
            isScreenOcrActive = false,
            statusBanner = "Screen translation stopped by system",
          )
        }
      }
    }

  fun start(projection: MediaProjection) {
    stop()
    mediaProjection = projection

    val metrics = context.resources.displayMetrics
    val windowManager = context.getSystemService(WindowManager::class.java)
    val bounds = windowManager.maximumWindowMetrics.bounds
    val rawW = bounds.width().coerceAtLeast(720)
    val rawH = bounds.height().coerceAtLeast(720)

    // Downscale virtual display by 50% so SurfaceFlinger copies 75% fewer pixels
    captureWidth = (rawW / 2).coerceAtLeast(540)
    captureHeight = (rawH / 2).coerceAtLeast(420)
    densityDpi = metrics.densityDpi

    val thread = HandlerThread("ValoOcrFrameThread", Process.THREAD_PRIORITY_BACKGROUND)
    thread.start()
    ocrThread = thread
    val handler = Handler(thread.looper)
    ocrHandler = handler

    projection.registerCallback(projectionCallback, handler)

    val reader = ImageReader.newInstance(captureWidth, captureHeight, PixelFormat.RGBA_8888, 2)
    imageReader = reader
    reader.setOnImageAvailableListener({ r -> onFrameAvailable(r) }, handler)

    virtualDisplay =
      projection.createVirtualDisplay(
        "ValoLinguaEnglishClient",
        captureWidth,
        captureHeight,
        densityDpi,
        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
        reader.surface,
        null,
        handler,
      )

    feedBus.updateTelemetry {
      it.copy(isScreenOcrActive = true, statusBanner = "Instant Screen English Patch active")
    }
  }

  private fun onFrameAvailable(reader: ImageReader) {
    val image = runCatching { reader.acquireLatestImage() }.getOrNull() ?: return
    val settings = settingsProvider()
    val nowElapsed = SystemClock.elapsedRealtime()

    if (
      nowElapsed - lastSampleElapsedMs < settings.fpsProfile.sampleIntervalMs ||
        !isProcessingFrame.compareAndSet(false, true)
    ) {
      image.close()
      return
    }
    lastSampleElapsedMs = nowElapsed

    try {
      val scanFull = settings.scanAreaMode == ScanAreaMode.FULL_SCREEN_UI
      val roiLeftPx =
        if (scanFull) 0
        else (settings.chatRoiLeft * image.width).toInt().coerceIn(0, image.width - 16)
      val roiTopPx =
        if (scanFull) 0
        else (settings.chatRoiTop * image.height).toInt().coerceIn(0, image.height - 16)
      val roiRightPx =
        if (scanFull) image.width
        else (settings.chatRoiRight * image.width).toInt().coerceIn(roiLeftPx + 16, image.width)
      val roiBottomPx =
        if (scanFull) image.height
        else (settings.chatRoiBottom * image.height).toInt().coerceIn(roiTopPx + 16, image.height)

      val signature = computeStridedSignature(image, roiLeftPx, roiTopPx, roiRightPx, roiBottomPx)
      if (signature == lastRoiSignature) {
        feedBus.incrementSkippedFrame()
        image.close()
        isProcessingFrame.set(false)
        return
      }
      lastRoiSignature = signature

      val roiBitmap = cropRoiBitmap(image, roiLeftPx, roiTopPx, roiRightPx, roiBottomPx)
      val fullW = image.width.toFloat().coerceAtLeast(1f)
      val fullH = image.height.toFloat().coerceAtLeast(1f)
      image.close()

      scope.launch(Dispatchers.Default) {
        try {
          processBitmap(
            bitmap = roiBitmap,
            roiOffsetX = roiLeftPx,
            roiOffsetY = roiTopPx,
            fullWidth = fullW,
            fullHeight = fullH,
            settings = settings,
          )
        } finally {
          roiBitmap.recycle()
          isProcessingFrame.set(false)
        }
      }
    } catch (_: Throwable) {
      image.close()
      isProcessingFrame.set(false)
    }
  }

  private fun computeStridedSignature(
    image: Image,
    left: Int,
    top: Int,
    right: Int,
    bottom: Int,
  ): Long {
    val plane = image.planes[0]
    val buffer = plane.buffer
    val pixelStride = plane.pixelStride
    val rowStride = plane.rowStride

    val stepX = if (right - left > 400) 14 else 8
    val stepY = if (bottom - top > 400) 12 else 6

    var hash = -0x340d631b7bdddcdbL
    var y = top
    while (y < bottom) {
      val rowOffset = y * rowStride
      var x = left
      while (x < right) {
        val idx = rowOffset + x * pixelStride
        if (idx + 2 < buffer.limit()) {
          val r = (buffer.get(idx).toInt() and 0xF0)
          val g = (buffer.get(idx + 1).toInt() and 0xF0)
          val b = (buffer.get(idx + 2).toInt() and 0xF0)
          val packed = (r shl 8) or (g shl 4) or b
          hash = (hash xor packed.toLong()) * 1099511628211L
        }
        x += stepX
      }
      y += stepY
    }
    return hash
  }

  private fun cropRoiBitmap(
    image: Image,
    left: Int,
    top: Int,
    right: Int,
    bottom: Int,
  ): Bitmap {
    val plane = image.planes[0]
    val buffer = plane.buffer
    val pixelStride = plane.pixelStride
    val rowStride = plane.rowStride
    val rowPadding = rowStride - pixelStride * image.width

    val fullBitmap =
      Bitmap.createBitmap(
        image.width + rowPadding / pixelStride,
        image.height,
        Bitmap.Config.ARGB_8888,
      )
    buffer.rewind()
    fullBitmap.copyPixelsFromBuffer(buffer)

    if (left == 0 && top == 0 && right == image.width && bottom == image.height) {
      return fullBitmap
    }

    val cropped =
      Bitmap.createBitmap(
        fullBitmap,
        left,
        top,
        (right - left).coerceAtLeast(16),
        (bottom - top).coerceAtLeast(16),
      )
    fullBitmap.recycle()
    return cropped
  }

  private suspend fun processBitmap(
    bitmap: Bitmap,
    roiOffsetX: Int,
    roiOffsetY: Int,
    fullWidth: Float,
    fullHeight: Float,
    settings: HudSettings,
  ) {
    val recognizer = recognizerFor(settings.ocrScriptMode)
    val input = InputImage.fromBitmap(bitmap, 0)
    val visionText = runCatching { recognizer.process(input).await() }.getOrNull() ?: return

    val batchItems = ArrayList<ZeroLagTranslationEngine.BatchOcrItem>(24)
    val now = System.currentTimeMillis()
    recentChatLinesSeenAt.entries.removeIf { now - it.value > 7_000L }

    for (block in visionText.textBlocks) {
      for (line in block.lines) {
        val text = line.text.trim()
        if (text.length < 2) continue
        // Skip pure numeric HUD telemetry like "120", "01:45", "30/90", "99%"
        if (text.all { it.isDigit() || it in setOf(':', '/', '-', '.', '%', '+', ' ') }) continue

        val box = line.boundingBox ?: continue
        val normRect =
          NormalizedRect(
            left = ((box.left + roiOffsetX) / fullWidth).coerceIn(0f, 1f),
            top = ((box.top + roiOffsetY) / fullHeight).coerceIn(0f, 1f),
            right = ((box.right + roiOffsetX) / fullWidth).coerceIn(0f, 1f),
            bottom = ((box.bottom + roiOffsetY) / fullHeight).coerceIn(0f, 1f),
          )
        batchItems.add(ZeroLagTranslationEngine.BatchOcrItem(text = text, rect = normRect))
      }
    }

    if (batchItems.isEmpty()) {
      if (settings.overlayMode == HudOverlayMode.IN_PLACE_ENGLISH_CLIENT) {
        feedBus.clearInPlaceBlocks()
      }
      return
    }

    if (settings.overlayMode == HudOverlayMode.IN_PLACE_ENGLISH_CLIENT) {
      val translatedBlocks =
        engine.translateBatchForOverlay(
          items = batchItems.take(28),
          wifiOnlyDownloads = settings.wifiOnlyModelDownload,
        )
      feedBus.publishInPlaceBlocks(translatedBlocks)
    } else {
      feedBus.clearInPlaceBlocks()
      for (item in batchItems.take(8)) {
        val key = item.text.lowercase()
        if (recentChatLinesSeenAt.containsKey(key)) continue
        recentChatLinesSeenAt[key] = now
        engine.translateToEnglish(
          rawText = item.text,
          source = TranslationSource.SCREEN_CHAT_OCR,
          wifiOnlyDownloads = settings.wifiOnlyModelDownload,
        )
      }
    }
  }

  private fun recognizerFor(mode: OcrScriptMode): TextRecognizer =
    when (mode) {
      OcrScriptMode.CHINESE -> chineseRecognizer
      OcrScriptMode.JAPANESE -> japaneseRecognizer
      OcrScriptMode.KOREAN -> koreanRecognizer
      OcrScriptMode.LATIN -> latinRecognizer
      OcrScriptMode.DEVANAGARI -> devanagariRecognizer
    }

  fun stop() {
    runCatching { mediaProjection?.unregisterCallback(projectionCallback) }
    runCatching { virtualDisplay?.release() }
    runCatching { imageReader?.close() }
    runCatching { mediaProjection?.stop() }
    runCatching { ocrThread?.quitSafely() }

    virtualDisplay = null
    imageReader = null
    mediaProjection = null
    ocrThread = null
    ocrHandler = null
    isProcessingFrame.set(false)
    feedBus.clearInPlaceBlocks()
    feedBus.updateTelemetry { it.copy(isScreenOcrActive = false) }
  }
}
