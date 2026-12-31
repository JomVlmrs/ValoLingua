package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.service.MediaProjectionTokenHolder
import com.example.ui.ValoLinguaViewModel
import com.example.ui.screens.ControlScreen
import com.example.ui.screens.HudTuningScreen
import com.example.ui.screens.LanguagePacksScreen
import com.example.ui.screens.LiveFeedScreen
import com.example.ui.theme.ValoBorder
import com.example.ui.theme.ValoCrimson
import com.example.ui.theme.ValoCyan
import com.example.ui.theme.ValoEmerald
import com.example.ui.theme.ValoLinguaTheme
import com.example.ui.theme.ValoObsidian
import com.example.ui.theme.ValoSurface
import com.example.ui.theme.ValoTextMuted
import com.example.ui.theme.ValoTextPrimary
import com.example.ui.theme.ValoTextSecondary

private enum class MainTab(
  val titleRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
) {
  CONTROL(R.string.tab_control, Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
  LIVE_FEED(R.string.tab_live_feed, Icons.Filled.Subtitles, Icons.Outlined.Subtitles),
  LANGUAGES(R.string.tab_packs, Icons.Filled.Language, Icons.Outlined.Language),
  TUNING(R.string.tab_tuning, Icons.Filled.Tune, Icons.Outlined.Tune),
}

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      ValoLinguaTheme {
        ValoLinguaRoot()
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ValoLinguaRoot(viewModel: ValoLinguaViewModel = viewModel()) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val snackbarHostState = remember { SnackbarHostState() }

  var selectedTab by rememberSaveable { mutableStateOf(MainTab.CONTROL) }

  BackHandler(enabled = selectedTab != MainTab.CONTROL) {
    selectedTab = MainTab.CONTROL
  }

  // Refresh permission readiness whenever user returns from System Settings
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(uiState.statusToast) {
    val msg = uiState.statusToast ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg)
    viewModel.consumeToast()
  }

  val overlaySettingsLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
      viewModel.refreshPermissions()
    }

  val micPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      viewModel.refreshPermissions()
      if (granted) {
        viewModel.notifyServiceRefreshPipelines()
      }
    }

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      viewModel.refreshPermissions()
    }

  val screenCaptureLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      if (result.resultCode == Activity.RESULT_OK && result.data != null) {
        MediaProjectionTokenHolder.setToken(result.resultCode, result.data)
        viewModel.setScreenOcrEnabled(true)
      } else {
        MediaProjectionTokenHolder.clear()
      }
      viewModel.refreshPermissions()
      viewModel.notifyServiceRefreshPipelines()
    }

  val requestOverlay: () -> Unit = {
    val intent =
      Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}"),
      )
    overlaySettingsLauncher.launch(intent)
  }

  val requestMic: () -> Unit = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }

  val requestNotif: () -> Unit = {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }

  val requestScreenCapture: () -> Unit = {
    val mgr = context.getSystemService(MediaProjectionManager::class.java)
    screenCaptureLauncher.launch(mgr.createScreenCaptureIntent())
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize().background(ValoObsidian)) {
    val useRail = maxWidth >= 600.dp

    Scaffold(
      modifier = Modifier.fillMaxSize(),
      containerColor = ValoObsidian,
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      topBar = {
        TopAppBar(
          title = {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                text = "VALOLINGUA",
                style = MaterialTheme.typography.headlineSmall,
                color = ValoTextPrimary,
              )
              Surface(
                color = ValoCrimson.copy(alpha = 0.16f),
                shape = MaterialTheme.shapes.extraSmall,
              ) {
                Text(
                  text = "0-LAG HUD",
                  style = MaterialTheme.typography.labelSmall,
                  color = ValoCrimson,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                )
              }
            }
          },
          actions = {
            Row(
              modifier = Modifier.padding(end = 14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Box(
                modifier =
                  Modifier.size(8.dp)
                    .clip(CircleShape)
                    .background(if (uiState.telemetry.isHudRunning) ValoEmerald else ValoCyan)
              )
              Text(
                text = uiState.telemetry.activeLanguageLabel,
                style = MaterialTheme.typography.labelMedium,
                color = if (uiState.telemetry.isHudRunning) ValoEmerald else ValoCyan,
              )
            }
          },
          colors =
            TopAppBarDefaults.topAppBarColors(
              containerColor = ValoObsidian,
              titleContentColor = ValoTextPrimary,
            ),
        )
      },
      bottomBar = {
        if (!useRail) {
          NavigationBar(
            containerColor = ValoSurface,
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
          ) {
            MainTab.entries.forEach { tab ->
              val selected = selectedTab == tab
              NavigationBarItem(
                selected = selected,
                onClick = { selectedTab = tab },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = stringResource(tab.titleRes),
                  )
                },
                label = {
                  Text(
                    text = stringResource(tab.titleRes),
                    style = MaterialTheme.typography.labelSmall,
                  )
                },
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = ValoCrimson,
                    selectedTextColor = ValoTextPrimary,
                    indicatorColor = ValoCrimson.copy(alpha = 0.16f),
                    unselectedIconColor = ValoTextMuted,
                    unselectedTextColor = ValoTextSecondary,
                  ),
                modifier = Modifier.testTag("nav_tab_${tab.name}"),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (useRail) {
          NavigationRail(
            containerColor = ValoSurface,
            modifier = Modifier.fillMaxHeight(),
          ) {
            Spacer(Modifier.size(12.dp))
            MainTab.entries.forEach { tab ->
              val selected = selectedTab == tab
              NavigationRailItem(
                selected = selected,
                onClick = { selectedTab = tab },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = stringResource(tab.titleRes),
                  )
                },
                label = {
                  Text(
                    text = stringResource(tab.titleRes),
                    style = MaterialTheme.typography.labelSmall,
                  )
                },
                colors =
                  NavigationRailItemDefaults.colors(
                    selectedIconColor = ValoCrimson,
                    selectedTextColor = ValoTextPrimary,
                    indicatorColor = ValoCrimson.copy(alpha = 0.16f),
                    unselectedIconColor = ValoTextMuted,
                    unselectedTextColor = ValoTextSecondary,
                  ),
                modifier = Modifier.testTag("rail_tab_${tab.name}"),
              )
            }
          }
          Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(ValoBorder))
        }

        Column(modifier = Modifier.weight(1f).fillMaxSize()) {
          when (selectedTab) {
            MainTab.CONTROL ->
              ControlScreen(
                uiState = uiState,
                onToggleHud = viewModel::toggleHudService,
                onActivateEnglishClientPreset = viewModel::activateEnglishClientPreset,
                onOverlayModeSelected = viewModel::setOverlayMode,
                onScanAreaSelected = viewModel::setScanAreaMode,
                onOcrScriptSelected = viewModel::setOcrScriptMode,
                onRequestOverlayPermission = requestOverlay,
                onRequestMicPermission = requestMic,
                onRequestNotificationPermission = requestNotif,
                onRequestScreenCapturePermission = requestScreenCapture,
                onVoiceEnabledChanged = viewModel::setVoiceEnabled,
                onScreenOcrEnabledChanged = viewModel::setScreenOcrEnabled,
                onGhostTapChanged = viewModel::setGhostTap,
                onTestInputChanged = viewModel::onTestInputChanged,
                onRunTranslation = viewModel::runInstantTranslation,
                onToggleInAppMicTest = viewModel::toggleInAppVoiceTest,
              )
            MainTab.LIVE_FEED ->
              LiveFeedScreen(
                uiState = uiState,
                onClearFeed = viewModel::clearFeed,
              )
            MainTab.LANGUAGES ->
              LanguagePacksScreen(
                uiState = uiState,
                onRegionFilterSelected = viewModel::setRegionFilter,
                onDownloadPack = viewModel::downloadLanguagePack,
                onDeletePack = viewModel::deleteLanguagePack,
                onDownloadApacBundle = viewModel::downloadApacStarterBundle,
                onWifiOnlyChanged = viewModel::setWifiOnlyDownload,
              )
            MainTab.TUNING ->
              HudTuningScreen(
                uiState = uiState,
                onFpsProfileSelected = viewModel::setFpsProfile,
                onOcrScriptSelected = viewModel::setOcrScriptMode,
                onOpacityChanged = viewModel::setHudOpacity,
                onFontSizeChanged = viewModel::setHudFontSize,
                onAutoFadeChanged = viewModel::setAutoFadeSeconds,
                onRoiChanged = viewModel::setChatRoi,
              )
          }
        }
      }
    }
  }
}
