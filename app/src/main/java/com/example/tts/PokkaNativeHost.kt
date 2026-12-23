package com.example.tts

import android.content.Context
import com.example.data.PokkaRuntimeInfo
import com.example.data.PokkaVoicePreset
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock as withJavaLock

/**
 * Process-wide singleton hosting the single native Pokka Mini Q8 engine instance
 * (`libpokka_jni.so`). Shared safely between the in-app UI ([PokkaTtsEngine]) and
 * Android's system TTS service ([PokkaTtsService]) so the 126 MB model is unpacked
 * and loaded into RAM only once, and synthesis requests are serialized cleanly.
 */
object PokkaNativeHost {

    const val SAMPLE_RATE_HZ = 24_000
    const val DEFAULT_VOICE_ID = "fa"

    private val initMutex = Mutex()
    private val synthesisLock = ReentrantLock(true) // fair FIFO queue
    private val runIdCounter = AtomicLong(0L)

    @Volatile
    private var nativeHandle: Long = 0L

    @Volatile
    private var cachedRuntimeInfo: PokkaRuntimeInfo? = null

    @Volatile
    private var cachedVoices: List<PokkaVoicePreset>? = null

    @Volatile
    private var activeRunId: Long = 0L

    private val cancelledLock = Any()
    private val cancelledRuns = HashSet<Long>()

    fun bundleDir(context: Context): File =
        PokkaBundleManager(context.applicationContext).bundleDir

    fun currentHandle(): Long = nativeHandle

    fun currentRuntimeInfo(): PokkaRuntimeInfo? = cachedRuntimeInfo

    suspend fun ensureInitialized(
        context: Context,
        onUnpackProgress: ((Float, String) -> Unit)? = null,
        onLoadingWeights: (() -> Unit)? = null,
    ): Pair<Long, PokkaRuntimeInfo> = initMutex.withLock {
        val existingHandle = nativeHandle
        val existingInfo = cachedRuntimeInfo
        if (existingHandle != 0L && existingInfo != null) {
            return@withLock existingHandle to existingInfo
        }

        val appCtx = context.applicationContext
        val bundleManager = PokkaBundleManager(appCtx)
        val dir = bundleManager.ensureUnpacked { progress, fileName ->
            onUnpackProgress?.invoke(progress, fileName)
        }

        onLoadingWeights?.invoke()

        val handle = PokkaNative.nativeInit(dir.absolutePath)
        if (handle == 0L) {
            error("راه‌اندازی موتور بومی Pokka Mini ناموفق بود.")
        }

        val info = parseRuntimeInfo(PokkaNative.nativeGetInfoJson(handle))
        nativeHandle = handle
        cachedRuntimeInfo = info
        handle to info
    }

    fun ensureInitializedBlocking(context: Context): Pair<Long, PokkaRuntimeInfo> =
        runBlocking { ensureInitialized(context) }

    fun normalize(text: String, voicePreset: PokkaVoicePreset): String {
        val h = nativeHandle
        if (h == 0L || text.isBlank()) return text
        return runCatching {
            PokkaNative.nativeNormalize(h, voicePreset.lang, voicePreset.variety, text)
        }.getOrDefault(text)
    }

    /**
     * Reserve a unique synthesis run token before entering [runSerializedSynthesis].
     */
    fun nextRunId(): Long = runIdCounter.incrementAndGet()

    /**
     * Requests cancellation for a specific synthesis run. Safe to call even if the run
     * is currently waiting in the queue or already finished.
     */
    fun cancelRun(runId: Long) {
        if (runId <= 0L) return
        synchronized(cancelledLock) {
            cancelledRuns.add(runId)
        }
        val h = nativeHandle
        if (h != 0L && activeRunId == runId) {
            PokkaNative.nativeCancel(h)
        }
    }

    fun isRunCancelled(runId: Long): Boolean = synchronized(cancelledLock) {
        cancelledRuns.contains(runId)
    }

    /**
     * Executes [block] exclusively on the native Pokka model under a fair FIFO lock.
     * Returns null immediately if [runId] was cancelled while waiting in the queue.
     */
    fun <T> runSerializedSynthesis(
        runId: Long,
        block: (handle: Long) -> T,
    ): T? {
        return try {
            synthesisLock.withJavaLock {
                if (isRunCancelled(runId)) return null
                val handle = nativeHandle
                if (handle == 0L) return null
                activeRunId = runId
                try {
                    block(handle)
                } finally {
                    if (activeRunId == runId) {
                        activeRunId = 0L
                    }
                }
            }
        } finally {
            synchronized(cancelledLock) {
                cancelledRuns.remove(runId)
            }
        }
    }

    fun loadVoices(context: Context): List<PokkaVoicePreset> {
        cachedVoices?.let { return it }
        synchronized(this) {
            cachedVoices?.let { return it }
            val loaded = runCatching {
                val raw = context.applicationContext.assets
                    .open("${PokkaBundleManager.ASSET_ROOT}/voices/voices.json")
                    .bufferedReader().use { it.readText() }
                val root = JSONObject(raw)
                val array = root.getJSONArray("voices")
                buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.getJSONObject(i)
                        add(
                            PokkaVoicePreset(
                                id = obj.getString("id"),
                                displayName = obj.getString("name"),
                                lang = obj.getString("lang"),
                                variety = obj.optString("variety", ""),
                                gender = obj.optString("gender", ""),
                                source = obj.optString("source", ""),
                                license = obj.optString("license", ""),
                                presetFile = obj.optString("preset_file", ""),
                                sizeBytes = obj.optInt("size_bytes", 0),
                                voiceFrames = obj.optInt("voice_frames", 63),
                            ),
                        )
                    }
                }.sortedByDescending { if (it.id == DEFAULT_VOICE_ID) 2 else if (it.lang == "en") 1 else 0 }
            }.getOrDefault(listOf(defaultPersianVoice()))
            cachedVoices = loaded
            return loaded
        }
    }

    fun defaultPersianVoice(): PokkaVoicePreset = PokkaVoicePreset(
        id = DEFAULT_VOICE_ID,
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

    fun toLocale(voice: PokkaVoicePreset): Locale {
        return when {
            voice.id == "fa" || voice.lang == "fa" -> Locale("fa", "IR")
            voice.variety == "en-US" -> Locale.US
            voice.variety == "en-GB" -> Locale.UK
            voice.variety == "en-AU" -> Locale("en", "AU")
            voice.lang == "fr" -> Locale.FRANCE
            voice.lang == "de" -> Locale.GERMANY
            voice.lang == "es" -> Locale("es", "ES")
            voice.lang == "it" -> Locale.ITALY
            voice.lang == "pt" -> Locale("pt", "BR")
            voice.lang == "ru" -> Locale("ru", "RU")
            voice.lang == "ar" -> Locale("ar", "SA")
            voice.lang == "zh" -> Locale.SIMPLIFIED_CHINESE
            voice.lang == "ja" -> Locale.JAPAN
            voice.lang == "ko" -> Locale.KOREA
            voice.lang == "hi" -> Locale("hi", "IN")
            voice.lang == "cs" -> Locale("cs", "CZ")
            voice.lang == "uk" -> Locale("uk", "UA")
            else -> Locale(voice.lang)
        }
    }

    /**
     * Converts either ISO-3 (e.g. "fas", "eng") or ISO-2 (e.g. "fa", "en") language
     * tags from Android's TextToSpeechService APIs to Pokka's ISO-2 language code.
     */
    fun canonicalLang(rawLang: String?): String {
        val code = rawLang?.trim()?.lowercase(Locale.US).orEmpty()
        return when (code) {
            "fa", "fas", "per" -> "fa"
            "en", "eng" -> "en"
            "fr", "fra", "fre" -> "fr"
            "de", "deu", "ger" -> "de"
            "es", "spa" -> "es"
            "it", "ita" -> "it"
            "pt", "por" -> "pt"
            "ru", "rus" -> "ru"
            "ar", "ara" -> "ar"
            "zh", "zho", "chi", "cmn" -> "zh"
            "ja", "jpn" -> "ja"
            "ko", "kor" -> "ko"
            "hi", "hin" -> "hi"
            "cs", "ces", "cze" -> "cs"
            "uk", "ukr" -> "uk"
            else -> code
        }
    }

    fun canonicalCountry(rawCountry: String?): String {
        val code = rawCountry?.trim()?.uppercase(Locale.US).orEmpty()
        return when (code) {
            "IR", "IRN" -> "IR"
            "US", "USA" -> "US"
            "GB", "GBR", "UK" -> "GB"
            "AU", "AUS" -> "AU"
            "FR", "FRA" -> "FR"
            "DE", "DEU" -> "DE"
            "ES", "ESP" -> "ES"
            "IT", "ITA" -> "IT"
            "BR", "BRA" -> "BR"
            "PT", "PRT" -> "PT"
            "RU", "RUS" -> "RU"
            "CN", "CHN" -> "CN"
            "JP", "JPN" -> "JP"
            "KR", "KOR" -> "KR"
            "IN", "IND" -> "IN"
            "CZ", "CZE" -> "CZ"
            "UA", "UKR" -> "UA"
            else -> code
        }
    }

    fun resolveVoice(
        context: Context,
        voiceName: String?,
        lang: String?,
        country: String?,
        preferredVoiceId: String = DEFAULT_VOICE_ID,
    ): PokkaVoicePreset {
        val voices = loadVoices(context)
        if (!voiceName.isNullOrBlank()) {
            voices.firstOrNull { it.id == voiceName }?.let { return it }
        }
        val cLang = canonicalLang(lang)
        val cCountry = canonicalCountry(country)
        if (cLang == "fa") {
            return voices.firstOrNull { it.id == DEFAULT_VOICE_ID } ?: defaultPersianVoice()
        }
        if (cLang.isNotBlank()) {
            if (cCountry.isNotBlank()) {
                val exactVariety = "$cLang-$cCountry"
                voices.firstOrNull { it.variety.equals(exactVariety, ignoreCase = true) }?.let { return it }
            }
            if (cLang == "en") {
                voices.firstOrNull { it.id == "en-us-f" }?.let { return it }
            }
            voices.firstOrNull { it.lang == cLang }?.let { return it }
        }
        return voices.firstOrNull { it.id == preferredVoiceId }
            ?: voices.firstOrNull { it.id == DEFAULT_VOICE_ID }
            ?: defaultPersianVoice()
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
}
