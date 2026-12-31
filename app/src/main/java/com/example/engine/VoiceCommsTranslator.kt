package com.example.engine

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.data.TranslationSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Real-time streaming voice comms translator running on Android SpeechRecognizer.
 * Emits partial hypotheses every 80ms so translated English words appear live
 * while teammates are still speaking.
 */
class VoiceCommsTranslator(
  private val context: Context,
  private val engine: ZeroLagTranslationEngine,
  private val feedBus: LiveFeedBus,
  private val scope: CoroutineScope,
  private val wifiOnlyProvider: () -> Boolean,
) {
  private val mainHandler = Handler(Looper.getMainLooper())
  private var recognizer: SpeechRecognizer? = null
  private var isRunning = false
  private var lastPartialText = ""
  private var lastPartialTranslateMs = 0L
  private var consecutiveErrors = 0

  fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

  fun start() {
    mainHandler.post {
      if (isRunning) return@post
      if (!isAvailable()) {
        feedBus.updateTelemetry {
          it.copy(
            isVoiceListening = false,
            statusBanner = "Speech recognition unavailable on this device",
          )
        }
        return@post
      }
      isRunning = true
      consecutiveErrors = 0
      createAndStartListening()
    }
  }

  fun stop() {
    mainHandler.post {
      isRunning = false
      mainHandler.removeCallbacksAndMessages(null)
      runCatching {
        recognizer?.stopListening()
        recognizer?.cancel()
        recognizer?.destroy()
      }
      recognizer = null
      feedBus.updateTelemetry { it.copy(isVoiceListening = false) }
    }
  }

  private fun createAndStartListening() {
    if (!isRunning) return
    runCatching {
      recognizer?.destroy()
      val sr = SpeechRecognizer.createSpeechRecognizer(context)
      recognizer = sr
      sr.setRecognitionListener(listener)

      val intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
          putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
          putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
          putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
          putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
          putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 800L)
          putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 650L)
        }
      sr.startListening(intent)
      feedBus.updateTelemetry {
        it.copy(isVoiceListening = true, statusBanner = "Live Voice + HUD Instant Sync active")
      }
    }.onFailure {
      feedBus.updateTelemetry {
        it.copy(isVoiceListening = false, statusBanner = "Mic recognizer busy — retrying")
      }
      scheduleRestart(700L)
    }
  }

  private fun scheduleRestart(delayMs: Long) {
    if (!isRunning) return
    mainHandler.removeCallbacksAndMessages(null)
    mainHandler.postDelayed({ createAndStartListening() }, delayMs)
  }

  private val listener =
    object : RecognitionListener {
      override fun onReadyForSpeech(params: Bundle?) {
        consecutiveErrors = 0
      }

      override fun onBeginningOfSpeech() {}

      override fun onRmsChanged(rmsdB: Float) {}

      override fun onBufferReceived(buffer: ByteArray?) {}

      override fun onEndOfSpeech() {}

      override fun onError(error: Int) {
        if (!isRunning) return
        consecutiveErrors += 1
        val backoffMs =
          when (error) {
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 140L
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 450L
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
              isRunning = false
              feedBus.updateTelemetry {
                it.copy(isVoiceListening = false, statusBanner = "Microphone permission required")
              }
              return
            }
            else -> (300L * consecutiveErrors.coerceAtMost(5))
          }
        scheduleRestart(backoffMs)
      }

      override fun onResults(results: Bundle?) {
        val spoken =
          results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()
        if (!spoken.isNullOrBlank()) {
          lastPartialText = ""
          scope.launch(Dispatchers.Default) {
            engine.translateToEnglish(
              rawText = spoken,
              source = TranslationSource.VOICE_MIC,
              wifiOnlyDownloads = wifiOnlyProvider(),
              isPartial = false,
            )
          }
        }
        scheduleRestart(80L)
      }

      override fun onPartialResults(partialResults: Bundle?) {
        val partial =
          partialResults
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            ?.trim()
            ?: return
        if (partial.length < 2 || partial.equals(lastPartialText, ignoreCase = true)) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastPartialTranslateMs < 80L) return
        lastPartialTranslateMs = now
        lastPartialText = partial

        scope.launch(Dispatchers.Default) {
          engine.translateToEnglish(
            rawText = partial,
            source = TranslationSource.VOICE_MIC,
            wifiOnlyDownloads = wifiOnlyProvider(),
            isPartial = true,
          )
        }
      }

      override fun onEvent(eventType: Int, params: Bundle?) {}
    }
}
