package com.boxsmall.onething.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface CompletionDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(completion: CompletionEntity): Long

    @Query("SELECT * FROM completions WHERE goalId = :goalId ORDER BY dateEpochDay ASC")
    suspend fun getForGoal(goalId: Long): List<CompletionEntity>

    @Query("SELECT source FROM completions WHERE goalId = :goalId AND dateEpochDay = :day")
    suspend fun getSource(goalId: Long, day: Long): String?

    @Query("DELETE FROM completions WHERE goalId = :goalId AND dateEpochDay = :day")
    suspend fun delete(goalId: Long, day: Long): Int

    @Query("SELECT * FROM completions ORDER BY id")
    suspend fun getAll(): List<CompletionEntity>

    // A conflict during restore must abort the whole transaction.
    @Insert
    suspend fun insertAll(completions: List<CompletionEntity>)

    @Query("SELECT dateEpochDay FROM completions WHERE goalId = :goalId ORDER BY dateEpochDay ASC")
    suspend fun getDates(goalId: Long): List<Long>

    @Query("SELECT COUNT(*) FROM completions WHERE goalId = :goalId")
    suspend fun countForGoal(goalId: Long): Int
}
