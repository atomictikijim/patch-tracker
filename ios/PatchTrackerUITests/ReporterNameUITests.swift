import XCTest

/// The reporter-name guard, driven through the real UI instead of a unit test: a name the endpoint
/// would reject has to say why and disable Sync *before* the rep taps it, and shortening the name
/// has to clear both.
///
/// The app is seeded with launch arguments, because a UI-test process cannot touch the app's
/// SwiftData store: `-league_report_url`/`-league_report_token` land in `UserDefaults`' argument
/// domain (so `SyncSettings.isConfigured` is true), `--uitest-seed-finalized-session` makes the
/// app itself add one finalized session with a waiting upload body, and
/// `--uitest-reset-league-reporting` blanks the reporter identity a previous run left behind — the
/// identity is then typed in through the sheet, because a launch argument would shadow anything the
/// app saves while it runs. Nothing here talks to the network — Sync is only inspected, never tapped.
final class ReporterNameUITests: XCTestCase {
    private let tooLongName = String(repeating: "A", count: 41)
    private let longestAllowedName = String(repeating: "A", count: 40)
    private let reasonFragment = "must be 40 characters or fewer"
    private let divisionReasonFragment = "Each division in League Reporting must be 3 digits"

    override func setUpWithError() throws {
        continueAfterFailure = false
    }

    func testReporterNameGuardBlocksThenClearsSync() throws {
        let app = XCUIApplication()
        app.launchArguments = [
            "-league_report_url", "http://127.0.0.1:9/exec",
            "-league_report_token", "uitest-token",
            "--uitest-seed-finalized-session",
            "--uitest-reset-league-reporting",
        ]
        app.launch()

        // A blank name is fine, so Sync stays usable and says nothing.
        openSeededSession(in: app)
        XCTAssertTrue(exists(syncNowButton(in: app), in: app), "A finalized session with a waiting upload must offer Sync.")
        XCTAssertTrue(syncNowButton(in: app).isEnabled, "A blank reporter name must leave Sync usable.")
        XCTAssertFalse(reason(in: app).exists, "A blank name must not show a reason.")

        setReporterName(tooLongName, in: app)
        openSeededSession(in: app)
        XCTAssertTrue(exists(reason(in: app), in: app), "A 41-character name must explain the rejection.")
        XCTAssertFalse(syncNowButton(in: app).isEnabled, "A name the league report would reject must disable Sync.")

        // Exactly 40 characters is allowed, so both the reason and the disabled button go away.
        setReporterName(longestAllowedName, in: app)
        openSeededSession(in: app)
        XCTAssertTrue(exists(syncNowButton(in: app), in: app), "The session must still offer Sync.")
        XCTAssertFalse(reason(in: app).waitForExistence(timeout: 1), "40 characters is allowed, so the reason must go.")
        XCTAssertTrue(syncNowButton(in: app).isEnabled, "A 40-character name must leave Sync usable.")
    }

    func testReporterDivisionsGuardBlocksThenClearsSync() throws {
        let app = XCUIApplication()
        app.launchArguments = [
            "-league_report_url", "http://127.0.0.1:9/exec",
            "-league_report_token", "uitest-token",
            "--uitest-seed-finalized-session",
            "--uitest-reset-league-reporting",
        ]
        app.launch()

        // A blank identity is fine, so Sync stays usable and says nothing.
        openSeededSession(in: app)
        XCTAssertTrue(exists(syncNowButton(in: app), in: app), "A finalized session with a waiting upload must offer Sync.")
        XCTAssertTrue(syncNowButton(in: app).isEnabled, "A blank identity must leave Sync usable.")
        XCTAssertFalse(divisionReason(in: app).exists, "A blank identity must not show a reason.")

        // One 3-digit division is fine, so Sync stays usable.
        setReporterDivisions("012", in: app)
        openSeededSession(in: app)
        XCTAssertTrue(exists(syncNowButton(in: app), in: app), "A finalized session with a waiting upload must offer Sync.")
        XCTAssertTrue(syncNowButton(in: app).isEnabled, "One 3-digit division must leave Sync usable.")

        setReporterDivisions("012, 0", in: app)
        openSeededSession(in: app)
        XCTAssertTrue(exists(divisionReason(in: app), in: app), "A two-digit division must explain the rejection.")
        XCTAssertFalse(syncNowButton(in: app).isEnabled, "A division the league report would reject must disable Sync.")

        setReporterDivisions("012, 034", in: app)
        openSeededSession(in: app)
        XCTAssertTrue(exists(syncNowButton(in: app), in: app), "The session must still offer Sync.")
        XCTAssertFalse(divisionReason(in: app).waitForExistence(timeout: 1), "Two 3-digit divisions are fine, so the reason must go.")
        XCTAssertTrue(syncNowButton(in: app).isEnabled, "Two 3-digit divisions must leave Sync usable.")
    }

    // MARK: - Navigation

    private func openSeededSession(in app: XCUIApplication) {
        goBackToList(in: app)
        openSessionsTab(in: app)

        let row = seededSessionRow(in: app)
        XCTAssertTrue(exists(row, in: app), "The seeded session should be listed.")
        row.tap()

        if !app.navigationBars["UI Test Session"].waitForExistence(timeout: 10) {
            XCTFail("Tapping the seeded session did not open it.\n\(app.debugDescription)")
        }
    }

    private func openSessionsTab(in app: XCUIApplication) {
        // `launch()` returns before the first frame renders, so wait for the tab bar rather than
        // querying it straight away.
        _ = app.tabBars.firstMatch.waitForExistence(timeout: 20)
        // iOS 26 draws the tab bar as its own floating control, so the tab may be a plain button
        // rather than one inside `app.tabBars`.
        let inTabBar = app.tabBars.buttons["Sessions"]
        if inTabBar.exists {
            inTabBar.tap()
        } else {
            let tab = app.buttons["Sessions"]
            XCTAssertTrue(exists(tab, in: app), "The Sessions tab should exist.")
            tab.tap()
        }
        if !app.navigationBars["Sessions"].waitForExistence(timeout: 10) {
            XCTFail("Selecting the Sessions tab did not show the list.\n\(app.debugDescription)")
        }
    }

    /// Leaves a screen pushed on the Sessions list. The back button's label is the previous title,
    /// but iOS 26 may expose it without text, so fall back to the first bar button.
    private func goBackToList(in app: XCUIApplication) {
        if app.navigationBars["Sessions"].exists { return }
        // Only the pushed session has a back button. Everywhere else the first bar button is a
        // toolbar action — on the Patches tab it is "Add patch award", whose sheet covers the tab
        // bar — and at launch the frame has not rendered yet, so nothing here may be tapped.
        guard app.navigationBars["UI Test Session"].exists else { return }

        let titled = app.navigationBars.buttons["Sessions"]
        if titled.exists {
            titled.tap()
        } else {
            app.navigationBars.buttons.firstMatch.tap()
        }
        _ = app.navigationBars["Sessions"].waitForExistence(timeout: 5)
    }

    /// The row combines its children for VoiceOver, so match on the name rather than a label. A
    /// value-based `NavigationLink` shows up as a button or a cell depending on the iOS version.
    private func seededSessionRow(in app: XCUIApplication) -> XCUIElement {
        let predicate = NSPredicate(format: "label CONTAINS %@", "UI Test Session")
        let byButton = app.buttons.matching(predicate).firstMatch
        if byButton.waitForExistence(timeout: 5) { return byButton }
        let byCell = app.cells.matching(predicate).firstMatch
        if byCell.waitForExistence(timeout: 2) { return byCell }
        return app.descendants(matching: .any).matching(predicate).firstMatch
    }

    // MARK: - Elements

    private func syncNowButton(in app: XCUIApplication) -> XCUIElement {
        app.buttons["syncNowButton"]
    }

    private func reason(in app: XCUIApplication) -> XCUIElement {
        app.staticTexts.matching(NSPredicate(format: "label CONTAINS %@", reasonFragment)).firstMatch
    }

    private func divisionReason(in app: XCUIApplication) -> XCUIElement {
        app.staticTexts.matching(
            NSPredicate(format: "label CONTAINS %@", divisionReasonFragment)
        ).firstMatch
    }

    private func settingsButton(in app: XCUIApplication) -> XCUIElement {
        let inBar = app.navigationBars.buttons["League reporting settings"]
        if inBar.exists { return inBar }
        return app.buttons["League reporting settings"]
    }

    private func doneButton(in app: XCUIApplication) -> XCUIElement {
        // Scoped to the sheet's bar so the keyboard's own return key cannot be the one tapped.
        let inBar = app.navigationBars.buttons["Done"]
        if inBar.exists { return inBar }
        return app.buttons["Done"].firstMatch
    }

    // MARK: - Actions

    private func setReporterName(_ name: String, in app: XCUIApplication) {
        goBackToList(in: app)
        let settings = settingsButton(in: app)
        XCTAssertTrue(exists(settings, in: app), "The league reporting settings should be reachable.")
        settings.tap()

        let field = app.textFields["reporterNameField"]
        XCTAssertTrue(exists(field, in: app), "The name field should be in the League Reporting sheet.")
        // Put the caret at the end of whatever is there, then clear it: tapping the middle of the
        // text would leave the first half of a previous name behind.
        field.coordinate(withNormalizedOffset: CGVector(dx: 0.99, dy: 0.5)).tap()
        let existing = (field.value as? String) ?? ""
        let deletes = String(repeating: XCUIKeyboardKey.delete.rawValue, count: max(existing.count, 1))
        field.typeText(deletes + name)

        let done = doneButton(in: app)
        XCTAssertTrue(exists(done, in: app), "The sheet's Done should close it.")
        done.tap()
    }

    private func setReporterDivisions(_ divisions: String, in app: XCUIApplication) {
        goBackToList(in: app)
        let settings = settingsButton(in: app)
        XCTAssertTrue(exists(settings, in: app), "The league reporting settings should be reachable.")
        settings.tap()

        let field = app.textFields["reporterDivisionsField"]
        XCTAssertTrue(exists(field, in: app), "The divisions field should be in the League Reporting sheet.")
        // From the end, then clear: tapping the middle would leave the first half behind.
        field.coordinate(withNormalizedOffset: CGVector(dx: 0.99, dy: 0.5)).tap()
        let existing = (field.value as? String) ?? ""
        let deletes = String(repeating: XCUIKeyboardKey.delete.rawValue, count: max(existing.count, 1))
        field.typeText(deletes + divisions)

        let done = doneButton(in: app)
        XCTAssertTrue(exists(done, in: app), "The sheet's Done should close it.")
        done.tap()
    }

    /// `exists` with a representation of the screen on failure, since a CI log is the only view
    /// into a simulator run.
    private func exists(_ element: XCUIElement, in app: XCUIApplication) -> Bool {
        guard element.waitForExistence(timeout: 10) else {
            XCTFail("Expected \(element) on screen.\n\(app.debugDescription)")
            return false
        }
        return true
    }
}
