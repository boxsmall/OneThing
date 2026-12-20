package com.boxsmall.onething.data

import androidx.room.withTransaction
import com.boxsmall.onething.core.DateProvider
import com.boxsmall.onething.data.local.CompletionDao
import com.boxsmall.onething.data.local.CompletionEntity
import com.boxsmall.onething.data.local.GoalDao
import com.boxsmall.onething.data.local.GoalEntity
import com.boxsmall.onething.data.local.OneThingDatabase
import com.boxsmall.onething.domain.GoalSnapshot
import com.boxsmall.onething.domain.GoalIcon
import com.boxsmall.onething.domain.GoalNamePolicy
import com.boxsmall.onething.domain.CompletionFeedback
import com.boxsmall.onething.domain.GoalStatsCalculator
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class GoalRepository(
    private val database: OneThingDatabase,
    private val goalDao: GoalDao,
    private val completionDao: CompletionDao,
    private val dateProvider: DateProvider,
    private val localTime: () -> LocalTime = { LocalTime.now() },
) {
    // Room reads each goal and its records in one transaction, including after a restore
    // that reuses the same IDs. Observing all history requires no per-goal subscriptions.
    fun observeActiveGoal(): Flow<GoalSnapshot?> = goalDao.observeActive().map { item ->
        item?.let { it.goal.toSnapshot(it.records) }
    }

    fun observeHistory(): Flow<List<GoalSnapshot>> = goalDao.observeEnded().map { goals ->
        goals.map { it.goal.toSnapshot(it.records) }
    }

    suspend fun createGoal(rawName: String, iconKey: String = "other"): Long = database.withTransaction {
        check(goalDao.getActive() == null) { "An active goal already exists" }
        goalDao.insert(newGoal(rawName).copy(iconKey = GoalIcon.fromKey(iconKey).key))
    }

    suspend fun completeToday(): Boolean = completeTodayWithFeedback() != null

    suspend fun completeTodayWithFeedback(
        source: String = "APP",
        expectedGoalId: Long? = null,
        expectedDate: LocalDate? = null,
    ): CompletionFeedback? = database.withTransaction {
        require(source == "APP" || source == "WIDGET" || source == "NOTIFICATION")
        val goal = goalDao.getActive() ?: return@withTransaction null
        val today = dateProvider.today()
        if (expectedGoalId != null && goal.id != expectedGoalId) return@withTransaction null
        if (expectedDate != null && today != expectedDate) return@withTransaction null
        if (today.toEpochDay() < goal.startEpochDay) return@withTransaction null
        recordCompletion(goal.id, today, today, source)
    }

    suspend fun undoToday(expectedGoalId: Long, expectedDate: LocalDate): String? = database.withTransaction {
        val goal = goalDao.getActive() ?: return@withTransaction null
        if (goal.id != expectedGoalId) return@withTransaction null
        val day = expectedDate.toEpochDay()
        val source = completionDao.getSource(goal.id, day) ?: return@withTransaction null
        if (source == "BACKFILL" || dateProvider.today() != expectedDate) return@withTransaction null
        if (completionDao.delete(goal.id, day) != 1) return@withTransaction null
        source
    }

    suspend fun backfillYesterday(
        expectedGoalId: Long,
        expectedDate: LocalDate,
    ): CompletionFeedback? = database.withTransaction {
        val goal = goalDao.getActive() ?: return@withTransaction null
        if (goal.id != expectedGoalId) return@withTransaction null
        val snapshot = goal.toSnapshot(completionDao.getForGoal(goal.id))
        val time = localTime()
        val today = dateProvider.today()
        if (today != expectedDate || !snapshot.canBackfillYesterday(today, time)) {
            return@withTransaction null
        }
        recordCompletion(goal.id, today.minusDays(1), today, "BACKFILL")
    }

    private suspend fun recordCompletion(
        goalId: Long,
        date: LocalDate,
        today: LocalDate,
        source: String,
    ): CompletionFeedback? {
        val inserted = completionDao.insert(
            CompletionEntity(
                goalId = goalId,
                dateEpochDay = date.toEpochDay(),
                completedAtMillis = System.currentTimeMillis(),
                source = source,
            ),
        )
        if (inserted == -1L) return null
        val dates = completionDao.getDates(goalId).mapTo(mutableSetOf(), LocalDate::ofEpochDay)
        return CompletionFeedback.from(GoalStatsCalculator.calculate(dates, today))
    }

    suspend fun endActiveGoal(): Boolean = database.withTransaction {
        val active = goalDao.getActive() ?: return@withTransaction false
        goalDao.end(active.id, dateProvider.today().toEpochDay()) == 1
    }

    suspend fun renameActiveGoal(rawName: String): Boolean = database.withTransaction {
        val normalizedName = GoalNamePolicy.normalize(rawName)
        goalDao.renameActive(normalizedName) == 1
    }

    suspend fun updateActiveIcon(iconKey: String): Boolean = database.withTransaction {
        goalDao.updateActiveIcon(GoalIcon.fromKey(iconKey).key) == 1
    }

    suspend fun replaceActiveGoal(rawName: String, completeNewGoalToday: Boolean = false): Long =
        database.withTransaction {
            val today = dateProvider.today()
            goalDao.getActive()?.let { current ->
                check(goalDao.end(current.id, today.toEpochDay()) == 1)
            }
            val newGoalId = goalDao.insert(newGoal(rawName, today))
            if (completeNewGoalToday) {
                completionDao.insert(
                    CompletionEntity(
                        goalId = newGoalId,
                        dateEpochDay = today.toEpochDay(),
                        completedAtMillis = System.currentTimeMillis(),
                    ),
                )
            }
            newGoalId
        }

    private fun newGoal(rawName: String, today: LocalDate = dateProvider.today()): GoalEntity {
        val normalizedName = GoalNamePolicy.normalize(rawName)
        return GoalEntity(name = normalizedName, startEpochDay = today.toEpochDay())
    }

    private fun GoalEntity.toSnapshot(records: List<CompletionEntity>): GoalSnapshot = GoalSnapshot(
        id = id,
        name = name,
        startDate = LocalDate.ofEpochDay(startEpochDay),
        endDate = endEpochDay?.let(LocalDate::ofEpochDay),
        completionDates = records.mapTo(mutableSetOf()) { LocalDate.ofEpochDay(it.dateEpochDay) },
        backfillDates = records.asSequence().filter { it.source == "BACKFILL" }
            .map { LocalDate.ofEpochDay(it.dateEpochDay) }.toSet(),
        iconKey = GoalIcon.fromKey(iconKey).key,
    )
}
