package com.prolocity.patchtracker.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    // The restore's central claim, which reading the insert cannot prove: the inserted line keeps the
    // sheet's fee mark and starts unsynced, so a replacement phone can send the session again.
    @Test
    fun aRestoredLineCarriesItsFeeMarkAndStaysUnsynced() = runBlocking {
        repository.restoreSessions(
            RestorePlanResult(
                sessions = listOf(
                    RestoredSession(
                        syncId = "restored-sync-1",
                        name = "Fall 2026",
                        createdDate = LocalDate.of(2026, 11, 1),
                        awards = listOf(
                            RestoredAward(
                                playerNumber = "12345",
                                division = "012",
                                dateEarned = LocalDate.of(2026, 12, 1),
                                lines = listOf(
                                    RestoredLine(
                                        patchName = "Mini Slam",
                                        awardedAtTime = true,
                                        fulfilledDate = null,
                                        optedForRaffle = false,
                                        repeatFeePaid = true
                                    )
                                )
                            )
                        )
                    )
                ),
                identity = RestoredIdentity(
                    name = "Dana",
                    playerNumber = "12345",
                    divisions = listOf("012")
                ),
                skipped = 0
            )
        )

        val cursor = db.openHelper.readableDatabase
            .query("SELECT repeatFeePaid, syncedAt FROM patch_award_lines")
        cursor.use {
            assertTrue("the restore inserted the line", it.moveToFirst())
            assertEquals("the fee mark comes back", 1, it.getInt(0))
            assertTrue("a restored line starts unsynced", it.isNull(1))
            assertEquals("the restore inserted exactly one line", 1, it.count)
        }
    }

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
        val lineIds = db.patchAwardDao().getLinesForEvent(deletedId).map { it.id } +
            db.patchAwardDao().getLinesForEvent(keptId).map { it.id }
        repository.markLinesSynced(lineIds, at = 1234L)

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

    // A line added while an upload is in flight must not be marked: only the lines the body carried
    // count as sent, or an edit made during the upload never reaches the sheet.
    @Test
    fun aSuccessfulUploadMarksOnlyTheLinesTheBodyCarried() = runBlocking {
        val playerId = repository.addPlayer("Dana", "12345", null, null)
        val patchTypeId = repository.addPatchType("Mini Slam")
        val sessionId = repository.startNewSession("Fall 2026")
        val eventId = repository.addPatchAwardEvent(
            PatchAwardEvent(
                playerId = playerId,
                sessionId = sessionId,
                division = "012",
                dateEarned = LocalDate.of(2026, 12, 1)
            ),
            listOf(
                PatchAwardLine(eventId = 0, patchTypeId = patchTypeId, awardedAtTime = true),
                PatchAwardLine(eventId = 0, patchTypeId = patchTypeId, awardedAtTime = true)
            )
        )
        val ids = db.patchAwardDao().getLinesForEvent(eventId).map { it.id }

        repository.markLinesSynced(listOf(ids[0]), at = 1234L)

        val lines = db.patchAwardDao().getLinesForEvent(eventId)
        assertEquals(1234L, lines.single { it.id == ids[0] }.syncedAt)
        assertNull("a line added during the upload stays unsynced", lines.single { it.id == ids[1] }.syncedAt)
    }
}
