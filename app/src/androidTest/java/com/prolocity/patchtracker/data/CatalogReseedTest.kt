package com.prolocity.patchtracker.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

// The property that makes every launch safe: the catalog step runs on every database open and seeding is
// insert-if-absent by unique name, so a second pass over a store it already filled has to be a no-op.
// Nothing proved that — a seed list that re-inserted under a different name, or a mapping that dropped a
// field, would double a row on the second launch of every device. Seeding never runs against a
// buildForTest database (the callback looks the DAO up on INSTANCE, which buildForTest never sets), so
// this opens through production's callback and replays the callback's own seeding call twice.
@RunWith(AndroidJUnit4::class)
class CatalogReseedTest {

    private companion object {
        const val TEST_DB = "catalog-reseed-test.db"
    }

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(Dispatchers.IO)

    @After
    fun tearDown() {
        context.deleteDatabase(TEST_DB)
    }

    @Test
    fun replayingTheSeedingStepTwiceAddsNoSecondRow() {
        val reopened = AppDatabase.buildForTest(context, scope, TEST_DB)
        reopened.openHelper.writableDatabase
        try {
            runBlocking { AppDatabase.seedCatalog(reopened.patchTypeDao()) }
            assertEquals(DefaultPatchTypes.SEEDS.size, reopened.countPatchTypes())

            // The second launch: the same call over the store the first one filled.
            runBlocking { AppDatabase.seedCatalog(reopened.patchTypeDao()) }

            assertEquals(
                "a second launch must not duplicate a row",
                DefaultPatchTypes.SEEDS.size,
                reopened.countPatchTypes()
            )
            assertEquals(
                "and every seed must still be there exactly once",
                emptyList<String>(),
                DefaultPatchTypes.SEEDS
                    .filter { reopened.countPatchTypesNamed(it.name) != 1 }
                    .map { it.name }
            )
        } finally {
            reopened.close()
        }
    }
}
