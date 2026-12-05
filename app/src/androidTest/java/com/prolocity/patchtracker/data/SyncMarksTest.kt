package com.prolocity.patchtracker.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

// Deleting an event in an open session must unmark the session's remaining lines: the event's own
// lines cascade away with it, and without this the session would read "Nothing to sync" while the
// sheet keeps the rows the rep deleted. Room needs a real (in-memory) database, so this runs on a
// device beside the migration tests.
@RunWith(AndroidJUnit4::class)
class SyncMarksTest {
    private lateinit var db: AppDatabase
    private lateinit var repository: PatchRepository

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PatchRepository(
            db,
            db.playerDao(),
            db.patchTypeDao(),
            db.patchAwardDao(),
            db.teamDao(),
            db.sessionDao()
        )
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun deletingAnEventUnmarksTheSessionsRemainingLines() = runBlocking {
        val playerId = repository.addPlayer("Dana", "12345", null, null)
        val patchTypeId = repository.addPatchType("Mini Slam")
        val sessionId = repository.startNewSession("Fall 2026")
        val dateEarned = LocalDate.of(2026, 12, 1)
        suspend fun newEvent(): Long = repository.addPatchAwardEvent(
            PatchAwardEvent(
                playerId = playerId,
                sessionId = sessionId,
                division = "012",
                dateEarned = dateEarned
            ),
            listOf(PatchAwardLine(eventId = 0, patchTypeId = patchTypeId, awardedAtTime = true))
        )

        val deletedId = newEvent()
        val keptId = newEvent()
        repository.markSessionSynced(sessionId, at = 1234L)

        repository.deletePatchAwardEvent(repository.getPatchAwardEvent(deletedId)!!)

        val keptLine = db.patchAwardDao().getLinesForEvent(keptId).single()
        assertNull("the removed row must go on the next sync", keptLine.syncedAt)
        assertEquals(
            SyncGateState.READY,
            SyncGate.of(
                finalized = false,
                lineCount = 1,
                uploadedBefore = true,
                anyUnsynced = true,
                hasPendingUpload = false
            )
        )
    }
}
