# Two-Device Sync Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Let one rep's phone and tablet end up holding the same sessions and lines, without either device losing a line the other entered.

**Architecture:** Every patch line gets a `lineId` (minted on the phone) and an `editedAt` stamp. The sheet stops replacing a whole session on upload and instead upserts line by line, allocating each line's `lineIndex` itself so `rowKey` (and every `Voids` row quoting it) stays stable. A **Sync now** button pulls the rep's rows, merges them by `lineId` (later `editedAt` wins; unmentioned rows are kept), and uploads the union. Deletions travel as tombstones.

**Tech Stack:** Google Apps Script (`web/apps-script/Code.gs`, tested by `node Code.test.js`), Kotlin + Room (Android), Swift + SwiftData (iOS).

**Spec:** `docs/superpowers/specs/2026-12-10-two-device-sync-design.md`

## Global Constraints

- Phones send `schema: 2`. The sheet must accept `1` (today's replace path) and `2` (merge), and refuse anything else with the existing `schema_unsupported`.
- New `Lines` columns are added **by header name**, never at the end (`ensureLinesFeePaid_` is the pattern): `lineId`, then `editedAt`.
- `rowKey` keeps its exact form `reporterId|syncId|lineIndex`; only the sheet ever assigns `lineIndex` (`max + 1` per session).
- An upload never deletes a row it was not told to delete. Only tombstones remove rows.
- Counts only, never money, on the rep tabs; the Report is unchanged by this work.
- Shared version stays 0.1.18 until a release turn; never bump it on its own.
- Commit each task with the Codebuff footer. Docs (`web/apps-script/README.md`, `docs/league-operator-setup.md`, `FEATURES.md`, `PROGRESS.md`, `NOTES.md`) move in the task that changes the behaviour.
- The sheet must be deployed (paste + **Refresh reports**) before either phone is updated. Phone tasks run after that gate.

## Review Focus

1. Two devices upload the same session at the same moment → both devices' lines are on the sheet afterwards.
2. A device pulls, then uploads lines the sheet has never seen → those lines are kept, not dropped by the merge.
3. A line the owner voided in `Voids` → comes back in the pull, is removed on the phone, and is not re-sent.
4. A line deleted on one device → stays gone after the other device syncs, and after a re-upload.
5. An older phone sending `schema: 1` after a newer phone → no crash, no lost rows, today's behaviour for that session.

Each has its test named in the task that owns the code.

---

## Phase 1 — The sheet (lands first)

### Task 1: `Lines` learns who each line is

**Files:**
- Modify: `web/apps-script/Code.gs` (`HEADERS.lines`, new `ensureLinesLineIds_`, called from `storeUpload_` beside `ensureLinesFeePaid_`; `handlePull_` reads the new columns by name)
- Modify: `web/apps-script/README.md` (the `Lines` column table)
- Test: `web/apps-script/Code.test.js`

**Interfaces:**
- Produces: `HEADERS.lines` with `lineId` after `rowKey` and `editedAt` after `lineId`; `ensureLinesLineIds_()` inserting both when a tab predates them; pull lines gain `id`, `editedAt` (absent when the tab predates the columns, like `feePaid`).

- [ ] **Step 1: Write the failing test** — `test('an old Lines tab gains lineId and editedAt by name')`: strip the two headers from a fresh sheet (a `stripLineHeader` helper beside the existing strip helper), upload, then assert the headers are back in the right positions, the row count is unchanged, and the pull returns `id`/`editedAt` keys for every line.

- [ ] **Step 2: Run it and watch it fail** — `cd web/apps-script && node Code.test.js`. Expected: FAIL, `Lines has 15 columns` assertion and missing keys.

- [ ] **Step 3: Implement** — add the two headers and `ensureLinesLineIds_`, mirroring `ensureLinesFeePaid_` (find index by name, insert the header cell and shift the rest, bold it). An upload writes `''` for both; a `schema: 2` upload (Task 2) fills them.

- [ ] **Step 4: Fix the width assertion and the README table** — `Code.test.js`'s `Lines has feePaid and a rowKey column` now expects 15; the README's `Lines` row lists `lineId` and `editedAt`.

- [ ] **Step 5: Run the suite** — `node Code.test.js` and `node verify-clients.js`. Expected: all pass.

- [ ] **Step 6: Commit**

```bash
git add web/apps-script/Code.gs web/apps-script/Code.test.js web/apps-script/README.md
git commit -m "feat: give every Lines row a lineId and an edit stamp"
```

### Task 2: An upload merges lines instead of replacing the session

**Files:**
- Modify: `web/apps-script/Code.gs` (`storeUpload_`: read `p.schema`, per-line `id`/`editedAt`; new `mergeUpload_`; `replaceUpload_` keeps serving `schema: 1`; `refreshReport()` call unchanged)
- Test: `web/apps-script/Code.test.js`

**Interfaces:**
- Consumes: `HEADERS.lines` and the columns from Task 1.
- Produces: `mergeUpload_(sheetName, headers, syncId, reporterId, newRows)` — appends unseen `lineId`s, overwrites a stored row only when the incoming `editedAt` is later (ties: higher `lineId` wins), keeps every stored row of the pair the upload does not mention, and assigns `lineIndex = max(index of this session) + 1` to each appended line. `Sessions.lineCount` is recomputed from the stored rows.

- [ ] **Step 1: Write the failing tests** (four, one per rule):
  - `test('two uploads of one session from two devices keep both sets of lines')` — upload lines A, then lines B for the same `syncId`; expect A's rows still stored and B's appended.
  - `test('an older editedAt never overwrites a newer row')` — upload a line, re-upload it with a stamp one minute older and a changed `awardedAtTime`; expect the stored row unchanged.
  - `test('an equal editedAt breaks on the higher lineId')` — same stamp, two `lineId`s, both orders of upload; expect the same winner.
  - `test('a new line takes the next lineIndex, and lineCount counts the session')` — indices are `0,1` then `2`; `Sessions.lineCount` is 3.

- [ ] **Step 2: Run them and watch them fail** — `node Code.test.js`. Expected: FAIL with the second upload replacing the first's rows.

- [ ] **Step 3: Implement `mergeUpload_` and route `schema: 2` to it** — `p.schema === 2` uses the merge; `1` keeps `replaceUpload_`; anything else keeps the `schema_unsupported` refusal.

- [ ] **Step 4: Run the suite** — `node Code.test.js`, `node verify-clients.js`. Expected: all pass (the existing single-device tests still pass through the merge path).

- [ ] **Step 5: Commit**

```bash
git add web/apps-script/Code.gs web/apps-script/Code.test.js
git commit -m "feat: merge an upload by line instead of replacing the session"
```

### Task 3: Deletions, voids and a fuller pull

**Files:**
- Modify: `web/apps-script/Code.gs` (`SHEETS.deletions`, `HEADERS.deletions`, `ensureDeletionsTab_`, tombstone handling in the `schema: 2` path, `handlePull_` returning `index`, `deleted`, `voided`; `refreshReport` pruning tombstones older than the oldest live session)
- Modify: `web/apps-script/README.md` (a `Deletions` tab row and the pull response's new keys)
- Test: `web/apps-script/Code.test.js`

**Interfaces:**
- Produces: `Deletions` columns `reporterId | syncId | lineId | deletedAt`; a tombstone with an empty `lineId` deletes the whole session. Pull adds, per line, `index` and `rowKey`; plus `deleted: [{lineId, session, at}]` and `voided: [{lineId, rowKey}]`.

- [ ] **Step 1: Write the failing tests:**
  - `test('a line tombstone removes exactly one row, and the pull reports it')`
  - `test('a session tombstone removes the session and its rows')`
  - `test('a voided line comes back in the pull as voided')` — void a rowKey, pull, expect its `lineId` in `voided`.
  - `test('a refresh prunes tombstones for sessions the sheet no longer holds')`

- [ ] **Step 2: Run them and watch them fail** — `node Code.test.js`.

- [ ] **Step 3: Implement** — handle `p.deletions` before the line loop (dedupe by `reporterId|lineId`); delete matching rows; `ensureDeletionsTab_` runs on every `schema: 2` upload. `handlePull_` reads `lineId`/`editedAt` by header name and includes the new keys only when the columns exist.

- [ ] **Step 4: Run the suite** — `node Code.test.js`, `node verify-clients.js`.

- [ ] **Step 5: Document and commit** — README: the `Deletions` tab and why it is a tab (an upload would clear a column), and the pull response's new keys.

```bash
git add web/apps-script/Code.gs web/apps-script/Code.test.js web/apps-script/README.md
git commit -m "feat: carry line and session deletions through the sheet"
```

### Task 4: The deployment gate and the operator's side

**Files:**
- Modify: `web/apps-script/Code.gs` (`SUPPORTED_SCHEMA` handling: accept `1` and `2`)
- Modify: `docs/league-operator-setup.md` (Step 13: what two devices now do, and the paste-before-you-update order)
- Modify: `PROGRESS.md`, `NOTES.md` (the decision and the order)
- Test: `web/apps-script/Code.test.js`

**Interfaces:**
- Produces: an upload with `schema: 2` against a script that predates this work fails with `schema_unsupported` — the property the phones rely on to refuse to run against an old sheet.

- [ ] **Step 1: Write the failing test** — `test('schema 2 is accepted and schema 3 is refused')`, and `test('a schema 1 upload still replaces, so an old phone is unchanged')`.

- [ ] **Step 2: Run and watch it fail.**

- [ ] **Step 3: Implement the two-schema dispatch** — one constant per accepted schema, and the refusal message naming both.

- [ ] **Step 4: Run the suite** — `node Code.test.js` (expect 100+ cases), `node verify-clients.js` 25/25.

- [ ] **Step 5: Write the operator paragraph and commit** — Step 13 gains: two devices, one token; **Sync now** lives with the restore button; **paste and refresh the sheet's script before updating either phone**, or the phones will refuse to sync.

```bash
git add web/apps-script/Code.gs web/apps-script/Code.test.js docs/league-operator-setup.md PROGRESS.md NOTES.md
git commit -m "feat: accept schema 2 alongside schema 1 on the sheet"
```

**Gate:** the operator pastes `Code.gs`, clicks **Patch Tracker → Refresh reports**, and confirms the Report still builds. Phase 2 starts only after that.

---

## Phase 2 — Android

### Task 5: Android stores the identity it will send

**Files:**
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/PatchAwardLine.kt` (`lineId: String = ""`, `editedAt: Long = 0L`)
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/AppDatabase.kt` (version 18), `Migrations.kt` (`MIGRATION_17_18`)
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/PatchAwardDao.kt` (both join selects carry the two columns; `PatchAwardLineDetails` gains them)
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/SyncPayload.kt` (`schema: 2`; per patch `id`, `editedAt`; `deletions` array)
- Test: `app/src/androidTest/java/com/prolocity/patchtracker/data/Migration17To18Test.kt`, `app/src/test/java/com/prolocity/patchtracker/data/SyncPayloadTest.kt`

**Interfaces:**
- Produces: `PatchAwardLine.lineId`/`editedAt`; `SyncPayload.build(...)` emitting `schema: 2` with ids and an **empty** `deletions` array (Task 6 fills it from the local tombstone table), and a blank `lineId` stamped with `UUID.randomUUID().toString()` at build time.

- [ ] **Step 1: Write the failing migration test** — v17 rows keep their awards, the new columns read `''`/`0`, and the schema matches `AppDatabase.buildForTest`.
- [ ] **Step 2: Run** `./gradlew.bat :app:connectedAndroidTest --tests '*Migration17To18Test*'` and watch it fail.
- [ ] **Step 3: Add the columns and the migration.** No backfill: a blank `lineId` is filled when the line is prepared for the payload, so no award is rewritten by the upgrade.
- [ ] **Step 4: Unit-test the payload** — `SyncPayloadTest` gains: `schema` is 2; each patch carries a non-blank `id` and an `editedAt`; a blank `lineId` is stamped once and the same value appears on a rebuild; `deletions` is `[]` for a session with none.
- [ ] **Step 5: Run** `./gradlew.bat :app:testDebugUnitTest`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 6: Commit**

```bash
git add app/src
git commit -m "feat: give Android lines an id and an edit stamp for sync"
```

### Task 6: Android Sync now — pull, merge, upload

**Files:**
- Create: `app/src/main/java/com/prolocity/patchtracker/data/SyncMerge.kt` (pure)
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/RestorePlan.kt` (parse `id`, `editedAt`, `deleted`, `voided` into the restored line/plan types; `index` and `rowKey` are read for the void lookup and not stored — the sheet owns `lineIndex`)
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/PatchRepository.kt` (`suspend fun mergeSessions(plan: SyncMergeResult)`)
- Modify: `app/src/main/java/com/prolocity/patchtracker/ui/components/SettingsDialog.kt` (**Sync now** beside Restore)
- Test: `app/src/test/java/com/prolocity/patchtracker/data/SyncMergeTest.kt`

**Interfaces:**
- Consumes: `RestorePlan.of(json, existingSyncIds)`, `SyncClient.pull`, `SyncPayload.build`.
- Produces: `data class SyncedLine(lineId, patchName, awardedAtTime, fulfilledDate, optedForRaffle, repeatFeePaid, editedAt)`, `data class SyncedSession(syncId, name, createdDate, lines: List<SyncedLine>)`, `SyncMerge.merge(local: List<SyncedSession>, remote: List<SyncedSession>, deleted: List<Deletion>, voided: Set<String>): SyncMergeResult` — and `SyncMergeResult(sessions, deleted, appliedRemote: Int)`.

- [ ] **Step 1: Write the failing merge tests**, one per rule:
  - `remote line not local is added`
  - `a later editedAt wins, an earlier one is ignored`
  - `an equal stamp breaks on the higher lineId`
  - `a local line the sheet lacks is kept` (Review Focus 2)
  - `a tombstone removes the line on both sides` (Review Focus 4)
  - `a voided line is dropped and tombstoned` (Review Focus 3)
  - `two remote sessions with different syncIds are not merged with each other`
- [ ] **Step 2: Run** `./gradlew.bat :app:testDebugUnitTest --tests '*SyncMergeTest*'` and watch them fail.
- [ ] **Step 3: Implement `SyncMerge.merge`** — index both sides by `lineId`, apply the rules above, and return the union plus the tombstones the device must keep. Pure Kotlin, no Room.
- [ ] **Step 4: Run the merge tests.** Expected: PASS.
- [ ] **Step 5: Wire `mergeSessions`** — insert missing lines (resolving players by number and patch types by name, as `restoreSessions` does), update differing ones, write the tombstones to a local `deletedLines` set (a small Room table, `deleted_line_ids`), clear `syncedAt` on merged lines so the next upload sends them.
- [ ] **Step 6: Add the button** — **Sync now** in `SettingsDialog`'s League Reporting section: pull → merge → upload every session with unsynced lines → "Pulled 2 sessions · sent 12 lines". A `schema_unsupported` answer says "The league report needs its script updated before this phone can sync."
- [ ] **Step 7: Full Android check** — `./gradlew.bat :app:testDebugUnitTest :app:assembleDebug`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 8: Commit**

```bash
git add app/src
git commit -m "feat: sync both Android devices through the league sheet"
```

### Task 7: The Android half of the docs

**Files:** `FEATURES.md`, `docs/league-operator-setup.md`, `PROGRESS.md`

- [ ] **Step 1:** FEATURES: a rep can bring either device; **Sync now** merges both; what the phone does with a line deleted on the other (and that a photo stays on the device that took it).
- [ ] **Step 2:** Operator guide: the sheet must be updated first; what to do when a phone says the report is too old.
- [ ] **Step 3:** `PROGRESS.md` entry; commit.

```bash
git add FEATURES.md docs/league-operator-setup.md PROGRESS.md
git commit -m "docs: describe two-device sync for the Android phone"
```

---

## Phase 3 — iPhone and iPad

### Task 8: iOS stores and sends the identity

**Files:**
- Modify: `ios/PatchTracker/Data/Models/PatchAwardLine.swift` (`lineId: String = ""`, `editedAt: Date = .distantPast`)
- Modify: `ios/PatchTracker/Data/SyncPayload.swift` (`schema: 2`; `SyncPatch.id`/`editedAt`; `SyncPayload.deletions(for:)`)
- Test: `ios/PatchTrackerTests/SyncTests.swift`

**Interfaces:**
- Produces: the same payload shape as Task 5, so both phones are interchangeable.

- [ ] **Step 1: Write the failing payload tests** — schema 2, a non-blank id per patch, the same id on a rebuild, `deletions` empty when nothing was deleted.
- [ ] **Step 2:** `swiftc -parse` the two files; run the suite through `ios-ci` on a branch push.
- [ ] **Step 3: Implement the fields and the payload.** SwiftData adds both attributes to existing rows with their defaults; a blank `lineId` is stamped when the payload is built.
- [ ] **Step 4: Run `ios-ci`.** Expected: unit tests pass.
- [ ] **Step 5: Commit**

### Task 9: iOS Sync now — pull, merge, upload

**Files:**
- Create: `ios/PatchTracker/Data/SyncMerge.swift` (pure)
- Modify: `ios/PatchTracker/Data/RestorePlan.swift` (parse `id`, `editedAt`, `deleted`, `voided`; `index`/`rowKey` only for the void lookup)
- Modify: `ios/PatchTracker/Data/SessionRestore.swift` (apply a merge, not just adds)
- Modify: the Sessions tab's gear sheet (League Reporting) — **Sync now** beside Restore
- Test: `ios/PatchTrackerTests/SyncMergeTests.swift`

**Interfaces:**
- Produces: `SyncMerge.merge(local:remote:deleted:voided:) -> SyncMergeResult`, the same rules and the same result shape as Task 6.

- [ ] **Step 1: Write the failing merge tests** — the same seven cases as Task 6, plus `a line deleted on the phone is reported as a deletion, not as a missing line`.
- [ ] **Step 2: Run `ios-ci` and watch them fail.**
- [ ] **Step 3: Implement `SyncMerge`** (pure, over value types, no `ModelContainer`).
- [ ] **Step 4: Run the merge tests.** Expected: PASS.
- [ ] **Step 5: Wire the merge and the button**, with the same wording as Android.
- [ ] **Step 6: Run `ios-ci`.** Expected: green, simulator unit and UI tests.
- [ ] **Step 7: Commit**

### Task 10: Whole-feature check and the iOS docs

**Files:** `FEATURES.md`, `docs/league-operator-setup.md`, `PROGRESS.md`, `NOTES.md`

- [ ] **Step 1: Cross-platform check** — with `verify-clients.js`, send an Android-shaped and an iOS-shaped `schema: 2` payload for one session from one token and assert the sheet holds both sets and the Report is unchanged.
- [ ] **Step 2: Two-device read of the docs** — every step that says "your phone" says what happens when the other device did the entry.
- [ ] **Step 3:** `NOTES.md` records why `lineIndex` belongs to the sheet and why `rowKey` did not change.
- [ ] **Step 4: Full checks** — `node Code.test.js`, `node verify-clients.js`, `./gradlew.bat :app:testDebugUnitTest :app:assembleDebug`, `ios-ci` on a push.
- [ ] **Step 5: Commit**

```bash
git add FEATURES.md docs/league-operator-setup.md PROGRESS.md NOTES.md
git commit -m "docs: two-device sync, end to end"
```
