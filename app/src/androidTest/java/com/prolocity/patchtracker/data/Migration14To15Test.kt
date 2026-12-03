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

// Guards the 14 -> 15 change: patch_types gains a nullable `unitCostCents` price column, with every
// patch type already on a device coming back unpriced and every award row untouched. MigrationTestHelper
// builds a real v14 database from app/schemas/.../14.json, so this fails loudly if MIGRATION_14_15 and
// Room's generated 15 schema drift apart. It also proves the app now opens without
// fallbackToDestructiveMigration(): an unmigrated gap would throw here rather than wipe history.
@RunWith(AndroidJUnit4::class)
class Migration14To15Test {

    private companion object {
        const val TEST_DB = "migration-14-15-test.db"
        const val SESSION_SUMMER = 1L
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
    fun migrate14To15_addsNullablePriceAndKeepsEveryRow() {
        helper.createDatabase(TEST_DB, 14).use { db ->
            assertTrue(
                "v14 patch types should not have a unitCostCents column",
                !db.columnNames("patch_types").contains("unitCostCents")
            )
            seedV14Data(db)
        }

        helper.runMigrationsAndValidate(TEST_DB, 15, true, MIGRATION_14_15).use { db ->
            val priceColumn = db.query("PRAGMA table_info(`patch_types`)").use { cursor ->
                generateSequence { if (cursor.moveToNext()) cursor else null }
                    .map {
                        it.getString(it.getColumnIndexOrThrow("name")) to
                            it.getInt(it.getColumnIndexOrThrow("notnull"))
                    }
                    .toList()
                    .firstOrNull { it.first == "unitCostCents" }
            }
            assertEquals("unitCostCents should be a nullable INTEGER column", "unitCostCents" to 0, priceColumn)
            assertEquals(
                "no existing patch type should be backfilled with a price",
                0,
                db.count("patch_types", "unitCostCents IS NOT NULL")
            )

            // Nothing else was dropped or rewritten: the schema change is a single column add.
            assertEquals(2, db.count("players"))
            assertEquals(2, db.count("patch_types"))
            assertEquals(1, db.count("sessions"))
            assertEquals(1, db.count("patch_award_events"))
            assertEquals(2, db.count("patch_award_lines"))

            db.query(
                "SELECT awardedAtTime, fulfilledDate, optedForRaffle FROM patch_award_lines WHERE id = 2"
            ).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(0, c.getInt(0))
                assertEquals(LocalDate.of(2026, 6, 20).toEpochDay(), c.getLong(1))
                assertEquals(0, c.getInt(2))
            }

            db.query("PRAGMA foreign_key_check").use { c ->
                assertTrue("foreign_key_check should find no violations", !c.moveToFirst())
            }
            db.query("PRAGMA integrity_check").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("ok", c.getString(0))
            }
        }

        // Reopen through the app's own Room stack: Room re-validates the migrated file against the
        // generated v15 identity hash here, and the DAO must round-trip the new column.
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val room = Room.databaseBuilder(context, AppDatabase::class.java, TEST_DB)
            .addMigrations(MIGRATION_14_15)
            .build()
        try {
            runBlocking {
                val builtIn = room.patchTypeDao().findByName("8-Ball Break and Run")
                assertEquals(PATCH_BUILT_IN, builtIn?.id)
                assertNull("pre-migration patch types must read back unpriced", builtIn?.unitCostCents)
                assertNull(room.patchTypeDao().findByName("League Custom Patch")?.unitCostCents)

                room.patchTypeDao().update(builtIn!!.copy(unitCostCents = 650))
                assertEquals(650, room.patchTypeDao().findByName("8-Ball Break and Run")?.unitCostCents)
                assertNull(
                    "pricing one patch type must not touch another's",
                    room.patchTypeDao().findByName("League Custom Patch")?.unitCostCents
                )

                // The price reaches the award line the cost report is built from.
                val lines = room.patchAwardDao().getLineDetailsForSession(SESSION_SUMMER)
                assertEquals(650, lines.first { it.patchTypeId == PATCH_BUILT_IN }.patchUnitCostCents)
                assertNull(lines.first { it.patchTypeId == PATCH_CUSTOM }.patchUnitCostCents)
                assertEquals(650, summarizeSessionCost(lines).issuedCostCents)
                assertEquals(1, summarizeSessionCost(lines).unpricedIssuedCount)
            }
        } finally {
            room.close()
        }
    }

    private fun seedV14Data(db: SupportSQLiteDatabase) {
        fun date(year: Int, month: Int, day: Int) = LocalDate.of(year, month, day).toEpochDay()

        db.execSQL(
            "INSERT INTO players (id, name, playerNumber, phoneNumber, email) VALUES (?, ?, ?, ?, ?)",
            arrayOf<Any?>(1L, "Ada Lovelace", "11111", null, null)
        )
        db.execSQL(
            "INSERT INTO players (id, name, playerNumber, phoneNumber, email) VALUES (?, ?, ?, ?, ?)",
            arrayOf<Any?>(2L, "Grace Hopper", "22222", "555-0101", "grace@example.com")
        )
        db.execSQL(
            "INSERT INTO patch_types (id, name, iconKey, badgeText, imagePath) VALUES (?, ?, ?, ?, ?)",
            arrayOf<Any?>(PATCH_BUILT_IN, "8-Ball Break and Run", "break_run_8", "20-0", null)
        )
        db.execSQL(
            "INSERT INTO patch_types (id, name, iconKey, badgeText, imagePath) VALUES (?, ?, ?, ?, ?)",
            arrayOf<Any?>(PATCH_CUSTOM, "League Custom Patch", null, null, "/files/patch_photos/custom-2.jpg")
        )
        db.execSQL(
            "INSERT INTO sessions (id, name, createdDate, isCurrent, isFinalized, syncId) VALUES (?, ?, ?, ?, ?, ?)",
            arrayOf<Any?>(SESSION_SUMMER, "Summer 2026", date(2026, 5, 1), 1, 0, null)
        )
        db.execSQL(
            "INSERT INTO patch_award_events (id, playerId, sessionId, division, dateEarned, photoPath) VALUES (?, ?, ?, ?, ?, ?)",
            arrayOf<Any?>(1L, 1L, SESSION_SUMMER, "041", date(2026, 6, 2), null)
        )
        db.execSQL(
            "INSERT INTO patch_award_lines (id, eventId, patchTypeId, awardedAtTime, fulfilledDate, optedForRaffle) VALUES (?, ?, ?, ?, ?, ?)",
            arrayOf<Any?>(1L, 1L, PATCH_BUILT_IN, 1, null, 0)
        )
        // An initially-owed patch since fulfilled: issued, and unpriced because the custom patch type
        // has no price. (A raffle line would be excluded from issued entirely.)
        db.execSQL(
            "INSERT INTO patch_award_lines (id, eventId, patchTypeId, awardedAtTime, fulfilledDate, optedForRaffle) VALUES (?, ?, ?, ?, ?, ?)",
            arrayOf<Any?>(2L, 1L, PATCH_CUSTOM, 0, date(2026, 6, 20), 0)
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
