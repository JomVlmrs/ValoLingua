package com.example.engine

import com.example.data.EngineTelemetry
import com.example.data.InPlaceOverlayBlock
import com.example.data.TranslatedCallout
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class LiveFeedBus {

  private val idGen = AtomicLong(1L)

  private val _telemetry = MutableStateFlow(EngineTelemetry())
  val telemetry: StateFlow<EngineTelemetry> = _telemetry.asStateFlow()

  private val _feedHistory = MutableStateFlow<List<TranslatedCallout>>(emptyList())
  val feedHistory: StateFlow<List<TranslatedCallout>> = _feedHistory.asStateFlow()

  private val _hudLines = MutableStateFlow<List<TranslatedCallout>>(emptyList())
  val hudLines: StateFlow<List<TranslatedCallout>> = _hudLines.asStateFlow()

  private val _inPlaceBlocks = MutableStateFlow<List<InPlaceOverlayBlock>>(emptyList())
  val inPlaceBlocks: StateFlow<List<InPlaceOverlayBlock>> = _inPlaceBlocks.asStateFlow()

  private var cumulativeLatencyMs = 0L
  private var latencySamples = 0L

  fun nextId(): Long = idGen.getAndIncrement()

  fun publishCallout(callout: TranslatedCallout, maxHudLines: Int = 3) {
    cumulativeLatencyMs += callout.latencyMs
    latencySamples += 1L
    val avg = (cumulativeLatencyMs / latencySamples).coerceAtLeast(0L)

    if (!callout.isPartial) {
      _feedHistory.update { current -> (listOf(callout) + current).take(50) }
    }

    _hudLines.update { current ->
      val filtered =
        current.filterNot {
          it.isPartial && it.source == callout.source ||
            it.originalText.equals(callout.originalText, ignoreCase = true)
        }
      (listOf(callout) + filtered).take(maxHudLines)
    }

    _telemetry.update { prev ->
      prev.copy(
        lastLatencyMs = callout.latencyMs,
        averageLatencyMs = avg,
        totalTranslatedCount = prev.totalTranslatedCount + if (callout.isPartial) 0 else 1,
        activeLanguageLabel = callout.detectedLangCode.uppercase(),
      )
    }
  }

  fun publishInPlaceBlocks(blocks: List<InPlaceOverlayBlock>) {
    _inPlaceBlocks.value = blocks
    val fastest = blocks.minByOrNull { it.latencyMs }
    val latest = blocks.firstOrNull()
    if (latest != null) {
      _telemetry.update { prev ->
        prev.copy(
          lastLatencyMs = fastest?.latencyMs ?: latest.latencyMs,
          activeLanguageLabel = latest.detectedLangCode.uppercase(),
          totalTranslatedCount = prev.totalTranslatedCount + blocks.size,
        )
      }
    }
  }

  fun clearInPlaceBlocks() {
    if (_inPlaceBlocks.value.isNotEmpty()) {
      _inPlaceBlocks.value = emptyList()
    }
  }

  fun pruneExpiredHudLines(autoFadeSeconds: Int, nowMs: Long = System.currentTimeMillis()) {
    val cutoff = nowMs - (autoFadeSeconds * 1000L)
    _hudLines.update { current ->
      if (current.none { it.timestampMs < cutoff }) current
      else current.filter { it.timestampMs >= cutoff }
    }
  }

  fun incrementSkippedFrame() {
    _telemetry.update { it.copy(skippedUnchangedFrames = it.skippedUnchangedFrames + 1L) }
  }

  fun updateTelemetry(transform: (EngineTelemetry) -> EngineTelemetry) {
    _telemetry.update(transform)
  }

  fun clearFeed() {
    _feedHistory.value = emptyList()
    _hudLines.value = emptyList()
    _inPlaceBlocks.value = emptyList()
  }
}
