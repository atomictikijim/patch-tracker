import XCTest
@testable import PatchTracker

/// The order inside `DefaultPatchTypes.applyCatalogFixes`, the catalog step `Seeder` runs on every launch:
/// built-in patches are renamed in place *before* the seed list is compared. A store seeded before the rename
/// still holds `9-Ball 20-0 Shutout`, so without that order the store would come out with both the old row and
/// a fresh `20-0` — the duplicate pair. Mirrors Android's
/// `CatalogIconFixTest.renamingThePreRenameShutoutHappensBeforeTheSeedSoItCannotDuplicate`, but it can
/// only pin that order inside this pure function: the end-to-end half (a real pre-rename row in a real
/// store, then a real seed step) is Android's alone, because no iOS unit test may own a
/// `ModelContainer` (NOTES.md 2026-07-18) and a UI-test process cannot write into the app's store.
/// The tests use real
/// `PatchType` models — instantiating and mutating a `@Model` needs no SwiftData `ModelContainer`, only
/// `context.insert`/`save` do and those stay in `applyCatalogFixes(in:)` (NOTES.md 2026-07-18 forbids the
/// container, not the models).
final class SeederRenameTests: XCTestCase {

    func testAPreRenameShutoutComesOutAsTheNewNameWithNoSecondSeed() {
        // The state a store seeded before the rename is in: the old name only, so no `20-0` yet.
        let preRename = PatchType(name: "9-Ball 20-0 Shutout", iconKey: "shutout_9")

        let fixes = DefaultPatchTypes.applyCatalogFixes(to: [preRename])

        XCTAssertTrue(fixes.renamed)
        XCTAssertEqual(preRename.name, "20-0", "the existing row moved in place")
        XCTAssertFalse(
            fixes.missingSeeds.contains { $0.name == "20-0" },
            "the renamed row absorbs the seed instead of gaining a second 20-0 row"
        )
        XCTAssertTrue(
            fixes.missingSeeds.contains { $0.name == "8-Ball Clean Sweep" },
            "seeds the store never had are still missing"
        )
    }

    func testAStoreAlreadyHoldingTheNewNameRenamesNothingAndSeedsNothing() {
        let renamed = PatchType(name: "20-0", iconKey: "shutout_9")

        let fixes = DefaultPatchTypes.applyCatalogFixes(to: [renamed])

        XCTAssertFalse(fixes.renamed)
        XCTAssertEqual(renamed.name, "20-0")
        XCTAssertFalse(fixes.missingSeeds.contains { $0.name == "20-0" })
    }

    /// Every launch runs the step, so a second pass over the store the first one fixed and filled has
    /// to be a no-op: otherwise every launch would rewrite (and save) the whole catalog again.
    func testASecondCatalogPassChangesAndSeedsNothing() {
        let nine = PatchType(name: "9-Ball Clean Sweep", iconKey: "clean_sweep")
        let shutout = PatchType(name: "9-Ball 20-0 Shutout", iconKey: "shutout_9")

        let first = DefaultPatchTypes.applyCatalogFixes(to: [nine, shutout])
        XCTAssertTrue(first.changedAnything, "the first pass fixes the store")

        // The store as that pass left it: the two rows it fixed, plus the seeds it inserted.
        let store = [nine, shutout] + first.missingSeeds.map {
            PatchType(name: $0.name, iconKey: $0.iconKey, badgeText: $0.badgeText)
        }

        let second = DefaultPatchTypes.applyCatalogFixes(to: store)

        XCTAssertFalse(second.renamed, "nothing is renamed a second time")
        XCTAssertFalse(second.iconFixed, "nothing is re-keyed a second time")
        XCTAssertTrue(second.missingSeeds.isEmpty, "and no seed is missing a second time")
        XCTAssertFalse(second.changedAnything, "so the second launch saves nothing")
    }
}
