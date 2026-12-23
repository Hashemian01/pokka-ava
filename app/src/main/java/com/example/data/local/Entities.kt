package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "synthesis_history")
data class SynthesisHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val voiceId: String,
    val voiceNameFa: String,
    val outputMode: String,
    val savedFileUri: String? = null,
    val savedFileName: String? = null,
    val savedFolderName: String? = null,
    val fileSizeBytes: Long = 0,
    val sampleRateHz: Int = 24000,
    val speed: Float = 1.0f,
    val temperature: Float = 0.7f,
    val lsdSteps: Int = 1,
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "pronunciation_entries")
data class PronunciationEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val source: String,
    val replacement: String,
    val enabled: Boolean = true,
)
