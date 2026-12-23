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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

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
 * In-app playback & WAV export facade backed by the shared [PokkaNativeHost]
 * singleton (pure-Rust pokka-core runtime + embedded pokka-mini-q8 assets).
 */
class PokkaTtsEngine(private val context: Context) {

    companion object {
        const val SAMPLE_RATE_HZ = PokkaNativeHost.SAMPLE_RATE_HZ
        private const val PCM_QUEUE_CAPACITY = 32
        private const val QUEUE_POLL_TIMEOUT_MS = 50L
        private const val MAX_DRAIN_WAIT_MS = 900L
    }

    private sealed interface PcmQueueItem {
        data class Audio(
            val samples: ShortArray,
            val chunkIndex: Int,
            val chunkTotal: Int,
        ) : PcmQueueItem

        data object EndOfStream : PcmQueueItem
    }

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
    private var activeTrack: AudioTrack? = null

    @Volatile
    private var activePlaybackAborted: AtomicBoolean? = null

    @Volatile
    private var currentRunId: Long = 0L

    private var mediaPlayer: MediaPlayer? = null
    private var activeJob: Job? = null

    val bundleDir: File get() = PokkaNativeHost.bundleDir(context)

    init {
        initializeNativeEngine()
    }

    private fun initializeNativeEngine() {
        engineScope.launch {
            runCatching {
                val (_, info) = PokkaNativeHost.ensureInitialized(
                    context = context,
                    onUnpackProgress = { progress, fileName ->
                        _engineAvailability.value = EngineAvailability.Unpacking(progress, fileName)
                        val pct = (progress * 100).toInt().coerceIn(0, 100)
                        _activeEngineLabel.value = "آماده‌سازی آفلاین مدل: $pct٪ ($fileName)"
                    },
                    onLoadingWeights = {
                        _engineAvailability.value = EngineAvailability.LoadingWeights
                        _activeEngineLabel.value = "در حال بارگذاری وزن‌های Q8 و ۳۰ صدا در حافظه…"
                    },
                )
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

    fun normalizeWithPokkaFrontend(text: String, voicePreset: PokkaVoicePreset): String =
        PokkaNativeHost.normalize(text, voicePreset)

    fun streamSpeak(
        processedText: String,
        voicePreset: PokkaVoicePreset,
        settings: PokkaSettings,
        onFinished: ((PokkaGenStats?) -> Unit)? = null,
    ): Boolean {
        if (PokkaNativeHost.currentHandle() == 0L) {
            _state.value = SynthesisUiState.Error("موتور Pokka Mini هنوز در حال آماده‌سازی است.")
            return false
        }
        if (processedText.isBlank()) return false

        stopAll()
        val runId = PokkaNativeHost.nextRunId()
        currentRunId = runId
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

            val playbackAborted = AtomicBoolean(false)
            val pcmQueue = LinkedBlockingQueue<PcmQueueItem>(PCM_QUEUE_CAPACITY)
            activeTrack = track
            activePlaybackAborted = playbackAborted
            var totalSamples = 0L
            _state.value = SynthesisUiState.Streaming(1, 1, 0L)

            fun shouldAbort(): Boolean =
                playbackAborted.get() || activeTrack !== track || PokkaNativeHost.isRunCancelled(runId)

            var consumerJob: Job? = null
            try {
                track.play()
                consumerJob = launch(Dispatchers.IO) {
                    var reachedEndOfStream = false
                    while (!shouldAbort()) {
                        val item = pcmQueue.poll(QUEUE_POLL_TIMEOUT_MS, TimeUnit.MILLISECONDS) ?: continue
                        when (item) {
                            PcmQueueItem.EndOfStream -> {
                                reachedEndOfStream = true
                                break
                            }
                            is PcmQueueItem.Audio -> {
                                _state.value = SynthesisUiState.Streaming(
                                    item.chunkIndex,
                                    item.chunkTotal,
                                    totalSamples,
                                )
                                var written = 0
                                val pcm = item.samples
                                while (written < pcm.size && !shouldAbort()) {
                                    val n = runCatching {
                                        track.write(
                                            pcm,
                                            written,
                                            pcm.size - written,
                                            AudioTrack.WRITE_BLOCKING,
                                        )
                                    }.getOrDefault(-1)
                                    if (n <= 0) {
                                        playbackAborted.set(true)
                                        break
                                    }
                                    written += n
                                }
                                totalSamples += written
                            }
                        }
                    }

                    // Let the final buffered audio drain naturally on normal completion.
                    if (reachedEndOfStream && !shouldAbort() && totalSamples > 0L) {
                        runCatching { track.stop() }
                        val deadlineMs = System.currentTimeMillis() + MAX_DRAIN_WAIT_MS
                        while (!shouldAbort() && System.currentTimeMillis() < deadlineMs) {
                            val playedFrames = runCatching {
                                track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                            }.getOrDefault(totalSamples)
                            if (playedFrames >= totalSamples) break
                            delay(20L)
                        }
                    }
                }

                val statsJson = PokkaNativeHost.runSerializedSynthesis(runId) { handle ->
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
                        if (shouldAbort()) return@nativeStreamSynthesize false
                        val item = PcmQueueItem.Audio(pcm, chunkIdx, chunkTotal)
                        while (!shouldAbort()) {
                            if (pcmQueue.offer(item, QUEUE_POLL_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                                return@nativeStreamSynthesize true
                            }
                        }
                        false
                    }
                }

                if (statsJson == null || PokkaNativeHost.isRunCancelled(runId)) {
                    playbackAborted.set(true)
                    consumerJob.join()
                    if (currentRunId == runId) _state.value = SynthesisUiState.Idle
                    onFinished?.invoke(null)
                    return@launch
                }

                val parsed = parseGenStats(statsJson)
                if (parsed.first != null) {
                    // Signal consumer to drain remaining queued chunks after releasing native lock.
                    while (!shouldAbort()) {
                        if (pcmQueue.offer(PcmQueueItem.EndOfStream, QUEUE_POLL_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                            break
                        }
                    }
                    consumerJob.join()
                    _lastStats.value = parsed.first
                    if (currentRunId == runId) _state.value = SynthesisUiState.Idle
                    onFinished?.invoke(parsed.first)
                } else {
                    playbackAborted.set(true)
                    consumerJob.join()
                    if (currentRunId == runId) {
                        _state.value = SynthesisUiState.Error(parsed.second ?: "خطا در تولید گفتار با Pokka Mini")
                    }
                    onFinished?.invoke(null)
                }
            } catch (e: Throwable) {
                playbackAborted.set(true)
                if (!PokkaNativeHost.isRunCancelled(runId) && currentRunId == runId) {
                    _state.value = SynthesisUiState.Error(e.message ?: "خطا در پخش صوت استریم")
                }
                onFinished?.invoke(null)
            } finally {
                withContext(NonCancellable) {
                    playbackAborted.set(true)
                    consumerJob?.cancel()
                    consumerJob?.join()
                    if (activePlaybackAborted === playbackAborted) activePlaybackAborted = null
                    if (activeTrack === track) activeTrack = null
                    runCatching {
                        track.stop()
                        track.release()
                    }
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
        if (PokkaNativeHost.currentHandle() == 0L) {
            return@withContext Result.failure(IllegalStateException("موتور Pokka Mini هنوز آماده نیست."))
        }
        if (processedText.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("متن ورودی خالی است."))
        }

        stopAll()
        val runId = PokkaNativeHost.nextRunId()
        currentRunId = runId
        val p = settings.parameters
        val tempDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val tempFile = File(tempDir, "pokka_${System.currentTimeMillis()}.wav")
        _state.value = SynthesisUiState.SynthesizingFile(1, 1)

        try {
            var writerOpen = true
            val statsJson = WavWriter(tempFile, SAMPLE_RATE_HZ, 1).use { writer ->
                PokkaNativeHost.runSerializedSynthesis(runId) { handle ->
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
                        if (PokkaNativeHost.isRunCancelled(runId)) return@nativeStreamSynthesize false
                        _state.value = SynthesisUiState.SynthesizingFile(chunkIdx, chunkTotal)
                        if (writerOpen) {
                            writer.writeSamples(pcm)
                        }
                        !PokkaNativeHost.isRunCancelled(runId)
                    }
                }
            }
            writerOpen = false

            if (statsJson == null || PokkaNativeHost.isRunCancelled(runId)) {
                tempFile.delete()
                if (currentRunId == runId) _state.value = SynthesisUiState.Idle
                return@withContext Result.failure(IllegalStateException("تولید فایل متوقف شد."))
            }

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
        val runId = currentRunId
        if (runId != 0L) {
            PokkaNativeHost.cancelRun(runId)
        }
        activePlaybackAborted?.set(true)
        activePlaybackAborted = null
        val track = activeTrack
        activeTrack = null
        track?.runCatching {
            pause()
            flush()
        }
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
        // Keep shared PokkaNativeHost alive so PokkaTtsService and fast re-entry stay warm.
        stopAll()
    }
}
