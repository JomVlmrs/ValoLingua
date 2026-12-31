package com.example.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.View
import com.example.data.InPlaceOverlayBlock
import kotlin.math.roundToInt

/**
 * Hardware-accelerated, 100% touch-passthrough full-screen Canvas View.
 * Renders crisp English replacement labels directly at the bounding-box coordinates
 * of foreign Valorant Mobile menus, buy menu items, killfeed, and chat lines.
 */
class InPlaceEnglishCanvasView(context: Context) : View(context) {

  private var blocks: List<InPlaceOverlayBlock> = emptyList()
  private var maskAlpha: Int = 224

  private val density = context.resources.displayMetrics.density
  private val cornerRadius = 6f * density
  private val padH = 6f * density
  private val padV = 2f * density

  private val bgPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
      color = Color.argb(maskAlpha, 10, 14, 21)
    }

  private val borderPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = 1f * density
      color = Color.argb(130, 0, 229, 255)
    }

  private val fastBorderPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = 1f * density
      color = Color.argb(145, 0, 230, 118)
    }

  private val textPaint =
    TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

  private val reusableRect = RectF()
  private val minTextPx =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10f, context.resources.displayMetrics)
  private val maxTextPx =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 17f, context.resources.displayMetrics)

  fun updateBlocks(newBlocks: List<InPlaceOverlayBlock>, opacity: Float) {
    blocks = newBlocks
    maskAlpha = (opacity * 255f).roundToInt().coerceIn(90, 248)
    bgPaint.color = Color.argb(maskAlpha, 10, 14, 21)
    invalidate()
  }

  override fun onDraw(canvas: Canvas) {
    super.onDraw(canvas)
    if (blocks.isEmpty() || width <= 0 || height <= 0) return

    val w = width.toFloat()
    val h = height.toFloat()

    for (block in blocks) {
      val left = (block.rect.left * w - padH).coerceAtLeast(2f)
      val top = (block.rect.top * h - padV).coerceAtLeast(2f)
      val right = (block.rect.right * w + padH).coerceAtMost(w - 2f)
      val bottom = (block.rect.bottom * h + padV).coerceAtMost(h - 2f)

      if (right - left < 12f || bottom - top < 10f) continue

      val boxH = bottom - top
      val targetTextSize = (boxH * 0.68f).coerceIn(minTextPx, maxTextPx)
      textPaint.textSize = targetTextSize

      val measuredWidth = textPaint.measureText(block.englishText)
      val finalRight = maxOf(right, (left + measuredWidth + padH * 2f).coerceAtMost(w - 4f))

      reusableRect.set(left, top, finalRight, bottom)
      canvas.drawRoundRect(reusableRect, cornerRadius, cornerRadius, bgPaint)
      canvas.drawRoundRect(
        reusableRect,
        cornerRadius,
        cornerRadius,
        if (block.isFastPath) fastBorderPaint else borderPaint,
      )

      val availW = (finalRight - left - padH * 2f).coerceAtLeast(8f)
      val ellipsized =
        TextUtils.ellipsize(block.englishText, textPaint, availW, TextUtils.TruncateAt.END)
          .toString()

      val fm = textPaint.fontMetrics
      val baselineY = reusableRect.centerY() - (fm.ascent + fm.descent) / 2f
      canvas.drawText(ellipsized, left + padH, baselineY, textPaint)
    }
  }
}
