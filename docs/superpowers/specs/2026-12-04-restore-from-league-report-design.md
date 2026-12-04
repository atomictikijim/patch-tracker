# Restore a rep's sessions from the league report

## Intent and why

The sheet is the durable copy of what a rep has sent, but nothing can read it back. If the
phone is lost, replaced or wiped, the rep restarts from zero while the league's sheet still
remembers every session they uploaded. This adds a **restore**: the replacement phone pulls
that token's sessions, awards and lines back into the app.

The operator chose: **restored sessions come back editable, with the newest becoming current**
when the phone has no current session. A re-exported old restored session would carry its owed
patches forward a second time — that is a rule in the operator guide, not a code guard.

## What the sheet holds, and what it does not

- `Sessions`: `syncId`, `sessionName`, `createdDate`, `exportedAt`, `uploadedAt`, `lineCount`
  (plus `reporterId`/`sessionKey`).
- `Lines`: `syncId`, `playerNumber`, `division`, `dateEarned`, `patchName`, `awardedAtTime`,
  `fulfilledDate`, `optedForRaffle` (`lineIndex`/`rowKey` are the sheet's own keys and are not
  needed to rebuild).
- `Devices`: `reporterName`, `playerNumber`, and a new `divisions` column holding the declared
  list comma-joined (see below).
- **Not held:** player names, award photos, prices, whether a session was finalized, and which
  session was current. A restored player comes back as its 5-digit number (named with that
  number until the rep renames it), and photos and player names are the rep's to redo.
- A line voided in `Voids` is still in `Lines` — voiding excludes a line from cost, it never
  deletes it — so it comes back as the rep recorded it.
- Rows already carry the operator's `DivisionFixes` correction; it is applied as each line is
  written.

## Goals

- A replacement phone with the Report URL and a token pulls that rep's sessions back.
- The restore **only adds** sessions whose `syncId` the phone does not already have. It never
  replaces, merges into or deletes an existing session, so it is safe on a phone that still has
  some of its data.
- A second restore adds nothing.
- Restored sessions are editable; the newest (by `createdDate`) becomes current only when the
  phone has no current session.
- Still-owed lines are restored **once**: an owed line that appears in both an older session and
  a newer one (because finalizing carried it forward) is kept only in the newer, the same rule
  finalizing applies.
- A session the rep **deleted on the phone comes back**, because deleting is local and the
  league's Report still counts that session (see *Deleting is local* below).
- The rep's name, roster number and declared divisions come back into Settings, filling only the
  fields the rep has not typed on the new phone.
- The pull carries the token in its **body**, like every upload, so it never lands in a URL or a
  log line.

## Non-goals

- No two-way sync: a restore does not push, merge edits upward or reconcile the two sides. The
  rep's next upload is still an explicit **Sync**.
- No automatic or background restore.
- No photos, player names, prices, or "finalized"/"current" flags come back.
- No web page for the owner: reissuing a token is one function run in the editor.
- No change to the upload body, `schema` stays `1`, and old phones keep working exactly as they
  do today (an upload with no `action` is untouched).

## How it works

### Server: a pull `action` on the same endpoint

`doPost` dispatches on a new, optional `action` field:

- absent or `"upload"` → today's `handleUpload_`, unchanged;
- `"pull"` → `handlePull_`: `authenticate_` the token (so `unknown_token` and a revoked token
  refuse exactly as an upload does), then read that `device.reporterId`'s rows and return them:

```json
{"ok":true,"schema":1,"reporterId":"rep-…","reporterName":"Dana","reporterPlayerNumber":"12345",
 "reporterDivisions":["012","034"],
 "sessions":[{"syncId":"…","name":"Summer 2026","createdDate":"2026-05-01",
              "exportedAt":"2026-07-20","uploadedAt":"2026-07-20T18:04:11.000Z","lineCount":4}],
 "lines":[{"syncId":"…","playerNumber":"12345","division":"012","dateEarned":"2026-06-02",
           "patchName":"8-Ball on the Break","awardedAtTime":true,"fulfilledDate":null,
           "optedForRaffle":false}]}
```

- `handlePull_` **writes nothing**: no `touchDevice_`, no report refresh, no lock held.
- An older deployment ignores the unknown `action`, treats the request as an upload and refuses
  it before writing (`missing_syncId`), so the phone must recognise that case and say the report
  deployment is older than the app.
- A rep's whole history is small (thousands of rows at most), so the pull is one JSON response;
  there is no paging in v1.

### Server: the upload also records the declared divisions

`handleUpload_` writes `declared.divisions.join(',')` onto the new `Devices.divisions` column
(appended after `playerNumber`, added on demand the same way), so the pull can hand the same
list back. A phone that sends no `reporter` block leaves it blank, exactly as before.

### Owner: a fresh token for the same rep

The sheet stores only the token's hash, and `addRep('Name')` mints a **new** `reporterId` — so
after a lost phone, a new rep token would see nothing of the old rows. `reissueRepToken(reporterId)`
run from the editor replaces that row's `tokenHash` with a fresh token's (the old token stops
working at once), keeps `reporterId`, `reporterName` and `playerNumber`, logs the new plaintext
token once, and refuses an unknown or revoked `reporterId`. The README's "Lost it? run
`addRep('Name')`" gains: for the **same** rep, run `reissueRepToken` instead.

### Phones: one Restore button in Settings

In the League Reporting section of Settings, beside the URL and token (enabled only when both are
set, and not while a restore runs):

- **Restore from the league report** — pulls, then rebuilds the local records:
  - sessions sorted by `createdDate`; each line grouped by session, then by `playerNumber`,
    `dateEarned` and `division` into one award event per group;
  - players matched by number, created with that number as their name when missing; patch types
    matched by name, created as ordinary custom types (no icon, so the generic fallback icon)
    when missing;
  - each line's `awardedAtTime`, `fulfilledDate` and `optedForRaffle` come straight across;
  - an owed line dropped from an older session when the same player, date and patch is owed in a
    newer one;
  - a session with no lines is skipped (there is nothing to rebuild);
  - a session whose `syncId` is already on the phone is skipped untouched;
  - the identity comes back: the pull's name, number and divisions fill the Settings fields
    that are **blank** on this phone, never overwriting what the rep has typed. A returned
    list that `divisionsProblem` rejects is ignored rather than written.
- Result message: "Restored 3 sessions, 12 awards, 18 patch lines." plus "2 sessions were already
  on this phone." when applicable, and "Nothing to restore: the league report has no sessions for
  this token." when the pull is empty — which is also what a token minted by `addRep` looks like,
  so the copy points at `reissueRepToken`.
- Failures reuse the existing messages (`unknown_token`, unreachable, HTTP errors); a pull that an
  older deployment rejects as an upload becomes "The league report is older than this app — ask
  the owner to update the deployment."

### Deleting is local

Deleting a session on the phone removes the phone's copy only; the row stays on the sheet and
the league's Report keeps counting it. So a restore brings that session back — that is the
sheet's record, not the phone's wish — and the operator guide says a rep who deletes one will
see it again after a restore unless the owner removes it from the sheet. Keeping a list of
deleted ids on the phone was considered and rejected: it would be lost with the phone anyway,
so it could only stop a restore on a phone that still has its data.

### What a restore cannot bring back

Only what was **last uploaded** comes back. Patches logged after the rep's last tap, and anything
never uploaded, are gone with the phone. The operator guide pairs the two features: reps tap
**Sync** at the end of league night (the before-finalize sync), and that same tap is what a
restore later has to draw from. The restore also works without it, but then it can only restore
sessions that were finalized.

## Approaches considered

1. **A pull `action` on the existing POST endpoint (chosen).** One endpoint, one transport, one
   token rule; `doPost` dispatches on `action`, and an upload with no `action` is byte-for-byte
   today's request.
2. **A `doGet` reader with `?token=…`.** Natural for reading, but the token would sit in the URL,
   where it lands in Executions and access logs — the exact reason uploads put it in the body.
3. **A full two-way sync.** Pull and push reconciled when the rep taps Sync. Much bigger, and it
   would make the phone and the sheet disagree about which edits win; the phone stays the source
   of truth for entry.

## Constraints

- The real league sheet must never be touched while building or testing: end-to-end checks run
  against a scratch copy and its own deployment.
- `schema` stays `1`; the upload body and response contract do not change.
- iOS changes need `ios-ci` on push; iOS cannot be built on this machine.
- The repo's rules: `FEATURES.md` and the operator guide updated in the same change, `Version`
  does not move, `PROGRESS.md`/`NOTES.md` gain an entry, no release bump.
- Deleting a session on the phone still clears its prepared upload; a restore creates sessions
  with no prepared upload (nothing has been exported), so their Sync state is the normal one.

## What is left to the builder

- Whether the restore is offered with a warning when the phone still has sessions (the delete
  case above means they come back), or always with the result message alone.
- The exact shape of the pull response and the local restore plan type on each phone, and whether
  the restore reuses `SessionBackup`'s importer or builds the records directly.
- Where the restore's JVM tests live, and whether the pull's contract is pinned in
  `verify-clients.js` as well as `Code.test.js`.
- The button's placement and copy inside the Settings sheet/dialog, and how progress is shown
  (the same inline message area the Sync button uses, or a dialog).
- Whether the pull response should be paged, and the response-size guard, if the maintainer wants
  one.
