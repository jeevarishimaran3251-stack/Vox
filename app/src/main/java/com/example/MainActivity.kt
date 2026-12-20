package com.example

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.audio.VoiceLibraryRepository
import com.example.firebase.VoxShiftCloudRepository
import com.example.firebase.authStateFlow
import com.example.firebase.signOutGoogle
import com.example.ui.StudioDestination
import com.example.ui.VoxShiftViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.TuneScreen
import com.example.ui.theme.RoseCoral
import com.example.ui.theme.RoseCoralContainer
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.VoxShiftTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(StudioSurface.toArgb()),
        )
        setContent {
            VoxShiftTheme {
                VoxShiftRoot()
            }
        }
    }
}

@Composable
fun VoxShiftRoot() {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        // Key composition AND ViewModel by uid so switching accounts disposes old Firestore listeners
        key(user.uid) {
            val viewModel: VoxShiftViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        VoxShiftViewModel(
                            appContext = app.applicationContext,
                            repository = VoiceLibraryRepository(app.applicationContext),
                            cloudRepository = VoxShiftCloudRepository(db),
                            currentUserId = user.uid,
                        )
                    }
                },
            )
            VoxShiftApp(user = user, viewModel = viewModel)
        }
    }
}

@Composable
fun VoxShiftApp(
    user: FirebaseUser,
    viewModel: VoxShiftViewModel,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var pendingMicAction by remember { mutableStateOf<MicAction?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasMicPermission = granted
        val action = pendingMicAction
        pendingMicAction = null
        if (granted) {
            when (action) {
                MicAction.RECORD -> viewModel.toggleRecording()
                MicAction.LIVE_MONITOR -> viewModel.toggleLiveMonitor()
                null -> Unit
            }
        } else {
            viewModel.onPermissionDenied()
        }
    }

    val importAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            val name = queryDisplayName(context, uri)
            viewModel.importAudioUri(uri, name)
        }
    }

    val exportWavLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/wav"),
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.completeExportToUri(uri)
        }
    }

    val requestMicAndRun: (MicAction) -> Unit = { action ->
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        hasMicPermission = granted
        if (granted) {
            when (action) {
                MicAction.RECORD -> viewModel.toggleRecording()
                MicAction.LIVE_MONITOR -> viewModel.toggleLiveMonitor()
            }
        } else {
            pendingMicAction = action
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    BackHandler(enabled = state.selectedTab != StudioDestination.STUDIO) {
        viewModel.selectTab(StudioDestination.STUDIO)
    }

    val navItems = listOf(
        Triple(StudioDestination.STUDIO, R.string.nav_studio, Icons.Rounded.GraphicEq to Icons.Outlined.GraphicEq),
        Triple(StudioDestination.TUNE, R.string.nav_tune, Icons.Rounded.Tune to Icons.Outlined.Tune),
        Triple(StudioDestination.LIBRARY, R.string.nav_library, Icons.Rounded.LibraryMusic to Icons.Outlined.LibraryMusic),
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF10121B), StudioObsidian, StudioObsidian),
                ),
            ),
    ) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = StudioSurface,
                        tonalElevation = 0.dp,
                    ) {
                        navItems.forEach { (dest, labelRes, iconPair) ->
                            val selected = state.selectedTab == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) iconPair.first else iconPair.second,
                                        contentDescription = stringResource(labelRes),
                                    )
                                },
                                label = { Text(stringResource(labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = RoseCoral,
                                    selectedTextColor = TextPrimary,
                                    indicatorColor = RoseCoralContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted,
                                ),
                                modifier = Modifier.testTag("nav_${dest.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = StudioSurface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        navItems.forEach { (dest, labelRes, iconPair) ->
                            val selected = state.selectedTab == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) iconPair.first else iconPair.second,
                                        contentDescription = stringResource(labelRes),
                                    )
                                },
                                label = { Text(stringResource(labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = RoseCoral,
                                    selectedTextColor = TextPrimary,
                                    indicatorColor = RoseCoralContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted,
                                ),
                                modifier = Modifier.testTag("rail_${dest.name.lowercase()}"),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Crossfade(
                        targetState = state.selectedTab,
                        label = "tab_crossfade",
                        modifier = Modifier.widthIn(max = 680.dp),
                    ) { tab ->
                        when (tab) {
                            StudioDestination.STUDIO -> StudioScreen(
                                state = state,
                                hasMicPermission = hasMicPermission,
                                onRequestMicAndRecord = { requestMicAndRun(MicAction.RECORD) },
                                onImportAudio = { importAudioLauncher.launch(arrayOf("audio/*")) },
                                onSelectPreset = { viewModel.selectPreset(it) },
                                onTogglePlayback = { viewModel.toggleStudioPlayback() },
                                onSeek = { viewModel.seekStudioPlayback(it) },
                                onSelectMonitorMode = { viewModel.setMonitorMode(it) },
                                onToggleLiveMonitor = { requestMicAndRun(MicAction.LIVE_MONITOR) },
                                onSaveClip = { title -> viewModel.saveActiveClip(title) },
                                onShareClip = { viewModel.shareActiveClip() },
                                onExportWav = {
                                    viewModel.prepareExportActive()?.let { filename ->
                                        exportWavLauncher.launch(filename)
                                    }
                                },
                            )

                            StudioDestination.TUNE -> TuneScreen(
                                state = state,
                                userEmail = user.email ?: user.displayName,
                                onUpdateSettings = { viewModel.updateSettings(it) },
                                onApplyToClip = { viewModel.applyCurrentSettingsToClip() },
                                onResetPreset = { viewModel.resetToDefaultPreset() },
                                onToggleLiveMonitor = { requestMicAndRun(MicAction.LIVE_MONITOR) },
                                onSaveCloudPreset = { name -> viewModel.saveCustomPresetToCloud(name) },
                                onDeleteCloudPreset = { id -> viewModel.deleteCustomPreset(id) },
                                onSignOut = {
                                    viewModel.stopAllPlayback()
                                    signOutGoogle(credentialManager, scope)
                                },
                            )

                            StudioDestination.LIBRARY -> LibraryScreen(
                                state = state,
                                onPlayClip = { viewModel.playLibraryClip(it) },
                                onOpenInStudio = { viewModel.openClipInStudio(it) },
                                onShareClip = { viewModel.shareSavedClip(it) },
                                onExportClip = { clip ->
                                    viewModel.prepareExportSaved(clip) { filename ->
                                        exportWavLauncher.launch(filename)
                                    }
                                },
                                onRenameClip = { id, name -> viewModel.renameClip(id, name) },
                                onDeleteClip = { viewModel.deleteClip(it) },
                                onApplyCloudRecipe = { meta -> viewModel.applyCloudClipRecipe(meta) },
                                onDeleteCloudRecipe = { localId -> viewModel.deleteCloudClipMeta(localId) },
                                onGoToStudio = { viewModel.selectTab(StudioDestination.STUDIO) },
                            )
                        }
                    }
                }
            }
        }
    }
}

private enum class MicAction {
    RECORD,
    LIVE_MONITOR,
}

private fun queryDisplayName(context: Context, uri: Uri): String? {
    var cursor: Cursor? = null
    return try {
        cursor = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        if (cursor != null && cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) cursor.getString(idx) else null
        } else {
            null
        }
    } finally {
        cursor?.close()
    }
}
