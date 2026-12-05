import XCTest
@testable import PatchTracker

/// The order inside `DefaultPatchTypes.applyCatalogFixes`, the catalog step `Seeder` runs on every launch:
/// built-in patches are renamed in place *before* the seed list is compared. A store seeded before the rename
/// still holds `9-Ball 20-0 Shutout`, so without that order the store would come out with both the old row and
/// a fresh `20-0` — the duplicate pair. Mirrors Android's
/// `CatalogIconFixTest.renamingThePreRenameShutoutHappensBeforeTheSeedSoItCannotDuplicate`. The tests use real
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
}
