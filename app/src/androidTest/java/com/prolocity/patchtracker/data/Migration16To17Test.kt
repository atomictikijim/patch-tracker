package com.prolocity.patchtracker.data

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

// Guards the 16 -> 17 change: two per-line marks are added — `syncedAt` (the last successful
// before-finalize upload, null until then) and `repeatFeePaid` (the rep recorded the repeat's $1).
// Both are plain column adds, so this replay proves every existing award and line survives, the new
// columns start null and false, and Room accepts the migrated file against its v17 schema.
@RunWith(AndroidJUnit4::class)
class Migration16To17Test {

    private companion object {
        const val TEST_DB = "migration-16-17-test.db"
        const val SESSION_FALL = 1L
        const val PATCH_BUILT_IN = 1L
        const val PATCH_CUSTOM = 2L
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
    fun migrate16To17_addsBothMarksAndKeepsEveryLine() {
        helper.createDatabase(TEST_DB, 16).use { db ->
            assertFalse(
                "v16 lines should not have the sync mark yet",
                db.columnNames("patch_award_lines").contains("syncedAt")
            )
            assertFalse(
                "v16 lines should not have the fee mark yet",
                db.columnNames("patch_award_lines").contains("repeatFeePaid")
            )
            seedV16Data(db)
        }

        helper.runMigrationsAndValidate(TEST_DB, 17, true, MIGRATION_16_17).use { db ->
            val columns = db.columnNames("patch_award_lines")
            assertTrue("v17 lines need syncedAt", columns.contains("syncedAt"))
            assertTrue("v17 lines need repeatFeePaid", columns.contains("repeatFeePaid"))

            // Every old column and value survived the two column adds.
            db.query(
                "SELECT id, eventId, patchTypeId, awardedAtTime, fulfilledDate, optedForRaffle, " +
                    "syncedAt, repeatFeePaid FROM patch_award_lines ORDER BY id"
            ).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1L, c.getLong(0))
                assertEquals(1L, c.getLong(1))
                assertEquals(PATCH_BUILT_IN, c.getLong(2))
                assertEquals(1, c.getInt(3))
                assertTrue("an owed line keeps its null fulfilled date", c.isNull(4))
                assertEquals(0, c.getInt(5))
                assertTrue("an existing line starts unsynced", c.isNull(6))
                assertEquals("an existing line starts unpaid", 0, c.getInt(7))

                assertTrue(c.moveToNext())
                assertEquals(2L, c.getLong(0))
                assertEquals(PATCH_CUSTOM, c.getLong(2))
                assertEquals(0, c.getInt(3))
                assertEquals(0, c.getInt(5))
            }

            assertEquals("both award lines are kept", 2, db.count("patch_award_lines"))
            db.query("PRAGMA foreign_key_check").use { c ->
                assertTrue("foreign_key_check should find no violations", !c.moveToFirst())
            }
            db.query("PRAGMA integrity_check").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("ok", c.getString(0))
            }
        }
    }

    private fun seedV16Data(db: SupportSQLiteDatabase) {
        fun date(year: Int, month: Int, day: Int) = LocalDate.of(year, month, day).toEpochDay()

        db.execSQL(
            "INSERT INTO players (id, name, playerNumber, phoneNumber, email) VALUES (?, ?, ?, ?, ?)",
            arrayOf<Any?>(1L, "Ada Lovelace", "11111", null, null)
        )
        db.execSQL(
            "INSERT INTO patch_types (id, name, iconKey, badgeText, imagePath) VALUES (?, ?, ?, ?, ?)",
            arrayOf<Any?>(PATCH_BUILT_IN, "8-Ball on the Break", "on_break_8", "20-0", null)
        )
        db.execSQL(
            "INSERT INTO patch_types (id, name, iconKey, badgeText, imagePath) VALUES (?, ?, ?, ?, ?)",
            arrayOf<Any?>(PATCH_CUSTOM, "League Custom Patch", null, null, "/files/patch_photos/custom-2.jpg")
        )
        db.execSQL(
            "INSERT INTO sessions (id, name, createdDate, isCurrent, isFinalized, syncId) VALUES (?, ?, ?, ?, ?, ?)",
            arrayOf<Any?>(SESSION_FALL, "Fall 2026", date(2026, 9, 1), 1, 0, "sync-fall-2026")
        )
        db.execSQL(
            "INSERT INTO patch_award_events (id, playerId, sessionId, division, dateEarned, photoPath) VALUES (?, ?, ?, ?, ?, ?)",
            arrayOf<Any?>(1L, 1L, SESSION_FALL, "066", date(2026, 9, 8), null)
        )
        db.execSQL(
            "INSERT INTO patch_award_lines (id, eventId, patchTypeId, awardedAtTime, fulfilledDate, optedForRaffle) VALUES (?, ?, ?, ?, ?, ?)",
            arrayOf<Any?>(1L, 1L, PATCH_BUILT_IN, 1, null, 0)
        )
        db.execSQL(
            "INSERT INTO patch_award_lines (id, eventId, patchTypeId, awardedAtTime, fulfilledDate, optedForRaffle) VALUES (?, ?, ?, ?, ?, ?)",
            arrayOf<Any?>(2L, 1L, PATCH_CUSTOM, 0, null, 0)
        )
    }

    private fun SupportSQLiteDatabase.columnNames(table: String): List<String> =
        query("PRAGMA table_info(`$table`)").use { cursor ->
            generateSequence { if (cursor.moveToNext()) cursor else null }
                .map { it.getString(it.getColumnIndexOrThrow("name")) }
                .toList()
        }

    private fun SupportSQLiteDatabase.count(table: String): Int =
        query("SELECT COUNT(*) FROM `$table`").use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }
}
