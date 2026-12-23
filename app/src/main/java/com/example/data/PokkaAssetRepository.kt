package com.example.data

import android.content.Context
import com.example.data.local.AppDao
import com.example.data.local.PronunciationEntryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

class PokkaAssetRepository(
    private val context: Context,
    private val appDao: AppDao,
) {
    private val assetRoot = "pokka-mini-q8"

    suspend fun loadVoices(): List<PokkaVoicePreset> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.assets.open("$assetRoot/voices/voices.json")
                .bufferedReader().use { it.readText() }
            val root = JSONObject(raw)
            val array = root.getJSONArray("voices")
            val parsed = buildList {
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
            }
            // Place Persian (fa) first for Persian-focused UX
            parsed.sortedByDescending { if (it.id == "fa") 2 else if (it.lang == "en") 1 else 0 }
        }.getOrDefault(emptyList())
    }

    suspend fun inspectBundledFiles(bundleDir: File): List<BundledFileInfo> =
        withContext(Dispatchers.IO) {
            val specs = listOf(
                Triple("model.safetensors", "وزن‌های Pokka Mini Q8 + وکودر Vocos Q8 (بدون Mimi)", "125.9 MB"),
                Triple("config.json", "پیکربندی رسمی pokka-mini-1.0-q8", "1.7 KB"),
                Triple("tokenizer-v5.json", "توکنایزر چندزبانه Pokka v5", "939 KB"),
                Triple("frontend-pin.json", "نسخه و هش دیکشنری‌های frontend", "21.5 KB"),
                Triple("voices/voices.json", "فهرست ۳۰ صدای رسمی داخلی", "19.2 KB"),
                Triple("voices/presets/fa.safetensors", "لتنت صدای فارسی Mana-TTS (CC0-1.0)", "8.4 KB"),
                Triple("assets/en_pos.bin.gz", "برچسب‌زن POS انگلیسی (pure-Rust)", "1.2 MB"),
                Triple("assets/en_us.json.gz", "فرهنگ تلفظ انگلیسی آمریکا", "1.3 MB"),
            )
            specs.map { (rel, role, size) ->
                val f = File(bundleDir, rel)
                BundledFileInfo(
                    relativePath = rel,
                    roleFa = role,
                    sizeLabel = size,
                    present = f.exists() && f.length() > 0L,
                )
            }
        }

    suspend fun seedDefaultPronunciationsIfEmpty() = withContext(Dispatchers.IO) {
        if (appDao.countPronunciations() > 0) return@withContext
        val starters = listOf(
            PronunciationEntryEntity(source = "Pokka", replacement = "پوکا", enabled = true),
            PronunciationEntryEntity(source = "TTS", replacement = "تی‌تی‌اس", enabled = true),
            PronunciationEntryEntity(source = "WAV", replacement = "وِیو", enabled = true),
            PronunciationEntryEntity(source = "API", replacement = "ای‌پی‌آی", enabled = true),
        )
        starters.forEach { appDao.insertPronunciation(it) }
    }
}
