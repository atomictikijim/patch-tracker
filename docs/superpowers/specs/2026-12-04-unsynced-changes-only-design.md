# Only sync a session's changes

## Intent and why

A rep who taps Sync sends every line of the session again, including every line that has not
changed since the last successful upload, and the League Report button offers **Sync now** even
when nothing has changed. The upload is idempotent — `replaceUpload_` rewrites that rep's rows for
the session — so a repeat sync never adds a second copy, but the phone cannot know it has nothing
to send.

The operator chose the smallest option: **per-line synced marks, and a full-session upload only
when one of that session's lines changed.** A repeat tap with nothing edited sends nothing. The
upload itself is unchanged: it still replaces the whole session, so the sheet and the operator's
`rowKey`s stay exactly as they are.

## What already holds

- **A repeat sync already never creates a second row.** `Code.gs`'s `replaceUpload_` clears and
  rewrites that reporter's `Sessions` and `Lines` rows for the `syncId`, so a line that went Owed →
  Fulfilled overwrites its own row as long as it keeps its place in the session's award list, and
  the operator's `Voids`/`DivisionFixes` keys still match it.
- **"Was uploaded" already has a marker**: the `SessionSyncState` file (Android) /
  `sync_state/<syncId>` marker (iOS), written only when the endpoint accepts an upload, cleared
  beside the prepared `PendingSync` body. It is what lets a session that had lines and now has none
  still clear its rows.
- **Repeat detection is already computed, never stored**, by the `(playerId, patchTypeId, sessionId,
  division)` rule on both phones (`PatchListScreen.repeatLineIds`, iOS's matching set), excluding
  carried-over owed lines.
- **The upload body is built from live award lines** at the tap (`SyncPayload.build(...)` /
  `SyncPayload.build(for:syncId:)`), so an edit made before the tap is already in it.

## Goals

- A repeat tap with nothing edited sends nothing, and the button says so instead of reporting.
- A tap after any edit — a new award, Owed → Fulfilled, a changed awarded time, date earned,
  division, patch type or raffle choice — sends the session again, and the changed line updates its
  own row on the sheet (it is never a second row).
- Removing a line in an open session sends the session again, so the removed row goes; removing
  the last line keeps today's empty-clear behaviour.
- The finalized path is unchanged: the prepared body, "Nothing to sync", and the final upload.
- The sheet, the wire format and `schema` are unchanged: the marks are the phone's own.

## Non-goals

- No change to the upload or the response, no new sheet column, and nothing new in the League
  Report or the per-rep tabs. A repeat sync today and a repeat sync with this change produce the
  same rows.
- No delta upload: a changed session still sends all its lines. Sending only the changed lines
  would need a stable per-line id, which the sheet does not hold — its `rowKey` is the line's
  position (`reporterId|syncId|lineIndex`) and moves whenever an award is added or removed — plus a
  server upsert path. That option was declined.
- No automatic upload on edit, no background sync, no change to `Voids`/`DivisionFixes`
  (still the final upload's business) and no new marker UI beyond the button's existing states.
- No per-line marks in the sheet, no sync of the marks, and no change to the restore (a restored
  session comes in unsynced, so a replacement phone can send it again — the sheet may be missing
  changes).

## How it works

### Both phones: a `syncedAt` mark on each patch line

`PatchAwardLine` gains `syncedAt` (Android: a Room column, epoch millis, migration 16 → 17 with its
test; iOS: a new SwiftData attribute, which migrates additively):

- **Set on success:** a successful before-finalize upload marks every line of that session with the
  upload's moment. The finalized prepared-body path does not mark (its awarded lines are cleared
  when the body is prepared), and the existing "was uploaded" marker is still written there too.
- **Cleared by any change:** every line of a session is unmarked when any of its lines changes —
  a new award, Owed → Fulfilled, the awarded time, the date earned, the division, the patch type
  or the raffle choice — and when the event's date earned or division changes, since those re-key
  the repeat rule and change what the next upload says.
- **Removing a line** unmarks the session's remaining lines, so the next tap rewrites the
  session and the removed row goes; removing the last line leaves the empty-clear path (the
  marker) intact.
- A line added by the restore starts unsynced, so a restored session can still be sent.

### The gate

`SyncGate` (both phones) gains "does this session have an unsynced line?" and becomes:

| Session | Lines | Unsynced line | Was uploaded | Sync enabled |
| --- | --- | --- | --- | --- |
| not finalized | 1+ | yes | any | yes — builds and uploads live |
| not finalized | 1+ | no | yes | disabled, "Nothing to sync" |
| not finalized | 0 | — | no | hidden (nothing to report) |
| not finalized | 0 | — | yes | yes — clears that rep's rows |
| finalized | — | — | prepared body | yes (unchanged) |
| finalized | — | — | none | disabled, "Nothing to sync" (unchanged) |

The "was uploaded" marker keeps its current meaning for the empty-clearing row; a session with no
marker is never "nothing to sync". A failed attempt marks nothing, so the button stays ready.

### What the rep sees

The open-session footer gains one sentence: "Sends this session's patch lines as they stand now —
only if something changed since the last sync." The success message, the unpriced note and every
failure message are unchanged; the disabled state reuses today's "Nothing to sync".

## Approaches considered

1. **Per-line `syncedAt` and a gate on it (chosen).** Each record knows when it was last sent, so
   an edit clears exactly the line it touches (plus the session's other lines), and a repeat tap
   sends nothing. The upload stays a full-session replacement, so the sheet is untouched.
2. **A session-level "needs sync" flag only.** Fewer moving parts, no Room/SwiftData schema change
   on the lines — but every edit path and every delete has to remember to set the flag, a single
   missed path silently drops an edit from the sheet, and "this record was synced" (what the operator
   asked for) would not be represented anywhere. Rejected as the weaker invariant.
3. **Delta upload: send only the changed lines, upsert each by a stable id.** Honest and smallest on
   the wire, but it needs a per-line id the sheet can prove across renumbering; `rowKey` is a
   position, and the earlier design deliberately left per-line keys provisional. It also adds a new
   server write path beside the replacement. Declined by the operator (option B).

## Constraints

- The repository's rules: `FEATURES.md`'s `last updated` moves (`Version` only with a version bump),
  and `PROGRESS.md`/`NOTES.md` gain an entry.
- Android: a `MIGRATION_16_17` with a `MigrationTestHelper` test beside the existing ones (never
  `fallbackToDestructiveMigration`), and JVM unit tests for the gate and the mark-clearing paths.
- iOS: `swiftc -parse` locally; the real test run needs `ios-ci` on push, and the app cannot be built
  on this machine.
- The tablet check runs against a scratch deployment only, never the real league sheet.
- Old phones and old deployments keep working: `schema` stays `1` and the upload body is unchanged.

## What is left to the builder

- The exact wording and placement of the footer sentence, and whether the gate's extra input is a
  parameter on `SyncGate.of` or a small helper beside it.
- Where the mark-clearing lives on each phone (one repository/VM helper called from every edit path,
  or inline at each call site) and how the event's date-earned/division change is routed through it.
- Whether `PatchAwardLineDetails` (the joined list projection) also carries `syncedAt`, so the list can
  show a per-line state, or whether the list stays button-only.
- Whether the plan adds a server test proving a second upload with one changed line leaves the other
  rows as the first upload wrote them (beyond the existing idempotency coverage).
- The plan's task order and commit boundaries.
