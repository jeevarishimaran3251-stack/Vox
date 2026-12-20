package com.example.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.audio.AudioEngineController
import com.example.audio.SavedVoiceClip
import com.example.audio.VoiceDspEngine
import com.example.audio.VoiceLibraryRepository
import com.example.audio.VoicePreset
import com.example.audio.VoicePresets
import com.example.audio.VoiceSettings
import com.example.audio.WavCodec
import com.example.firebase.CloudClipMeta
import com.example.firebase.CloudVoicePreset
import com.example.firebase.VoxShiftCloudRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class StudioDestination {
    STUDIO,
    TUNE,
    LIBRARY,
}

enum class MonitorMode {
    ORIGINAL,
    TRANSFORMED,
}

data class VoxShiftUiState(
    val selectedTab: StudioDestination = StudioDestination.STUDIO,
    val selectedPresetId: String? = VoicePresets.NaturalWoman.id,
    val settings: VoiceSettings = VoicePresets.NaturalWoman.settings,
    val settingsDirty: Boolean = false,
    val hasAudioClip: Boolean = false,
    val activeClipTitle: String = "New Recording",
    val activeDurationMs: Long = 0L,
    val monitorMode: MonitorMode = MonitorMode.TRANSFORMED,
    val originalWaveform: List<Float> = emptyList(),
    val transformedWaveform: List<Float> = emptyList(),
    val originalPitchHz: Float? = null,
    val shiftedPitchHz: Float? = null,
    val isRecording: Boolean = false,
    val recordingDurationMs: Long = 0L,
    val isProcessing: Boolean = false,
    val processingProgress: Float = 0f,
    val processingLabel: String = "",
    val isPlaying: Boolean = false,
    val playbackProgress: Float = 0f,
    val isLiveMonitoring: Boolean = false,
    val audioLevel: Float = 0f,
    val savedClips: List<SavedVoiceClip> = emptyList(),
    val cloudPresets: List<CloudVoicePreset> = emptyList(),
    val cloudClipMeta: List<CloudClipMeta> = emptyList(),
    val cloudSyncError: String? = null,
    val isCloudSaving: Boolean = false,
    val playingLibraryClipId: String? = null,
    val libraryPlaybackProgress: Float = 0f,
    val snackbarMessage: String? = null,
) {
    val allPresets: List<VoicePreset>
        get() = cloudPresets.map { it.toVoicePreset() } + VoicePresets.All

    val syncedClipIds: Set<String>
        get() = cloudClipMeta.map { it.localClipId }.toSet()

    val activePresetName: String
        get() = allPresets.firstOrNull { it.id == selectedPresetId }?.name ?: "Custom"

    val activeWaveform: List<Float>
        get() = when (monitorMode) {
            MonitorMode.ORIGINAL -> originalWaveform
            MonitorMode.TRANSFORMED -> transformedWaveform.ifEmpty { originalWaveform }
        }
}

class VoxShiftViewModel(
    private val appContext: Context,
    private val repository: VoiceLibraryRepository,
    private val cloudRepository: VoxShiftCloudRepository,
    private val currentUserId: String,
) : ViewModel() {
    private val audioEngine = AudioEngineController(viewModelScope)

    private val _uiState = MutableStateFlow(VoxShiftUiState())
    val uiState: StateFlow<VoxShiftUiState> = _uiState.asStateFlow()

    private var originalSamples: FloatArray = FloatArray(0)
    private var transformedSamples: FloatArray = FloatArray(0)
    private var processJob: Job? = null
    private var pendingExportSamples: FloatArray? = null

    init {
        audioEngine.updateLiveSettings(VoicePresets.NaturalWoman.settings)
        refreshLibrary()
        observeCloudData()
    }

    private fun observeCloudData() {
        viewModelScope.launch {
            cloudRepository.observeCustomPresets(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Error observing custom presets", rootError)
                    _uiState.update {
                        it.copy(cloudSyncError = rootError.message ?: "Unable to sync presets.")
                    }
                }
                .collect { presets ->
                    _uiState.update { it.copy(cloudPresets = presets, cloudSyncError = null) }
                }
        }

        viewModelScope.launch {
            cloudRepository.observeClipMetadata(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Error observing clip metadata", rootError)
                    _uiState.update {
                        it.copy(cloudSyncError = rootError.message ?: "Unable to sync clip history.")
                    }
                }
                .collect { metas ->
                    _uiState.update { it.copy(cloudClipMeta = metas) }
                }
        }
    }

    fun selectTab(tab: StudioDestination) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun showMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun refreshLibrary() {
        viewModelScope.launch {
            val clips = repository.loadClips()
            _uiState.update { it.copy(savedClips = clips) }
        }
    }

    fun selectPreset(preset: VoicePreset, autoReprocess: Boolean = true) {
        audioEngine.updateLiveSettings(preset.settings)
        _uiState.update {
            it.copy(
                selectedPresetId = preset.id,
                settings = preset.settings,
                settingsDirty = false,
            )
        }
        if (autoReprocess && originalSamples.isNotEmpty()) {
            transformActiveAudio(preset.settings, switchToTransformed = true)
        }
    }

    fun applyCloudClipRecipe(meta: CloudClipMeta) {
        val settings = meta.toVoiceSettings()
        audioEngine.updateLiveSettings(settings)
        _uiState.update {
            it.copy(
                selectedTab = StudioDestination.TUNE,
                selectedPresetId = null,
                settings = settings,
                settingsDirty = originalSamples.isNotEmpty(),
                snackbarMessage = "Loaded voice recipe from \"${meta.title}\".",
            )
        }
    }

    fun saveCustomPresetToCloud(name: String) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            showMessage("Enter a preset name first.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isCloudSaving = true) }
            val result = cloudRepository.saveCustomPreset(cleanName, _uiState.value.settings)
            _uiState.update { it.copy(isCloudSaving = false) }
            result.onSuccess { docId ->
                _uiState.update {
                    it.copy(
                        selectedPresetId = "cloud_$docId",
                        settingsDirty = false,
                        snackbarMessage = "Saved \"$cleanName\" to your cloud presets.",
                    )
                }
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "Failed to save cloud preset.")
            }
        }
    }

    fun deleteCustomPreset(presetId: String) {
        val rawId = presetId.removePrefix("cloud_")
        viewModelScope.launch {
            val result = cloudRepository.deleteCustomPreset(rawId)
            result.onSuccess {
                _uiState.update {
                    val nextId = if (it.selectedPresetId == presetId) VoicePresets.NaturalWoman.id else it.selectedPresetId
                    it.copy(
                        selectedPresetId = nextId,
                        snackbarMessage = "Removed custom preset from cloud.",
                    )
                }
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "Could not delete cloud preset.")
            }
        }
    }

    fun updateSettings(transform: (VoiceSettings) -> VoiceSettings) {
        val next = transform(_uiState.value.settings)
        audioEngine.updateLiveSettings(next)
        val matched = _uiState.value.allPresets.firstOrNull { it.settings == next }?.id
        _uiState.update {
            it.copy(
                settings = next,
                selectedPresetId = matched,
                settingsDirty = originalSamples.isNotEmpty(),
            )
        }
    }

    fun resetToDefaultPreset() {
        selectPreset(VoicePresets.NaturalWoman, autoReprocess = originalSamples.isNotEmpty())
    }

    fun applyCurrentSettingsToClip() {
        if (originalSamples.isEmpty()) {
            showMessage("Record or import a voice clip first.")
            return
        }
        transformActiveAudio(_uiState.value.settings, switchToTransformed = true)
    }

    fun setMonitorMode(mode: MonitorMode) {
        if (_uiState.value.monitorMode == mode) return
        val wasPlaying = _uiState.value.isPlaying
        val progress = _uiState.value.playbackProgress
        stopAllPlayback()
        _uiState.update { it.copy(monitorMode = mode) }
        if (wasPlaying) {
            startStudioPlayback(startProgress = progress)
        }
    }

    fun toggleRecording() {
        if (_uiState.value.isRecording) {
            audioEngine.stopRecording()
            return
        }
        if (_uiState.value.isLiveMonitoring) {
            audioEngine.stopLiveMonitor()
            _uiState.update { it.copy(isLiveMonitoring = false) }
        }
        stopAllPlayback()
        _uiState.update {
            it.copy(
                isRecording = true,
                recordingDurationMs = 0L,
                audioLevel = 0f,
                playingLibraryClipId = null,
            )
        }
        audioEngine.startRecording(
            onLevel = { level -> _uiState.update { it.copy(audioLevel = level) } },
            onDurationMs = { ms -> _uiState.update { it.copy(recordingDurationMs = ms) } },
            onFinished = { recorded ->
                viewModelScope.launch {
                    if (recorded.size < VoiceDspEngine.SAMPLE_RATE / 5) {
                        _uiState.update {
                            it.copy(
                                isRecording = false,
                                recordingDurationMs = 0L,
                                audioLevel = 0f,
                                snackbarMessage = "Recording too short. Hold and speak for at least 1 second.",
                            )
                        }
                        return@launch
                    }
                    originalSamples = recorded
                    val origWf = withContext(Dispatchers.Default) {
                        VoiceDspEngine.extractWaveform(recorded, bars = 68)
                    }
                    val origHz = withContext(Dispatchers.Default) {
                        VoiceDspEngine.estimateMedianPitchHz(recorded)
                    }
                    val count = _uiState.value.savedClips.size + 1
                    _uiState.update {
                        it.copy(
                            isRecording = false,
                            recordingDurationMs = 0L,
                            hasAudioClip = true,
                            activeClipTitle = "Voice Take #$count",
                            activeDurationMs = (recorded.size.toLong() * 1000L) / VoiceDspEngine.SAMPLE_RATE,
                            originalWaveform = origWf,
                            originalPitchHz = origHz,
                            playbackProgress = 0f,
                            audioLevel = 0f,
                        )
                    }
                    transformActiveAudio(_uiState.value.settings, switchToTransformed = true)
                }
            },
            onError = { err ->
                _uiState.update {
                    it.copy(
                        isRecording = false,
                        recordingDurationMs = 0L,
                        audioLevel = 0f,
                        snackbarMessage = err,
                    )
                }
            },
        )
    }

    fun importAudioUri(uri: Uri, displayName: String?) {
        stopAllPlayback()
        if (_uiState.value.isLiveMonitoring) {
            audioEngine.stopLiveMonitor()
            _uiState.update { it.copy(isLiveMonitoring = false) }
        }
        processJob?.cancel()
        processJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProcessing = true,
                    processingProgress = 0.08f,
                    processingLabel = "Decoding audio…",
                )
            }
            val result = withContext(Dispatchers.IO) {
                runCatching { WavCodec.decodeUriToMonoPcm(appContext, uri) }
            }
            result.onSuccess { pcm ->
                if (pcm.isEmpty()) {
                    _uiState.update {
                        it.copy(isProcessing = false, snackbarMessage = "Selected audio file is empty.")
                    }
                    return@launch
                }
                originalSamples = pcm
                val origWf = withContext(Dispatchers.Default) {
                    VoiceDspEngine.extractWaveform(pcm, bars = 68)
                }
                val origHz = withContext(Dispatchers.Default) {
                    VoiceDspEngine.estimateMedianPitchHz(pcm)
                }
                val title = displayName
                    ?.substringBeforeLast('.')
                    ?.take(32)
                    ?.ifBlank { "Imported Voice" }
                    ?: "Imported Voice"
                _uiState.update {
                    it.copy(
                        selectedTab = StudioDestination.STUDIO,
                        hasAudioClip = true,
                        activeClipTitle = title,
                        activeDurationMs = (pcm.size.toLong() * 1000L) / VoiceDspEngine.SAMPLE_RATE,
                        originalWaveform = origWf,
                        originalPitchHz = origHz,
                        playbackProgress = 0f,
                    )
                }
                transformActiveAudio(_uiState.value.settings, switchToTransformed = true)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        processingProgress = 0f,
                        snackbarMessage = err.message ?: "Unable to decode audio file.",
                    )
                }
            }
        }
    }

    private fun transformActiveAudio(settings: VoiceSettings, switchToTransformed: Boolean) {
        if (originalSamples.isEmpty()) return
        stopAllPlayback()
        processJob?.cancel()
        val source = originalSamples.copyOf()
        processJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProcessing = true,
                    processingProgress = 0.05f,
                    processingLabel = "Sculpting pitch & formant…",
                )
            }
            val processed = withContext(Dispatchers.Default) {
                VoiceDspEngine.process(
                    input = source,
                    settings = settings,
                    onProgress = { p ->
                        _uiState.update { st -> st.copy(processingProgress = p) }
                    },
                )
            }
            val shiftedWf = withContext(Dispatchers.Default) {
                VoiceDspEngine.extractWaveform(processed, bars = 68)
            }
            val shiftedHz = withContext(Dispatchers.Default) {
                VoiceDspEngine.estimateMedianPitchHz(processed)
            }
            transformedSamples = processed
            _uiState.update {
                it.copy(
                    isProcessing = false,
                    processingProgress = 1f,
                    processingLabel = "",
                    settingsDirty = false,
                    transformedWaveform = shiftedWf,
                    shiftedPitchHz = shiftedHz,
                    monitorMode = if (switchToTransformed) MonitorMode.TRANSFORMED else it.monitorMode,
                    playbackProgress = 0f,
                )
            }
        }
    }

    fun toggleStudioPlayback() {
        if (_uiState.value.isPlaying) {
            audioEngine.stopPlayback()
            _uiState.update { it.copy(isPlaying = false, audioLevel = 0f) }
            return
        }
        startStudioPlayback(startProgress = _uiState.value.playbackProgress)
    }

    fun seekStudioPlayback(progress: Float) {
        val clamped = progress.coerceIn(0f, 1f)
        val wasPlaying = _uiState.value.isPlaying
        _uiState.update { it.copy(playbackProgress = clamped) }
        if (wasPlaying) {
            startStudioPlayback(startProgress = clamped)
        }
    }

    private fun startStudioPlayback(startProgress: Float) {
        if (_uiState.value.isLiveMonitoring) {
            audioEngine.stopLiveMonitor()
            _uiState.update { it.copy(isLiveMonitoring = false) }
        }
        val samples = when (_uiState.value.monitorMode) {
            MonitorMode.ORIGINAL -> originalSamples
            MonitorMode.TRANSFORMED -> if (transformedSamples.isNotEmpty()) transformedSamples else originalSamples
        }
        if (samples.isEmpty()) return
        _uiState.update {
            it.copy(
                isPlaying = true,
                playingLibraryClipId = null,
                libraryPlaybackProgress = 0f,
            )
        }
        audioEngine.startPlayback(
            samples = samples,
            startProgress = startProgress,
            onProgress = { p -> _uiState.update { it.copy(playbackProgress = p) } },
            onLevel = { lvl -> _uiState.update { it.copy(audioLevel = lvl) } },
            onComplete = { _uiState.update { it.copy(isPlaying = false, audioLevel = 0f) } },
        )
    }

    fun toggleLiveMonitor() {
        if (_uiState.value.isLiveMonitoring) {
            audioEngine.stopLiveMonitor()
            _uiState.update { it.copy(isLiveMonitoring = false, audioLevel = 0f) }
            return
        }
        stopAllPlayback()
        audioEngine.updateLiveSettings(_uiState.value.settings)
        _uiState.update { it.copy(isLiveMonitoring = true, audioLevel = 0f) }
        audioEngine.startLiveMonitor(
            onLevel = { lvl -> _uiState.update { it.copy(audioLevel = lvl) } },
            onError = { msg -> showMessage(msg) },
            onStopped = { _uiState.update { it.copy(isLiveMonitoring = false, audioLevel = 0f) } },
        )
    }

    fun saveActiveClip(customTitle: String? = null) {
        if (transformedSamples.isEmpty() || originalSamples.isEmpty()) {
            showMessage("Transform a voice clip before saving.")
            return
        }
        viewModelScope.launch {
            val state = _uiState.value
            val title = customTitle?.trim()?.ifBlank { state.activeClipTitle } ?: state.activeClipTitle
            val saved = repository.saveClip(
                title = title,
                presetId = state.selectedPresetId,
                presetName = state.activePresetName,
                settings = state.settings,
                originalSamples = originalSamples,
                transformedSamples = transformedSamples,
                originalPitchHz = state.originalPitchHz,
                shiftedPitchHz = state.shiftedPitchHz,
            )
            val syncResult = cloudRepository.syncClipMetadata(saved)
            val clips = repository.loadClips()
            val msg = if (syncResult.isSuccess) {
                "Saved \"$title\" & synced recipe to cloud."
            } else {
                "Saved \"$title\" locally (cloud sync pending)."
            }
            _uiState.update {
                it.copy(
                    savedClips = clips,
                    activeClipTitle = title,
                    snackbarMessage = msg,
                )
            }
        }
    }

    fun playLibraryClip(clip: SavedVoiceClip) {
        if (_uiState.value.playingLibraryClipId == clip.id) {
            stopAllPlayback()
            return
        }
        stopAllPlayback()
        viewModelScope.launch {
            val pair = repository.loadClipAudio(clip.id)
            if (pair == null) {
                showMessage("Audio file could not be loaded.")
                return@launch
            }
            val (_, female) = pair
            _uiState.update {
                it.copy(
                    playingLibraryClipId = clip.id,
                    libraryPlaybackProgress = 0f,
                    isPlaying = false,
                )
            }
            audioEngine.startPlayback(
                samples = female,
                onProgress = { p -> _uiState.update { it.copy(libraryPlaybackProgress = p) } },
                onLevel = {},
                onComplete = {
                    _uiState.update {
                        it.copy(playingLibraryClipId = null, libraryPlaybackProgress = 0f)
                    }
                },
            )
        }
    }

    fun openClipInStudio(clip: SavedVoiceClip) {
        stopAllPlayback()
        viewModelScope.launch {
            val pair = repository.loadClipAudio(clip.id) ?: return@launch
            val (orig, female) = pair
            originalSamples = orig
            transformedSamples = female
            val origWf = withContext(Dispatchers.Default) { VoiceDspEngine.extractWaveform(orig, bars = 68) }
            val femaleWf = withContext(Dispatchers.Default) { VoiceDspEngine.extractWaveform(female, bars = 68) }
            audioEngine.updateLiveSettings(clip.settings)
            _uiState.update {
                it.copy(
                    selectedTab = StudioDestination.STUDIO,
                    hasAudioClip = true,
                    activeClipTitle = clip.title,
                    activeDurationMs = clip.durationMs,
                    selectedPresetId = clip.presetId,
                    settings = clip.settings,
                    settingsDirty = false,
                    originalWaveform = origWf,
                    transformedWaveform = femaleWf,
                    originalPitchHz = clip.originalPitchHz,
                    shiftedPitchHz = clip.shiftedPitchHz,
                    monitorMode = MonitorMode.TRANSFORMED,
                    playbackProgress = 0f,
                )
            }
        }
    }

    fun renameClip(id: String, newTitle: String) {
        viewModelScope.launch {
            val updated = repository.renameClip(id, newTitle)
            if (id in _uiState.value.syncedClipIds) {
                cloudRepository.renameClipMetadata(id, newTitle)
            }
            _uiState.update { it.copy(savedClips = updated, snackbarMessage = "Clip renamed.") }
        }
    }

    fun deleteClip(id: String) {
        if (_uiState.value.playingLibraryClipId == id) stopAllPlayback()
        viewModelScope.launch {
            val updated = repository.deleteClip(id)
            if (id in _uiState.value.syncedClipIds) {
                cloudRepository.deleteClipMetadata(id)
            }
            _uiState.update { it.copy(savedClips = updated, snackbarMessage = "Clip deleted.") }
        }
    }

    fun deleteCloudClipMeta(localClipId: String) {
        viewModelScope.launch {
            val res = cloudRepository.deleteClipMetadata(localClipId)
            res.onSuccess { showMessage("Removed cloud recipe.") }
                .onFailure { showMessage("Could not remove cloud recipe.") }
        }
    }

    fun shareActiveClip() {
        val samples = if (transformedSamples.isNotEmpty()) transformedSamples else originalSamples
        if (samples.isEmpty()) {
            showMessage("Record or import audio first.")
            return
        }
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) {
                repository.getShareUriForTemp(samples, _uiState.value.activeClipTitle)
            }
            launchShareIntent(uri)
        }
    }

    fun shareSavedClip(clip: SavedVoiceClip) {
        runCatching {
            val uri = repository.getShareUriForSaved(clip)
            launchShareIntent(uri)
        }.onFailure {
            showMessage("Unable to share audio file.")
        }
    }

    private fun launchShareIntent(uri: Uri) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "audio/wav"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(
            shareIntent,
            appContext.getString(R.string.share_chooser_title),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(chooser)
    }

    fun prepareExportActive(): String? {
        val samples = if (transformedSamples.isNotEmpty()) transformedSamples else originalSamples
        if (samples.isEmpty()) {
            showMessage("Nothing to export yet.")
            return null
        }
        pendingExportSamples = samples
        val clean = _uiState.value.activeClipTitle
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "voxshift_voice" }
        return "${clean}_female.wav"
    }

    fun prepareExportSaved(clip: SavedVoiceClip, onReady: (String) -> Unit) {
        viewModelScope.launch {
            val pair = repository.loadClipAudio(clip.id)
            if (pair == null) {
                showMessage("Audio file unavailable.")
                return@launch
            }
            pendingExportSamples = pair.second
            val clean = clip.title
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "voxshift_voice" }
            onReady("${clean}.wav")
        }
    }

    fun completeExportToUri(uri: Uri) {
        val samples = pendingExportSamples ?: return
        pendingExportSamples = null
        viewModelScope.launch {
            val ok = repository.exportToUri(uri, samples)
            showMessage(if (ok) "Exported WAV successfully." else "Failed to export WAV file.")
        }
    }

    fun stopAllPlayback() {
        audioEngine.stopPlayback()
        _uiState.update {
            it.copy(
                isPlaying = false,
                playingLibraryClipId = null,
                libraryPlaybackProgress = 0f,
                audioLevel = 0f,
            )
        }
    }

    fun onPermissionDenied() {
        showMessage("Microphone permission is required to record or use Live Monitor.")
    }

    override fun onCleared() {
        super.onCleared()
        processJob?.cancel()
        audioEngine.release()
    }

    private companion object {
        const val TAG = "VoxShiftVM"
    }
}
