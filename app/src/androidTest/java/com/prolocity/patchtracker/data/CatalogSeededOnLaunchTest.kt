package com.prolocity.patchtracker.data

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.prolocity.patchtracker.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

// The last uncovered part of the catalog step: seeding runs from production's on-open callback against the
// app's own database, and only then — it looks the DAO up on `INSTANCE`, which `buildForTest` deliberately
// never sets, so the other catalog tests replay the seed step instead. This launches the real app, whose
// `PatchTrackerApplication` opens the database through `getInstance`, and waits for the seeding coroutine
// before asserting the whole catalog is in the store. That is the Android half of the iOS
// `SeededCatalogueUITests`. Seeding only inserts what is absent, so the assertions hold on a fresh install
// and on an install whose catalog already exists alike, which is why this can run on the owner's own
// tablet as well as CI's fresh emulator: it reads the app's database and never deletes anything, and the
// only writes are the ones every launch already makes.
@RunWith(AndroidJUnit4::class)
class CatalogSeededOnLaunchTest {

    private companion object {
        const val SEEDING_TIMEOUT_MS = 20_000L
    }

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(Dispatchers.IO)

    @Test
    fun launchingTheAppSeedsTheWholeCatalog() {
        ActivityScenario.launch(MainActivity::class.java).use {
            // The callback's seeding runs on a coroutine after the database opens, so wait for it to
            // finish rather than reading straight after launch. The database is the one the app itself
            // opened, never a second file: this test must see what the launch actually seeded.
            val database = AppDatabase.getInstance(context, scope)
            val deadline = System.currentTimeMillis() + SEEDING_TIMEOUT_MS
            while (database.countPatchTypes() < DefaultPatchTypes.SEEDS.size &&
                System.currentTimeMillis() < deadline
            ) {
                Thread.sleep(100)
            }

            val missing = DefaultPatchTypes.SEEDS
                .filter { database.countPatchTypesNamed(it.name) != 1 }
                .map { it.name }
            assertEquals(
                "the launch must seed the whole catalog, once each",
                emptyList<String>(),
                missing
            )
        }
    }
}
