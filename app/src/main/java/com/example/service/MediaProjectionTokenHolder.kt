package com.example.service

import android.app.Activity
import android.content.Intent

object MediaProjectionTokenHolder {
  @Volatile var resultCode: Int = Activity.RESULT_CANCELED
  @Volatile var dataIntent: Intent? = null

  fun setToken(code: Int, data: Intent?) {
    resultCode = code
    dataIntent = data
  }

  fun hasToken(): Boolean = resultCode == Activity.RESULT_OK && dataIntent != null

  fun clear() {
    resultCode = Activity.RESULT_CANCELED
    dataIntent = null
  }
}
