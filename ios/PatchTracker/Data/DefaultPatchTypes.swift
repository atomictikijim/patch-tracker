import Foundation
import SwiftData

/// The real patch catalog awarded across APA (American Poolplayers Association) leagues,
/// compiled from official league sites. `iconKey` selects a built-in icon category rendered by
/// `PatchIcon`; `badgeText` overlays a short label (skill level, score, or milestone count).
/// Mirrors the Android `DefaultPatchTypes.SEEDS`.
/// These functions take real `PatchType` models, which the tests construct directly: instantiating and
/// mutating a `@Model` needs no SwiftData `ModelContainer` — only `context.insert`/`context.save` do, and those
/// stay behind `applyCatalogFixes(in:)`. NOTES.md 2026-07-18 forbids the container in these tests, not the
/// models, so no protocol seam or fake target is needed here.
enum DefaultPatchTypes {
    struct Seed {
        let name: String
        let iconKey: String
        let badgeText: String?
        init(_ name: String, _ iconKey: String, _ badgeText: String? = nil) {
            self.name = name; self.iconKey = iconKey; self.badgeText = badgeText
        }
    }

    /// Built-in patches renamed since they shipped, old name to new. Seeding is insert-if-absent by
    /// unique name, so renaming a seed alone would leave every existing store holding both rows, with
    /// the awards already recorded pointing at the old one. `Seeder` applies these first, renaming the
    /// row in place so its identity — and those awards — carry over.
    static let renames: [String: String] = ["9-Ball 20-0 Shutout": "20-0"]

    struct IconFix {
        let name: String
        let from: String
        let to: String
    }

    /// Built-in patches whose icon key changed since they shipped, name and old key to new. Seeding is
    /// insert-if-absent by name, so changing a seed's `iconKey` alone would leave every existing
    /// store on the old key — the 8-ball and 9-ball Clean Sweeps both shipped as `clean_sweep`, one
    /// grey icon for two patches, which tell them apart in a small slot. `Seeder` applies these in
    /// place, guarded by the old key so a row that already carries something else is left alone.
    static let iconFixes: [IconFix] = [IconFix(name: "9-Ball Clean Sweep", from: "clean_sweep", to: "clean_sweep_9")]

    /// Applies [iconFixes] in place and returns whether anything moved. Guarded by the old key, so a store
    /// that already carries another key (an already-fixed row, or a league's own choice) is left alone.
    static func applyIconFixes(to types: [PatchType]) -> Bool {
        var fixed = false
        for fix in iconFixes {
            for type in types where type.name == fix.name && type.iconKey == fix.from {
                type.iconKey = fix.to
                fixed = true
            }
        }
        return fixed
    }

    /// What the catalog step did to a store, so `Seeder` can decide whether to save.
    struct CatalogFixes {
        let renamed: Bool
        let iconFixed: Bool
        let missingSeeds: [Seed]

        var changedAnything: Bool { renamed || iconFixed || !missingSeeds.isEmpty }
    }

    /// Renames built-in patches in place and returns whether anything moved. A row already holding the new
    /// name is left alone rather than colliding with the unique-name constraint.
    static func applyRenames(to types: [PatchType]) -> Bool {
        var renamed = false
        for (oldName, newName) in renames {
            guard !types.contains(where: { $0.name == newName }) else { continue }
            for type in types where type.name == oldName {
                type.name = newName
                renamed = true
            }
        }
        return renamed
    }

    /// The ordering rule `applyCatalogFixes(in:)` relies on, split out so it is unit-tested against real
    /// `PatchType` models: renames and icon-key fixes in place, then the seeds the store still lacks. Renames
    /// run first, so a store that still holds `9-Ball 20-0 Shutout` is already `20-0` when the seed list is
    /// compared — otherwise the store would gain a second `20-0` row beside the pre-rename one.
    static func applyCatalogFixes(to types: [PatchType]) -> CatalogFixes {
        let renamed = applyRenames(to: types)
        let iconFixed = applyIconFixes(to: types)
        let names = Set(types.map { $0.name })
        return CatalogFixes(
            renamed: renamed,
            iconFixed: iconFixed,
            missingSeeds: seeds.filter { !names.contains($0.name) }
        )
    }

    /// The whole catalog step `Seeder` runs on every launch, together and in order — fetch, renames and icon
    /// fixes, then the seeds the store still lacks, then one save. `Seeder` is a single call to this, so it has
    /// no sequence of its own and cannot compute a seed set behind the ordering rule's back. Not unit-testable
    /// as a whole without a `ModelContainer` (NOTES.md 2026-07-18); the order it follows is pinned through
    /// `applyCatalogFixes(to:)`.
    static func applyCatalogFixes(in context: ModelContext) {
        let existing = (try? context.fetch(FetchDescriptor<PatchType>())) ?? []
        let fixes = applyCatalogFixes(to: existing)
        for seed in fixes.missingSeeds {
            context.insert(PatchType(name: seed.name, iconKey: seed.iconKey, badgeText: seed.badgeText))
        }
        if fixes.changedAnything {
            try? context.save()
        }
    }

    static let seeds: [Seed] = [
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
        Seed("MVP", "mvp"),
    ]
}
