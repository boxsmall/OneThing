package com.boxsmall.onething.data.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class GoalWithCompletions(
    @Embedded val goal: GoalEntity,
    @Relation(parentColumn = "id", entityColumn = "goalId")
    val records: List<CompletionEntity>,
)

@Dao
interface GoalDao {
    @Transaction
    @Query("SELECT * FROM goals WHERE activeSlot = 1 LIMIT 1")
    fun observeActive(): Flow<GoalWithCompletions?>

    @Query("SELECT * FROM goals WHERE activeSlot = 1 LIMIT 1")
    suspend fun getActive(): GoalEntity?

    @Query("SELECT * FROM goals WHERE id = :goalId LIMIT 1")
    suspend fun getById(goalId: Long): GoalEntity?

    @Transaction
    @Query("SELECT * FROM goals WHERE activeSlot IS NULL ORDER BY endEpochDay DESC, id DESC")
    fun observeEnded(): Flow<List<GoalWithCompletions>>

    @Insert
    suspend fun insert(goal: GoalEntity): Long

    @Query("SELECT * FROM goals ORDER BY id")
    suspend fun getAll(): List<GoalEntity>

    @Query("DELETE FROM goals")
    suspend fun deleteAll()

    @Insert
    suspend fun insertAll(goals: List<GoalEntity>)

    @Query("UPDATE goals SET name = :name WHERE activeSlot = 1")
    suspend fun renameActive(name: String): Int

    @Query("UPDATE goals SET iconKey = :iconKey WHERE activeSlot = 1")
    suspend fun updateActiveIcon(iconKey: String): Int

    @Query(
        """
        UPDATE goals
        SET activeSlot = NULL, endEpochDay = MAX(
            :endEpochDay, startEpochDay,
            COALESCE((SELECT MAX(dateEpochDay) FROM completions WHERE goalId = :goalId), startEpochDay)
        )
        WHERE id = :goalId AND activeSlot = 1
        """,
    )
    suspend fun end(goalId: Long, endEpochDay: Long): Int
}
