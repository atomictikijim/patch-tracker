import XCTest
@testable import PatchTracker

/// `DefaultPatchTypes.applyIconFixes` is the in-place half of the 8-ball/9-ball Clean Sweep split: the seed
/// now ships `clean_sweep_9`, but an existing store already holds the old shared `clean_sweep` key, and seeding
/// is insert-if-absent by name, so without the in-place update an upgraded iPhone keeps the one grey icon the
/// owner reported. The tests use real `PatchType` models — instantiating and mutating a `@Model` needs no
/// SwiftData `ModelContainer`, only `context.insert`/`save` do and those stay in
/// `applyCatalogFixes(in:)` (NOTES.md 2026-07-18 forbids the container, not the models).
final class SeederIconFixTests: XCTestCase {

    func testTheExistingNineBallCleanSweepMovesOffTheSharedGreyIcon() {
        // The state a store seeded before the fix is in: both Clean Sweeps on `clean_sweep`, plus a
        // league-added patch on the same key by a different name, which must not be touched.
        let eight = PatchType(name: "8-Ball Clean Sweep", iconKey: "clean_sweep")
        let nine = PatchType(name: "9-Ball Clean Sweep", iconKey: "clean_sweep")
        let custom = PatchType(name: "League Custom Patch", iconKey: "clean_sweep")

        XCTAssertTrue(DefaultPatchTypes.applyIconFixes(to: [eight, nine, custom]))

        XCTAssertEqual(nine.iconKey, "clean_sweep_9", "the existing 9-ball row moved in place")
        XCTAssertEqual(eight.iconKey, "clean_sweep", "the 8-ball row keeps its key (and so its blue icon)")
        XCTAssertEqual(custom.iconKey, "clean_sweep", "a league patch on another name is left alone")
    }

    func testNothingMovesWhenAStoreAlreadyHoldsTheNewKey() {
        let nine = PatchType(name: "9-Ball Clean Sweep", iconKey: "clean_sweep_9")

        XCTAssertFalse(DefaultPatchTypes.applyIconFixes(to: [nine]))
        XCTAssertEqual(nine.iconKey, "clean_sweep_9", "an already-fixed row is left alone")
        XCTAssertEqual(DefaultPatchTypes.iconFixes.count, 1, "only the Clean Sweep pair needed fixing")
    }
}
