package com.prolocity.patchtracker.data

/**
 * The real patch catalog awarded across APA (American Poolplayers Association) leagues,
 * compiled from official league sites (stny.apaleagues.com, tampabay.apaleagues.com,
 * setx.apaleagues.com). iconKey selects a built-in icon category rendered by PatchTypeIcon;
 * badgeText overlays a short label (skill level number, score, or milestone count).
 */
object DefaultPatchTypes {

    data class Seed(val name: String, val iconKey: String, val badgeText: String? = null)

    /**
     * Built-in patches renamed since they shipped, old name to new. Seeding below is insert-if-absent
     * by unique name, so renaming a seed alone would leave every existing device holding both rows,
     * with the awards already recorded pointing at the old one. `AppDatabase`'s on-open callback
     * applies these first, renaming the row in place so its id — and those awards — carry over.
     */
    val RENAMES = mapOf("9-Ball 20-0 Shutout" to "20-0")

    data class IconFix(val name: String, val from: String, val to: String)

    /**
     * Built-in patches whose icon key changed since they shipped, name and old key to new. Seeding is
     * insert-if-absent by name, so changing a seed's `iconKey` alone would leave every existing
     * device on the old key — the 8-ball and 9-ball Clean Sweeps both shipped as `clean_sweep`, one
     * grey icon for two patches, which tell them apart in a small slot. `AppDatabase`'s on-open
     * callback applies these in place, guarded by the old key so a row that already carries
     * something else is left alone.
     */
    val ICON_FIXES = listOf(IconFix("9-Ball Clean Sweep", "clean_sweep", "clean_sweep_9"))

    val SEEDS = listOf(
        // Leadership patches
        Seed("Division Rep", "division_rep"),
        Seed("Team Captain", "captain"),
        Seed("Team Co-Captain", "cocaptain"),

        // 8-Ball patches
        Seed("8-Ball on the Break", "on_break_8"),
        Seed("8-Ball Break and Run", "break_run_8"),
        Seed("8-Ball Mini Slam", "mini_slam_8"),
        Seed("8-Ball Clean Sweep", "clean_sweep"),
        Seed("Rackless", "rackless"),
        Seed("I Beat a 6 (8-Ball)", "beat_8", "6"),
        Seed("I Beat a 7 (8-Ball)", "beat_8", "7"),

        // 9-Ball patches
        Seed("9-Ball on the Snap", "on_break_9"),
        Seed("9-Ball Break and Run", "break_run_9"),
        Seed("9-Ball Mini Slam", "mini_slam_9"),
        Seed("9-Ball Clean Sweep", "clean_sweep_9"),
        Seed("20-0", "shutout_9", "20-0"),
        Seed("I Beat a 7 (9-Ball)", "beat_9", "7"),
        Seed("I Beat an 8 (9-Ball)", "beat_9", "8"),
        Seed("I Beat a 9 (9-Ball)", "beat_9", "9"),

        // Miscellaneous patches
        Seed("Grand Slam", "grand_slam"),
        Seed("I Won My First Match", "first_win"),
        Seed("Good Sportsmanship", "sportsmanship"),
        Seed("I Beat the League Operator", "beat_operator"),
        Seed("MVP", "mvp")
    )
}
