import XCTest

/// Captures the iPhone/iPad pictures `docs/getting-started.md` points at, on a simulator, as
/// screenshots attached to the test. `codemagic.yaml` exports the attachments after the run and
/// saves them as build artifacts.
///
/// **No real key can appear:** the app launches with `--uitest-reset-guide-reporting`, which blanks
/// the report link, the token and the reporter identity, and with `-league_report_url ""` /
/// `-league_report_token ""`, whose empty argument-domain values shadow anything saved. The one
/// picture of a filled-in page (12) is typed with an obviously fake link and token.
///
/// **The data is made up:** `--uitest-seed-guide-data` adds Dana #11111, Sam #22222 and Jamie
/// #33333, the team Sharks (division 012) and the session Fall 2026 with three awards, one of them
/// owed. The simulator's store is thrown away after the run.
///
/// Picture 01 (the app icon on the home screen) is taken by a shell step, because an app cannot
/// screenshot its own icon. Every step here is guarded, so one screen that moved does not cost the
/// other pictures: `continueAfterFailure` is on and each query is checked before it is tapped.
final class NewRepGuideScreenshots: XCTestCase {

    override func setUpWithError() throws {
        continueAfterFailure = true
    }

    func testCaptureTheNewRepGuidePictures() throws {
        let app = XCUIApplication()
        app.launchArguments = [
            "-league_report_url", "",
            "-league_report_token", "",
            "--uitest-reset-guide-reporting",
            "--uitest-seed-guide-data",
        ]
        app.launch()

        // 02 — the five tabs, on the Patches screen.
        waitForTabs(app)
        sleep(2)
        shot("app-ios-02-five-tabs", app)

        // 03 — the Players list.
        openTab("Players", in: app)
        sleep(1)
        shot("app-ios-03-players", app)

        // 04 — the Add Player form, filled in with a fourth placeholder player.
        if tap(app.buttons["Add player"]) {
            typeInto(app.textFields["Player Name"], "Riley")
            typeInto(app.textFields["Player Number"], "44444")
            dismissKeyboard(app)
            sleep(1)
            shot("app-ios-04-add-player", app)
            _ = tap(app.buttons["Cancel"])
        }

        // 05 — one saved team, with its division and its captain.
        openTab("Teams", in: app)
        sleep(1)
        if tap(app.staticTexts["Sharks"].firstMatch) {
            sleep(2)
            shot("app-ios-05-team", app)
            goBack(app)
        } else {
            shot("app-ios-05-team", app)
        }

        // 06 — the Sessions tab, with the current session.
        openTab("Sessions", in: app)
        sleep(1)
        shot("app-ios-06-sessions", app)

        // 08 — the Patches list with one owed row.
        openTab("Patches", in: app)
        sleep(1)
        shot("app-ios-08-owed-row", app)

        // 09 — the same list after Mark Fulfilled, which needs no confirmation.
        if tap(app.buttons["Mark Fulfilled"].firstMatch) {
            sleep(2)
        }
        shot("app-ios-09-fulfill", app)

        // 07 — the Add Patch Award form with a player picked.
        if tap(app.buttons["Add patch award"]) {
            sleep(2)
            let playerField = app.textFields.firstMatch
            if playerField.waitForExistence(timeout: 5) {
                typeInto(playerField, "Dana")
                // The suggestion list appears under the field; the first row is the player.
                if tap(app.staticTexts["Dana"].firstMatch) || tap(app.buttons["Dana"].firstMatch) {
                    dismissKeyboard(app)
                    sleep(2)
                }
            }
            pickFirstPatchIfPossible(app)
            shot("app-ios-07-add-award", app)
            _ = tap(app.buttons["Cancel"])
        }

        // 10 — the Sessions tab's top bar, where the gear lives on iPhone and iPad.
        openTab("Sessions", in: app)
        sleep(1)
        shot("app-ios-10-gear", app)

        // 11 — League Reporting, blank.
        if tap(app.buttons["League reporting settings"]) {
            sleep(2)
            shot("app-ios-11-reporting-empty", app)

            // 12 — the same page with a clearly fake link and token typed in.
            if app.textFields.firstMatch.waitForExistence(timeout: 5) {
                typeInto(app.textFields.firstMatch, "https://script.google.com/macros/s/FAKE-not-a-real-id/exec")
                typeInto(app.secureTextFields.firstMatch, "not-a-real-token")
                dismissKeyboard(app)
                sleep(1)
                shot("app-ios-12-reporting-filled", app)
            }
            _ = tap(app.buttons["Done"])

            // 15 — the Restore button, further down the same page.
            if tap(app.buttons["League reporting settings"]) {
                sleep(2)
                app.swipeUp()
                sleep(1)
                shot("app-ios-15-restore", app)
                _ = tap(app.buttons["Done"])
            }
        }

        // 13 and 14 — a session's screen: Sync now, then Export Backup.
        openTab("Sessions", in: app)
        sleep(1)
        if tap(app.staticTexts["Fall 2026"].firstMatch) {
            sleep(2)
            shot("app-ios-13-sync", app)
            shot("app-ios-14-export", app)
        }
    }

    // MARK: - Helpers

    /// Attaches a full-screen picture under the name the guide's markdown already uses.
    private func shot(_ name: String, _ app: XCUIApplication) {
        let attachment = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }

    @discardableResult
    private func tap(_ element: XCUIElement) -> Bool {
        guard element.waitForExistence(timeout: 5) else { return false }
        element.tap()
        return true
    }

    private func typeInto(_ element: XCUIElement, _ text: String) {
        guard element.waitForExistence(timeout: 5) else { return }
        element.tap()
        element.typeText(text)
    }

    private func dismissKeyboard(_ app: XCUIApplication) {
        if app.keyboards.buttons["return"].exists {
            app.keyboards.buttons["return"].tap()
        } else if app.keyboards.buttons["Done"].exists {
            app.keyboards.buttons["Done"].tap()
        }
    }

    private func waitForTabs(_ app: XCUIApplication) {
        _ = app.tabBars.firstMatch.waitForExistence(timeout: 30)
    }

    /// iOS draws the tab bar as its own floating control, so a tab may be a plain button.
    private func openTab(_ title: String, in app: XCUIApplication) {
        let inTabBar = app.tabBars.buttons[title]
        if inTabBar.exists {
            inTabBar.tap()
            return
        }
        _ = tap(app.buttons[title])
    }

    private func goBack(_ app: XCUIApplication) {
        let back = app.navigationBars.buttons.element(boundBy: 0)
        if back.exists { back.tap() }
    }

    /// Best effort: the patch picker's own label is not pinned, so this tries the likely ones and
    /// takes the first 8-Ball patch it finds. A picture without a patch picked is still usable.
    private func pickFirstPatchIfPossible(_ app: XCUIApplication) {
        for label in ["Select a patch", "Patch", "Choose a patch"] {
            let picker = app.buttons[label].firstMatch
            if picker.waitForExistence(timeout: 2) {
                picker.tap()
                sleep(1)
                let choice = app.buttons.matching(
                    NSPredicate(format: "label CONTAINS[c] %@", "8-Ball")
                ).firstMatch
                if choice.waitForExistence(timeout: 3) {
                    choice.tap()
                    sleep(1)
                }
                return
            }
        }
    }
}
