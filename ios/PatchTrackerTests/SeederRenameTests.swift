import XCTest
@testable import PatchTracker

/// The order inside `DefaultPatchTypes.applyCatalogFixes`, the catalog step `Seeder` runs on every launch:
/// built-in patches are renamed in place *before* the seed list is compared. A store seeded before the
/// rename still holds `9-Ball 20-0 Shutout`, so without that order the store would come out with both the
/// old row and a fresh `20-0` — the duplicate pair. Mirrors Android's
/// `CatalogIconFixTest.renamingThePreRenameShutoutHappensBeforeTheSeedSoItCannotDuplicate`, and is driven by
/// a plain fake because no iOS unit test may construct a SwiftData `ModelContainer` (NOTES.md 2026-07-18).
final class SeederRenameTests: XCTestCase {

    private final class FakePatchType: PatchTypeCatalogTarget {
        var name: String
        var iconKey: String?

        init(_ name: String, _ iconKey: String?) {
            self.name = name
            self.iconKey = iconKey
        }
    }

    func testAPreRenameShutoutComesOutAsTheNewNameWithNoSecondSeed() {
        // The state a store seeded before the rename is in: the old name only, so no `20-0` yet.
        let preRename = FakePatchType("9-Ball 20-0 Shutout", "shutout_9")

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
        let parsed = FakePatchType("20-0", "shutout_9")

        let fixes = DefaultPatchTypes.applyCatalogFixes(to: [parsed])

        XCTAssertFalse(fixes.renamed)
        XCTAssertEqual(parsed.name, "20-0")
        XCTAssertFalse(fixes.missingSeeds.contains { $0.name == "20-0" })
    }
}
