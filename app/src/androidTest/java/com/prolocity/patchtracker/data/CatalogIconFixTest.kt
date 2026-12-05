package com.prolocity.patchtracker.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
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
        const val SHUTOUT = 4L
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

    // The callback renames built-in patches (DefaultPatchTypes.RENAMES) synchronously in `onOpen` and
    // only then launches the insert-if-absent seeding on a coroutine. That order is the whole safeguard:
    // renames after seeding would leave an upgraded device with the old row *and* a fresh `20-0`, the
    // duplicate pair. This opens through production's callback, then replays the seeding step the way
    // the callback runs it.
    @Test
    fun renamingThePreRenameShutoutHappensBeforeTheSeedSoItCannotDuplicate() {
        // The state an upgraded device is in: seeded before the rename, so the old name and no `20-0`.
        val preRename = Room.databaseBuilder(context, AppDatabase::class.java, TEST_DB).build()
        try {
            val db = preRename.openHelper.writableDatabase
            db.execSQL(
                "INSERT INTO patch_types (id, name, iconKey, badgeText, imagePath) VALUES (?, ?, ?, ?, ?)",
                arrayOf<Any?>(SHUTOUT, "9-Ball 20-0 Shutout", "shutout_9", null, null)
            )
        } finally {
            preRename.close()
        }

        // Production's own on-open callback. Its renames run synchronously inside `onOpen`, so the old
        // name is already gone when open returns — before the seeding coroutine could run, and before
        // the seed step replayed below.
        val reopened = AppDatabase.buildForTest(context, scope, TEST_DB)
        reopened.openHelper.writableDatabase
        try {
            assertEquals(
                "the pre-rename row is renamed during open, before any seeding",
                0,
                reopened.countNamed("9-Ball 20-0 Shutout")
            )
            assertEquals("the renamed row is 20-0", 1, reopened.countNamed("20-0"))

            // Seeding never runs against a buildForTest database (the callback looks the DAO up on
            // INSTANCE, which buildForTest never sets), so replay its step here through the same
            // production DAO and seed list. Because the rename already ran, the renamed row absorbs
            // the seed on the unique name instead of gaining a second row.
            runBlocking {
                reopened.patchTypeDao().insertAll(
                    DefaultPatchTypes.SEEDS.map {
                        PatchType(name = it.name, iconKey = it.iconKey, badgeText = it.badgeText)
                    }
                )
            }
            assertEquals("the seed must not add a second 20-0 row", 1, reopened.countNamed("20-0"))
            assertEquals(
                "and must not bring the old name back",
                0,
                reopened.countNamed("9-Ball 20-0 Shutout")
            )
        } finally {
            reopened.close()
        }
    }

    private fun AppDatabase.countNamed(name: String): Int =
        openHelper.readableDatabase
            .query("SELECT COUNT(*) FROM patch_types WHERE name = ?", arrayOf(name))
            .use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }

    private fun AppDatabase.iconKeyOf(name: String): String? =
        openHelper.readableDatabase
            .query("SELECT iconKey FROM patch_types WHERE name = ?", arrayOf(name))
            .use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
}
