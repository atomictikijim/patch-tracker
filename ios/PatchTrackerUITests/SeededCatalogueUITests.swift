import XCTest

/// The fetch/insert/save hop of the catalog step: everything else in
/// `DefaultPatchTypes.applyCatalogFixes(in:)` is a pure function with unit tests, but whether a launch
/// actually gets the seeds into SwiftData needs the app's own `ModelContainer`, which no unit test may
/// build (NOTES.md 2026-07-18). So this drives the real app instead: after launch, the Patch Types tab
/// must list every seed in the catalogue.
///
/// On a UI-test run the simulator starts with no app data, so the first launch is a fresh install — that
/// is the check this test exists for. Seeding only inserts what is absent, so the same assertions hold on
/// every later launch in the run as well, which is why this can run in any order.
///
/// A UI-test bundle runs in its own process and cannot import the app module, so the expected names come
/// from `shared/default-patches.csv` (bundled into this target by XcodeGen, the same file both
/// platforms' unit tests compare every field against) instead of a second hand-typed list. The walks below
/// collect labels and scroll, so they do not depend on the order.
final class SeededCatalogueUITests: XCTestCase {

    /// The shared catalog's names (`shared/default-patches.csv`, bundled into this target by XcodeGen),
    /// so a seed added or renamed on either platform fails here instead of living as a second list. Only
    /// names: the unit tests on both platforms compare every field.
    private var seededNames: [String] {
        guard let url = Bundle(for: SeededCatalogueUITests.self)
            .url(forResource: "default-patches", withExtension: "csv")
        else {
            XCTFail("default-patches.csv is missing from the UI-test bundle")
            return []
        }
        let text = (try? String(contentsOf: url, encoding: .utf8)) ?? ""
        return text.components(separatedBy: .newlines).dropFirst()
            .filter { !$0.isEmpty }
            .map { $0.components(separatedBy: ",")[0] }
    }

    override func setUpWithError() throws {
        continueAfterFailure = false
    }

    func testLaunchSeedsTheWholeCatalogueIntoTheStoreExactlyOnce() throws {
        let app = XCUIApplication()
        app.launch()

        openPatchTypesTab(in: app)

        // Walk the list from top to bottom, collecting every label on screen: a row's children are
        // combined for VoiceOver, so a seeded name may arrive as part of a longer label. Stops early once
        // swiping stops revealing anything new, and is bounded so a broken list cannot spin forever.
        var labels: Set<String> = []
        var swipesWithoutNewLabels = 0
        for _ in 0..<14 {
            let before = labels.count
            for element in app.descendants(matching: .any).allElementsBoundByIndex {
                if !element.label.isEmpty { labels.insert(element.label) }
            }
            if labels.count == before {
                swipesWithoutNewLabels += 1
                if swipesWithoutNewLabels >= 3 { break }
            } else {
                swipesWithoutNewLabels = 0
            }
            app.swipeUp()
        }

        let missing = seededNames.filter { name in !labels.contains { $0.contains(name) } }
        XCTAssertTrue(
            missing.isEmpty,
            "The launch must seed the whole catalogue; missing from Patch Types: \(missing).\n\(app.debugDescription)"
        )

        // Present is not enough: seeding is insert-if-absent by unique name, so a duplicate row is the
        // failure it exists to prevent. A row is either one combined cell or one plain label (never
        // both), so a duplicated pair shows two of its own form wherever it is visible — and the
        // duplicates sort next to each other, which is why one snapshot is enough to see both.
        var counts: [String: Int] = [:]
        var swipesWithoutNewRows = 0
        for _ in 0..<14 {
            let before = counts.count
            for name in seededNames {
                let exact = app.staticTexts.matching(NSPredicate(format: "label == %@", name)).count
                let combined = app.cells.matching(NSPredicate(format: "label CONTAINS %@", name)).count
                let visible = max(exact, combined)
                if visible > 0 {
                    counts[name] = max(counts[name] ?? 0, visible)
                }
            }
            if counts.count == before {
                swipesWithoutNewRows += 1
                if swipesWithoutNewRows >= 3 { break }
            } else {
                swipesWithoutNewRows = 0
            }
            app.swipeUp()
        }

        let duplicated = seededNames.filter { (counts[$0] ?? 0) > 1 }
        XCTAssertTrue(
            duplicated.isEmpty,
            "Each seeded patch must be listed once; listed more than once: \(duplicated).\n\(app.debugDescription)"
        )
    }
}

