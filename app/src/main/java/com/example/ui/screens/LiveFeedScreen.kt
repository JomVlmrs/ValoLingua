package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.TranslatedCallout
import com.example.data.TranslationSource
import com.example.ui.ValoUiState
import com.example.ui.theme.ValoBorder
import com.example.ui.theme.ValoCrimson
import com.example.ui.theme.ValoCyan
import com.example.ui.theme.ValoEmerald
import com.example.ui.theme.ValoObsidian
import com.example.ui.theme.ValoSurface
import com.example.ui.theme.ValoSurfaceElevated
import com.example.ui.theme.ValoTextMuted
import com.example.ui.theme.ValoTextPrimary
import com.example.ui.theme.ValoTextSecondary

@Composable
fun LiveFeedScreen(
  uiState: ValoUiState,
  onClearFeed: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 680.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text(
              text = "IN-GAME HUD PREVIEW",
              style = MaterialTheme.typography.labelMedium,
              color = ValoTextSecondary,
            )
            Text(
              text =
                "Opacity ${(uiState.settings.hudOpacity * 100).toInt()}% • ${uiState.settings.hudFontSizeSp.toInt()}sp",
              style = MaterialTheme.typography.labelSmall,
              color = ValoCyan,
            )
          }
          if (uiState.feedHistory.isNotEmpty()) {
            IconButton(
              onClick = onClearFeed,
              modifier = Modifier.testTag("clear_feed_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.DeleteSweep,
                contentDescription = "Clear translation feed",
                tint = ValoTextSecondary,
                modifier = Modifier.size(22.dp),
              )
            }
          }
        }
      }

      item {
        FloatingHudPreviewCard(uiState = uiState)
      }

      item {
        SectionHeader(
          title = "LIVE CALLOUT LOG",
          trailing = "${uiState.feedHistory.size} ITEMS",
        )
      }

      if (uiState.feedHistory.isEmpty()) {
        item {
          EmptyFeedCard()
        }
      } else {
        items(uiState.feedHistory, key = { it.id }) { item ->
          CalloutHistoryRow(callout = item)
        }
      }
    }
  }
}

@Composable
private fun FloatingHudPreviewCard(uiState: ValoUiState) {
  val bgColor = ValoObsidian.copy(alpha = uiState.settings.hudOpacity)
  val borderColor =
    if (uiState.settings.ghostTapPassthrough) ValoCyan.copy(alpha = 0.6f)
    else ValoCrimson.copy(alpha = 0.65f)

  Surface(
    color = bgColor,
    border = BorderStroke(1.5.dp, borderColor),
    shape = MaterialTheme.shapes.medium,
    modifier = Modifier.fillMaxWidth().testTag("hud_preview_box"),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = "VALOLINGUA",
            style = MaterialTheme.typography.labelSmall,
            color = ValoCrimson,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text =
              if (uiState.telemetry.lastLatencyMs > 0) "${uiState.telemetry.lastLatencyMs}ms"
              else "0ms",
            style = MaterialTheme.typography.labelSmall,
            color = ValoCyan,
          )
        }
        Text(
          text = if (uiState.settings.ghostTapPassthrough) "GHOST ON" else "DRAG MODE",
          style = MaterialTheme.typography.labelSmall,
          color = if (uiState.settings.ghostTapPassthrough) ValoCyan else ValoTextSecondary,
        )
      }

      if (uiState.hudLines.isEmpty()) {
        Text(
          text =
            if (uiState.settings.voiceAutoDetectEnabled) "Listening & scanning → English..."
            else "Scanning screen text & chat → English...",
          style = MaterialTheme.typography.bodyMedium,
          color = ValoTextMuted,
        )
      } else {
        uiState.hudLines.forEach { line ->
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = "[${line.detectedLangCode.uppercase()}] ${line.englishText}",
              color = ValoTextPrimary,
              fontSize = uiState.settings.hudFontSizeSp.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "${line.originalText} (${line.latencyMs}ms)",
              color = ValoTextMuted,
              fontSize = (uiState.settings.hudFontSizeSp - 3f).coerceAtLeast(10f).sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun CalloutHistoryRow(callout: TranslatedCallout) {
  Card(
    colors = CardDefaults.cardColors(containerColor = ValoSurface),
    border = BorderStroke(1.dp, ValoBorder),
    shape = MaterialTheme.shapes.medium,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(
            color = ValoCyan.copy(alpha = 0.14f),
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              text = "${callout.detectedLangName.uppercase()} • ${callout.detectedLangCode.uppercase()}",
              style = MaterialTheme.typography.labelSmall,
              color = ValoCyan,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            )
          }
          Surface(
            color = ValoSurfaceElevated,
            shape = RoundedCornerShape(6.dp),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector =
                  when (callout.source) {
                    TranslationSource.VOICE_MIC -> Icons.Filled.GraphicEq
                    TranslationSource.SCREEN_CHAT_OCR -> Icons.Filled.ScreenshotMonitor
                    TranslationSource.MANUAL_TEST -> Icons.Filled.Translate
                  },
                contentDescription = null,
                tint = ValoTextSecondary,
                modifier = Modifier.size(12.dp),
              )
              Text(
                text = callout.source.label,
                style = MaterialTheme.typography.labelSmall,
                color = ValoTextSecondary,
              )
            }
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          if (callout.isFastPath) {
            Icon(
              imageVector = Icons.Filled.Bolt,
              contentDescription = "Fast path",
              tint = ValoEmerald,
              modifier = Modifier.size(14.dp),
            )
          }
          Text(
            text = "${callout.latencyMs}ms",
            style = MaterialTheme.typography.labelSmall,
            color = ValoEmerald,
          )
        }
      }

      Text(
        text = callout.englishText,
        style = MaterialTheme.typography.titleSmall,
        color = ValoTextPrimary,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = callout.originalText,
        style = MaterialTheme.typography.bodyMedium,
        color = ValoTextMuted,
      )
    }
  }
}

@Composable
private fun EmptyFeedCard() {
  Card(
    colors = CardDefaults.cardColors(containerColor = ValoSurface),
    border = BorderStroke(1.dp, ValoBorder),
    shape = MaterialTheme.shapes.medium,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier =
          Modifier.size(48.dp)
            .background(ValoSurfaceElevated, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.Subtitles,
          contentDescription = null,
          tint = ValoCyan,
          modifier = Modifier.size(26.dp),
        )
      }
      Spacer(Modifier.height(2.dp))
      Text(
        text = "No callouts captured yet",
        style = MaterialTheme.typography.titleMedium,
        color = ValoTextPrimary,
      )
      Text(
        text =
          "Launch the Overlay HUD or test any phrase in the Control tab to see instant auto-detected English translations here.",
        style = MaterialTheme.typography.bodyMedium,
        color = ValoTextSecondary,
      )
    }
  }
}
