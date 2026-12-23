package com.example.data

enum class AppThemeMode(val storageKey: String, val labelFa: String) {
    LIGHT("light", "آفتابی گرم"),
    DARK("dark", "شبِ آرام"),
    HIGH_CONTRAST("high_contrast", "کنتراست بالا"),
    SYSTEM("system", "پیرو سیستم");

    companion object {
        fun fromKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.storageKey == key } ?: LIGHT
    }
}

enum class OutputMode(val storageKey: String, val labelFa: String) {
    STREAM("stream", "پخش زنده (استریم)"),
    FILE("file", "ذخیره فایل WAV");

    companion object {
        fun fromKey(key: String?): OutputMode =
            entries.firstOrNull { it.storageKey == key } ?: STREAM
    }
}

/**
 * Exact runtime synthesis parameters exposed by official pokka-core GenParams
 * and pokka-mini-1.0-q8/config.json.
 */
data class PokkaParameters(
    val temp: Float = 0.30f,
    val eosThreshold: Float = -4.0f,
    val stepsAfterEos: Int = 2,
    val minStepsBeforeEos: Int = 6,
    val maxSteps: Int = 300,
    val chunkFrames: Int = 4,
    val seed: Long = 470L,
    // Client-side AudioTrack playback speed (does not alter model WAV generation)
    val playbackSpeed: Float = 1.0f,
)

data class PokkaSettings(
    val selectedVoiceId: String = "fa",
    val parameters: PokkaParameters = PokkaParameters(),
    val outputMode: OutputMode = OutputMode.STREAM,
    val defaultSaveTreeUri: String? = null,
    val defaultSaveDisplayName: String = "پوشه داخلی برنامه (Music/PokkaAva)",
    val filenamePrefix: String = "pokka_mini_fa",
    val stripEmojisAndSymbols: Boolean = true,
    val normalizePersianDigits: Boolean = true,
    val dictionaryEnabled: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.LIGHT,
)

data class PokkaVoicePreset(
    val id: String,
    val displayName: String,
    val lang: String,
    val variety: String,
    val gender: String,
    val source: String,
    val license: String,
    val presetFile: String,
    val sizeBytes: Int,
    val voiceFrames: Int,
) {
    val isDefaultPersian: Boolean get() = id == "fa"
    val languageVarietyOpt: String get() = variety
    val displayTitleFa: String
        get() = when (id) {
            "fa" -> "فارسی — زن (Mana-TTS)"
            "en-us-f" -> "انگلیسی آمریکا — زن (Kyutai 3973)"
            "en-us-f2" -> "انگلیسی آمریکا — زن ۲ (VCTK)"
            "en-us-m" -> "انگلیسی آمریکا — مرد (LibriSpeech)"
            "en-us-m2" -> "انگلیسی آمریکا — مرد ۲ (VCTK)"
            "en-gb-f" -> "انگلیسی بریتانیا — زن (VCTK)"
            "en-gb-m" -> "انگلیسی بریتانیا — مرد (VCTK)"
            "en-au-m" -> "انگلیسی استرالیا — مرد"
            "ar" -> "عربی — زن (FLEURS-R)"
            "fr" -> "فرانسوی"
            "de" -> "آلمانی"
            "es" -> "اسپانیایی — زن"
            "es-m" -> "اسپانیایی — مرد"
            "it" -> "ایتالیایی"
            "pt" -> "پرتغالی"
            "ru" -> "روسی — مرد"
            "ru-f" -> "روسی — زن"
            "zh" -> "چینی ماندارین — زن"
            "ja" -> "ژاپنی — مرد"
            "ja-f" -> "ژاپنی — زن"
            "ko" -> "کره‌ای — مرد"
            "ko-f" -> "کره‌ای — زن"
            "hi" -> "هندی — زن"
            "hi-m" -> "هندی — مرد"
            "cs" -> "چکی — زن"
            "uk" -> "اوکراینی — زن"
            else -> displayName
        }
}

data class BundledFileInfo(
    val relativePath: String,
    val roleFa: String,
    val sizeLabel: String,
    val present: Boolean,
)

data class PokkaRuntimeInfo(
    val version: String = "pokka-mini-1.0-q8",
    val sampleRateHz: Int = 24_000,
    val voicesCount: Int = 30,
    val hasMimiEncoder: Boolean = false,
    val dModel: Int = 640,
    val numLayers: Int = 12,
    val flowDim: Int = 768,
    val flowDepth: Int = 6,
    val cfgCoef: Float = 1.0f,
    val lsdDecodeSteps: Int = 1,
)

data class PokkaGenStats(
    val steps: Int = 0,
    val samples: Int = 0,
    val durationS: Double = 0.0,
    val ttfaMs: Double = 0.0,
    val totalMs: Double = 0.0,
    val rtf: Double = 0.0,
    val cancelled: Boolean = false,
)

data class SamplePrompt(
    val id: String,
    val titleFa: String,
    val text: String,
    val voiceId: String = "fa",
)

val DefaultSamplePrompts = listOf(
    SamplePrompt(
        id = "welcome",
        titleFa = "خوش‌آمدگویی فارسی",
        text = "سلام! این صدا مستقیماً با موتور رسمی پوکا مینی روی گوشی شما و بدون نیاز به اینترنت تولید می‌شود.",
        voiceId = "fa",
    ),
    SamplePrompt(
        id = "news",
        titleFa = "متن خبری",
        text = "موتور متن‌بازی که هم‌اکنون در حال شنیدن آن هستید، با نرخ نمونه‌برداری ۲۴ هزار هرتز و به صورت کاملاً آفلاین اجرا می‌شود.",
        voiceId = "fa",
    ),
    SamplePrompt(
        id = "poetry",
        titleFa = "ادبی و شعر",
        text = "چو بستی در به روی من به کوی صبر رو کردم، چو درمانم نبخشیدی به درد خویش خو کردم.",
        voiceId = "fa",
    ),
    SamplePrompt(
        id = "en_sample",
        titleFa = "نمونه انگلیسی",
        text = "Hello! Pokka Mini Q8 is running natively on device with zero downloads required.",
        voiceId = "en-us-f",
    ),
)
