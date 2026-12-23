package com.example.tts

import android.media.AudioFormat
import android.speech.tts.SynthesisCallback
import android.speech.tts.SynthesisRequest
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeechService
import android.speech.tts.Voice
import com.example.data.PokkaSettings
import com.example.data.SettingsDataStore
import com.example.data.local.AppDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import java.util.Locale

/**
 * Standard Android [TextToSpeechService] exposing the real offline Pokka Mini Q8
 * engine ([PokkaNativeHost] / `libpokka_jni.so`) so other apps on the device can
 * select "پوکا آوا" as Android's default system TTS engine.
 */
class PokkaTtsService : TextToSpeechService() {

    private lateinit var settingsStore: SettingsDataStore

    @Volatile
    private var activeRunId: Long = 0L

    @Volatile
    private var currentLocale: Locale = Locale("fa", "IR")

    override fun onCreate() {
        super.onCreate()
        settingsStore = SettingsDataStore(applicationContext)
    }

    override fun onIsLanguageAvailable(lang: String?, country: String?, variant: String?): Int {
        val cLang = PokkaNativeHost.canonicalLang(lang)
        val cCountry = PokkaNativeHost.canonicalCountry(country)
        val voices = PokkaNativeHost.loadVoices(applicationContext)

        val langMatches = voices.filter { it.lang == cLang }
        if (langMatches.isEmpty()) {
            return TextToSpeech.LANG_NOT_SUPPORTED
        }

        if (cCountry.isBlank()) {
            return TextToSpeech.LANG_AVAILABLE
        }

        if (cLang == "fa" && cCountry == "IR") {
            return TextToSpeech.LANG_COUNTRY_AVAILABLE
        }

        val variety = "$cLang-$cCountry"
        val countryMatch = langMatches.any { it.variety.equals(variety, ignoreCase = true) }
        return if (countryMatch) {
            TextToSpeech.LANG_COUNTRY_AVAILABLE
        } else {
            TextToSpeech.LANG_AVAILABLE
        }
    }

    override fun onGetLanguage(): Array<String> {
        val loc = currentLocale
        val iso3Lang = runCatching { loc.isO3Language }.getOrDefault("fas").ifBlank { "fas" }
        val iso3Country = runCatching { loc.isO3Country }.getOrDefault("IRN").ifBlank { "IRN" }
        return arrayOf(iso3Lang, iso3Country, "")
    }

    override fun onLoadLanguage(lang: String?, country: String?, variant: String?): Int {
        val availability = onIsLanguageAvailable(lang, country, variant)
        if (availability >= TextToSpeech.LANG_AVAILABLE) {
            val cLang = PokkaNativeHost.canonicalLang(lang)
            val cCountry = PokkaNativeHost.canonicalCountry(country)
            currentLocale = if (cCountry.isNotBlank()) Locale(cLang, cCountry) else {
                val voice = PokkaNativeHost.resolveVoice(applicationContext, null, cLang, null)
                PokkaNativeHost.toLocale(voice)
            }
        }
        return availability
    }

    override fun onGetVoices(): MutableList<Voice> {
        val voices = PokkaNativeHost.loadVoices(applicationContext)
        return voices.map { preset ->
            Voice(
                preset.id,
                PokkaNativeHost.toLocale(preset),
                Voice.QUALITY_VERY_HIGH,
                Voice.LATENCY_NORMAL,
                false, // 100% offline, zero network connection required
                emptySet(),
            )
        }.toMutableList()
    }

    override fun onIsValidVoiceName(voiceName: String?): Int {
        if (voiceName.isNullOrBlank()) return TextToSpeech.ERROR
        val exists = PokkaNativeHost.loadVoices(applicationContext).any { it.id == voiceName }
        return if (exists) TextToSpeech.SUCCESS else TextToSpeech.ERROR
    }

    override fun onLoadVoice(voiceName: String?): Int {
        if (voiceName.isNullOrBlank()) return TextToSpeech.ERROR
        val preset = PokkaNativeHost.loadVoices(applicationContext).firstOrNull { it.id == voiceName }
            ?: return TextToSpeech.ERROR
        currentLocale = PokkaNativeHost.toLocale(preset)
        return TextToSpeech.SUCCESS
    }

    override fun onGetDefaultVoiceNameFor(lang: String?, country: String?, variant: String?): String {
        val resolved = PokkaNativeHost.resolveVoice(applicationContext, null, lang, country)
        return resolved.id
    }

    override fun onStop() {
        val runId = activeRunId
        if (runId != 0L) {
            PokkaNativeHost.cancelRun(runId)
        }
    }

    override fun onSynthesizeText(request: SynthesisRequest?, callback: SynthesisCallback?) {
        if (request == null || callback == null) {
            callback?.error(TextToSpeech.ERROR_INVALID_REQUEST)
            return
        }

        val rawText = request.charSequenceText?.toString().orEmpty().trim()
        if (rawText.isEmpty()) {
            callback.start(PokkaNativeHost.SAMPLE_RATE_HZ, AudioFormat.ENCODING_PCM_16BIT, 1)
            callback.done()
            return
        }

        val runId = PokkaNativeHost.nextRunId()
        activeRunId = runId

        try {
            val settings = runCatching {
                runBlocking { settingsStore.settingsFlow.first() }
            }.getOrDefault(PokkaSettings())

            val dictionaryEntries = runCatching {
                if (!settings.dictionaryEnabled) {
                    emptyList()
                } else {
                    runBlocking {
                        AppDatabase.getInstance(applicationContext).appDao().getAllPronunciationsOnce()
                    }
                }
            }.getOrDefault(emptyList())

            val processedText = PersianTextProcessor.preprocess(
                rawText = rawText,
                stripEmojis = settings.stripEmojisAndSymbols,
                dictionaryEnabled = settings.dictionaryEnabled,
                dictionaryEntries = dictionaryEntries,
            )

            if (processedText.isBlank()) {
                callback.start(PokkaNativeHost.SAMPLE_RATE_HZ, AudioFormat.ENCODING_PCM_16BIT, 1)
                callback.done()
                return
            }

            if (PokkaNativeHost.isRunCancelled(runId)) {
                callback.done()
                return
            }

            // Initialize shared native Pokka Mini Q8 handle (unpacks once on very first run)
            runCatching {
                PokkaNativeHost.ensureInitializedBlocking(applicationContext)
            }.onFailure {
                callback.error(TextToSpeech.ERROR_NOT_INSTALLED_YET)
                return
            }

            if (PokkaNativeHost.isRunCancelled(runId)) {
                callback.done()
                return
            }

            val voice = PokkaNativeHost.resolveVoice(
                context = applicationContext,
                voiceName = request.voiceName,
                lang = request.language,
                country = request.country,
                preferredVoiceId = settings.selectedVoiceId,
            )
            currentLocale = PokkaNativeHost.toLocale(voice)

            val startStatus = callback.start(
                PokkaNativeHost.SAMPLE_RATE_HZ,
                AudioFormat.ENCODING_PCM_16BIT,
                1,
            )
            if (startStatus != TextToSpeech.SUCCESS) {
                if (!PokkaNativeHost.isRunCancelled(runId)) {
                    callback.error(TextToSpeech.ERROR_OUTPUT)
                }
                return
            }

            val maxChunkBytes = (callback.maxBufferSize.coerceAtLeast(2048)) and 1.inv() // even byte count for PCM16
            val p = settings.parameters
            var pcmBuffer = ByteArray(0)
            var synthError = false

            val statsJson = PokkaNativeHost.runSerializedSynthesis(runId) { handle ->
                PokkaNative.nativeStreamSynthesize(
                    handle = handle,
                    text = processedText,
                    lang = voice.lang,
                    variety = voice.variety,
                    voiceId = voice.id,
                    temp = p.temp,
                    eosThreshold = p.eosThreshold,
                    stepsAfterEos = p.stepsAfterEos,
                    minStepsBeforeEos = p.minStepsBeforeEos,
                    maxSteps = p.maxSteps,
                    chunkFrames = p.chunkFrames,
                    seed = p.seed,
                ) { pcm, _, _ ->
                    if (PokkaNativeHost.isRunCancelled(runId)) {
                        return@nativeStreamSynthesize false
                    }
                    val neededBytes = pcm.size * 2
                    if (pcmBuffer.size < neededBytes) {
                        pcmBuffer = ByteArray(neededBytes)
                    }
                    for (i in pcm.indices) {
                        val s = pcm[i].toInt()
                        pcmBuffer[i * 2] = (s and 0xFF).toByte()
                        pcmBuffer[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
                    }
                    var offset = 0
                    while (offset < neededBytes && !PokkaNativeHost.isRunCancelled(runId)) {
                        val writeLen = minOf(maxChunkBytes, neededBytes - offset)
                        val rc = callback.audioAvailable(pcmBuffer, offset, writeLen)
                        if (rc != TextToSpeech.SUCCESS) {
                            if (rc != TextToSpeech.STOPPED) {
                                synthError = true
                            }
                            return@nativeStreamSynthesize false
                        }
                        offset += writeLen
                    }
                    !PokkaNativeHost.isRunCancelled(runId)
                }
            }

            if (PokkaNativeHost.isRunCancelled(runId) || statsJson == null) {
                callback.done()
                return
            }

            val ok = runCatching {
                JSONObject(statsJson).optBoolean("ok", false)
            }.getOrDefault(false)

            if (synthError || !ok) {
                callback.error(TextToSpeech.ERROR_SYNTHESIS)
            } else {
                callback.done()
            }
        } catch (_: Throwable) {
            if (!PokkaNativeHost.isRunCancelled(runId)) {
                runCatching { callback.error(TextToSpeech.ERROR_SYNTHESIS) }
            }
        } finally {
            if (activeRunId == runId) {
                activeRunId = 0L
            }
        }
    }
}
