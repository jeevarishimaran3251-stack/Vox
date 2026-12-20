package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.audio.VoicePreset
import com.example.audio.VoicePresets
import com.example.ui.FormatUtils
import com.example.ui.MonitorMode
import com.example.ui.VoxShiftUiState
import com.example.ui.components.InteractiveWaveformScrubber
import com.example.ui.components.VocalOrbitVisualizer
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.RoseCoral
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun StudioScreen(
    state: VoxShiftUiState,
    hasMicPermission: Boolean,
    onRequestMicAndRecord: () -> Unit,
    onImportAudio: () -> Unit,
    onSelectPreset: (VoicePreset) -> Unit,
    onTogglePlayback: () -> Unit,
    onSeek: (Float) -> Unit,
    onSelectMonitorMode: (MonitorMode) -> Unit,
    onToggleLiveMonitor: () -> Unit,
    onSaveClip: (String) -> Unit,
    onShareClip: () -> Unit,
    onExportWav: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showSaveDialog by remember { mutableStateOf(false) }
    var saveTitleInput by remember { mutableStateOf("") }

    val scrollState = rememberScrollState()
    val isFemMode = state.monitorMode == MonitorMode.TRANSFORMED

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(12.dp))

        // Studio header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "VoxShift",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        color = if (state.isLiveMonitoring) ChampagneGold.copy(alpha = 0.2f) else RoseCoral.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = if (state.isLiveMonitoring) "LIVE" else "M → F",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.isLiveMonitoring) ChampagneGold else RoseCoral,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }
                }
                Text(
                    text = state.activePresetName + " · " + FormatUtils.formatSemitones(state.settings.pitchSemitones),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }

            // Quick Live Monitor chip button
            Surface(
                onClick = onToggleLiveMonitor,
                shape = RoundedCornerShape(999.dp),
                color = if (state.isLiveMonitoring) ChampagneGold else StudioSurfaceElevated,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (state.isLiveMonitoring) ChampagneGold else StudioOutline,
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("live_monitor_chip"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (state.isLiveMonitoring) Icons.Rounded.Headphones else Icons.Outlined.Headphones,
                        contentDescription = stringResource(R.string.cd_live_monitor),
                        tint = if (state.isLiveMonitoring) StudioObsidian else TextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (state.isLiveMonitoring) "On" else "Live",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (state.isLiveMonitoring) StudioObsidian else TextPrimary,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Hero Acoustic Visualizer Orb
        VocalOrbitVisualizer(
            audioLevel = state.audioLevel,
            isRecording = state.isRecording,
            isPlaying = state.isPlaying,
            isProcessing = state.isProcessing,
            isLiveMonitoring = state.isLiveMonitoring,
            isFeminizedMode = isFemMode,
            modifier = Modifier
                .size(248.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                when {
                    state.isProcessing -> {
                        CircularProgressIndicator(
                            progress = { state.processingProgress.coerceIn(0.05f, 1f) },
                            color = RoseCoral,
                            trackColor = StudioOutline,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(34.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "${(state.processingProgress * 100).roundToInt()}%",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                        Text(
                            text = "Shifting",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }

                    state.isRecording -> {
                        Text(
                            text = "REC",
                            style = MaterialTheme.typography.labelSmall,
                            color = RoseCoral,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = FormatUtils.formatDuration(state.recordingDurationMs),
                            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 26.sp),
                            color = TextPrimary,
                        )
                        Text(
                            text = "Tap stop when done",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }

                    state.isLiveMonitoring -> {
                        Icon(
                            imageVector = Icons.Rounded.Headphones,
                            contentDescription = null,
                            tint = ChampagneGold,
                            modifier = Modifier.size(28.dp),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Live Voice",
                            style = MaterialTheme.typography.titleMedium,
                            color = ChampagneGold,
                        )
                        Text(
                            text = FormatUtils.formatSemitones(state.settings.pitchSemitones),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }

                    state.hasAudioClip -> {
                        val origHz = state.originalPitchHz?.roundToInt()
                        val newHz = state.shiftedPitchHz?.roundToInt()
                        Text(
                            text = if (isFemMode) "FEMINIZED" else "ORIGINAL",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isFemMode) RoseCoral else ElectricCyan,
                        )
                        Spacer(Modifier.height(4.dp))
                        if (origHz != null && newHz != null) {
                            Text(
                                text = if (isFemMode) "$newHz Hz" else "$origHz Hz",
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary,
                            )
                            Text(
                                text = if (isFemMode) "from $origHz Hz" else "shifted → $newHz Hz",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        } else {
                            Text(
                                text = FormatUtils.formatDuration(state.activeDurationMs),
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary,
                            )
                            Text(
                                text = state.activePresetName,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                    }

                    else -> {
                        Icon(
                            imageVector = if (hasMicPermission) Icons.Rounded.GraphicEq else Icons.Rounded.MicOff,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(34.dp),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Ready to Shift",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                        Text(
                            text = "Record or import audio",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        // Live processing bar hint
        AnimatedVisibility(visible = state.isProcessing) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = state.processingLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { state.processingProgress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth(0.7f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = RoseCoral,
                    trackColor = StudioSurfaceHigh,
                )
            }
        }

        // Loaded clip A/B Comparison Card
        AnimatedVisibility(visible = state.hasAudioClip && !state.isRecording) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                shape = MaterialTheme.shapes.large,
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioOutline.copy(alpha = 0.7f)),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = state.activeClipTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        // A/B Toggle Pill
                        AbTogglePill(
                            selectedMode = state.monitorMode,
                            onSelect = onSelectMonitorMode,
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    InteractiveWaveformScrubber(
                        waveform = state.activeWaveform,
                        progress = state.playbackProgress,
                        activeColor = if (isFemMode) RoseCoral else ElectricCyan,
                        onSeek = onSeek,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val currentMs = (state.activeDurationMs * state.playbackProgress).toLong()
                        Text(
                            text = FormatUtils.formatDuration(currentMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                        Text(
                            text = FormatUtils.formatDuration(state.activeDurationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    // Secondary Clip Actions: Play, Save, Share, Export
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalButton(
                            onClick = onTogglePlayback,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (isFemMode) RoseCoral.copy(alpha = 0.2f) else ElectricCyan.copy(alpha = 0.2f),
                                contentColor = if (isFemMode) RoseCoral else ElectricCyan,
                            ),
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                                .testTag("studio_play_button"),
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.cd_play_pause),
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.isPlaying) "Pause" else "Preview")
                        }

                        IconButton(
                            onClick = {
                                saveTitleInput = state.activeClipTitle
                                showSaveDialog = true
                            },
                            modifier = Modifier
                                .background(StudioSurfaceHigh, CircleShape)
                                .testTag("save_clip_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Save,
                                contentDescription = stringResource(R.string.cd_save_clip),
                                tint = ChampagneGold,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        IconButton(
                            onClick = onShareClip,
                            modifier = Modifier
                                .background(StudioSurfaceHigh, CircleShape)
                                .testTag("share_clip_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = stringResource(R.string.cd_share_clip),
                                tint = TextPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        IconButton(
                            onClick = onExportWav,
                            modifier = Modifier
                                .background(StudioSurfaceHigh, CircleShape)
                                .testTag("export_wav_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FileDownload,
                                contentDescription = stringResource(R.string.cd_export_clip),
                                tint = ElectricCyan,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Voice Preset Carousel
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Voice Presets",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )
            Text(
                text = "Formant ${String.format(java.util.Locale.US, "%.2f", state.settings.formantRatio)}x",
                style = MaterialTheme.typography.labelSmall,
                color = RoseCoral,
            )
        }

        Spacer(Modifier.height(10.dp))

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 2.dp),
        ) {
            items(state.allPresets, key = { it.id }) { preset ->
                val isSelected = state.selectedPresetId == preset.id
                PresetCard(
                    preset = preset,
                    isSelected = isSelected,
                    onClick = { onSelectPreset(preset) },
                )
            }
        }

        Spacer(Modifier.height(22.dp))

        // Primary Record & Import Controls Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            // Import audio file button
            OutlinedButton(
                onClick = onImportAudio,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, StudioOutline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("import_audio_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.FolderOpen,
                    contentDescription = stringResource(R.string.cd_import_audio),
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Import", style = MaterialTheme.typography.labelLarge)
            }

            // Big tactile Record / Stop Button
            val btnScale by animateFloatAsState(
                targetValue = if (state.isRecording) 1.08f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "rec_btn_scale",
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .scale(btnScale)
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(
                        brush = Brush.linearGradient(
                            colors = if (state.isRecording) {
                                listOf(RoseCoral, ChampagneGold)
                            } else {
                                listOf(RoseCoral, Color(0xFFFF4D7D))
                            },
                        ),
                    )
                    .clickable(onClick = onRequestMicAndRecord)
                    .testTag("record_button"),
            ) {
                Icon(
                    imageVector = if (state.isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = stringResource(
                        if (state.isRecording) R.string.cd_stop_record else R.string.cd_record,
                    ),
                    tint = StudioObsidian,
                    modifier = Modifier.size(34.dp),
                )
            }

            // Quick Save or Re-apply placeholder symmetry
            FilledTonalButton(
                onClick = {
                    if (state.hasAudioClip) {
                        saveTitleInput = state.activeClipTitle
                        showSaveDialog = true
                    } else {
                        onToggleLiveMonitor()
                    }
                },
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = StudioSurfaceElevated,
                    contentColor = if (state.hasAudioClip) ChampagneGold else TextPrimary,
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("quick_secondary_button"),
            ) {
                Icon(
                    imageVector = if (state.hasAudioClip) Icons.Outlined.Save else Icons.Outlined.Headphones,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (state.hasAudioClip) "Save" else "Monitor",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            text = "100% on-device pitch & formant shifting · Private by design",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = StudioSurfaceElevated,
            title = { Text("Save Voice Clip", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = saveTitleInput,
                    onValueChange = { saveTitleInput = it },
                    label = { Text("Clip name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_title_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveClip(saveTitleInput)
                        showSaveDialog = false
                    },
                    modifier = Modifier.testTag("confirm_save_button"),
                ) {
                    Text("Save WAV")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun AbTogglePill(
    selectedMode: MonitorMode,
    onSelect: (MonitorMode) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = StudioSurfaceHigh,
    ) {
        Row(modifier = Modifier.padding(3.dp)) {
            AbSegment(
                label = "Orig",
                selected = selectedMode == MonitorMode.ORIGINAL,
                activeColor = ElectricCyan,
                onClick = { onSelect(MonitorMode.ORIGINAL) },
                testTag = "ab_original_button",
            )
            AbSegment(
                label = "Female",
                selected = selectedMode == MonitorMode.TRANSFORMED,
                activeColor = RoseCoral,
                onClick = { onSelect(MonitorMode.TRANSFORMED) },
                testTag = "ab_female_button",
            )
        }
    }
}

@Composable
private fun AbSegment(
    label: String,
    selected: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    val bg by animateColorAsState(
        targetValue = if (selected) activeColor else Color.Transparent,
        label = "ab_bg",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .testTag(testTag),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = if (selected) StudioObsidian else TextSecondary,
        )
    }
}

@Composable
private fun PresetCard(
    preset: VoicePreset,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) RoseCoral.copy(alpha = 0.18f) else StudioSurface,
        label = "preset_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) RoseCoral else StudioOutline.copy(alpha = 0.7f),
        label = "preset_border",
    )
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = bgColor,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .width(134.dp)
            .testTag("preset_card_${preset.id}"),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (isSelected) Icons.Rounded.AutoAwesome else Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = if (isSelected) RoseCoral else ElectricCyan,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = FormatUtils.formatSemitones(preset.settings.pitchSemitones),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) RoseCoral else TextMuted,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = preset.name,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = preset.shortTag,
                style = MaterialTheme.typography.bodySmall,
                color = if (isSelected) ChampagneGold else TextSecondary,
                maxLines = 1,
            )
        }
    }
}
