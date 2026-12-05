package com.prolocity.patchtracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun seedNamesAreUnique() {
        // The unique index on patch_types.name depends on this, and an accidental duplicate would
        // silently drop one seed on a fresh install.
        assertEquals(DefaultPatchTypes.SEEDS.size, DefaultPatchTypes.SEEDS.map { it.name }.distinct().size)
        assertTrue(DefaultPatchTypes.SEEDS.none { it.name.isBlank() })
    }
}
