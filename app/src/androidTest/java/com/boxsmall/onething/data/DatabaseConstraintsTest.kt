package com.boxsmall.onething.data

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.boxsmall.onething.core.DateProvider
import com.boxsmall.onething.data.local.CompletionEntity
import com.boxsmall.onething.data.local.GoalEntity
import com.boxsmall.onething.data.local.OneThingDatabase
import com.boxsmall.onething.domain.GoalNamePolicy
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseConstraintsTest {
    private lateinit var database: OneThingDatabase
    private val today = LocalDate.of(2026, 9, 2)

    @Before
    fun createDatabase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, OneThingDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test(expected = SQLiteConstraintException::class)
    fun databaseAllowsOnlyOneActiveGoal() = runBlocking {
        database.goalDao().insert(GoalEntity(name = "目标一", startEpochDay = today.toEpochDay()))
        database.goalDao().insert(GoalEntity(name = "目标二", startEpochDay = today.toEpochDay()))
        Unit
    }

    @Test
    fun completionIsUniquePerGoalAndDate() = runBlocking {
        val goalId = database.goalDao().insert(
            GoalEntity(name = "每天运动", startEpochDay = today.toEpochDay()),
        )
        val completion = CompletionEntity(
            goalId = goalId,
            dateEpochDay = today.toEpochDay(),
            completedAtMillis = 1L,
        )

        val first = database.completionDao().insert(completion)
        val duplicate = database.completionDao().insert(completion.copy(completedAtMillis = 2L))

        assertNotEquals(-1L, first)
        assertEquals(-1L, duplicate)
        assertEquals(1, database.completionDao().countForGoal(goalId))
    }

    @Test
    fun completionReceiptUsesPersistedDatesAndDuplicateHasNoFeedback() = runBlocking {
        var day = today
        val repository = GoalRepository(database, database.goalDao(), database.completionDao(), DateProvider { day })
        repository.createGoal("每天走路")
        assertEquals(true, repository.completeTodayWithFeedback()?.firstCompletion)
        assertNull(repository.completeTodayWithFeedback())
        day = today.plusDays(1)
        assertEquals(2, repository.completeTodayWithFeedback()?.currentStreak)
        day = today.plusDays(2)
        val third = repository.completeTodayWithFeedback()
        assertEquals(3, third?.currentStreak)
        assertEquals("complete_streak_3", third?.assetName)
        day = today.plusDays(4)
        val restarted = repository.completeTodayWithFeedback()
        assertEquals(1, restarted?.currentStreak)
        assertEquals(false, restarted?.firstCompletion)
        repository.endActiveGoal()
        repository.createGoal("新目标")
        assertEquals(true, repository.completeTodayWithFeedback()?.firstCompletion)
    }

    @Test
    fun replacingGoalOnSameDayEndsOldAndCanCompleteNew() = runBlocking {
        val repository = GoalRepository(
            database = database,
            goalDao = database.goalDao(),
            completionDao = database.completionDao(),
            dateProvider = DateProvider { today },
        )
        val oldGoalId = repository.createGoal("旧目标")
        repository.completeToday()

        val newGoalId = repository.replaceActiveGoal("新目标", completeNewGoalToday = true)

        val oldGoal = database.goalDao().getById(oldGoalId)
        val newGoal = database.goalDao().getById(newGoalId)
        assertNull(oldGoal?.activeSlot)
        assertEquals(today.toEpochDay(), oldGoal?.endEpochDay)
        assertEquals(GoalEntity.ACTIVE_SLOT, newGoal?.activeSlot)
        assertEquals(listOf(today.toEpochDay()), database.completionDao().getDates(oldGoalId))
        assertEquals(listOf(today.toEpochDay()), database.completionDao().getDates(newGoalId))
    }

    @Test
    fun renamingActiveGoalKeepsIdentityStartDateAndCompletions() = runBlocking {
        val repository = GoalRepository(
            database = database,
            goalDao = database.goalDao(),
            completionDao = database.completionDao(),
            dateProvider = DateProvider { today },
        )
        val goalId = repository.createGoal("  每天走路  ")
        repository.completeToday()

        val renamed = repository.renameActiveGoal("  每天读书 📚  ")

        val goal = database.goalDao().getById(goalId)
        assertEquals(true, renamed)
        assertEquals(goalId, goal?.id)
        assertEquals("每天读书 📚", goal?.name)
        assertEquals(today.toEpochDay(), goal?.startEpochDay)
        assertEquals(GoalEntity.ACTIVE_SLOT, goal?.activeSlot)
        assertEquals(listOf(today.toEpochDay()), database.completionDao().getDates(goalId))
    }

    @Test
    fun simultaneousEntriesProduceOneReceiptAndUndoReturnsTheOriginalSource() = runBlocking {
        var day = today
        val repo = GoalRepository(database, database.goalDao(), database.completionDao(), DateProvider { day })
        val id = repo.createGoal("喝水")
        val receipts = listOf("APP", "WIDGET", "NOTIFICATION").map { source ->
            async { source to repo.completeTodayWithFeedback(source, id, day) }
        }.awaitAll()
        val source = receipts.single { it.second != null }.first
        assertEquals(source, database.completionDao().getSource(id, day.toEpochDay()))
        assertEquals(1, database.completionDao().countForGoal(id))
        assertNull(repo.undoToday(id + 1, day))
        assertEquals(source, repo.undoToday(id, day))
        assertNull(repo.undoToday(id, day))
        assertEquals(1, repo.completeTodayWithFeedback("NOTIFICATION", id, day)?.currentStreak)
        day = day.plusDays(1)
        assertNull(repo.undoToday(id, today))
        assertNull(repo.completeTodayWithFeedback("WIDGET", id, today))
        assertEquals(listOf(today.toEpochDay()), database.completionDao().getDates(id))
        val replacement = repo.replaceActiveGoal("阅读")
        assertNull(repo.completeTodayWithFeedback("NOTIFICATION", id, day))
        assertEquals(0, database.completionDao().countForGoal(replacement))
    }

    @Test
    fun backfillChecksClockGoalAndQuotaInTransactionAndCountsForStreakOnlyOnce() = runBlocking {
        var day = today
        var time = LocalTime.of(11, 59)
        val repo = GoalRepository(
            database, database.goalDao(), database.completionDao(), DateProvider { day }, { time },
        )
        val id = repo.createGoal("喝水")
        assertNull(repo.backfillYesterday(id, day))
        repo.completeToday()
        day = today.plusDays(2)
        assertNull(repo.backfillYesterday(id + 1, day))
        assertNull(repo.backfillYesterday(id, today))
        time = LocalTime.NOON
        assertNull(repo.backfillYesterday(id, day))
        time = LocalTime.NOON.minusSeconds(1)
        assertEquals(1, repo.completeTodayWithFeedback("WIDGET", id, day)?.currentStreak)
        val receipts = List(2) { async { repo.backfillYesterday(id, day) } }.awaitAll()
        assertEquals(3, receipts.single { it != null }?.currentStreak)
        val snapshot = requireNotNull(repo.observeActiveGoal().first())
        assertEquals(setOf(day.minusDays(1)), snapshot.backfillDates)
        assertEquals(setOf(today, today.plusDays(1), day), snapshot.completionDates)
        assertEquals("WIDGET", repo.undoToday(id, day))
        assertEquals(setOf(today, today.plusDays(1)), repo.observeActiveGoal().first()?.completionDates)
        day = day.plusDays(6)
        assertNull(repo.backfillYesterday(id, day))
        day = day.plusDays(1)
        assertEquals(1, repo.backfillYesterday(id, day)?.currentStreak)
        val replacement = repo.replaceActiveGoal("阅读")
        day = day.plusDays(1)
        assertEquals(1, repo.backfillYesterday(replacement, day)?.currentStreak)
        assertEquals(2, repo.observeHistory().first().single().backfillDates.size)
        assertEquals(setOf(day.minusDays(1)), repo.observeActiveGoal().first()?.completionDates)
    }

    @Test
    fun endingAfterClockRollbackNeverCutsOffStartOrCompletedDates() = runBlocking {
        var day = today
        val repo = GoalRepository(database, database.goalDao(), database.completionDao(), DateProvider { day })
        val first = repo.createGoal("目标一")
        day = today.plusDays(2)
        repo.completeToday()
        day = today.minusDays(1)
        assertEquals(true, repo.endActiveGoal())
        assertEquals(today.plusDays(2).toEpochDay(), database.goalDao().getById(first)?.endEpochDay)
        val second = repo.createGoal("目标二")
        day = today.minusDays(2)
        repo.replaceActiveGoal("目标三")
        assertEquals(today.minusDays(1).toEpochDay(), database.goalDao().getById(second)?.endEpochDay)
    }

    @Test
    fun visibleCharacterPolicyMatchesEmojiOnAndroid() {
        assertEquals(1, GoalNamePolicy.visibleLength("👨‍👩‍👧‍👦"))
    }
}
