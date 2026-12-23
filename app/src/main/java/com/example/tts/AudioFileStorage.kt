package com.example.tts

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SavedAudioResult(
    val uriString: String,
    val fileName: String,
    val folderDisplayName: String,
    val sizeBytes: Long,
)

class AudioFileStorage(private val context: Context) {

    fun defaultOutputDirectory(): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
            ?: File(context.filesDir, "audio")
        return File(base, "PokkaAva").apply { mkdirs() }
    }

    fun generateWavFileName(prefix: String, voiceId: String): String {
        val safePrefix = prefix.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "pokka_fa" }
        val safeVoice = voiceId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "${safePrefix}_${safeVoice}_${stamp}.wav"
    }

    fun describeTreeUri(treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        if (!docId.isNullOrBlank()) {
            val cleaned = docId.substringAfter(':').replace("/", " › ")
            if (cleaned.isNotBlank()) return cleaned
        }
        return treeUri.lastPathSegment?.substringAfter(':') ?: "پوشه انتخاب‌شده"
    }

    suspend fun saveWavToDestination(
        tempWavFile: File,
        fileName: String,
        treeUriString: String?,
        folderDisplayName: String,
    ): Result<SavedAudioResult> = withContext(Dispatchers.IO) {
        runCatching {
            val size = tempWavFile.length()
            if (!treeUriString.isNullOrBlank()) {
                val treeUri = Uri.parse(treeUriString)
                val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
                val createdUri = DocumentsContract.createDocument(
                    context.contentResolver,
                    parentDocUri,
                    "audio/wav",
                    fileName,
                )
                if (createdUri != null) {
                    context.contentResolver.openOutputStream(createdUri)?.use { out ->
                        tempWavFile.inputStream().use { input -> input.copyTo(out) }
                    } ?: error("امکان نوشتن در پوشه انتخاب‌شده وجود ندارد.")
                    tempWavFile.delete()
                    return@runCatching SavedAudioResult(
                        uriString = createdUri.toString(),
                        fileName = fileName,
                        folderDisplayName = folderDisplayName,
                        sizeBytes = size,
                    )
                }
            }

            // Fallback to default app Music/PokkaAva directory
            val destFile = File(defaultOutputDirectory(), fileName)
            tempWavFile.inputStream().use { input ->
                destFile.outputStream().use { out -> input.copyTo(out) }
            }
            tempWavFile.delete()
            val providerUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                destFile,
            )
            SavedAudioResult(
                uriString = providerUri.toString(),
                fileName = fileName,
                folderDisplayName = "پوشه داخلی برنامه (Music/PokkaAva)",
                sizeBytes = destFile.length(),
            )
        }
    }

    fun deleteSavedAudio(uriString: String?) {
        if (uriString.isNullOrBlank()) return
        runCatching {
            val uri = Uri.parse(uriString)
            if (uri.authority == "${context.packageName}.fileprovider") {
                val fileName = uri.lastPathSegment ?: return
                File(defaultOutputDirectory(), fileName).takeIf { it.exists() }?.delete()
            } else {
                DocumentsContract.deleteDocument(context.contentResolver, uri)
            }
        }
    }

    fun buildShareIntent(uriString: String, fileName: String): Intent {
        val uri = Uri.parse(uriString)
        return Intent(Intent.ACTION_SEND).apply {
            type = "audio/wav"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
