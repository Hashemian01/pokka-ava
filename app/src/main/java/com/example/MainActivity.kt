package com.example

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.AppDestination
import com.example.ui.MainViewModel
import com.example.ui.screens.DictionaryScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.PokkaAvaTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleShareIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            PokkaAvaTheme(themeMode = settings.themeMode) {
                PokkaAvaApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
            viewModel.handleIncomingSharedText(shared)
        }
    }
}

@Composable
private fun PokkaAvaApp(viewModel: MainViewModel) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val voices by viewModel.voices.collectAsStateWithLifecycle()
    val bundledFiles by viewModel.bundledFiles.collectAsStateWithLifecycle()
    val editorText by viewModel.editorText.collectAsStateWithLifecycle()
    val normalizedPreview by viewModel.normalizedPreview.collectAsStateWithLifecycle()
    val synthesisState by viewModel.synthesisState.collectAsStateWithLifecycle()
    val engineAvailability by viewModel.engineAvailability.collectAsStateWithLifecycle()
    val activeEngineLabel by viewModel.activeEngineLabel.collectAsStateWithLifecycle()
    val lastStats by viewModel.lastStats.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val historyQuery by viewModel.historyQuery.collectAsStateWithLifecycle()
    val pronunciations by viewModel.pronunciations.collectAsStateWithLifecycle()
    val currentDestination by viewModel.currentDestination.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val uiScope = rememberCoroutineScope()

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.updateDefaultSaveFolder(treeUri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { event ->
            val result = snackbarHostState.showSnackbar(
                message = event.message,
                actionLabel = if (event.savedAudio != null) "پخش" else null,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed && event.savedAudio != null) {
                viewModel.playSavedAudio(event.savedAudio)
            }
        }
    }

    if (currentDestination != AppDestination.STUDIO) {
        BackHandler {
            viewModel.navigateTo(AppDestination.STUDIO)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.navigateTo(dest) },
                                icon = { DestinationIcon(dest, selected) },
                                label = { Text(dest.labelFa) },
                                modifier = Modifier.testTag("nav_${dest.route}"),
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
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets(0, 0, 0, 0)),
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.navigateTo(dest) },
                                icon = { DestinationIcon(dest, selected) },
                                label = { Text(dest.labelFa) },
                                modifier = Modifier.testTag("rail_${dest.route}"),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Crossfade(
                        targetState = currentDestination,
                        label = "destination_crossfade",
                    ) { destination ->
                        when (destination) {
                            AppDestination.STUDIO -> StudioScreen(
                                editorText = editorText,
                                normalizedPreview = normalizedPreview,
                                settings = settings,
                                voices = voices,
                                synthesisState = synthesisState,
                                engineAvailability = engineAvailability,
                                activeEngineLabel = activeEngineLabel,
                                lastStats = lastStats,
                                onTextChange = viewModel::updateEditorText,
                                onSelectVoice = viewModel::selectVoice,
                                onUpdateParams = viewModel::updateParameters,
                                onStreamPlay = viewModel::streamSpeakCurrentText,
                                onSaveWav = viewModel::saveCurrentTextToWav,
                                onStop = viewModel::stopPlayback,
                                onDismissError = viewModel::dismissError,
                                onOpenSettings = { viewModel.navigateTo(AppDestination.SETTINGS) },
                            )

                            AppDestination.HISTORY -> HistoryScreen(
                                items = history,
                                query = historyQuery,
                                onQueryChange = viewModel::updateHistoryQuery,
                                onPlay = viewModel::playHistoryItem,
                                onShare = { item ->
                                    val uri = item.savedFileUri ?: return@HistoryScreen
                                    val name = item.savedFileName ?: "pokka_audio.wav"
                                    val intent = viewModel.buildShareIntent(uri, name)
                                    runCatching {
                                        context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری فایل صوتی"))
                                    }
                                },
                                onLoadToEditor = viewModel::loadHistoryIntoEditor,
                                onDelete = viewModel::deleteHistoryItem,
                                onClearAll = viewModel::clearAllHistory,
                            )

                            AppDestination.DICTIONARY -> DictionaryScreen(
                                entries = pronunciations,
                                dictionaryEnabled = settings.dictionaryEnabled,
                                onToggleDictionaryEnabled = { enabled ->
                                    viewModel.updateTextFlags(dictionaryEnabled = enabled)
                                },
                                onAddEntry = viewModel::addPronunciation,
                                onEditEntry = viewModel::updatePronunciation,
                                onToggleEntry = viewModel::togglePronunciation,
                                onDeleteEntry = viewModel::deletePronunciation,
                            )

                            AppDestination.SETTINGS -> SettingsScreen(
                                settings = settings,
                                bundledFiles = bundledFiles,
                                onPickSaveFolder = { folderPickerLauncher.launch(null) },
                                onResetSaveFolder = viewModel::resetDefaultSaveFolder,
                                onOpenSystemTtsSettings = {
                                    val opened = runCatching {
                                        context.startActivity(Intent("com.android.settings.TTS_SETTINGS"))
                                    }.isSuccess || runCatching {
                                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                    }.isSuccess
                                    if (!opened) {
                                        uiScope.launch {
                                            snackbarHostState.showSnackbar("باز کردن تنظیمات TTS سیستم در این دستگاه ممکن نیست.")
                                        }
                                    }
                                },
                                onUpdateFilenamePrefix = viewModel::updateFilenamePrefix,
                                onUpdateOutputMode = viewModel::setOutputMode,
                                onUpdateParameters = viewModel::updateParameters,
                                onResetParameters = viewModel::resetParameters,
                                onUpdateTextFlags = viewModel::updateTextFlags,
                                onUpdateTheme = viewModel::setThemeMode,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DestinationIcon(destination: AppDestination, selected: Boolean) {
    val icon = when (destination) {
        AppDestination.STUDIO -> if (selected) Icons.Filled.GraphicEq else Icons.Outlined.GraphicEq
        AppDestination.HISTORY -> if (selected) Icons.Filled.History else Icons.Outlined.History
        AppDestination.DICTIONARY -> if (selected) Icons.Filled.MenuBook else Icons.Outlined.MenuBook
        AppDestination.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
    }
    Icon(imageVector = icon, contentDescription = destination.labelFa)
}
