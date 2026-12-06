import XCTest
@testable import PatchTracker

final class DefaultPatchTypesTests: XCTestCase {
    /// `shared/default-patches.csv` is the one list the Android and iOS unit tests both compare
    /// against (XcodeGen bundles it into this target, and the Android test reads the same file as a
    /// unit-test resource), so a seed added, renamed or dropped on one platform alone fails right
    /// here. The old count-only check could not see a one-platform rename, and nothing pinned the
    /// shared list at all.
    func testTheCatalogMatchesTheSharedListBothPlatformsTest() {
        XCTAssertEqual(sharedCatalog(), catalogByKey())
    }

    private func catalogByKey() -> [String: String] {
        Dictionary(uniqueKeysWithValues: DefaultPatchTypes.seeds.map {
            ($0.name, "\($0.iconKey)|\($0.badgeText ?? "")")
        })
    }

    /// The shared catalog, name to "iconKey|badgeText".
    private func sharedCatalog() -> [String: String] {
        guard let url = Bundle(for: DefaultPatchTypesTests.self)
            .url(forResource: "default-patches", withExtension: "csv")
        else {
            XCTFail("default-patches.csv is missing from this test bundle")
            return [:]
        }
        let text = (try? String(contentsOf: url, encoding: .utf8)) ?? ""
        var catalog: [String: String] = [:]
        for line in text.components(separatedBy: .newlines).dropFirst() where !line.isEmpty {
            let cells = line.components(separatedBy: ",")
            guard cells.count == 3 else {
                XCTFail("a shared catalog row needs three cells: \(line)")
                continue
            }
            catalog[cells[0]] = "\(cells[1])|\(cells[2])"
        }
        return catalog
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

    /// The one rename has its own test in `SeederRenameTests`; these are the rules a second one has
    /// to satisfy too, or the store would be left on a name the catalog never offers.
    func testEveryRenamePointsAtASeededNameAndTheOldNameIsGone() {
        XCTAssertFalse(DefaultPatchTypes.renames.isEmpty)
        for (old, new) in DefaultPatchTypes.renames {
            XCTAssertNotEqual(old, new, "a rename must change the name")
            XCTAssertTrue(
                DefaultPatchTypes.seeds.contains { $0.name == new },
                "\(old) renames to \(new), which is not seeded"
            )
            XCTAssertFalse(
                DefaultPatchTypes.seeds.contains { $0.name == old },
                "\(old) is still seeded, so the rename would come back beside \(new)"
            )
        }
    }

    /// The same for a second icon fix: the fix only reaches a device already holding the old key, so
    /// its seed has to carry the new one and the two keys cannot match.
    func testEveryIconFixPointsAtItsSeedAndChangesTheKey() {
        XCTAssertFalse(DefaultPatchTypes.iconFixes.isEmpty)
        for fix in DefaultPatchTypes.iconFixes {
            XCTAssertNotEqual(fix.from, fix.to, "\(fix.name)'s fix must change the key")
            XCTAssertEqual(
                DefaultPatchTypes.seeds.first { $0.name == fix.name }?.iconKey,
                fix.to,
                "\(fix.name)'s seed must already carry the fixed key"
            )
        }
    }

    func testEveryBeatPatchHasABadge() {
        let beatSeeds = DefaultPatchTypes.seeds.filter { $0.iconKey == "beat_8" || $0.iconKey == "beat_9" }
        XCTAssertFalse(beatSeeds.isEmpty)
        for seed in beatSeeds {
            XCTAssertNotNil(seed.badgeText, "\(seed.name) should carry a badgeText")
        }
    }
}
