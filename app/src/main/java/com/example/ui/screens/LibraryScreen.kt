package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.SavedVoiceClip
import com.example.firebase.CloudClipMeta
import com.example.ui.FormatUtils
import com.example.ui.VoxShiftUiState
import com.example.ui.components.MiniWaveformBars
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.RoseCoral
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun LibraryScreen(
    state: VoxShiftUiState,
    onPlayClip: (SavedVoiceClip) -> Unit,
    onOpenInStudio: (SavedVoiceClip) -> Unit,
    onShareClip: (SavedVoiceClip) -> Unit,
    onExportClip: (SavedVoiceClip) -> Unit,
    onRenameClip: (String, String) -> Unit,
    onDeleteClip: (String) -> Unit,
    onApplyCloudRecipe: (CloudClipMeta) -> Unit,
    onDeleteCloudRecipe: (String) -> Unit,
    onGoToStudio: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var clipToRename by remember { mutableStateOf<SavedVoiceClip?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var clipToDelete by remember { mutableStateOf<SavedVoiceClip?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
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
                    text = "Voice Library",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                )
                Text(
                    text = "${state.savedClips.size} saved WAV clip${if (state.savedClips.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        if (state.savedClips.isEmpty()) {
            // Illustrated Empty State
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = StudioSurface,
                    border = BorderStroke(1.dp, StudioOutline.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(bottom = 24.dp),
                    ) {
                        Image(
                            painter = painterResource(R.drawable.studio_empty_wave_1797736645628),
                            contentDescription = "Abstract vocal soundwave artwork",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)),
                        )
                        Spacer(Modifier.height(20.dp))
                        Text(
                            text = stringResource(R.string.empty_library_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.empty_library_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                        Spacer(Modifier.height(20.dp))
                        Button(
                            onClick = onGoToStudio,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoseCoral,
                                contentColor = StudioObsidian,
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("empty_library_go_studio_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Open Studio")
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(state.savedClips, key = { it.id }) { clip ->
                    val isPlaying = state.playingLibraryClipId == clip.id
                    LibraryClipCard(
                        clip = clip,
                        isSynced = clip.id in state.syncedClipIds,
                        isPlaying = isPlaying,
                        progress = if (isPlaying) state.libraryPlaybackProgress else 0f,
                        onPlayToggle = { onPlayClip(clip) },
                        onOpenInStudio = { onOpenInStudio(clip) },
                        onShare = { onShareClip(clip) },
                        onExport = { onExportClip(clip) },
                        onRename = {
                            renameInput = clip.title
                            clipToRename = clip
                        },
                        onDelete = { clipToDelete = clip },
                    )
                }

                val localIds = state.savedClips.map { it.id }.toSet()
                val remoteOnly = state.cloudClipMeta.filter { it.localClipId !in localIds }
                if (remoteOnly.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Synced Recipes (Cloud Only)",
                            style = MaterialTheme.typography.titleSmall,
                            color = ElectricCyan,
                        )
                    }
                    items(remoteOnly, key = { "remote_${it.id}" }) { meta ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = StudioSurface,
                            border = BorderStroke(1.dp, StudioOutline.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(meta.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                    Text(
                                        text = "${meta.presetName} · ${FormatUtils.formatSemitones(meta.pitchSemitones.toFloat())}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted,
                                    )
                                }
                                Row {
                                    IconButton(onClick = { onApplyCloudRecipe(meta) }) {
                                        Icon(
                                            imageVector = Icons.Outlined.Tune,
                                            contentDescription = "Load voice recipe",
                                            tint = ElectricCyan,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                    IconButton(onClick = { onDeleteCloudRecipe(meta.localClipId) }) {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = "Delete cloud recipe",
                                            tint = ErrorCoral,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    clipToRename?.let { target ->
        AlertDialog(
            onDismissRequest = { clipToRename = null },
            containerColor = StudioSurfaceElevated,
            title = { Text("Rename Clip", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("New name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameClip(target.id, renameInput)
                        clipToRename = null
                    },
                ) {
                    Text("Rename")
                }
            },
            dismissButton = {
                TextButton(onClick = { clipToRename = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    clipToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { clipToDelete = null },
            containerColor = StudioSurfaceElevated,
            title = { Text("Delete Clip?", color = TextPrimary) },
            text = {
                Text(
                    text = "\"${target.title}\" will be permanently removed from your device.",
                    color = TextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteClip(target.id)
                        clipToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ErrorCoral,
                        contentColor = StudioObsidian,
                    ),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { clipToDelete = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun LibraryClipCard(
    clip: SavedVoiceClip,
    isSynced: Boolean,
    isPlaying: Boolean,
    progress: Float,
    onPlayToggle: () -> Unit,
    onOpenInStudio: () -> Unit,
    onShare: () -> Unit,
    onExport: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("library_clip_${clip.id}"),
        shape = MaterialTheme.shapes.large,
        color = StudioSurface,
        border = BorderStroke(
            width = if (isPlaying) 1.5.dp else 1.dp,
            color = if (isPlaying) RoseCoral else StudioOutline.copy(alpha = 0.7f),
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onPlayToggle,
                    modifier = Modifier
                        .background(
                            color = if (isPlaying) RoseCoral else RoseCoral.copy(alpha = 0.16f),
                            shape = CircleShape,
                        )
                        .testTag("library_play_${clip.id}"),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play_pause),
                        tint = if (isPlaying) StudioObsidian else RoseCoral,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = clip.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = clip.presetName,
                            style = MaterialTheme.typography.labelSmall,
                            color = RoseCoral,
                        )
                        Text(
                            text = " · ${FormatUtils.formatDurationShort(clip.durationMs)} · ${FormatUtils.formatFileSize(clip.fileSizeBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                        )
                        if (isSynced) {
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Rounded.CloudDone,
                                contentDescription = "Synced to cloud",
                                tint = ElectricCyan,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            MiniWaveformBars(
                waveform = clip.waveform,
                progress = progress,
                activeColor = if (isPlaying) RoseCoral else ElectricCyan,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp),
            )

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = FormatUtils.formatRelativeDate(clip.createdAtMillis),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = onOpenInStudio) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = stringResource(R.string.cd_open_in_studio),
                            tint = ElectricCyan,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(onClick = onRename) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.cd_rename_clip),
                            tint = TextSecondary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(onClick = onExport) {
                        Icon(
                            imageVector = Icons.Outlined.FileDownload,
                            contentDescription = stringResource(R.string.cd_export_clip),
                            tint = TextPrimary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(onClick = onShare) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = stringResource(R.string.cd_share_clip),
                            tint = TextPrimary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.cd_delete_clip),
                            tint = ErrorCoral,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
    }
}
