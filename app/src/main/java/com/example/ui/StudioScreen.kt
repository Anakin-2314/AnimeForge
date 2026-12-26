package com.example.ui

import android.webkit.PermissionRequest
import android.webkit.WebView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ExportNotification
import com.example.data.StudioDesk
import com.example.ui.components.AiDirectorSheetContent
import com.example.ui.components.LockGateScreen
import com.example.ui.components.StudioUpgradesSheetContent
import com.example.ui.components.StudioWebView
import kotlinx.coroutines.flow.SharedFlow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(
    state: StudioUiState,
    jsCommands: SharedFlow<String>,
    onUnlock: (String, Boolean) -> Unit,
    onEngineReady: () -> Unit,
    onDeskChangedFromWeb: (String) -> Unit,
    onSelectDesk: (StudioDesk) -> Unit,
    onToggleLook: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onTriggerRecord: () -> Unit,
    onKeepScreenOn: (Boolean) -> Unit,
    onPlaybackChanged: (Boolean, Boolean) -> Unit,
    onOpenAiDirector: () -> Unit,
    onCloseAiDirector: () -> Unit,
    onOpenUpgrades: () -> Unit,
    onCloseUpgrades: () -> Unit,
    onAiInputChange: (String) -> Unit,
    onAiSend: (String?) -> Unit,
    onAiMicClick: () -> Unit,
    onAiApplyActions: (Long, List<com.example.data.DirectorAction>) -> Unit,
    onUndo: () -> Unit,
    onScriptToShots: () -> Unit,
    onShotAdvice: () -> Unit,
    onActingOptions: () -> Unit,
    onApplyActing: (com.example.data.ActingOption) -> Unit,
    onSelectPerformanceTier: (com.example.data.PerformanceTier) -> Unit,
    onSelectCelPreset: (com.example.data.CelPreset) -> Unit,
    onSelectAspectGuide: (com.example.data.AspectGuide) -> Unit,
    onToggleAxis180: () -> Unit,
    onToggleActingLayer: (String) -> Unit,
    onRunCameraMove: (String, String) -> Unit,
    onFileExported: (ExportNotification) -> Unit,
    onShareExport: (ExportNotification) -> Unit,
    onLockStudio: () -> Unit,
    onToast: (String) -> Unit,
    onClearToast: () -> Unit,
    onRequestMediaPermissions: (Array<String>, PermissionRequest) -> Unit,
    onWebViewRef: (WebView?) -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.toastMessage, state.latestExport) {
        val msg = state.toastMessage
        if (!msg.isNullOrBlank()) {
            val exp = state.latestExport
            val actionLabel = if (exp != null && msg.startsWith("Saved ")) "Share" else null
            val res = snackbarHostState.showSnackbar(message = msg, actionLabel = actionLabel)
            if (res == SnackbarResult.ActionPerformed && exp != null) {
                onShareExport(exp)
            }
            onClearToast()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Keep the offline 3D-to-2D engine mounted beneath the lock gate for fast unlock
        StudioWebView(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            jsCommands = jsCommands,
            onEngineReady = onEngineReady,
            onDeskChanged = onDeskChangedFromWeb,
            onKeepScreenOn = onKeepScreenOn,
            onPlaybackChanged = onPlaybackChanged,
            onUnlocked = {},
            onFileExported = onFileExported,
            onToast = onToast,
            onRequestMediaPermissions = onRequestMediaPermissions,
            onWebViewRef = onWebViewRef
        )

        if (!state.isUnlocked) {
            LockGateScreen(
                errorText = state.lockError,
                onUnlock = onUnlock
            )
        } else {
            // Thermal warning banner if device gets hot
            AnimatedVisibility(
                visible = state.thermalWarning && !state.isFullscreen,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = 58.dp, start = 12.dp, end = 12.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.92f),
                    shape = MaterialTheme.shapes.small
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(
                            "Thermal guard: device is warm. Consider Low (540p) tier.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            // Compact floating native studio HUD bar (auto-hidden in Max Output fullscreen)
            AnimatedVisibility(
                visible = !state.isFullscreen,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    tonalElevation = 8.dp,
                    modifier = Modifier.border(
                        1.dp,
                        MaterialTheme.colorScheme.outline,
                        RoundedCornerShape(18.dp)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StudioDesk.entries.forEach { desk ->
                            FilterChip(
                                selected = state.activeDesk == desk,
                                onClick = { onSelectDesk(desk) },
                                label = { Text(desk.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("desk_chip_${desk.id}")
                            )
                        }

                        Spacer(modifier = Modifier.width(2.dp))

                        Surface(
                            onClick = onToggleLook,
                            shape = RoundedCornerShape(99.dp),
                            color = if (state.lookMode == "cel") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(99.dp))
                                .testTag("look_toggle_pill")
                        ) {
                            Text(
                                text = if (state.lookMode == "cel") "CEL 2D" else "3D",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }

                        IconButton(
                            onClick = onOpenAiDirector,
                            modifier = Modifier.testTag("open_ai_director_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = "Open AI Director",
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }

                        IconButton(
                            onClick = onOpenUpgrades,
                            modifier = Modifier.testTag("open_studio_upgrades_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tune,
                                contentDescription = "Open studio controls",
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                        }

                        IconButton(
                            onClick = onTriggerRecord,
                            modifier = Modifier.testTag("quick_record_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FiberManualRecord,
                                contentDescription = if (state.isRecording) "Stop recording" else "Start recording",
                                tint = if (state.isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = onToggleFullscreen,
                            modifier = Modifier.testTag("toggle_fullscreen_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Fullscreen,
                                contentDescription = "Enter full-screen output"
                            )
                        }
                    }
                }
            }

            // Minimal exit-fullscreen pill when Max Output is active
            AnimatedVisibility(
                visible = state.isFullscreen,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(12.dp)
            ) {
                Surface(
                    onClick = onToggleFullscreen,
                    shape = RoundedCornerShape(99.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(99.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Filled.CloseFullscreen, contentDescription = "Exit full screen", modifier = Modifier.size(18.dp))
                        Text("Exit Max", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            if (state.showAiDirectorSheet) {
                ModalBottomSheet(
                    onDismissRequest = onCloseAiDirector,
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    AiDirectorSheetContent(
                        state = state,
                        onInputChange = onAiInputChange,
                        onSend = onAiSend,
                        onMicClick = onAiMicClick,
                        onApplyActions = onAiApplyActions,
                        onUndo = onUndo,
                        onScriptToShots = onScriptToShots,
                        onShotAdvice = onShotAdvice,
                        onActingOptions = onActingOptions,
                        onApplyActing = onApplyActing,
                        onClose = onCloseAiDirector
                    )
                }
            }

            if (state.showUpgradesSheet) {
                ModalBottomSheet(
                    onDismissRequest = onCloseUpgrades,
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    StudioUpgradesSheetContent(
                        state = state,
                        onSelectPerformanceTier = onSelectPerformanceTier,
                        onSelectCelPreset = onSelectCelPreset,
                        onSelectAspectGuide = onSelectAspectGuide,
                        onToggleAxis180 = onToggleAxis180,
                        onToggleActingLayer = onToggleActingLayer,
                        onRunCameraMove = onRunCameraMove,
                        onShareLatestExport = { state.latestExport?.let(onShareExport) },
                        onLockStudio = onLockStudio,
                        onClose = onCloseUpgrades
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 8.dp)
        )
    }
}
