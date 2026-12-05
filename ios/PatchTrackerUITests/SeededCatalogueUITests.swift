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
/// A UI-test bundle runs in its own process and cannot import the app module, so the expected names are
/// spelled out here; `DefaultPatchTypesTests.testSeedCountMatchesAndroidCatalog` keeps the count itself in
/// step with the catalog. The list is sorted by name in the app, and the collection below walks the whole
/// list, so this does not depend on the order.
final class SeededCatalogueUITests: XCTestCase {

    /// `DefaultPatchTypes.seeds`, all 23 of them.
    private let seededNames = [
        "20-0",
        "8-Ball Break and Run",
        "8-Ball Clean Sweep",
        "8-Ball Mini Slam",
        "8-Ball on the Break",
        "9-Ball Break and Run",
        "9-Ball Clean Sweep",
        "9-Ball Mini Slam",
        "9-Ball on the Snap",
        "Division Rep",
        "Good Sportsmanship",
        "Grand Slam",
        "I Beat a 6 (8-Ball)",
        "I Beat a 7 (8-Ball)",
        "I Beat a 7 (9-Ball)",
        "I Beat a 9 (9-Ball)",
        "I Beat an 8 (9-Ball)",
        "I Beat the League Operator",
        "I Won My First Match",
        "MVP",
        "Rackless",
        "Team Captain",
        "Team Co-Captain",
    ]

    override func setUpWithError() throws {
        continueAfterFailure = false
    }

    func testLaunchSeedsTheWholeCatalogueIntoTheStore() throws {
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
    }

    // MARK: - Navigation

    private func openPatchTypesTab(in app: XCUIApplication) {
        // `launch()` returns before the first frame renders, so wait for the tab bar rather than
        // querying straight away.
        _ = app.tabBars.firstMatch.waitForExistence(timeout: 20)
        // iOS 26 draws the tab bar as its own floating control, so the tab may be a plain button
        // rather than one inside `app.tabBars`.
        let inTabBar = app.tabBars.buttons["Patch Types"]
        if inTabBar.exists {
            inTabBar.tap()
        } else {
            let tab = app.buttons["Patch Types"]
            XCTAssertTrue(tab.waitForExistence(timeout: 10), "The Patch Types tab should exist.\n\(app.debugDescription)")
            tab.tap()
        }
        if !app.navigationBars["Patch Types"].waitForExistence(timeout: 10) {
            XCTFail("Selecting the Patch Types tab did not show the list.\n\(app.debugDescription)")
        }
    }
}
