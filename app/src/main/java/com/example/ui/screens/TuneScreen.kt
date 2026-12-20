package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.VoiceSettings
import com.example.ui.FormatUtils
import com.example.ui.VoxShiftUiState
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
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun TuneScreen(
    state: VoxShiftUiState,
    userEmail: String?,
    onUpdateSettings: ((VoiceSettings) -> VoiceSettings) -> Unit,
    onApplyToClip: () -> Unit,
    onResetPreset: () -> Unit,
    onToggleLiveMonitor: () -> Unit,
    onSaveCloudPreset: (String) -> Unit,
    onDeleteCloudPreset: (String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var presetNameInput by remember { mutableStateOf("") }
    val s = state.settings
    val baseMaleHz = state.originalPitchHz ?: 125f
    val estFemaleHz = s.shiftedFrequencyEstimate(baseMaleHz)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "Voice Sculptor",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                )
                Text(
                    text = "Active preset: ${state.activePresetName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
            OutlinedButton(
                onClick = onResetPreset,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, StudioOutline),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("reset_tune_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.RestartAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text("Reset")
            }
        }

        Spacer(Modifier.height(16.dp))

        // Vocal Register Shift Summary Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline.copy(alpha = 0.7f)),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = if (state.originalPitchHz != null) "DETECTED BASE" else "TYPICAL MALE",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                        )
                        Text(
                            text = "${baseMaleHz.roundToInt()} Hz",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 16.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                Brush.horizontalGradient(listOf(ElectricCyan, RoseCoral)),
                            ),
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "TARGET VOICE",
                            style = MaterialTheme.typography.labelSmall,
                            color = RoseCoral,
                        )
                        Text(
                            text = "${estFemaleHz.roundToInt()} Hz",
                            style = MaterialTheme.typography.headlineMedium,
                            color = RoseCoral,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                val rangeNote = when {
                    estFemaleHz < 165f -> "Androgynous / Deep Alto range"
                    estFemaleHz < 215f -> "Natural Female Speaking range (165–215 Hz)"
                    estFemaleHz < 275f -> "Bright Soprano / Light Feminine range"
                    else -> "Ultra-High Anime / Youthful register"
                }
                Text(
                    text = rangeNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = ChampagneGold,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Live Headphone Monitor Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = if (state.isLiveMonitoring) ChampagneGold.copy(alpha = 0.12f) else StudioSurfaceElevated,
            border = BorderStroke(
                1.dp,
                if (state.isLiveMonitoring) ChampagneGold else StudioOutline.copy(alpha = 0.7f),
            ),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = if (state.isLiveMonitoring) Icons.Rounded.Headphones else Icons.Outlined.Headphones,
                            contentDescription = null,
                            tint = if (state.isLiveMonitoring) ChampagneGold else TextPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Live Headphone Monitor",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                            )
                            Text(
                                text = "Hear your transformed voice in real time",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                    }
                    Switch(
                        checked = state.isLiveMonitoring,
                        onCheckedChange = { onToggleLiveMonitor() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = StudioObsidian,
                            checkedTrackColor = ChampagneGold,
                        ),
                        modifier = Modifier.testTag("live_monitor_switch"),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = ChampagneGold.copy(alpha = 0.85f),
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.live_headphone_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Core DSP Sliders
        TuneSliderCard(
            title = "Pitch Shift",
            subtitle = "Raises fundamental voice pitch without changing speed",
            valueLabel = FormatUtils.formatSemitones(s.pitchSemitones),
            value = s.pitchSemitones,
            valueRange = -2f..14f,
            accent = RoseCoral,
            onValueChange = { v -> onUpdateSettings { it.copy(pitchSemitones = v) } },
            testTag = "slider_pitch",
        )
        Spacer(Modifier.height(10.dp))

        TuneSliderCard(
            title = "Vocal Tract Formant",
            subtitle = "Shortens resonance to sound naturally feminine, not chipmunk",
            valueLabel = String.format(Locale.US, "%.2fx", s.formantRatio),
            value = s.formantRatio,
            valueRange = 0.90f..1.45f,
            accent = ElectricCyan,
            onValueChange = { v -> onUpdateSettings { it.copy(formantRatio = v) } },
            testTag = "slider_formant",
        )
        Spacer(Modifier.height(10.dp))

        TuneSliderCard(
            title = "Air & Breathiness",
            subtitle = "Adds gentle silky vocal airflow during vowels",
            valueLabel = "${(s.breathiness * 100).roundToInt()}%",
            value = s.breathiness,
            valueRange = 0f..1f,
            accent = ChampagneGold,
            onValueChange = { v -> onUpdateSettings { it.copy(breathiness = v) } },
            testTag = "slider_breathiness",
        )
        Spacer(Modifier.height(10.dp))

        TuneSliderCard(
            title = "Brightness & Presence",
            subtitle = "Shapes upper clarity around 2.9–4.8 kHz",
            valueLabel = "${(s.brightness * 100).roundToInt()}%",
            value = s.brightness,
            valueRange = -0.6f..1f,
            accent = RoseCoral,
            onValueChange = { v -> onUpdateSettings { it.copy(brightness = v) } },
            testTag = "slider_brightness",
        )
        Spacer(Modifier.height(10.dp))

        TuneSliderCard(
            title = "Chest Cut (High-Pass)",
            subtitle = "Trims low male chest boominess below this frequency",
            valueLabel = "${s.chestCutHz.roundToInt()} Hz",
            value = s.chestCutHz,
            valueRange = 60f..260f,
            accent = ElectricCyan,
            onValueChange = { v -> onUpdateSettings { it.copy(chestCutHz = v) } },
            testTag = "slider_chest_cut",
        )
        Spacer(Modifier.height(10.dp))

        TuneSliderCard(
            title = "Warmth & Smoothness",
            subtitle = "Softens sharp edges and adds subtle analog fullness",
            valueLabel = "${(s.warmth * 100).roundToInt()}%",
            value = s.warmth,
            valueRange = 0f..1f,
            accent = ChampagneGold,
            onValueChange = { v -> onUpdateSettings { it.copy(warmth = v) } },
            testTag = "slider_warmth",
        )

        Spacer(Modifier.height(18.dp))

        Button(
            onClick = onApplyToClip,
            enabled = state.hasAudioClip && !state.isProcessing,
            colors = ButtonDefaults.buttonColors(
                containerColor = RoseCoral,
                contentColor = StudioObsidian,
                disabledContainerColor = StudioSurfaceHigh,
                disabledContentColor = TextMuted,
            ),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("apply_tune_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoFixHigh,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = when {
                    !state.hasAudioClip -> "Record or Import a Clip First"
                    state.isProcessing -> "Rendering Audio…"
                    state.settingsDirty -> "Apply Changes to Clip"
                    else -> "Re-Render Clip"
                },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
        }

        Spacer(Modifier.height(10.dp))

        OutlinedButton(
            onClick = {
                presetNameInput = if (state.selectedPresetId?.startsWith("cloud_") == true) {
                    state.activePresetName
                } else {
                    ""
                }
                showSavePresetDialog = true
            },
            enabled = !state.isCloudSaving,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("save_cloud_preset_button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.CloudUpload,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (state.isCloudSaving) "Syncing Preset…" else "Save Recipe as Cloud Preset",
                style = MaterialTheme.typography.titleSmall,
            )
        }

        if (state.cloudPresets.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Text(
                text = "Your Cloud Presets (${state.cloudPresets.size})",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
            )
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.cloudPresets.forEach { cp ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = StudioSurface,
                        border = BorderStroke(1.dp, StudioOutline.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudDone,
                                    contentDescription = null,
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(cp.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                    Text(
                                        text = "${FormatUtils.formatSemitones(cp.pitchSemitones.toFloat())} · ${String.format(Locale.US, "%.2fx", cp.formantRatio)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted,
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onDeleteCloudPreset(cp.id) },
                                modifier = Modifier.testTag("delete_cloud_preset_${cp.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = "Delete cloud preset",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        // Account & Sync Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = StudioSurfaceElevated,
            border = BorderStroke(1.dp, StudioOutline.copy(alpha = 0.7f)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cloud Account",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                    )
                    Text(
                        text = userEmail ?: "Google Account Connected",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                    )
                    Text(
                        text = "${state.cloudPresets.size} presets · ${state.cloudClipMeta.size} synced clips",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                    )
                }
                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("sign_out_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Sign Out")
                }
            }
        }

        Spacer(Modifier.height(28.dp))
    }

    if (showSavePresetDialog) {
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            containerColor = StudioSurfaceElevated,
            title = { Text("Save Cloud Preset", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = presetNameInput,
                    onValueChange = { if (it.length <= 40) presetNameInput = it },
                    label = { Text("Preset name") },
                    placeholder = { Text("e.g., Velvet Soprano") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cloud_preset_name_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveCloudPreset(presetNameInput)
                        showSavePresetDialog = false
                    },
                    modifier = Modifier.testTag("confirm_save_cloud_preset_button"),
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun TuneSliderCard(
    title: String,
    subtitle: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit,
    testTag: String,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioOutline.copy(alpha = 0.6f)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = accent.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = valueLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            Slider(
                value = value.coerceIn(valueRange.start, valueRange.endInclusive),
                onValueChange = onValueChange,
                valueRange = valueRange,
                colors = SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent,
                    inactiveTrackColor = StudioSurfaceHigh,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(testTag),
            )
        }
    }
}
