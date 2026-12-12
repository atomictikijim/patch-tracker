package com.prolocity.patchtracker.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

// The end-of-session team reset must take every team and every roster slot with it, and leave the
// players, patch awards and patch types beside them alone — one team's roster row surviving would
// keep that player from joining a team in the same division next season. Room needs a real database
// for the join table, so this runs on a device beside the other DAO tests.
@RunWith(AndroidJUnit4::class)
class ClearAllTeamsTest {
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
    fun clearingTeamsEmptiesEveryRosterAndLeavesTheRosterAndAwards() = runBlocking {
        val dana = repository.addPlayer("Dana", "12345", null, null)
        val lee = repository.addPlayer("Lee", "54321", null, null)
        val patchTypeId = repository.addPatchType("Mini Slam")
        val sessionId = repository.startNewSession("Fall 2026")
        repository.addPatchAwardEvent(
            PatchAwardEvent(
                playerId = dana,
                sessionId = sessionId,
                division = "012",
                dateEarned = LocalDate.of(2026, 12, 1)
            ),
            listOf(PatchAwardLine(eventId = 0, patchTypeId = patchTypeId, awardedAtTime = true))
        )
        repository.addTeam("Rack Pack", "012", listOf(dana, null, lee))
        repository.addTeam("Break Room", "034", listOf(lee))
        assertEquals("both teams went in", 2, db.teamDao().getAllList().size)
        assertEquals("both rosters went in", 3, db.teamDao().getAllMembers().size)

        repository.clearAllTeams()

        assertEquals("every team is gone", 0, db.teamDao().getAllList().size)
        assertEquals("no roster row is left behind", 0, db.teamDao().getAllMembers().size)
        assertEquals("players stay", 2, db.playerDao().getAllList().size)
        assertEquals("a team's division stays on the award", 1, repository.getSessionAwardLines(sessionId).size)
        assertEquals("the patch type stays", "Mini Slam", db.patchTypeDao().findByName("Mini Slam")?.name)

        // The same player can be rostered in that division again straight away.
        val newTeam = repository.addTeam("Rack Pack", "012", listOf(dana))
        assertEquals(listOf(dana), repository.getTeamMemberIds(newTeam))
    }
}
