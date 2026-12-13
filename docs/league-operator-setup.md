# Patch Tracker — League Operator Setup

This is the whole job, in three parts: **the Google Sheet** (one file, about 30 minutes to prepare), **each division rep's phone** (about 10 minutes per rep), and **the season itself** (a few minutes a week). Plan on **30 minutes** for the sheet and its first test upload, then **about 10 minutes per rep**.

There are two people in this setup:

- **You (the league operator)** own one Google Sheet. It stores every rep's uploads, prices each patch line, and builds the league-wide **Report**.
- **Each rep** uses the Patch Tracker app on their own phone, logs the patches they hand out, and taps **Sync now** to send a session to your sheet.

Two rules keep the data straight, and everything below follows from them:

1. **One token per rep, never a shared token.** The token is the only thing that decides *whose* rows an upload is — one rep's upload can never touch another's rows. If two reps share a token, their seasons land in one pile and cannot be untangled afterwards.
2. **The sheet's permissions are per file, not per tab.** Anyone you share the spreadsheet with can open *every* tab, including the league **Report** with its costs. Keep that in mind in Step 10 — the per-rep tabs deliberately show counts only, with no money, but sharing the file still exposes the Report tab.

What the sheet holds, and what the phone holds:

| The sheet (Google Sheets) | The phone (Patch Tracker app) |
| --- | --- |
| Every rep's uploads, one row per session and per patch line | The live league data: players, teams, patch awards, sessions |
| The **prices** — money is only ever counted here | **No prices at all** — the app never asks for one and never shows money |
| The league **Report**: what was issued and what it cost | **Sync now**, which sends one session's patch lines to the sheet |
| The **Duplicates** and **Voids**/**DivisionFixes** tabs for corrections | **Restore from the league report**, which pulls a replacement phone's rows back |

> **Which screenshots this guide uses.** Every screenshot here was taken from the live Google Sheets / Apps Script UI in a signed-in browser, on a **scratch** spreadsheet — never on the league's own sheet. [`screenshots/README.md`](screenshots/README.md) says which screen each file is and what was redacted (device tokens, deployment IDs, your account address). Screens a browser tab cannot catch are described in words instead, with their exact wording, in that manifest's **Not captured — described in words only** table: Google's sign-in consent opens in a **separate popup window**, the test answer renders inside Google's sandboxed frame, and the phone's own dialogs are not part of the Google UI at all. Google changes its menus and buttons from time to time; where a label in this guide and the screen disagree, the screen wins — send me the difference and I will correct the guide. One screenshot is older than the sheet's current layout: `12-tabs-after-init.png` predates the `DivisionFixes` tab, which `initSheet` now creates as well.

---

## Before you start

You need four things, and nothing else:

- **A computer** — Windows, Mac or a Chromebook, with **Google Chrome**. Everything in Part A happens in a browser; there is nothing to install and no app store involved.
- **A Google account** — use a league account if you have one, not a personal one: this account will own the league's money report.
- **The league's two script files** — `Code.gs` and `appsscript.json`, from the patch-tracker project (`web/apps-script/`). They are plain text files; you copy and paste them in Step 2.
- **About 30 quiet minutes** for Part A, then about 10 minutes per rep for Part B.

You do **not** need a server, a phone, a paid account, or Google Workspace — Sheets and Apps Script come with any Google account.

### The words this guide uses

| Word | What it means here |
| --- | --- |
| **spreadsheet** | The one Google Sheets file — the league report itself. |
| **tab** (or **sheet**) | The row of names along the bottom of the spreadsheet: `Devices`, `Sessions`, … |
| **cell** | One box in a tab. The header row is row 1; `reporterName` means column C. |
| **script** | A small program attached to that one spreadsheet. It writes the tabs. |
| **deployment** | The script published as a web address (ending in `/exec`) that phones send to. |
| **token** | A 64-character password for one rep's phone. Never shared between reps. |
| **rep** | A division representative — the person using the app on their phone. |

---

# Part A — Prepare the Google Sheet

Six steps: create the file, add the script, build the tabs, deploy the web address, prove one upload, then fill in the league's own data. Nothing in this part touches a rep's phone.

## Step 1 — Create the Google Sheet

![A blank spreadsheet, opened with sheets.new](screenshots/01-sheets-new.png)

1. Open **Google Chrome** and type `sheets.new` in the address bar, then press Enter. A brand-new, blank spreadsheet opens. (In Drive, **New → Google Sheets** does the same thing; `sheets.new` is just faster.)
2. Check you're signed in to the league's Google account — the round picture in the top-right corner of the spreadsheet should be it. If it's the wrong account, click that picture and switch before going further.
3. Click the words **Untitled spreadsheet** in the top-left corner. They turn into a box you can type in.
4. Type `Patch Tracker — League Reports` and press Enter. The title at the top is now that name. (If you clicked away by accident, click the title again — the file keeps its old name until it is saved.)
5. Leave this tab open. The file was created the moment it opened; there is nothing to save.

That is the whole of Step 1: **one file, no tabs made by hand.** The script fills in every tab in Step 3.

Bookmark this tab — it is the one file the league report lives in. If you keep it in Google Drive, a folder called *League* is enough; nothing else needs to be there.

## Step 2 — Add the Apps Script to the sheet

Every Google Sheet can carry a small program of its own, called **Apps Script**. That is where the league's script goes — it is not a download, and it can only see the one spreadsheet you opened it from.

The one fiddly part: the script has **two files**, `Code.gs` (the program) and `appsscript.json` (its settings). The settings file is hidden until you ask for it. You paste the program first, then the settings.

### Part 1 — Replace the starter code with `Code.gs`

![Extensions → Apps Script](screenshots/02-extensions-menu.png)

![The bound script editor before any edits](screenshots/03-apps-script-editor.png)

1. With the spreadsheet open, click **Extensions** in the menu bar across the very top (between *Insert* and *Help*).
2. Click **Apps Script**. A **new browser tab** opens with a code editor — leave the spreadsheet tab open behind it.
3. If Google asks you to sign in, use the same league account.
4. In the new tab, check you're in the right place: a project name at the top-left ("Untitled project"), a narrow **Files** list down the left with `Code.gs`, and a large white code area showing `function myFunction() { … }`. *(A **Gemini** panel may open itself on the right of the editor the first time. Close it with the **×** — this guide never uses it.)*
5. Click the project name **Untitled project**. A **Rename Project** dialog opens with a **Project title** box: type `Patch Tracker — League report` and click **Rename**. (Pressing Enter may not rename it — use the button.)

   ![The Rename Project dialog](screenshots/04-rename-project.png)

6. Open the league's `Code.gs` on your computer in a plain text editor — **Notepad** on Windows, **TextEdit** on Mac (choose **Format → Make Plain Text** first). Select everything (Ctrl+A on Windows, Cmd+A on Mac) and copy it.
7. Back in the Apps Script tab: click anywhere in the code area, select all of it (Ctrl+A / Cmd+A), then press **Backspace / Delete**. The area is now empty.
8. Paste (Ctrl+V / Cmd+V). Chrome may ask **"Allow paste?"** — click **Allow**. The whole script appears.
9. Click the **Save** icon (the floppy disk, just right of the function dropdown), or press Ctrl+S / Cmd+S. If it looks greyed out, your work is already saved.

### Part 2 — Add the hidden settings file (`appsscript.json`)

![Project Settings, with the manifest ticked](screenshots/05-project-settings.png)

1. In the Apps Script tab, look at the very left edge: a narrow strip of icons. Click the **gear** — its tooltip says **Project Settings**.
2. On that page, tick the checkbox **Show `appsscript.json` manifest file in editor**. It's the only thing this step needs.
3. Click the **`< >` (Editor)** icon in that same left strip to go back to the code.
4. `appsscript.json` now appears in the **Files** list, under `Code.gs`. Click it — the code area now shows settings instead of code.

   ![appsscript.json in the Files list](screenshots/06-manifest-in-files.png)

5. Click in the code area, select all (Ctrl+A / Cmd+A), delete, then paste the league's `appsscript.json` the same way you pasted `Code.gs`, and click **Save**.
6. If `appsscript.json` still isn't in the Files list, the tick didn't stick: go back to Project Settings, tick it again, and refresh the tab (F5 / Cmd+R).
7. In the pasted file, find the line `"access": "ANYONE_ANONYMOUS"`. It is the line that lets a rep's phone send without a Google sign-in; it must be there.

## Step 3 — Build the tabs and the first token

![The function dropdown, with initSheet chosen](screenshots/07-function-dropdown.png)

![Authorization required](screenshots/08-authorization-required.png)

The script can now build every tab, its headers and a first token. This runs **once**, by hand from the editor, and Google will ask you to confirm access the first time.

1. At the top of the Apps Script tab, find the **function dropdown** — it shows `myFunction`. Click it and choose **`initSheet`**.
2. Click **Run** (the play triangle beside the dropdown).
3. A box appears: **Authorization required** — *"This project requires your permission to access your data."* (on newer accounts the same box reads *"This app might not work as expected without providing all requested permissions."*). Click **Review permissions**.
4. Choose the league Google account in the list.
5. Google may warn **"Google hasn't verified this app."** Take whichever of these two screens you get:
   - the older route: click **Advanced** at the bottom, then the link **"Go to Patch Tracker… (unsafe)"**, then **Allow**; or
   - the newer route: a screen saying *"You've been given access to an app that's currently being tested"* — click **Continue**.
6. On the last screen, click **Allow**. (Newer consent screens list the permissions with tick boxes: tick them all, then click **Continue**.)
7. If no warning appears and the code starts straight away, the account already trusts it: carry on.
8. The code runs for a second or two. At the bottom of the tab is the **Execution log** (if you don't see it, click **Execution log** along the bottom edge).
9. Read it: `New rep "Rep One" (rep-…)`, then **Token (copy now, shown once):** followed by 64 letters and numbers. Select that long string (click just before it, drag to its end) and copy it (Ctrl+C / Cmd+C).

   ![The execution log after initSheet — the token is redacted here](screenshots/11-execution-log-token.png)

10. Paste it somewhere safe — a password manager, or a note to yourself. That is the **first** token (`Rep One`), not a rep's; you can revoke it later (Step 14).
11. Switch back to the spreadsheet tab and refresh the page (F5 / Cmd+R). Along the bottom-left the new tabs appear, in this order: **Devices, Sessions, Lines, Prices, SessionMap, Voids, DivisionFixes, Duplicates, Report** — and a **Patch Tracker** menu appears in the menu bar, right of *Help*. Click **Devices**: it has a header row and one row reading `Rep One`.

    ![The tabs initSheet created (All Sheets)](screenshots/12-tabs-after-init.png)

    ![The Devices tab, with the first token's row](screenshots/13-devices-tab.png)

    > The tab screenshot is older than the current sheet: it shows no `DivisionFixes` tab. The tab exists now — `initSheet` creates it (and adds it on demand to an older sheet). The **Devices** shot beside it is current, with all eight columns.

12. If the tabs aren't there, the run didn't finish: return to the Apps Script tab, read the Execution log, and run `initSheet` again. Running it twice is safe — it never duplicates the first token, and it only writes a tab's header when that header is missing or wrong.

> **The warning is normal.** The script is yours, but Google has never seen this copy of it, so it asks once. **Cancel** (or **Back to safety**) writes nothing to the sheet — just run it again and approve. Google changes this wording every so often, which is why the two routes above exist. If you use a Google Cloud project in **Testing**, Google may ask again after about a week; approving again is safe and changes nothing in the sheet.

If the run fails, the log's red line says why — copy that line and send it to me rather than guessing at it. Running `initSheet` again is always safe.

## Step 4 — Deploy the web app and copy its `/exec` URL

![The Deploy menu](screenshots/14-deploy-menu.png)

![New deployment: Select type → Web app, and the three fields](screenshots/15-deployment-fields.png)

So far the script only runs by hand. A **deployment** publishes it at a web address a phone can send to. You deploy once, and that address stays the same.

1. In the Apps Script tab, click **Deploy** in the top-right, then **New deployment**.
2. A window opens with **Select type** at the top-left. Click the **gear** beside it — its tooltip reads **Enable deployment types** — and choose **Web app**. (Once the manifest is in place Google often preselects **Web app** for you.)
3. Fill in the three fields:
   - **Description** — type `League report v1` (a note to yourself);
   - **Execute as** — choose **Me** (your league account);
   - **Who has access** — choose **Anyone**. This is what lets a phone send without a Google sign-in; the token is what actually keeps it safe.
4. Click **Deploy**. If asked to review permissions again, repeat **Review permissions → Advanced → Go to … (unsafe) → Allow** (or the newer **Continue** route).
5. A **Web app URL** appears, ending in **`/exec`**, like `https://script.google.com/macros/s/AKfy…/exec` (the dialog also lists that same string as the *Deployment ID*), under **Deployment successfully updated.** Click **Copy** beside the URL.

   ![The Web app URL — the deployment ID is redacted here](screenshots/17-web-app-url.png)

6. Store it with the token — every rep's phone needs this same URL. Don't put it in a group chat.

> **If you later change `Code.gs`, the live app does not change until you deploy a new version.** Use **Deploy → Manage deployments**, click the **pencil (Edit)** on the active deployment, set **Version** to **New version**, then **Deploy**. The URL stays the same, so no phone needs touching. Do **not** use **New deployment** for an update — that creates a *new* address and every phone would need it. (The Deploy menu also offers **Test deployments** — that is a short-lived test link, not what a rep's phone uses.)

![Manage deployments, with the pencil (Edit)](screenshots/18-manage-deployments.png)

![Edit → Version: New version → Deploy](screenshots/19-new-version.png)

## Step 5 — Prove one upload works, before any rep is involved

The `/exec` address carries a small test page, so you can prove the whole path from your computer, including what a phone will send. Use the token you copied in Step 3.

1. Open a new browser tab, paste the `/exec` URL into the address bar, and press Enter. A simple page appears: a big editable JSON request body (the same body a phone sends) and a **Send test upload** button. On the first visit Google also shows a banner — *"This application was created by a Google Apps Script user"* — with **Report abuse**, **Learn more** and **Dismiss**; click **Dismiss**.
2. In that body, find the line `"token": "PASTE-YOUR-TOKEN-HERE"` and replace `PASTE-YOUR-TOKEN-HERE` with the token from Step 3, keeping the quotes. There is no separate token box.

   ![The /exec test page](screenshots/20-test-page.png)

3. Click **Send test upload**. A block of text appears — the script's answer, like `{"ok":true,…,"lines":4,…}`.
4. `"ok":true` means it worked. Switch to the spreadsheet: **Sessions** has one new row, **Lines** has four, and **Report** shows totals. (If **Report** looks empty, click **Patch Tracker → Refresh reports**.)
5. Click **Send test upload** a second time without changing anything. **Sessions** must still show **one** row for that test and **Lines** the same four — a resend replaces that rep's rows instead of doubling them. That is what makes a phone's **Sync now** safe to retry.
6. Those test rows are ordinary rows for `Rep One`. Leave them, or delete them from **Sessions** and **Lines** before the season starts; **Report** rebuilds on the next upload or refresh.

The answer also tells you what to do on the sheet: `lines` is how many patch lines went up, and `unpriced` lists any patch the league hasn't priced yet — that is your to-do list, not an error. `skippedAwards` counts awards that were ignored (for example an award with no division while the rep declared several).

The page is deliberately plain: one body box, one button, and the answer as text. It sends the same body a phone sends, so a success here means a phone's upload will be accepted too. It can't prove the app itself builds that body correctly — that is what the unit tests beside each app are for.

If the page says **not found** or is blank, the URL is wrong or the deployment isn't live: re-copy it from **Deploy → Manage deployments** and check **Who has access** is **Anyone**. If the answer says `unknown_token`, the token was copied wrong or has been revoked: copy it again from your notes, or mint a new one in Step 7.

If you'd rather not leave the test rows in the league report, click the row number in **Sessions**, right-click, and choose **Delete row**; do the same for its four rows in **Lines**. **Report** rebuilds the next time it refreshes.

## Step 6 — Give the sheet the league's own data

The sheet works with nothing filled in, but its report is only as useful as its prices. This is the one step you come back to during the season.

**1. Price the patches — `Prices` tab.** One row per patch: `patchName`, `unitCostCents` (**integer cents — 500 means $5.00**), `effectiveFrom`. Each line is priced by the latest row whose effective date is on or before that line's **date earned**; a blank effective date means "since forever", so a dated price supersedes it (that is what you want when you fill prices in first and later start dating them). A patch with no price is **not** silently costed at zero: it is counted in the **Unpriced** column of the Report and named in the rep's upload message until you price it. When a price changes mid-session, that row's unit cost shows `varies` while the cost total stays exact, because each line used its own price.

**2. Map the session names — `SessionMap` tab.** Two columns, `rawName` → `canonicalName`, so `summer` and `Summer '26` land on one league session in the Report. Leave it empty and each spelling is its own session.

**3. Leave the correction tabs empty for now** — `Voids` and `DivisionFixes`. You add rows there only when something needs correcting (Step 13), and a row there survives a rep's next re-upload, which is the whole point of them being tabs rather than columns.

Then click **Patch Tracker → Refresh reports** once, so the Report, the Duplicates tab and any per-rep tabs are built from the sheet as it now stands.

That is Part A done: the sheet exists, the script is live at a `/exec` address, one upload has been proven twice (no duplicates), and the prices are in.

---

# Part B — Get a division rep up and running

Five steps per rep, about 10 minutes: mint their token, put the app on their phone, fill in League Reporting, hand them what they need, then show them one league night. Repeat them for each rep; nothing here touches another rep's data.

## Step 7 — Mint that rep's token from the sheet menu

One token per rep. This is the single most important habit in the whole setup.

1. Open the spreadsheet itself, and choose **Patch Tracker → Add rep…** from the menu bar. It asks for the rep's **name**, then their **5-digit APA player number**.
2. Take the name seriously — it labels that rep's tabs and their rows in the Report. **Cancel** at either box adds no one. A number that is not 5 digits is refused, with nothing added.
3. Leave the number box blank if you don't know it — their first upload writes it instead. The menu writes it onto their row when you do know it, so their tab is labelled from the start.
4. A popup then shows the rep's **token once**:

   ```
   Added "Dana #12345".

   Token — copy it now, it cannot be shown again:

   <64-character token>
   ```

   **Copy it immediately** (it is in the **Execution log** too). Only its SHA-256 hash is stored in `Devices.tokenHash`, so the sheet cannot show it again, ever. If you lose it, mint another (Step 14) rather than hunting for it.
5. Note the **`reporterId`** (`rep-1a2b3c4d`) too — you need it to revoke or reissue that rep later.

**Why the menu and not the Run button?** `addRep` cannot ask for either field when it is started from the script editor — a script started there has no dialogs to draw into (`Cannot call SpreadsheetApp.getUi() from this context`). `addRep('Dana', '12345')` from the editor still works if you prefer it, and so does typing the name into column C (`reporterName`) or the number into column G (`playerNumber`) of their row.

**About the player number:** every rep is also a roster player, and that unique 5-digit number is the identity the sheet can rely on where a typed name cannot. The menu writes it onto their row when you know it; otherwise type it into column G later, or let the rep's **Your player number** setting write it on their first upload. Existing sheets predate both columns, so `playerNumber` and `divisions` are added on demand, by header name, the first time an upload needs them.

**`Devices` after this step** — one row per rep: `tokenHash`, `reporterId`, `reporterName`, `createdAt`, `lastUploadAt`, `revoked`, `playerNumber`, `divisions`. Nothing in it reveals a token. You can identify each row by its `reporterId`.

Repeat this step once per rep. **If a rep loses their phone**, run **`reissueRepToken('rep-…')`** for that same rep instead: it mints a fresh token that keeps their `reporterId`, so their rows, their tabs and a **restore** (Step 14) stay theirs, and the old token stops working. `addRep('Name')` would make a **new** rep that sees none of the old rows.

## Step 8 — Put the app on that rep's phone

- **Android:** send the rep the league's **`patch-tracker-v<version>.apk`** (attached to the GitHub release), or install it yourself. The phone must allow installing from that source (Settings → Apps → Special access → Install unknown apps). Open it once so it appears on the home screen.
- **iPhone/iPad:** the league builds an **unsigned `.ipa`**; it has to be installed from a computer with a sideloading tool signed into that rep's Apple ID. It is **not** from the App Store, and the sideload expires after a while and must be repeated — worth warning the rep about before the season, not on the first league night.

No Google account is needed on the phone, and no sign-in inside the app: the token is what identifies a rep.

**What the rep sees in the app** (worth walking through once):

- **Five tabs along the bottom** — **Patches**, **Players**, **Teams**, **Patch Types** and **Sessions**. Each screen has a **?** button in the top bar that opens that screen's help, and an **ⓘ** button with the app's name, version and a one-line description.
- **Patch Types** comes pre-loaded with the real APA patch catalog (23 patches), shown as pictures of the physical patches; a patch with no picture yet shows a coloured icon with its badge, and a photo the rep captures replaces either. The standard patches keep their names — renaming one would make the original name come back as a duplicate on the next launch — while a custom patch the rep adds is theirs to name and photograph with the phone's camera.
- **Adding and editing patch types.** The **+** opens **Add Patch Type** (a name, plus a photo the rep can take there); the pencil on a row (Android labels it **Rename**, iPhone/iPad **Edit patch type**) opens **Edit Patch Type**, where a standard patch's name is fixed and only its photo can change. **Only Android deletes one:** the row's red **trash** asks **"Delete patch type?"**, warning that it also deletes every patch record using that patch — **iPhone/iPad has no delete for a patch type at all**. Deleting a *standard* patch only lasts until the next launch, when the catalog refills itself (picture and icon come back); its deleted award records do not. A custom patch's deletion is permanent.
- **No prices anywhere.** The app never asks for a price and never shows money; the league's `Prices` tab on the sheet is the only place a patch is priced. A phone that has never been set up to sync still tracks patches, but contributes no spend.

## Step 9 — Set up League Reporting on the rep's phone

On the rep's phone:

- **Android:** **Patches** tab → **gear icon** (Settings) → **League Reporting** section.
- **iPhone/iPad:** **Sessions** tab → **gear icon** at the top → the **League Reporting** sheet.

Android's Settings dialog also has a **Patch Award Photos** switch above **League Reporting** — *Store new award photos on SD card*, greyed out when no SD card is detected. It only moves photos taken or edited **after** you flip it; existing award photos stay where they are. iPhone/iPad has no such switch.

Fill in:

| Field | What it is | Rules |
| --- | --- | --- |
| **Report URL** | The deployment's `/exec` URL | Same for the whole league |
| **This device's token** | That rep's token from Step 7 | One per phone — never shared |
| **Your player number** | Their 5-digit roster number | Exactly 5 digits, or blank |
| **Your name on the report** | The human's name | 40 characters or fewer (or blank) |
| **Your divisions** | The divisions they report for | Up to 10 codes, separated by commas; each exactly 3 digits (or blank) |

All three identity fields are optional; blank keeps the old behaviour exactly. The number and division fields accept **only digits** (and the commas between codes) as they are typed, so most typos cannot be entered at all. One rep who covers several divisions — five, in the owner's case — reports all of them with the one token they already have.

Why bother: the token decides whose rows an upload is, and it always wins. The name, number and divisions are how the **sheet labels that rep's own tabs** (like `Dana (#12345) · 012`) and how an award logged without a division lands in the right place. The player number is the tie-breaker that keeps two reps with the same name apart.

**The division rule:** a declared division fills an award that was logged without one **only when exactly one** is declared. A rep who declares several does not have their awards guessed into one of them — an award logged with no division stays division-less (on the `… · no division` tab), and exporting warns first, naming those awards, so a division can still be added before the session is locked. The warning never stops the export — **Export anyway** proceeds.

**What the guardrails look like on the phone:** a session's screen shows a line like **`Reporting as Dana (#12345) · 012, 034`** before anything is sent. If the name is over 40 characters, the number is not 5 digits, a division is not 3 digits, or more than 10 are listed, the screen prints a **red reason** naming the bad field and **disables Sync now** — because the league report rejects the **entire upload** over any of them, and it is better to say so where the rep can fix it than to let a typo quietly cost the session's upload. Correct the field and the red reason disappears and Sync comes back.

Also set the phone up to keep the data local until the rep actually syncs: with the URL and token blank, everything stays on the device and nothing is ever uploaded.

## Step 10 — Hand that rep exactly what they need

Give the rep **exactly this**, and nothing else is needed to report:

1. The **Report URL** — the `/exec` URL from Step 4 (the same one for the whole league).
2. **Their own token** — from Step 7. Their whole identity to the report is this token.
3. **Optionally** their player number, name and divisions, to type in (Step 9).

**Send the token privately** — in person, by text or email to that one rep. Never post it in a group chat, and never reuse one token for several reps: a shared token merges everybody's uploads into one pile, and it cannot be untangled afterwards.

**Sharing the spreadsheet itself is a separate, deliberate choice.** The rep does **not** need access to the file to report — only the URL and their token. Share it when the rep needs to read **their own tab**: **Share → add their Google account → Viewer → Send**.

> **Be deliberate about this one.** Google Sheets permissions are per **file**, not per tab. A rep you give Viewer access can open *every* tab — the league **Report** with its costs, and every other rep's tab. Keeping money off the per-rep tabs limits accidental disclosure; it does not stop a determined rep from opening the Report. If spend must stay private, keep this sheet to yourself and track it there, or keep the Report in a second spreadsheet that imports from this one. The honest version: share the file only when you are comfortable with the reps seeing all of it.

## Step 11 — That rep's first night of play

This is what you show the rep once; everything after is habit.

1. **Make sure the roster is in.** **Players** and **Teams** each have an upload icon for CSV import — players first, teams second (teams reference player numbers). For a whole league this is far faster than typing. The app's own **?** Help button on those screens has the columns. After the file is picked, a dialog reports what it did — **Added N players** / **Added N teams** — and lists any rows it **Skipped** (with the reason) and any **Warnings**, so a bad row can be fixed and the file imported again; a team already in that division is skipped rather than duplicated.
   - **Or build the files from the league website.** [`import/pull-roster.js`](../import/pull-roster.js) is a browser script that reads your league's divisions, teams and rosters from `league.poolplayers.com` and writes the players and teams files for you: 5-digit player numbers, 3-digit divisions, and the captain in slot 1. Set `DIVISIONS` at the top of it to pull only some divisions, for example `['066', '682', '684']`. Paste it into the browser console while logged in to the site — [`import/README.md`](../import/README.md) has the steps.
   - **Or add them one at a time.** **+** on Players needs a name and a unique 5-digit number (phone and email optional); **+** on Teams needs a name, a 3-digit division and up to **8 players**, slot 1 being the captain. A player can be on only one team in a division, so the slot pickers hide the ones already rostered there.
2. **Start the session.** **Sessions** tab → **+** → name it (e.g. `Fall 2026`) → **Start**. The new session becomes the **current** session, and new awards default to it.
3. **Log awards as they happen.** **Patches** tab → **+**: pick the player (type a couple of characters of the name or number and pick from the suggestions), the division, the date earned, and one or more patches — each patch its own **Awarded at the time**, **Still owed**, or **Opted for Mini Mania raffle** (instead of the patch). Mini Mania is an add-on: an awarded patch can also be ticked **Also entered Mini Mania raffle**, and every raffle entry takes a **Raffle $1 collected** tick before the entry can be saved. A player earning three patches in a night is one entry with three patches, not three entries. **+ Add Another Patch** adds more to the same player's entry.
   - **A repeat costs the player $1.** The first award of a patch type in a session and division is free; if the player earns that same patch again in that session and division, the repeat's $1 must be collected first. Tick **$1 collected** on that patch in the form (or tap **Collect $1** on the Patches list) before marking it **Awarded at the time** or **Fulfilled** — until then both are blocked with a red reason and the repeat saves as Owed, ready to settle later. A repeat the player takes the raffle instead of pays nothing; entering the raffle as well as taking the patch does not waive the repeat's $1. The mark is stored in the sheet's `Lines` `feePaid` column, so a restore brings back which repeats were paid.
4. **Hand over owed patches when you do.** An owed patch on the Patches list can be marked **Fulfilled** with the date it was handed over, straight from the list.
5. **Finish the night properly, before the next league night:**
   - Start the **next** session when play moves on (or set another session as current).
   - Then **export the old session**. Exporting writes its backup **and finalizes it**: its awarded patches are cleared from the live data (the `.zip` backup keeps the full record), and its **still-owed patches carry into the current session**, dated the day they were earned. That is why the next session has to exist first — if you try to export the session that is still current, the app stops you and says so.
   - Exporting also **prepares the upload**, so you can export now and sync later; the waiting upload survives closing the app.
6. **Send it whenever you like — the night does not have to be over.** Any session's screen has **Sync now**, finalized or not. Tapping it during the night sends the patches logged so far, so the league operator's Report is current; every later tap replaces those rows with the newer count, and the export's final upload replaces them with the complete session. Syncing never finishes or locks a session — only exporting does.
   - **Only what changed goes up.** Sync now sends a session only when something changed since its last successful sync — a new award, an edit to one, a repeat's $1 marked, or an award deleted. With nothing changed the button says **Nothing to sync** and sends nothing. Only a successful upload counts as synced, so a failed tap leaves it ready to retry.
   - The screen tells the rep how many patch lines went up, and names any patch the league has not priced yet — that is **your** to-do list on the sheet, not a problem on the phone.
   - **Safe to retry:** syncing the same session again replaces its rows instead of adding a second copy. If it fails, the reason is shown (no connection, wrong URL, or the report refusing it) and the upload stays waiting; nothing is lost. Nothing is ever uploaded on its own: it is always a tap.
7. **What actually goes up:** player numbers, divisions, dates earned, patch names, each patch's status (awarded / owed / raffle instead of the patch), whether the patch also entered the raffle, each repeat patch's $1 mark (collected or not), and the rep's own name and divisions. **Never:** player names, phone numbers, emails, photos, or prices.

**Fixing or deleting an award.** Tap an award row in **Patches** to reopen **Edit Patch Award** with everything filled in; **Save** corrects it, and **+ Add Another Patch** still adds a patch to the same entry. The trash (on the row, or on the form) asks **"Delete patch award?"** — *"This removes every patch in this award entry. This cannot be undone."* An edit or a delete counts as a change, so the next **Sync now** replaces that session's rows on the sheet without it. **Exporting locks the award**: once its session is exported it can no longer be saved or deleted, and the form stays only for reference — corrections then mean a `Voids` row on the sheet (Step 13).

**Posting the night's awards.** This is a social post, not a report: on **Patches**, tap the **checklist** icon (**Select awards to share**) — a long-press also starts selecting — tick the entries, then the share icon (**Share selected awards**; on iPhone/iPad it is the **arrow-out-of-a-box** icon beside **Cancel**). **Edit Share Text** opens — a dialog on Android, a full-screen sheet with **Cancel** / **Share** on iPhone/iPad — with a ready-made summary: **Patch awards! 🎉**, then one line per entry as *player (team) — patches, with a ×N, repeat or raffle mark*. Edit it, then **Share** opens the phone's own share sheet, with the summary copied to the clipboard (a **Summary copied** note says so, and Android adds *paste it as your Facebook caption*) and any award photos attached as images.

**On iPhone/iPad only, the summary is withheld from Facebook:** Facebook's own share extension crashes when it is handed text and images together, so picking Facebook shares the photos alone and you paste the copied summary as the caption. Every other target gets both, as it does on Android. It sends nothing to the league report and changes no data.

One more piece of the loop, if the phone is ever replaced: **Restore from the league report** in Settings (Android) or under League Reporting (iPhone/iPad) pulls back every session that phone last sent. See Step 14.

---

# Part C — Run the season

## Step 12 — Finish, rename or delete a session, or review a backup

The session's own screen handles the rest of a session's life as well — renaming it, making it current and deleting it — and two of its actions finish it off. They do different jobs, and the finish-off pair is safe to use after the night's upload.

**Clear Patches for This Session** — Android: open the session → **Clear Patches for This Session**; iPhone/iPad: the same button on the session's screen. It asks **"Clear this session's patches?"** and then **deletes every patch award entry in that session**, in one step.

- **It removes awards, not the session.** The session itself stays, with its name and dates; no other session is touched. The button is greyed out when the session has no awards left.
- **It cannot be undone**, and there is no way back except a `.zip` backup — the dialog says exactly that. Export first if you might want that session's patches back (Step 11).
- **Still-owed patches go too.** Clearing deletes the session's award entries as a whole, not just the issued ones, so a patch still owed in that session goes with them. Exporting carries owed patches into the current session; clearing does not.
- **It works whether or not the session is finalized.** Finalizing locks a session's awards from *editing*, and clearing is deliberately exempt from that lock: it is the sanctioned post-export cleanup. In practice an export already strips the session's awarded lines and carries owed ones forward, so reaching for clearing usually means you skipped the export.

The confirmation's exact wording, and the review screen's below, is recorded in [`screenshots/README.md`](screenshots/README.md) under **Not captured — described in words only**: neither can be caught from a browser tab, so the manifest keeps their text instead of an image.

**Rename, set current, delete** — these live on a session's own screen (open it from the Sessions tab), in its top bar or just under its dates:

- **Rename** — Android: a **pencil** icon in the screen's top bar (label **Rename**); iPhone/iPad: the same pencil in the toolbar (label **Rename session**). It opens **Rename Session** with the current name filled in and **Save** / **Cancel**; a blank name is ignored. **It is gone once the session is exported** — the pencil is hidden then, because the `.zip` records the name it was exported under.
- **Set as Current** — a **Set as Current** button on the session's screen (in the body on Android; in the list on iPhone/iPad, just above **Export Backup**). It appears **only on a session that is neither current nor exported**, and it has no confirmation: tapping it makes that session current and clears the flag from the one that was. Doing this before an export is also what gives an unfinalized session somewhere to carry its owed patches into (Step 11).
- **Delete** — the **trash** icon in the screen's top bar. It does not just ask: on the current session you get **"Can't delete the current session"** ("Set a different session as current first, then delete this one."), and on a session that has not been exported you get **"Export this session first"** ("A session must be exported (finalizing it) before it can be deleted."). Only on an exported session that is not current does it ask **"Delete session?"** — "This deletes the session and any remaining patch award entries in it. This cannot be undone." — with **Delete** / **Cancel**. Confirming removes the session and also clears its pending-upload and last-sync records, so it is not offered for upload again, and takes you back to the Sessions list. **Delete session?** is in the same not-captured table.

**Review a backup** — it is an **icon in the Sessions screen's top bar** on both platforms, not a button on a session, and neither platform shows it as text on screen:

- **Android:** in the Sessions tab's top bar, the **file-open** icon beside the **?** and **ⓘ** buttons. Its label (long-press or TalkBack) reads **Open backup for review**.
- **iPhone/iPad:** in the Sessions list's top bar, the **arrow-into-tray** icon (`square.and.arrow.down`) next to **+**. Its accessibility label is also **Open backup for review**.

Tapping it opens your phone's own file picker; pick a `.zip` you exported earlier and it reopens **read-only**:

- **It never touches the live data.** Opening a backup writes nothing to the database, so it is safe at any time — mid-season, while rep phones are syncing, or on a phone that has never uploaded. Closing the review puts you back exactly where you were.
- **It shows the backup as it was written:** its session name, the dates it was created and exported, and each award line with the patch's picture, its status (awarded / owed / raffle instead of the patch) and its repeat mark. A backup with nothing in it says **"This backup has no patch award entries."**
- **It is a viewer, not an editor.** Nothing can be changed, restored or re-sent from a review — there is no button that puts a backup's rows back into the league data. It is how you check a session's totals, one rep's rows or a disputed line **without** touching the league report.
- **The backup holds no money.** The `.zip` carries the session's data and photos but no prices, so a review shows the patches a session issued, not what they cost — the sheet's Report is still the only place cost is counted.

## Step 13 — What you do on the sheet

The sheet is the league report, the price book and the audit trail. Five habits:

**1. Price the patches.** `Prices` tab, exactly as in Step 6 — once per season, then whenever a price changes.

**2. Refresh after editing prices, voids or fixes.** **Patch Tracker → Refresh reports** (the menu on the spreadsheet). That one menu item rewrites the **Report**, the **Duplicates** tab and **every per-rep tab**. Edit a price or a correction and nothing seems to happen until you do this.

**3. Read the Report.** `Report` tab, rewritten on every upload and every refresh — **don't hand-edit it**. It totals the patches actually **issued**: awarded at the time, or a still-owed patch since marked fulfilled. It deliberately **excludes**: raffle-instead-of-the-patch lines (no patch taken, no cost — a patch that was handed over *and* entered the raffle is counted), still-owed lines (a liability, not spend), lines voided in `Voids`, and unpriced lines (counted in **Unpriced** instead). There is a per-session **By session** block below the detail. Its header line also tells you how many duplicate groups are waiting, how many division fixes were ignored because the code was not 3 digits, how many patches the league still owes (`4 patch(es) still owed`, or `nothing still owed`) and how many repeats came back (`2 repeat patch(es)`, or `no repeat patches`) — the same numbers as the **Total owed** and **Total repeats** rows further down, so you can see them without scrolling. The third block, **Owed patches by division**, counts what the whole league still owes, one row per division plus a `no division` row for lines that have none and a **Total owed** row — the same lines each rep tab lists, so you can size the job without opening every tab. Right under those counts, the fourth block, **Owed patches**, lists every one of those patches with the **Division**, the **Player** number, the **Patch type**, the **Session** and the **Date earned**, so you can fill the order from the Report alone. Every date in the Report is the day only, `YYYY-MM-DD` — never a time. Owed patches are a liability, not spend: they never enter the cost totals.

The fifth block, **Repeat patches by division**, shows which patches came back: one row per patch type and division, then that division's **Division total**, then **Total repeats**. Right under those counts, the sixth block, **Repeat patches**, lists every repeat with its **Division**, **Player** number, **Patch type**, **Repeat no.** (2 for the first time a player takes a patch they already had, 3 for the next), **Date earned**, **Unpaid** — `unpaid` on the rows whose $1 has not been collected, so you can see which player owes it — and **Not given** — `not given` on the rows not awarded at all, the same test as the count above — so you can chase the $1 or hand the patch over from the Report alone. A repeat is the same patch a player already had in the same session and division — the same rule the app uses and each rep tab lists, so you can see what the league is re-issuing without opening every tab. Its **Unpaid** column counts the repeats the phone records as unpaid that have not been handed over yet — the ones a rep can settle with **Collect $1** — and **Not given** the repeats not awarded at all, neither handed over at the time nor marked fulfilled since. A repeat handed over with no fee mark at all was recorded before the $1 rule existed on 2026-12-04, and counts as paid, as a restored report reads a missing mark; a repeat the phone records as unpaid stays unpaid until it is settled. A blank cell in a count means zero.

The seventh block, **Raffle opt-ins by session**, lists every player who entered the Mini Mania raffle: their player number and how many times they opted in, per session, then **Total opt-ins**. An opt-in counts whether the player also took the patch or took the raffle instead of it. Voided lines are left out.

**4. Watch the Duplicates tab.** After each refresh it lists every line that shares a session, player number, patch type, division and date with a line from a **different** rep — a likely double entry. To resolve one: keep the line you trust, copy the **other** line's `rowKey` into `Voids` (with a date, your name, and a note), then refresh. The pair disappears from `Duplicates` and the voided line drops out of the cost total. Nothing is merged automatically — two genuine breaks by one player in one session look exactly like a double entry, so it stays your decision. Raffle lines, already-voided lines and repeats **within one rep** are deliberately not flagged.

**5. Correct a division with `DivisionFixes`.** When a line has no division (or the wrong one), filter `Lines` to it, copy its `rowKey` into `DivisionFixes` with the 3-digit code, a date, your name and a note, then refresh. The fix is applied **as each line is written**, not only at report time, so the `Lines` tab, that rep's tab and the Report all read the same division — and it survives that rep's next re-upload. An override that is not 3 digits is **ignored and counted** in the Report's header line; it never rejects a phone's upload or a refresh. To undo one, delete its row and refresh.

**`rowKey`s belong to the final upload.** Each line's `rowKey` is built from its position in that session's upload, and a re-sync renumbers the lines, so a `rowKey` you copied while the session was still unfinished can point at a different line — or at nothing — after the rep's next tap. Sync during the night is for the running count; add `Voids` and `DivisionFixes` rows after that session's **final** upload.

**Per-rep tabs:** `Dana (#12345) · 012` — one tab per rep and division, created on that rep's first upload, and removed on refresh if they have nothing left to show. **Counts only — no cost**, so a tab can be handed around. Two reps with the same display name are split by reporter id rather than sharing a tab.

Each of those tabs has three blocks. **What was given out** is the count per session and patch type. **Owed patches** lists every line that is still owed, one row per patch, with the **player number**, the session, the patch type and the date (the day only, `YYYY-MM-DD`) — so a rep can hand out the owed patches without opening `Lines`, and **Total owed** is the count. **Repeat patches** lists the players who took a patch they already had in the same session and division, with the player number, the patch type, which repeat it was (2, 3, …) and the date; **Total repeats** is the count. A line you void in `Voids` leaves both lists, and a raffle taken instead of the patch is not listed as a repeat. Because the repeat test covers the whole league, a player another rep also reported still shows as a repeat here.

**The other tabs:** `SessionMap` (`rawName` → `canonicalName`, so `summer` and `Summer '26` land on one league session), `Devices` (one row per rep — `tokenHash`, `reporterId`, `reporterName`, `createdAt`, `lastUploadAt`, `revoked`, `playerNumber`, `divisions`), `Voids` (`rowKey`, `voidedAt`, `voidedBy`, `note` — survives re-uploads, which is why voids live here and not as a column), and `DivisionFixes` (`rowKey`, `division`, `fixedAt`, `fixedBy`, `note` — same reason).

## Step 14 — Removing, replacing or losing a rep

- **Rep leaves the league:** run `revokeRep('rep-1a2b3c4d')` from the script editor (that is their `reporterId` from `Devices`). Their existing rows stay in `Sessions` and `Lines`; future uploads from that token get `{"ok":false,"error":"unknown_token"}` and write nothing.
- **Lost or leaked token:** mint a fresh one (Step 7) and give it to the rep. The old one keeps working until you revoke it, so revoke it in the same sitting — `revokeRep('rep-…')`.
- **Rep lost their phone (or replaced it):** run **`reissueRepToken('rep-…')`** for that same rep and give them the new token. Their rows, their tab and a restore stay theirs; the old token stops working at once. Then on the new phone, **Restore from the league report** (Android Settings → League Reporting; iPhone/iPad the gear on the Sessions tab) brings back every session that phone last uploaded, with its awards and patch lines — only what was **last synced**, so patches logged after that tap are gone with the phone, and player names, photos and prices (never uploaded) are the rep's to redo. It also brings back which repeat patches were paid (the sheet's `feePaid` column), so an awarded repeat is still awarded after a restore and an unpaid one can still be settled — a report written before this was added counts every repeat as paid. It only **adds**: a session already on the phone is left alone, running it twice adds nothing, and a session the rep deleted comes back (the delete was local; your Report still counts it). It fills their name, number and divisions only into the fields they have not typed on the new phone.
- **Rep changed phone voluntarily:** the same `reissueRepToken` plus a restore, if they want the old history back on the new phone; revoke the old token either way.
- **Two reps were given one token:** their uploads are already mixed under one `reporterId` and cannot be separated after the fact. Mint a separate token for each (Step 7), and from then on they are separate. This is the reason for the one-token-per-rep rule.

**Deleting on the phone is not how a rep is removed — and it is not harmless.** The four deletes are local and one-way:

- **Delete a player** (on the player's screen) asks **"Delete player?"** and **also deletes every patch record for that player**. It deletes nothing from the sheet — `Sessions` and `Lines` keep whatever that rep uploaded — and only **Restore from the league report** brings awards back. Remove a rep by revoking their token, not by deleting them from the roster.
- **Delete all players** (the red **trash** in the Players top bar) asks **"Delete all players?"** with the count, and deletes **every player and every patch record for those players** — the same as deleting each player one at a time. **Teams stay but lose those players**, patch types and sessions stay, and the award photos for those records are deleted from the phone as well. Nothing is deleted from the sheet; a restore brings the awards back. Android shows the trash only while the roster has players; iPhone greys it out instead.
- **Delete a team** (on its screen) asks **"Delete team?"** — *"This cannot be undone."* — and touches no player or award, only the roster entry.
- **Delete a patch type** — **Android only**; iPhone/iPad can add and edit one but not delete it. The row's red **trash** asks **"Delete patch type?"** and also deletes **every patch record using that patch**. A *standard* one is back at the next launch, when the catalog refills itself (its picture and icon included); its deleted award records are not. A custom patch's deletion is permanent.

The single-item confirmations — **Delete player?**, **Delete team?** and **Delete patch type?** — are recorded word for word in [`screenshots/README.md`](screenshots/README.md), under **Not captured — described in words only**, because each needs a real roster or catalog entry behind it and a capture would have to create one just to delete it. The two bulk ones, **Delete all players?** and **Delete all teams?** (the end-of-season resets), are worded in [`FEATURES.md`](../FEATURES.md) instead.

## Step 15 — Troubleshooting

| Symptom | What it means | What to do |
| --- | --- | --- |
| Test page blank or "not found" | The deployment URL changed (a **new** deployment gets a new URL) | Re-copy it from **Deploy → Manage deployments**, and update every phone |
| A `Code.gs` change had no effect | Editing the script doesn't update the live web app | **Deploy → Manage deployments → Edit → Version: New version → Deploy** (same URL) |
| Phone says `unknown_token` | Wrong, missing or revoked token | Re-send the rep their token; if it was revoked, mint a new one |
| Phone says `invalid_reporter_name` / `invalid_player_number` / `invalid_division` / `too_many_divisions` | The identity block on the phone is wrong — the whole upload is rejected | Fix that field in **League Reporting**; the session screen shows it in red and blocks Sync until it is fixed |
| Phone says `payload_too_large` or `busy` | The upload is over 200 KB, or two uploads collided | `busy` is safe to retry — tap **Sync now** again. `payload_too_large` should be impossible from the app; tell me if you see it |
| Phone says the report is older than this app | The deployment predates the pull/`action` field | **Deploy → Manage deployments → Edit → Version: New version → Deploy**, then pull again |
| Report has blanks and a high `Unpriced` count | Those patches have no price | Fill in `Prices`, then **Patch Tracker → Refresh reports** |
| Report numbers are stale | It only recomputes on upload or refresh | **Patch Tracker → Refresh reports** |
| A division fix seems ignored | Its code is not 3 digits | Use the 3-digit code; the Report header counts the ignored fixes |
| Restore says "nothing to restore" | The token is a **new** rep's (from `addRep`), so it has no rows, or that rep has never uploaded | Run `reissueRepToken('rep-…')` for that same rep and restore with the new token |
| A rep's tab is missing | It is created on that rep's first upload, and removed on refresh when it has nothing left to show | Check their upload succeeded (`Devices.lastUploadAt`); if it did and the tab is gone, every line in it is voided or raffled |
| Reps can see each other's tabs | You shared the whole spreadsheet — permissions are per file | Un-share the file; send them only their token and URL. Move the Report to a second spreadsheet if spend must stay private |
| Re-ran `initSheet` and the sheet looks mixed up | It rewrites headers | Reset the sheet layout rather than mixing old and new; nothing was deleted |
| A patch award can't be edited or deleted | Its session was exported, and exporting locks its awards | Void the line with a `Voids` row on the sheet (Step 13); the phone's copy stays for reference |
| A standard patch type I deleted is back | The catalog refills itself on every launch | Deleting a built-in is only temporary — its award records are not restored; a custom patch type's deletion is permanent |

## Step 16 — Season checklist

**Before the season**
- [ ] Sheet created, `Code.gs` + manifest pasted, `initSheet` run, all nine tabs verified (including `DivisionFixes`).
- [ ] Web app deployed as **Me** / **Anyone**, `/exec` URL copied and test upload passed twice (same result, no duplicates).
- [ ] `Prices` filled in for every patch the league hands out, `SessionMap` filled in if names vary.
- [ ] Roster and teams imported (or ready to import) — players first, up to **8 players** per team with slot 1 the captain, one team per division per player.
- [ ] One token per rep minted, each sent privately; app installed and League Reporting set on every phone.
- [ ] Decide, deliberately, whether reps get access to the spreadsheet file — knowing it shows them every tab.

**Every league night**
- [ ] Rep starts the next session before exporting the last one.
- [ ] Rep logs awards (and marks owed patches fulfilled when handed over).
- [ ] Rep collects the **$1** for each repeat patch before marking it awarded or fulfilled.
- [ ] Rep exports the old session, then taps **Sync now**; the screen reports how many lines went up, or **Nothing to sync** when nothing changed.
- [ ] Any finished session you did **not** export is cleared with **Clear Patches for This Session** — it deletes that session's awards for good, so export first if you might want them back.
- [ ] You check `Sessions` (one row per upload) and `Lines`, and skim the rep's upload message for **unpriced** patches.

**After each night, or when something looks off**
- [ ] Price anything new, then **Patch Tracker → Refresh reports**.
- [ ] Look at `Duplicates`; void any real double entry by `rowKey`, then refresh again.
- [ ] Fix any division-less or wrong-division line in `DivisionFixes`, then refresh.
- [ ] To check a session, a rep's rows or a disputed line without touching the league data, open its exported `.zip` with **Review a backup** — a review is read-only and changes nothing.
- [ ] Confirm the **Report** totals match what you expect to spend.

**End of season**
- [ ] Last session exported and synced, last report refreshed and (if needed) saved or printed.
- [ ] Reps who have left revoked (`revokeRep`).
- [ ] Keep the spreadsheet as the league's record; it holds the prices, voids, fixes and every rep's rows.

---

Two things worth keeping in mind above all: **one token per rep** (it is the only thing that decides whose rows an upload is), and **the sheet is shared per file, not per tab** (a rep given access can read every tab, including the Report with its costs). Everything else in this guide follows from those two. Money lives on the sheet only — the phone tracks the patches and never a price.
