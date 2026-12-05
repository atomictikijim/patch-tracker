package com.prolocity.patchtracker.ui.components

import com.prolocity.patchtracker.R

/**
 * The catalog's own artwork: the physical APA patch for each seeded patch type, as photographed for
 * the league's patch store, cut out of its studio-white background into a transparent PNG (see
 * NOTES.md 2026-12-05).
 *
 * Keyed by the seeded patch **name** rather than by `iconKey`, because several seeds share one icon
 * category (all three "I Beat a …" 9-ball patches are `beat_9`) while each has its own patch. Custom
 * patch types and seeded patches with no photo here fall back to the icon system in `PatchIcons.kt`,
 * and a photo the league captures itself still wins over this artwork.
 */
object BundledPatchPhotos {

    val BY_PATCH_NAME: Map<String, Int> = mapOf(
        "8-Ball on the Break" to R.drawable.patch_8_ball_on_the_break,
        "9-Ball on the Snap" to R.drawable.patch_9_ball_on_the_snap,
        "8-Ball Break and Run" to R.drawable.patch_8_ball_break_and_run,
        "9-Ball Break and Run" to R.drawable.patch_9_ball_break_and_run,
        "8-Ball Mini Slam" to R.drawable.patch_8_ball_mini_slam,
        "9-Ball Mini Slam" to R.drawable.patch_9_ball_mini_slam,
        "8-Ball Clean Sweep" to R.drawable.patch_8_ball_clean_sweep,
        "9-Ball Clean Sweep" to R.drawable.patch_9_ball_clean_sweep,
        "Rackless" to R.drawable.patch_rackless,
        "20-0" to R.drawable.patch_20_0,
        "I Beat a 6 (8-Ball)" to R.drawable.patch_beat_a_6_8_ball,
        "I Beat a 7 (8-Ball)" to R.drawable.patch_beat_a_7_8_ball,
        "I Beat a 7 (9-Ball)" to R.drawable.patch_beat_a_7_9_ball,
        "I Beat an 8 (9-Ball)" to R.drawable.patch_beat_an_8_9_ball,
        "I Beat a 9 (9-Ball)" to R.drawable.patch_beat_a_9_9_ball,
        "Team Captain" to R.drawable.patch_team_captain
    )

    /** The bundled artwork for [patchName], or null when this patch has none. */
    fun drawableFor(patchName: String): Int? = BY_PATCH_NAME[patchName]
}
