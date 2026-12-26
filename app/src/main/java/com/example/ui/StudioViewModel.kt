package com.example.ui

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.bridge.DevicePerformanceMonitor
import com.example.data.ActingOption
import com.example.data.AiDirectorRepository
import com.example.data.AspectGuide
import com.example.data.CelPreset
import com.example.data.DirectorAction
import com.example.data.DirectorMessage
import com.example.data.ExportNotification
import com.example.data.PerformanceTier
import com.example.data.ShotPlanItem
import com.example.data.StudioDesk
import com.example.data.StudioSnapshot
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

private const val TAG = "StudioViewModel"
private const val PREFS_NAME = "animeforge_prefs"
private const val KEY_REMEMBER_UNLOCK = "remember_unlock"
private const val FIXED_STUDIO_PASSWORD = "123kiyotaka"

data class StudioUiState(
    val isUnlocked: Boolean = false,
    val lockError: String? = null,
    val rememberUnlock: Boolean = false,
    val engineReady: Boolean = false,
    val activeDesk: StudioDesk = StudioDesk.ANIMATE,
    val lookMode: String = "3d",
    val isFullscreen: Boolean = false,
    val isPlaying: Boolean = false,
    val isRecording: Boolean = false,
    val keepScreenOn: Boolean = false,
    val performanceTier: PerformanceTier = PerformanceTier.MEDIUM,
    val detectedRamGb: Float = 4.0f,
    val thermalWarning: Boolean = false,
    val celPreset: CelPreset = CelPreset.STANDARD,
    val aspectGuide: AspectGuide = AspectGuide.OFF,
    val showAxis180: Boolean = false,
    val breathingLayer: Boolean = true,
    val blinkLayer: Boolean = true,
    val weightShiftLayer: Boolean = false,
    val showAiDirectorSheet: Boolean = false,
    val showUpgradesSheet: Boolean = false,
    val aiBusy: Boolean = false,
    val aiStatusNotice: String? = null,
    val aiInput: String = "",
    val aiMessages: List<DirectorMessage> = listOf(
        DirectorMessage(
            id = 1L,
            isUser = false,
            text = "Try: \"Ren walks in, sits at the table, close-up on her face\" — I'll validate the JSON actions so you can preview, apply in one step, or Undo.",
            source = "AI Director"
        )
    ),
    val shotList: List<ShotPlanItem> = emptyList(),
    val shotAdvice: String? = null,
    val actingOptions: List<ActingOption> = emptyList(),
    val canUndoDirector: Boolean = false,
    val latestExport: ExportNotification? = null,
    val toastMessage: String? = null,
    val snapshot: StudioSnapshot = StudioSnapshot()
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val aiRepository = AiDirectorRepository()
    val performanceMonitor = DevicePerformanceMonitor(application)

    private val _uiState = MutableStateFlow(
        StudioUiState(
            isUnlocked = prefs.getBoolean(KEY_REMEMBER_UNLOCK, false),
            rememberUnlock = prefs.getBoolean(KEY_REMEMBER_UNLOCK, false),
            performanceTier = performanceMonitor.detectDefaultTier(),
            detectedRamGb = performanceMonitor.totalRamGb
        )
    )
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val _jsCommands = MutableSharedFlow<String>(extraBufferCapacity = 24)
    val jsCommands: SharedFlow<String> = _jsCommands.asSharedFlow()

    private var messageCounter = 2L

    init {
        performanceMonitor.startMonitoring()
        viewModelScope.launch {
            performanceMonitor.thermalWarning.collect { warn ->
                _uiState.update { it.copy(thermalWarning = warn) }
            }
        }
    }

    override fun onCleared() {
        performanceMonitor.stopMonitoring()
        super.onCleared()
    }

    fun submitPassword(password: String, remember: Boolean): Boolean {
        val clean = password.trim()
        if (clean == FIXED_STUDIO_PASSWORD) {
            prefs.edit().putBoolean(KEY_REMEMBER_UNLOCK, remember).apply()
            _uiState.update {
                it.copy(isUnlocked = true, lockError = null, rememberUnlock = remember)
            }
            sendJs("window.AFNative && window.AFNative.unlockWithPassword('$FIXED_STUDIO_PASSWORD');")
            return true
        }
        _uiState.update {
            it.copy(lockError = "Wrong studio password. Enter the fixed password to unlock.")
        }
        return false
    }

    fun lockStudio() {
        prefs.edit().putBoolean(KEY_REMEMBER_UNLOCK, false).apply()
        _uiState.update { it.copy(isUnlocked = false, rememberUnlock = false, showAiDirectorSheet = false, showUpgradesSheet = false) }
    }

    fun onWebEngineReady() {
        _uiState.update { it.copy(engineReady = true) }
        val st = _uiState.value
        if (st.isUnlocked) {
            sendJs("window.AFNative && window.AFNative.unlockWithPassword('$FIXED_STUDIO_PASSWORD');")
        }
        sendJs("window.AFNative && window.AFNative.setPerformanceTier('${st.performanceTier.id}');")
    }

    fun onDeskChangedFromWeb(deskId: String) {
        val desk = StudioDesk.entries.firstOrNull { it.id == deskId } ?: StudioDesk.ANIMATE
        _uiState.update { it.copy(activeDesk = desk) }
    }

    fun selectDesk(desk: StudioDesk) {
        _uiState.update { it.copy(activeDesk = desk) }
        sendJs("window.AFNative && window.AFNative.setDesk('${desk.id}');")
    }

    fun toggleLook() {
        val next = if (_uiState.value.lookMode == "cel") "3d" else "cel"
        _uiState.update { it.copy(lookMode = next) }
        sendJs("window.AFNative && window.AFNative.setLook('$next');")
    }

    fun toggleFullscreen() {
        val next = !_uiState.value.isFullscreen
        _uiState.update { it.copy(isFullscreen = next) }
        sendJs("window.AFNative && window.AFNative.toggleFullscreen($next);")
    }

    fun togglePlay() {
        sendJs("window.AFNative && window.AFNative.togglePlay();")
    }

    fun triggerRecord() {
        sendJs("window.AFNative && window.AFNative.triggerRecord();")
    }

    fun undo() {
        sendJs("window.AFNative && window.AFNative.undo();")
        _uiState.update { it.copy(canUndoDirector = false, toastMessage = "Undid last studio action") }
    }

    fun redo() {
        sendJs("window.AFNative && window.AFNative.redo();")
    }

    fun setPerformanceTier(tier: PerformanceTier) {
        _uiState.update { it.copy(performanceTier = tier, toastMessage = "Performance tier: ${tier.label}") }
        sendJs("window.AFNative && window.AFNative.setPerformanceTier('${tier.id}');")
    }

    fun setCelPreset(preset: CelPreset) {
        _uiState.update { it.copy(celPreset = preset, lookMode = if (preset == CelPreset.STANDARD) it.lookMode else "cel") }
        sendJs("window.AFNative && window.AFNative.setCelPreset('${preset.id}');")
    }

    fun setAspectGuide(guide: AspectGuide) {
        val axis = _uiState.value.showAxis180
        _uiState.update { it.copy(aspectGuide = guide) }
        sendJs("window.AFNative && window.AFNative.setAspectGuide('${guide.id}', $axis);")
    }

    fun toggleAxis180() {
        val next = !_uiState.value.showAxis180
        val guide = if (_uiState.value.aspectGuide == AspectGuide.OFF && next) AspectGuide.WIDE_16_9 else _uiState.value.aspectGuide
        _uiState.update { it.copy(showAxis180 = next, aspectGuide = guide) }
        sendJs("window.AFNative && window.AFNative.setAspectGuide('${guide.id}', $next);")
    }

    fun toggleActingLayer(layer: String) {
        _uiState.update { st ->
            when (layer) {
                "breathing" -> {
                    val v = !st.breathingLayer
                    sendJs("window.AFNative && window.AFNative.setActingLayer('breathing', $v);")
                    st.copy(breathingLayer = v)
                }
                "blinks" -> {
                    val v = !st.blinkLayer
                    sendJs("window.AFNative && window.AFNative.setActingLayer('blinks', $v);")
                    st.copy(blinkLayer = v)
                }
                else -> {
                    val v = !st.weightShiftLayer
                    sendJs("window.AFNative && window.AFNative.setActingLayer('weightShift', $v);")
                    st.copy(weightShiftLayer = v)
                }
            }
        }
    }

    fun runCameraMove(moveKey: String, label: String) {
        sendJs("window.AFNative && window.AFNative.runCameraMove('$moveKey');")
        _uiState.update { it.copy(toastMessage = "Camera move: $label") }
    }

    fun setKeepScreenOn(keep: Boolean) {
        _uiState.update { it.copy(keepScreenOn = keep) }
    }

    fun setPlaybackState(playing: Boolean, recording: Boolean) {
        _uiState.update { it.copy(isPlaying = playing, isRecording = recording, keepScreenOn = playing || recording) }
    }

    fun setShowAiDirectorSheet(show: Boolean) {
        _uiState.update { it.copy(showAiDirectorSheet = show) }
    }

    fun setShowUpgradesSheet(show: Boolean) {
        _uiState.update { it.copy(showUpgradesSheet = show) }
    }

    fun updateAiInput(text: String) {
        _uiState.update { it.copy(aiInput = text) }
    }

    fun updateSnapshotFromJson(raw: String?) {
        if (raw.isNullOrBlank()) return
        try {
            val cleaned = raw.trim().removeSurrounding("\"").replace("\\\"", "\"")
            val obj = JSONObject(cleaned)
            val arr = obj.optJSONArray("characters")
            val chars = buildList {
                if (arr != null) for (i in 0 until arr.length()) add(arr.optString(i))
            }
            _uiState.update {
                it.copy(
                    snapshot = StudioSnapshot(
                        desk = obj.optString("desk", it.activeDesk.id),
                        look = obj.optString("look", it.lookMode),
                        playing = obj.optBoolean("playing", it.isPlaying),
                        characters = chars,
                        duration = obj.optDouble("duration", 20.0),
                        currentTime = obj.optDouble("currentTime", 0.0)
                    )
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Snapshot parse skipped", e)
        }
    }

    fun sendDirectorPrompt(overrideText: String? = null) {
        val prompt = (overrideText ?: _uiState.value.aiInput).trim()
        if (prompt.isEmpty() || _uiState.value.aiBusy) return
        val userMsg = DirectorMessage(id = messageCounter++, isUser = true, text = prompt)
        _uiState.update {
            it.copy(aiInput = "", aiBusy = true, aiStatusNotice = null, aiMessages = it.aiMessages + userMsg)
        }
        viewModelScope.launch {
            val result = aiRepository.directScene(prompt, _uiState.value.snapshot)
            val summary = if (result.data.isEmpty()) {
                "No valid studio actions were produced."
            } else {
                "Validated ${result.data.size} action(s). Preview below and tap Apply to run as one undoable step."
            }
            val aiMsg = DirectorMessage(
                id = messageCounter++,
                isUser = false,
                text = summary,
                source = result.source,
                actions = result.data
            )
            _uiState.update {
                it.copy(
                    aiBusy = false,
                    aiStatusNotice = result.notice,
                    aiMessages = it.aiMessages + aiMsg
                )
            }
        }
    }

    fun applyDirectorActions(messageId: Long, actions: List<DirectorAction>) {
        val json = aiRepository.actionsToJson(actions)
        val escaped = json.replace("\\", "\\\\").replace("'", "\\'")
        sendJs("window.AFNative && window.AFNative.applyDirectorActions('$escaped');")
        _uiState.update { st ->
            st.copy(
                canUndoDirector = true,
                toastMessage = "Applied ${actions.size} AI action(s) as one step",
                aiMessages = st.aiMessages.map { if (it.id == messageId) it.copy(applied = true) else it }
            )
        }
    }

    fun runScriptToShotList() {
        val script = _uiState.value.aiInput.ifBlank {
            "Sunset classroom. Ren walks in, pauses at the desk, looks toward the window, and whispers a promise."
        }
        _uiState.update { it.copy(aiBusy = true, aiStatusNotice = null) }
        viewModelScope.launch {
            val result = aiRepository.scriptToShotList(script)
            _uiState.update {
                it.copy(
                    aiBusy = false,
                    shotList = result.data,
                    aiStatusNotice = "${result.source}: generated ${result.data.size} shots." + (result.notice?.let { n -> " $n" } ?: "")
                )
            }
        }
    }

    fun runShotAdvice() {
        _uiState.update { it.copy(aiBusy = true, aiStatusNotice = null) }
        viewModelScope.launch {
            val result = aiRepository.getShotAdvice(_uiState.value.snapshot)
            _uiState.update {
                it.copy(
                    aiBusy = false,
                    shotAdvice = result.data,
                    aiStatusNotice = result.notice ?: "Shot advice from ${result.source}."
                )
            }
        }
    }

    fun runActingOptions() {
        val line = _uiState.value.aiInput.ifBlank { "Wait... don't go without me!" }
        _uiState.update { it.copy(aiBusy = true, aiStatusNotice = null) }
        viewModelScope.launch {
            val result = aiRepository.getActingOptions(line)
            _uiState.update {
                it.copy(
                    aiBusy = false,
                    actingOptions = result.data,
                    aiStatusNotice = result.notice ?: "3 acting options from ${result.source}."
                )
            }
        }
    }

    fun applyActingOption(option: ActingOption) {
        val actions = listOf(
            DirectorAction(type = "pose", character = "Ren", value = option.pose),
            DirectorAction(type = "talk", character = "Ren", value = option.emotion)
        )
        val escaped = aiRepository.actionsToJson(actions).replace("\\", "\\\\").replace("'", "\\'")
        sendJs("window.AFNative && window.AFNative.applyDirectorActions('$escaped');")
        _uiState.update { it.copy(canUndoDirector = true, toastMessage = "Applied acting: ${option.style}") }
    }

    fun onFileExported(notification: ExportNotification) {
        _uiState.update {
            it.copy(
                latestExport = notification,
                toastMessage = "Saved ${notification.fileName} to ${notification.location}"
            )
        }
    }

    fun clearExportNotification() {
        _uiState.update { it.copy(latestExport = null) }
    }

    fun showToast(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    private fun sendJs(script: String) {
        _jsCommands.tryEmit(script)
    }
}
