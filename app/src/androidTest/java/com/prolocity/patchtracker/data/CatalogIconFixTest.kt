package com.prolocity.patchtracker.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

// The on-open icon fix (DefaultPatchTypes.ICON_FIXES) is the half of the Clean Sweep split a unit
// test cannot prove: the seed now ships `clean_sweep_9`, but an existing device already holds the old
// shared `clean_sweep` key, and seeding is insert-if-absent by name, so without the in-place update
// the tablet keeps the one grey icon the owner reported. Opening a real database with production's own
// callback against a hand-written pre-fix row is the only place that SQL runs.
@RunWith(AndroidJUnit4::class)
class CatalogIconFixTest {

    private companion object {
        const val TEST_DB = "catalog-icon-fix-test.db"
        const val EIGHT_BALL = 1L
        const val NINE_BALL = 2L
        const val CUSTOM = 3L
    }

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(Dispatchers.IO)

    @After
    fun tearDown() {
        context.deleteDatabase(TEST_DB)
    }

    @Test
    fun reopeningTheDatabaseMovesTheNineBallCleanSweepOffTheSharedGreyIcon() {
        // The state a device seeded before the fix is in: both Clean Sweeps on `clean_sweep`, plus a
        // league-added patch that must not be touched. No callback here, so no seeding yet.
        val before = Room.databaseBuilder(context, AppDatabase::class.java, TEST_DB).build()
        try {
            val db = before.openHelper.writableDatabase
            listOf(
                arrayOf<Any?>(EIGHT_BALL, "8-Ball Clean Sweep", "clean_sweep"),
                arrayOf<Any?>(NINE_BALL, "9-Ball Clean Sweep", "clean_sweep"),
                arrayOf<Any?>(CUSTOM, "League Custom Patch", "clean_sweep")
            ).forEach { row ->
                db.execSQL(
                    "INSERT INTO patch_types (id, name, iconKey, badgeText, imagePath) VALUES (?, ?, ?, ?, ?)",
                    arrayOf(row[0], row[1], row[2], null, null)
                )
            }
        } finally {
            before.close()
        }

        // Production's own on-open callback: the same builder and migrations the app runs.
        val reopened = AppDatabase.buildForTest(context, scope, TEST_DB)
        reopened.openHelper.writableDatabase
        try {
            assertEquals(
                "the existing 9-ball row moved in place",
                "clean_sweep_9",
                reopened.iconKeyOf("9-Ball Clean Sweep")
            )
            assertEquals(
                "the 8-ball row keeps its key (and so its blue icon)",
                "clean_sweep",
                reopened.iconKeyOf("8-Ball Clean Sweep")
            )
            assertEquals(
                "a league patch on another name is left alone",
                "clean_sweep",
                reopened.iconKeyOf("League Custom Patch")
            )
        } finally {
            reopened.close()
        }
    }

    private fun AppDatabase.iconKeyOf(name: String): String? =
        openHelper.readableDatabase
            .query("SELECT iconKey FROM patch_types WHERE name = ?", arrayOf(name))
            .use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
}
