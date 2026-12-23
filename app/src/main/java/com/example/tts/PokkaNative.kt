package com.example.tts

fun interface PokkaPcmCallback {
    /**
     * Invoked from native Rust inference thread with 24 kHz mono PCM 16-bit samples.
     * Return false to cancel synthesis immediately.
     */
    fun onPcmChunk(pcm: ShortArray, chunkIndex: Int, chunkTotal: Int): Boolean
}

object PokkaNative {
    init {
        System.loadLibrary("pokka_jni")
    }

    external fun nativeInit(bundleDir: String): Long

    external fun nativeRelease(handle: Long)

    external fun nativeCancel(handle: Long)

    external fun nativeGetInfoJson(handle: Long): String

    external fun nativeHasMimiEncoder(handle: Long): Boolean

    external fun nativeDetectLanguage(text: String): String

    external fun nativeNormalize(
        handle: Long,
        lang: String,
        variety: String,
        text: String,
    ): String

    external fun nativeStreamSynthesize(
        handle: Long,
        text: String,
        lang: String,
        variety: String,
        voiceId: String,
        temp: Float,
        eosThreshold: Float,
        stepsAfterEos: Int,
        minStepsBeforeEos: Int,
        maxSteps: Int,
        chunkFrames: Int,
        seed: Long,
        callback: PokkaPcmCallback,
    ): String

    external fun nativeEncodeVoiceWav(
        handle: Long,
        pcmSamples: FloatArray,
        outSafetensorsPath: String,
    ): Boolean
}
