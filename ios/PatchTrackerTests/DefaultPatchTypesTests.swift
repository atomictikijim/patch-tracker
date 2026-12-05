import XCTest
@testable import PatchTracker

final class DefaultPatchTypesTests: XCTestCase {
    // Mirrors app/src/main/.../data/DefaultPatchTypes.kt — the two catalogs must stay in sync.
    func testSeedCountMatchesAndroidCatalog() {
        XCTAssertEqual(DefaultPatchTypes.seeds.count, 23)
    }

    func testSeedNamesAreUnique() {
        let names = DefaultPatchTypes.seeds.map(\.name)
        XCTAssertEqual(Set(names).count, names.count)
    }

    /// Below 32 pt a patch shows its coloured icon and its badge, so two seeds sharing both look
    /// identical in a picker. The two Clean Sweeps did exactly that — both `clean_sweep`, grey
    /// sparkles, no badge — and a photo only rescued them at 40 pt.
    func testNoTwoSeedsDrawTheSameSmallIcon() {
        var seen: [String: String] = [:]
        for seed in DefaultPatchTypes.seeds {
            let key = "\(seed.iconKey)|\(seed.badgeText ?? "")"
            if let other = seen[key] {
                XCTFail("\(seed.name) and \(other) draw the same small icon (\(key))")
            }
            seen[key] = seed.name
        }
    }

    func testTheCleanSweepPairHasItsOwnSmallIcons() {
        XCTAssertEqual(DefaultPatchTypes.seeds.first { $0.name == "8-Ball Clean Sweep" }?.iconKey, "clean_sweep")
        XCTAssertEqual(DefaultPatchTypes.seeds.first { $0.name == "9-Ball Clean Sweep" }?.iconKey, "clean_sweep_9")
    }

    func testEverySeedHasAnIconSpec() {
        for seed in DefaultPatchTypes.seeds {
            XCTAssertTrue(hasIconSpec(seed.iconKey), "\(seed.name) has no icon spec for \(seed.iconKey)")
        }
    }

    func testTheIconKeyFixMovesTheNineBallCleanSweepInPlace() {
        // Changing the seed alone cannot reach a row that already exists, so the fix must stay paired
        // with it: guarded by the old key and named for a seeded patch.
        let fix = DefaultPatchTypes.iconFixes.first
        XCTAssertEqual(DefaultPatchTypes.iconFixes.count, 1)
        XCTAssertEqual(fix?.name, "9-Ball Clean Sweep")
        XCTAssertEqual(fix?.from, "clean_sweep")
        XCTAssertEqual(fix?.to, "clean_sweep_9")
        XCTAssertEqual(fix.map { $0.to }, DefaultPatchTypes.seeds.first { $0.name == "9-Ball Clean Sweep" }?.iconKey)
        XCTAssertTrue(hasIconSpec(fix?.to))
    }

    func testEveryBeatPatchHasABadge() {
        let beatSeeds = DefaultPatchTypes.seeds.filter { $0.iconKey == "beat_8" || $0.iconKey == "beat_9" }
        XCTAssertFalse(beatSeeds.isEmpty)
        for seed in beatSeeds {
            XCTAssertNotNil(seed.badgeText, "\(seed.name) should carry a badgeText")
        }
    }
}
