package com.example.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import com.example.data.PokkaGenStats
import com.example.data.PokkaRuntimeInfo
import com.example.data.PokkaSettings
import com.example.data.PokkaVoicePreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Locale

sealed interface SynthesisUiState {
    data object Idle : SynthesisUiState
    data class Streaming(
        val currentChunk: Int,
        val totalChunks: Int,
        val samplesEmitted: Long,
    ) : SynthesisUiState
    data class SynthesizingFile(val currentChunk: Int = 1, val totalChunks: Int = 1) : SynthesisUiState
    data class PlayingFile(val fileName: String) : SynthesisUiState
    data class Error(val messageFa: String) : SynthesisUiState
}

sealed interface EngineAvailability {
    data class Unpacking(val progress: Float, val fileName: String) : EngineAvailability
    data object LoadingWeights : EngineAvailability
    data class Ready(val info: PokkaRuntimeInfo) : EngineAvailability
    data class Failed(val messageFa: String) : EngineAvailability
}

/**
 * Pure-native Pokka Mini Q8 TTS engine backed exclusively by bundled libpokka_jni.so
 * (official bgub/pokka pure-Rust pokka-core runtime) and embedded pokka-mini-q8 assets.
 * Zero android.speech.tts.TextToSpeech usage. Zero internet downloads.
 */
class PokkaTtsEngine(private val context: Context) {

    companion object {
        const val SAMPLE_RATE_HZ = 24_000
    }

    private val bundleManager = PokkaBundleManager(context)
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _engineAvailability = MutableStateFlow<EngineAvailability>(
        EngineAvailability.Unpacking(0f, "شروع آماده‌سازی…"),
    )
    val engineAvailability: StateFlow<EngineAvailability> = _engineAvailability.asStateFlow()

    private val _activeEngineLabel = MutableStateFlow("در حال استخراج بسته داخلی Pokka Mini Q8…")
    val activeEngineLabel: StateFlow<String> = _activeEngineLabel.asStateFlow()

    private val _state = MutableStateFlow<SynthesisUiState>(SynthesisUiState.Idle)
    val state: StateFlow<SynthesisUiState> = _state.asStateFlow()

    private val _lastStats = MutableStateFlow<PokkaGenStats?>(null)
    val lastStats: StateFlow<PokkaGenStats?> = _lastStats.asStateFlow()

    @Volatile
    private var nativeHandle: Long = 0L

    @Volatile
    private var activeTrack: AudioTrack? = null

    private var mediaPlayer: MediaPlayer? = null
    private var activeJob: Job? = null

    val bundleDir: File get() = bundleManager.bundleDir

    init {
        initializeNativeEngine()
    }

    private fun initializeNativeEngine() {
        engineScope.launch {
            runCatching {
                val dir = bundleManager.ensureUnpacked { progress, fileName ->
                    _engineAvailability.value = EngineAvailability.Unpacking(progress, fileName)
                    val pct = (progress * 100).toInt().coerceIn(0, 100)
                    _activeEngineLabel.value = "آماده‌سازی آفلاین مدل: $pct٪ ($fileName)"
                }

                _engineAvailability.value = EngineAvailability.LoadingWeights
                _activeEngineLabel.value = "در حال بارگذاری وزن‌های Q8 و ۳۰ صدا در حافظه…"

                val handle = PokkaNative.nativeInit(dir.absolutePath)
                if (handle == 0L) {
                    error("راه‌اندازی موتور بومی Pokka Mini ناموفق بود.")
                }
                nativeHandle = handle

                val infoJson = PokkaNative.nativeGetInfoJson(handle)
                val info = parseRuntimeInfo(infoJson)
                _engineAvailability.value = EngineAvailability.Ready(info)
                _activeEngineLabel.value = "${info.version} • Rust Native • ${info.voicesCount} صدا"
            }.onFailure { err ->
                _engineAvailability.value = EngineAvailability.Failed(
                    err.message ?: "خطا در بارگذاری موتور بومی Pokka Mini Q8",
                )
                _activeEngineLabel.value = "خطا در بارگذاری موتور بومی"
            }
        }
    }

    private fun parseRuntimeInfo(raw: String): PokkaRuntimeInfo {
        return runCatching {
            val obj = JSONObject(raw)
            val arch = obj.optJSONObject("arch")
            val defaults = obj.optJSONObject("defaults")
            PokkaRuntimeInfo(
                version = obj.optString("version", "pokka-mini-1.0-q8"),
                sampleRateHz = obj.optInt("sample_rate", SAMPLE_RATE_HZ),
                voicesCount = obj.optInt("voices_count", 30),
                hasMimiEncoder = obj.optBoolean("has_mimi_encoder", false),
                dModel = arch?.optInt("d_model", 640) ?: 640,
                numLayers = arch?.optInt("num_layers", 12) ?: 12,
                flowDim = arch?.optInt("flow_dim", 768) ?: 768,
                flowDepth = arch?.optInt("flow_depth", 6) ?: 6,
                cfgCoef = defaults?.optDouble("cfg_coef", 1.0)?.toFloat() ?: 1.0f,
                lsdDecodeSteps = defaults?.optInt("lsd_decode_steps", 1) ?: 1,
            )
        }.getOrDefault(PokkaRuntimeInfo())
    }

    fun normalizeWithPokkaFrontend(text: String, voicePreset: PokkaVoicePreset): String {
        val h = nativeHandle
        if (h == 0L || text.isBlank()) return text
        return runCatching {
            PokkaNative.nativeNormalize(h, voicePreset.lang, voicePreset.variety, text)
        }.getOrDefault(text)
    }

    fun streamSpeak(
        processedText: String,
        voicePreset: PokkaVoicePreset,
        settings: PokkaSettings,
        onFinished: ((PokkaGenStats?) -> Unit)? = null,
    ): Boolean {
        val handle = nativeHandle
        if (handle == 0L) {
            _state.value = SynthesisUiState.Error("موتور Pokka Mini هنوز در حال آماده‌سازی است.")
            return false
        }
        if (processedText.isBlank()) return false

        stopAll()
        val p = settings.parameters

        activeJob = engineScope.launch {
            val minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(SAMPLE_RATE_HZ / 2)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE_HZ)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            if (p.playbackSpeed != 1.0f) {
                runCatching {
                    track.playbackParams = PlaybackParams().setSpeed(p.playbackSpeed.coerceIn(0.5f, 2.0f))
                }
            }

            activeTrack = track
            var totalSamples = 0L
            _state.value = SynthesisUiState.Streaming(1, 1, 0L)

            try {
                track.play()
                val statsJson = PokkaNative.nativeStreamSynthesize(
                    handle = handle,
                    text = processedText,
                    lang = voicePreset.lang,
                    variety = voicePreset.variety,
                    voiceId = voicePreset.id,
                    temp = p.temp,
                    eosThreshold = p.eosThreshold,
                    stepsAfterEos = p.stepsAfterEos,
                    minStepsBeforeEos = p.minStepsBeforeEos,
                    maxSteps = p.maxSteps,
                    chunkFrames = p.chunkFrames,
                    seed = p.seed,
                ) { pcm, chunkIdx, chunkTotal ->
                    if (activeTrack !== track) return@nativeStreamSynthesize false
                    _state.value = SynthesisUiState.Streaming(chunkIdx, chunkTotal, totalSamples)
                    var written = 0
                    while (written < pcm.size && activeTrack === track) {
                        val n = track.write(pcm, written, pcm.size - written, AudioTrack.WRITE_BLOCKING)
                        if (n <= 0) return@nativeStreamSynthesize false
                        written += n
                    }
                    totalSamples += pcm.size
                    activeTrack === track
                }

                val parsed = parseGenStats(statsJson)
                if (parsed.first != null) {
                    _lastStats.value = parsed.first
                    _state.value = SynthesisUiState.Idle
                    onFinished?.invoke(parsed.first)
                } else {
                    _state.value = SynthesisUiState.Error(parsed.second ?: "خطا در تولید گفتار با Pokka Mini")
                    onFinished?.invoke(null)
                }
            } catch (e: Throwable) {
                _state.value = SynthesisUiState.Error(e.message ?: "خطا در پخش صوت استریم")
                onFinished?.invoke(null)
            } finally {
                if (activeTrack === track) activeTrack = null
                runCatching {
                    track.stop()
                    track.release()
                }
            }
        }
        return true
    }

    suspend fun synthesizeToTempWav(
        processedText: String,
        voicePreset: PokkaVoicePreset,
        settings: PokkaSettings,
    ): Result<Pair<File, PokkaGenStats>> = withContext(Dispatchers.IO) {
        val handle = nativeHandle
        if (handle == 0L) {
            return@withContext Result.failure(IllegalStateException("موتور Pokka Mini هنوز آماده نیست."))
        }
        if (processedText.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("متن ورودی خالی است."))
        }

        stopAll()
        val p = settings.parameters
        val tempDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val tempFile = File(tempDir, "pokka_${System.currentTimeMillis()}.wav")
        _state.value = SynthesisUiState.SynthesizingFile(1, 1)

        try {
            var writerOpen = true
            val statsJson = WavWriter(tempFile, SAMPLE_RATE_HZ, 1).use { writer ->
                PokkaNative.nativeStreamSynthesize(
                    handle = handle,
                    text = processedText,
                    lang = voicePreset.lang,
                    variety = voicePreset.variety,
                    voiceId = voicePreset.id,
                    temp = p.temp,
                    eosThreshold = p.eosThreshold,
                    stepsAfterEos = p.stepsAfterEos,
                    minStepsBeforeEos = p.minStepsBeforeEos,
                    maxSteps = p.maxSteps,
                    chunkFrames = p.chunkFrames,
                    seed = p.seed,
                ) { pcm, chunkIdx, chunkTotal ->
                    _state.value = SynthesisUiState.SynthesizingFile(chunkIdx, chunkTotal)
                    if (writerOpen) {
                        writer.writeSamples(pcm)
                    }
                    true
                }
            }
            writerOpen = false

            val (stats, errMsg) = parseGenStats(statsJson)
            if (stats != null && tempFile.exists() && tempFile.length() > 44L) {
                _lastStats.value = stats
                _state.value = SynthesisUiState.Idle
                Result.success(tempFile to stats)
            } else {
                tempFile.delete()
                val msg = errMsg ?: "فایل صوتی تولید شده خالی است."
                _state.value = SynthesisUiState.Error(msg)
                Result.failure(IllegalStateException(msg))
            }
        } catch (e: Throwable) {
            tempFile.delete()
            val msg = e.message ?: "خطا در تولید فایل WAV با Pokka Mini"
            _state.value = SynthesisUiState.Error(msg)
            Result.failure(IllegalStateException(msg))
        }
    }

    private fun parseGenStats(jsonStr: String): Pair<PokkaGenStats?, String?> {
        return runCatching {
            val obj = JSONObject(jsonStr)
            if (!obj.optBoolean("ok", false)) {
                return@runCatching null to obj.optString("error", "خطای ناشناخته در موتور Pokka")
            }
            PokkaGenStats(
                steps = obj.optInt("steps", 0),
                samples = obj.optInt("samples", 0),
                durationS = obj.optDouble("duration_s", 0.0),
                ttfaMs = obj.optDouble("ttfa_ms", 0.0),
                totalMs = obj.optDouble("total_ms", 0.0),
                rtf = obj.optDouble("rtf", 0.0),
                cancelled = obj.optBoolean("cancelled", false),
            ) to null
        }.getOrElse { null to it.message }
    }

    fun playSavedFile(uriString: String, fileName: String) {
        stopAll()
        runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build(),
                )
                setDataSource(context, Uri.parse(uriString))
                setOnCompletionListener {
                    _state.value = SynthesisUiState.Idle
                    release()
                    mediaPlayer = null
                }
                setOnErrorListener { _, _, _ ->
                    _state.value = SynthesisUiState.Error("خطا در پخش فایل صوتی.")
                    release()
                    mediaPlayer = null
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
            _state.value = SynthesisUiState.PlayingFile(fileName)
        }.onFailure {
            _state.value = SynthesisUiState.Error("فایل صوتی یافت نشد یا قابل پخش نیست.")
        }
    }

    fun stopAll() {
        val h = nativeHandle
        if (h != 0L) {
            PokkaNative.nativeCancel(h)
        }
        activeTrack = null
        activeJob?.cancel()
        activeJob = null
        mediaPlayer?.runCatching {
            if (isPlaying) stop()
            release()
        }
        mediaPlayer = null
        _state.value = SynthesisUiState.Idle
    }

    fun clearError() {
        if (_state.value is SynthesisUiState.Error) {
            _state.value = SynthesisUiState.Idle
        }
    }

    fun release() {
        stopAll()
        val h = nativeHandle
        nativeHandle = 0L
        if (h != 0L) {
            PokkaNative.nativeRelease(h)
        }
    }
}
