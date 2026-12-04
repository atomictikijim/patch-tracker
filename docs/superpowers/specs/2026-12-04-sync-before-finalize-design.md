# Sync a session before it is finalized

## Intent and why

The league operator wants to know how many patches a rep has given out **as the night goes**,
not only once that rep finalizes the session. Today a rep can only upload a session by
exporting it, and exporting finalizes (locks) it — so the operator's Report tab is stale until
a session ends, and a rep who wants to keep the operator current has no way to do it without
ending the session.

The operator chose the smallest of the three options: **the rep taps Sync, nothing uploads on
its own.** No background job, no upload triggered by an edit.

## What already holds

- **The sheet already replaces, never adds.** `Code.gs`'s `replaceUpload_` rewrites that
  reporter's `Sessions` and `Lines` rows for that `syncId`, so re-syncing the same session
  produces exactly one copy. `Prices`, the Report tab, the per-rep tabs and the Duplicates tab
  are all recomputed on every upload.
- **The upload body is already built from live award lines** (`SyncPayload.build(session,
  lines, syncId, …)` on Android, `SyncPayload.build(for:syncId:)` on iOS) — the same function
  the export path uses. `exportedAt` already defaults to today.
- **`syncId` already outlives the screen.** `getOrCreateSyncId` persists it on the session, so
  the later export reuses it and replaces the earlier upload instead of adding a second copy.
- **The token still decides whose rows they are**, and the reporter identity block (name,
  player number, divisions) is already sent with every upload.

## Goals

- A rep can tap **Sync now** on a session that is **not finalized**, and the sheet reflects the
  awards logged so far.
- Repeat taps, and taps after more awards, replace that rep's rows for the session; they never
  double a line or a cost.
- The existing finalize path is unchanged: exporting locks the session, prepares the full body
  (before the awarded lines are cleared), and a later **Sync now** uploads that final copy over
  the mid-session one.
- The finalized-only "Nothing to sync" state and the offline retry model stay exactly as they
  are.

## Non-goals

- No background scheduling: no `WorkManager`, no iOS background refresh, no upload while the
  rep is not using the app. This keeps the v1 plan's "no WorkManager" decision and the promise
  that nothing leaves the device on its own.
- No new sheet tab, column or wire field: `schema` stays `1`, and the response contract is
  unchanged. The operator reads the same Report and per-rep tabs.
- Syncing does **not** finalize, lock, clear or carry anything in the app. It changes the
  sheet only.
- No "in progress" marker on the `Sessions` row (a later, separate change if the operator
  wants one): the row's `exportedAt`/`uploadedAt` already show when it was last sent.
- No change to identity validation, the ten-division cap, `DivisionFixes`, `Voids` or prices.

## How it works

### Both phones: the sync button leaves the finalized-only section

The session detail screen's League Report section today only renders when the session is
finalized. It moves out of that guard, and its visibility/enabled state becomes:

| Session | League Reporting configured? | Identity problems? | Sync enabled |
| --- | --- | --- | --- |
| not finalized, has award lines | yes | none | yes — builds and uploads live |
| not finalized, no award lines, never synced | yes | none | hidden (nothing to report) |
| not finalized, no award lines, one upload already succeeded | yes | none | yes — clears that rep's rows |
| finalized, waiting upload | yes | none | yes — uploads the prepared body (unchanged) |
| finalized, no waiting upload | yes | none | disabled, "Nothing to sync" (unchanged) |
| any | no | — | disabled with the existing "add the URL and token" copy |
| any | yes | any | disabled, with the existing red reasons |

"Already succeeded" is a marker written **after** the endpoint accepts the upload, not
`session.syncId` (which `getOrCreateSyncId` sets *before* the request goes out). A first attempt
that fails must not count, or a rep could clear the sheet rows of a session that never reached
it, leaving a zero-line `Sessions` row and a `Devices.lastUploadAt` the operator can see. The
marker is cleared with the session, alongside the prepared `PendingSync` body.

The identity line ("Reporting as Dana (#12345) · 012, 034") and the red reasons move out of the
finalized-only section too, so the rep sees them before tapping on an open session.

### A mid-session upload is not final: `Voids` and `DivisionFixes`

Each line's `rowKey` on the sheet is `reporterId|syncId|lineIndex`, and `lineIndex` is the
order the awards serialize. Adding or removing an award in an open session renumbers the lines
after it, so a `rowKey` copied into `Voids` (or keyed by a `DivisionFixes` row) before the final
upload can point at a different line on the next sync — silently voiding or re-dividing the
wrong line on a sheet that drives cost — or at nothing.

The operator chose **provisional counts, final corrections**: mid-session syncs are for the
running count, and voids and division fixes belong to the session's final upload. Nothing is
enforced in code — the sheet still applies every `Voids` row it finds, and a key that matches
nothing does nothing — so this is a rule in the operator guide, next to "ask reps to tap Sync at
the end of league night", and in the `Duplicates` tab's own wording.

### Both phones: what is sent

- **Not finalized:** on tap, build the body from live data at that moment —
  `getOrCreateSyncId(sessionId)`, then `getSessionAwardLines(sessionId)` — and upload it
  directly. No `PendingSync` file is written: nothing has been deleted, so a retry simply
  rebuilds (and a later tap includes whatever was added since).
- **Finalized:** unchanged — load the prepared `PendingSync` body, upload it, clear it only on
  success. A finalized session with no prepared body keeps today's "Nothing to sync".
- `exportedAt` in a live body is the day of the sync (the field means "when this body was
  built"; the README will say so).

### The messages

- Unfinalized, ready: "Sends this session's patch lines as they stand now. Syncing doesn't
  finalize anything — exporting still locks the session and sends the final copy. Safe to
  retry: a repeat replaces this session's rows instead of adding a second copy."
- Unfinalized, after success: "Uploaded N patch lines so far." plus the existing unpriced note.
- Finalized: the existing copy, unchanged.
- Failures (rejected code, unreachable) are the existing messages.

### The sheet's Report

`issued` counts a line when it was awarded at the time, or when a still-owed line has since
been given a `fulfilledDate`. So a mid-session upload shows the patches handed over so far;
still-owed lines are excluded exactly as they are today, and each later sync moves the totals
as lines are added or fulfilled. A cost shown for tonight can therefore change tomorrow — that
is the intended meaning of a running count, and the operator guide says so.

## Approaches considered

1. **Build live on tap (chosen).** No stored body for an open session; the screen rebuilds
   from the current awards at each tap. Nothing can go stale, and a retry is free. The cost is
   that a finalized session and an open one take two slightly different paths in the screen.
2. **Keep a `PendingSync` body for every session and refresh it on each change.** One upload
   path on both phones, but the file must be invalidated on every add/edit/delete or it uploads
   a stale copy, and it duplicates state that the database already holds. Rejected.
3. **Upload automatically after each change, or from a nightly job.** The operator declined;
   keeping uploads to an explicit tap leaves the phone in charge of the network.

## Constraints

- The repository's rules: Android's `versionName`/`versionCode` stay as they are (no release
  bump), `FEATURES.md`'s `last updated` moves but `Version` does not, and
  `PROGRESS.md`/`NOTES.md` gain an entry.
- Old phones and old deployments keep working unchanged: the wire format and `schema` do not
  change, and an older app that only syncs finalized sessions still uploads the final copy.
- iOS changes need `ios-ci` on push; the iOS app cannot be built on this machine.
- Android unit tests are JVM-only (`:app:testDebugUnitTest`); the UI wiring is checked on the
  tablet.
- A session with no award lines must not be able to wipe its sheet rows by accident — only a
  session with a successful earlier upload can send an empty body (that is how a rep clears
  rows after removing every patch).

## What is left to the builder

- The exact placement and copy of the button and footer on each phone, and whether the gating
  is extracted into a small pure helper (with JVM tests) or left inline in the screen.
- Where the "upload succeeded" marker lives on each phone (`SyncState` beside `PendingSync`, or
  a column) and its exact lifetime.
- Whether a server test is added for "a later upload with fewer lines replaces the earlier
  rows", beyond the existing idempotency coverage.
- The plan's task order and commit boundaries.
