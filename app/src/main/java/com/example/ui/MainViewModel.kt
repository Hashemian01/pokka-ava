package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppThemeMode
import com.example.data.BundledFileInfo
import com.example.data.OutputMode
import com.example.data.PokkaAssetRepository
import com.example.data.PokkaGenStats
import com.example.data.PokkaParameters
import com.example.data.PokkaSettings
import com.example.data.PokkaVoicePreset
import com.example.data.SettingsDataStore
import com.example.data.local.AppDatabase
import com.example.data.local.PronunciationEntryEntity
import com.example.data.local.SynthesisHistoryEntity
import com.example.tts.AudioFileStorage
import com.example.tts.EngineAvailability
import com.example.tts.PersianTextProcessor
import com.example.tts.PokkaTtsEngine
import com.example.tts.SavedAudioResult
import com.example.tts.SynthesisUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppDestination(val route: String, val labelFa: String) {
    STUDIO("studio", "تبدیل متن"),
    HISTORY("history", "تاریخچه"),
    DICTIONARY("dictionary", "واژه‌نامه"),
    SETTINGS("settings", "تنظیمات"),
}

data class SnackbarEvent(
    val message: String,
    val savedAudio: SavedAudioResult? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsStore = SettingsDataStore(application)
    private val database = AppDatabase.getInstance(application)
    private val appDao = database.appDao()
    private val assetRepository = PokkaAssetRepository(application, appDao)
    private val audioStorage = AudioFileStorage(application)
    private val ttsEngine = PokkaTtsEngine(application)

    val settings: StateFlow<PokkaSettings> = settingsStore.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PokkaSettings(),
    )

    private val _voices = MutableStateFlow<List<PokkaVoicePreset>>(emptyList())
    val voices: StateFlow<List<PokkaVoicePreset>> = _voices.asStateFlow()

    private val _bundledFiles = MutableStateFlow<List<BundledFileInfo>>(emptyList())
    val bundledFiles: StateFlow<List<BundledFileInfo>> = _bundledFiles.asStateFlow()

    private val _editorText = MutableStateFlow(
        "سلام! این صدا مستقیماً با موتور رسمی پوکا مینی روی گوشی شما و بدون نیاز به اینترنت تولید می‌شود.",
    )
    val editorText: StateFlow<String> = _editorText.asStateFlow()

    private val _historyQuery = MutableStateFlow("")
    val historyQuery: StateFlow<String> = _historyQuery.asStateFlow()

    private val _currentDestination = MutableStateFlow(AppDestination.STUDIO)
    val currentDestination: StateFlow<AppDestination> = _currentDestination.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<SnackbarEvent>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<SnackbarEvent> = _snackbarEvents.asSharedFlow()

    val pronunciations: StateFlow<List<PronunciationEntryEntity>> = appDao.observePronunciations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val history: StateFlow<List<SynthesisHistoryEntity>> = combine(
        appDao.observeHistory(),
        _historyQuery,
    ) { items, query ->
        val trimmed = query.trim()
        if (trimmed.isEmpty()) items
        else items.filter {
            it.text.contains(trimmed, ignoreCase = true) ||
                it.voiceNameFa.contains(trimmed, ignoreCase = true) ||
                it.savedFileName.orEmpty().contains(trimmed, ignoreCase = true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val engineAvailability: StateFlow<EngineAvailability> = ttsEngine.engineAvailability
    val activeEngineLabel: StateFlow<String> = ttsEngine.activeEngineLabel
    val synthesisState: StateFlow<SynthesisUiState> = ttsEngine.state
    val lastStats: StateFlow<PokkaGenStats?> = ttsEngine.lastStats

    val normalizedPreview: StateFlow<String> = combine(
        _editorText,
        settings,
        pronunciations,
        engineAvailability,
    ) { text, cfg, dict, avail ->
        val pre = PersianTextProcessor.preprocess(text, cfg, dict)
        if (avail is EngineAvailability.Ready && pre.isNotBlank()) {
            ttsEngine.normalizeWithPokkaFrontend(pre, currentVoice(cfg.selectedVoiceId))
        } else {
            pre
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    init {
        viewModelScope.launch {
            _voices.value = assetRepository.loadVoices()
            assetRepository.seedDefaultPronunciationsIfEmpty()
        }
        viewModelScope.launch {
            engineAvailability.collect { avail ->
                if (avail is EngineAvailability.Ready || avail is EngineAvailability.Failed) {
                    _bundledFiles.value = assetRepository.inspectBundledFiles(ttsEngine.bundleDir)
                }
            }
        }
    }

    fun navigateTo(destination: AppDestination) {
        _currentDestination.value = destination
    }

    fun updateEditorText(newText: String) {
        _editorText.value = newText
    }

    fun handleIncomingSharedText(text: String?) {
        if (!text.isNullOrBlank()) {
            _editorText.value = text.trim()
            _currentDestination.value = AppDestination.STUDIO
        }
    }

    fun updateHistoryQuery(query: String) {
        _historyQuery.value = query
    }

    private fun currentVoice(selectedId: String = settings.value.selectedVoiceId): PokkaVoicePreset {
        val list = _voices.value
        return list.firstOrNull { it.id == selectedId }
            ?: list.firstOrNull { it.id == "fa" }
            ?: PokkaVoicePreset(
                id = "fa",
                displayName = "Persian — Female (Mana-TTS)",
                lang = "fa",
                variety = "",
                gender = "F",
                source = "MahtaFetrat/Mana-TTS",
                license = "CC0-1.0",
                presetFile = "presets/fa.safetensors",
                sizeBytes = 8568,
                voiceFrames = 63,
            )
    }

    fun selectVoice(voiceId: String) {
        viewModelScope.launch { settingsStore.updateVoice(voiceId) }
    }

    fun setOutputMode(mode: OutputMode) {
        viewModelScope.launch { settingsStore.updateOutputMode(mode) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { settingsStore.updateThemeMode(mode) }
    }

    fun updateParameters(params: PokkaParameters) {
        viewModelScope.launch { settingsStore.updateParameters(params) }
    }

    fun resetParameters() {
        viewModelScope.launch {
            settingsStore.resetParameters()
            _snackbarEvents.tryEmit(SnackbarEvent("پارامترهای مدل به پیش‌فرض رسمی pokka-mini-1.0-q8 بازگشت."))
        }
    }

    fun updateTextFlags(
        stripEmojis: Boolean? = null,
        dictionaryEnabled: Boolean? = null,
    ) {
        viewModelScope.launch {
            settingsStore.updateTextFlags(
                stripEmojis = stripEmojis,
                dictionaryEnabled = dictionaryEnabled,
            )
        }
    }

    fun updateFilenamePrefix(prefix: String) {
        viewModelScope.launch { settingsStore.updateFilenamePrefix(prefix) }
    }

    fun updateDefaultSaveFolder(treeUri: Uri) {
        viewModelScope.launch {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                getApplication<Application>().contentResolver.takePersistableUriPermission(treeUri, flags)
            }
            val display = audioStorage.describeTreeUri(treeUri)
            settingsStore.updateDefaultSaveLocation(treeUri.toString(), display)
            _snackbarEvents.tryEmit(SnackbarEvent("مسیر ذخیره‌ی پیش‌فرض تنظیم شد: $display"))
        }
    }

    fun resetDefaultSaveFolder() {
        viewModelScope.launch {
            settingsStore.updateDefaultSaveLocation(null, "پوشه داخلی برنامه (Music/PokkaAva)")
            _snackbarEvents.tryEmit(SnackbarEvent("مسیر ذخیره به پوشه پیش‌فرض برنامه بازگشت."))
        }
    }

    fun streamSpeakCurrentText() {
        val raw = _editorText.value.trim()
        if (raw.isEmpty()) {
            _snackbarEvents.tryEmit(SnackbarEvent("لطفاً ابتدا متنی برای تبدیل وارد کنید."))
            return
        }
        val cfg = settings.value
        val preprocessed = PersianTextProcessor.preprocess(raw, cfg, pronunciations.value)
        val voice = currentVoice(cfg.selectedVoiceId)
        val started = ttsEngine.streamSpeak(preprocessed, voice, cfg)
        if (started) {
            viewModelScope.launch {
                appDao.insertHistory(
                    SynthesisHistoryEntity(
                        text = raw,
                        voiceId = voice.id,
                        voiceNameFa = voice.displayTitleFa,
                        outputMode = OutputMode.STREAM.storageKey,
                        sampleRateHz = PokkaTtsEngine.SAMPLE_RATE_HZ,
                        speed = cfg.parameters.playbackSpeed,
                        temperature = cfg.parameters.temp,
                        lsdSteps = 1,
                    ),
                )
            }
        }
    }

    fun saveCurrentTextToWav() {
        val raw = _editorText.value.trim()
        if (raw.isEmpty()) {
            _snackbarEvents.tryEmit(SnackbarEvent("لطفاً ابتدا متنی برای ذخیره وارد کنید."))
            return
        }
        val cfg = settings.value
        val preprocessed = PersianTextProcessor.preprocess(raw, cfg, pronunciations.value)
        val voice = currentVoice(cfg.selectedVoiceId)

        viewModelScope.launch {
            val synthResult = ttsEngine.synthesizeToTempWav(preprocessed, voice, cfg)
            synthResult.fold(
                onSuccess = { (tempFile, _) ->
                    val fileName = audioStorage.generateWavFileName(cfg.filenamePrefix, voice.id)
                    val saveResult = audioStorage.saveWavToDestination(
                        tempWavFile = tempFile,
                        fileName = fileName,
                        treeUriString = cfg.defaultSaveTreeUri,
                        folderDisplayName = cfg.defaultSaveDisplayName,
                    )
                    saveResult.fold(
                        onSuccess = { saved ->
                            appDao.insertHistory(
                                SynthesisHistoryEntity(
                                    text = raw,
                                    voiceId = voice.id,
                                    voiceNameFa = voice.displayTitleFa,
                                    outputMode = OutputMode.FILE.storageKey,
                                    savedFileUri = saved.uriString,
                                    savedFileName = saved.fileName,
                                    savedFolderName = saved.folderDisplayName,
                                    fileSizeBytes = saved.sizeBytes,
                                    sampleRateHz = PokkaTtsEngine.SAMPLE_RATE_HZ,
                                    speed = cfg.parameters.playbackSpeed,
                                    temperature = cfg.parameters.temp,
                                    lsdSteps = 1,
                                ),
                            )
                            _snackbarEvents.tryEmit(
                                SnackbarEvent(
                                    message = "ذخیره شد در ${saved.folderDisplayName}",
                                    savedAudio = saved,
                                ),
                            )
                        },
                        onFailure = { err ->
                            _snackbarEvents.tryEmit(
                                SnackbarEvent(err.message ?: "خطا در ذخیره فایل صوتی."),
                            )
                        },
                    )
                },
                onFailure = { err ->
                    _snackbarEvents.tryEmit(
                        SnackbarEvent(err.message ?: "خطا در تولید فایل صوتی."),
                    )
                },
            )
        }
    }

    fun stopPlayback() {
        ttsEngine.stopAll()
    }

    fun playHistoryItem(item: SynthesisHistoryEntity) {
        if (!item.savedFileUri.isNullOrBlank() && !item.savedFileName.isNullOrBlank()) {
            ttsEngine.playSavedFile(item.savedFileUri, item.savedFileName)
        } else {
            val cfg = settings.value
            val voice = currentVoice(item.voiceId)
            val preprocessed = PersianTextProcessor.preprocess(item.text, cfg, pronunciations.value)
            ttsEngine.streamSpeak(preprocessed, voice, cfg)
        }
    }

    fun playSavedAudio(saved: SavedAudioResult) {
        ttsEngine.playSavedFile(saved.uriString, saved.fileName)
    }

    fun loadHistoryIntoEditor(item: SynthesisHistoryEntity) {
        _editorText.value = item.text
        _currentDestination.value = AppDestination.STUDIO
    }

    fun deleteHistoryItem(item: SynthesisHistoryEntity, deleteAudioFile: Boolean = false) {
        viewModelScope.launch {
            if (deleteAudioFile) {
                withContext(Dispatchers.IO) {
                    audioStorage.deleteSavedAudio(item.savedFileUri)
                }
            }
            appDao.deleteHistory(item)
            val msg = if (deleteAudioFile && !item.savedFileUri.isNullOrBlank()) {
                "مورد و فایل صوتی مرتبط حذف شد."
            } else {
                "مورد از تاریخچه حذف شد."
            }
            _snackbarEvents.tryEmit(SnackbarEvent(msg))
        }
    }

    fun clearAllHistory(deleteAudioFiles: Boolean = false) {
        viewModelScope.launch {
            if (deleteAudioFiles) {
                withContext(Dispatchers.IO) {
                    appDao.getAllHistoryOnce().forEach {
                        audioStorage.deleteSavedAudio(it.savedFileUri)
                    }
                }
            }
            appDao.clearHistory()
            val msg = if (deleteAudioFiles) {
                "تاریخچه و تمام فایل‌های صوتی مرتبط پاک شدند."
            } else {
                "تاریخچه پاک شد و فایل‌های صوتی حفظ شدند."
            }
            _snackbarEvents.tryEmit(SnackbarEvent(msg))
        }
    }

    fun buildShareIntent(uriString: String, fileName: String): Intent =
        audioStorage.buildShareIntent(uriString, fileName)

    fun addPronunciation(source: String, replacement: String) {
        val cleanSource = source.trim()
        val cleanReplacement = replacement.trim()
        if (cleanSource.isEmpty() || cleanReplacement.isEmpty()) return
        viewModelScope.launch {
            appDao.insertPronunciation(
                PronunciationEntryEntity(
                    source = cleanSource,
                    replacement = cleanReplacement,
                    enabled = true,
                ),
            )
        }
    }

    fun updatePronunciation(
        entry: PronunciationEntryEntity,
        newSource: String,
        newReplacement: String,
    ) {
        val cleanSource = newSource.trim()
        val cleanReplacement = newReplacement.trim()
        if (cleanSource.isEmpty() || cleanReplacement.isEmpty()) return
        viewModelScope.launch {
            appDao.updatePronunciation(
                entry.copy(
                    source = cleanSource,
                    replacement = cleanReplacement,
                ),
            )
        }
    }

    fun togglePronunciation(entry: PronunciationEntryEntity) {
        viewModelScope.launch {
            appDao.updatePronunciation(entry.copy(enabled = !entry.enabled))
        }
    }

    fun deletePronunciation(entry: PronunciationEntryEntity) {
        viewModelScope.launch {
            appDao.deletePronunciation(entry)
        }
    }

    fun dismissError() {
        ttsEngine.clearError()
    }

    override fun onCleared() {
        super.onCleared()
        ttsEngine.release()
    }
}
