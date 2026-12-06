package com.prolocity.patchtracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The seeded catalog is insert-if-absent by unique name, so a renamed built-in patch has to be moved
// in place (AppDatabase's on-open renames) and must not be left in the seed list: a name left behind
// would be re-inserted on the next launch of every upgraded device, giving two patches for one award
// and splitting the awards already recorded between them.
class DefaultPatchTypesTest {

    @Test
    fun theTwentyZeroShutoutIsSeededUnderItsPlainNameOnly() {
        val shutouts = DefaultPatchTypes.SEEDS.filter { it.iconKey == "shutout_9" }
        assertEquals(1, shutouts.size)
        assertEquals("20-0", shutouts.single().name)
        assertEquals("20-0", shutouts.single().badgeText)
        assertFalse(DefaultPatchTypes.SEEDS.any { it.name == "9-Ball 20-0 Shutout" })
    }

    @Test
    fun theOldNameIsCarriedOverToTheNewOne() {
        assertEquals("20-0", DefaultPatchTypes.RENAMES["9-Ball 20-0 Shutout"])
    }

    @Test
    fun noTwoSeedsDrawTheSameSmallIcon() {
        // Below 32 dp a patch shows its coloured icon and its badge, so two seeds sharing both look
        // identical in a picker. The two Clean Sweeps did exactly that — both `clean_sweep`, grey
        // sparkles, no badge — and a photo only rescued them at 40 dp.
        val clashes = DefaultPatchTypes.SEEDS
            .groupBy { it.iconKey to it.badgeText }
            .filterValues { it.size > 1 }
        assertTrue("seeds sharing one small icon: ${clashes.mapValues { it.value.map { seed -> seed.name } }}", clashes.isEmpty())
    }

    @Test
    fun theCleanSweepPairHasItsOwnSmallIcons() {
        assertEquals("clean_sweep", DefaultPatchTypes.SEEDS.single { it.name == "8-Ball Clean Sweep" }.iconKey)
        assertEquals("clean_sweep_9", DefaultPatchTypes.SEEDS.single { it.name == "9-Ball Clean Sweep" }.iconKey)
    }

    @Test
    fun theIconKeyFixMovesTheNineBallCleanSweepInPlace() {
        // Changing the seed alone cannot reach a row that already exists, so the fix must stay paired
        // with it: guarded by the old key and named for a seeded patch.
        val fix = DefaultPatchTypes.ICON_FIXES.single()
        assertEquals("9-Ball Clean Sweep", fix.name)
        assertEquals("clean_sweep", fix.from)
        assertEquals("clean_sweep_9", fix.to)
        assertEquals(fix.to, DefaultPatchTypes.SEEDS.single { it.name == fix.name }.iconKey)
    }

    @Test
    fun theCatalogMatchesTheSharedListBothPlatformsTest() {
        // shared/default-patches.csv is the one list the Android and iOS unit tests both compare
        // against, so a seed added, renamed or dropped on one platform alone fails right here. The
        // iOS-only count could not see a one-platform rename, and nothing pinned Android's names.
        val catalog = DefaultPatchTypes.SEEDS.associate {
            it.name to it.iconKey + "|" + (it.badgeText ?: "")
        }
        assertEquals("the catalog must be the shared list", sharedCatalog(), catalog)
    }

    @Test
    fun everyRenamePointsAtASeededNameAndTheOldNameIsGone() {
        // The one rename has its own test; these are the rules a second one has to satisfy too, or
        // the store would be left on a name the catalog never offers.
        DefaultPatchTypes.RENAMES.forEach { (from, to) ->
            assertNotEquals("a rename must change the name", from, to)
            assertTrue(
                from + " renames to " + to + ", which is not seeded",
                DefaultPatchTypes.SEEDS.any { it.name == to }
            )
            assertFalse(
                from + " is still seeded, so the rename would come back beside " + to,
                DefaultPatchTypes.SEEDS.any { it.name == from }
            )
        }
    }

    @Test
    fun everyIconFixPointsAtItsSeedAndChangesTheKey() {
        // The same for a second icon fix: the fix only reaches a device already holding the old key,
        // so its seed has to carry the new one and the two keys cannot match.
        DefaultPatchTypes.ICON_FIXES.forEach { fix ->
            assertNotEquals(fix.name + "'s fix must change the key", fix.from, fix.to)
            assertEquals(
                fix.name + "'s seed must already carry the fixed key",
                fix.to,
                DefaultPatchTypes.SEEDS.single { it.name == fix.name }.iconKey
            )
        }
    }

    /** The shared catalog from `shared/default-patches.csv`, name to "iconKey|badgeText". */
    private fun sharedCatalog(): Map<String, String> {
        val text = javaClass.getResourceAsStream("/default-patches.csv")
            ?.bufferedReader()
            ?.use { it.readText() }
            ?: error("default-patches.csv is missing from the unit-test resources")
        return text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .drop(1) // the header: name,iconKey,badgeText
            .associate { line ->
                val cells = line.split(',')
                require(cells.size == 3) { "a shared catalog row needs three cells: " + line }
                cells[0] to cells[1] + "|" + cells[2]
            }
    }

    @Test
    fun seedNamesAreUnique() {
        // The unique index on patch_types.name depends on this, and an accidental duplicate would
        // silently drop one seed on a fresh install.
        assertEquals(DefaultPatchTypes.SEEDS.size, DefaultPatchTypes.SEEDS.map { it.name }.distinct().size)
        assertTrue(DefaultPatchTypes.SEEDS.none { it.name.isBlank() })
    }
}
