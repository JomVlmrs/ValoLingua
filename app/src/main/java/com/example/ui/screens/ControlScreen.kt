package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.HudOverlayMode
import com.example.data.OcrScriptMode
import com.example.data.ScanAreaMode
import com.example.data.TranslatedCallout
import com.example.ui.ValoUiState
import com.example.ui.theme.ValoAmber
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

private val QuickDemoPhrases =
  listOf(
    "CN" to "开始游戏",
    "BUY" to "购买阶段",
    "TL" to "Tara B rush",
    "JA" to "Bラッシュ行こう",
    "KO" to "뒤치기 조심해",
    "ES" to "Rotar B rápido",
  )

@Composable
fun ControlScreen(
  uiState: ValoUiState,
  onToggleHud: () -> Unit,
  onActivateEnglishClientPreset: () -> Unit,
  onOverlayModeSelected: (HudOverlayMode) -> Unit,
  onScanAreaSelected: (ScanAreaMode) -> Unit,
  onOcrScriptSelected: (OcrScriptMode) -> Unit,
  onRequestOverlayPermission: () -> Unit,
  onRequestMicPermission: () -> Unit,
  onRequestNotificationPermission: () -> Unit,
  onRequestScreenCapturePermission: () -> Unit,
  onVoiceEnabledChanged: (Boolean) -> Unit,
  onScreenOcrEnabledChanged: (Boolean) -> Unit,
  onGhostTapChanged: (Boolean) -> Unit,
  onTestInputChanged: (String) -> Unit,
  onRunTranslation: (String) -> Unit,
  onToggleInAppMicTest: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val telemetry = uiState.telemetry
  val permissions = uiState.permissions

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 680.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Tactical Hero Card
      item {
        HeroLaunchCard(
          uiState = uiState,
          onToggleHud = onToggleHud,
        )
      }

      // Live Telemetry Strip
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          TelemetryStatChip(
            label = "LATENCY",
            value = if (telemetry.lastLatencyMs > 0) "${telemetry.lastLatencyMs}ms" else "<15ms",
            accent = ValoCyan,
            modifier = Modifier.weight(1f),
          )
          TelemetryStatChip(
            label = "FPS GUARD",
            value = "${telemetry.skippedUnchangedFrames} skip",
            accent = ValoEmerald,
            modifier = Modifier.weight(1f),
          )
          TelemetryStatChip(
            label = if (telemetry.isDeviceOnline) "OFFLINE PACKS" else "OUTDOOR OFFLINE",
            value = "${telemetry.offlinePackCount} ready",
            accent = if (telemetry.offlinePackCount > 0) ValoEmerald else ValoAmber,
            modifier = Modifier.weight(1f),
          )
        }
      }

      // Readiness Permissions Matrix (Text-Only: no mic needed)
      item {
        SectionHeader(
          title = "TEXT TRANSLATION READINESS",
          trailing = "NO NARRATION",
        )
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            PermissionTile(
              icon = Icons.Filled.Layers,
              title = "Floating HUD",
              granted = permissions.overlayGranted,
              onClick = onRequestOverlayPermission,
              modifier = Modifier.weight(1f).testTag("perm_overlay_tile"),
            )
            PermissionTile(
              icon = Icons.Filled.ScreenshotMonitor,
              title = "Screen Capture",
              granted = permissions.screenCaptureReady,
              onClick = onRequestScreenCapturePermission,
              modifier = Modifier.weight(1f).testTag("perm_capture_tile"),
            )
          }
          PermissionTile(
            icon = Icons.Filled.Notifications,
            title = "HUD Alerts (Background Service)",
            granted = permissions.notificationsGranted,
            onClick = onRequestNotificationPermission,
            modifier = Modifier.fillMaxWidth().testTag("perm_notif_tile"),
          )
        }
      }

      // English Client Mode & 1-Tap Setup
      item {
        SectionHeader(
          title = "ENGLISH CLIENT OVERLAY MODE",
          trailing = "IN-PLACE PATCH",
        )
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
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              HudOverlayMode.entries.forEach { mode ->
                val selected = uiState.settings.overlayMode == mode
                Surface(
                  onClick = { onOverlayModeSelected(mode) },
                  modifier = Modifier.weight(1f).testTag("overlay_mode_${mode.name}"),
                  color = if (selected) ValoEmerald.copy(alpha = 0.14f) else ValoSurfaceElevated,
                  border = BorderStroke(1.dp, if (selected) ValoEmerald else ValoBorder),
                  shape = MaterialTheme.shapes.small,
                ) {
                  Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      Icon(
                        imageVector =
                          if (mode == HudOverlayMode.IN_PLACE_ENGLISH_CLIENT) Icons.Filled.Translate
                          else Icons.Filled.Subtitles,
                        contentDescription = null,
                        tint = if (selected) ValoEmerald else ValoTextSecondary,
                        modifier = Modifier.size(16.dp),
                      )
                      Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) ValoEmerald else ValoTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                      text = mode.subtitle,
                      style = MaterialTheme.typography.bodyMedium,
                      color = ValoTextMuted,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              ScanAreaMode.entries.forEach { area ->
                val selected = uiState.settings.scanAreaMode == area
                Surface(
                  onClick = { onScanAreaSelected(area) },
                  modifier = Modifier.weight(1f).testTag("scan_area_${area.name}"),
                  color = if (selected) ValoCyan.copy(alpha = 0.14f) else ValoSurfaceElevated,
                  border = BorderStroke(1.dp, if (selected) ValoCyan else ValoBorder),
                  shape = MaterialTheme.shapes.small,
                ) {
                  Text(
                    text = area.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) ValoCyan else ValoTextSecondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OcrScriptMode.entries.forEach { script ->
                val selected = uiState.settings.ocrScriptMode == script
                Surface(
                  onClick = { onOcrScriptSelected(script) },
                  modifier = Modifier.testTag("control_script_${script.name}"),
                  color = if (selected) ValoCrimson.copy(alpha = 0.16f) else ValoSurfaceElevated,
                  border = BorderStroke(1.dp, if (selected) ValoCrimson else ValoBorder),
                  shape = MaterialTheme.shapes.small,
                ) {
                  Text(
                    text = script.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) ValoTextPrimary else ValoTextSecondary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    maxLines = 1,
                  )
                }
              }
            }

            OutlinedButton(
              onClick = {
                onActivateEnglishClientPreset()
                if (!permissions.screenCaptureReady) {
                  onRequestScreenCapturePermission()
                }
              },
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("english_client_preset_btn"),
              border = BorderStroke(1.dp, ValoCyan.copy(alpha = 0.7f)),
              shape = MaterialTheme.shapes.small,
            ) {
              Icon(
                imageVector = Icons.Filled.Bolt,
                contentDescription = null,
                tint = ValoCyan,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(6.dp))
              Text(
                text = "1-TAP ENGLISH CLIENT SETUP (CN / JP / KR)",
                style = MaterialTheme.typography.labelMedium,
                color = ValoCyan,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }

      // Live Pipelines
      item {
        SectionHeader(
          title = "LIVE PIPELINES",
          trailing = uiState.settings.fpsProfile.label.uppercase(),
        )
        Spacer(Modifier.height(8.dp))
        Card(
          colors = CardDefaults.cardColors(containerColor = ValoSurface),
          border = BorderStroke(1.dp, ValoBorder),
          shape = MaterialTheme.shapes.medium,
        ) {
          Column(modifier = Modifier.padding(vertical = 4.dp)) {
            PipelineToggleRow(
              icon = Icons.Filled.ScreenshotMonitor,
              title = "Screen Text Translation (FPS-Guard)",
              subtitle = "Translates menus, shop & chat only when pixels change",
              checked = uiState.settings.screenChatOcrEnabled,
              accent = ValoEmerald,
              onCheckedChange = { enabled ->
                if (enabled && !permissions.screenCaptureReady) {
                  onRequestScreenCapturePermission()
                }
                onScreenOcrEnabledChanged(enabled)
              },
              modifier = Modifier.testTag("toggle_ocr_pipeline"),
            )
            PipelineDivider()
            PipelineToggleRow(
              icon = Icons.Filled.TouchApp,
              title = "Ghost Tap-Through HUD",
              subtitle = "Passes all aim & fire touches through overlay",
              checked = uiState.settings.ghostTapPassthrough,
              accent = ValoCrimson,
              onCheckedChange = onGhostTapChanged,
              modifier = Modifier.testTag("toggle_ghost_tap"),
            )
            PipelineDivider()
            PipelineToggleRow(
              icon = Icons.Filled.GraphicEq,
              title = "Voice Narration / Mic (Optional)",
              subtitle = "Off by default for pure text translation",
              checked = uiState.settings.voiceAutoDetectEnabled,
              accent = ValoCyan,
              onCheckedChange = { enabled ->
                if (enabled && !permissions.micGranted) {
                  onRequestMicPermission()
                }
                onVoiceEnabledChanged(enabled)
              },
              modifier = Modifier.testTag("toggle_voice_pipeline"),
            )
          }
        }
      }

      // Instant Zero-Lag Text Tester
      item {
        SectionHeader(
          title = "INSTANT TEXT TRANSLATION TESTER",
          trailing = "ON-DEVICE",
        )
        Spacer(Modifier.height(8.dp))
        InstantTesterCard(
          inputText = uiState.testInputText,
          latestResult = uiState.latestTestResult,
          showMicButton = uiState.settings.voiceAutoDetectEnabled,
          isMicTesting = uiState.isInAppMicTesting,
          onInputChanged = onTestInputChanged,
          onRunTranslation = onRunTranslation,
          onToggleMicTest = {
            if (!permissions.micGranted) {
              onRequestMicPermission()
            } else {
              onToggleInAppMicTest()
            }
          },
        )
      }

      item { Spacer(Modifier.height(12.dp)) }
    }
  }
}

@Composable
private fun HeroLaunchCard(
  uiState: ValoUiState,
  onToggleHud: () -> Unit,
) {
  val isRunning = uiState.telemetry.isHudRunning
  val previewPainter =
    if (LocalInspectionMode.current) {
      painterResource(R.drawable.img_hero_banner_1798695175270)
    } else {
      null
    }

  Card(
    shape = MaterialTheme.shapes.large,
    border =
      BorderStroke(
        width = 1.dp,
        color = if (isRunning) ValoEmerald.copy(alpha = 0.7f) else ValoCrimson.copy(alpha = 0.5f),
      ),
    colors = CardDefaults.cardColors(containerColor = ValoSurface),
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      AsyncImage(
        model = R.drawable.img_hero_banner_1798695175270,
        contentDescription = stringResource(R.string.hero_banner_desc),
        placeholder = previewPainter,
        error = previewPainter,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
      )

      // Dark tactical scrim for sharp text contrast
      Box(
        modifier =
          Modifier.matchParentSize()
            .background(
              Brush.verticalGradient(
                colors =
                  listOf(
                    ValoObsidian.copy(alpha = 0.45f),
                    ValoObsidian.copy(alpha = 0.88f),
                    ValoObsidian.copy(alpha = 0.96f),
                  )
              )
            )
      )

      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            color =
              if (isRunning) ValoEmerald.copy(alpha = 0.18f) else ValoSurfaceElevated.copy(alpha = 0.88f),
            border =
              BorderStroke(
                1.dp,
                if (isRunning) ValoEmerald else ValoBorder,
              ),
            shape = RoundedCornerShape(50),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Box(
                modifier =
                  Modifier.size(8.dp)
                    .clip(CircleShape)
                    .background(if (isRunning) ValoEmerald else ValoAmber)
              )
              Text(
                text = if (isRunning) "HUD ACTIVE" else "ENGINE STANDBY",
                style = MaterialTheme.typography.labelSmall,
                color = if (isRunning) ValoEmerald else ValoTextPrimary,
              )
            }
          }

          Surface(
            color = ValoCyan.copy(alpha = 0.15f),
            border = BorderStroke(1.dp, ValoCyan.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(50),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Bolt,
                contentDescription = null,
                tint = ValoCyan,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text = "AUTO → EN",
                style = MaterialTheme.typography.labelSmall,
                color = ValoCyan,
              )
            }
          }
        }

        Spacer(Modifier.height(22.dp))

        Text(
          text = "VALORANT MOBILE LIVE HUD",
          style = MaterialTheme.typography.headlineSmall,
          color = ValoTextPrimary,
        )
        Spacer(Modifier.height(4.dp))
        Text(
          text = uiState.telemetry.statusBanner,
          style = MaterialTheme.typography.bodyMedium,
          color = ValoTextSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )

        Spacer(Modifier.height(14.dp))

        Button(
          onClick = onToggleHud,
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("launch_hud_button"),
          shape = MaterialTheme.shapes.small,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = if (isRunning) ValoSurfaceBright else ValoCrimson,
              contentColor = ValoTextPrimary,
            ),
        ) {
          Icon(
            imageVector = if (isRunning) Icons.Filled.Stop else Icons.Filled.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text =
              if (isRunning) stringResource(R.string.stop_hud)
              else stringResource(R.string.start_hud),
            style = MaterialTheme.typography.titleMedium,
          )
        }
      }
    }
  }
}

@Composable
private fun TelemetryStatChip(
  label: String,
  value: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    color = ValoSurface,
    border = BorderStroke(1.dp, ValoBorder),
    shape = MaterialTheme.shapes.medium,
  ) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
      Text(text = label, style = MaterialTheme.typography.labelSmall, color = ValoTextMuted)
      Spacer(Modifier.height(2.dp))
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium,
        color = accent,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun PermissionTile(
  icon: ImageVector,
  title: String,
  granted: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    modifier = modifier,
    color = if (granted) ValoEmerald.copy(alpha = 0.08f) else ValoSurface,
    border =
      BorderStroke(
        1.dp,
        if (granted) ValoEmerald.copy(alpha = 0.45f) else ValoBorder,
      ),
    shape = MaterialTheme.shapes.medium,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = if (granted) Icons.Filled.CheckCircle else icon,
        contentDescription = title,
        tint = if (granted) ValoEmerald else ValoAmber,
        modifier = Modifier.size(20.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          color = ValoTextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = if (granted) "READY" else "TAP TO GRANT",
          style = MaterialTheme.typography.labelSmall,
          color = if (granted) ValoEmerald else ValoAmber,
        )
      }
    }
  }
}

@Composable
private fun PipelineToggleRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  checked: Boolean,
  accent: Color,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clickable { onCheckedChange(!checked) }
        .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      modifier =
        Modifier.size(38.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(accent.copy(alpha = 0.14f)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = accent,
        modifier = Modifier.size(20.dp),
      )
    }
    Column(modifier = Modifier.weight(1f)) {
      Text(text = title, style = MaterialTheme.typography.titleSmall, color = ValoTextPrimary)
      Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = ValoTextSecondary)
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      colors =
        SwitchDefaults.colors(
          checkedThumbColor = ValoObsidian,
          checkedTrackColor = accent,
          uncheckedThumbColor = ValoTextSecondary,
          uncheckedTrackColor = ValoSurfaceBright,
        ),
    )
  }
}

@Composable
private fun PipelineDivider() {
  Box(
    modifier =
      Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(ValoBorder)
  )
}

@Composable
private fun InstantTesterCard(
  inputText: String,
  latestResult: TranslatedCallout?,
  showMicButton: Boolean,
  isMicTesting: Boolean,
  onInputChanged: (String) -> Unit,
  onRunTranslation: (String) -> Unit,
  onToggleMicTest: () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = ValoSurface),
    border = BorderStroke(1.dp, ValoBorder),
    shape = MaterialTheme.shapes.medium,
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        QuickDemoPhrases.forEach { (badge, phrase) ->
          Surface(
            onClick = {
              onInputChanged(phrase)
              onRunTranslation(phrase)
            },
            color = ValoSurfaceElevated,
            border = BorderStroke(1.dp, ValoBorder),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.testTag("quick_phrase_$badge"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(text = badge, style = MaterialTheme.typography.labelSmall, color = ValoCyan)
              Text(text = phrase, style = MaterialTheme.typography.bodyMedium, color = ValoTextPrimary)
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        OutlinedTextField(
          value = inputText,
          onValueChange = onInputChanged,
          placeholder = {
            Text(
              text = "Paste or type foreign game text...",
              color = ValoTextMuted,
              style = MaterialTheme.typography.bodyMedium,
            )
          },
          singleLine = true,
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
          keyboardActions = KeyboardActions(onSend = { onRunTranslation(inputText) }),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = ValoCyan,
              unfocusedBorderColor = ValoBorder,
              focusedTextColor = ValoTextPrimary,
              unfocusedTextColor = ValoTextPrimary,
              cursorColor = ValoCyan,
            ),
          modifier = Modifier.weight(1f).testTag("instant_tester_input"),
        )

        if (showMicButton) {
          IconButton(
            onClick = onToggleMicTest,
            modifier =
              Modifier.background(
                  color = if (isMicTesting) ValoCrimson else ValoSurfaceElevated,
                  shape = RoundedCornerShape(10.dp),
                )
                .border(
                  1.dp,
                  if (isMicTesting) ValoCrimson else ValoBorder,
                  RoundedCornerShape(10.dp),
                )
                .testTag("tester_mic_button"),
          ) {
            Icon(
              imageVector = if (isMicTesting) Icons.Filled.MicOff else Icons.Filled.Mic,
              contentDescription = if (isMicTesting) "Stop mic test" else "Test live voice",
              tint = ValoTextPrimary,
              modifier = Modifier.size(20.dp),
            )
          }
        }

        IconButton(
          onClick = { onRunTranslation(inputText) },
          modifier =
            Modifier.background(ValoCyan, RoundedCornerShape(10.dp)).testTag("tester_send_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Send,
            contentDescription = "Translate now",
            tint = ValoObsidian,
            modifier = Modifier.size(20.dp),
          )
        }
      }

      AnimatedVisibility(visible = latestResult != null) {
        latestResult?.let { res ->
          Surface(
            color = ValoObsidian,
            border = BorderStroke(1.dp, ValoCyan.copy(alpha = 0.45f)),
            shape = MaterialTheme.shapes.small,
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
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
                  Icon(
                    imageVector = Icons.Filled.Translate,
                    contentDescription = null,
                    tint = ValoCyan,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text = "${res.detectedLangName.uppercase()} (${res.detectedLangCode.uppercase()}) → EN",
                    style = MaterialTheme.typography.labelSmall,
                    color = ValoCyan,
                  )
                }
                Text(
                  text =
                    if (res.isFastPath) "${res.latencyMs}ms • FAST-PATH"
                    else "${res.latencyMs}ms",
                  style = MaterialTheme.typography.labelSmall,
                  color = ValoEmerald,
                )
              }
              Text(
                text = res.englishText,
                style = MaterialTheme.typography.titleMedium,
                color = ValoTextPrimary,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = "Original: ${res.originalText}",
                style = MaterialTheme.typography.bodyMedium,
                color = ValoTextMuted,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun SectionHeader(title: String, trailing: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(text = title, style = MaterialTheme.typography.labelMedium, color = ValoTextSecondary)
    Text(text = trailing, style = MaterialTheme.typography.labelSmall, color = ValoCrimson)
  }
}
