# Stale-Upload Guard Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Stop one device from silently overwriting another device's rows for the same session, with a refusal and a choice instead of a merge.

**Architecture:** Each upload says which install sent it (`deviceId`) and what to call that install (`deviceName`). The sheet stores both on the session's `Sessions` row and refuses a replace when a *different* device was the last writer, unless the phone re-sends with `force: true`. The phone that was refused offers **Send this device's copy**, **Use the league copy**, or **Cancel**.

**Tech Stack:** Google Apps Script (`web/apps-script/Code.gs`, tested by `node Code.test.js`), Kotlin + Room (Android), Swift + SwiftData (iOS).

**Spec:** `docs/superpowers/specs/2026-12-10-stale-upload-guard-design.md`
**Fallback, not scheduled:** `docs/superpowers/specs/2026-12-10-two-device-sync-design.md` and `docs/superpowers/plans/2026-12-10-two-device-sync-per-line-merge.md`.

## Global Constraints

- No `schema` bump: phones keep sending the payload they send today, plus optional root keys. An old sheet ignores them; an old phone leaves them blank.
- No Room migration and no SwiftData schema change. The install id lives in settings; nothing per-session is stored.
- New `Sessions` columns are added **by header name**, never at the end (`ensureDeviceColumns_` is the pattern).
- Only a same-session replace is guarded. `Lines`, `Voids`, the Report and the rep tabs are untouched.
- A force retry must leave exactly one `Sessions` row for the session (the endpoint is idempotent today; keep it so).
- Shared version stays 0.1.18 until a release turn; never bump it on its own.
- Commit each task with the Codebuff footer. The sheet lands before either phone is updated.
- Docs move in the task that changes the behaviour: `web/apps-script/README.md`, `docs/league-operator-setup.md`, `FEATURES.md`, `PROGRESS.md`, `NOTES.md`.

## Review Focus

1. A second device uploads a session the first device already sent → it is refused, and the first device's rows are untouched.
2. The same device re-sends its own session → accepted, never refused.
3. A session row written before this work (blank `deviceId`) → either device is accepted, so nothing locks out.
4. A `force` retry → accepted and still exactly one `Sessions` row.
5. **Use the league copy** → deletes only that session's lines, never another session's, and its photo count in the message is right.

Each has a test named in the task that owns the code.

---

## Phase 1 — The sheet (lands first)

### Task 1: An upload says which device sent it

**Files:**
- Modify: `web/apps-script/Code.gs` (`HEADERS.sessions`, new `ensureSessionDeviceColumns_`, `storeUpload_` writing both on the existing session row)
- Modify: `web/apps-script/README.md` (the `Sessions` column table and the payload's root keys)
- Test: `web/apps-script/Code.test.js`

**Interfaces:**
- Produces: `HEADERS.sessions` ending `…, 'deviceId', 'deviceName'`; `storeUpload_` reading `p.deviceId` / `p.deviceName` (absent → `''`) and writing them onto the row it already updates for the session.

- [ ] **Step 1: Write the failing test** — `test('an upload records its install on the session row')`: send a payload with `deviceId: 'a-1'`, `deviceName: 'Android tablet'`; expect both on the session's `Sessions` row, and still one row.
- [ ] **Step 2: Run and watch it fail** — `cd web/apps-script && node Code.test.js`.
- [ ] **Step 3: Implement** — add the two headers; add `ensureSessionDeviceColumns_` called from `storeUpload_` beside `ensureDeviceColumns_`; write the values after the session row is written (an absent key writes `''`).
- [ ] **Step 4: Run the suite** — `node Code.test.js`, `node verify-clients.js`. Expected: all pass; the payload fixtures have no `deviceId`, so the columns stay blank.
- [ ] **Step 5: Document and commit** — README: the two `Sessions` columns and the payload's root keys (optional, so no `schema` change).

```bash
git add web/apps-script/Code.gs web/apps-script/Code.test.js web/apps-script/README.md
git commit -m "feat: record which device sent a session"
```

### Task 2: Refuse a replace from the other device

**Files:**
- Modify: `web/apps-script/Code.gs` (the guard in `storeUpload_` before `replaceUpload_`; `staleDetail_`; pull's session objects)
- Modify: `docs/league-operator-setup.md` (Step 13: what a refusal means for the operator)
- Modify: `PROGRESS.md`, `NOTES.md`
- Test: `web/apps-script/Code.test.js`

**Interfaces:**
- Consumes: the columns from Task 1.
- Produces: a refusal body `{ok:false, error:'stale_session', detail:'Last sent from <deviceName> on <ISO>'}`; `force: true` in the payload bypasses it; pull sessions gain `deviceId` and `deviceName`.

- [ ] **Step 1: Write the failing tests:**
  - `test('a different device is refused and the first device keeps its rows')` (Review Focus 1)
  - `test('the same device re-sending is accepted')` (Review Focus 2)
  - `test('a session row with no deviceId accepts either device')` (Review Focus 3)
  - `test('a forced upload replaces and leaves one session row')` (Review Focus 4)
  - `test('the refusal names the other device and when it sent')`
- [ ] **Step 2: Run and watch them fail.**
- [ ] **Step 3: Implement the guard** — four branches in the spec's rule, no new state. Put it before `replaceUpload_` so a refusal writes nothing at all.
- [ ] **Step 4: Run the suite** — `node Code.test.js`, `node verify-clients.js`.
- [ ] **Step 5: Document and commit** — operator guide: a refused upload means the other device sent this session later; the rep sends one copy and takes the other with **Use the league copy**. `NOTES.md`: why the sheet, not the phone, decides.

```bash
git add web/apps-script/Code.gs web/apps-script/Code.test.js docs/league-operator-setup.md PROGRESS.md NOTES.md
git commit -m "feat: refuse a session replace from another device"
```

**Gate:** the operator pastes `Code.gs` and clicks **Patch Tracker → Refresh reports** before Phase 2.

---

## Phase 2 — Android

### Task 3: Android names itself and offers the choice

**Files:**
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/AppSettings.kt` (`deviceId` made once with `UUID.randomUUID()`, `deviceName` default `"${Build.MANUFACTURER} ${Build.MODEL}"` with the manufacturer dropped when it repeats)
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/SyncPayload.kt` (a `SyncDevice(deviceId, deviceName)` value and a `force: Boolean = false` on the builder, both written at the root)
- Modify: `app/src/main/java/com/prolocity/patchtracker/ui/sessions/SessionDetailScreen.kt` (the `SyncResult.Rejected` branch at ~314 and ~349)
- Test: `app/src/test/java/com/prolocity/patchtracker/data/SyncPayloadTest.kt`

**Interfaces:**
- Consumes: the `stale_session` error code and `detail` string from Task 2.
- Produces: `SyncPayload.build(..., device: SyncDevice, force: Boolean = false)`; a confirm dialog whose three actions map to `force = true`, `"use_league"`, and dismiss.

- [ ] **Step 1: Write the failing tests** — `deviceId` is the same across two builds and non-blank; `force: true` appears at the root only when asked; `deviceName` is non-blank.
- [ ] **Step 2: Run** `./gradlew.bat :app:testDebugUnitTest --tests '*SyncPayloadTest*'` and watch them fail.
- [ ] **Step 3: Implement the settings pair and the payload keys.** Nothing else changes in the payload.
- [ ] **Step 4: Add the dialog** — when `Rejected.error == "stale_session"`: title `"This session was sent from another device"`, body `detail` plus the counts from Step 5, buttons **Send this device's copy** (re-post with `force = true`), **Use the league copy** (Task 4), **Cancel**. Any other code keeps today's message.
- [ ] **Step 5: Show the counts** — the local line count and how many have a photo, worded `"This device has 3 patch lines the league copy does not; 2 have a photo."`, singular forms included. Count with one DAO query per session.
- [ ] **Step 6: Run** `./gradlew.bat :app:testDebugUnitTest :app:assembleDebug`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 7: Commit**

```bash
git add app/src
git commit -m "feat: let the phone settle a session sent from another device"
```

### Task 4: Android can take the league copy of one session

**Files:**
- Create: `app/src/main/java/com/prolocity/patchtracker/data/SessionReplacePlan.kt` (pure)
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/RestorePlan.kt` (a `oneSession(json, syncId)` entry point reusing its parsing)
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/PatchRepository.kt` (`suspend fun replaceSession(plan: SessionReplacePlan)`)
- Test: `app/src/test/java/com/prolocity/patchtracker/data/SessionReplacePlanTest.kt`

**Interfaces:**
- Consumes: `RestorePlan`'s parsing and `PatchRepository.restoreSessions`'s player/patch resolution.
- Produces: `data class SessionReplacePlan(val syncId: String, val name: String, val awards: List<RestoredAward>)`, and `PatchRepository.replaceSession(plan)` — deletes that session's lines and awards, inserts the plan's, keeps the session row, and leaves every other session alone.

- [ ] **Step 1: Write the failing tests** — `the plan holds only the asked session`; `a session the pull does not hold yields null`; `two sessions in the pull do not leak into the plan`.
- [ ] **Step 2: Run and watch them fail.**
- [ ] **Step 3: Implement the plan and `replaceSession`.** Delete lines by `sessionId`, keep the session and its name.
- [ ] **Step 4: Wire the dialog's second button** — pull, build the plan, replace, then say `"Took the league copy of “{name}”: 12 patch lines."` A session the pull does not hold says `"The league copy has no rows for this session; nothing was replaced."`
- [ ] **Step 5: Run** `./gradlew.bat :app:testDebugUnitTest :app:assembleDebug`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 6: Commit**

```bash
git add app/src
git commit -m "feat: replace one Android session from the league copy"
```

### Task 5: The Android half of the docs

**Files:** `FEATURES.md`, `docs/league-operator-setup.md`, `PROGRESS.md`

- [ ] **Step 1:** FEATURES: what a rep sees when the other device sent the session, and that a line taken from the league copy has no photo.
- [ ] **Step 2:** Operator guide: the two-device example, in plain steps.
- [ ] **Step 3:** `PROGRESS.md` entry; commit.

```bash
git add FEATURES.md docs/league-operator-setup.md PROGRESS.md
git commit -m "docs: describe the stale-upload choice for Android"
```

---

## Phase 3 — iPhone and iPad

### Task 6: iOS sends its id and offers the same choice

**Files:**
- Modify: `ios/PatchTracker/Data/SyncSettings.swift` (`deviceId` in `UserDefaults`, `deviceName` from `UIDevice.current.name`)
- Modify: `ios/PatchTracker/Data/SyncPayload.swift` (the two root keys and `force`)
- Modify: `ios/PatchTracker/UI/Sessions/SessionDetailView.swift` (`syncNow()` at ~352 and the `case .rejected` at ~383)
- Modify: `ios/PatchTracker/Data/SessionRestore.swift` (a one-session replace beside the add-only restore)
- Test: `ios/PatchTrackerTests/SyncTests.swift`

**Interfaces:**
- Produces: the same payload keys as Task 3, and `SessionRestore.replace(syncId:from:)` — the same contract as Task 4's `replaceSession`.

- [ ] **Step 1: Write the failing tests** — the id is stable and non-blank; `force` appears only when asked; `replace(syncId:)` leaves another session's lines alone (Review Focus 5).
- [ ] **Step 2: Run `ios-ci` and watch them fail.**
- [ ] **Step 3: Implement the settings, the payload keys and the dialog**, with the same wording as Android.
- [ ] **Step 4: Implement the one-session replace.** SwiftData: delete that session's lines and events, insert the plan's, keep the session.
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

- [ ] **Step 1:** `verify-clients.js` gains a check: the Android payload uploads, the iOS payload for the **same** `syncId` with a different `deviceId` is refused with `stale_session`, the Android rows survive, and the forced retry succeeds with one `Sessions` row.
- [ ] **Step 2:** Run `node Code.test.js`, `node verify-clients.js`, `./gradlew.bat :app:testDebugUnitTest :app:assembleDebug`, and `ios-ci` on a push. Expected: all green.
- [ ] **Step 3:** FEATURES and the operator guide say what happens when the two devices disagree, for both phones. `NOTES.md` records that the per-line design is the fallback and when to reach for it (a rep editing one session on both devices before a sync).
- [ ] **Step 4: Commit**

```bash
git add web/apps-script/verify-clients.js FEATURES.md docs/league-operator-setup.md PROGRESS.md NOTES.md
git commit -m "docs: stale-upload guard, end to end"
```
