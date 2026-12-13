# Operator guide screenshots

Real screenshots of the live Google Sheets / Apps Script UI, taken in a signed-in browser on a **scratch** spreadsheet — never on the league's own sheet. PNG, cropped to the browser content area, captured at a 1280×900 viewport.

Some things are redacted on purpose: the `initSheet` device token (`11`), the deployment ID and `/exec` URL (`17`, `18`, `19`), and the signed-in address in the Execute-as field (`15`). Do not replace them with real values in a public repo.

| File | Screen | Guide step | What it shows |
| --- | --- | --- | --- |
| `01-sheets-new.png` | Blank spreadsheet opened with `sheets.new` | Step 1 | **Untitled spreadsheet**, the league account's avatar top-right |
| `02-extensions-menu.png` | **Extensions** menu open | Step 2, Part 1 | **Apps Script** among *Add-ons*, *Macros*, *AppSheet*, *Data Studio* (and a *Claude* add-on) |
| `03-apps-script-editor.png` | The bound script editor, untouched | Step 2, Part 1 | **Files** list with only `Code.gs`, `function myFunction()`, the function dropdown and **Run** |
| `04-rename-project.png` | The **Rename Project** dialog | Step 2, Part 1 | **Project title** box filled, **Cancel** / **Rename** buttons |
| `05-project-settings.png` | **Project Settings** page | Step 2, Part 2 | **Show "appsscript.json" manifest file in editor** ticked, **General settings**, **IDs** |
| `06-manifest-in-files.png` | Editor after ticking it | Step 2, Part 2 | `appsscript.json` listed above `Code.gs` |
| `07-function-dropdown.png` | Function dropdown open | Step 3 | `initSheet` among `onOpen`, `addRep`, `revokeRep`, `doPost`, `doGet`, `refreshReport` |
| `08-authorization-required.png` | First-run consent box | Step 3 | **Authorization required**, *"This app might not work as expected without providing all requested permissions."*, **Cancel** / **Review permissions** |
| `11-execution-log-token.png` | Execution log after `initSheet` | Step 3 | `Execution started`, `New rep "Rep One" (rep-…)`, the token line (token redacted here), `Execution completed` |
| `12-tabs-after-init.png` | The tab bar, with **All Sheets** open | Step 3 | Sheet1, Devices, Sessions, Lines, Prices, SessionMap, Voids, Duplicates, Report — **older than the current sheet**: it predates the `DivisionFixes` tab, which `initSheet` now creates too |
| `13-devices-tab.png` | The **Devices** tab | Step 3 | Header row `tokenHash | reporterId | reporterName | createdAt | lastUploadAt | revoked | playerNumber | divisions`, the `Rep One` row, and a second rep row that carries its own player number and division list |
| `14-deploy-menu.png` | The **Deploy** menu | Step 4 | **New deployment**, **Manage deployments**, **Test deployments** |
| `15-deployment-fields.png` | **New deployment** dialog | Step 4 | **Select type → Web app** (gear: *Enable deployment types*), **Description**, **Execute as: Me**, **Who has access: Anyone** |
| `17-web-app-url.png` | Deployment success | Step 4 | *Deployment successfully updated.*, **Web app URL** ending `/exec`, **Copy**, **Done** |
| `18-manage-deployments.png` | **Manage deployments** | Step 4 update | **Active → League report v1**, the **pencil (Edit)**, **Archive deployment**, Version/Description greyed until Edit |
| `19-new-version.png` | Edit deployment | Step 4 update | **Version → New version**, the same URL, **Deploy** |
| `20-test-page.png` | The `/exec` test page | Step 5 | The Google banner *"This application was created by a Google Apps Script user"*, the editable JSON body with `"token": "PASTE-YOUR-TOKEN-HERE"`, **Send test upload** |

## New-rep guide screenshots

`docs/getting-started.md` shows the app itself, on both phones, at every step. Name:
`app-android-NN-<step>.png` and `app-ios-NN-<step>.png`. The guide points at these exact names, so a
file dropped in this folder appears in it with no edit.

**Taken, Android (2026-12-10, Samsung SM-P613 tablet, 1200×2000):** all fifteen. 01–10, 13 and 14
are plain screenshots, using three made-up players (Dana #11111, Sam #22222, Jamie #33333), one team
(Sharks, division 012) and one session (Fall 2026); that test data was deleted afterwards. 13 and 14
are cropped to stop above the session screen's `Reporting as …` line, which names the real rep.

**Drawn, not photographed: Android 11, 12 and 15.** The Settings page on that tablet shows the
owner's own link, token, name, player number and divisions, and typing a made-up token there would
overwrite the real one, which cannot be recovered (the sheet holds only its hash). So those three
pictures keep the real screen's layout and colours and replace the text inside the boxes: 11 shows
the empty page with the app's own hints, 12 a made-up link (`…/FAKE-not-a-real-id/exec`) and a
made-up token, and 15 the blank identity boxes with the **Restore from the league report** button.
No real value is in any of them. Replace them with real screenshots when a phone or tablet with
blank League Reporting settings is free.

**Taken, iPhone (2026-12-10, build 154, iPhone simulator 1206×2622):** ten of the fifteen — 02, 03,
04, 05, 06, 08, 09, 10, 11 and 15. `NewRepGuideScreenshots` (`ios/PatchTrackerUITests`) drives the
app on the simulator with `--uitest-seed-guide-data` (the same made-up players, team and session as
the Android pictures) and blank League Reporting settings, and attaches one picture per screen; the
workflow's **Export the new-rep guide screenshots** step turns those attachments into
`app-ios-NN-<step>.png`. 06 and 10 are the same screen: on iPhone the gear sits on the Sessions
list, so there is nothing else to photograph for the gear step.

**Still to take: iPhone 01, 07, 12, 13 and 14.** Build 154's test passed, but those five pictures
came out wrong, so they were not published: 01 was the Apple logo (the home-screen shot was taken
before the simulator had drawn it), 07 was the form with the keyboard up and nothing picked, 12 was
missing the token, and 13 and 14 were the settings sheet again instead of the session screen. The
causes are fixed — the icon shot is retried until it is big enough to be a home screen, the test now
finds the player box and the patch picker by identifier, clears each box before typing, closes the
settings sheet before the next step, and scrolls a control into view before its picture. The next
`ios-ci` run should produce them; import with
`python docs/screenshots/import-ios-screenshots.py <the downloaded artifact or folder>`, which
checks all 15 names and copies nothing if one is missing or tiny.

Name: `app-android-NN-<step>.png` and `app-ios-NN-<step>.png`. JPEG is fine if you rename the links;
PNG keeps the text sharp.

| # | Name | What it must show |
| --- | --- | --- |
| 01 | `icon` | The phone's home screen with the Patch Tracker icon, so a new rep can find it. |
| 02 | `five-tabs` | The Patches screen open, with all five tabs named at the bottom: Patches, Players, Teams, Patch Types, Sessions. |
| 03 | `players` | The Players list with 3–4 **test** players. Never the league's real roster. |
| 04 | `add-player` | The add-a-player form with a name and 5-digit number typed in, and the Save button. |
| 05 | `team` | One team open, showing its name, division and player slots (slot 1 marked Captain). |
| 06 | `sessions` | The Sessions list with a current session and the **New session** button. |
| 07 | `add-award` | The add-an-award form filled in: a player picked, a division, a date and one patch row, with the status choices visible. |
| 08 | `owed-row` | The Patches list with one row marked **Owed**, and the Awarded / Owed / Raffle chips above it. |
| 09 | `fulfill` | The same row with **Mark Fulfilled** (or the fulfilled date) visible, mid-tap is fine. |
| 10 | `gear` | The top bar only, with the gear circled or arrowed — on **Patches** for Android, on **Sessions** for iPhone. |
| 11 | `reporting-empty` | The League Reporting section with both boxes empty, so a rep sees where to paste. |
| 12 | `reporting-filled` | The same section filled in with a **fake** token and a **fake** report link. Never a real one. |
| 13 | `sync` | A session's screen with **Sync now**, and the result line (`Uploaded 3 patch lines.`) if it shows. |
| 14 | `export` | A finished session's screen with the **Export** button. |
| 15 | `restore` | Settings (Android) or the Sessions gear (iPhone) with **Restore from the league report**. |

**Before you publish a picture:** use test players, blank or fake tokens, and a scratch report link.
A real token on a public repo is a real key to the league's sheet.

## To replace a stale screenshot

Use this when a file is marked *older than the current sheet* in the table above. Sign in to the league's Google account, use a **scratch** spreadsheet (never the league's own sheet), and delete that sheet when you are done.

1. Open a blank sheet at `sheets.new`. Do not use the league's own file.
2. **Extensions → Apps Script**, paste `Code.gs` and `appsscript.json` (Steps 1–2), then run `initSheet` and approve it (Step 3).
3. Go back to the spreadsheet and refresh (F5 / Cmd+R). The tabs appear along the bottom.
4. Open Chrome DevTools (F12), click the phone/tablet icon (Ctrl+Shift+M), and set the size to **1280 × 900**, or the size of the screenshots already in this folder.
5. For `12-tabs-after-init.png`: click **All Sheets** (bottom-left) so the tab list is open, then screenshot with DevTools **⋮ → Capture screenshot**. The list is longer than the screen, so scroll it until `DivisionFixes`, `Duplicates` and `Report` all show. Ten tabs exist: Sheet1, Devices, Sessions, Lines, Prices, SessionMap, Voids, DivisionFixes, Duplicates, Report.
6. For `13-devices-tab.png`: close **All Sheets**, click **Devices**, and capture the same way. The shot must show the header row `tokenHash | reporterId | reporterName | createdAt | lastUploadAt | revoked | playerNumber | divisions` and the `Rep One` row.
7. Redact nothing in these two files: the sheet holds only the token's hash, never the token, and the token itself is only on screen in the Execution log (`11`, already redacted). If your scratch sheet picked up a real name, replace it with a placeholder like `Rep One` before the shot.
8. Save each shot as a PNG with the exact name from the table (`12-tabs-after-init.png`, `13-devices-tab.png`) in this folder. Do not resize or pad it.
9. Delete the scratch spreadsheet. Then tell me the files are in place: I remove the *older than the current sheet* notes from this table and from the guide's intro note.

## Not captured — described in words only

| Screen | Why | What it says |
| --- | --- | --- |
| Google account chooser, *"Google hasn't verified this app"*, and the final **Allow** screen | They open in a **separate popup window** that the embedded browser panel cannot address | Choose the league account; on the warning take either **Advanced → Go to … (unsafe) → Allow** or the newer *"You're given access to an app that's currently being tested"* → **Continue**; the last screen ends in **Allow** (or tick boxes then **Continue**) |
| The test answer after **Send test upload** | The form renders inside Google's sandboxed frame and posts through Google's own redirect, so it can be neither driven nor read from the panel | A block of text like `{"ok":true,…,"lines":4,…}`; `"ok":true` means it worked |
| The `Report` tab | It needs a real upload from a rep's phone (or the test upload) before it has rows worth showing | A header line carrying the counts (waiting duplicate groups, ignored division fixes, patches still owed, repeats), then seven blocks: the detail by session and patch, **By session**, **Owed patches by division** (one row per division, `no division` last, then `Total owed`), **Owed patches** (every owed patch with its division, player number, patch type, session and date earned), **Repeat patches by division** (repeats, unpaid and not-given per patch type, then `Division total` and `Total repeats`), **Repeat patches** (every repeat with its division, player number, patch type, repeat number, date earned, plus `unpaid` and `not given` markers), and **Raffle opt-ins by session** (session, player number, opt-in count, then `Total opt-ins`). Counts only, never money |
| `Prices`, `Duplicates`, a per-rep tab | They need a real upload from a rep's phone (or the test upload) to have rows worth showing | Counts and totals as described in Step 13 |
| **Clear this session's patches?** confirmation | It only appears once a session has at least one award, which needs a real upload (or the test upload) | Title *Clear this session's patches?*, the body *"This deletes every patch award entry in this session. Export a backup first if you want to keep a copy. This cannot be undone."*, **Clear** (destructive) / **Cancel** |
| The **review** screen, after a backup is picked | It needs a `.zip` exported from a session with awards, and the file picker is the phone's own system UI | The backup's session name as the title, *"Created … · Exported …"*, then its award lines; *"This backup has no patch award entries."* when the file is empty. Read-only — no edit, restore or re-send action |
| **Delete session?** confirmation | It only appears on a session that is neither the current one nor unexported, so it needs an exported session with awards and a different current session | Title *Delete session?*, the body *"This deletes the session and any remaining patch award entries in it. This cannot be undone."*, **Delete** (destructive) / **Cancel** |
| **Delete player?** confirmation | It only appears on a player's screen on a phone, and it deletes real data, so capturing it would mean creating a player just to delete them again | Title *Delete player?*, the body *"This also deletes every patch record for this player. This cannot be undone."*, **Delete** (destructive) / **Cancel** |
| **Delete team?** confirmation | It only appears on a team's screen on a phone, and there has to be a team to delete | Title *Delete team?*, the body *"This cannot be undone."*, **Delete** (destructive) / **Cancel** |
| **Delete all players?** confirmation (the end-of-season roster reset) | It only appears on the Players list on a phone with at least one player, and it deletes every player **and their patch records**, so a capture would mean building a roster just to delete it | Title *Delete all players?*, the body *"This deletes all N players and every patch record for them. Teams lose those players. Patch types and sessions stay. This cannot be undone."* — with **one** player it reads *"This deletes the player and every patch record for that player. Patch types and sessions stay. This cannot be undone."* — **Delete** (destructive) / **Cancel**. The same words on Android and iPhone/iPad |
| **Delete all teams?** confirmation (the end-of-season team reset) | It only appears on the Teams list on a phone with at least one team, and it deletes every team, so a capture would mean building teams just to delete them | Title *Delete all teams?*, the body *"This deletes all N teams and their rosters. Players and patch awards stay. This cannot be undone."* — with **one** team it reads *"This deletes the team and its roster. Players and patch awards stay. This cannot be undone."* — **Delete** (destructive) / **Cancel**. The same words on Android and iPhone/iPad |
| **Delete patch type?** confirmation | It only appears on the Patch Types screen, on **Android only** (iPhone/iPad can't delete one), and there has to be a patch type — deleting it also deletes every award recorded with it | Title *Delete patch type?*, the body *"This also deletes every patch record using "<patch name>". This cannot be undone."*, **Delete** (destructive) / **Cancel** |
| The **Edit Share Text** preview | It only appears once awards are selected on a phone, and the summary is built from those awards (and, on iPhone, their photos), so a browser tab has nothing to show it from | A ready-made summary — **Patch awards! 🎉**, then one line per entry as *player (team) — patches (×N, repeat, raffle)* — in an editable box: a dialog with **Share** / **Cancel** on Android, a full-screen sheet with **Cancel** / **Share** on iPhone/iPad. On iPhone the text is withheld from Facebook |
