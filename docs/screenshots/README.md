# Operator guide screenshots — capture manifest

Real screenshots of the Google Sheets / Apps Script UI, captured in the Local browser tab (signed in to the league Google account), not mock-ups. File names below are the ones `docs/league-operator-setup.md` will embed.

Crop each image to the browser content area (no desktop chrome), width at least 1200 px, PNG. Where a token is visible on screen, blur it before saving.

| File | Screen to capture | Guide step | Must show |
| --- | --- | --- | --- |
| `01-sheets-new.png` | Blank spreadsheet opened with `sheets.new` | Step 1 | File title **Untitled spreadsheet**, league account avatar top-right |
| `02-extensions-menu.png` | **Extensions** menu open | Step 2, Part 1 | **Apps Script** item visible (and *Insert*/ *Help* neighbours) |
| `03-apps-script-editor.png` | Bound script editor, fresh | Step 2, Part 1 | Project name, **Files** list with `Code.gs`, `function myFunction()` |
| `04-rename-project.png` | Project rename box | Step 2, Part 1 | Name typed, **Rename** button |
| `05-project-settings.png` | **Project Settings** page | Step 2, Part 2 | Gear icon, **Show `appsscript.json` manifest file in editor** ticked |
| `06-manifest-in-files.png` | Editor after enabling the manifest | Step 2, Part 2 | `appsscript.json` listed under `Code.gs` |
| `07-function-dropdown.png` | Function dropdown open | Step 3 | `initSheet` selectable next to **Run** |
| `08-authorization-required.png` | First-run consent box | Step 3 | **Authorization required** / **Review permissions** |
| `09-unverified-app.png` | Unverified-app warning | Step 3 | **Advanced** and the **Go to … (unsafe)** link |
| `10-permissions-allow.png` | Final consent screen | Step 3 | **Allow** (or tick boxes / **Continue** on the newer screen) |
| `11-execution-log-token.png` | Execution log after `initSheet` | Step 3 | `New rep "Rep One"` and the token line (token blurred) |
| `12-tabs-after-init.png` | Spreadsheet bottom tab bar | Step 3 | **Devices, Sessions, Lines, Prices, SessionMap, Voids, Report, Duplicates** |
| `13-devices-tab.png` | **Devices** tab | Step 3 | Header row + `Rep One` row |
| `14-deploy-menu.png` | **Deploy** menu | Step 4 | **New deployment** and **Manage deployments** |
| `15-select-type.png` | New deployment, type picker | Step 4 | Gear labelled **Enable deployment types settings** → **Web app** |
| `16-deployment-fields.png` | Deployment configuration | Step 4 | **Description**, **Execute as: Me**, **Who has access: Anyone** |
| `17-web-app-url.png` | Deployment success | Step 4 | **Web app URL** ending `/exec` with **Copy** |
| `18-manage-deployments.png` | **Manage deployments** list | Step 4 update | Active deployment with **pencil (Edit)** |
| `19-new-version.png` | Edit deployment | Step 4 update | **Version → New version**, then **Deploy** |
| `20-test-page.png` | `/exec` test page | Step 5 | Token box + **Send test upload** |
| `21-test-answer.png` | Test answer | Step 5 | `"ok":true` response text |
| `22-report-tab.png` | **Report** tab | Step 11 | Cost totals, **Unpriced** column, **By session** block |
| `23-prices-tab.png` | **Prices** tab | Step 11 | `patchName`, `unitCostCents`, `effectiveFrom` rows |
| `24-duplicates-tab.png` | **Duplicates** tab | Step 11 | A flagged pair with `rowKey` |
| `25-rep-tab.png` | A per-rep tab | Step 11 | `Dana (#12345) · 012` with counts only |
| `26-phone-sync-settings.png` | Phone **League Reporting** settings | Step 9 | The five fields (supplied by the operator — needs a device) |
