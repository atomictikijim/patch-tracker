package com.prolocity.patchtracker.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

// Guards the app's only 13 -> 14 change: sessions gains a nullable `syncId` (the upload
// idempotency key) with every pre-existing row coming back NULL and untouched. MigrationTestHelper
// builds a real v13 database from app/schemas/.../13.json, so this fails loudly if the migration
// and Room's generated 14 schema ever drift apart, or if a column add silently loses rows.
@RunWith(AndroidJUnit4::class)
class Migration13To14Test {

    private companion object {
        const val TEST_DB = "migration-13-14-test.db"
        const val SESSION_SUMMER = 1L
        const val SESSION_SPRING = 2L
    }

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    @After
    fun tearDown() {
        InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase(TEST_DB)
    }

    @Test
    fun migrate13To14_addsNullableSyncIdAndKeepsEveryRow() {
        helper.createDatabase(TEST_DB, 13).use { db  ->
            // The v13 schema must not already carry syncId, otherwise the assertions below would
            // pass without MIGRATION_13_14 doing anything.
            assertTrue(
                "v13 sessions should not have a syncId column",
                !db.columnNames("sessions").contains("syncId")
            )
            seedV13Data(db)
        }

        helper.runMigrationsAndValidate(TEST_DB, 14, true, MIGRATION_13_14).use { db ->
            // syncId exists, is nullable, and every pre-existing session starts unsynced.
            val syncIdColumn = db.query("PRAGMA table_info(`sessions`)").use { cursor ->
                generateSequence { if (cursor.moveToNext()) cursor else null }
                    .map { it.getString(it.getColumnIndexOrThrow("name")) to it.getInt(it.getColumnIndexOrThrow("notnull")) }
                    .toList()
                    .firstOrNull { it.first == "syncId" }
            }
            assertEquals("syncId should be a nullable TEXT column", "syncId" to 0, syncIdColumn)
            assertEquals(2, db.count("sessions"))
            assertEquals(
                "no session should have been backfilled with a syncId",
                0,
                db.count("sessions", "syncId IS NOT NULL")
            )

            // Nothing else was dropped or rewritten.
            assertEquals(2, db.count("players"))
            assertEquals(2, db.count("patch_types"))
            assertEquals(2, db.count("patch_award_events"))
            assertEquals(3, db.count("patch_award_lines"))
            assertEquals(1, db.count("teams"))
            assertEquals(2, db.count("team_members"))

            // Spot-check the values that matter to the UI: flags, dates, photo paths, raffle and
            // fulfillment state all survive unchanged.
            db.query(
                "SELECT name, createdDate, isCurrent, isFinalized FROM sessions WHERE id = ?",
                arrayOf(SESSION_SUMMER)
            ).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Summer 2026", c.getString(0))
                assertEquals(LocalDate.of(2026, 5, 1).toEpochDay(), c.getLong(1))
                assertEquals(1, c.getInt(2))
                assertEquals(0, c.getInt(3))
            }
            db.query(
                "SELECT division, dateEarned, photoPath FROM patch_award_events WHERE id = 1"
            ).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("041", c.getString(0))
                assertEquals(LocalDate.of(2026, 6, 2).toEpochDay(), c.getLong(1))
                assertEquals("/files/patch_photos/event-1.jpg", c.getString(2))
            }
            db.query(
                "SELECT awardedAtTime, fulfilledDate, optedForRaffle FROM patch_award_lines WHERE id = 2"
            ).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(0, c.getInt(0))
                assertEquals(LocalDate.of(2026, 6, 20).toEpochDay(), c.getLong(1))
                assertEquals(0, c.getInt(2))
            }
            db.query(
                "SELECT optedForRaffle FROM patch_award_lines WHERE id = 3"
            ).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0))
            }
            db.query(
                "SELECT position FROM team_members WHERE teamId = 1 AND playerId = 2"
            ).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(3, c.getInt(0))
            }

            // The column add must not have broken referential integrity or the file itself.
            db.query("PRAGMA foreign_key_check").use { c ->
                assertTrue("foreign_key_check should find no violations", !c.moveToFirst())
            }
            db.query("PRAGMA integrity_check").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("ok", c.getString(0))
            }
        }

        // Finally open the migrated file through the app's own Room stack: Room re-validates the
        // schema against the generated 14 identity hash here, and the DAOs must round-trip the new
        // column (NULL until a session is first uploaded, then the stored idempotency key).
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // MIGRATION_14_15 and MIGRATION_15_16 are needed as well: the file is at version 14 here and
        // AppDatabase is now version 16, so opening it through the app's own Room stack chains the
        // remaining migrations (14->15 adds the price column, 15->16 drops it again).
        val room = Room.databaseBuilder(context, AppDatabase::class.java, TEST_DB)
            .addMigrations(MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17)
            .build()
        try {
            runBlocking {
                val summer = room.sessionDao().getById(SESSION_SUMMER)
                assertEquals("Summer 2026", summer?.name)
                assertNull("pre-migration sessions must read back as unsynced", summer?.syncId)
                assertNull(room.sessionDao().getById(SESSION_SPRING)?.syncId)

                room.sessionDao().setSyncId(SESSION_SUMMER, "sync-abc-123")
                assertEquals("sync-abc-123", room.sessionDao().getById(SESSION_SUMMER)?.syncId)
                assertNull(
                    "setting one session's syncId must not touch another's",
                    room.sessionDao().getById(SESSION_SPRING)?.syncId
                )
            }
        } finally {
            room.close()
        }
    }

    // Two sessions (one current, one finalized), two players, two patch types (one built-in with an
    // icon, one custom with a photo), two events and three lines covering every line state
    // (awarded-at-time, owed-then-fulfilled, raffle), plus a team roster.
    private fun seedV13Data(db: SupportSQLiteDatabase) {
        fun date(year: Int, month: Int, day: Int) = LocalDate.of(year, month, day).toEpochDay()

        db.execSQL(
            "INSERT INTO players (id, name, playerNumber, phoneNumber, email) VALUES (?, ?, ?, ?, ?)",
            arrayOf<Any?>(1L, "Ada Lovelace", "11111", "555-0100", "ada@example.com")
        )
        db.execSQL(
            "INSERT INTO players (id, name, playerNumber, phoneNumber, email) VALUES (?, ?, ?, ?, ?)",
            arrayOf<Any?>(2L, "Grace Hopper", "22222", null, null)
        )
        db.execSQL(
            "INSERT INTO patch_types (id, name, iconKey, badgeText, imagePath) VALUES (?, ?, ?, ?, ?)",
            arrayOf<Any?>(1L, "8-Ball Break and Run", "break_run_8", "20-0", null)
        )
        db.execSQL(
            "INSERT INTO patch_types (id, name, iconKey, badgeText, imagePath) VALUES (?, ?, ?, ?, ?)",
            arrayOf<Any?>(2L, "League Custom Patch", null, null, "/files/patch_photos/custom-2.jpg")
        )
        db.execSQL(
            "INSERT INTO sessions (id, name, createdDate, isCurrent, isFinalized) VALUES (?, ?, ?, ?, ?)",
            arrayOf<Any?>(SESSION_SUMMER, "Summer 2026", date(2026, 5, 1), 1, 0)
        )
        db.execSQL(
            "INSERT INTO sessions (id, name, createdDate, isCurrent, isFinalized) VALUES (?, ?, ?, ?, ?)",
            arrayOf<Any?>(SESSION_SPRING, "Spring 2026", date(2026, 1, 15), 0, 1)
        )
        db.execSQL(
            "INSERT INTO patch_award_events (id, playerId, sessionId, division, dateEarned, photoPath) VALUES (?, ?, ?, ?, ?, ?)",
            arrayOf<Any?>(1L, 1L, SESSION_SUMMER, "041", date(2026, 6, 2), "/files/patch_photos/event-1.jpg")
        )
        db.execSQL(
            "INSERT INTO patch_award_events (id, playerId, sessionId, division, dateEarned, photoPath) VALUES (?, ?, ?, ?, ?, ?)",
            arrayOf<Any?>(2L, 2L, SESSION_SPRING, "112", date(2026, 2, 10), null)
        )
        db.execSQL(
            "INSERT INTO patch_award_lines (id, eventId, patchTypeId, awardedAtTime, fulfilledDate, optedForRaffle) VALUES (?, ?, ?, ?, ?, ?)",
            arrayOf<Any?>(1L, 1L, 1L, 1, null, 0)
        )
        db.execSQL(
            "INSERT INTO patch_award_lines (id, eventId, patchTypeId, awardedAtTime, fulfilledDate, optedForRaffle) VALUES (?, ?, ?, ?, ?, ?)",
            arrayOf<Any?>(2L, 1L, 2L, 0, date(2026, 6, 20), 0)
        )
        db.execSQL(
            "INSERT INTO patch_award_lines (id, eventId, patchTypeId, awardedAtTime, fulfilledDate, optedForRaffle) VALUES (?, ?, ?, ?, ?, ?)",
            arrayOf<Any?>(3L, 2L, 1L, 0, null, 1)
        )
        db.execSQL(
            "INSERT INTO teams (id, name, division) VALUES (?, ?, ?)",
            arrayOf<Any?>(1L, "Sharks", "041")
        )
        db.execSQL(
            "INSERT INTO team_members (teamId, playerId, position) VALUES (?, ?, ?)",
            arrayOf<Any?>(1L, 1L, 0)
        )
        db.execSQL(
            "INSERT INTO team_members (teamId, playerId, position) VALUES (?, ?, ?)",
            arrayOf<Any?>(1L, 2L, 3)
        )
    }

    private fun SupportSQLiteDatabase.columnNames(table: String): List<String> =
        query("PRAGMA table_info(`$table`)").use { cursor ->
            generateSequence { if (cursor.moveToNext()) cursor else null }
                .map { it.getString(it.getColumnIndexOrThrow("name")) }
                .toList()
        }

    private fun SupportSQLiteDatabase.count(table: String, where: String? = null): Int {
        val sql = "SELECT COUNT(*) FROM `$table`" + (where?.let { " WHERE $it" } ?: "")
        return query(sql).use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }
    }
}
