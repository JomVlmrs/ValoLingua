package com.example

import android.app.Application
import com.example.data.SettingsRepository
import com.example.engine.LiveFeedBus
import com.example.engine.ZeroLagTranslationEngine

class ValoLinguaApp : Application() {

  val settingsRepository: SettingsRepository by lazy { SettingsRepository(this) }

  val feedBus: LiveFeedBus by lazy { LiveFeedBus() }

  val translationEngine: ZeroLagTranslationEngine by lazy {
    ZeroLagTranslationEngine(applicationContext, feedBus)
  }

  override fun onTerminate() {
    translationEngine.close()
    super.onTerminate()
  }
}
