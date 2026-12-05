package com.prolocity.patchtracker.ui.components

import com.prolocity.patchtracker.data.DefaultPatchTypes
import org.junit.Assert.assertTrue
import org.junit.Test

// A seed's iconKey is only a string: a typo (or a seed changed without its spec) would silently drop
// the patch to the generic fallback icon instead of failing anywhere.
class PatchIconSpecsTest {

    @Test
    fun everySeedHasAnIconSpec() {
        val missing = DefaultPatchTypes.SEEDS.map { it.iconKey }.filterNot { hasIconSpec(it) }
        assertTrue("seeds with no icon spec: $missing", missing.isEmpty())
    }

    @Test
    fun everyIconFixLandsOnASpecAndAChangedSeed() {
        DefaultPatchTypes.ICON_FIXES.forEach { fix ->
            assertTrue("${fix.name} is not a seeded patch", DefaultPatchTypes.SEEDS.any { it.name == fix.name })
            assertTrue("${fix.to} has no icon spec", hasIconSpec(fix.to))
            assertTrue("${fix.from} is not a spec either", hasIconSpec(fix.from))
        }
    }
}
