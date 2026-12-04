import XCTest

/// The reporter-name guard, driven through the real UI instead of a unit test: a name the endpoint
/// would reject has to say why and disable Sync *before* the rep taps it, and shortening the name
/// has to clear both.
///
/// The app is seeded with launch arguments, because a UI-test process cannot touch the app's
/// SwiftData store: `-league_report_url`/`-league_report_token` land in `UserDefaults`' argument
/// domain (so `SyncSettings.isConfigured` is true), and `--uitest-seed-finalized-session` makes the
/// app itself add one finalized session with a waiting upload body. Nothing here talks to the
/// network — Sync is only inspected, never tapped.
final class ReporterNameUITests: XCTestCase {
    private let tooLongName = String(repeating: "A", count: 41)
    private let longestAllowedName = String(repeating: "A", count: 40)
    private let reasonFragment = "must be 40 characters or fewer"

    override func setUpWithError() throws {
        continueAfterFailure = false
    }

    func testReporterNameGuardBlocksThenClearsSync() throws {
        let app = XCUIApplication()
        app.launchArguments = [
            "-league_report_url", "http://127.0.0.1:9/exec",
            "-league_report_token", "uitest-token",
            "--uitest-seed-finalized-session",
        ]
        app.launch()

        // A blank name is fine, so Sync stays usable and says nothing.
        openSeededSession(in: app)
        XCTAssertTrue(syncNowButton(in: app).waitForExistence(timeout: 10))
        XCTAssertTrue(syncNowButton(in: app).isEnabled, "A blank reporter name must leave Sync usable.")
        XCTAssertFalse(reason(in: app).exists, "A blank name must not show a reason.")

        setReporterName(tooLongName, in: app)
        openSeededSession(in: app)
        XCTAssertTrue(
            reason(in: app).waitForExistence(timeout: 10),
            "A 41-character name must explain why the upload would be rejected."
        )
        XCTAssertFalse(
            syncNowButton(in: app).isEnabled,
            "A name the league report would reject must disable Sync."
        )

        // Exactly 40 characters is allowed, so both the reason and the disabled button go away.
        setReporterName(longestAllowedName, in: app)
        openSeededSession(in: app)
        XCTAssertTrue(syncNowButton(in: app).waitForExistence(timeout: 10))
        XCTAssertFalse(
            reason(in: app).waitForExistence(timeout: 2),
            "40 characters is allowed, so the reason must disappear."
        )
        XCTAssertTrue(
            syncNowButton(in: app).isEnabled,
            "A 40-character name must leave Sync usable."
        )
    }

    // MARK: - Helpers

    private func openSeededSession(in app: XCUIApplication) {
        goBackToList(in: app)
        app.tabBars.buttons["Sessions"].tap()
        let row = seededSessionRow(in: app)
        XCTAssertTrue(row.waitForExistence(timeout: 10), "The seeded session should be listed.")
        row.tap()
        XCTAssertTrue(app.navigationBars["UI Test Session"].waitForExistence(timeout: 10))
    }

    private func goBackToList(in app: XCUIApplication) {
        let back = app.navigationBars.buttons["Sessions"]
        if back.exists {
            back.tap()
        }
    }

    /// The row combines its children for VoiceOver, so match on the name rather than a label.
    private func seededSessionRow(in app: XCUIApplication) -> XCUIElement {
        let predicate = NSPredicate(format: "label CONTAINS %@", "UI Test Session")
        let byButton = app.buttons.matching(predicate).firstMatch
        if byButton.waitForExistence(timeout: 5) { return byButton }
        return app.cells.matching(predicate).firstMatch
    }

    private func syncNowButton(in app: XCUIApplication) -> XCUIElement {
        app.buttons["syncNowButton"]
    }

    private func reason(in app: XCUIApplication) -> XCUIElement {
        app.staticTexts
            .matching(NSPredicate(format: "label CONTAINS %@", reasonFragment))
            .firstMatch
    }

    private func setReporterName(_ name: String, in app: XCUIApplication) {
        goBackToList(in: app)
        app.buttons["League reporting settings"].tap()

        let field = app.textFields["reporterNameField"]
        XCTAssertTrue(field.waitForExistence(timeout: 10), "The name field should be in the sheet.")
        field.tap()
        // Put the caret at the end of whatever is there, then clear it: tapping the middle of the
        // text would leave the first half of a previous name behind.
        field.coordinate(withNormalizedOffset: CGVector(dx: 0.99, dy: 0.5)).tap()
        field.typeText(String(repeating: XCUIKeyboardKey.delete.rawValue, count: 60))
        field.typeText(name)

        app.buttons["Done"].tap()
    }
}
