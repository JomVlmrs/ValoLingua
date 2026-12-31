package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.FpsGuardProfile
import com.example.data.OcrScriptMode
import com.example.ui.ValoUiState
import com.example.ui.theme.ValoBorder
import com.example.ui.theme.ValoCrimson
import com.example.ui.theme.ValoCyan
import com.example.ui.theme.ValoEmerald
import com.example.ui.theme.ValoObsidian
import com.example.ui.theme.ValoSurface
import com.example.ui.theme.ValoSurfaceBright
import com.example.ui.theme.ValoSurfaceElevated
import com.example.ui.theme.ValoTextMuted
import com.example.ui.theme.ValoTextPrimary
import com.example.ui.theme.ValoTextSecondary

@Composable
fun HudTuningScreen(
  uiState: ValoUiState,
  onFpsProfileSelected: (FpsGuardProfile) -> Unit,
  onOcrScriptSelected: (OcrScriptMode) -> Unit,
  onOpacityChanged: (Float) -> Unit,
  onFontSizeChanged: (Float) -> Unit,
  onAutoFadeChanged: (Int) -> Unit,
  onRoiChanged: (Float, Float, Float, Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  val settings = uiState.settings

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 680.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // FPS Guard Profile
      item {
        SectionHeader(
          title = "FPS-GUARD CPU THROTTLE",
          trailing = "${uiState.telemetry.skippedUnchangedFrames} FRAMES SKIPPED",
        )
        Spacer(Modifier.height(8.dp))
        Card(
          colors = CardDefaults.cardColors(containerColor = ValoSurface),
          border = BorderStroke(1.dp, ValoBorder),
          shape = MaterialTheme.shapes.medium,
        ) {
          Column(modifier = Modifier.padding(vertical = 4.dp)) {
            FpsGuardProfile.entries.forEach { profile ->
              val selected = settings.fpsProfile == profile
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .clickable { onFpsProfileSelected(profile) }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("fps_profile_${profile.name}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                RadioButton(
                  selected = selected,
                  onClick = { onFpsProfileSelected(profile) },
                  colors =
                    RadioButtonDefaults.colors(
                      selectedColor = ValoEmerald,
                      unselectedColor = ValoTextMuted,
                    ),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = profile.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selected) ValoEmerald else ValoTextPrimary,
                  )
                  Text(
                    text = profile.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ValoTextSecondary,
                  )
                }
                Icon(
                  imageVector = Icons.Filled.Speed,
                  contentDescription = null,
                  tint = if (selected) ValoEmerald else ValoTextMuted,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }
      }

      // HUD Visuals
      item {
        SectionHeader(title = "OVERLAY HUD APPEARANCE", trailing = "HARDWARE ACCEL")
        Spacer(Modifier.height(8.dp))
        Card(
          colors = CardDefaults.cardColors(containerColor = ValoSurface),
          border = BorderStroke(1.dp, ValoBorder),
          shape = MaterialTheme.shapes.medium,
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            SliderSetting(
              label = "Backdrop Opacity",
              valueText = "${(settings.hudOpacity * 100).toInt()}%",
              value = settings.hudOpacity,
              range = 0.30f..0.95f,
              onValueChange = onOpacityChanged,
            )
            SliderSetting(
              label = "Subtitle Font Size",
              valueText = "${settings.hudFontSizeSp.toInt()}sp",
              value = settings.hudFontSizeSp,
              range = 11f..20f,
              onValueChange = onFontSizeChanged,
            )
            SliderSetting(
              label = "Auto-Fade Timeout",
              valueText = "${settings.autoFadeSeconds}s",
              value = settings.autoFadeSeconds.toFloat(),
              range = 3f..15f,
              onValueChange = { onAutoFadeChanged(it.toInt()) },
            )
          }
        }
      }

      // OCR Script Mode
      item {
        SectionHeader(title = "GAME SCREEN SCRIPT ENGINE", trailing = "100% OFFLINE")
        Spacer(Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OcrScriptMode.entries.forEach { mode ->
            val selected = settings.ocrScriptMode == mode
            Surface(
              onClick = { onOcrScriptSelected(mode) },
              modifier = Modifier.width(156.dp).testTag("ocr_mode_${mode.name}"),
              color = if (selected) ValoCyan.copy(alpha = 0.14f) else ValoSurface,
              border = BorderStroke(1.dp, if (selected) ValoCyan else ValoBorder),
              shape = MaterialTheme.shapes.medium,
            ) {
              Column(modifier = Modifier.padding(12.dp)) {
                Text(
                  text = mode.label,
                  style = MaterialTheme.typography.labelSmall,
                  color = if (selected) ValoCyan else ValoTextPrimary,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                  text = mode.hint,
                  style = MaterialTheme.typography.bodyMedium,
                  color = ValoTextMuted,
                )
              }
            }
          }
        }
      }

      // Chat ROI Box Tuner
      item {
        SectionHeader(title = "CHAT BOX SCAN REGION (ROI)", trailing = "SAVES 90% CPU")
        Spacer(Modifier.height(8.dp))
        Card(
          colors = CardDefaults.cardColors(containerColor = ValoSurface),
          border = BorderStroke(1.dp, ValoBorder),
          shape = MaterialTheme.shapes.medium,
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .aspectRatio(16f / 9f)
                  .background(ValoObsidian, RoundedCornerShape(10.dp))
            ) {
              Canvas(modifier = Modifier.fillMaxSize()) {
                // Stylized game frame + minimap + crosshair indicator
                drawRect(
                  color = ValoBorder,
                  style = Stroke(width = 3f),
                )
                drawCircle(
                  color = ValoTextMuted.copy(alpha = 0.35f),
                  radius = 10f,
                  center = Offset(size.width / 2f, size.height / 2f),
                  style = Stroke(width = 2f),
                )
                // Highlighted Chat ROI
                val leftPx = settings.chatRoiLeft * size.width
                val topPx = settings.chatRoiTop * size.height
                val widthPx = ((settings.chatRoiRight - settings.chatRoiLeft).coerceAtLeast(0.12f)) * size.width
                val heightPx = ((settings.chatRoiBottom - settings.chatRoiTop).coerceAtLeast(0.12f)) * size.height

                drawRect(
                  color = ValoCrimson.copy(alpha = 0.22f),
                  topLeft = Offset(leftPx, topPx),
                  size = Size(widthPx, heightPx),
                )
                drawRect(
                  color = ValoCrimson,
                  topLeft = Offset(leftPx, topPx),
                  size = Size(widthPx, heightPx),
                  style = Stroke(width = 4f),
                )
              }
              Text(
                text = "GAME CHAT SCAN ZONE",
                style = MaterialTheme.typography.labelSmall,
                color = ValoTextSecondary,
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
              )
            }

            SliderSetting(
              label = "Zone Top",
              valueText = "${(settings.chatRoiTop * 100).toInt()}%",
              value = settings.chatRoiTop,
              range = 0.10f..0.75f,
              onValueChange = { newTop ->
                onRoiChanged(
                  settings.chatRoiLeft,
                  newTop,
                  settings.chatRoiRight,
                  settings.chatRoiBottom.coerceAtLeast(newTop + 0.15f),
                )
              },
            )
            SliderSetting(
              label = "Zone Width",
              valueText = "${((settings.chatRoiRight - settings.chatRoiLeft) * 100).toInt()}%",
              value = settings.chatRoiRight,
              range = 0.22f..0.90f,
              onValueChange = { newRight ->
                onRoiChanged(
                  settings.chatRoiLeft,
                  settings.chatRoiTop,
                  newRight,
                  settings.chatRoiBottom,
                )
              },
            )
          }
        }
      }

      item { Spacer(Modifier.height(12.dp)) }
    }
  }
}

@Composable
private fun SliderSetting(
  label: String,
  valueText: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  onValueChange: (Float) -> Unit,
) {
  Column {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = label, style = MaterialTheme.typography.bodyMedium, color = ValoTextPrimary)
      Text(text = valueText, style = MaterialTheme.typography.labelMedium, color = ValoCyan)
    }
    Slider(
      value = value.coerceIn(range.start, range.endInclusive),
      onValueChange = onValueChange,
      valueRange = range,
      colors =
        SliderDefaults.colors(
          thumbColor = ValoCrimson,
          activeTrackColor = ValoCrimson,
          inactiveTrackColor = ValoSurfaceBright,
        ),
    )
  }
}
