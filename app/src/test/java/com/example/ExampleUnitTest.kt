package com.example

import com.example.data.TranslatedCallout
import com.example.data.TranslationSource
import com.example.data.ValorantCalloutFastPath
import com.example.engine.LiveFeedBus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

  @Test
  fun fastPath_matchesMultilingualCallouts() {
    val tl = ValorantCalloutFastPath.match("Tara B!!")
    assertNotNull(tl)
    assertEquals("tl", tl?.langCode)
    assertEquals("Let's go B", tl?.english)

    val ja = ValorantCalloutFastPath.match("裏取り")
    assertNotNull(ja)
    assertEquals("ja", ja?.langCode)
    assertEquals("Flanking behind", ja?.english)

    val es = ValorantCalloutFastPath.match("Rotar B")
    assertNotNull(es)
    assertEquals("es", es?.langCode)
    assertEquals("Rotate B", es?.english)

    val cnPlay = ValorantCalloutFastPath.match("开始游戏")
    assertNotNull(cnPlay)
    assertEquals("zh", cnPlay?.langCode)
    assertEquals("Play", cnPlay?.english)

    val cnVandal = ValorantCalloutFastPath.match("狂徒")
    assertNotNull(cnVandal)
    assertEquals("Vandal", cnVandal?.english)
  }

  @Test
  fun liveFeedBus_capsHudLinesAndPrunesExpired() {
    val bus = LiveFeedBus()
    val now = 100_000L
    repeat(5) { idx ->
      bus.publishCallout(
        TranslatedCallout(
          id = bus.nextId(),
          originalText = "msg $idx",
          englishText = "en $idx",
          detectedLangCode = "es",
          detectedLangName = "Spanish",
          confidence = 0.9f,
          latencyMs = 5L,
          source = TranslationSource.MANUAL_TEST,
          timestampMs = now + idx * 1000L,
        ),
        maxHudLines = 3,
      )
    }

    assertEquals(3, bus.hudLines.value.size)
    assertEquals(5, bus.feedHistory.value.size)

    bus.pruneExpiredHudLines(autoFadeSeconds = 5, nowMs = now + 8_500L)
    assertTrue(bus.hudLines.value.all { it.timestampMs >= now + 3_500L })
  }
}
