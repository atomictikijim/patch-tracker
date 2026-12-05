import XCTest

/// Navigation shared by the UI tests that look at the Patch Types tab — the seeded catalogue arrives there,
/// and a league-added custom patch has to survive the next launch beside it.
extension XCTestCase {

    /// Opens the Patch Types tab and waits for its list.
    func openPatchTypesTab(in app: XCUIApplication) {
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

    /// Scrolls the Patch Types list until a row whose label contains `name` is visible. Matches any
    /// element type because a row's children may be combined into the row for VoiceOver. Only scrolls
    /// forward, so callers check their rows in list order.
    @discardableResult
    func scrollToPatchTypeRow(containing name: String, in app: XCUIApplication, maxSwipes: Int = 14) -> Bool {
        let predicate = NSPredicate(format: "label CONTAINS %@", name)
        let row = app.descendants(matching: .any).matching(predicate).firstMatch
        if row.exists { return true }
        for _ in 0..<maxSwipes {
            app.swipeUp()
            if row.exists { return true }
        }
        return false
    }
}
