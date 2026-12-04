# One token, several divisions (up to 10) — implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Let one rep report for up to 10 divisions with one token: a `reporter.divisions` list on the wire, a fallback that only fills an award's division when exactly one is declared, a before-export warning on both phones, and a `DivisionFixes` sheet tab so the operator can correct a division-less line without the next re-upload wiping it.

**Architecture:** The endpoint (`web/apps-script/Code.gs`) stays the single validator and parser: it accepts an optional `divisions` array next to the legacy `division` string, rejects the whole upload for a bad entry or more than 10, fills an award with no division only when exactly one is declared, echoes `reporterDivisions`, and applies an operator's `DivisionFixes` row as each line row is written. Both phones keep their existing per-rep token and only gain a list-valued settings field plus a pre-export warning; the payload builders send `divisions` when non-empty and the legacy `division` only when exactly one is declared.

**Tech Stack:** Google Apps Script (plain ES5-ish JS, in-memory spreadsheet harness for Node tests), Android Kotlin (`org.json`, `SharedPreferences`, Jetpack Compose), iOS Swift (`Codable`, `UserDefaults`, SwiftUI).

**Spec:** `docs/superpowers/specs/2026-12-04-multi-division-reporter-design.md`

## Global Constraints

- `reporter.divisions` is an optional array of 3-digit strings; each entry is trimmed and must be exactly 3 digits, or the whole upload is rejected with `invalid_division` and `field: "reporter.divisions"`.
- **At most 10 declared divisions**: an 11th is rejected with `too_many_divisions` and `max: 10`. Both phones say so before sending.
- Duplicates collapse, entered order is kept; an empty array and an absent field both mean "no declared divisions".
- Legacy `reporter.division` (a string) is still accepted as a one-item list; when both are present, `divisions` wins. A phone sends the legacy field **only** when exactly one division is declared.
- Schema stays `1`. Declared divisions are never stored on the sheet (`Devices` or elsewhere); the upload response echoes `reporterDivisions`.
- The token stays per rep, never per division; an award's own division always decides its tab.
- Old phones (no block) and old deployments keep working unchanged.
- The before-export warning never blocks export; no division-less awards means no extra prompt.
- A `DivisionFixes` override is applied to the `Lines` row on write, survives a re-upload of the same `syncId`, and a bad override is ignored **and counted**, never silently applied.
- No version bump (`versionName`/`MARKETING_VERSION`) unless a release is cut in the same change.

## Review Focus

- A five-division rep logs an award with no division: the line stays blank ("no division"), never guessed into one of the five.
- Exactly ten declared divisions work; eleven are refused before anything is written, on the server and on both phones.
- A phone that never filled the field in — or a build from before this change — still fills a single declared division's awards exactly as today.
- The operator fixes a division-less line in `DivisionFixes`, then the rep re-uploads the same session: the corrected division is still there, the cost is not dropped, and a typo in the override is counted and ignored instead of rejecting the phone's upload.
- A session exported before League Reporting was set up, or with every award carrying a division: export shows no warning at all.

---

### Task 1: Server accepts several declared divisions (up to 10)

**Files:**
- Modify: `web/apps-script/Code.gs` (constants near line 60–65, reporter parsing near line 259, award fallback near line 313, response near line 400)
- Test: `web/apps-script/Code.test.js` (new tests beside "an award with no division inherits the reporter division", and one assertion updated in "invalid reporter fields are rejected")

**Interfaces:**
- Consumes: `digits_(value, length)` (existing).
- Produces: `var MAX_REPORTER_DIVISIONS = 10;`, `invalidDivisions_()` returning `{ ok: false, error: 'invalid_division', field: 'reporter.divisions' }`, `declaredDivisions_(reporter)` returning `{ divisions: string[], error: Object|null }` where `divisions` is entered-order, de-duplicated, and `error` is the object to hand to `json_()`. Response JSON gains `reporterDivisions: string[]`.

- [x] **Step 1: Write the failing tests**

Add after the existing "an award with no division inherits the reporter division" test:

```js
/** The same payload, with every award stripped of its division and a declared list attached. */
function declared(payload, divisions) {
  payload.reporter = { name: 'Dana', divisions: divisions };
  payload.awards.forEach((award) => { award.division = ''; });
  return payload;
}

test('several declared divisions leave an award with none blank', () => {
  const fresh = freshEnv('Dana');
  const res = post(fresh.env, declared(fixture(fresh.env, { token: fresh.token }), ['012', '034']));
  assert.strictEqual(res.ok, true, JSON.stringify(res));
  assert.deepStrictEqual(res.reporterDivisions, ['012', '034'], 'the response echoes the list');

  const lines = rowsOf(fresh.env, 'Lines').slice(1);
  assert.ok(lines.length > 0, 'precondition: lines were written');
  assert.ok(lines.every((r) => String(r[4]) === ''), 'no division is guessed: ' + JSON.stringify(lines.map((r) => String(r[4]))));
  assert.ok(repTab(fresh.env, 'Dana', 'no division'), 'they land on the division-less tab');
});

test('one declared division fills an award with none', () => {
  const fresh = freshEnv('Dana');
  const res = post(fresh.env, declared(fixture(fresh.env, { token: fresh.token }), [' 013 ']));
  assert.strictEqual(res.ok, true, JSON.stringify(res));
  assert.deepStrictEqual(res.reporterDivisions, ['013']);

  const lines = rowsOf(fresh.env, 'Lines').slice(1);
  assert.ok(lines.every((r) => String(r[4]) === '013'), 'the only declared division fills the line');
  assert.ok(repTab(fresh.env, 'Dana', '013'), 'and keys the tab');
});

test('a declared list collapses duplicates and keeps the entered order', () => {
  const fresh = freshEnv('Dana');
  const res = post(fresh.env, declared(fixture(fresh.env, { token: fresh.token }), ['034', '012', '034']));
  assert.strictEqual(res.ok, true, JSON.stringify(res));
  assert.deepStrictEqual(res.reporterDivisions, ['034', '012']);
});

test('more than ten declared divisions is rejected before anything is written', () => {
  const fresh = freshEnv('Dana');
  const eleven = ['012', '013', '014', '015', '016', '017', '018', '019', '020', '021', '022'];
  const res = post(fresh.env, declared(fixture(fresh.env, { token: fresh.token }), eleven));
  assert.strictEqual(res.ok, false);
  assert.strictEqual(res.error, 'too_many_divisions');
  assert.strictEqual(res.max, 10);
  assert.strictEqual(rowsOf(fresh.env, 'Lines').length, 1, 'a rejected upload writes no lines');
});

test('ten declared divisions is allowed', () => {
  const fresh = freshEnv('Dana');
  const ten = ['012', '013', '014', '015', '016', '017', '018', '019', '020', '021'];
  const res = post(fresh.env, declared(fixture(fresh.env, { token: fresh.token }), ten));
  assert.strictEqual(res.ok, true, JSON.stringify(res));
  assert.strictEqual(res.reporterDivisions.length, 10);
});

test('an entry that is not three digits rejects the whole upload', () => {
  const fresh = freshEnv('Dana');
  const res = post(fresh.env, declared(fixture(fresh.env, { token: fresh.token }), ['012', '12']));
  assert.strictEqual(res.ok, false);
  assert.strictEqual(res.error, 'invalid_division');
  assert.strictEqual(res.field, 'reporter.divisions');
  assert.strictEqual(rowsOf(fresh.env, 'Lines').length, 1, 'a rejected upload writes no lines');
});

test('divisions wins over a legacy division', () => {
  const fresh = freshEnv('Dana');
  const payload = declared(fixture(fresh.env, { token: fresh.token }), ['034', '056']);
  payload.reporter.division = '012'; // an older build still sending the string
  const res = post(fresh.env, payload);
  assert.strictEqual(res.ok, true, JSON.stringify(res));
  assert.deepStrictEqual(res.reporterDivisions, ['034', '056'], 'the array wins');
  assert.ok(rowsOf(fresh.env, 'Lines').slice(1).every((r) => String(r[4]) === ''), 'and nothing is guessed');
});

test('a legacy division alone still fills', () => {
  const fresh = freshEnv('Dana');
  const res = post(
    fresh.env,
    withoutDivisions(fixture(fresh.env, { token: fresh.token, reporter: { name: 'Dana', division: '013' } }))
  );
  assert.strictEqual(res.ok, true, JSON.stringify(res));
  assert.deepStrictEqual(res.reporterDivisions, ['013']);
  assert.ok(rowsOf(fresh.env, 'Lines').slice(1).every((r) => String(r[4]) === '013'));
});
```

In "invalid reporter fields are rejected", change the bad-division assertion to the new field name:

```js
  assert.strictEqual(badDivision.field, 'reporter.divisions');
```

- [x] **Step 2: Run the tests to verify they fail**

Run: `node web/apps-script/Code.test.js`
Expected: the new tests FAIL (`res.reporterDivisions` undefined, `too_many_divisions` not returned, two-division fallback still fills), and the updated field assertion FAILs with `reporter.division`.

- [x] **Step 3: Implement `MAX_REPORTER_DIVISIONS` and `declaredDivisions_` in `Code.gs`**

Next to `var DIVISION_LENGTH = 3;`:

```js
// A rep can cover several divisions (the owner's case is five), but this is a short list of codes,
// not a place to paste a roster: every entry is validated and the list is capped.
var MAX_REPORTER_DIVISIONS = 10;
```

After `digits_()`:

```js
/**
 * The `reporter` block's declared divisions: `divisions` when the phone sends it (the legacy
 * `division` string otherwise, as a one-item list, blank meaning none).
 * @return {{divisions: string[], error: Object}} codes in entered order, duplicates collapsed,
 *     or the rejection to return — a bad entry refuses the whole upload, as a bad single division
 *     always has, and so does an eleventh entry.
 */
function declaredDivisions_(reporter) { ... }
```

Body: for an absent/`null` `divisions`, read `String(reporter.division == null ? '' : reporter.division).trim()`, blank meaning `[]`, otherwise `digits_(..., DIVISION_LENGTH)` or `invalidDivisions_()`; for a present non-array `divisions`, return `invalidDivisions_()`; otherwise walk the array, `digits_` each entry (any miss → `invalidDivisions_()`), push when not already present (`indexOf`), and after the loop return `{ divisions: [], error: { ok: false, error: 'too_many_divisions', max: MAX_REPORTER_DIVISIONS } }` when longer than `MAX_REPORTER_DIVISIONS`.

Add beside `digits_()`:

```js
/** The rejection for a declared division the endpoint cannot accept (whole upload refused). */
function invalidDivisions_() {
  return { ok: false, error: 'invalid_division', field: 'reporter.divisions' };
}
```

In `handleUpload_`, replace the single-division block with:

```js
  var declared = declaredDivisions_(reporter);
  if (declared.error) return json_(declared.error);
```

Replace the award fallback with:

```js
    // An award logged without a division inherits the rep's only when that is unambiguous: one
    // declared division fills it, several leave it blank ("no division") rather than guessing.
    if (division === '' && declared.divisions.length === 1) division = declared.divisions[0];
```

Add `reporterDivisions: declared.divisions` to the response object, and update the file's identity doc-comment to say `reporter: {name, playerNumber, divisions}`.

- [x] **Step 4: Run the tests to verify they pass**

Run: `node web/apps-script/Code.test.js`
Expected: every test PASSes (`ok  ...` lines, ending `<n>/<n> passed`), including the old single-division fallback test.

- [x] **Step 5: Commit**

```bash
git add web/apps-script/Code.gs web/apps-script/Code.test.js
git commit -m "feat(apps-script): accept up to ten declared reporter divisions"
```

---

### Task 2: Server applies the operator's `DivisionFixes`

**Files:**
- Modify: `web/apps-script/Code.gs` (SHEETS/HEADERS near line 20–55, `initSheet`, `handleUpload_` line loop, `refreshReport` header line)
- Test: `web/apps-script/Code.test.js` (new section after the per-rep tab tests)

**Interfaces:**
- Consumes: the `rowKey` format `reporterId|syncId|lineIndex` already written to `Lines`.
- Produces: `SHEETS.divisionFixes = 'DivisionFixes'`, `HEADERS.divisionFixes = ['rowKey', 'division', 'fixedAt', 'fixedBy', 'note']`, `ensureDivisionFixesTab_()` (creates the tab and its bold headers when missing), `readDivisionFixes_()` returning `{ fixes: Object<string,string>, ignored: number }`.

- [x] **Step 1: Write the failing tests**

```js
test('a DivisionFixes row corrects a division-less line, and survives a re-upload', () => {
  const fresh = freshEnv('Dana');
  const payload = declared(fixture(fresh.env, { token: fresh.token }), ['012', '034']);
  post(fresh.env, payload);
  fresh.env.ensureDivisionFixesTab_();

  const line = rowsOf(fresh.env, 'Lines').slice(1).find((r) => String(r[6]) === '8-Ball on the Break');
  fresh.env.sheets.get('DivisionFixes').appendRow([String(line[11]), '012', '2026-12-04', 'owner', '']);

  post(fresh.env, payload); // the rep's next re-upload of the same syncId
  const fixed = rowsOf(fresh.env, 'Lines').find((r) => String(r[11]) === String(line[11]));
  assert.strictEqual(String(fixed[4]), '012', 'the fix is applied on write');
  assert.ok(repTab(fresh.env, 'Dana', '012'), 'and the per-rep tab reads it');
  assert.ok(!repTab(fresh.env, 'Dana', 'no division'), 'the division-less tab is gone');
});

test('a bad DivisionFixes row is ignored and counted, never applied', () => {
  const fresh = freshEnv('Dana');
  const payload = declared(fixture(fresh.env, { token: fresh.token }), ['012', '034']);
  post(fresh.env, payload);
  const line = rowsOf(fresh.env, 'Lines').slice(1)[0];
  fresh.env.sheets.get('DivisionFixes').appendRow([String(line[11]), '12', '2026-12-04', 'owner', 'typo']);

  fresh.env.refreshReport();
  assert.strictEqual(String(rowsOf(fresh.env, 'Lines').slice(1)[0][4]), '', 'the line is not invented');
  const header = rowsOf(fresh.env, 'Report')[1][0];
  assert.ok(String(header).includes('1 division fix(es) ignored'), 'the refresh counts it: ' + header);
});

test('the DivisionFixes tab is created lazily when an older sheet lacks it', () => {
  const fresh = freshEnv('Dana');
  fresh.env.sheets.delete('DivisionFixes');
  post(fresh.env, fixture(fresh.env, { token: fresh.token }));
  const sh = fresh.env.sheets.get('DivisionFixes');
  assert.ok(sh, 'the tab exists after an upload');
  assert.deepStrictEqual(sh.rows[0], ['rowKey', 'division', 'fixedAt', 'fixedBy', 'note']);
});
```

- [x] **Step 2: Run the tests to verify they fail**

Run: `node web/apps-script/Code.test.js`
Expected: FAIL — `ensureDivisionFixesTab_` is not a function, no `DivisionFixes` tab.

- [x] **Step 3: Implement the tab**

Add `divisionFixes: 'DivisionFixes'` to `SHEETS`, and `divisionFixes: ['rowKey', 'division', 'fixedAt', 'fixedBy', 'note']` to `HEADERS` (with the same comment style as `voids`). `initSheet` needs no change (it iterates `SHEETS`).

```js
/** Creates the DivisionFixes tab when an existing sheet predates it (no initSheet re-run needed). */
function ensureDivisionFixesTab_() { ... }

/**
 * The operator's corrections, keyed by rowKey. An override that is not 3 digits is ignored and
 * counted — it is a typo on the sheet, not a phone's upload, so it must not reject a refresh.
 */
function readDivisionFixes_() { ... }
```

In `handleUpload_`, call `ensureDivisionFixesTab_()` before building lines, then `var fixes = readDivisionFixes_();` and, in the line loop, compute the rowKey first and override before pushing:

```js
      var rowKey = device.reporterId + '|' + syncId + '|' + lineIndex;
      if (fixes.fixes[rowKey]) division = fixes.fixes[rowKey];
```

In `refreshReport`, call `ensureDivisionFixesTab_()` and append to the header line:

```js
      (fixes.ignored ? ' · ' + fixes.ignored + ' division fix(es) ignored — not 3 digits' : '') +
```

- [x] **Step 4: Run the tests to verify they pass**

Run: `node web/apps-script/Code.test.js`
Expected: all PASS.

- [x] **Step 5: Commit**

```bash
git add web/apps-script/Code.gs web/apps-script/Code.test.js
git commit -m "feat(apps-script): keep a DivisionFixes correction across re-uploads"
```

---

### Task 3: Server docs, tester fixture and the client contract check

**Files:**
- Modify: `web/apps-script/Code.gs` (`FIXTURE_JSON.reporter`, tester page copy), `web/apps-script/README.md` (wire format + tabs table + error table), `web/apps-script/verify-clients.js`
- Test: `web/apps-script/verify-clients.js` (new check in its reporter section)

**Interfaces:**
- Consumes: `declaredDivisions_`/`DivisionFixes` from Tasks 1–2.
- Produces: no new functions; `verify-clients.js` gains one check that merges `reporter.divisions` into the checked-in Android fixture.

- [x] **Step 1: Add the failing check**

In the reporter section of `verify-clients.js`, after "a payload with no reporter block keeps the token's name":

```js
check('two declared divisions leave an undivisioned line blank, never guessed', () => {
  const merged = Object.assign({}, android, {
    syncId: '55555555-5555-4555-8555-555555555555',
    token: danaToken,
    reporter: { name: 'Dana', playerNumber: '12345', divisions: ['012', '034'] }
  });
  merged.awards = merged.awards.map((award) =>
    award.division === '' ? award : Object.assign({}, award, { division: '' })
  );
  const result = post(env, merged);
  assert.strictEqual(result.ok, true, JSON.stringify(result));
  assert.deepStrictEqual(result.reporterDivisions, ['012', '034']);

  const lines = rowsOf(env, 'Lines').filter((r) => String(r[0]) === merged.syncId).slice(1);
  assert.ok(lines.length > 0);
  lines.forEach((r) => assert.strictEqual(String(r[4]), '', 'a division must never be guessed'));
});
```

- [x] **Step 2: Run it to verify it fails**

Run: `node web/apps-script/verify-clients.js`
Expected: FAIL with `result.reporterDivisions` undefined.

- [x] **Step 3: Update the fixture and the docs**

`FIXTURE_JSON.reporter` becomes `{ name: '', playerNumber: '', divisions: [] }` with a comment that the tester can add `"012", "034"`. `README.md`: the wire-format block shows `"divisions": ["012", "034"]`, the error table gains `too_many_divisions` (max 10) and rewrites the `invalid_division` row to say `reporter.divisions` (each entry 3 digits), and the tabs table gains `DivisionFixes`. Update the tester page's step 1 copy to mention divisions.

- [x] **Step 4: Run both checks**

Run: `node web/apps-script/Code.test.js && node web/apps-script/verify-clients.js`
Expected: both print all-ok summaries and exit 0.

- [x] **Step 5: Commit**

```bash
git add web/apps-script/Code.gs web/apps-script/README.md web/apps-script/verify-clients.js
git commit -m "docs(apps-script): document reporter divisions and DivisionFixes"
```

---

### Task 4: Android settings store a list of divisions

**Files:**
- Modify: `app/src/main/java/com/prolocity/patchtracker/AppSettings.kt` (the `syncReporterDivision` property and keys)

**Interfaces:**
- Produces: `var syncReporterDivisions: List<String>` (getter: comma-split, trimmed, blank entries dropped; when empty, the legacy `sync_reporter_division` value read as a one-item list. Setter: `joinToString(",")` under `sync_reporter_divisions`). Removes `syncReporterDivision`.

- [x] **Step 1: Replace the property**

```kotlin
    // Divisions this phone reports for, in the order the rep entered them. Stored comma-joined so
    // an upgraded phone keeps the single division it used to declare.
    var syncReporterDivisions: List<String>
        get() {
            val stored = prefs.getString(KEY_SYNC_REPORTER_DIVISIONS, "").orEmpty()
            val legacy = prefs.getString(KEY_SYNC_REPORTER_DIVISION, "").orEmpty().trim()
            val entered = stored.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            return if (entered.isEmpty() && legacy.isNotEmpty()) listOf(legacy) else entered
        }
        set(value) = prefs.edit()
            .putString(KEY_SYNC_REPORTER_DIVISIONS, value.joinToString(","))
            .apply()
```

with `KEY_SYNC_REPORTER_DIVISIONS = "sync_reporter_divisions"` beside the old key (which stays for the legacy read).

- [x] **Step 2: Compile**

Run: `./gradlew.bat :app:compileDebugKotlin`
Expected: two errors in `SettingsDialog.kt`/`SessionDetailScreen.kt` for the removed property; they are fixed in Task 5's Step 3 (the unit-test task compiles the app too), so the two are committed together.

- [x] **Step 3: Commit** (with Task 5's edits, since the app does not compile between them)

---

### Task 5: Android payload sends `divisions`, caps at 10, and lists undivisioned awards

**Files:**
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/SyncPayload.kt`
- Test: `app/src/test/java/com/prolocity/patchtracker/data/SyncPayloadTest.kt`

**Interfaces:**
- Consumes: `PatchAwardLineDetails` (`eventId`, `playerName`, `playerNumber`, `division`, `patchName`, `dateEarned`).
- Produces: `const val MAX_DIVISIONS = 10`; `fun divisionsProblem(divisions: List<String>): String?`; `fun undivisionedAwards(lines: List<PatchAwardLineDetails>): List<String>` (one entry per award with no division, `"<player> · <patch(es)> · <date>"`); `build(..., reporterDivisions: List<String> = emptyList(), ...)` replacing `reporterDivision`.

- [x] **Step 1: Write the failing tests**

```kotlin
    @Test
    fun sendsEveryDeclaredDivisionAndTheLegacyFieldOnlyForOne() {
        val many = JSONObject(
            SyncPayload.build(
                session = session,
                lines = listOf(line(1, "8-Ball on the Break")),
                syncId = "sync-abc",
                appVersionName = "1.0",
                appVersionCode = 8,
                reporterDivisions = listOf(" 012 ", "034")
            )
        ).getJSONObject("reporter")
        val divisions = many.getJSONArray("divisions")
        assertEquals(2, divisions.length())
        assertEquals("012", divisions.getString(0))
        assertFalse("two divisions must not claim one", many.has("division"))
    }

    @Test
    fun flagsADivisionListTheServerWouldReject() {
        assertNull(SyncPayload.divisionsProblem(emptyList()))
        assertNull(SyncPayload.divisionsProblem(listOf("012", "034")))
        assertNull("ten is allowed", SyncPayload.divisionsProblem((0 until 10).map { "0%02d".format(it) }))
        assertNotNull("eleven is too many", SyncPayload.divisionsProblem((0 until 11).map { "0%02d".format(it) }))
        assertNotNull("a two-digit entry", SyncPayload.divisionsProblem(listOf("012", "12")))
        assertEquals(
            "Each division in Settings must be 3 digits (or blank) — the league report would " +
                "reject this upload.",
            SyncPayload.divisionsProblem(listOf("12"))
        )
        assertEquals(
            "Up to 10 divisions can be listed in Settings — the league report would reject " +
                "this upload.",
            SyncPayload.divisionsProblem((0 until 11).map { "0%02d".format(it) })
        )
    }

    @Test
    fun listsTheAwardsWithNoDivisionBeforeExport() {
        val lines = listOf(
            line(1, "8-Ball on the Break", division = ""),
            line(1, "Mini Slam", division = ""),
            line(2, "9-Ball on the Break", division = "013", playerNumber = "67890")
        )
        assertEquals(
            listOf("Ada Lovelace · 8-Ball on the Break, Mini Slam · 2026-06-02"),
            SyncPayload.undivisionedAwards(lines)
        )
        assertTrue(
            "an award with a division is not listed",
            SyncPayload.undivisionedAwards(listOf(line(2, "9-Ball on the Break", division = "013"))).isEmpty()
        )
    }
```

Update `namesTheReportingRepSoTheirTabCanBeLabelled` and `sendsOnlyTheDivisionWhenNoNameIsSet` to `reporterDivisions = listOf("012")` / `listOf("013")`, and replace `flagsADivisionTheServerWouldReject` with the list test above.

- [x] **Step 2: Run to verify it fails**

Run: `./gradlew.bat :app:testDebugUnitTest --tests "com.prolocity.patchtracker.data.SyncPayloadTest"`
Expected: compile error — no `reporterDivisions` parameter, no `divisionsProblem`.

- [x] **Step 3: Implement in `SyncPayload.kt`, and update the three call sites** so the app still compiles: `SessionDetailScreen.kt` passes `settings.syncReporterDivisions`, uses `divisionsProblem`, and joins the list in its "Reporting as" line; `SettingsDialog.kt` edits a comma-separated field into `settings.syncReporterDivisions` (its final copy lands in Task 6's device check).

`MAX_DIVISIONS = 10` beside `DIVISION_LENGTH`; `divisionsProblem` beside `divisionProblem` (which it replaces, with the two messages asserted above); `undivisionedAwards` after `reporterNameProblem`; `build` takes `reporterDivisions: List<String> = emptyList()`, and the reporter block (built when name, number or list is non-empty) writes `divisions` when non-empty and `division` + first entry only when `sentDivisions.size == 1`.

- [x] **Step 4: Run to verify it passes**

Run: `./gradlew.bat :app:testDebugUnitTest --tests "com.prolocity.patchtracker.data.SyncPayloadTest"`
Expected: PASS, every test in the class.

- [x] **Step 5: Commit** (with Task 4)

```bash
git add app/src/main/java/com/prolocity/patchtracker/AppSettings.kt \
  app/src/main/java/com/prolocity/patchtracker/data/SyncPayload.kt \
  app/src/test/java/com/prolocity/patchtracker/data/SyncPayloadTest.kt
git commit -m "feat(android): send reporter divisions and cap them at ten"
```

---

### Task 6: Android settings field and session-screen wiring

**Files:**
- Modify: `app/src/main/java/com/prolocity/patchtracker/ui/components/SettingsDialog.kt` (division field near line 190), `app/src/main/java/com/prolocity/patchtracker/ui/sessions/SessionDetailScreen.kt` (lines 133, 231, 303–317)

**Interfaces:**
- Consumes: `AppSettings.syncReporterDivisions`, `SyncPayload.divisionsProblem`, `SyncPayload.build(reporterDivisions = …)`.

- [x] **Step 1: Replace the settings field** (landed with Task 5 so the app compiles)

One field, `label = { Text("Your divisions") }`, `placeholder = { Text("012, 034") }`, filtering on change with `entered.filter { it.isDigit() || it == ',' || it == ' ' }.take(60)`, then `settings.syncReporterDivisions = cleaned.split(',').map { it.trim() }.filter { it.isNotEmpty() }`. The footer text names the cap and the fallback rule ("Up to 10 … a division here fills in an award logged without one; with several, awards are never guessed").

- [x] **Step 2: Wire the session screen**

`SyncPayload.build(..., reporterDivisions = settings.syncReporterDivisions, …)`; `val divisionsProblem = SyncPayload.divisionsProblem(settings.syncReporterDivisions)`; Sync's `enabled` includes `divisionsProblem == null`; the problems list uses `divisionsProblem`; the "Reporting as" line joins `settings.syncReporterDivisions.joinToString(", ")`.

- [x] **Step 3: Compile and run the unit tests**

Run: `./gradlew.bat :app:compileDebugKotlin && ./gradlew.bat :app:testDebugUnitTest`
Expected: both succeed.

- [ ] **Step 4: Verify on the tablet**

`adb install -r app/build/outputs/apk/debug/app-debug.apk`, then Settings → type `012, 034, 056` (the identity line on a finalized session reads `Reporting as Dana (#12345) · 012, 034, 056`, Sync stays enabled), then `012, 0` (red reason, Sync disabled), then eleven codes (the cap reason).

Verified on the tablet (R52W80B4CEJ): the upgraded phone opened on `684` (its old `sync_reporter_division`), accepted `012,034,056`, and reopened as `012, 034, 056`. Not yet reached: the identity line and the red reasons — the tablet has no finalized session with a waiting upload.

- [x] **Step 5: Commit**

```bash
git add app/src/main/java/com/prolocity/patchtracker/ui/components/SettingsDialog.kt \
  app/src/main/java/com/prolocity/patchtracker/ui/sessions/SessionDetailScreen.kt
git commit -m "feat(android): one field for several divisions in League Reporting"
```

---

### Task 7: Android warns before exporting a session with undivisioned awards

**Files:**
- Modify: `app/src/main/java/com/prolocity/patchtracker/ui/sessions/SessionDetailScreen.kt` (Export Backup button, near line 195)
- Test: `app/src/test/java/com/prolocity/patchtracker/data/SyncPayloadTest.kt` (the `undivisionedAwards` test from Task 5)

**Interfaces:**
- Consumes: `sessionLines` (already in the screen) and `SyncPayload.undivisionedAwards`.

- [x] **Step 1: Gate the export**

In the Export Backup `onClick`, when the export is allowed: launch immediately when `SyncPayload.undivisionedAwards(sessionLines).isEmpty()`, otherwise set `showDivisionWarning = true`. Add `var showDivisionWarning by remember { mutableStateOf(false) }` and, after the existing dialogs:

```kotlin
    if (showDivisionWarning) {
        ConfirmDialog(
            title = "Export this session?",
            text = buildString {
                val missing = SyncPayload.undivisionedAwards(sessionLines)
                append(
                    if (missing.size == 1) "1 award has no division"
                    else "${missing.size} awards have no division"
                )
                append(". Exporting finalizes and locks this session, so this is the last chance " +
                    "to add one.\n\n")
                missing.forEach { append("• ").append(it).append('\n') }
            },
            onConfirm = { showDivisionWarning = false; exportLauncher.launch(...) },
            onDismiss = { showDivisionWarning = false }
        )
    }
```

- [x] **Step 2: Compile**

Run: `./gradlew.bat :app:compileDebugKotlin`
Expected: success.

- [ ] **Step 3: Verify on the tablet**

Export a session whose awards all have divisions (no prompt), then one with a patched award set to no division (the dialog lists `player · patch · date`, Cancel returns, Export anyway exports and locks as before).

The tablet has no finalized session with awards, so the dialog itself is unverified on a device; the warning's text is pinned by `undivisionedAwards`'s unit test and the compile.

- [x] **Step 4: Commit**

```bash
git add app/src/main/java/com/prolocity/patchtracker/ui/sessions/SessionDetailScreen.kt
git commit -m "feat(android): warn before exporting an award with no division"
```

---

### Task 8: iOS settings store a list of divisions

**Files:**
- Modify: `ios/PatchTracker/Data/SyncSettings.swift`

**Interfaces:**
- Produces: `static var reporterDivisions: [String]` (getter: comma-split of `league_report_reporter_divisions`, trimmed, empties dropped, falling back to the legacy `league_report_reporter_division` as a one-item list; setter: trimmed, non-empty, joined by `","`). The singular `reporterDivision` property is removed; the old key stays only for the legacy read.

- [x] **Step 1: Replace the property** as described, keeping `reporterDivisionKey` private for the legacy read.
- [x] **Step 2: Syntax-check**

Run: `swiftc -parse ios/PatchTracker/Data/SyncSettings.swift`
Expected: no diagnostics.

- [x] **Step 3: Commit** (with Task 9)

---

### Task 9: iOS payload sends `divisions`, caps at 10, and lists undivisioned awards

**Files:**
- Modify: `ios/PatchTracker/Data/SyncPayload.swift`
- Test: `ios/PatchTrackerTests/SyncTests.swift`

**Interfaces:**
- Produces: `SyncPayload.maxDivisions = 10`; `SyncPayload.divisionsProblem(_ divisions: [String]) -> String?` (messages as on Android); `SyncPayload.undivisionedAwards(_ awards: [SyncAward]) -> [String]` (it takes the flattened awards, not the session: that keeps it testable without a SwiftData `ModelContainer`, which no iOS unit test builds — the session screen passes `SyncPayload.awards(for: session)`); `SyncReporter(name:playerNumber:divisions: [String]?, division: String?)`; `makeBody(..., reporterDivisions: [String] = [], ...)`.

- [x] **Step 1: Write the failing tests**

`testDivisionsTravelAsAnArray`, `testLegacyDivisionIsSentOnlyForOne`, `testDivisionListMustBeTenOrFewerAndThreeDigits`, `testUndivisionedAwardsListTheNumberPatchAndDay` — mirror the Android assertions against `makeBody` and `undivisionedAwards`.

- [ ] **Step 2: Run** — iOS cannot build on this machine; the failing run is `ios-ci`'s. Locally, `swiftc -parse` only.
- [x] **Step 3: Implement**, replacing `divisionProblem` with `divisionsProblem` everywhere in the app.
- [x] **Step 4: Syntax-check** `swiftc -parse` on the three touched files.
- [x] **Step 5: Commit** (with Task 8)

```bash
git add ios/PatchTracker/Data/SyncSettings.swift ios/PatchTracker/Data/SyncPayload.swift \
  ios/PatchTrackerTests/SyncTests.swift
git commit -m "feat(ios): send reporter divisions and cap them at ten"
```

---

### Task 10: iOS settings field, session wiring and the export warning

**Files:**
- Modify: `ios/PatchTracker/UI/Components/SyncSettingsView.swift`, `ios/PatchTracker/UI/Sessions/SessionDetailView.swift`, `ios/PatchTrackerUITests/ReporterNameUITests.swift`

**Interfaces:**
- Consumes: `SyncSettings.reporterDivisions`, `SyncPayload.divisionsProblem`, `SyncPayload.undivisionedAwards(for:)`.

- [x] **Step 1: Settings** — one `TextField("012, 034", text: $reporterDivisions)` (state seeded from `SyncSettings.reporterDivisions.joined(separator: ", ")`, filtered to digits/commas/spaces on change, `reporterDivisionsField` for the UI test), footer naming the cap and the fallback, Done splits and stores.
- [x] **Step 2: Session screen** — `reporterProblems` gains `SyncPayload.divisionsProblem(SyncSettings.reporterDivisions)`; the "Reporting as" label joins `SyncSettings.reporterDivisions.joined(separator: ", ")`; `beginExport` shows a new `showingDivisionWarning` alert ("Export this session?" / "*N* awards have no division … Cancel / Export anyway") only when the awards have no division, and `presentExporter` is split out so both paths export the same way.
- [x] **Step 3: UI test** — add `reporterDivisionsField` and a case that types `012, 0` and asserts the reason appears and Sync is disabled, then `012, 034` clears it.
- [ ] **Step 4: Verify** — `swiftc -parse` locally (clean), then push and let `ios-ci` build and run both test targets. Not run: the branch is not pushed.
- [x] **Step 5: Commit**

---

### Task 11: Docs

**Files:**
- Modify: `FEATURES.md` (Syncing to the league report, Settings), `web/apps-script/README.md` (already Task 3), `docs/superpowers/specs/2026-12-04-multi-division-reporter-design.md` (the goal line becomes "up to 10", not "no arbitrary cap"), `PROGRESS.md`, `NOTES.md`

- [ ] **Step 1:** Update FEATURES.md's "Your division" wording to "Your divisions" (up to 10, comma-separated), the fallback rule, the before-export warning and the `DivisionFixes` tab; `last updated` moves, `Version` does not.
- [ ] **Step 2:** Change the design's goal to "up to 10" and move it out of the anti-goals.
- [ ] **Step 3:** Append PROGRESS/NOTES entries for the change; commit with the code.

---

## Self-review

- **Spec coverage:** wire format and validation → Task 1; fallback table → Task 1; echo → Task 1; `DivisionFixes` → Task 2; readme/fixture/client contract → Task 3; phone settings + payload + warning + UI → Tasks 4–7 (Android) and 8–10 (iOS); docs → Task 11. The spec's "no arbitrary cap" line is corrected in Task 11 by the operator's new 10-division limit, which is the only spec change this plan makes.
- **Step scan:** each step names the file, the test names and their assertions, or the command and its expected output; bodies are left to the implementer except where the exact message text is a contract (the two red reasons, which the tests pin).
- **Type consistency:** `syncReporterDivisions`/`reporterDivisions`/`divisionsProblem`/`undivisionedAwards`/`MAX_DIVISIONS`/`maxDivisions` are used with the same names in every task that mentions them.
- **Review Focus:** each of the five lines has a test in Tasks 1, 2, 5, 9 or 10.
- **Proportion:** the plan carries the signatures, values and copy; the bodies are left to the implementer.
