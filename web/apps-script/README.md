# Google Sheets reporting pilot (Apps Script)

The ingest + reporting half of [`WEB_REPORTING_PLAN.md`](../../WEB_REPORTING_PLAN.md), working
end-to-end from a phone before any app-side sync code exists.

**What this does:** receives a session as JSON — while it is still being worked on, or once it
is finalized — merges it into one spreadsheet idempotently, keeps a **Report** tab totalling
patches issued and their cost by session and patch type, and hands a rep's rows back so a
replacement phone can restore them.

**What this does not do (yet):** talk to the apps. There is no `SyncClient` on either platform
yet — the upload is tested from the phone's browser.

---

## Three Apps Script constraints that shaped this code

Hard platform limits, not choices. Read them before changing the contract.

1. **`doPost(e)` cannot see request headers.** Google closed the feature request
   ([issuetracker 67764685](https://issuetracker.google.com/issues/67764685)) as unlikely to be
   implemented. An `Authorization: Bearer …` header never arrives. **The token travels as a
   `token` field in the JSON body** — on both hosts, so the app keeps one code path.
2. **Responses always have HTTP status 200.** `ContentService` cannot set 401/400/429. Success and
   failure are carried by the JSON body instead: always check **`ok`**, never the HTTP status.
3. **A POST is answered with a 302** to a one-time `script.googleusercontent.com` URL that serves
   the body over GET. A client that refuses redirects on POST, or resends the POST to that URL,
   fails. `HttpURLConnection` and `URLSession` follow this by default — verify it on device before
   trusting a sync button.

---

## Setup (about 5 minutes)

1. Create a new Google Sheet. Name it something like `Patch Tracker — League Reports`.
2. **Extensions → Apps Script**. Delete the starter `myFunction`, paste [`Code.gs`](Code.gs).
3. Add the manifest: **Project Settings → "Show `appsscript.json` manifest file"**, then paste
   [`appsscript.json`](appsscript.json). (`ANYONE_ANONYMOUS` is what lets a phone POST without a
   Google sign-in.)
4. Save, then run **`initSheet`** once from the editor and approve the authorization prompt. It
   creates every tab and header and mints the first rep token.
5. Open **Execution log** and copy the token it printed. It is shown **once** — only its SHA-256
   hash is stored. Lost the phone? Run **`reissueRepToken('rep-…')`** for the **same** rep: it
   mints a fresh token that keeps their `reporterId`, so their rows and their tab stay theirs (the
   old token stops working). Use `addRep('Name')` only for a *new* rep — it would see none of the
   old rows.
6. **Deploy → New deployment → Web app**: Execute as **Me**, access **Anyone**. Copy the `/exec`
   URL.
7. Open that URL **on the phone**. It's the test page.

## Test one upload from a phone

1. On the phone, open the `/exec` URL.
2. Replace `PASTE-YOUR-TOKEN-HERE` in the text box with the token from step 5.
3. Tap **Send test upload**. A JSON result appears, e.g.
   `{"ok":true,"reporterId":"rep-…","sessionKey":"summer 2026","lines":4,…}`.
4. Check the Sheet: one row in **Sessions**, four in **Lines**.

**Idempotency check:** tap Send again without changing anything. `Sessions` should still hold one
row for that `syncId` and `Lines` the same four — a resend replaces that rep's rows rather than
appending. Change the `syncId` and you get a second upload, as you should.

**A session need not be finalized to be uploaded.** A rep can tap **Sync now** during league
night, and each tap replaces that session's rows with the count so far; exporting the session and
syncing again replaces them with the final copy. There is nothing on the sheet that marks a row
as "in progress" — `Sessions.uploadedAt` shows when it last arrived, and the final upload is
the last one before the session is locked.

## Pull a rep's rows back

One `POST` with `"action": "pull"` returns that token's `Sessions` and `Lines` rows and changes
nothing. It is how a replacement phone restores what was last uploaded:

```bash
curl -sS -L -X POST "$EXEC_URL" -H 'Content-Type: application/json' \
  --data '{"schema":1,"token":"YOUR_TOKEN","action":"pull"}'
```

```json
{"ok":true,"schema":1,"reporterId":"rep-…","reporterName":"Dana","reporterPlayerNumber":"12345",
 "reporterDivisions":["012","034"],
 "sessions":[{"syncId":"…","name":"Summer 2026","createdDate":"2026-05-01",
              "exportedAt":"2026-07-20","uploadedAt":"2026-07-20T18:04:11.000Z","lineCount":4}],
 "lines":[{"syncId":"…","playerNumber":"12345","division":"012","dateEarned":"2026-06-02",
           "patchName":"8-Ball on the Break","awardedAtTime":true,"fulfilledDate":null,
           "optedForRaffle":false,"feePaid":false}]}
```

A bad or revoked token is still `unknown_token`. `reporterDivisions` is the list the rep's phone
declared, as stored on their `Devices` row. The rows come back **as they were written**: a
`DivisionFixes` or `Voids` row the owner added afterwards shows up on that rep's next upload,
not on this pull. An older deployment ignores `action`, reads the request as an upload and
answers `missing_syncId`, which the phones report as "the report is older than this app".

The test page is pre-filled from `FIXTURE_JSON` in `Code.gs` — the single copy of the fixture, so
it can't drift from the tests. From a computer, the same body posts with:

```bash
curl -sS -L -X POST "$EXEC_URL" -H 'Content-Type: application/json' \
  --data '{"schema":1,"token":"YOUR_TOKEN","syncId":"11111111-1111-4111-8111-111111111111","platform":"android","appVersionName":"1.0","appVersionCode":8,"session":{"name":"Summer 2026","createdDate":"2026-05-01","exportedAt":"2026-07-20"},"awards":[{"playerNumber":"12345","division":"012","dateEarned":"2026-06-02","patches":[{"name":"8-Ball on the Break","awardedAtTime":true,"fulfilledDate":null,"optedForRaffle":false,"feePaid":false}]}]}'
```

`-L` matters: without it you'll see the 302 and no body.

Each line also carries `feePaid`, the rep's "$1 collected" mark for a repeat patch (the first
patch of a type in a session is free). A report built before this deployment has no such key, and
those lines are read as paid.

`"unpriced"` will list patch names until you fill the **Prices** tab — that's the owner's to-do
list, not an error.

---

## Sheet tabs

| Tab | Purpose |
| --- | --- |
| `Devices` | One row per rep: `tokenHash`, `reporterId`, `reporterName`, `createdAt`, `lastUploadAt`, `revoked`, `playerNumber`, `divisions`. Never stores a plaintext token. The phone relabels its own row with the rep's name, roster number and declared divisions (see *Who is reporting* below); `playerNumber` and `divisions` are appended last so a sheet created before them only needs their header cells added, which an upload does itself, each by header name. |
| `Sessions` | One row per **upload** — `syncId`, `reporterId`, `sessionName`, `sessionKey`, `createdDate`, `exportedAt`, `uploadedAt`, `lineCount`, `platform`, `appVersion`. Several reps uploading the same league session produce several rows sharing one `sessionKey`. |
| `Lines` | One row per patch line, plus `feePaid` (the rep marked the repeat's $1 collected) and `rowKey` (`reporterId\|syncId\|lineIndex`) which is how Voids finds it. A tab created before `feePaid` gets the column itself, after `optedForRaffle`, so `lineIndex` and `rowKey` keep their cells. |
| `Prices` | `patchName`, `unitCostCents`, `effectiveFrom`. **Integer cents — 500 means $5.00.** |
| `SessionMap` | `rawName` → `canonicalName`, so "summer" and "Summer '26" land on one league session. |
| `Voids` | `rowKey`, `voidedAt`, `voidedBy`, `note`. Excludes a line from cost without deleting it. |
| `DivisionFixes` | `rowKey`, `division`, `fixedAt`, `fixedBy`, `note`. Corrects the division on one line **without deleting it**, and survives that rep's next re-upload — see *Why `Voids` is a separate tab* below, same reason. |
| `Report` | **Generated** by `refreshReport()`. Don't hand-edit — it is rewritten on every upload. |
| `Duplicates` | **Generated.** Same player, patch, division and date reported by two different reps in one session — one row per involved line, with the `rowKey` to void. |

## Who is reporting

The **token** decides whose rows an upload is — it is the only gate, and one rep's upload can
never touch another's rows. The upload may also say who the human is (all fields optional, every
one validated before anything is written):

```json
"reporter": { "name": "Dana", "playerNumber": "12345", "divisions": ["012", "034"] }
```

That is what the rep typed into **Your player number**, **Your name on the report** and **Your
divisions** on the phone: one token for a rep who covers several divisions (up to 10 — an
eleventh rejects the upload), each entry 3 digits, duplicates collapsed in the order entered. A
non-blank name is written onto that token's **own** `Devices` row, so the per-rep tabs below read
`Dana · 012` without the owner renaming anything after `addRep('Rep One')`, and the response echoes
the adopted name as `reporterName` and the list as `reporterDivisions`. The same list is written
onto the rep's **own** `Devices` row (`divisions`, comma-joined), so a replacement phone pulls it
back with the name and roster number instead of retyping it.

The older `"division": "012"` string is still accepted as a one-item list, and `divisions` wins
when both are present; the phone sends `division` only when exactly one is declared, so a build
talking to an older deployment fills a single-division rep's awards exactly as before.

**Reps are players too**, so `playerNumber` is the identity that actually holds up: it is the same
unique 5-digit number the roster uses, it is stored in the token's own `Devices` row (`playerNumber`,
column 7 — added on demand to a sheet that predates it), and it is shown in the tab heading and in
the Duplicates tab's *Reported by* column: `Dana (#12345) · 012`. Two reps who type the same name
still land on separate tabs. A declared division fills an award the app logged without one **only
when exactly one is declared**: with several, the line stays division-less (the `… · no division`
tab) rather than being guessed into one of them, which is what the before-export warning on both
phones is for.

The block is optional: a build that predates it sends nothing, and the `Devices` name is used exactly
as before. Both fields are validated (a name up to 40 characters, a division of 3 digits or blank)
and a bad value rejects the whole upload, so a typo cannot half-write a session.

## One tab per rep and division

The league-wide Report answers "what did the league spend". A rep asking "what did *I* give out in
my division" shouldn't have to filter it, so each rep gets a tab per division they record, named
like `Dana · 012`:

```
Dana · 012
Refreshed 2026-07-21T18:04:11Z · patches given out, patches still owed and repeat patches ·
raffle and voided lines excluded

Session      Patch type            Issued
summer 2026  8-Ball on the Break   3
summer 2026  9-Ball on the Break   1
summer 2026  Mini Slam             1
Total                               5

Owed patches
Player  Session      Patch type            Date earned
12345   summer 2026  Mini Slam             2026-06-02
67890   summer 2026  9-Ball on the Break   2026-06-09
Total owed                                  2

Repeat patches
Player  Session      Patch type            Repeat no.  Date earned
12345   summer 2026  8-Ball on the Break   2           2026-06-16
Total repeats                               1
```

One row per patch type per session, so a rep who covers several sessions sees them stacked, and
the same three exclusions apply as everywhere else: raffle lines, still-owed lines and anything
voided in `Voids` are not "given out".

Below those counts the tab carries two lists, so a rep can work from it without asking you:

- **Owed patches** — `Player | Session | Patch type | Date earned`. Every line from this rep and
  division that is still owed: not handed over at the time, no fulfilled date, and not a raffle
  entry. **Total owed** is the row count.
- **Repeat patches** — `Player | Session | Patch type | Repeat no. | Date earned`. Every repeat a
  player took in this rep's division, with **Total repeats**. A repeat is a patch the player already
  had in the **same session and division**: the earliest line is the free first award and each later
  one is a repeat, which is exactly how the app counts them. `Repeat no.` says 2 for the second,
  3 for the third, and so on.

Both lists are found across the whole league and then split by rep and division, so a player
reported by a second rep on a night the first one was away still shows as a repeat. A line voided
in `Voids` leaves both lists. A raffle taken *instead of* the patch is not listed, because no patch
was handed over — but it keeps its place in the order, so the next one still costs its $1. An owed
patch carried in from an earlier session cannot be told apart on the sheet, so it counts as an
occurrence: that can only make a repeat visible, never hide one.

**Counts only — no cost and no unpriced column.** A rep's tab is the one that gets handed around,
so it says nothing about money; the league Report keeps the spend. The owed and repeat lists carry
no cost either.

> **This is not access control.** Sheets permissions are per *file*, not per tab. If you share the
> spreadsheet so a rep can read their own tab, they can also open the Report tab and every other
> rep's tab. Keeping cost off the rep tabs limits accidental disclosure, nothing more. To actually
> keep spend private, keep the league Report in a second spreadsheet that imports from this one,
> or don't share the file.

Tabs are created on the first upload in which that rep and division gave something out, still owe
something or have a repeat, and **removed on refresh when they have nothing left to show** (e.g.
every line voided). The script remembers only the names
it created, in script properties, so it can clean up after itself without ever deleting a tab you
made. Two reps who share a display name get the rep id appended rather than sharing a tab:
`Dana · 012 (rep-9e8f7a6b)`.

Character limits apply to tab names — `: \ / ? * [ ]` are replaced with `-` and long names are
truncated — so a rep called `Dana/2` still gets a usable tab.

### Why `Voids` is a separate tab

An upload **rewrites** `Sessions` and `Lines` for that reporter's `syncId`. A `voided` column
would be silently cleared the next time that rep re-sent the session. Keeping voids in their own
tab, keyed by `rowKey`, survives every re-upload — and never deletes the audit trail on a sheet
that drives money.

`DivisionFixes` is the same shape for the same reason. To correct a division: filter `Lines` to
the rows with a blank `division`, copy the `rowKey` into `DivisionFixes` and type the 3-digit code.
It is applied as each line row is written (not only at report time), so the `Lines` tab, the
per-rep tab and the Report agree, and it survives that rep's next re-upload. An override that is
not 3 digits is ignored and counted in the Report's header line (`… · 1 division fix(es) ignored`)
— it is a typo on the sheet, so it never rejects a phone's upload or a refresh.

## The Report tab

Rewritten automatically after each upload, and on demand via **Patch Tracker → Refresh reports**
(the menu item matters: edit `Prices` or `Voids` and the numbers only change when you refresh).
That one menu item rewrites the Report, the Duplicates tab and every per-rep tab.

It has seven blocks:

```
Session      Patch type            Issued  Unit cost  Cost     Unpriced
summer 2026  8-Ball on the Break   1       $5.00      $5.00
summer 2026  9-Ball on the Break   1       $3.00      $3.00
Total                              2                  $8.00

By session   Issued  Cost    Unpriced
summer 2026  2       $8.00

Owed patches by division
Division       Owed patches
012            2
013            1
no division    1
Total owed     4

Owed patches
Division       Player  Patch type            Session      Date earned
012            12345   Mini Slam             summer 2026  2026-06-02
012            12345   Rackless              summer 2026  2026-06-02
013            67890   9-Ball on the Break   summer 2026  2026-06-09

Repeat patches by division
Division  Patch type            Repeats  Unpaid  Not given
012       8-Ball on the Break   2        1       1
012       9-Ball on the Break   1
012       Division total        3        1       1
013       Mini Slam             1
013       Division total        1
Total repeats                    4        1       1

Repeat patches
Division       Player  Patch type            Repeat no.  Date earned  Unpaid  Not given
012            12345   8-Ball on the Break   2           2026-06-09
012            12345   8-Ball on the Break   3           2026-06-23   unpaid
012            67890   9-Ball on the Break   2           2026-06-09           not given
013            12345   Mini Slam             2           2026-06-16

Raffle opt-ins by session
Session      Player  Opt-ins
summer 2026  12345   2
summer 2026  67890   1
Total opt-ins        3
```

**What is counted:** patches actually issued — awarded at the time, or a still-owed patch that has
since been given a `fulfilledDate`.

The third block is the league-wide owed list: how many patches each **division** still owes, so the
owner does not have to open every rep tab to add it up. It is a count of the same lines each rep
tab's **Owed patches** block lists, minus anything voided, and a line with no division is counted in
its own `no division` row, after the numbered ones. It is **owed, not spend**, so it never enters
the cost totals above.

Under those counts, the fourth block, **Owed patches**, lists every one of them: `Division | Player | Patch
type | Session | Date earned`, sorted by division and then player number, so the Report alone names
the player number, the patch and the division for each patch still to hand over. It reads the same
lines as the counts above, in the same order, so a voided line leaves both and the two can never
disagree. The `no division` lines come last here too, because those are the ones the owner has to
sort out first. **Date earned is the day only**, `YYYY-MM-DD`, on the rep tabs as well: a cell that
Sheets has turned into a real date, or a hand-edited one that carries a time, is read as its day,
never as `Tue Jun 02 2026 00:00:00 GMT+0100`.

The fifth block is the repeat list: **which patches came back**, one row per patch and division,
then that division's `Division total`, then `Total repeats`. A repeat is a patch a player already
had in the same session and division, the same rule the rep tabs and the app use, so these rows are
the league-wide version of each tab's **Repeat patches** block. Voided lines are not counted, and a
raffle taken instead of the patch is not a repeat — but it keeps its place in the order, so the
patch that follows it still counts. Like the owed block, this is a count, never money.

Two of its columns track the repeats that are still open: **Unpaid** counts the repeats the phone
records as unpaid that have **not been handed over yet** — the ones a rep can settle now with
**Collect $1** — and **Not given** counts the repeats that have **not been awarded at all**, neither
handed over at the time (`awardedAtTime`) nor given a `fulfilledDate` since. A repeat that was
handed over with **no fee mark at all** was recorded before the $1 gate existed (2026-12-04), because
the phones have refused to hand one over without the mark since then: it counts as **paid**, the same
reading a restore makes of a missing mark, and so does a blank cell. An unpaid repeat that is still
owed keeps its **Unpaid** count until it is settled. A blank cell in a count means zero. A `feePaid` cell that is blank — a line written before that
column existed — counts as paid, the same way the phones read it.

Under those counts, the sixth block, **Repeat patches**, lists every repeat: `Division | Player | Patch type
| Repeat no. | Date earned`, sorted by division, then patch type, then player number. Repeat no. 2
is the player's first repeat of that patch in that session, 3 the one after it, and so on — the same
numbers that player's team rep sees on their own tab's **Repeat patches** block. Both the counts and
this list come from one sorted list, so they cannot disagree. A line voided in `Voids` leaves both,
and a `no division` line is listed last here as well. Its **Unpaid** column says `unpaid` on every
repeat the phone records as unpaid that has not been handed over, so the row names the player who
owes it; a blank cell means paid. The column after it, **Not given**, says `not given` on every repeat that has **not been
awarded at all** — the same test the **Not given** count above uses — so the list and that count
agree row for row.

The seventh block is the raffle: **Raffle opt-ins by session**, one row per player and session with
their player number and how many times they opted in, then `Total opt-ins` for the league. Every
opt-in counts, whether the player took the patch as well or took the raffle instead of it, because
that is the entry the raffle is drawn from. Voided lines are not counted.

Each block's **title** and its **column header** are in bold, and nothing else is. A refresh resets
that first and then bolds only the rows it wrote, so a bold row holding data would mean the rewrite
did not finish.

**The header line** (row 2) carries the things you check first, so none of them needs a scroll to
the bottom blocks: when the report was refreshed, how many duplicate groups are waiting, how many
division fixes were ignored, how many patches the league still owes and how many repeats came back
— `… · 4 patch(es) still owed — see Owed patches by division · 2 repeat patch(es) — see Repeat
patches by division`, or `nothing still owed` and `no repeat patches` when there are none.

**What is excluded, deliberately:**

| Excluded | Why |
| --- | --- |
| Raffle-opted lines with no patch (`optedForRaffle` and not awarded) | The player took the raffle instead of the patch, so no patch and no cost. A raffle entry alongside a patch that was handed over (`awardedAtTime` true) is issued and costed like any other line. |
| Still-owed lines (no date) | A liability, not spend. They appear in the report on the day they're fulfilled. |
| Rows listed in `Voids` | The owner's "ignore this one" marker, e.g. a cross-rep duplicate. |
| Lines with no price | Counted in the **Unpriced** column instead of being silently costed at zero, so a total can't look complete when it isn't. |

**Pricing** is per line: the `Prices` row with the latest `effectiveFrom` on or before that line's
`dateEarned`. A blank `effectiveFrom` means "since forever", so a dated price supersedes it — that
is what you want when you fill prices in for the first time and later start dating them. Cost is
summed in integer cents and shown in dollars, so totals never drift. **Unit cost** shows `varies`
when a price changed mid-session; the cost total is still exact because each line used its own
price.

## The Duplicates tab

Generated on the same refresh. It lists every line that shares a league session, player number,
patch type, division and date with a line from a **different** rep:

```
Session      Patch type            Player  Division  Date earned  Reported by  Row key
summer 2026  8-Ball on the Break   12345   012       2026-06-02   Rep One      rep-1a2b3c4d|11111111-…|0
summer 2026  8-Ball on the Break   12345   012       2026-06-02   Second Rep   rep-9e8f7a6b|22222222-…|0
```

To resolve one: keep the line you trust and copy the **other** `rowKey` into `Voids`, then refresh.
The pair disappears from both tabs, and the voided line drops out of the cost total.

Nothing is merged automatically. Two genuine breaks by one player in one session look exactly
like a double entry, so this stays a human decision — the tab only narrows down where to look.
Note what it deliberately does *not* flag: raffle-opted lines (no patch, no cost), already-voided
lines, and repeats **within** one rep (that is the app's own `Repeat` flag). The Report's header
line tells you how many duplicate groups are waiting.

## Managing reps

- **Add:** open the sheet → **Patch Tracker → Add rep…**; type the rep's name, then their
  5-digit roster number (leave it blank if you don't know it — their first upload writes it). The
  popup shows the token once, and it is in the execution log too: copy it then. Cancel at either
  box adds no one. `addRep('Dana', '12345')` from the editor still works, but it cannot prompt —
  `getUi()` needs the sheet's own menu.
- **Remove:** `revokeRep('rep-1a2b3c4d')`. Their rows stay; future uploads get
  `{"ok":false,"error":"unknown_token"}`.
- One token per rep, **never a shared league token** — rows must be attributable, and one rep's
  resend must not be able to touch another's data.

## Checks that run without a Google account

Two Node scripts — no deployment, no Google login:

```bash
node web/apps-script/Code.test.js        # the endpoint itself: validation, rows, report maths
node web/apps-script/verify-clients.js   # the two phone clients' real payloads, end to end
```

`Code.test.js` loads `Code.gs` into a `vm` with the Google globals stubbed (that sandbox lives in
`harness.js`, shared with the second script), so it can check validation, the idempotent re-send,
the report arithmetic, duplicates, voids and the per-rep tabs. `verify-clients.js` takes the dumps
in `fixtures/` — produced by the shipping serializers, not retyped here — and pushes them through
the same `Code.gs`: both are accepted, what lands in `Lines` and `Report` is asserted, a re-send
replaces rather than doubles, and a cross-rep duplicate is voided by the `rowKey` a client actually
produced.

`fixtures/android-payload.json` came from the Android `SyncPayload.build`;
`fixtures/ios-payload.json` from `SyncPayload.makeBody` + `SyncPayload.awards(for:)` compiled
straight from the iOS source. Regenerate them whenever a payload field changes (how, is recorded at
the top of `verify-clients.js`) — otherwise the check is testing last week's clients.

One deliberate exception: these two dumps predate the optional `reporter` block, and are kept that
way on purpose. They are exactly what a phone that has never filled the fields in still sends, so
they are the backwards-compatibility case — the block itself is exercised by merging one in inside
`verify-clients.js`, and both shipping serializers' handling of it is pinned by `SyncPayloadTest`
(Android) and `SyncPayloadTests` (iOS).

## Response reference

| `ok` | `error` | Meaning |
| --- | --- | --- |
| `true` | — | Stored. Returns `lines`, `skippedAwards`, `unpriced`. |
| `false` | `unknown_token` | Token missing, wrong, or revoked. |
| `false` | `schema_unsupported` | Payload `schema` is not `1`. |
| `false` | `invalid_json` / `empty_body` / `payload_too_large` | Malformed or > 200 KB. |
| `false` | `missing_syncId` / `missing_session_name` / `missing_patch_name` | A required field is blank. |
| `false` | `invalid_date` | Not a real `yyyy-MM-dd` day (`2026-02-31` is rejected). |
| `false` | `invalid_player_number` / `invalid_division` | Must be 5 digits / 3 digits (or blank). A bad `reporter.playerNumber` returns `invalid_player_number`; a `reporter.divisions` entry that is not 3 digits returns `invalid_division` with `field: "reporter.divisions"` (a bad legacy `reporter.division` reports the same field). |
| `false` | `too_many_divisions` | More than 10 entries in `reporter.divisions`. Returns `max: 10`; nothing is written. |
| `false` | `invalid_reporter_name` | The declared rep name is longer than 40 characters. |
| `false` | `busy` | Another upload held the script lock for 30 s. Retry. |
| `false` | `server_error` | Unexpected — check **Executions** in the Apps Script editor. |

## Troubleshooting

- **Blank page or "not found"** — the deployment URL changed. Re-copy it from
  **Deploy → Manage deployments** (a *new* deployment gets a new URL; edit the existing one to
  keep the same URL).
- **A change to `Code.gs` didn't take effect** — you must deploy a **new version**; editing the
  script doesn't update the live web app.
- **"No issued patches yet" on the Report tab** — nothing has been issued yet, or every line is
  raffle-opted, still owed, or voided. That's the correct answer, not a bug.
- **Cost is blank and `Unpriced` is high** — fill in `Prices` (in cents), then
  **Patch Tracker → Refresh report**.
- **Report looks stale** — it only recomputes on upload or when you pick the menu item.
- **Re-ran `initSheet` on a sheet with old data** — headers are rewritten, so reset the sheet
  rather than mixing layouts.

## Next steps (not built)

1. ~~App-side `SyncClient`~~ — built on both platforms (Android `HttpURLConnection`, iOS
   `URLSession`): token in the body, the 302 followed, `ok` checked, reachable from **Sync now** on
   a finalized session. Both now also send the optional `reporter` block, so a rep's tab is labelled
   from the phone rather than from the token's mint-time name.
2. A per-player statement, once the league wants one.
3. Deploy this pilot for real and run one export → **Sync now** from each phone. Everything above
   is verified offline; nothing has yet touched a live deployment.
4. A stale-upload guard, so two devices on one token cannot overwrite each other's session. Designed
   and planned, **not built** — on hold while several testers use the app
   (`docs/superpowers/plans/2026-12-10-stale-upload-guard.md`).
