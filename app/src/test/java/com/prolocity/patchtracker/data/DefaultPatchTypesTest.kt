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
    fun seedNamesAreUnique() {
        // The unique index on patch_types.name depends on this, and an accidental duplicate would
        // silently drop one seed on a fresh install.
        assertEquals(DefaultPatchTypes.SEEDS.size, DefaultPatchTypes.SEEDS.map { it.name }.distinct().size)
        assertTrue(DefaultPatchTypes.SEEDS.none { it.name.isBlank() })
    }
}
