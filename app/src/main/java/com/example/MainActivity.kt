package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.AppTab
import com.example.ui.TunerViewModel
import com.example.ui.components.SettingsBottomSheet
import com.example.ui.screens.ToneGeneratorScreen
import com.example.ui.screens.TunerScreen
import com.example.ui.screens.VocalGraphScreen
import com.example.ui.theme.AkortStudyoTheme
import com.example.ui.theme.AkortTheme
import com.example.ui.theme.JetBrainsMonoFontFamily

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            AkortStudyoTheme {
                AkortStudyoApp(activity = this)
            }
        }
    }
}

private data class NavDestination(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val Destinations = listOf(
    NavDestination(
        tab = AppTab.TUNER,
        labelRes = R.string.nav_tuner,
        selectedIcon = Icons.Rounded.Tune,
        unselectedIcon = Icons.Outlined.Tune,
        testTag = "nav_tab_tuner",
    ),
    NavDestination(
        tab = AppTab.VOCAL_GRAPH,
        labelRes = R.string.nav_vocal_graph,
        selectedIcon = Icons.Rounded.GraphicEq,
        unselectedIcon = Icons.Outlined.GraphicEq,
        testTag = "nav_tab_vocal_graph",
    ),
    NavDestination(
        tab = AppTab.TONE,
        labelRes = R.string.nav_tone_generator,
        selectedIcon = Icons.Rounded.MusicNote,
        unselectedIcon = Icons.Outlined.MusicNote,
        testTag = "nav_tab_tone",
    ),
)

@Composable
private fun AkortStudyoApp(
    activity: ComponentActivity,
    viewModel: TunerViewModel = viewModel(),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val studio = AkortTheme.studio

    var hasRequestedOnce by remember { mutableStateOf(false) }
    var permanentlyDenied by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasRequestedOnce = true
        if (!granted) {
            val shouldShowRationale = ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.RECORD_AUDIO,
            )
            permanentlyDenied = !shouldShowRationale
        } else {
            permanentlyDenied = false
        }
        viewModel.onPermissionResult(granted)
    }

    // Check current permission on launch and prompt cleanly once
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.onPermissionResult(granted)
        if (!granted && !hasRequestedOnce) {
            hasRequestedOnce = true
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Re-check permission & start/stop audio capture with Activity lifecycle
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) permanentlyDenied = false
                    viewModel.onPermissionResult(granted)
                    viewModel.onAppStart()
                }
                Lifecycle.Event.ON_STOP -> viewModel.onAppStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Return to primary Tuner tab on back press from secondary tabs
    BackHandler(enabled = uiState.currentTab != AppTab.TUNER) {
        viewModel.selectTab(AppTab.TUNER)
    }

    val openAppSettings = {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        )
        context.startActivity(intent)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(studio.surfaceDeep),
    ) {
        val useNavRail = maxWidth >= 600.dp

        if (useNavRail) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                NavigationRail(
                    containerColor = studio.surfaceCard,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxHeight(),
                ) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Destinations.forEach { dest ->
                        val selected = uiState.currentTab == dest.tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { viewModel.selectTab(dest.tab) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = stringResource(dest.labelRes),
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(dest.labelRes),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = studio.inTune,
                                selectedTextColor = studio.inTune,
                                indicatorColor = studio.inTuneDim,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            modifier = Modifier.testTag(dest.testTag),
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    StudioTopHeader(
                        a4Hz = uiState.preferences.a4Hz,
                        isListening = uiState.isListening && uiState.currentTab != AppTab.TONE,
                        onOpenSettings = viewModel::openSettings,
                    )
                    TabContentHost(
                        uiState = uiState,
                        showSettingsFallback = permanentlyDenied,
                        onRequestPermission = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        onOpenSettings = openAppSettings,
                        viewModel = viewModel,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            Scaffold(
                containerColor = studio.surfaceDeep,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    StudioTopHeader(
                        a4Hz = uiState.preferences.a4Hz,
                        isListening = uiState.isListening && uiState.currentTab != AppTab.TONE,
                        onOpenSettings = viewModel::openSettings,
                        modifier = Modifier.statusBarsPadding(),
                    )
                },
                bottomBar = {
                    NavigationBar(
                        containerColor = studio.surfaceCard,
                        tonalElevation = 0.dp,
                        windowInsets = WindowInsets.navigationBars,
                        modifier = Modifier.border(
                            width = 0.8.dp,
                            color = studio.borderSubtle,
                        ),
                    ) {
                        Destinations.forEach { dest ->
                            val selected = uiState.currentTab == dest.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = studio.inTune,
                                    selectedTextColor = studio.inTune,
                                    indicatorColor = studio.inTuneDim,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                },
            ) { innerPadding ->
                TabContentHost(
                    uiState = uiState,
                    showSettingsFallback = permanentlyDenied,
                    onRequestPermission = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    onOpenSettings = openAppSettings,
                    viewModel = viewModel,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }
        }

        if (uiState.showSettings) {
            SettingsBottomSheet(
                preferences = uiState.preferences,
                onDismiss = viewModel::closeSettings,
                onA4Changed = viewModel::updateA4Hz,
                onToleranceChanged = viewModel::updateToleranceCents,
                onSensitivityChanged = viewModel::updateSensitivity,
                onSmoothingChanged = viewModel::updateSmoothing,
                onToggleVocalSnap = viewModel::toggleVocalSnap,
                onVocalSnapStrengthChanged = viewModel::updateVocalSnapStrength,
                onResetDefaults = viewModel::resetSettings,
            )
        }
    }
}

@Composable
private fun StudioTopHeader(
    a4Hz: Int,
    isListening: Boolean,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val studio = AkortTheme.studio
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(if (isListening) studio.inTune else studio.textMuted, CircleShape),
            )
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = studio.surfaceCard,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, studio.borderStrong, RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenSettings)
                    .testTag("a4_badge_button"),
            ) {
                Text(
                    text = stringResource(R.string.a4_badge_format, a4Hz),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = studio.inTune,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                )
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("settings_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = stringResource(R.string.action_settings),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TabContentHost(
    uiState: com.example.ui.TunerUiState,
    showSettingsFallback: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: TunerViewModel,
    modifier: Modifier = Modifier,
) {
    Crossfade(
        targetState = uiState.currentTab,
        animationSpec = tween(220),
        modifier = modifier,
        label = "tab_crossfade",
    ) { tab ->
        when (tab) {
            AppTab.TUNER -> TunerScreen(
                uiState = uiState,
                showSettingsFallback = showSettingsFallback,
                onRequestPermission = onRequestPermission,
                onOpenSettings = onOpenSettings,
                onSelectInstrument = viewModel::selectInstrument,
                onToggleLockString = viewModel::toggleLockString,
                onPlayStringTone = viewModel::playStringReferenceTone,
                onStopTone = viewModel::stopTone,
                onToggleMicMute = viewModel::toggleMicMute,
                onToggleVocalSnap = viewModel::toggleVocalSnap,
            )
            AppTab.VOCAL_GRAPH -> VocalGraphScreen(
                uiState = uiState,
                showSettingsFallback = showSettingsFallback,
                onRequestPermission = onRequestPermission,
                onOpenSettings = onOpenSettings,
                onTogglePause = viewModel::toggleGraphPause,
                onClearHistory = viewModel::clearGraphHistory,
                onSelectWindowSeconds = viewModel::setGraphWindowSeconds,
                onSelectInspectTime = viewModel::selectInspectTime,
                onClearInspection = viewModel::clearInspection,
                onToggleVocalSnap = viewModel::toggleVocalSnap,
                onToggleSustainHold = viewModel::toggleVocalSustainHold,
                onSelectSustainHoldSeconds = viewModel::setVocalSustainHoldSeconds,
                onTogglePerdeLabels = viewModel::toggleGraphPerdeLabels,
            )
            AppTab.TONE -> ToneGeneratorScreen(
                uiState = uiState,
                onSelectOctave = viewModel::setToneOctave,
                onSetContinuous = viewModel::setToneContinuous,
                onVolumeChanged = viewModel::setToneVolume,
                onPlayNote = { midi -> viewModel.playOrToggleNoteTone(midi) },
                onPlayStringTone = viewModel::playStringReferenceTone,
                onStopTone = viewModel::stopTone,
            )
        }
    }
}
