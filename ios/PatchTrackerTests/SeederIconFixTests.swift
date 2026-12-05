import XCTest
@testable import PatchTracker

/// `DefaultPatchTypes.applyIconFixes` is the in-place half of the 8-ball/9-ball Clean Sweep split: the seed
/// now ships `clean_sweep_9`, but an existing store already holds the old shared `clean_sweep` key, and seeding
/// is insert-if-absent by name, so without the in-place update an upgraded iPhone keeps the one grey icon the
/// owner reported. `Seeder` hands the live models to this function; these tests hand it a plain fake, following
/// this project's rule that no iOS unit test constructs a SwiftData `ModelContainer` (see NOTES.md 2026-07-18).
final class SeederIconFixTests: XCTestCase {

    private final class FakePatchType: PatchTypeIconFixTarget {
        let name: String
        var iconKey: String?

        init(_ name: String, _ iconKey: String?) {
            self.name = name
            self.iconKey = iconKey
        }
    }

    func testTheExistingNineBallCleanSweepMovesOffTheSharedGreyIcon() {
        // The state a store seeded before the fix is in: both Clean Sweeps on `clean_sweep`, plus a
        // league-added patch on the same key by a different name, which must not be touched.
        let eight = FakePatchType("8-Ball Clean Sweep", "clean_sweep")
        let nine = FakePatchType("9-Ball Clean Sweep", "clean_sweep")
        let custom = FakePatchType("League Custom Patch", "clean_sweep")

        XCTAssertTrue(DefaultPatchTypes.applyIconFixes(to: [eight, nine, custom]))

        XCTAssertEqual(nine.iconKey, "clean_sweep_9", "the existing 9-ball row moved in place")
        XCTAssertEqual(eight.iconKey, "clean_sweep", "the 8-ball row keeps its key (and so its blue icon)")
        XCTAssertEqual(custom.iconKey, "clean_sweep", "a league patch on another name is left alone")
    }

    func testNothingMovesWhenAStoreAlreadyHoldsTheNewKey() {
        let nine = FakePatchType("9-Ball Clean Sweep", "clean_sweep_9")

        XCTAssertFalse(DefaultPatchTypes.applyIconFixes(to: [nine]))
        XCTAssertEqual(nine.iconKey, "clean_sweep_9", "an already-fixed row is left alone")
        XCTAssertEqual(DefaultPatchTypes.iconFixes.count, 1, "only the Clean Sweep pair needed fixing")
    }
}
