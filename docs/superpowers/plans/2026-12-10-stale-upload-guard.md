# Stale-Upload Guard Implementation Plan

> **Status: on hold (2026-12-10).** Reviewed and corrected, ready to run, but deliberately not
> started: the owner wants to see how the app behaves with several testers first. Run this when
> that review ends, sheet tasks first.

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Stop one device from silently overwriting another device's rows for the same session, with a refusal and a choice instead of a merge.

**Architecture:** Each upload says which install sent it (`deviceId`) and what to call that install (`deviceName`), as two optional root keys. The sheet stores both on the session's `Sessions` row — appended after `appVersion`, so the pull's existing column indices keep working — and refuses a replace when a *different* device was the last writer, unless the phone re-sends with `force: true`. The refused phone offers **Send this device's copy**, **Use the league copy**, or **Cancel**.

**Tech Stack:** Google Apps Script (`web/apps-script/Code.gs`, tested by `node Code.test.js`), Kotlin + Room (Android), Swift + SwiftData (iOS).

**Spec:** `docs/superpowers/specs/2026-12-10-stale-upload-guard-design.md`
**Fallback, not scheduled:** `docs/superpowers/specs/2026-12-10-two-device-sync-design.md` and `docs/superpowers/plans/2026-12-10-two-device-sync-per-line-merge.md`.

## Global Constraints

- `SyncPayload.SCHEMA` stays `1` and `Code.gs`'s `SUPPORTED_SCHEMA` stays `1`. The new keys are optional, so an old phone and an old sheet both keep working.
- No Room migration and no SwiftData schema change: the install id lives in settings, nothing per-session is stored.
- `HEADERS.sessions` grows from 10 to 12 columns, `deviceId` then `deviceName`, **appended last**. `handlePull_` reads indices 0–7 and `replaceUpload_` depends on columns 0 and 1, so nothing may move.
- An existing `Sessions` tab must get the two **columns inserted**, not just two header cells: `replaceUpload_` rewrites the tab with `HEADERS.sessions.length` columns, so a 10-column tab throws a column-count error on `setValues`.
- Only a same-session replace is guarded. `Lines`, `Voids`, the Report and the rep tabs are untouched.
- A force retry leaves exactly one `Sessions` row (the endpoint replaces by `(syncId, reporterId)`; keep it so).
- Shared version stays 0.1.18 until a release turn; never bump it on its own.
- Commit each task with the Codebuff footer. The sheet lands before either phone is updated.
- Docs move in the task that changes the behaviour: `web/apps-script/README.md`, `docs/league-operator-setup.md`, `FEATURES.md`, `PROGRESS.md`, `NOTES.md`.

## Review Focus

1. A second device uploads a session the first device already sent → refused, and the first device's rows are untouched.
2. The same device re-sends its own session → accepted, never refused.
3. An older phone sends no `deviceId` → accepted, so the guard cannot lock out a phone that was never updated.
4. A session row written before this work (blank `deviceId`) → either device accepted.
5. **Use the league copy** → deletes only that session's lines and events, never another session's.

Each has a test named in the task that owns the code.

---

## Phase 1 — The sheet (lands first)

### Task 1: A session records which device sent it

**Files:**
- Modify: `web/apps-script/Code.gs` (`HEADERS.sessions`, new `ensureSessionDeviceColumns_`, `sessionRow` in `storeUpload_`, `handlePull_`'s session objects)
- Modify: `web/apps-script/README.md` (the `Sessions` column table, the payload's root keys, the pull's session keys)
- Test: `web/apps-script/Code.test.js`

**Interfaces:**
- Produces: `HEADERS.sessions = […, 'appVersion', 'deviceId', 'deviceName']`; `ensureSessionDeviceColumns_()` inserting both columns by name, called at the top of `storeUpload_` only (a pull never writes); pull sessions gaining `deviceId` and `deviceName` (`''` when the tab predates them, because the pull finds them by header index and tolerates absence).

- [ ] **Step 1: Write the failing tests** (in `Code.test.js`, after the upload tests):
  - `test('an upload records its install on the session row')` — `post(env, fixture(env, { token: env.token, deviceId: 'a-1', deviceName: 'Android tablet' }))` (note the helpers: `fixture(env, overrides)` copies the script's own fixture, and `fixture`'s base token is a placeholder, so the token must be overridden), then assert `rowsOf(env, 'Sessions')[1][10] === 'a-1'`, `[11] === 'Android tablet'`, and one session row.
  - `test('an older Sessions tab gains the two columns, and the row still writes')` — build a `freshEnv`, strip `deviceId`/`deviceName` from `Sessions` (write a 10-cell header row and drop the last two cells of each row), upload, assert no throw, both headers back, and the earlier columns unchanged.
  - `test('a pull with no device keys reports blank strings')` — pull from that same env and assert `sessions[0].deviceId === ''`.
  - `test('a phone that sends no deviceId stores blanks')` — `fixture(env, { token: env.token })`, assert both cells are `''`.
- [ ] **Step 2: Run and watch them fail** — `cd web/apps-script && node Code.test.js`.
- [ ] **Step 3: Implement** — append the two headers; add `ensureSessionDeviceColumns_` modelled on `ensureLinesFeePaid_` (find the header by name; when it is missing, `insertColumnAfter` twice at the end and set both header cells bold); `sessionRow` ends with `controlFree_(p.deviceId).slice(0, 64)` and `controlFree_(p.deviceName).slice(0, 40)` (both `''` when absent); `handlePull_` finds each column by header index once and pushes `''` when the column is absent.
- [ ] **Step 4: Run the suite** — `node Code.test.js`, `node verify-clients.js`. Expected: all pass; `verify-clients.js`'s `platform` check (column 8) still passes.
- [ ] **Step 5: Document and commit** — README: the two columns, the two optional root keys, why they are appended last.

```bash
git add web/apps-script/Code.gs web/apps-script/Code.test.js web/apps-script/README.md
git commit -m "feat: record which device sent a session"
```

### Task 2: Refuse a replace from the other device

**Files:**
- Modify: `web/apps-script/Code.gs` (new `storedSession_(syncId, reporterId)`, `staleDetail_`; the guard in `storeUpload_`; `force` handling)
- Modify: `docs/league-operator-setup.md` (Step 13)
- Modify: `PROGRESS.md`, `NOTES.md`
- Test: `web/apps-script/Code.test.js`

**Interfaces:**
- Consumes: Task 1's columns.
- Produces: `storedSession_(syncId, reporterId)` → `{deviceId, deviceName, uploadedAt}` or `null`, read by header name (missing column → `''`); refusal body `{ok:false, error:'stale_session', detail:'Last sent from <deviceName> on <ISO>'}`.

- [ ] **Step 1: Write the failing tests** — five, using two payloads for one `syncId`:
  - `test('a different device is refused and the first device keeps its rows')` — upload `deviceId: 'a-1'` with 2 lines, then `'b-2'` with 3 lines and different patch names; expect `ok === false`, `error === 'stale_session'`, and `rowsOf(env, 'Lines')` still holds the first device's 2 lines.
  - `test('the same device re-sending is accepted')` — same id twice, second accepted, 1 session row.
  - `test('a phone with no deviceId is accepted and does not clear the stored one')` — after `'a-1'`, post `fixture(env, { token: env.token })`; accepted, and column 10 still `'a-1'`.
  - `test('a session row with no deviceId accepts either device')` — upload `fixture(env, { token: env.token })`, then `'b-2'`; both accepted and column 10 becomes `'b-2'`.
  - `test('a forced upload replaces and leaves one session row')` — after the refusal, post the same body with `force: true`; accepted, one session row, column 10 now `'b-2'`.
  - Plus `test('the refusal names the other device and when it sent')` — `detail` contains `'Android tablet'` and the stored `uploadedAt`.
- [ ] **Step 2: Run and watch them fail.**
- [ ] **Step 3: Implement the guard** — in `storeUpload_`, immediately after the `session.exportedAt` check and **before** the `reporter` block (so a refusal writes nothing, not even the Devices relabel):
  - `var incomingId = controlFree_(p.deviceId).trim();`
  - `var stored = storedSession_(syncId, device.reporterId);`
  - accept when: `!stored`, or `incomingId === ''`, or `stored.deviceId === '' || stored.deviceId === incomingId`, or `truthy_(p.force)`;
  - otherwise `return json_({ ok: false, error: 'stale_session', detail: staleDetail_(stored) });`
  - and when storing, keep the existing `deviceId`/`deviceName` if the incoming ones are blank.
- [ ] **Step 4: Run the suite** — `node Code.test.js`, `node verify-clients.js`.
- [ ] **Step 5: Document and commit** — operator guide: a refusal means the other device sent this session later; the rep sends one copy and pulls the other. `NOTES.md`: why the sheet decides, and that the guard also fires for the device that wrote a pre-existing row once the other one has stamped it (one tap settles it).

```bash
git add web/apps-script/Code.gs web/apps-script/Code.test.js docs/league-operator-setup.md PROGRESS.md NOTES.md
git commit -m "feat: refuse a session replace from another device"
```

**Gate:** the operator pastes `Code.gs` and clicks **Patch Tracker → Refresh reports** before Phase 2.

---

## Phase 2 — Android

### Task 3: Android names itself, and offers the choice

**Files:**
- Modify: `app/src/main/java/com/prolocity/patchtracker/AppSettings.kt` (`deviceId`, `deviceName`)
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/SyncPayload.kt` (`build` keys, `withForce`)
- Modify: `app/src/main/java/com/prolocity/patchtracker/ui/sessions/SessionDetailScreen.kt` (both `SyncResult.Rejected` branches, ~314 and ~349)
- Test: `app/src/test/java/com/prolocity/patchtracker/data/SyncPayloadTest.kt`

**Interfaces:**
- Consumes: `stale_session` and `detail` from Task 2.
- Produces: `AppSettings.deviceId: String` (minted once with `UUID.randomUUID()` and saved) and `AppSettings.deviceName: String` (`"$manufacturer $model"`, with the manufacturer dropped when the model already starts with it); `SyncPayload.build(..., deviceId: String = "", deviceName: String = "", force: Boolean = false)` writing `deviceId`/`deviceName` at the root only when non-blank and `force` only when true; `SyncPayload.withForce(json: String): String` returning the same body with `"force": true`.

- [ ] **Step 1: Write the failing tests** — `deviceId` and `deviceName` appear at the root when passed and are absent when blank; `force` absent by default and `true` when asked; `withForce` keeps every other key and adds `force` once.
- [ ] **Step 2: Run** `./gradlew.bat :app:testDebugUnitTest --tests '*SyncPayloadTest*'` and watch them fail.
- [ ] **Step 3: Implement** the settings pair and the two payload additions, then pass `deviceId = settings.deviceId, deviceName = settings.deviceName` at **both** build sites in `SessionDetailScreen` (the live body at ~131 and the one at ~276). Nothing else in the body changes.
- [ ] **Step 4: Add the refusal dialog** — in `SessionDetailScreen`, where the two branches currently set `syncMessage` on `SyncResult.Rejected`: when `result.error == "stale_session"`, keep `syncMessage = null`, store `result.detail` in a new `var staleSession by remember { mutableStateOf<String?>(null) }`, and show a `ConfirmDialog`-shaped dialog with:
  - title `"This session was sent from another device"`;
  - body `"$detail This device has N patch lines in this session; M of them have a photo."` (singular forms; N/M from Step 5);
  - **Send this device's copy** — re-post the same body with `"force": true`, then run the existing `Uploaded`/`Rejected` handling. Lift the upload into a local `suspend fun send(force: Boolean)` that both the button (`send(false)`) and the dialog (`send(true)`) call: where the body is built (`SyncPayload.build` at ~131 and ~276) pass `force` through; where a stored body is sent (`PendingSync.load`) run `SyncPayload.withForce` on it. `SessionSyncState.markUploaded` and `markLinesSynced` stay on the success path only;
  - **Use the league copy** — Task 4;
  - **Cancel** — dismiss, leave local data alone.
  Any other `error` keeps `"The league report rejected this upload ($error)."`
- [ ] **Step 5: Add the two counts** — `PatchAwardDao`: `@Query("SELECT COUNT(*) FROM patch_award_lines l INNER JOIN patch_award_events e ON e.id = l.eventId WHERE e.sessionId = :sessionId") suspend fun countSessionLines(sessionId: Long): Int`, and the same with `AND e.photoPath IS NOT NULL AND e.photoPath != ''` as `countSessionLinesWithPhoto`. Read both in `Dispatchers.IO` when the dialog opens.
- [ ] **Step 6: Run** `./gradlew.bat :app:testDebugUnitTest :app:assembleDebug`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 7: Commit**

```bash
git add app/src
git commit -m "feat: let the phone settle a session sent from another device"
```

### Task 4: Android can take the league copy of one session

**Files:**
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/PatchAwardDao.kt` (two deletes)
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/PatchRepository.kt` (`replaceSession`, plus the insert loop lifted out of `restoreSessions`)
- Modify: `app/src/main/java/com/prolocity/patchtracker/ui/sessions/SessionDetailScreen.kt` (the second button)
- Test: `app/src/test/java/com/prolocity/patchtracker/data/SyncPayloadTest.kt` (a `RestorePlan.of` case — the pick is pure)

**Interfaces:**
- Consumes: `RestorePlan.of(json, existingSyncIds).sessions` and `PatchRepository.restoreSessions`.
- Produces: `PatchRepository.replaceSession(restored: RestoredSession)` — finds the local `Session` by `syncId`, deletes that session's lines then its events, re-inserts the awards through the same `private suspend fun insertAwards(sessionId: Long, awards: List<RestoredAward>)` that `restoreSessions` now calls, keeps the session's own name and created date, and leaves every other session alone. DAO: `@Query("DELETE FROM patch_award_lines WHERE eventId IN (SELECT id FROM patch_award_events WHERE sessionId = :sessionId)") suspend fun clearLinesInSession(sessionId: Long)` and `@Query("DELETE FROM patch_award_events WHERE sessionId = :sessionId") suspend fun clearEventsInSession(sessionId: Long)`, called in that order.

- [ ] **Step 1: Write the failing test** — `RestorePlan.of` over a two-session pull keeps both, and picking the one with the asked `syncId` yields only its awards (Review Focus 5's pure half).
- [ ] **Step 2: Run and watch it fail** (the test picks with `sessions.firstOrNull { it.syncId == asked }`).
- [ ] **Step 3: Implement the DAO deletes, `insertAwards`, and `replaceSession`.**
- [ ] **Step 4: Wire the dialog's second button** — pull, `RestorePlan.of(json, emptySet())`, take the asked session; missing → `"The league copy has no rows for this session; nothing was replaced."`; else `replaceSession`, then `"Took the league copy of “{name}”: 12 patch lines."` (singular form included).
- [ ] **Step 5: Run** `./gradlew.bat :app:testDebugUnitTest :app:assembleDebug`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 6: Commit**

```bash
git add app/src
git commit -m "feat: replace one Android session from the league copy"
```

### Task 5: The Android half of the docs

**Files:** `FEATURES.md` (and its "last updated" line), `docs/league-operator-setup.md`, `PROGRESS.md`

- [ ] **Step 1:** FEATURES: what a rep sees when the other device sent the session, and that a line taken from the league copy has no photo.
- [ ] **Step 2:** Operator guide: the two-device example in plain steps.
- [ ] **Step 3:** `PROGRESS.md` entry; commit.

```bash
git add FEATURES.md docs/league-operator-setup.md PROGRESS.md
git commit -m "docs: describe the stale-upload choice for Android"
```

---

## Phase 3 — iPhone and iPad

### Task 6: iOS sends its id and settles the same way

**Files:**
- Modify: `ios/PatchTracker/Data/SyncSettings.swift` (`deviceId`, `deviceName`)
- Modify: `ios/PatchTracker/Data/SyncPayload.swift` (`SyncPayloadBody` gains `deviceId`/`deviceName`/`force`, `makeBody(…)` gains the matching parameters, `build(for:syncId:)` passes them from `SyncSettings`, and a new `withForce(_ json: String) -> String?`)
- Modify: `ios/PatchTracker/UI/Sessions/SessionDetailView.swift` (both `case .rejected(let error, _)`, ~383 and ~436)
- Modify: `ios/PatchTracker/Data/SessionRestore.swift` (`replace(_:context:)`)
- Test: `ios/PatchTrackerTests/SyncTests.swift`

**Interfaces:**
- Produces: `SyncSettings.deviceId` (stored in `UserDefaults` under its own key, minted once with `UUID().uuidString`) and `SyncSettings.deviceName` (`UIDevice.current.name`, `"iPhone"` when blank); the same payload keys as Task 3, written by `SyncPayload.encode` because they live on `SyncPayloadBody`; `SessionRestore.replace(_ session: RestoredSession, context: ModelContext)` — the same contract as Task 4's `replaceSession`.
- Works with the existing builder: tests write `SyncPayload.makeBody(syncId:…)` and read `SyncPayload.encode(body)` (see `SyncTests.swift`), so a key is asserted there, not on a raw dictionary.

- [ ] **Step 1: Write the failing tests** in `SyncTests.swift` — the id is stable and non-blank; `deviceId`/`deviceName` are absent from the encoded body at their defaults and present when set; `force` is absent by default and `true` when asked; `withForce` keeps the other keys (`schema`, `token` excluded as today); `replace` leaves another session's lines alone (build two sessions in one container, replace one, assert the other's lines).
- [ ] **Step 2: Run `ios-ci` and watch them fail.**
- [ ] **Step 3: Implement the settings, the payload keys and the dialog**, with the same title, body and three buttons as Android, and the same lift of the post into `send(force:)` so the dialog can retry with `force: true`.
- [ ] **Step 4: Implement `replace`** — delete that session's lines and events, insert the plan's awards through the same code `apply` uses (lift it into a private `insertAwards`), keep the session row and its name.
- [ ] **Step 5: Run `ios-ci`.** Expected: green.
- [ ] **Step 6: Commit**

```bash
git add ios
git commit -m "feat: settle a session sent from another device on iOS"
```

---

## Phase 4 — Whole-feature check

### Task 7: Prove it with both clients, and close the docs

**Files:** `web/apps-script/verify-clients.js`, `FEATURES.md`, `docs/league-operator-setup.md`, `PROGRESS.md`, `NOTES.md`

- [ ] **Step 1:** `verify-clients.js` gains a `check(...)`: the checked-in Android payload uploads, the iOS payload for the **same** `syncId` with a different `deviceId` is refused with `stale_session`, the Android rows survive, and the forced retry succeeds with one `Sessions` row. (Its existing checks that read `Sessions` by column 8 keep passing.)
- [ ] **Step 2:** Run `node Code.test.js`, `node verify-clients.js`, `./gradlew.bat :app:testDebugUnitTest :app:assembleDebug`, and `ios-ci` on a push. Expected: all green.
- [ ] **Step 3:** FEATURES and the operator guide say what happens when the two devices disagree, for both phones. `NOTES.md` records that the per-line design is the fallback and when to reach for it (a rep editing one session on both devices before a sync).
- [ ] **Step 4: Commit**

```bash
git add web/apps-script/verify-clients.js FEATURES.md docs/league-operator-setup.md PROGRESS.md NOTES.md
git commit -m "docs: stale-upload guard, end to end"
```
