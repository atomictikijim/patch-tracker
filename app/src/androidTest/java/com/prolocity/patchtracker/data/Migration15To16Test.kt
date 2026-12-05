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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

// Guards the 15 -> 16 change: the per-patch-type price column is dropped again, because prices live
// on the league's Google Sheet (keyed by the date a line was earned), not in the app. SQLite's
// `ALTER TABLE ... DROP COLUMN` needs 3.35+ and this app still supports Android 8.0 (3.19), so
// MIGRATION_15_16 rebuilds `patch_types` — this replay proves the rebuild keeps every row (id, name,
// icon, badge, photo), drops only the price, and puts the unique-name index back, all validated
// against Room's generated v16 schema.
@RunWith(AndroidJUnit4::class)
class Migration15To16Test {

    private companion object {
        const val TEST_DB = "migration-15-16-test.db"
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
    fun migrate15To16_dropsPriceAndKeepsEveryPatchType() {
        helper.createDatabase(TEST_DB, 15).use { db ->
            assertTrue(
                "v15 patch types should have the unitCostCents column",
                db.columnNames("patch_types").contains("unitCostCents")
            )
            seedV15Data(db)
        }

        helper.runMigrationsAndValidate(TEST_DB, 16, true, MIGRATION_15_16).use { db ->
            assertFalse(
                "v16 patch types must not keep the price column",
                db.columnNames("patch_types").contains("unitCostCents")
            )
            assertEquals(
                "the rebuild must keep both patch types",
                2,
                db.count("patch_types")
            )

            // Everything that identifies a patch type survived the table swap, including ids (award
            // lines reference them) and the photo path.
            db.query(
                "SELECT id, name, iconKey, badgeText, imagePath FROM patch_types ORDER BY id"
            ).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(PATCH_BUILT_IN, c.getLong(0))
                assertEquals("8-Ball on the Break", c.getString(1))
                assertEquals("on_break_8", c.getString(2))
                assertEquals("20-0", c.getString(3))
                assertTrue("built-in had no photo", c.isNull(4))
                assertTrue(c.moveToNext())
                assertEquals(PATCH_CUSTOM, c.getLong(0))
                assertEquals("League Custom Patch", c.getString(1))
                assertTrue("custom patch has no icon", c.isNull(2))
                assertEquals("/files/patch_photos/custom-2.jpg", c.getString(4))
            }

            // The unique-name index is what makes the self-healing catalog safe; a rebuild that
            // forgot it would let launch-time seeding duplicate a renamed built-in.
            db.query("PRAGMA index_list(`patch_types`)").use { c ->
                val uniques = mutableListOf<String>()
                while (c.moveToNext()) {
                    if (c.getInt(c.getColumnIndexOrThrow("unique")) == 1) {
                        uniques.add(c.getString(c.getColumnIndexOrThrow("name")))
                    }
                }
                assertTrue(
                    "patch_types must keep a unique index after the rebuild, found $uniques",
                    uniques.contains("index_patch_types_name")
                )
            }

            // The award lines that reference those patch types are untouched.
            assertEquals(2, db.count("patch_award_lines"))
            db.query("PRAGMA foreign_key_check").use { c ->
                assertTrue("foreign_key_check should find no violations", !c.moveToFirst())
            }
            db.query("PRAGMA integrity_check").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("ok", c.getString(0))
            }
        }

        // Reopen through the app's own Room stack: this re-validates the file against the generated
        // v16 identity hash (which is where a column/index mismatch would fail).
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val room = Room.databaseBuilder(context, AppDatabase::class.java, TEST_DB)
            .addMigrations(MIGRATION_15_16, MIGRATION_16_17)
            .build()
        try {
            runBlocking {
                val builtIn = room.patchTypeDao().findByName("8-Ball on the Break")
                assertEquals(PATCH_BUILT_IN, builtIn?.id)
                assertEquals("on_break_8", builtIn?.iconKey)
                assertEquals("20-0", builtIn?.badgeText)

                val custom = room.patchTypeDao().findByName("League Custom Patch")
                assertEquals("/files/patch_photos/custom-2.jpg", custom?.imagePath)

                val lines = room.patchAwardDao().getLineDetailsForSession(SESSION_FALL)
                assertEquals(2, lines.size)
                assertTrue(lines.any { it.patchName == "8-Ball on the Break" })
                assertTrue(lines.any { it.patchName == "League Custom Patch" })
            }
        } finally {
            room.close()
        }
    }

    private fun seedV15Data(db: SupportSQLiteDatabase) {
        fun date(year: Int, month: Int, day: Int) = LocalDate.of(year, month, day).toEpochDay()

        db.execSQL(
            "INSERT INTO players (id, name, playerNumber, phoneNumber, email) VALUES (?, ?, ?, ?, ?)",
            arrayOf<Any?>(1L, "Ada Lovelace", "11111", null, null)
        )
        db.execSQL(
            "INSERT INTO patch_types (id, name, iconKey, badgeText, imagePath, unitCostCents) VALUES (?, ?, ?, ?, ?, ?)",
            arrayOf<Any?>(PATCH_BUILT_IN, "8-Ball on the Break", "on_break_8", "20-0", null, 500)
        )
        db.execSQL(
            "INSERT INTO patch_types (id, name, iconKey, badgeText, imagePath, unitCostCents) VALUES (?, ?, ?, ?, ?, ?)",
            arrayOf<Any?>(PATCH_CUSTOM, "League Custom Patch", null, null, "/files/patch_photos/custom-2.jpg", 650)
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
