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

// The end-of-season player reset must take every player, every patch record and every team slot
// with it, and leave the teams, sessions and patch types beside them alone — a surviving award would
// outlive the player it belongs to, and a surviving roster row would keep that number out of a team
// in the same division next season. Room needs a real database for the FKs, so this runs on a device
// beside the other DAO tests.
@RunWith(AndroidJUnit4::class)
class ClearAllPlayersTest {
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
    fun clearingPlayersTakesTheirAwardsAndSlotsAndLeavesTheTeamsAndCatalog() = runBlocking {
        val dana = repository.addPlayer("Dana", "12345", null, null)
        val lee = repository.addPlayer("Lee", "54321", null, null)
        val patchTypeId = repository.addPatchType("Mini Slam")
        val sessionId = repository.startNewSession("Fall 2026")
        val danasEvent = repository.addPatchAwardEvent(
            PatchAwardEvent(
                playerId = dana,
                sessionId = sessionId,
                division = "012",
                dateEarned = LocalDate.of(2026, 12, 1)
            ),
            listOf(
                PatchAwardLine(eventId = 0, patchTypeId = patchTypeId, awardedAtTime = true),
                PatchAwardLine(eventId = 0, patchTypeId = patchTypeId, awardedAtTime = false)
            )
        )
        repository.addPatchAwardEvent(
            PatchAwardEvent(
                playerId = lee,
                sessionId = sessionId,
                division = "034",
                dateEarned = LocalDate.of(2026, 12, 2)
            ),
            listOf(PatchAwardLine(eventId = 0, patchTypeId = patchTypeId, awardedAtTime = false))
        )
        repository.addTeam("Rack Pack", "012", listOf(dana, lee))
        assertEquals("both players went in", 2, db.playerDao().getAllList().size)
        assertEquals("both awards went in", 3, repository.getSessionAwardLines(sessionId).size)
        assertEquals("the roster went in", 2, db.teamDao().getAllMembers().size)

        repository.clearAllPlayers()

        assertEquals("every player is gone", 0, db.playerDao().getAllList().size)
        assertEquals("no award line is left behind", 0, repository.getSessionAwardLines(sessionId).size)
        assertNull("no award event is left behind", db.patchAwardDao().getEventById(danasEvent))
        assertEquals("no roster row is left behind", 0, db.teamDao().getAllMembers().size)
        assertEquals("the team stays", listOf("Rack Pack"), db.teamDao().getAllList().map { it.name })
        assertEquals("the session stays", "Fall 2026", repository.getSession(sessionId)?.name)
        assertEquals("the patch type stays", "Mini Slam", db.patchTypeDao().findByName("Mini Slam")?.name)

        // The roster can be filled again straight away, with the same number and the same team.
        val again = repository.addPlayer("Dana", "12345", null, null)
        assertEquals(1, db.playerDao().getAllList().size)
        assertEquals(listOf(again), repository.getTeamMemberIds(db.teamDao().getAllList().single().id))
        assertEquals("their old award does not come back", 0, repository.getSessionAwardLines(sessionId).size)
    }
}
