package com.example.tts

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Unpacks the official pokka-mini-q8 bundle embedded inside APK assets
 * into app-private filesDir once, completely offline (zero network calls).
 */
class PokkaBundleManager(private val context: Context) {

    companion object {
        const val ASSET_ROOT = "pokka-mini-q8"
        const val EXPECTED_MODEL_BYTES = 131_976_892L
        private const val MARKER_FILE = ".bundle_ready_v3_q8"
        private val STALE_DECOMPRESSED_ASSETS = listOf(
            "assets/en_gb.json",
            "assets/en_pos.bin",
            "assets/en_us.json",
            "assets/fr_ipa.json",
            "assets/ru_stress.json",
            "assets/zh_phrases.json",
        )
    }

    val bundleDir: File
        get() = File(context.filesDir, ASSET_ROOT)

    fun isUnpacked(): Boolean {
        val marker = File(bundleDir, MARKER_FILE)
        val weights = File(bundleDir, "model.safetensors")
        return marker.exists() && weights.exists() && weights.length() == EXPECTED_MODEL_BYTES
    }

    suspend fun ensureUnpacked(
        onProgress: (fraction: Float, currentFile: String) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        if (isUnpacked()) {
            onProgress(1f, "model.safetensors")
            return@withContext bundleDir
        }

        // Clean up any oversized files AAPT2 previously decompressed in v1
        STALE_DECOMPRESSED_ASSETS.forEach { rel ->
            val stale = File(bundleDir, rel)
            if (stale.exists()) stale.delete()
        }

        val allAssetFiles = mutableListOf<String>()
        collectAssetFiles(ASSET_ROOT, allAssetFiles)
        val totalCount = allAssetFiles.size.coerceAtLeast(1)

        bundleDir.mkdirs()
        allAssetFiles.forEachIndexed { index, assetPath ->
            val rawRelativePath = assetPath.removePrefix("$ASSET_ROOT/")
            val relativePath = if (rawRelativePath.endsWith(".gzbin")) {
                rawRelativePath.removeSuffix("bin")
            } else {
                rawRelativePath
            }
            val targetFile = File(bundleDir, relativePath)
            targetFile.parentFile?.mkdirs()

            val fileName = relativePath.substringAfterLast('/')
            onProgress(index.toFloat() / totalCount.toFloat(), fileName)

            val shouldSkip = relativePath == "model.safetensors" &&
                targetFile.exists() &&
                targetFile.length() == EXPECTED_MODEL_BYTES

            if (!shouldSkip) {
                context.assets.open(assetPath).use { input ->
                    FileOutputStream(targetFile).use { output ->
                        val buffer = ByteArray(256 * 1024)
                        var bytesRead = input.read(buffer)
                        var copied = 0L
                        while (bytesRead != -1) {
                            output.write(buffer, 0, bytesRead)
                            copied += bytesRead
                            if (relativePath == "model.safetensors") {
                                val fileFrac = (copied.toFloat() / EXPECTED_MODEL_BYTES).coerceIn(0f, 1f)
                                val overall = (index.toFloat() + fileFrac) / totalCount.toFloat()
                                onProgress(overall, fileName)
                            }
                            bytesRead = input.read(buffer)
                        }
                    }
                }
            }
        }

        File(bundleDir, MARKER_FILE).writeText("pokka-mini-1.0-q8\n")
        onProgress(1f, "آماده")
        bundleDir
    }

    private fun collectAssetFiles(path: String, out: MutableList<String>) {
        val children = context.assets.list(path).orEmpty()
        if (children.isEmpty()) {
            out.add(path)
        } else {
            for (child in children) {
                collectAssetFiles("$path/$child", out)
            }
        }
    }
}
