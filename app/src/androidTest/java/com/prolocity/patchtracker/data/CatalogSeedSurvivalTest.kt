package com.prolocity.patchtracker.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

// The league-added half of the on-open catalog step: seeding re-runs on every launch (insert-if-absent by
// unique name), and a custom patch type the league added in the app must come through it untouched —
// never renamed, deleted or duplicated. Seeding never runs against a buildForTest database (the callback
// looks the DAO up on INSTANCE, which buildForTest never sets), so this opens through production's own
// callback and then replays the seeding step with the production DAO and seed list, the same way
// CatalogIconFixTest pins the rename order.
@RunWith(AndroidJUnit4::class)
class CatalogSeedSurvivalTest {

    private companion object {
        const val TEST_DB = "catalog-seed-survival-test.db"
        const val CUSTOM = 1L
        const val CUSTOM_NAME = "League Custom Patch"
    }

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(Dispatchers.IO)

    @After
    fun tearDown() {
        context.deleteDatabase(TEST_DB)
    }

    @Test
    fun seedingTheCatalogLeavesALeaguePatchAloneAndAddsTheSeeds() {
        // A device that already has the default catalog and one patch the league added in the app: no icon
        // key, no photo. No callback here, so seeding has not run yet.
        val before = openWithoutCallback(context, TEST_DB)
        try {
            before.openHelper.writableDatabase.insertPatchType(CUSTOM, CUSTOM_NAME)
        } finally {
            before.close()
        }

        // Production's own on-open callback. Its seeding coroutine is a no-op here (it looks the DAO up
        // on INSTANCE, which buildForTest never sets), so the row is still exactly what was written.
        val reopened = AppDatabase.buildForTest(context, scope, TEST_DB)
        reopened.openHelper.writableDatabase
        try {
            assertEquals(
                "the on-open fixes must leave the league's row alone",
                1,
                reopened.countPatchTypesNamed(CUSTOM_NAME)
            )

            // The seeding coroutine cannot run here, so replay its step through the same production DAO
            // and seed list. The custom row must survive and the whole catalog must arrive beside it.
            runBlocking {
                reopened.patchTypeDao().insertAll(
                    DefaultPatchTypes.SEEDS.map {
                        PatchType(name = it.name, iconKey = it.iconKey, badgeText = it.badgeText)
                    }
                )
            }

            assertEquals(
                "the seed must not duplicate the league's row",
                1,
                reopened.countPatchTypesNamed(CUSTOM_NAME)
            )
            val custom = runBlocking { reopened.patchTypeDao().findByName(CUSTOM_NAME) }
            assertTrue("the league's row must still exist", custom != null)
            assertNull("the league's row keeps no icon key", custom?.iconKey)
            assertNull("the league's row keeps no photo", custom?.imagePath)
            assertEquals(
                "every seed must be present beside the league's row",
                DefaultPatchTypes.SEEDS.size + 1,
                reopened.countPatchTypes()
            )
        } finally {
            reopened.close()
        }
    }
}
