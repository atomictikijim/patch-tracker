# Two-device sync for one rep — design (fallback)

**Parked plan:** `docs/superpowers/plans/2026-12-10-two-device-sync-per-line-merge.md`.

**Date:** 2026-12-10
**Status:** parked fallback — **not scheduled.** The stale-upload guard
(`2026-12-10-stale-upload-guard-design.md`) is what gets built now, because one device per league
night makes a merge unnecessary. Reach for this design only if a rep really does add lines to one
session on both devices before a sync.
**Problem owner:** the league rep who brings the tablet some nights and the phone on others.

## Intent

A rep may log awards on either device on a league night. Both devices must end up
holding the same sessions and the same lines, without losing a line somebody
entered on the other device. The league sheet stays the hub: it already holds every
line both devices upload, and it already has a read-back (`action: "pull"`).

## Goals

- One rep token on both devices. Same `reporterId`, so both devices see one tab and
  one set of rows on the sheet.
- A **Sync now** action that pulls the sheet, merges it into the device, then
  uploads whatever the device has that the sheet does not.
- A session edited on both devices merges line by line. No line is lost by a sync,
  including when the two devices upload at the same moment.
- A line deleted on one device stays deleted after the other device syncs.

## Non-goals

- Photos (they are local files; a merged event has no photo from the other device).
- Prices, custom patch types and their icons, teams, player names. Those are local
  to a device today and stay that way; a pulled session resolves players by number
  and patch types by name, exactly as **Restore from the league report** does.
- Merging two sessions that were created separately on the two devices. They keep
  their own `syncId` and appear as two sessions; the rep picks which to use. Fuzzy
  matching by name and date would silently merge two real league nights.
- Real-time sync. Sync is a button, not a background process.

## What exists today, and what breaks

- `Session.syncId` (a UUID, minted at the first upload) identifies a session in the
  sheet. `Lines` rows carry `rowKey = reporterId|syncId|lineIndex`, and only that
  key is stable; `Voids` matches on it.
- `storeUpload_` **replaces every row** of a session (`replaceUpload_`): the phone
  sends the session as it stands and the sheet drops whatever it held for that
  `syncId`. Two devices uploading the same session therefore erase each other's
  lines. This is the failure the design must remove.
- `handlePull_` returns sessions and lines for the token's `reporterId`, with no
  per-line identity and no timestamps. A restore adds sessions the phone lacks and
  ignores the rest.
- A line has no identity of its own: `lineIndex` is assigned by upload order, so
  the same line can move when the set of lines changes.

## Chosen approach: per-line upsert, with ids minted on the phone

Give every line an identity and a last-write time, and make the sheet merge by that
identity instead of replacing the session. The **sheet allocates each line's
`lineIndex`**, once, when it first stores the line, so no two devices can mint the
same `rowKey` for different lines and every existing `Voids` row keeps matching.

### Line identity

Each `PatchAwardLine` gains two fields, set when the line is created and never
changed by an edit, plus a write stamp:

| Field | Android | iOS | Meaning |
|---|---|---|---|
| `lineId` | `String` (UUID) | `String` | Identity of this line, on both devices and in the sheet. |
| `editedAt` | `Long` (epoch millis) | `Date` | Bumped on every write to the line, including the $1 mark and fulfilment. |
| `lineIndex` | `Int` | `Int` | Read-only copy of the sheet's allocation, so a phone can show and keep its `rowKey`. Assigned by the sheet, never by the phone. |

Migrations: Room `version = 17` → 18 adds `lineId TEXT NOT NULL DEFAULT ''` and
`editedAt INTEGER NOT NULL DEFAULT 0` (`lineIndex` is not stored: it only exists on
the sheet and comes back on a pull). SwiftData adds `lineId` and `editedAt` with
defaults. A blank `lineId` is filled the first time the line is prepared for a sync,
so no existing award is lost, and a line already on the sheet takes its `lineId` and
`lineIndex` from the pull, which keeps its `rowKey` — and every `Voids` row that
quotes it — unchanged.

### Payload

The phones send `schema: 2` for this. Every new key is optional, so an old phone
still uploads `schema: 1` and the sheet keeps the old whole-session replace for it.

```json
{
  "schema": 2, "token": "…", "syncId": "…",
  "session": { "name": "Fall 2026", "createdDate": "…", "exportedAt": "…" },
  "awards": [{
    "playerNumber": "12345", "division": "682", "dateEarned": "2026-11-03",
    "patches": [{
      "name": "8-Ball Break and Run", "awardedAtTime": true, "fulfilledDate": null,
      "optedForRaffle": false, "feePaid": false,
      "id": "3f1c…", "editedAt": "2026-12-10T18:02:11.412Z"
    }]
  }],
  "deletions": [
    { "lineId": "9a24…", "at": "2026-12-10T18:03:00.010Z" },
    { "lineId": "", "session": true, "at": "2026-12-10T18:04:00.000Z" }
  ]
}
```

`deletions` is the tombstone list: a line the phone removed (deleting an award
removes each of its lines, and each one gets its own entry), or a whole session
(`lineId` empty). A phone with no `deletions` key sends none, which means "I deleted
nothing".

### Sheet storage

- `Lines` gains `lineId` and `editedAt`, added by name like `feePaid`
  (`ensureLinesLineIds_`), so an older tab keeps its columns in place. `HEADERS.lines`
  goes from 13 to 15 columns, and `Code.test.js`'s width assertion and the README's
  column table move with it.
- A new `Deletions` tab, on the same reasoning as `Voids`: an upload never clears
  it. Columns `reporterId | syncId | lineId | deletedAt`; an empty `lineId` means the
  whole session.
- `storeUpload_` merges when `schema` is 2:
  - For each incoming line: find the stored row by `(reporterId, lineId)`. Found →
    overwrite only when the incoming `editedAt` is later; equal stamps break on the
    higher `lineId` string, so both devices pick the same winner. Not found → append
    it, assigning `lineIndex = max(index of this session) + 1` and `rowKey` from it.
  - A stored row of this `(syncId, reporterId)` that the upload does not mention is
    **kept**. That is the change that makes a concurrent upload harmless.
  - Each incoming tombstone is appended to `Deletions` (deduplicated by
    `reporterId|lineId`), its `Lines` row is removed, and a session tombstone
    removes the session's rows and its `Sessions` row, so the report and the tabs
    stop counting it.
  - A line with no `id` (a `schema: 1` upload) is stored by the old replace path,
    with `lineId` minted on the sheet as `syncId|index`, so it is stable from then on.
  - `Sessions.lineCount` is the number of rows the session now has, not the number
    in this upload.
- `handlePull_` also returns, per line, `id`, `index` (the sheet's `lineIndex`),
  `editedAt` and the row's `rowKey`; plus `deleted: [{lineId, session, at}]` and
  `voided: [{lineId, rowKey}]` for that rep, so a device can drop what the sheet has
  rejected.

### Merge, on the device

Runs after a successful pull, per session, and only for that `syncId`:

1. **Sessions:** match a pulled session to a local one by `syncId`. No local match →
   create it (the restore path, reused): resolve players by number, patch types by
   name, rebuild one event per `(playerNumber, division, dateEarned)`.
2. **Lines:** index both sides by `lineId`.
   - On the sheet, not local, not tombstoned → insert locally, with the sheet's
     `lineId` and `lineIndex`.
   - On both → keep whichever has the later `editedAt` (same tie-break as the sheet).
   - Local, not on the sheet → keep as it is. It has never been uploaded, so the
     upload that follows sends it.
3. **Tombstones:** apply the union of both sides' deletions; keep that union locally
   so the next merge cannot bring a deleted line back.
4. **Voided lines:** a line the sheet reports as voided is deleted locally and
   tombstoned, so the device stops re-sending it.
5. Mark the session's merged lines unsynced (clear `syncedAt`) so the next upload
   sends the union, and recompute the repeat marks from the merged lines (the app's
   `RepeatRules`, not the sheet's).

### The step that cannot lose a line

Two devices sync at the same moment: A pulls, B pulls, A merges and uploads, B
merges and uploads. Because the sheet upserts **per `lineId`**, allocates indexes
itself, and never deletes a row it was not told to delete, B's upload adds B's lines
beside A's and leaves A's rows alone. The only overwrite is the same `lineId` on both
sides, where the later `editedAt` wins — that is one line edited twice, and the newer
edit survives.

The earlier alternative — keep `replaceUpload_` and have each upload carry
`baseUploadedAt`, with the sheet answering `409 stale` and the phone re-pulling —
is rejected: it needs every phone to implement a retry loop, and a phone that
crashes between pull and upload simply never syncs that night's work.

### Deployment order

A `schema: 2` upload against a sheet that still runs the old script is refused with
the existing `schema_unsupported` error, and the phone says to update the sheet's
script. That is deliberate: the old script would replace the session and lose the
other device's lines. The sheet must be pasted and refreshed before either phone is
updated. A `schema: 1` upload keeps working unchanged, because a phone with no
`lineId` cannot merge anyway.

## UI

- **Android:** `SettingsDialog`, in the **League Reporting** section beside
  **Restore from the league report** (there is no account-level button on the
  Sessions list): **Sync now**. It reports "Pulled N sessions · sent M lines" and
  does nothing when the token has no other device.
- **iPhone/iPad:** the Sessions tab's gear sheet, same section and wording.
- Both reuse the existing `SyncClient` and its error strings; a failed sync says so
  and leaves local data untouched.

## Constraints and costs

- One token shared by two devices is already supported (`reissueRepToken` gives a
  replacement phone the same `reporterId`); this design adds no second linking
  concept.
- A session is only on the sheet once a device uploads it; a session created on the
  tablet and never uploaded stays unknowable to the phone. **Sync now** warns when a
  session has never been uploaded.
- `Deletions` grows like `Voids`; a refresh prunes tombstones older than the oldest
  live session.

## Testing

- `web/apps-script/Code.test.js`: two `schema: 2` uploads of one `syncId` keep both
  sets of lines; an older `editedAt` never overwrites a newer row; an equal stamp
  breaks the same way on both sides; a line tombstone removes exactly one row and a
  session tombstone removes the session; a pull returns ids, indexes, `editedAt`,
  deletions and voided lines; a `schema: 1` upload still replaces and mints ids.
- Android: `SyncMergeTest` over the merge function, one case per rule, plus a Room
  17→18 migration test beside the existing ones.
- iOS: the same table in `SyncMergeTests`; the merge is a pure function over
  `[SyncLine]`, so no `ModelContainer` is needed.
- `verify-clients.js`: one rep, two payloads, both devices' lines present and the
  report unchanged.
