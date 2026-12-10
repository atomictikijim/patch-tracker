# Stale-upload guard — design

**Date:** 2026-12-10
**Status:** designed, planned and **on hold (2026-12-10)** — the owner chose to watch the multiple
testers before any further update. This is the next step when that review ends; no code is written
yet. It replaces the per-line merge for now.
**Supersedes:** `2026-12-10-two-device-sync-design.md`, kept as the fallback for when a rep really
does edit one session on both devices.

## Intent

Stop one device from silently wiping another device's rows for the same session. One token, two
devices, and a refusal instead of a merge.

## What the sheet records

Each upload already records `platform` and `appVersion` on its `Sessions` row. It cannot tell two
Android devices apart, so the payload gains two root keys:

- `deviceId` — a UUID made once per install and kept.
- `deviceName` — a label the rep would recognise ("Pixel 8", "Android tablet").

`Sessions` gains `deviceId` and `deviceName`, **appended after `appVersion`** so the pull's existing
column positions keep working. On a tab that predates them the two columns are inserted by name —
not just two header cells, because an upload rewrites the tab with `HEADERS.sessions.length` columns
and a 10-column tab would refuse the write.

## The rule

On a `schema: 1` upload of a session that already has a row for this `(syncId, reporterId)`:

1. Stored `deviceId` blank (a row written before this work) → accept, as today, and record this
   device.
2. The upload sends no `deviceId` (an older phone) → accept, and leave the stored device as it is.
   A phone that cannot be named cannot be judged, and refusing it would lock out every phone that
   was never updated.
3. Stored `deviceId` equals this upload's → accept and replace. This device was the last writer, so
   its copy is the newest.
4. Stored `deviceId` differs and `force` is not set → **refuse**:

```json
{ "ok": false, "error": "stale_session",
  "detail": "Last sent from Android tablet on 2026-12-09T18:20:00.000Z" }
```

5. Stored `deviceId` differs and `force: true` → accept, replace, and record this device. The rep
   chose this.

The check runs before anything is written, so a refusal changes nothing — not even the rep's name,
which an upload otherwise adopts onto the `Devices` row.

Only the same-session case is guarded. A session the sheet has never seen is accepted as today, and
the guard never touches `Lines`, `Voids`, the Report or the rep tabs.

## How a refusal is resolved

The phone that was refused offers three buttons, with counts it can work out locally:

- **Send this device's copy** — re-post with `force: true`. Used when this device holds the truth.
- **Use the league copy** — pull, then replace this device's session from the sheet: delete the local
  session's lines and events, rebuild them from the pull, keep the session row and its name. Used
  when the other device holds the truth. The dialog says how many patch lines this device holds for
  the session and how many of them have a photo, because a rebuilt line has no photo.
- **Cancel** — nothing changes; the session stays unsynced and can be sent later.

Photos stay on the device that took them, so a line rebuilt from the league copy has no photo. That
is why the photo count is in the message.

## Why this and not per-line merge

- No `Room` migration, no `SwiftData` change, no `schema: 2`, no `Deletions` tab. The two new
  personal fields live in settings.
- Two sheet columns and an upload branch, instead of an upsert, tombstones, tie-breaks and
  sheet-assigned positions.
- The cost it accepts: a device cannot merge its own edits with the other device's. The rep picks a
  copy. That is the right trade while one device is used per league night.

## What it does not do

- It cannot detect that both devices entered lines for one session. It only stops the second upload
  from overwriting without a decision, and the counts it shows are this device's, not a comparison
  with the league copy (which only a pull could give).
- Once one device stamps a session that had no `deviceId`, the other device is refused on its next
  upload even if its copy is identical. One tap on **Send this device's copy** settles it.
- An older app against an updated sheet is accepted (blank `deviceId`) and unprotected; a newer app
  against an old sheet is accepted and unprotected too, so no refusal the phones cannot explain.
- It does not restore the guard for a session the rep deletes on the sheet.

## Testing

- Sheet: refusal when the stored device differs; accept when it matches; accept on blank; accept and
  overwrite on `force`; `detail` names the other device; a `force` retry leaves one `Sessions` row.
- Phones: the payload carries a stable `deviceId` across two builds; `stale_session` reaches the
  dialog rather than a generic failure; "Use the league copy" deletes only that session's lines.
