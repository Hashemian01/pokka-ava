package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    @Query("SELECT * FROM synthesis_history ORDER BY createdAtMs DESC")
    fun observeHistory(): Flow<List<SynthesisHistoryEntity>>

    @Query("SELECT * FROM synthesis_history")
    suspend fun getAllHistoryOnce(): List<SynthesisHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: SynthesisHistoryEntity): Long

    @Delete
    suspend fun deleteHistory(entry: SynthesisHistoryEntity)

    @Query("DELETE FROM synthesis_history")
    suspend fun clearHistory()

    @Query("SELECT * FROM pronunciation_entries ORDER BY source ASC")
    fun observePronunciations(): Flow<List<PronunciationEntryEntity>>

    @Query("SELECT * FROM pronunciation_entries ORDER BY source ASC")
    suspend fun getAllPronunciationsOnce(): List<PronunciationEntryEntity>

    @Query("SELECT COUNT(*) FROM pronunciation_entries")
    suspend fun countPronunciations(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPronunciation(entry: PronunciationEntryEntity): Long

    @Update
    suspend fun updatePronunciation(entry: PronunciationEntryEntity)

    @Delete
    suspend fun deletePronunciation(entry: PronunciationEntryEntity)
}
