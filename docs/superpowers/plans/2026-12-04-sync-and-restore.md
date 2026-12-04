# Sync Before Finalize and Restore From the League Report — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Let a rep upload an unfinalized session with a tap, and let a replacement phone pull that rep's sessions back from the league sheet.

**Architecture:** `doPost` in `Code.gs` parses the body once and dispatches on a new `action` field — absent means today's upload, `"pull"` returns that token's `Sessions`/`Lines` rows unmodified. Each phone builds an open session's upload live at the tap (the prepared body stays for finalized sessions), and restores a pull through a pure mapper that only adds sessions the phone does not already have.

**Tech Stack:** Apps Script (V8, `Code.gs` + Node sandbox in `harness.js`), Kotlin/Compose/Room, Swift/SwiftUI/SwiftData.

**Spec:**
- `docs/superpowers/specs/2026-12-04-sync-before-finalize-design.md`
- `docs/superpowers/specs/2026-12-04-restore-from-league-report-design.md`

## Global Constraints

- The upload wire body and its response do not change, and `schema` stays `1`. A POST with no `action` must be byte-for-byte today's request and behave identically.
- The token travels in the JSON body only — never in a URL, a query string or a log line.
- The real league sheet must never be touched: every end-to-end check runs against a scratch copy of the sheet and its own deployment.
- Restore only **adds** sessions whose `syncId` is absent; it never replaces, merges into or deletes an existing session, and a second restore adds nothing.
- Sync on an open session does not finalize, lock, clear or carry anything; only a **successful** upload makes a session count as synced.
- Android: no release bump (`FEATURES.md` `Version` does not move; its `last updated` line does).
- iOS: `swiftc -parse` locally is the only build check here; `ios-ci` runs on push, and this branch is pushed only when the owner authorizes it that turn.
- Commit at the end of each task, with the repo's `🤖 Generated with Codebuff` / `Co-Authored-By` footer.

## Review Focus

- A pull answered by a deployment that predates `action` comes back as a refused upload (`missing_syncId`) — the phone must say the report is older than the app, not show an upload error. Pinned by `PullResponseTest` / `RestorePlanTests` in Tasks 5 and 6.
- A session the phone already has (same `syncId`) must be left untouched by a restore, lines included. Pinned by `RestorePlanTest` (Task 5) and `RestorePlanTests` (Task 6).
- An owed line carried into the next session appears in both sessions' sheet rows — the restore must keep only the newer copy. Pinned by `RestorePlanTest` / `RestorePlanTests`.
- A name, number or divisions the rep has already typed on the replacement phone must not be overwritten by the restore. Pinned by `RestorePlanTest` / `RestorePlanTests`.
- An upload against a `Devices` tab created before `playerNumber` and `divisions` must still write each rep's own columns, not the last column. Pinned by the `Devices` tests in Task 2.

---

### Task 1: Server — a pull action on the ingest endpoint

**Files:**
- Modify: `web/apps-script/Code.gs` (`doPost` ~211, `handleUpload_` ~231, new `handlePull_` near it)
- Test: `web/apps-script/Code.test.js`
- Modify: `web/apps-script/verify-clients.js` (a pull contract check)

**Interfaces:**
- Produces: `doPost` parses the body once and dispatches — `handleRequest_(e)` returns `handlePull_(p)` when `String(p.action || '').trim() === 'pull'`, otherwise `storeUpload_(p)`; `handleUpload_` is renamed to `storeUpload_(p)` and loses only its read/parse/limits preamble (its validations are unchanged).
- Produces: `handlePull_(p)` answers `{ok:true, schema, reporterId, reporterName, reporterPlayerNumber, reporterDivisions, sessions:[{syncId, name, createdDate, exportedAt, uploadedAt, lineCount}], lines:[{syncId, playerNumber, division, dateEarned, patchName, awardedAtTime, fulfilledDate, optedForRaffle}]}` for `authenticate_(p.token)`, `{ok:false, error:'unknown_token'}` otherwise, and must not write anything.

- [ ] **Step 1: Write the failing tests**

```js
test('pull returns only that token\'s sessions and lines', () => {
  const pullEnv = makeSandbox();
  pullEnv.initSheet();
  const dana = pullEnv.addRep('Dana');
  const sam = pullEnv.addRep('Sam');
  const first = post(pullEnv, fixture(pullEnv, { token: dana }));
  assert.strictEqual(first.ok, true, JSON.stringify(first));
  const second = post(pullEnv, fixture(pullEnv, {
    token: sam, syncId: '22222222-2222-4222-8222-222222222222'
  }));
  assert.strictEqual(second.ok, true, JSON.stringify(second));

  const result = post(pullEnv, { schema: 1, token: dana, action: 'pull' });
  assert.strictEqual(result.ok, true, JSON.stringify(result));
  assert.strictEqual(result.reporterId, first.reporterId);
  assert.strictEqual(result.sessions.length, 1, 'only Dana\'s session');
  assert.strictEqual(result.sessions[0].syncId, fixture(pullEnv).syncId);
  assert.strictEqual(result.lines.length, 4, 'the Android fixture is four lines');
  result.lines.forEach((line) =>
    assert.strictEqual(line.syncId, fixture(pullEnv).syncId, 'only Dana\'s lines')
  );
  assert.deepStrictEqual(
    Object.keys(result.sessions[0]).sort(),
    ['createdDate', 'exportedAt', 'lineCount', 'name', 'syncId', 'uploadedAt']
  );
  assert.deepStrictEqual(
    Object.keys(result.lines[0]).sort(),
    ['awardedAtTime', 'dateEarned', 'division', 'fulfilledDate', 'optedForRaffle',
      'patchName', 'playerNumber', 'syncId']
  );
});

test('pull refuses an unknown token and a revoked one, and writes nothing', () => {
  const pullEnv = makeSandbox();
  pullEnv.initSheet();
  const tokenNow = pullEnv.addRep('Dana');
  post(pullEnv, fixture(pullEnv, { token: tokenNow }));
  const before = rowsOf(pullEnv, 'Devices').length + rowsOf(pullEnv, 'Sessions').length +
    rowsOf(pullEnv, 'Lines').length;

  assert.strictEqual(post(pullEnv, { schema: 1, token: 'nope', action: 'pull' }).error, 'unknown_token');

  const reporterId = String(rowsOf(pullEnv, 'Devices')[2][1]);
  pullEnv.revokeRep(reporterId);
  assert.strictEqual(post(pullEnv, { schema: 1, token: tokenNow, action: 'pull' }).error, 'unknown_token');

  assert.strictEqual(
    rowsOf(pullEnv, 'Devices').length + rowsOf(pullEnv, 'Sessions').length +
      rowsOf(pullEnv, 'Lines').length,
    before,
    'a pull must never write a row'
  );
});

test('an upload with no action, and one with "upload", still stores', () => {
  const uploadEnv = makeSandbox();
  uploadEnv.initSheet();
  const tokenNow = uploadEnv.addRep('Dana');
  assert.strictEqual(post(uploadEnv, fixture(uploadEnv, { token: tokenNow })).ok, true);
  assert.strictEqual(
    post(uploadEnv, fixture(uploadEnv, { token: tokenNow, action: 'upload' })).ok,
    true,
    'an explicit upload action is the same upload'
  );
});
```

The fixture comes from `fixture(env, overrides)` — `env.FIXTURE_JSON` with the overrides merged, exactly as the existing tests build a payload. A pull returns the rows as they were **written**, so an operator's later `DivisionFixes`/`Voids` show up on the rep's next upload, not on the pull; no test asserts a retroactive fix.

- [ ] **Step 2: Run to verify it fails**

Run: `node web/apps-script/Code.test.js`
Expected: the pull tests FAIL — the request is read as an upload and answered `missing_syncId` (or the report refuses it).

- [ ] **Step 3: Implement the dispatch and `handlePull_(p)` in `Code.gs`**

`doPost` keeps its lock and its `try/catch`, and calls `handleRequest_(e)`. `handleRequest_(e)` takes over `handleUpload_`'s preamble — read the payload, the `LIMITS.maxBytes` check, the `JSON.parse` — then routes on `action`. `handleUpload_` becomes `storeUpload_(p)`, starting at the token check. `handlePull_(p)` authenticates, then reads the rows:

```js
function handlePull_(p) {
  var device = authenticate_(p.token);
  if (!device) return json_({ ok: false, error: 'unknown_token' });
  // ... read Sessions/Lines where column 1 === device.reporterId, in sheet order ...
}
```

Numbers come back as numbers (`lineCount`), the four date fields as `yyyy-MM-dd` strings, the two flags as booleans, and `sessions`/`lines` as `[]` when that rep has none.

- [ ] **Step 4: Run to verify it passes**

Run: `node web/apps-script/Code.test.js`
Expected: every test passes, including the upload tests `storeUpload_` still serves.

- [ ] **Step 5: Add the pull contract to `verify-clients.js`**

A check that posts a real fixture as one rep, then pulls, and asserts the response carries exactly the keys above and that every line's `syncId` is that rep's upload. Name it `pull answers with the sessions and lines the phones read`.

- [ ] **Step 6: Run both**

Run: `node web/apps-script/Code.test.js && node web/apps-script/verify-clients.js`
Expected: both pass.

- [ ] **Step 7: Commit**

```bash
git add web/apps-script/Code.gs web/apps-script/Code.test.js web/apps-script/verify-clients.js
git commit -m "feat(sheet): pull a rep's rows from the ingest endpoint"
```

---

### Task 2: Server — reissue a rep's token, and record the declared divisions

**Files:**
- Modify: `web/apps-script/Code.gs` (`HEADERS.devices` ~43, `addRep`/`revokeRep` ~169–200, `ensureDevicePlayerNumberColumn_`/`setDevicePlayerNumber_` ~468–490, the upload's device writes in `storeUpload_`, new `reissueRepToken`)
- Test: `web/apps-script/Code.test.js`
- Modify: `web/apps-script/README.md` (`Devices` row, the rep-token steps)

**Interfaces:**
- Produces: `Devices` headers `[..., 'playerNumber', 'divisions']`; `setDeviceDivisions_(reporterId, divisions)` where `divisions` is the comma-joined declared list.
- Produces: `reissueRepToken(reporterId)` returns the new plaintext token (logged once, only the hash stored) and returns `null` for an unknown or revoked `reporterId`.
- The columns are found by header name (`HEADERS.devices.indexOf('playerNumber') + 1`), never by "last".

- [ ] **Step 1: Write the failing tests**

```js
test('reissueRepToken keeps the reporterId and replaces the token', () => {
  const reEnv = makeSandbox();
  reEnv.initSheet();
  const oldToken = reEnv.addRep('Dana');
  const reporterId = String(rowsOf(reEnv, 'Devices')[2][1]);
  const newToken = reEnv.reissueRepToken(reporterId);
  assert.ok(/^[0-9a-f]{64}$/.test(newToken));
  assert.strictEqual(String(rowsOf(reEnv, 'Devices')[2][1]), reporterId, 'the rep keeps its id');
  assert.strictEqual(post(reEnv, { schema: 1, token: oldToken, action: 'pull' }).error, 'unknown_token');
  assert.strictEqual(post(reEnv, { schema: 1, token: newToken, action: 'pull' }).ok, true);
});

test('reissueRepToken refuses an unknown or revoked reporterId', () => {
  const reEnv = makeSandbox();
  reEnv.initSheet();
  const tokenNow = reEnv.addRep('Dana');
  const reporterId = String(rowsOf(reEnv, 'Devices')[2][1]);
  assert.strictEqual(reEnv.reissueRepToken('rep-nope'), null);
  reEnv.revokeRep(reporterId);
  assert.strictEqual(reEnv.reissueRepToken(reporterId), null);
});

test('an upload stores the declared divisions on that rep\'s own row', () => {
  const divEnv = makeSandbox();
  divEnv.initSheet();
  const tokenNow = divEnv.addRep('Dana');
  const reporterId = String(rowsOf(divEnv, 'Devices')[2][1]);
  post(divEnv, fixture(divEnv, {
    token: tokenNow,
    reporter: { name: 'Dana', playerNumber: '12345', divisions: ['012', '034'] }
  }));
  // playerNumber is column 7 and divisions column 8 (index 6 and 7) once appended.
  const row = rowsOf(divEnv, 'Devices').find((r) => String(r[1]) === reporterId);
  assert.strictEqual(String(row[6]), '12345');
  assert.strictEqual(String(row[7]), '012,034');
});

test('a Devices tab created before the columns still gets each value in its own column', () => {
  const oldEnv = makeSandbox();
  oldEnv.initSheet();
  const sheet = oldEnv.sheets.get('Devices');
  // Drop the last two header cells, as a sheet created before them would.
  sheet.rows[0] = sheet.rows[0].slice(0, 5);
  sheet.rows.forEach((row, i) => { if (i > 0) row.length = 5; });
  const tokenNow = oldEnv.addRep('Dana');
  const result = post(oldEnv, fixture(oldEnv, {
    token: tokenNow,
    reporter: { name: 'Dana', playerNumber: '12345', divisions: ['012', '034'] }
  }));
  assert.strictEqual(result.ok, true);
  const header = oldEnv.sheets.get('Devices').rows[0];
  assert.strictEqual(String(header[5]), 'playerNumber');
  assert.strictEqual(String(header[6]), 'divisions');
  assert.strictEqual(String(oldEnv.sheets.get('Devices').rows[2][5]), '12345');
  assert.strictEqual(String(oldEnv.sheets.get('Devices').rows[2][6]), '012,034');
});

test('an upload with no reporter block leaves the divisions blank', () => {
  const blankEnv = makeSandbox();
  blankEnv.initSheet();
  const tokenNow = blankEnv.addRep('Dana');
  post(blankEnv, fixture(blankEnv, { token: tokenNow }));
  assert.strictEqual(String(blankEnv.sheets.get('Devices').rows[2][7]), '');
});
```

The fixture's `reporter` block is merged in the same way `verify-clients.js` merges it. Name the third test's lookup after the authenticated rep's own row rather than a hard-coded index when writing it.

- [ ] **Step 2: Run to verify it fails**

Run: `node web/apps-script/Code.test.js`
Expected: FAIL — no `reissueRepToken`, no `divisions` column.

- [ ] **Step 3: Implement**

Append `'divisions'` to `HEADERS.devices`; replace `ensureDevicePlayerNumberColumn_` with `ensureDeviceColumns_()` that writes any missing header by name; change `setDevicePlayerNumber_` to `HEADERS.devices.indexOf('playerNumber') + 1`; add `setDeviceDivisions_(reporterId, divisions)`; call both from `storeUpload_` where the reporter block is adopted, writing `declared.divisions.join(',')`; add:

```js
function reissueRepToken(reporterId) {
  // find the row whose reporterId matches and is not revoked, mint newToken_(),
  // write sha256Hex_(token) into column 1, Logger.log the token once, return it
}
```

- [ ] **Step 4: Run to verify it passes**

Run: `node web/apps-script/Code.test.js && node web/apps-script/verify-clients.js`
Expected: both pass — no existing upload test changes behaviour.

- [ ] **Step 5: Document it in `README.md`**

The `Devices` row gains `divisions`; the rep-token steps say "Lost the phone? Run `reissueRepToken('rep-…')` for the **same** rep — `addRep` would mint a new rep that sees none of the old rows."

- [ ] **Step 6: Commit**

```bash
git add web/apps-script/Code.gs web/apps-script/Code.test.js web/apps-script/README.md
git commit -m "feat(sheet): reissue a rep's token and record their declared divisions"
```

---

### Task 3: Android — Sync an unfinalized session

**Files:**
- Create: `app/src/main/java/com/prolocity/patchtracker/data/SyncGate.kt`, `app/src/main/java/com/prolocity/patchtracker/data/SessionSyncState.kt`
- Create: `app/src/test/java/com/prolocity/patchtracker/data/SyncGateTest.kt`
- Modify: `app/src/main/java/com/prolocity/patchtracker/ui/sessions/SessionDetailScreen.kt` (League Report section, Export Backup button, delete path)

**Interfaces:**
- Produces: `enum class SyncGateState { HIDDEN, NOTHING_TO_SYNC, READY }` and `object SyncGate { fun of(finalized: Boolean, lineCount: Int, uploadedBefore: Boolean, hasPendingUpload: Boolean): SyncGateState }`.
- Produces: `object SessionSyncState { fun markUploaded(context: Context, sessionId: Long); fun hasUploaded(context: Context, sessionId: Long): Boolean; fun clear(context: Context, sessionId: Long) }`, a marker file under `filesDir/sync_state/session_<id>`, written only on `SyncResult.Uploaded` and cleared when the session is deleted (beside `PendingSync.clear`).

- [ ] **Step 1: Write the failing tests**

```kotlin
class SyncGateTest {
    @Test fun anOpenSessionWithLinesIsReady() {
        assertEquals(SyncGateState.READY, SyncGate.of(false, 1, false, false))
    }
    @Test fun anEmptyOpenSessionNeverSyncedIsHidden() {
        assertEquals(SyncGateState.HIDDEN, SyncGate.of(false, 0, false, false))
    }
    @Test fun anEmptyOpenSessionSyncedBeforeIsReady() {
        assertEquals(SyncGateState.READY, SyncGate.of(false, 0, true, false))
    }
    @Test fun aFinalizedSessionWithAPreparedBodyIsReady() {
        assertEquals(SyncGateState.READY, SyncGate.of(true, 1, true, true))
    }
    @Test fun aFinalizedSessionWithNothingPreparedSaysNothingToSync() {
        assertEquals(SyncGateState.NOTHING_TO_SYNC, SyncGate.of(true, 1, true, false))
    }
}
```

- [ ] **Step 2: Run to verify it fails**

Run: `./gradlew.bat :app:testDebugUnitTest --tests "com.prolocity.patchtracker.data.SyncGateTest"`
Expected: compile error — `SyncGate`/`SyncGateState` do not exist.

- [ ] **Step 3: Implement `SyncGate` and `SessionSyncState`**

`SyncGate.of` is a `when` matching the table in the spec: unfinalized with lines, or uploaded before, is `READY`; unfinalized and neither is `HIDDEN`; finalized follows `hasPendingUpload` (`READY` / `NOTHING_TO_SYNC`). `SessionSyncState` mirrors `PendingSync`'s file plumbing, with a `sync_state` directory and a `session_<id>` marker.

- [ ] **Step 4: Run to verify it passes**

Run: `./gradlew.bat :app:testDebugUnitTest --tests "com.prolocity.patchtracker.data.SyncGateTest"`
Expected: PASS.

- [ ] **Step 5: Rework the session screen**

- Load `uploadedBefore = SessionSyncState.hasUploaded(context, sessionId)` in the existing `LaunchedEffect`, refresh it after a successful upload.
- Move the League Report section out of `if (current.isFinalized)`; keep `syncConfigured`, the "Reporting as" line and the red problems for every session, and choose the section's body with `SyncGate.of(current.isFinalized, sessionLines.size, uploadedBefore, pendingUpload)`.
- Not finalized: the tap builds `getOrCreateSyncId(sessionId)` and `getSessionAwardLines(sessionId)` live inside the click's `coroutineScope.launch`, builds with `SyncPayload.build(...)`, uploads, and on `SyncResult.Uploaded` calls `SessionSyncState.markUploaded` and shows `"Uploaded N patch lines so far."` plus the unpriced note. No `PendingSync.save`.
- Finalized: today's path (`PendingSync.load` → upload → clear on success), copy unchanged.
- Clear the marker with `PendingSync.clear(context, sessionId)` in the delete dialog and the delete path.
- Footer for an open session: "Sends this session's patch lines as they stand now. Syncing doesn't finalize anything — exporting still locks the session and sends the final copy. Safe to retry: a repeat replaces this session's rows instead of adding a second copy."

- [ ] **Step 6: Compile, test, and check on the tablet**

Run: `./gradlew.bat :app:compileDebugKotlin && ./gradlew.bat :app:testDebugUnitTest`
Expected: both succeed.

Install and drive it against a **scratch** deployment (never the league sheet): open a session, tap Sync, see "Uploaded N patch lines so far.", add an award, tap again and see the count rise, and confirm the `Sessions` row is one.

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/prolocity/patchtracker/data/SyncGate.kt \
  app/src/main/java/com/prolocity/patchtracker/data/SessionSyncState.kt \
  app/src/test/java/com/prolocity/patchtracker/data/SyncGateTest.kt \
  app/src/main/java/com/prolocity/patchtracker/ui/sessions/SessionDetailScreen.kt
git commit -m "feat(android): sync a session before it is finalized"
```

---

### Task 4: iOS — Sync an unfinalized session

**Files:**
- Create: `ios/PatchTracker/Data/SyncGate.swift`, `ios/PatchTracker/Data/SessionSyncState.swift`
- Test: `ios/PatchTrackerTests/SyncTests.swift` (a new `SyncGateTests` class in it)
- Modify: `ios/PatchTracker/UI/Sessions/SessionDetailView.swift`

**Interfaces:**
- Produces: `enum SyncGateState { case hidden, nothingToSync, ready }` and `enum SyncGate { static func of(finalized: Bool, lineCount: Int, uploadedBefore: Bool, hasPendingUpload: Bool) -> SyncGateState }`, matching Task 3's table exactly.
- Produces: `enum SessionSyncState { static func markUploaded(sessionId: String); static func hasUploaded(sessionId: String) -> Bool; static func clear(sessionId: String) }`, a marker in Application Support beside `PendingSync`'s files.

- [ ] **Step 1: Write the failing tests**

`SyncGateTests` mirrors `SyncGateTest` case for case: ready for an open session with lines, hidden for an empty one never synced, ready for an empty one synced before, ready for a finalized one with a prepared body, `nothingToSync` for a finalized one without.

- [ ] **Step 2: Run** — iOS cannot build here; the failing run belongs to `ios-ci`. Locally only `swiftc -parse` after Step 3.

- [ ] **Step 3: Implement the gate and the marker, then rework `SessionDetailView`**

The section leaves `if session.isFinalized`; the gate picks between the button, nothing to sync, and hidden; the identity line and problems show for every session. An open session's tap builds `SyncPayload.build(for: session, syncId: session.syncId ?? UUID().uuidString)` live, saves `session.syncId` first, uploads with `SyncClient`, and on success calls `SessionSyncState.markUploaded` and shows `"Uploaded N patch lines so far."`; a finalized session keeps `PendingSync.load` → upload → clear. Delete clears the marker beside `PendingSync.clear`. The same footer copy as Task 3.

- [ ] **Step 4: Syntax-check**

Run: `swiftc -parse ios/PatchTracker/Data/SyncGate.swift ios/PatchTracker/Data/SessionSyncState.swift ios/PatchTracker/UI/Sessions/SessionDetailView.swift`
Expected: no diagnostics.

- [ ] **Step 5: Commit** (tests and code; `ios-ci` runs when the branch is pushed)

```bash
git add ios/PatchTracker/Data/SyncGate.swift ios/PatchTracker/Data/SessionSyncState.swift \
  ios/PatchTracker/UI/Sessions/SessionDetailView.swift ios/PatchTrackerTests/SyncTests.swift
git commit -m "feat(ios): sync a session before it is finalized"
```

---

### Task 5: Android — Restore from the league report

**Files:**
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/SyncClient.kt` (pull + `PullResult`)
- Create: `app/src/main/java/com/prolocity/patchtracker/data/RestorePlan.kt`
- Create: `app/src/test/java/com/prolocity/patchtracker/data/RestorePlanTest.kt` (with `PullResponseTest`)
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/PatchRepository.kt`, `PatchTrackerApplication.kt` (pass `db`), `data/SessionDao.kt` (a one-shot `getAllList()`)
- Modify: `app/src/main/java/com/prolocity/patchtracker/AppSettings.kt`, `ui/components/SettingsDialog.kt` (restore button, identity fill, result message)

**Interfaces:**
- Produces: `sealed interface PullResult { data class Ok(val json: String); data class Rejected(val error: String, val detail: String?); data object ReportTooOld; data class Unreachable(val message: String) }` and `object PullResponse { fun of(body: String): PullResult }` (a refused `missing_syncId` becomes `ReportTooOld`) plus `SyncClient.pull(token: String): PullResult`, which posts `{"schema":1,"token":…,"action":"pull"}` and walks the 302 the same way `upload` does.
- Produces: `RestorePlan.of(json: String, existingSyncIds: Set<String>): RestorePlanResult?` where

```kotlin
data class RestoredLine(val patchName: String, val awardedAtTime: Boolean, val fulfilledDate: LocalDate?, val optedForRaffle: Boolean)
data class RestoredAward(val playerNumber: String, val division: String, val dateEarned: LocalDate, val lines: List<RestoredLine>)
data class RestoredSession(val syncId: String, val name: String, val createdDate: LocalDate, val awards: List<RestoredAward>)
data class RestoredIdentity(val name: String, val playerNumber: String, val divisions: List<String>)
data class RestorePlanResult(val sessions: List<RestoredSession>, val identity: RestoredIdentity, val skipped: Int)
```

and `PatchRepository.restoreSessions(plan: RestorePlanResult)` inserts players (by number, `Player(name = number, playerNumber = number)`), patch types (by name, `PatchType(name = name)`), sessions with `syncId`, events and lines, in one `db.withTransaction`.

- [ ] **Step 1: Write the failing tests**

`PullResponseTest`:

```kotlin
@Test fun anOldDeploymentAnswersALikeAnUpload() {
    assertEquals(PullResult.ReportTooOld, PullResponse.of("""{"ok":false,"error":"missing_syncId"}"""))
}
@Test fun aRefusalKeepsItsCode() {
    assertEquals(PullResult.Rejected("unknown_token", null), PullResponse.of("""{"ok":false,"error":"unknown_token"}"""))
}
@Test fun aSuccessKeepsTheBody() {
    assertTrue(PullResponse.of("""{"ok":true,"sessions":[],"lines":[]}""") is PullResult.Ok)
}
```

`RestorePlanTest`: a fixture JSON with two sessions — `s-old` (2026-05-01) and `s-new` (2026-11-01) — where the same owed line (player `12345`, date `2026-06-02`, patch `Mini Slam`) appears in both, and one awarded line each; `jsonWithEmptySession` is the same JSON with a third session, `s-empty`, carrying no lines. Assert:

```kotlin
@Test fun sessionsComeBackOldestFirst() {
    assertEquals(listOf("s-old", "s-new"), plan.sessions.map { it.syncId })
}
@Test fun anOwedLineCarriedForwardIsKeptOnlyInTheNewerSession() {
    assertEquals(1, plan.sessions.first { it.syncId == "s-old" }.awards.sumOf { it.lines.size })
    assertEquals(2, plan.sessions.first { it.syncId == "s-new" }.awards.sumOf { it.lines.size })
}
@Test fun aSessionThePhoneAlreadyHasIsSkipped() {
    assertEquals(listOf("s-new"), RestorePlan.of(json, setOf("s-old"))!!.sessions.map { it.syncId })
    assertEquals(1, RestorePlan.of(json, setOf("s-old"))!!.skipped)
}
@Test fun anEmptySessionIsSkipped() {
    assertTrue(RestorePlan.of(jsonWithEmptySession, emptySet())!!.sessions.isEmpty())
}
@Test fun theIdentityComesBack() {
    assertEquals(RestoredIdentity("Dana", "12345", listOf("012", "034")), plan.identity)
}
@Test fun brokenJsonIsNoRestore() {
    assertNull(RestorePlan.of("not json", emptySet()))
}
```

- [ ] **Step 2: Run to verify it fails**

Run: `./gradlew.bat :app:testDebugUnitTest --tests "com.prolocity.patchtracker.data.RestorePlanTest" --tests "com.prolocity.patchtracker.data.PullResponseTest"`
Expected: compile error — `RestorePlan`, `PullResult`, `PullResponse` do not exist.

- [ ] **Step 3: Implement `PullResponse`, `RestorePlan` and `SyncClient.pull`**

The grouping and dedupe rules are the spec's: group lines by `syncId`, then by `playerNumber|dateEarned|division`; walk sessions newest first and drop an owed line (not awarded at time, no fulfilment date) whose `playerNumber|dateEarned|patchName` is owed in a newer session; skip zero-line sessions; skip a `syncId` in `existingSyncIds` and count it in `skipped`; return `sessions` oldest first.

- [ ] **Step 4: Run to verify it passes**

Run: `./gradlew.bat :app:testDebugUnitTest --tests "com.prolocity.patchtracker.data.RestorePlanTest" --tests "com.prolocity.patchtracker.data.PullResponseTest"`
Expected: PASS.

- [ ] **Step 5: Insert and wire the button**

- `PatchRepository` gains `private val db: AppDatabase` and `suspend fun restoreSessions(plan: RestorePlanResult)`; `PatchTrackerApplication` passes its database in; `SessionDao` gains `@Query("SELECT * FROM sessions") suspend fun getAllList(): List<Session>`.
- `restoreSessions` makes the newest restored session current only when no session is current.
- `SettingsDialog`: a "Restore from the league report" button enabled when the URL/token are set and no restore runs; on tap, `SyncClient.pull`, `RestorePlan.of(json, current syncIds)`, `restoreSessions`, then:
  - `"Restored 3 sessions, 12 awards, 18 patch lines."` / `"… 1 session, 1 award, 1 patch line."` (singular forms), plus `" 2 sessions were already on this phone."` when `skipped > 0`;
  - `"Nothing to restore: the league report has no sessions for this token."` for an empty plan, with `"If this is a replacement phone, the owner must run reissueRepToken for you first."`;
  - `PullResult.ReportTooOld` → `"The league report is older than this app — ask the owner to update the deployment."`;
  - the existing rejected/unreachable copy otherwise.
- Identity: write only blank fields — `settings.syncReporterName` when blank, `syncReporterPlayerNumber` when blank, `syncReporterDivisions` when empty and `SyncPayload.divisionsProblem(identity.divisions) == null`.

- [ ] **Step 6: Compile, test, and check on the tablet**

Run: `./gradlew.bat :app:compileDebugKotlin && ./gradlew.bat :app:testDebugUnitTest`
Expected: both succeed.

Against a scratch deployment: restore into a fresh install (sessions appear, newest is current, players named by number), restore again (nothing added), and restore with a name/number/divisions already typed (they stay).

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/prolocity/patchtracker/data/SyncClient.kt \
  app/src/main/java/com/prolocity/patchtracker/data/RestorePlan.kt \
  app/src/main/java/com/prolocity/patchtracker/data/PatchRepository.kt \
  app/src/main/java/com/prolocity/patchtracker/data/SessionDao.kt \
  app/src/main/java/com/prolocity/patchtracker/PatchTrackerApplication.kt \
  app/src/main/java/com/prolocity/patchtracker/AppSettings.kt \
  app/src/main/java/com/prolocity/patchtracker/ui/components/SettingsDialog.kt \
  app/src/test/java/com/prolocity/patchtracker/data/RestorePlanTest.kt
git commit -m "feat(android): restore a rep's sessions from the league report"
```

---

### Task 6: iOS — Restore from the league report

**Files:**
- Modify: `ios/PatchTracker/Data/SyncClient.swift` (pull + `PullResult`)
- Create: `ios/PatchTracker/Data/RestorePlan.swift`, `ios/PatchTracker/Data/SessionRestore.swift`
- Test: `ios/PatchTrackerTests/SyncTests.swift` (a `RestorePlanTests` class with the same cases as Task 5)
- Modify: `ios/PatchTracker/UI/Components/SyncSettingsView.swift`

**Interfaces:**
- Produces: `static func pull(token: String) async -> PullResult` beside `upload`, with `enum PullResult: Equatable { case ok(json: Data), rejected(error: String, detail: String?), reportTooOld, unreachable(message: String) }` and `static func pullResponse(_ data: Data) -> PullResult` (testable without a network).
- Produces: `enum RestorePlan { static func of(json: Data, existingSyncIds: Set<String>) -> RestorePlanResult? }` with the same `RestoredSession`/`RestoredIdentity`/`RestorePlanResult` shape as Android, and `enum SessionRestore { static func apply(_ plan: RestorePlanResult, context: ModelContext) }`.

- [ ] **Step 1: Write the failing tests** — the same six assertions as `RestorePlanTest`, plus `pullResponse` mapping `missing_syncId` to `.reportTooOld`, `unknown_token` to `.rejected`, and a success to `.ok`.

- [ ] **Step 2: Run** — `ios-ci`'s; locally `swiftc -parse` after Step 3.

- [ ] **Step 3: Implement** `PullResult`, `pull`, `RestorePlan`, `SessionRestore`; `SessionRestore` inserts `Player`s (named by number), `PatchType`s (by name), `Session`s with `syncId`, events and lines, sets the newest current only when none is, and saves once.

- [ ] **Step 4: Wire the Settings sheet** — the same button, enablement and four result messages as Task 5, and the same fill-only-blanks identity writes into `SyncSettings`.

- [ ] **Step 5: Syntax-check**

Run: `swiftc -parse ios/PatchTracker/Data/SyncClient.swift ios/PatchTracker/Data/RestorePlan.swift ios/PatchTracker/Data/SessionRestore.swift ios/PatchTracker/UI/Components/SyncSettingsView.swift`
Expected: no diagnostics.

- [ ] **Step 6: Commit** (tests and code)

```bash
git add ios/PatchTracker/Data/SyncClient.swift ios/PatchTracker/Data/RestorePlan.swift \
  ios/PatchTracker/Data/SessionRestore.swift ios/PatchTracker/UI/Components/SyncSettingsView.swift \
  ios/PatchTrackerTests/SyncTests.swift
git commit -m "feat(ios): restore a rep's sessions from the league report"
```

---

### Task 7: Docs

**Files:**
- Modify: `web/apps-script/README.md` (the pull request/response, `reissueRepToken`, `Devices.divisions`, when a session may be synced)
- Modify: `FEATURES.md` (Syncing to the league report; a "Restoring after losing the phone" part), `docs/league-operator-setup.md`
- Modify: `WEB_REPORTING_PLAN.md` (mark the two superseded lines), `PROGRESS.md`, `NOTES.md`

- [ ] **Step 1:** `README.md` gains the pull request (`action: "pull"`) and its response, the "only what was last uploaded comes back" rule, and the `Devices.divisions` column in its table.
- [ ] **Step 2:** `FEATURES.md`: "Only finalized sessions can be synced" becomes "a session can be synced at any time — syncing doesn't finalize it, and exporting still sends the final copy"; add the Restore part, including that deleted sessions come back and that voids/division fixes belong to the final upload. Move `last updated`; do not move `Version`.
- [ ] **Step 3:** The operator guide: ask reps to tap Sync at the end of league night; apply voids and division fixes against the final upload; reissue a token with `reissueRepToken` for a lost phone and never `addRep`; a rep's restore brings back what was last synced only.
- [ ] **Step 4:** `WEB_REPORTING_PLAN.md` marks "accepts a finalized session" and "upload is triggered after finalize" as superseded, dated 2026-12-04, pointing at the two specs.
- [ ] **Step 5:** Append a PROGRESS entry for the whole change and any NOTES decisions the build turned up; then commit with the code it documents.

```bash
git add FEATURES.md PROGRESS.md NOTES.md docs/league-operator-setup.md WEB_REPORTING_PLAN.md web/apps-script/README.md
git commit -m "docs: syncing before finalize and restoring from the league report"
```

---

## Self-review

- **Spec coverage:** the pull action, the response shape, "writes nothing" → Task 1; `reissueRepToken`, `Devices.divisions`, the not-last-column rule → Task 2; the gate table, the success marker, the live body, the messages, delete clearing → Tasks 3–4; the restore's add-only rule, owed dedupe, zero-line skip, newest-current rule and identity fill → Tasks 5–6; every guide and guide-adjacent rule → Task 7.
- **Step scan:** each step names the file, the test and its assertions, the exact signature or the exact copy; bodies are left to the implementer except the dispatch and the pull's shape, which the tests pin.
- **Type consistency:** `SyncGateState`/`SyncGate`/`SessionSyncState`, `PullResult`/`PullResponse`/`RestorePlanResult`/`RestoredSession`/`RestoredIdentity` keep the same names and fields on both phones, and the pull's JSON keys match Task 1's response.
- **Review Focus:** all five lines have their test named in Tasks 2, 5 or 6.
- **Proportion:** the plan is a little longer than the two specs together, and most of that is the ten test cases; each spec section maps to a task, and the copy is quoted once.
- **Order:** server first (Tasks 1–2), then the before-finalize sync on Android and iOS (Tasks 3–4), then the restore (Tasks 5–6), then the docs (Task 7), as the owner asked.
