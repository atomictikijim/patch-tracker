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
/// screenshot its own icon.
///
/// **Built to survive a moved button.** The test runs on a macOS machine nobody is watching, so it
/// keeps going after a failed step (`continueAfterFailure`), waits for the thing it is about to tap
/// instead of sleeping a fixed time, and finds controls by the identifiers the app sets
/// (`playerLookupField`, `patchPicker`, `reportURLField`, `reportTokenField`) with the visible label
/// only as a fallback. A step that cannot find its control still attaches the picture it has, so one
/// rearranged screen costs one picture, not the run.
final class NewRepGuideScreenshots: XCTestCase {

    /// How long to wait for a control before giving up on a step. Generous: a cold simulator on CI
    /// can take several seconds to draw a list.
    private let patience: TimeInterval = 15

    override func setUpWithError() throws {
        continueAfterFailure = true
    }

    func testCaptureTheNewRepGuidePictures() throws {
        let app = XCUIApplication()
        app.launchArguments = [
            "-league_report_url", "",
            "-league_report_token", "",
            // Pin the language, so the labels below match even if the simulator's default differs.
            "-AppleLanguages", "(en)",
            "-AppleLocale", "en_US",
            "--uitest-reset-guide-reporting",
            "--uitest-seed-guide-data",
        ]
        app.launch()

        // The seeded store has to load before the first tab appears, and a cold simulator is slow.
        XCTAssertTrue(
            app.buttons["Players"].waitForExistence(timeout: 60),
            "The app never showed its tab bar, so no picture after this one means anything."
        )
        settle()

        // 02 — the five tabs, on the Patches screen.
        openTab("Patches", in: app)
        shot("app-ios-02-five-tabs", app)

        // 03 — the Players list.
        openTab("Players", in: app)
        waitForAny([app.staticTexts["Dana"], app.buttons["Add player"]], app)
        shot("app-ios-03-players", app)

        // 04 — the Add Player form, filled in with a fourth placeholder player.
        if tap(app.buttons["Add player"], app) {
            type("Riley", into: app.textFields["Player Name"], app: app)
            type("44444", into: app.textFields["Player Number"], app: app)
            dismissKeyboard(app)
            shot("app-ios-04-add-player", app)
            _ = tap(app.buttons["Cancel"], app)
        }

        // 05 — one saved team, with its division and its captain.
        openTab("Teams", in: app)
        if waitForAny([app.staticTexts["Sharks"], app.buttons["Sharks"]], app) {
            if tap(app.staticTexts["Sharks"], app) || tap(app.buttons["Sharks"], app) {
                waitForAny([app.staticTexts["012"], app.navigationBars.buttons["BackButton"]], app)
                shot("app-ios-05-team", app)
                goBack(app)
            } else {
                shot("app-ios-05-team", app)
            }
        } else {
            shot("app-ios-05-team", app)
        }

        // 06 — the Sessions tab, with the current session.
        openTab("Sessions", in: app)
        waitForAny([app.staticTexts["Fall 2026"]], app)
        shot("app-ios-06-sessions", app)

        // 08 — the Patches list with one owed row, taken before the row is fulfilled.
        openTab("Patches", in: app)
        waitForAny([app.buttons["Add patch award"]], app)
        shot("app-ios-08-owed-row", app)

        // 09 — the same list after Mark Fulfilled, which needs no confirmation.
        if tap(app.buttons["Mark Fulfilled"], app) {
            // The row's badge changes from Owed to Awarded; wait for that rather than a fixed time.
            waitForAny([app.buttons["Mark Fulfilled"]], app, expectDisappearance: true)
        }
        shot("app-ios-09-fulfill", app)

        // 07 — the Add Patch Award form with a player and a patch picked.
        if tap(app.buttons["Add patch award"], app) {
            _ = waitForAny([app.navigationBars["Add Patch Award"]], app)
            let playerField = app.textFields["playerLookupField"].exists
                ? app.textFields["playerLookupField"]
                : app.textFields["Player"]
            if type("Dana", into: playerField, app: app) {
                // The suggestion row reads "Dana (#11111)"; match its start, not the bare name.
                let suggestion = app.buttons.matching(
                    NSPredicate(format: "label BEGINSWITH %@", "Dana (")
                ).firstMatch
                if tap(suggestion, app) {
                    dismissKeyboard(app)
                }
            }
            pickPatch("8-Ball on the Break", in: app)
            // The form is taller than the screen, so bring the patch row into view: a picture of
            // the top of the form with the keyboard up (build 154) showed neither the pick nor the
            // patch that was chosen.
            dismissKeyboard(app)
            scroll(app, until: app.buttons["8-Ball on the Break"])
            shot("app-ios-07-add-award", app)
            _ = tap(app.buttons["Cancel"], app)
        }

        // 10 — the Sessions tab's top bar, where the gear lives on iPhone and iPad.
        openTab("Sessions", in: app)
        waitForAny([app.buttons["League reporting settings"]], app)
        shot("app-ios-10-gear", app)

        // 11 — League Reporting, blank.
        if tap(app.buttons["League reporting settings"], app) {
            _ = waitForAny([app.navigationBars["League Reporting"]], app)
            shot("app-ios-11-reporting-empty", app)

            // 12 — the same page with a clearly fake link and token typed in.
            let urlField = app.textFields["reportURLField"].exists
                ? app.textFields["reportURLField"]
                : app.textFields.firstMatch
            let tokenField = app.secureTextFields["reportTokenField"].exists
                ? app.secureTextFields["reportTokenField"]
                : app.secureTextFields.firstMatch
            if type("https://script.google.com/macros/s/FAKE-not-a-real-id/exec", into: urlField, app: app)
                && type("not-a-real-token", into: tokenField, app: app) {
                dismissKeyboard(app)
                // Both boxes have to be in the picture, so bring the token box up if the page
                // scrolled while typing.
                scroll(app, until: tokenField)
                shot("app-ios-12-reporting-filled", app)
            }
            closeSheet(app)

            // 15 — the Restore button, further down the same page.
            if tap(app.buttons["League reporting settings"], app) {
                let restore = app.buttons["restoreButton"].exists
                    ? app.buttons["restoreButton"]
                    : app.buttons["Restore from the league report"]
                scroll(app, until: restore)
                shot("app-ios-15-restore", app)
                closeSheet(app)
            }
        }

        // 13 and 14 — a session's screen: Sync now, then Export Backup. The settings sheet has to be
        // gone first: in build 154 a missed Done tap left it open, so 13 and 14 were pictures of it.
        closeSheet(app)
        openTab("Sessions", in: app)
        if tap(app.staticTexts["Fall 2026"], app) || tap(app.buttons["Fall 2026"], app) {
            waitForAny([app.buttons["syncNowButton"], app.buttons["Export Backup"]], app)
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

    /// A short pause for a push animation or a list settling. Used only where no element can be
    /// waited on, because a fixed sleep is what makes a test this long flaky.
    private func settle(_ seconds: TimeInterval = 0.8) {
        Thread.sleep(forTimeInterval: seconds)
    }

    /// Waits for the first of `elements` to exist, and returns whether one did.
    @discardableResult
    private func waitForAny(
        _ elements: [XCUIElement],
        _ app: XCUIApplication,  // kept in the call for symmetry with the other helpers
        expectDisappearance: Bool = false
    ) -> Bool {
        let deadline = Date().addingTimeInterval(patience)
        repeat {
            for element in elements {
                if expectDisappearance {
                    if !element.exists { return true }
                } else if element.exists && element.isHittable {
                    return true
                }
            }
            settle(0.3)
        } while Date() < deadline
        return false
    }

    @discardableResult
    private func tap(_ element: XCUIElement, _ app: XCUIApplication) -> Bool {
        guard element.waitForExistence(timeout: patience) else { return false }
        if !element.isHittable { scroll(app, until: element) }
        guard element.isHittable else { return false }
        element.tap()
        settle(0.4)
        return true
    }

    /// Replaces whatever the field holds: a seeded or remembered value would make the picture wrong.
    @discardableResult
    private func type(_ text: String, into element: XCUIElement, app: XCUIApplication) -> Bool {
        guard element.waitForExistence(timeout: patience) else { return false }
        if !element.isHittable { scroll(app, until: element) }
        guard element.isHittable else { return false }
        element.tap()
        settle(0.3)
        if let existing = element.value as? String, !existing.isEmpty, existing != element.placeholderValue {
            element.typeText(String(repeating: XCUIKeyboardKey.delete.rawValue, count: existing.count + 5))
        }
        element.typeText(text)
        return true
    }

    /// Return closes a one-line field's keyboard; the keyboard's own key is the fallback, because a
    /// form's Return key can be labelled "done", "next" or "Search".
    private func dismissKeyboard(_ app: XCUIApplication) {
        guard app.keyboards.count > 0 else { return }
        let key = app.keyboards.buttons["return"].exists
            ? app.keyboards.buttons["return"]
            : app.keyboards.buttons["Done"]
        if key.exists {
            key.tap()
        } else if app.keyboards.count > 0 {
            app.typeText("\n")
        }
        settle(0.3)
    }

    /// iOS draws the tab bar as its own floating control, so a tab may be a plain button, and on
    /// iOS 26 it may sit outside `tabBars`. Waits for the tab's screen before returning.
    private func openTab(_ title: String, in app: XCUIApplication) {
        if app.tabBars.buttons[title].waitForExistence(timeout: 3) {
            app.tabBars.buttons[title].tap()
        } else if tap(app.buttons[title], app) {
            // tapped
        } else {
            return
        }
        _ = waitForAny([app.navigationBars[title]], app)
        settle()
    }

    /// Taps Done on the settings sheet until the sheet is gone, so a later step cannot photograph
    /// it by mistake. Harmless when no sheet is open.
    private func closeSheet(_ app: XCUIApplication) {
        for _ in 0..<3 where app.navigationBars["League Reporting"].exists {
            if !tap(app.buttons["Done"], app) { break }
            _ = waitForAny([app.navigationBars["League Reporting"]], app, expectDisappearance: true)
        }
    }

    private func goBack(_ app: XCUIApplication) {
        let back = app.navigationBars.buttons["BackButton"].exists
            ? app.navigationBars.buttons["BackButton"]
            : app.navigationBars.buttons.element(boundBy: 0)
        if back.exists && back.isHittable { back.tap() }
        settle()
    }

    /// Swipes up until `element` is on screen, at most four times, so a longer page still shows its
    /// lower controls.
    private func scroll(_ app: XCUIApplication, until element: XCUIElement) {
        for _ in 0..<4 where !(element.exists && element.isHittable) {
            app.swipeUp()
            settle(0.5)
        }
    }

    /// Opens the patch picker by identifier, with the placeholder label as the fallback, then picks
    /// `name`. A picture without a patch picked is still usable, so a miss is not a failure.
    private func pickPatch(_ name: String, in app: XCUIApplication) {
        let picker = app.buttons["patchPicker"].exists
            ? app.buttons["patchPicker"]
            : app.buttons["Select a patch"]
        guard tap(picker, app) else { return }
        if tap(app.buttons[name], app) { return }
        // The menu may show the patch types as plain text on some iOS versions.
        _ = tap(app.staticTexts[name], app)
    }
}
