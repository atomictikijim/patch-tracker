import XCTest

/// The league-added half of the catalog step: `Seeder` re-inserts the built-in seeds on every launch, and a
/// custom patch type the league adds in the app must come through that untouched — neither deleted nor
/// duplicated. This adds one through the Patch Types form, relaunches the app and asserts the row is still
/// there, once, beside a seeded row. The relaunch is the point: seeding runs in `App.init` on every launch,
/// and this is the only place its effect on a custom row can be seen, because a unit test cannot own a
/// `ModelContainer` (NOTES.md 2026-07-18) and the UI-test process cannot touch the app's store.
final class LeaguePatchSurvivesLaunchUITests: XCTestCase {

    /// Unique to this test, so a row a previous run left behind cannot pass for the one just added.
    private let customName = "UI Test League Patch"

    override func setUpWithError() throws {
        continueAfterFailure = false
    }

    func testALeagueAddedPatchSurvivesTheNextLaunch() throws {
        let app = XCUIApplication()
        app.launch()
        openPatchTypesTab(in: app)

        // A seeded row first, so the store is known to be seeded before the custom row is added.
        XCTAssertTrue(
            scrollToPatchTypeRow(containing: "MVP", in: app),
            "The seeded catalogue should be listed.\n\(app.debugDescription)"
        )

        addPatchType(named: customName, in: app)
        XCTAssertTrue(
            scrollToPatchTypeRow(containing: customName, in: app),
            "The new league patch should be listed.\n\(app.debugDescription)"
        )
        assertOneRow(named: customName, in: app)

        // Relaunch with no test arguments: `App.init` seeds again on every launch, so this is the run
        // that must leave the league's own row alone.
        app.terminate()
        app.launch()
        openPatchTypesTab(in: app)

        XCTAssertTrue(
            scrollToPatchTypeRow(containing: customName, in: app),
            "A league-added patch must survive the next launch's seeding.\n\(app.debugDescription)"
        )
        assertOneRow(named: customName, in: app)
    }

    // MARK: - Actions

    private func addPatchType(named name: String, in app: XCUIApplication) {
        // The toolbar's add button stays available while the list scrolls.
        let add = app.buttons["Add patch type"]
        XCTAssertTrue(add.waitForExistence(timeout: 10), "The add button should be in the toolbar.\n\(app.debugDescription)")
        add.tap()

        let field = app.textFields["Patch Name"]
        XCTAssertTrue(field.waitForExistence(timeout: 10), "The form should have a name field.\n\(app.debugDescription)")
        field.tap()
        field.typeText(name)

        let save = app.buttons["Save"]
        XCTAssertTrue(save.waitForExistence(timeout: 10), "The form should have Save.\n\(app.debugDescription)")
        save.tap()

        // The sheet has to be gone before the list is searched, since its field would also match the
        // name. Waits with `waitForExistence` because a sheet that fails to close is the error here.
        XCTAssertFalse(save.waitForExistence(timeout: 5), "The form should close after saving.\n\(app.debugDescription)")
    }

    // MARK: - Assertions

    /// A duplicate would be a second row under the same name — the collision seeding would cause if it
    /// inserted a seed it had failed to notice, or re-created a renamed row. A row's children may be
    /// combined for VoiceOver, so both the exact text and the combined row are counted.
    private func assertOneRow(named name: String, in app: XCUIApplication) {
        let exact = app.staticTexts.matching(NSPredicate(format: "label == %@", name)).count
        let combined = app.cells.matching(NSPredicate(format: "label CONTAINS %@", name)).count
        XCTAssertLessThanOrEqual(exact, 1, "Expected exactly one row named \(name).\n\(app.debugDescription)")
        XCTAssertLessThanOrEqual(combined, 1, "Expected exactly one row named \(name).\n\(app.debugDescription)")
        XCTAssertTrue(
            exact == 1 || combined == 1,
            "Expected \(name) to be listed once.\n\(app.debugDescription)"
        )
    }
}
