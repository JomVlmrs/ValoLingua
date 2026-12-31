package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.LanguagePackInfo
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

private val RegionFilters = listOf("ALL", "APAC", "LATAM", "EMEA")

@Composable
fun LanguagePacksScreen(
  uiState: ValoUiState,
  onRegionFilterSelected: (String) -> Unit,
  onDownloadPack: (String) -> Unit,
  onDeletePack: (String) -> Unit,
  onDownloadApacBundle: () -> Unit,
  onWifiOnlyChanged: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val filteredPacks =
    uiState.languagePacks.filter { pack ->
      when (uiState.selectedPackRegionFilter) {
        "APAC" -> pack.regionTag.contains("APAC")
        "LATAM" -> pack.regionTag.contains("LATAM") || pack.regionTag.contains("BR")
        "EMEA" -> pack.regionTag.contains("EMEA") || pack.regionTag.contains("MENA")
        else -> true
      }
    }
  val readyCount = uiState.languagePacks.count { it.isDownloaded }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 680.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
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
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "OFFLINE NEURAL PACKS ($readyCount/${uiState.languagePacks.size})",
                  style = MaterialTheme.typography.titleMedium,
                  color = ValoTextPrimary,
                )
                Text(
                  text = "Pre-downloaded packs translate in ~15ms with zero internet delay.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = ValoTextSecondary,
                )
              }
            }

            Button(
              onClick = onDownloadApacBundle,
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("download_apac_bundle"),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = ValoCrimson,
                  contentColor = ValoTextPrimary,
                ),
              shape = MaterialTheme.shapes.small,
            ) {
              Icon(
                imageVector = Icons.Filled.CloudDownload,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.size(8.dp))
              Text(
                text = "PRE-WARM APAC/SEA BUNDLE (TL, ID, VI, JA, KO, ZH)",
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Wifi,
                  contentDescription = null,
                  tint = ValoCyan,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = "Download packs on Wi-Fi only",
                  style = MaterialTheme.typography.bodyMedium,
                  color = ValoTextPrimary,
                )
              }
              Switch(
                checked = uiState.settings.wifiOnlyModelDownload,
                onCheckedChange = onWifiOnlyChanged,
                colors =
                  SwitchDefaults.colors(
                    checkedThumbColor = ValoObsidian,
                    checkedTrackColor = ValoCyan,
                  ),
              )
            }
          }
        }
      }

      item {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          RegionFilters.forEach { region ->
            val selected = uiState.selectedPackRegionFilter == region
            FilterChip(
              selected = selected,
              onClick = { onRegionFilterSelected(region) },
              label = { Text(text = region, style = MaterialTheme.typography.labelSmall) },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = ValoCyan.copy(alpha = 0.2f),
                  selectedLabelColor = ValoCyan,
                  containerColor = ValoSurface,
                  labelColor = ValoTextSecondary,
                ),
              border =
                FilterChipDefaults.filterChipBorder(
                  enabled = true,
                  selected = selected,
                  borderColor = ValoBorder,
                  selectedBorderColor = ValoCyan,
                ),
            )
          }
        }
      }

      items(filteredPacks, key = { it.mlKitCode }) { pack ->
        LanguagePackRow(
          pack = pack,
          onDownload = { onDownloadPack(pack.mlKitCode) },
          onDelete = { onDeletePack(pack.mlKitCode) },
        )
      }
    }
  }
}

@Composable
private fun LanguagePackRow(
  pack: LanguagePackInfo,
  onDownload: () -> Unit,
  onDelete: () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = ValoSurface),
    border =
      BorderStroke(
        1.dp,
        if (pack.isDownloaded) ValoEmerald.copy(alpha = 0.45f) else ValoBorder,
      ),
    shape = MaterialTheme.shapes.medium,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        color = ValoSurfaceElevated,
        shape = RoundedCornerShape(8.dp),
      ) {
        Text(
          text = pack.mlKitCode.uppercase(),
          style = MaterialTheme.typography.labelMedium,
          color = if (pack.isDownloaded) ValoEmerald else ValoCyan,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        )
      }

      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = pack.displayName,
            style = MaterialTheme.typography.titleSmall,
            color = ValoTextPrimary,
          )
          Text(
            text = pack.regionTag,
            style = MaterialTheme.typography.labelSmall,
            color = ValoTextMuted,
          )
        }
        Text(
          text = "Sample: \"${pack.sampleCallout}\"",
          style = MaterialTheme.typography.bodyMedium,
          color = ValoTextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        pack.errorMessage?.let { err ->
          Text(text = err, style = MaterialTheme.typography.labelSmall, color = ValoCrimson)
        }
      }

      when {
        pack.isDownloading -> {
          Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
              modifier = Modifier.size(22.dp),
              color = ValoCyan,
              strokeWidth = 2.5.dp,
            )
          }
        }
        pack.isDownloaded -> {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Filled.CheckCircle,
              contentDescription = "Downloaded",
              tint = ValoEmerald,
              modifier = Modifier.size(20.dp),
            )
            IconButton(
              onClick = onDelete,
              modifier = Modifier.testTag("delete_pack_${pack.mlKitCode}"),
            ) {
              Icon(
                imageVector = Icons.Filled.DeleteOutline,
                contentDescription = "Remove ${pack.displayName} pack",
                tint = ValoTextMuted,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
        else -> {
          IconButton(
            onClick = onDownload,
            modifier = Modifier.testTag("download_pack_${pack.mlKitCode}"),
          ) {
            Icon(
              imageVector = Icons.Filled.Download,
              contentDescription = "Download ${pack.displayName} pack",
              tint = ValoCyan,
              modifier = Modifier.size(22.dp),
            )
          }
        }
      }
    }
  }
}
