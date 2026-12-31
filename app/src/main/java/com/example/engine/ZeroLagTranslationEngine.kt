package com.example.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.util.LruCache
import com.example.data.InPlaceOverlayBlock
import com.example.data.LanguagePackInfo
import com.example.data.NormalizedRect
import com.example.data.TranslatedCallout
import com.example.data.TranslationSource
import com.example.data.ValorantCalloutFastPath
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Ultra-low-latency parallel on-device language auto-detection + English translation engine.
 *
 * Works 100% offline outdoors once language packs are downloaded:
 * 1. LruCache (512 entries) for zero-allocation <0.1ms instant repeat hits
 * 2. Universal & Valorant Mobile UI/Weapon/Agent/Callout fast-path dictionary (<0.1ms, always offline)
 * 3. Deterministic Unicode script fast-detect (skips LanguageID ML model for CJK/Hangul/Cyrillic/Arabic/Devanagari)
 * 4. Parallel coroutine batch translation using pre-downloaded offline ML Kit models
 */
class ZeroLagTranslationEngine(
  private val context: Context,
  private val feedBus: LiveFeedBus,
) {

  private val languageIdentifier by lazy {
    LanguageIdentification.getClient(
      LanguageIdentificationOptions.Builder().setConfidenceThreshold(0.32f).build()
    )
  }

  private val remoteModelManager by lazy { RemoteModelManager.getInstance() }
  private val translatorPool = ConcurrentHashMap<String, Translator>()
  private val downloadedLanguages = ConcurrentHashMap.newKeySet<String>()
  private val inFlightDownloads = ConcurrentHashMap.newKeySet<String>()
  private val translationCache = LruCache<String, CachedTranslation>(512)

  private data class CachedTranslation(
    val englishText: String,
    val langCode: String,
    val langName: String,
    val confidence: Float,
    val isFastPath: Boolean,
  )

  data class BatchOcrItem(
    val text: String,
    val rect: NormalizedRect,
  )

  val supportedPacksCatalog: List<LanguagePackInfo> =
    listOf(
      LanguagePackInfo(TranslateLanguage.CHINESE, "Chinese", "APAC / CN", "开始游戏 / 绕后了小心"),
      LanguagePackInfo(TranslateLanguage.JAPANESE, "Japanese", "APAC / JP", "Bラッシュ行こう"),
      LanguagePackInfo(TranslateLanguage.KOREAN, "Korean", "APAC / KR", "뒤치기 조심해"),
      LanguagePackInfo(TranslateLanguage.TAGALOG, "Tagalog (Filipino)", "APAC / PH", "Tara B rush"),
      LanguagePackInfo(TranslateLanguage.INDONESIAN, "Indonesian", "APAC / SEA", "Gas A sekarang"),
      LanguagePackInfo(TranslateLanguage.VIETNAMESE, "Vietnamese", "APAC / VN", "Đẩy B nhanh"),
      LanguagePackInfo(TranslateLanguage.THAI, "Thai", "APAC / TH", "ไปบีเลยเพื่อน"),
      LanguagePackInfo(TranslateLanguage.MALAY, "Malay", "APAC / MY", "Musuh di belakang"),
      LanguagePackInfo(TranslateLanguage.HINDI, "Hindi", "APAC / IN", "बी साइट पर आओ"),
      LanguagePackInfo(TranslateLanguage.SPANISH, "Spanish", "LATAM / EU", "Rotar B rápido"),
      LanguagePackInfo(TranslateLanguage.PORTUGUESE, "Portuguese", "BR / LATAM", "Bora B tá miado"),
      LanguagePackInfo(TranslateLanguage.RUSSIAN, "Russian", "EMEA / CIS", "Раш Б быстро"),
      LanguagePackInfo(TranslateLanguage.TURKISH, "Turkish", "EMEA / TR", "B'ye dönün"),
      LanguagePackInfo(TranslateLanguage.FRENCH, "French", "EMEA / FR", "Allez sur B"),
      LanguagePackInfo(TranslateLanguage.GERMAN, "German", "EMEA / DE", "Achtung Flanke"),
      LanguagePackInfo(TranslateLanguage.ARABIC, "Arabic", "MENA", "هجوم على ب"),
    )

  suspend fun refreshDownloadedModels(): Set<String> =
    withContext(Dispatchers.IO) {
      val models =
        runCatching {
            remoteModelManager.getDownloadedModels(TranslateRemoteModel::class.java).await()
          }
          .getOrDefault(emptySet())
      val codes = models.map { it.language }.toSet()
      downloadedLanguages.clear()
      downloadedLanguages.addAll(codes)
      val offlineReadyCount = codes.count { it != TranslateLanguage.ENGLISH }
      feedBus.updateTelemetry {
        it.copy(
          offlinePackCount = offlineReadyCount,
          isDeviceOnline = isNetworkAvailable(),
        )
      }
      codes
    }

  fun isNetworkAvailable(): Boolean {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
  }

  suspend fun downloadLanguagePack(
    mlKitCode: String,
    wifiOnly: Boolean = false,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val model = TranslateRemoteModel.Builder(mlKitCode).build()
        val conditionsBuilder = DownloadConditions.Builder()
        if (wifiOnly) conditionsBuilder.requireWifi()
        remoteModelManager.download(model, conditionsBuilder.build()).await()
        downloadedLanguages.add(mlKitCode)
        getOrCreateTranslator(mlKitCode)
        Unit
      }
    }

  suspend fun deleteLanguagePack(mlKitCode: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        translatorPool.remove(mlKitCode)?.close()
        val model = TranslateRemoteModel.Builder(mlKitCode).build()
        remoteModelManager.deleteDownloadedModel(model).await()
        downloadedLanguages.remove(mlKitCode)
        Unit
      }
    }

  suspend fun prewarmInstalledTranslators() =
    withContext(Dispatchers.IO) {
      val codes = refreshDownloadedModels()
      codes.forEach { code ->
        if (code != TranslateLanguage.ENGLISH) {
          getOrCreateTranslator(code)
        }
      }
    }

  /**
   * Translates an entire screen's OCR blocks in parallel for instant full-screen English overlay.
   */
  suspend fun translateBatchForOverlay(
    items: List<BatchOcrItem>,
    wifiOnlyDownloads: Boolean = false,
  ): List<InPlaceOverlayBlock> =
    withContext(Dispatchers.Default) {
      if (items.isEmpty()) return@withContext emptyList()
      val now = System.currentTimeMillis()
      coroutineScope {
        items
          .map { item ->
            async {
              val result =
                translateToEnglish(
                  rawText = item.text,
                  source = TranslationSource.SCREEN_CHAT_OCR,
                  wifiOnlyDownloads = wifiOnlyDownloads,
                  publishToFeed = false,
                ) ?: return@async null

              // Only overlay blocks that actually need translation (skip already-English UI text)
              if (
                result.detectedLangCode == "en" ||
                  result.englishText.equals(result.originalText, ignoreCase = true)
              ) {
                return@async null
              }

              InPlaceOverlayBlock(
                id = result.id,
                rect = item.rect,
                originalText = result.originalText,
                englishText = result.englishText,
                detectedLangCode = result.detectedLangCode,
                latencyMs = result.latencyMs,
                isFastPath = result.isFastPath,
                timestampMs = now,
              )
            }
          }
          .awaitAll()
          .filterNotNull()
      }
    }

  suspend fun translateToEnglish(
    rawText: String,
    source: TranslationSource,
    wifiOnlyDownloads: Boolean = false,
    publishToFeed: Boolean = true,
    isPartial: Boolean = false,
  ): TranslatedCallout? =
    withContext(Dispatchers.Default) {
      val cleaned = rawText.trim().replace(Regex("\\s+"), " ")
      if (cleaned.length < 2) return@withContext null

      val startNs = SystemClock.elapsedRealtimeNanos()

      // 1. Hot LRU cache check (< 0.1 ms)
      synchronized(translationCache) { translationCache.get(cleaned.lowercase()) }?.let { cached ->
        val elapsedMs = ((SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L).coerceAtLeast(1L)
        val callout =
          TranslatedCallout(
            id = feedBus.nextId(),
            originalText = cleaned,
            englishText = cached.englishText,
            detectedLangCode = cached.langCode,
            detectedLangName = cached.langName,
            confidence = cached.confidence,
            latencyMs = elapsedMs,
            source = source,
            timestampMs = System.currentTimeMillis(),
            isFastPath = cached.isFastPath,
            isPartial = isPartial,
          )
        if (publishToFeed) feedBus.publishCallout(callout)
        return@withContext callout
      }

      // 2. Valorant Mobile UI + Callout fast-path dictionary (< 0.1 ms)
      ValorantCalloutFastPath.match(cleaned)?.let { match ->
        val elapsedMs = ((SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L).coerceAtLeast(1L)
        synchronized(translationCache) {
          translationCache.put(
            cleaned.lowercase(),
            CachedTranslation(
              englishText = match.english,
              langCode = match.langCode,
              langName = match.langName,
              confidence = 1.0f,
              isFastPath = true,
            ),
          )
        }
        val callout =
          TranslatedCallout(
            id = feedBus.nextId(),
            originalText = cleaned,
            englishText = match.english,
            detectedLangCode = match.langCode,
            detectedLangName = match.langName,
            confidence = 1.0f,
            latencyMs = elapsedMs,
            source = source,
            timestampMs = System.currentTimeMillis(),
            isFastPath = true,
            isPartial = isPartial,
          )
        if (publishToFeed) feedBus.publishCallout(callout)
        return@withContext callout
      }

      // 3. Deterministic script fast-detect OR ML Kit Language ID
      val scriptHint = fastScriptLanguageHint(cleaned)
      val mlKitLang: String?
      val confidence: Float

      if (scriptHint != null) {
        mlKitLang = scriptHint
        confidence = 0.99f
      } else {
        val possibleLangs =
          runCatching { languageIdentifier.identifyPossibleLanguages(cleaned).await() }
            .getOrDefault(emptyList())
        val bestMatch = possibleLangs.firstOrNull { it.languageTag != "und" }
        val rawTag = bestMatch?.languageTag ?: "und"
        confidence = bestMatch?.confidence ?: 0f
        mlKitLang = mapToTranslateLanguage(rawTag)
      }

      if (mlKitLang == null || mlKitLang == TranslateLanguage.ENGLISH) {
        val elapsedMs = ((SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L).coerceAtLeast(1L)
        val langCode = if (mlKitLang == TranslateLanguage.ENGLISH) "en" else "und"
        val langName = if (mlKitLang == TranslateLanguage.ENGLISH) "English" else "Auto"
        val callout =
          TranslatedCallout(
            id = feedBus.nextId(),
            originalText = cleaned,
            englishText = cleaned,
            detectedLangCode = langCode,
            detectedLangName = langName,
            confidence = confidence,
            latencyMs = elapsedMs,
            source = source,
            timestampMs = System.currentTimeMillis(),
            isFastPath = false,
            isPartial = isPartial,
          )
        if (publishToFeed) feedBus.publishCallout(callout)
        return@withContext callout
      }

      // 4. On-device neural translation to English
      val translator = getOrCreateTranslator(mlKitLang)
      if (!downloadedLanguages.contains(mlKitLang)) {
        // Ensure we didn't miss an already-installed pack on cold start
        if (downloadedLanguages.isEmpty()) {
          refreshDownloadedModels()
        }
      }
      if (!downloadedLanguages.contains(mlKitLang)) {
        val online = isNetworkAvailable()
        feedBus.updateTelemetry { it.copy(isDeviceOnline = online) }
        if (!online) {
          val elapsedMs =
            ((SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L).coerceAtLeast(1L)
          val fallback =
            TranslatedCallout(
              id = feedBus.nextId(),
              originalText = cleaned,
              englishText = "[Offline • Need ${displayNameForTag(mlKitLang)} pack] $cleaned",
              detectedLangCode = mlKitLang,
              detectedLangName = displayNameForTag(mlKitLang),
              confidence = confidence,
              latencyMs = elapsedMs,
              source = source,
              timestampMs = System.currentTimeMillis(),
              isPartial = isPartial,
            )
          if (publishToFeed) feedBus.publishCallout(fallback)
          return@withContext fallback
        }
        val conditions =
          DownloadConditions.Builder()
            .apply { if (wifiOnlyDownloads) requireWifi() }
            .build()
        if (inFlightDownloads.add(mlKitLang)) {
          val ok =
            runCatching {
                translator.downloadModelIfNeeded(conditions).await()
                downloadedLanguages.add(mlKitLang)
                true
              }
              .getOrDefault(false)
          inFlightDownloads.remove(mlKitLang)
          if (!ok) {
            val elapsedMs =
              ((SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L).coerceAtLeast(1L)
            val fallback =
              TranslatedCallout(
                id = feedBus.nextId(),
                originalText = cleaned,
                englishText = "[Pack needed: ${displayNameForTag(mlKitLang)}] $cleaned",
                detectedLangCode = mlKitLang,
                detectedLangName = displayNameForTag(mlKitLang),
                confidence = confidence,
                latencyMs = elapsedMs,
                source = source,
                timestampMs = System.currentTimeMillis(),
                isPartial = isPartial,
              )
            if (publishToFeed) feedBus.publishCallout(fallback)
            return@withContext fallback
          }
        } else {
          return@withContext null
        }
      }

      val translated =
        runCatching { translator.translate(cleaned).await() }.getOrElse { cleaned }
      val elapsedMs = ((SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L).coerceAtLeast(1L)
      val langName = displayNameForTag(mlKitLang)

      synchronized(translationCache) {
        translationCache.put(
          cleaned.lowercase(),
          CachedTranslation(
            englishText = translated,
            langCode = mlKitLang,
            langName = langName,
            confidence = confidence,
            isFastPath = false,
          ),
        )
      }

      val callout =
        TranslatedCallout(
          id = feedBus.nextId(),
          originalText = cleaned,
          englishText = translated,
          detectedLangCode = mlKitLang,
          detectedLangName = langName,
          confidence = confidence,
          latencyMs = elapsedMs,
          source = source,
          timestampMs = System.currentTimeMillis(),
          isFastPath = false,
          isPartial = isPartial,
        )
      if (publishToFeed) feedBus.publishCallout(callout)
      callout
    }

  /**
   * Skips ML Kit Language Identification for unambiguous scripts (< 0.01 ms).
   */
  private fun fastScriptLanguageHint(text: String): String? {
    var hasHangul = false
    var hasKana = false
    var hasHan = false
    var hasCyrillic = false
    var hasThai = false
    var hasArabic = false
    var hasDevanagari = false

    for (ch in text) {
      when (ch) {
        in '\uAC00'..'\uD7AF', in '\u1100'..'\u11FF' -> hasHangul = true
        in '\u3040'..'\u30FF' -> hasKana = true
        in '\u4E00'..'\u9FFF' -> hasHan = true
        in '\u0400'..'\u04FF' -> hasCyrillic = true
        in '\u0E00'..'\u0E7F' -> hasThai = true
        in '\u0600'..'\u06FF' -> hasArabic = true
        in '\u0900'..'\u097F' -> hasDevanagari = true
      }
    }

    return when {
      hasHangul -> TranslateLanguage.KOREAN
      hasKana -> TranslateLanguage.JAPANESE
      hasHan -> TranslateLanguage.CHINESE
      hasCyrillic -> TranslateLanguage.RUSSIAN
      hasThai -> TranslateLanguage.THAI
      hasArabic -> TranslateLanguage.ARABIC
      hasDevanagari -> TranslateLanguage.HINDI
      else -> null
    }
  }

  private fun getOrCreateTranslator(sourceLang: String): Translator {
    return translatorPool.getOrPut(sourceLang) {
      val options =
        TranslatorOptions.Builder()
          .setSourceLanguage(sourceLang)
          .setTargetLanguage(TranslateLanguage.ENGLISH)
          .build()
      Translation.getClient(options)
    }
  }

  private fun mapToTranslateLanguage(rawTag: String): String? {
    val lower = rawTag.lowercase(Locale.ROOT)
    val base = lower.substringBefore("-")
    val normalized =
      when (base) {
        "fil" -> TranslateLanguage.TAGALOG
        "in" -> TranslateLanguage.INDONESIAN
        "iw" -> TranslateLanguage.HEBREW
        else -> base
      }
    return TranslateLanguage.fromLanguageTag(normalized)
  }

  fun displayNameForTag(tag: String): String {
    val match = supportedPacksCatalog.firstOrNull { it.mlKitCode.equals(tag, ignoreCase = true) }
    if (match != null) return match.displayName
    val locale = Locale.forLanguageTag(tag)
    val name = locale.getDisplayLanguage(Locale.ENGLISH)
    return name.takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) } ?: tag.uppercase()
  }

  fun close() {
    translatorPool.values.forEach { runCatching { it.close() } }
    translatorPool.clear()
    runCatching { languageIdentifier.close() }
  }
}
