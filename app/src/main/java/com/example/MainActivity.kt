package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.WindowManager
import android.webkit.PermissionRequest
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.bridge.FileExportHelper
import com.example.ui.StudioScreen
import com.example.ui.StudioViewModel
import com.example.ui.theme.AnimeForgeTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: StudioViewModel by viewModels()
    private var studioWebView: WebView? = null
    private var pendingWebPermission: PermissionRequest? = null

    private val webPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val req = pendingWebPermission ?: return@registerForActivityResult
        pendingWebPermission = null
        val allGranted = results.values.all { it }
        if (allGranted) {
            req.grant(req.resources)
        } else {
            req.deny()
            viewModel.showToast("Microphone or camera permission denied.")
        }
    }

    private val speechLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        val spoken = matches?.firstOrNull()?.trim()
        if (!spoken.isNullOrEmpty()) {
            viewModel.updateAiInput(spoken)
            viewModel.sendDirectorPrompt(spoken)
        }
    }

    private val micPermissionForAiLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchVoiceRecognizer()
        } else {
            viewModel.showToast("Microphone permission is needed for voice commands.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or ViewModel calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        // Keep screen awake whenever playing back or recording
        lifecycleScope.launch {
            viewModel.uiState.collect { state ->
                if (state.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }

        // Back button closes sheets, exits fullscreen, navigates desks before exiting app
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val st = viewModel.uiState.value
                when {
                    st.showAiDirectorSheet -> viewModel.setShowAiDirectorSheet(false)
                    st.showUpgradesSheet -> viewModel.setShowUpgradesSheet(false)
                    st.isFullscreen -> viewModel.toggleFullscreen()
                    else -> {
                        val wv = studioWebView
                        if (wv != null && st.isUnlocked) {
                            wv.evaluateJavascript("window.AFNative ? window.AFNative.navigateBack() : false") { res ->
                                if (res != "true") {
                                    isEnabled = false
                                    onBackPressedDispatcher.onBackPressed()
                                    isEnabled = true
                                }
                            }
                        } else {
                            isEnabled = false
                            onBackPressedDispatcher.onBackPressed()
                        }
                    }
                }
            }
        })

        handleExternalFileIntent(intent)

        setContent {
            AnimeForgeTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                StudioScreen(
                    state = state,
                    jsCommands = viewModel.jsCommands,
                    onUnlock = { pw, remember -> viewModel.submitPassword(pw, remember) },
                    onEngineReady = { viewModel.onWebEngineReady() },
                    onDeskChangedFromWeb = { viewModel.onDeskChangedFromWeb(it) },
                    onSelectDesk = { viewModel.selectDesk(it) },
                    onToggleLook = { viewModel.toggleLook() },
                    onToggleFullscreen = { viewModel.toggleFullscreen() },
                    onTriggerRecord = { viewModel.triggerRecord() },
                    onKeepScreenOn = { viewModel.setKeepScreenOn(it) },
                    onPlaybackChanged = { playing, recording -> viewModel.setPlaybackState(playing, recording) },
                    onOpenAiDirector = {
                        studioWebView?.evaluateJavascript("window.AFNative && window.AFNative.getStudioState()") { raw ->
                            viewModel.updateSnapshotFromJson(raw)
                        }
                        viewModel.setShowAiDirectorSheet(true)
                    },
                    onCloseAiDirector = { viewModel.setShowAiDirectorSheet(false) },
                    onOpenUpgrades = { viewModel.setShowUpgradesSheet(true) },
                    onCloseUpgrades = { viewModel.setShowUpgradesSheet(false) },
                    onAiInputChange = { viewModel.updateAiInput(it) },
                    onAiSend = { viewModel.sendDirectorPrompt(it) },
                    onAiMicClick = { requestVoiceCommand() },
                    onAiApplyActions = { id, actions -> viewModel.applyDirectorActions(id, actions) },
                    onUndo = { viewModel.undo() },
                    onScriptToShots = { viewModel.runScriptToShotList() },
                    onShotAdvice = { viewModel.runShotAdvice() },
                    onActingOptions = { viewModel.runActingOptions() },
                    onApplyActing = { viewModel.applyActingOption(it) },
                    onSelectPerformanceTier = { viewModel.setPerformanceTier(it) },
                    onSelectCelPreset = { viewModel.setCelPreset(it) },
                    onSelectAspectGuide = { viewModel.setAspectGuide(it) },
                    onToggleAxis180 = { viewModel.toggleAxis180() },
                    onToggleActingLayer = { viewModel.toggleActingLayer(it) },
                    onRunCameraMove = { key, label -> viewModel.runCameraMove(key, label) },
                    onFileExported = { viewModel.onFileExported(it) },
                    onShareExport = { FileExportHelper.launchShareSheet(this, it) },
                    onLockStudio = { viewModel.lockStudio() },
                    onToast = { viewModel.showToast(it) },
                    onClearToast = { viewModel.clearToast() },
                    onRequestMediaPermissions = { perms, req ->
                        pendingWebPermission = req
                        webPermissionLauncher.launch(perms)
                    },
                    onWebViewRef = { studioWebView = it }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleExternalFileIntent(intent)
    }

    private fun handleExternalFileIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (intent.action == Intent.ACTION_VIEW) {
            viewModel.showToast("External file received (${uri.lastPathSegment ?: "project"}). Use Cast/Project import to load it.")
        }
    }

    private fun requestVoiceCommand() {
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            launchVoiceRecognizer()
        } else {
            micPermissionForAiLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun launchVoiceRecognizer() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your AnimeForge director cue")
            }
            speechLauncher.launch(intent)
        } catch (_: Exception) {
            viewModel.showToast("Voice recognizer not available on this device.")
        }
    }
}
