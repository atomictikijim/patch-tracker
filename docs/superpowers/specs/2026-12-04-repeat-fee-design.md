# Charge $1 for a repeat patch

## Intent and why

A repeat patch is a patch a player has already earned in the same session and division. The
league's rule is that the first patch of a patch type in a session is free, but each repeat costs
the player **$1**, and a player who chooses not to pay does not receive the patch.

Today the app records every patch line the same way, with no notion of a fee and no way for the
rep to record that the $1 was collected. The operator wants that mark, with the patched rule:
**a repeat is still recorded, but it cannot be marked as Awarded unless the $1 is marked
collected.** The line can stand as Owed until the player pays.

## What already holds

- **Repeat detection is already computed, never stored** (`PatchListScreen.repeatLineIds`, iOS's
  matching set, NOTES 2026-07-05): the key is `(playerId, patchTypeId, sessionId, division)`,
  sorted by `(dateEarned, eventId, lineId)`, and every line after the first is a repeat. Even a
  second identical line within one event is flagged. Carried-over owed lines are excluded.
- **A repeat is already visible**: the gold `RepeatBadge` on the patch line, and `(repeat)` in the
  share text `"{name} ({team}) — {patch} (repeat)"`. Both phones behave the same.
- **Every status already exists** (`PatchLineStatus`: Awarded, Owed, Raffle) and derives from
  `awardedAtTime` / `fulfilledDate` / `optedForRaffle` — there is no stored status.
- **Both lists already have a per-line "Mark Fulfilled"** (`markLineFulfilled` on Android, the
  same button on iOS), which is exactly the "mark it awarded later" action this rule must gate.
- **The edit screen already edits one patch card per line**, including the Awarded/Owed/Raffle
  choice, and a finalized session's entry is locked.
- **The sheet already replaces and carries a `Lines` tab** (`syncId, reporterId, sessionKey,
  playerNumber, division, dateEarned, patchName, awardedAtTime, fulfilledDate, optedForRaffle,
  lineIndex, rowKey`), written by every upload and read back by the restore.

## Goals

- The rep can record **"$1 collected"** on a repeat patch line, in the award form and from the
  list, and can clear it.
- A repeat line cannot be marked **Awarded** until that mark is set — neither in the form's
  "Awarded at the time" choice nor by the list's "Mark Fulfilled" — and both refuse with the same
  message.
- A repeat recorded **without** the mark stays **Owed** (outstanding), so it is recorded and
  visible and the rep can settle it when the player pays.
- The first patch of a patch type in a session and division never shows the fee, and no other
  status choice changes because of it.
- The mark travels in the league sheet, so a replacement phone's restore brings back which
  repeats were paid and which are still unpaid.

## Non-goals

- No change to **repeat detection**: the same `(player, patch type, session, division)` rule, the
  same flagging, and the same badge and share text.
- No money totals, no cash report, no per-rep cash ledger, and no change to the operator's Report
  tab — the sheet gets one boolean column, not a price or a total.
- No enforcement on the **finalized** path: a finalized session is still exported and locked
  exactly as today, and its lines are not re-checked.
- No change to `Voids`, `DivisionFixes`, the upload response or `schema` (`1` stays).
- No player-facing app: there is nobody to show "unpaid" to but the rep.

## How it works

### Both phones: a `repeatFeePaid` mark on each patch line

`PatchAwardLine` gains `repeatFeePaid: Boolean = false` (Android: a Room column, migration
16 → 17 with its test beside the existing ones; iOS: a new SwiftData attribute, which migrates
additively):

- **Shown only on a repeat.** The award form's patch card shows a **"$1 collected"** checkbox
  exactly when that line is a repeat by the existing rule, including a second identical line in the
  same entry and a repeat spanning two entries in the same session and division.
- **Awarded is gated on it.** While a repeat's checkbox is clear, the form's "Awarded at the
  time" choice is disabled — the line can be saved as Owed or as opted-for-raffle — and Save keeps
  today's other validation. The list's "Mark Fulfilled" refuses with the same message until the
  mark is set. Both say: *"Collect the $1 before awarding this patch."*
- **The mark can be set later**, so a repeat that is still owed — entered before the player paid
  — can be settled when they do: the checkbox in the form, and a "Collect $1" action beside the
  list's "Mark Fulfilled" (which then becomes available again).
- **A ruling:** an opted-for-raffle repeat needs no $1 — the player is not taking the physical
  patch, so the fee does not apply. Its checkbox is hidden with Raffle selected, and switching
  back to Awarded/Owed shows it again. Changing a repeat's status never clears the mark, and
  deleting an earlier line that made a line a repeat does not refund it: the mark stays on the
  line and is simply ignored while the line is no longer a repeat.
- **The lock:** a finalized session's entry is still read-only, so an unpaid repeat there can no
  longer be settled from the phones — the operator settles it in the sheet, per the guide.

### Server: one new `Lines` column

`Lines` gains `feePaid` after `optedForRaffle` and before `lineIndex`/`rowKey`, so no `rowKey`
moves:

- **Uploads** write `TRUE` for a paid line and `FALSE` otherwise, like every other boolean
  column. The field rides on the existing body
  exactly as `optedForRaffle` does; an older deployment ignores the extra key, so it keeps
  working, and `schema` stays `1`.
- **The pull** returns it, and `RestorePlan`/`SessionRestore` write it back onto the restored
  line. A report written **before this deployment** has no value: those rows restore as **paid**,
  because every repeat recorded before this change was recorded without a fee decision. A first
  award's value is ignored on both sides.
- The operator's `Report` tab and per-rep tabs ignore it; the column is the only price of the
  fee, and it is the record the operator can audit against the cash they were handed.

### What the rep sees

The repeat badge is unchanged; the list's repeat line gains a small paid/unpaid indicator beside
the badge (a "Collect $1" action while unpaid, a quiet "Paid" mark once collected). Nothing is
added to the share text: it is the player's fee, not a patch fact.

## Approaches considered

1. **A `repeatFeePaid` mark on the line, with Awarded gated on it (chosen).** The repeat rule is
   already computed and the statuses already exist; the fee is one more fact about the line, and
   the gate is the same check in the form and the list.
2. **Record a repeat only when paid (what you first chose).** Simpler data — no unpaid repeats
   exist — but it hides the fact that the patch is owed, loses the rep's prompt to collect, and
   makes "the player chose not to pay" indistinguishable from "the rep forgot to enter it."
   Superseded by the correction.
3. **A price column and a cash total in the sheet.** Richer reporting, but money in the league's
   report is not what the operator asked for, and a total invites arithmetic the app would have to
   get right for every re-upload, restore and void.

## Constraints

- The repository's rules: `FEATURES.md`'s `last updated` moves and its repeat section gains the
  fee; `Version` only moves with a real version bump, and `PROGRESS.md`/`NOTES.md` gain an entry.
- Android: a `MIGRATION_16_17` with a `MigrationTestHelper` test (never
  `fallbackToDestructiveMigration`), and JVM unit tests for the form/list gate and the checkbox's
  visibility.
- iOS: `swiftc -parse` locally; the real test run needs `ios-ci` on push.
- The tablet drive runs against a scratch deployment only, never the real league sheet.
- Old phones and old deployments keep working: `schema` stays `1`, and a body without `feePaid`
  is written as today.

## What is left to the builder

- The exact layout of the checkbox and the paid indicator on each phone, and whether "the line is a
  repeat" is computed in one shared helper used by the form, the list and the new action.
- Where the "Collect $1" list action lives (beside Mark Fulfilled, or in a dialog that also asks
  the status) and whether marking paid and marking fulfilled can happen in one tap.
- Whether a repeat line restored unpaid (an old report) should be shown as unpaid or treated as
  paid — the spec chose paid; the builder should say if that proves wrong in practice.
- Whether the plan's task order puts the sheet column before the phones, and whether the fee change
  and the synced-changes change share one Room 17 migration.
- The plan's task order and commit boundaries.
