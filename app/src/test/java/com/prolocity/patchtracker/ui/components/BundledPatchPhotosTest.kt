package com.prolocity.patchtracker.ui.components

import com.prolocity.patchtracker.data.DefaultPatchTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// The bundled artwork is keyed by the seeded patch name, which is the only thing tying a store photo
// to a catalog entry. A seed renamed without its photo (or a typo in the map) would silently drop the
// patch back to a generic icon, so both directions are pinned here.
class BundledPatchPhotosTest {

    @Test
    fun everyBundledPhotoBelongsToASeededPatch() {
        val seeds = DefaultPatchTypes.SEEDS.map { it.name }.toSet()
        BundledPatchPhotos.BY_PATCH_NAME.keys.forEach { name ->
            assertTrue("$name is not a seeded patch name", name in seeds)
        }
    }

    @Test
    fun thePatchStoreArtworkCoversEverySeededPatchTheStorePhotographs() {
        // The sixteen patches the league's store photographs; a missing one here means an asset went
        // missing rather than that the catalog changed.
        assertEquals(16, BundledPatchPhotos.BY_PATCH_NAME.size)
        listOf(
            "8-Ball on the Break",
            "9-Ball on the Snap",
            "8-Ball Break and Run",
            "9-Ball Break and Run",
            "8-Ball Mini Slam",
            "9-Ball Mini Slam",
            "8-Ball Clean Sweep",
            "9-Ball Clean Sweep",
            "Rackless",
            "20-0",
            "I Beat a 6 (8-Ball)",
            "I Beat a 7 (8-Ball)",
            "I Beat a 7 (9-Ball)",
            "I Beat an 8 (9-Ball)",
            "I Beat a 9 (9-Ball)",
            "Team Captain"
        ).forEach { name ->
            assertTrue("$name has no bundled artwork", BundledPatchPhotos.BY_PATCH_NAME.containsKey(name))
        }
    }

    @Test
    fun customPatchesGetNoBundledArtwork() {
        assertEquals(null, BundledPatchPhotos.drawableFor("My League Patch"))
    }

    @Test
    fun tinyIconSlotsKeepTheColouredIconAndItsBadge() {
        // The 24 dp list rows and the 28 dp patch-type pickers are where the photos blur together
        // (the 8-ball and 9-ball "I Beat a 7" are the same artwork); the colour and the skill-number
        // badge tell them apart, so those slots must not draw the photo. A 40 dp row still does.
        assertFalse(usesBundledPhoto(24f))
        assertFalse(usesBundledPhoto(28f))
        assertTrue(usesBundledPhoto(BUNDLED_PHOTO_MIN_SIZE_DP))
        assertTrue(usesBundledPhoto(40f))
    }
}
