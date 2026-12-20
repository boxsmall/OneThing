package com.boxsmall.onething.data

import android.content.Context
import android.os.Looper
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.boxsmall.onething.core.AnalyticsBackend
import com.boxsmall.onething.core.AnalyticsConsentGate
import com.boxsmall.onething.core.ConsentAnalytics
import com.boxsmall.onething.core.DateProvider
import com.boxsmall.onething.data.local.OneThingDatabase
import com.boxsmall.onething.data.settings.SettingsStore
import com.boxsmall.onething.domain.CompleteTodayUseCase
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ColdStartAnalyticsDeviceTest {
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val directory = app.cacheDir.resolve("cold-consent-" + UUID.randomUUID())

    private fun isolatedStore(scope: CoroutineScope): SettingsStore {
        fun preferences(name: String) = PreferenceDataStoreFactory.create(scope = scope) {
            directory.resolve("$name.preferences_pb")
        }
        return SettingsStore(preferences("ordinary"), preferences("device"))
    }

    @Test fun previouslyGrantedColdStartRecordsOnlyTheWinningEntry() = verifyRace(true)

    @Test fun previouslyDeniedColdStartCompletesLocallyWithoutStartingAnalytics() = verifyRace(false)

    @Test fun undecidedColdStartCompletesLocallyWithoutStartingAnalytics() = verifyRace(null)

    private fun verifyRace(consent: Boolean?) = runBlocking {
        check(directory.mkdirs())
        val database = Room.inMemoryDatabaseBuilder(app, OneThingDatabase::class.java).build()
        val job = SupervisorJob()
        try {
            if (consent != null) {
                // Close the writer before reopening both private files to exercise a true disk read.
                val seed = SupervisorJob()
                try {
                    isolatedStore(CoroutineScope(seed + Dispatchers.IO)).setAnalyticsConsent(consent)
                } finally {
                    seed.cancelAndJoin()
                }
            }
            val store = isolatedStore(CoroutineScope(job + Dispatchers.IO))
            val backend = RecordingBackend()
            val reads = AtomicInteger()
            val gate = AnalyticsConsentGate(
                tracker = ConsentAnalytics(backend),
                readConsent = {
                    reads.incrementAndGet()
                    store.readAnalyticsConsent()
                },
            )
            val today = LocalDate.of(2026, 12, 19)
            val repository = GoalRepository(
                database, database.goalDao(), database.completionDao(), DateProvider { today },
            )
            val id = repository.createGoal("只保存在本地", "walk")
            val complete = CompleteTodayUseCase(
                Mutex(), { 7L }, repository::completeTodayWithFeedback, gate::forAction,
            ) { _, _, _ -> error("Day one is not a milestone") }

            // No application startup hook has run on this gate. Release all three callers together.
            val start = CompletableDeferred<Unit>()
            val results = withTimeout(15_000L) {
                val calls = listOf("APP", "WIDGET", "NOTIFICATION").map { source ->
                    async(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) {
                        start.await()
                        val generation = if (source == "APP") null else 7L
                        source to complete(source, id, today, generation)
                    }
                }
                start.complete(Unit)
                calls.awaitAll()
            }
            val winner = results.single { it.second != null }
            assertEquals(1, winner.second?.currentStreak)
            val row = database.completionDao().getAll().single()
            assertEquals(id, row.goalId)
            assertEquals(today.toEpochDay(), row.dateEpochDay)
            assertEquals(winner.first, row.source)
            assertEquals(1, reads.get())
            if (consent == true) {
                assertEquals(1, backend.starts.get())
                assertTrue(backend.startedOnMain)
                assertEquals(
                    listOf("complete" to mapOf("source" to row.source.lowercase(), "streak" to "1")),
                    backend.events.toList(),
                )
            } else {
                assertEquals(0, backend.starts.get())
                assertTrue(backend.events.isEmpty())
            }
        } finally {
            job.cancelAndJoin()
            database.close()
            directory.deleteRecursively()
        }
    }

    private class RecordingBackend : AnalyticsBackend {
        val starts = AtomicInteger()
        val events = CopyOnWriteArrayList<Pair<String, Map<String, String>>>()
        @Volatile var startedOnMain = false

        override fun start() {
            startedOnMain = Looper.myLooper() == Looper.getMainLooper()
            starts.incrementAndGet()
        }

        override fun send(event: String, fields: Map<String, String>) {
            events.add(event to fields.toMap())
        }

        override fun stop() = Unit
    }
}
