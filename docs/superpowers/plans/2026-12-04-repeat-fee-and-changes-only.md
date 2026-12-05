# Repeat Fee and Only Syncing Changes — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Charge $1 for a repeat patch (a repeat is recorded but cannot be marked Awarded until the rep records that the $1 was collected, and the mark rides in the league sheet), and make a repeat sync with nothing edited send nothing.

**Architecture:** One `feePaid` column on the sheet's `Lines` and one Room 16 → 17 migration adding `repeatFeePaid` and `syncedAt` to `PatchAwardLine`; the Repeat rule moves into a pure helper on each phone; the fee gates the form's Awarded choice and the list's Mark Fulfilled; the `syncedAt` marks gate the League Report button; both restores carry the fee mark back from the sheet.

**Tech Stack:** Apps Script (V8, `Code.gs` + Node sandbox in `harness.js`), Kotlin/Compose/Room, Swift/SwiftUI/SwiftData.

**Spec:**
- `docs/superpowers/specs/2026-12-04-repeat-fee-design.md`
- `docs/superpowers/specs/2026-12-04-unsynced-changes-only-design.md`

## Global Constraints

- The Repeat rule does not change: key `(playerId, patchTypeId, sessionId, division)`, every line after the first, sorted `(dateEarned, eventId, lineId)`, carried-over owed lines excluded.
- A repeat cannot be marked Awarded unless `repeatFeePaid` is set; a raffle-opted repeat needs no $1; an unpaid repeat is saved as **Owed** and stays editable.
- A full-session upload still replaces that rep's rows; a repeat sync with nothing edited sends nothing; only a **successful** before-finalize upload marks lines synced.
- `Lines` gains `feePaid` immediately after `optedForRaffle`, so `lineIndex` and `rowKey` keep their columns. `schema` stays `1`, a POST with no `action` stays today's upload, and the upload response is unchanged.
- The token travels in the JSON body only — never in a URL, a query string or a log line.
- The real league sheet must never be touched: every end-to-end check runs against a scratch copy of the sheet and its own deployment.
- Android: exactly one `MIGRATION_16_17` (never `fallbackToDestructiveMigration`), with a `MigrationTestHelper` test beside the existing ones.
- No release bump: `FEATURES.md`'s `last updated` moves, its `Version` does not, and `versionName`/`versionCode`/`MARKETING_VERSION` stay put.
- iOS: `swiftc -parse` locally is the only build check here; `ios-ci` runs on push, and this branch is pushed only when the owner authorizes it that turn.
- Restore only **adds** sessions whose `syncId` the phone lacks, a second restore adds nothing, an owed line repeated across sessions is kept only in the newer one, and identity writes fill blank fields only.
- A finalized session is still locked and exported exactly as today; its lines are never re-checked by either new rule.
- Commit at the end of each task, with the repo's `🤖 Generated with Codebuff` / `Co-Authored-By` footer.

## Review Focus

- A repeat saved as Owed, then the player pays and the rep taps Mark Fulfilled without collecting the $1 — must refuse with "Collect the $1 before awarding this patch." Pinned by `RepeatRulesTest` / `RepeatRulesTests` and the click wiring in Task 2.
- A repeat restored from a report written before the fee deployment must count as **paid**, so it can still be awarded. Pinned by `RestorePlanTest` (Task 4) and `RestorePlanTests` (Task 5).
- A repeat spanning two entries, or a second identical line in one entry, must show the checkbox and block Awarded; a different patch type must never show it. Pinned by `RepeatRulesTest` / `RepeatRulesTests` in Task 2.
- A repeat opted for the raffle must not ask for the $1, and switching it back to Awarded must. Pinned by `RepeatRulesTest` / `RepeatRulesTests` in Task 2.
- A repeat sync after an edit must send the session again, and one with nothing edited must send nothing. Pinned by `SyncGateTest` (Task 3) and `SyncGateTests` (Task 3).
- An upload against a `Lines` tab created before `feePaid` must still write every other column and add the new one by name. Pinned by the `Lines` tests in Task 1.

---

### Task 1: The `feePaid` column and the shared Room 16 → 17 migration

**Files:**
- Modify: `web/apps-script/Code.gs` (`HEADERS.lines` ~43–50, `storeUpload_`'s line writer, `handlePull_`'s line reader, new `ensureLinesFeePaid_` beside `ensureDeviceColumns_`)
- Test: `web/apps-script/Code.test.js`
- Modify: `web/apps-script/verify-clients.js` (the pull contract keys)
- Modify: `web/apps-script/README.md` (the `Lines` row, the pull response)
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/PatchAwardLine.kt`
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/PatchAwardLineDetails.kt` (both fields — the upload body and the list read the joined projection, not the entity)
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/PatchAwardDao.kt` (both join selects gain `l.repeatFeePaid AS repeatFeePaid` and `l.syncedAt AS syncedAt`)
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/Migrations.kt` (`MIGRATION_16_17` after `MIGRATION_15_16`, ~124)
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/AppDatabase.kt` (`version = 17`, ~15; the migration list, ~57)
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/SyncPayload.kt` (the per-line awards builder)
- Test: `app/src/test/java/com/prolocity/patchtracker/data/SyncPayloadTest.kt`
- Test: `app/src/androidTest/java/com/prolocity/patchtracker/data/Migration16To17Test.kt` (create)
- Modify: `ios/PatchTracker/Data/Models/PatchAwardLine.swift`
- Modify: `ios/PatchTracker/Data/SyncPayload.swift`
- Test: `ios/PatchTrackerTests/SyncTests.swift`

**Interfaces:**
- Produces: `Lines` header `feePaid` immediately after `optedForRaffle`; `storeUpload_` writes `0`/`1` per line by header name and creates the header on a tab that predates it (`ensureLinesFeePaid_`); `handlePull_` returns `feePaid` per line when the header exists and omits the key when it does not.
- Produces: Android `PatchAwardLine.syncedAt: Long? = null` (epoch millis) and `PatchAwardLine.repeatFeePaid: Boolean = false`; `MIGRATION_16_17` adds `syncedAt INTEGER` (null) and `repeatFeePaid INTEGER NOT NULL DEFAULT 0`; `AppDatabase` is version 17.
- Produces: `PatchAwardLineDetails.repeatFeePaid: Boolean` and `PatchAwardLineDetails.syncedAt: Long?`, selected in both `getAllLineDetails` and `getLineDetailsForSession`.
- Produces: iOS `PatchAwardLine.syncedAt: Date?` and `PatchAwardLine.repeatFeePaid: Bool = false` (SwiftData adds both to existing rows with their defaults — no migration plan).
- Produces: each upload line carries `feePaid: Bool` (both phones); `syncedAt` never leaves the phone.

- [ ] **Step 1: Write the failing server tests**

```js
test('an upload writes feePaid and a pull returns it', () => {
  const env = makeSandbox();
  env.initSheet();
  const token = env.addRep('Dana');
  const paid = fixture(env, {
    token,
    awards: [
      { patchName: 'Mini Slam', awardedAtTime: true, feePaid: true },
      { patchName: 'Mini Slam', awardedAtTime: false, feePaid: false }
    ]
  });
  assert.strictEqual(post(env, paid).ok, true, 'the upload is accepted');
  const pulled = post(env, { schema: 1, token, action: 'pull' });
  assert.strictEqual(pulled.ok, true, JSON.stringify(pulled));
  assert.deepStrictEqual(pulled.lines.map((line) => line.feePaid), [true, false]);
});

test('an upload from a phone that sends no feePaid stores false', () => {
  const env = makeSandbox();
  env.initSheet();
  const token = env.addRep('Dana');
  assert.strictEqual(post(env, fixture(env, { token })).ok, true);
  const pulled = post(env, { schema: 1, token, action: 'pull' });
  assert.deepStrictEqual(pulled.lines.map((line) => line.feePaid), [false, false, false, false]);
});

test('a Lines tab created before feePaid gets it by name, not in the wrong column', () => {
  const env = makeSandbox();
  env.initSheet();
  const token = env.addRep('Dana');
  env.stripLineHeader('feePaid'); // helper: deletes that header cell and its cells, like an old tab
  assert.strictEqual(post(env, fixture(env, { token, awards: [
    { patchName: 'Mini Slam', awardedAtTime: true, feePaid: true }
  ] })).ok, true);
  const header = rowsOf(env, 'Lines')[0];
  assert.strictEqual(header[header.indexOf('optedForRaffle') + 1], 'feePaid');
  assert.strictEqual(header.indexOf('lineIndex'), header.indexOf('feePaid') + 1);
});
```

The fixture comes from `fixture(env, overrides)` — `env.FIXTURE_JSON` with the overrides merged, exactly as the existing tests build a payload. `stripLineHeader` is a new sandbox helper; if `env` already exposes one, reuse it.

- [ ] **Step 2: Run to verify it fails**

Run: `node web/apps-script/Code.test.js`
Expected: FAIL — `feePaid` is `undefined` in the pulled line.

- [ ] **Step 3: Implement the header, the upload write and the pull read in `web/apps-script/Code.gs`**

Add `'feePaid'` to `HEADERS.lines` between `'optedForRaffle'` and `'lineIndex'`. Add `ensureLinesFeePaid_(sheet)` beside `ensureDeviceColumns_`: when the `Lines` header row lacks `feePaid`, insert a cell after `optedForRaffle` and a blank one in every line row (the `ensureDeviceColumns_` pattern). `storeUpload_` writes `line.feePaid ? 1 : 0` at the `HEADERS.lines.indexOf('feePaid') + 1` column of each line row. `handlePull_` reads the header once; when it exists, each line's JSON gains `feePaid: raw[row][feeIndex] === true || String(raw[row][feeIndex]).toLowerCase() === 'true'`; when it does not, the key is left out.

- [ ] **Step 4: Add the pull contract key and run both server checks**

Add `feePaid` to the line keys in `verify-clients.js`'s pull check (and the `Lines` contract if it lists headers), then:

Run: `node web/apps-script/Code.test.js && node web/apps-script/verify-clients.js`
Expected: PASS — the previous counts plus the three new tests, and every verify check green.

- [ ] **Step 5: Write the failing Android tests**

`SyncPayloadTest.kt` — reuse that file's existing event/session/reporter fixtures, and build the two lines through `PatchAwardLineDetails`, which is what `SyncPayload.build` already takes:

```kotlin
@Test
fun `the upload body carries each line's fee mark`() {
    val event = PatchAwardEvent(
        id = 1, playerId = 7, sessionId = 3, division = "012",
        dateEarned = LocalDate.of(2026, 12, 1)
    )
    val lines = listOf(
        details(lineId = 1, awardedAtTime = true, repeatFeePaid = true),
        details(lineId = 2, awardedAtTime = false, repeatFeePaid = false)
    )
    val body = SyncPayload.build(event, lines, syncId = "sync-1", /* the file's existing arguments */)
    assertTrue(body.contains("\"feePaid\":true"))
    assertTrue(body.contains("\"feePaid\":false"))
}
```

`details(...)` builds a `PatchAwardLineDetails` the way the file's other fixtures already do.

`Migration16To17Test.kt` (new, mirroring `Migration16To17Test`'s structure from `Migration15To16Test`: the same event/player/session/patch-type inserts, plus one award line):

```kotlin
@RunWith(AndroidJUnit4::class)
class Migration16To17Test {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java.canonicalName,
        FrameworkSQLiteOpenHelperFactory()
    )

    @Test
    fun addsBothColumnsAndKeepsOldValues() {
        val db = helper.createDatabase(TEST_DB, 16)
        // The same fixture rows Migration15To16Test inserts, plus one patch_award_lines row
        // (id 1, eventId 1, patchTypeId 1, awardedAtTime 1, fulfilledDate NULL, optedForRaffle 0).
        db.close()

        val migrated = helper.runMigrationsAndValidate(TEST_DB, 17, true, MIGRATION_16_17)
        migrated.query(
            "SELECT syncedAt, repeatFeePaid, awardedAtTime FROM patch_award_lines WHERE id = 1"
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue("syncedAt starts null", cursor.isNull(0))
            assertEquals("repeatFeePaid starts 0", 0, cursor.getInt(1))
            assertEquals("the old value is kept", 1, cursor.getInt(2))
        }
    }
}
```

- [ ] **Step 6: Run to verify they fail**

Run: `./gradlew.bat :app:testDebugUnitTest` (JAVA_HOME=/c/Program Files/Zulu/zulu-17) and `./gradlew.bat :app:connectedAndroidTest`
Expected: FAIL to compile — `repeatFeePaid`/`syncedAt` and `MIGRATION_16_17` do not exist.

- [ ] **Step 7: Implement the fields, the migration and the payload**

Add to `PatchAwardLine`: `val syncedAt: Long? = null` (doc-comment: the last successful before-finalize upload's moment, epoch millis; cleared by every edit) and `val repeatFeePaid: Boolean = false` (doc-comment: the rep recorded the repeat's $1). In `Migrations.kt`:

```kotlin
val MIGRATION_16_17 = object : Migration(16, 17) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE patch_award_lines ADD COLUMN syncedAt INTEGER")
        db.execSQL("ALTER TABLE patch_award_lines ADD COLUMN repeatFeePaid INTEGER NOT NULL DEFAULT 0")
    }
}
```

`AppDatabase` becomes `version = 17` and lists `MIGRATION_16_17`. Both DAO selects gain the two columns and `PatchAwardLineDetails` gains the two fields. `SyncPayload`'s per-line awards builder adds `"feePaid" to line.repeatFeePaid`.

- [ ] **Step 8: Run to verify they pass**

Run: `./gradlew.bat :app:testDebugUnitTest && ./gradlew.bat :app:connectedAndroidTest`
Expected: PASS — the new JVM test, the migration test, and every existing test.

- [ ] **Step 9: Write the failing iOS test**

In `SyncTests.swift`, add to the payload test group (reuse its existing fixtures):

```swift
func testBodyCarriesEachLinesFeeMark() throws {
    // Build the same fixture awards the existing payload tests use, with the second patch's
    // `feePaid` true (the `patch(...)` helper gains a `feePaid` parameter).
    let encoded = try json(body(awards: [awardWithTwoPatchesTheSecondPaid]))
    let patches = encoded["awards"][0]["patches"] as! [[String: Any]]
    XCTAssertEqual(patches[0]["feePaid"] as? Bool, false)
    XCTAssertEqual(patches[1]["feePaid"] as? Bool, true)
}
```

The pull-side parse (an older report's line counting as paid) belongs to Task 5, where the pull response is mapped.

- [ ] **Step 10: Implement the iOS attributes and the builder, then parse-check**

`PatchAwardLine.swift`: add `var syncedAt: Date?` and `var repeatFeePaid: Bool = false` (with the doc-comment from the spec), both defaulted in `init`. `SyncPayload.swift`: `SyncPatch` gains `feePaid: Bool` (defaulted in its `init`, encoded with the other fields), and `awards(for:)` writes `feePaid: line.repeatFeePaid`.

Run: `swiftc -parse ios/PatchTracker/Data/Models/PatchAwardLine.swift ios/PatchTracker/Data/SyncPayload.swift ios/PatchTrackerTests/SyncTests.swift`
Expected: clean, no diagnostics.

- [ ] **Step 11: Commit**

```bash
git add web/apps-script app/src/main/java/com/prolocity/patchtracker/data app/src/test app/src/androidTest ios/PatchTracker/Data ios/PatchTrackerTests/SyncTests.swift
git commit -m "feat: record a repeat patch's $1 from the sheet to both phones"
```

---

### Task 2: The repeat-fee gate on both phones

**Files:**
- Create: `app/src/main/java/com/prolocity/patchtracker/data/RepeatRules.kt`
- Modify: `app/src/main/java/com/prolocity/patchtracker/ui/patches/PatchListScreen.kt` (the repeat computation moves onto `RepeatRules`; a "Collect $1" action on unpaid repeats; Mark Fulfilled gated)
- Modify: `app/src/main/java/com/prolocity/patchtracker/ui/patches/PatchEditScreen.kt` (the "$1 collected" checkbox on repeat cards; the Awarded choice disabled while unpaid)
- Modify: `app/src/main/java/com/prolocity/patchtracker/ui/PatchTrackerViewModel.kt` (`markRepeatFeePaid(lineId)`)
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/PatchRepository.kt` (`markRepeatFeePaid(lineId)`)
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/PatchAwardDao.kt` (`UPDATE patch_award_lines SET repeatFeePaid = :paid WHERE id = :id`)
- Test: `app/src/test/java/com/prolocity/patchtracker/data/RepeatRulesTest.kt` (create)
- Create: `ios/PatchTracker/Data/RepeatRules.swift`
- Modify: `ios/PatchTracker/UI/Patches/PatchListView.swift` (the repeat computation moves onto `RepeatRules`; "Collect $1"; Mark Fulfilled gated)
- Modify: `ios/PatchTracker/UI/Patches/PatchEditView.swift` (the checkbox; the Awarded choice disabled)
- Test: `ios/PatchTrackerTests/SyncTests.swift` (`RepeatRulesTests`)

**Interfaces:**
- Consumes: `PatchAwardLine.repeatFeePaid` and `PatchAwardLineDetails` (Task 1); `PatchAwardLineDetails.isCarriedOver`, `dateEarned`, `eventId`, `lineId`, `playerId`, `patchTypeId`, `sessionId`, `division` (existing).
- Produces: Android `object RepeatRules { fun repeatLineIds(lines: List<PatchAwardLineDetails>): Set<Long>; fun draftRepeatIndices(saved: List<PatchAwardLineDetails>, drafts: List<DraftLineKey>, editedEventId: Long?): Set<Int>; fun mayMarkAwarded(repeat: Boolean, repeatFeePaid: Boolean): Boolean = !repeat || repeatFeePaid; const val FEE_REQUIRED = "Collect the $1 before awarding this patch." }` and `data class DraftLineKey(val playerId: Long?, val sessionId: Long?, val division: String?, val patchTypeId: Long?, val dateEarned: LocalDate)`.
- `draftRepeatIndices` **ignores saved lines whose `eventId` equals `editedEventId`** (the event being edited is re-inserted on save, so its own lines are not "other"). Order: a draft is a repeat when an earlier entry — a saved line or an earlier draft — shares its key and sorts before it by `(dateEarned, eventId, lineId)`, with a draft tied on `dateEarned` counting **after** every saved line of that date, and tied drafts (same date) in form order. This is the list's rule extended with drafts; the list stays authoritative after save.
- Produces: `PatchTrackerViewModel.markRepeatFeePaid(lineId: Long)` → `PatchRepository.markRepeatFeePaid(lineId: Long)`, which sets the mark on that line only.
- Produces: iOS `enum RepeatRules { static func repeatLineIDs(in lines: [PatchAwardLine]) -> Set<PersistentIdentifier>; static func draftRepeatIndices(saved: [PatchAwardLine], drafts: [DraftLineKey], editedEventID: PersistentIdentifier?) -> Set<Int>; static func mayMarkAwarded(isRepeat: Bool, repeatFeePaid: Bool) -> Bool; static let feeRequired }` — the iOS list computes repeats over the `PatchAwardLine` models (there is no joined projection on iOS), so the helper keeps that shape. `draftRepeatIndices` ignores saved lines whose event's `persistentModelID` is `editedEventID`, and the same `(dateEarned, eventId, lineId)` ordering (a draft tied on `dateEarned` counts after every saved line of that date) applies.

- [ ] **Step 1: Write the failing `RepeatRulesTest`**

```kotlin
class RepeatRulesTest {
    private fun line(
        id: Long, player: Long = 7, patch: Long = 9, session: Long = 3,
        division: String = "012", dateEarned: LocalDate = LocalDate.of(2026, 12, 1),
        eventId: Long = id, carried: Boolean = false
    ) = PatchAwardLineDetails(
        lineId = id, eventId = eventId, playerId = player, playerName = "Dana",
        playerNumber = "12345", sessionId = session, sessionName = "Fall 2026",
        sessionCreatedDate = if (carried) dateEarned.plusDays(1) else dateEarned.minusDays(5),
        sessionFinalized = false, division = division, dateEarned = dateEarned,
        photoPath = null, patchTypeId = patch, patchName = "Mini Slam",
        patchIconKey = null, patchBadgeText = null, patchImagePath = null,
        awardedAtTime = true, fulfilledDate = null, optedForRaffle = false,
        repeatFeePaid = false
    )

    @Test
    fun `the first award of a patch is free and later ones are repeats`() {
        val first = line(1, dateEarned = LocalDate.of(2026, 12, 1))
        val second = line(2, dateEarned = LocalDate.of(2026, 12, 2))
        val laterEvent = line(3, dateEarned = LocalDate.of(2026, 12, 2), eventId = 9)
        val different = line(4, patch = 10)
        val otherDivision = line(5, division = "034")
        assertEquals(setOf(2L, 3L), RepeatRules.repeatLineIds(listOf(first, second, laterEvent, different, otherDivision)))
    }

    @Test
    fun `a carried owed line is never a repeat`() {
        val first = line(1)
        val carried = line(2, dateEarned = LocalDate.of(2026, 11, 1), carried = true)
        assertEquals(emptySet<Long>(), RepeatRules.repeatLineIds(listOf(first, carried)))
    }

    @Test
    fun `a second identical draft card is a repeat and the first is not`() {
        val key = DraftLineKey(playerId = 7, sessionId = 3, division = "012", patchTypeId = 9, dateEarned = LocalDate.of(2026, 12, 1))
        assertEquals(
            setOf(1),
            RepeatRules.draftRepeatIndices(emptyList(), listOf(key, key), editedEventId = null)
        )
    }

    @Test
    fun `a draft matching a saved line is a repeat, a different patch is not`() {
        val saved = line(1)
        val same = DraftLineKey(7, 3, "012", 9, LocalDate.of(2026, 12, 2))
        val different = DraftLineKey(7, 3, "012", 10, LocalDate.of(2026, 12, 2))
        assertEquals(
            setOf(0),
            RepeatRules.draftRepeatIndices(listOf(saved), listOf(same, different), editedEventId = null)
        )
    }

    @Test
    fun `editing an event's own first award is not a repeat`() {
        val own = line(1, eventId = 5)
        val key = DraftLineKey(7, 3, "012", 9, LocalDate.of(2026, 12, 2))
        assertEquals(
            emptySet<Int>(),
            RepeatRules.draftRepeatIndices(listOf(own), listOf(key), editedEventId = 5)
        )
    }

    @Test
    fun `a saved line on the draft's date counts before the draft, an earlier draft counts too`() {
        val savedSameDate = line(1, dateEarned = LocalDate.of(2026, 12, 1))
        val sameDate = DraftLineKey(7, 3, "012", 9, LocalDate.of(2026, 12, 1))
        assertEquals(
            setOf(0),
            RepeatRules.draftRepeatIndices(listOf(savedSameDate), listOf(sameDate), editedEventId = null),
            "a draft tied on dateEarned comes after the saved line"
        )
        val earlierDraft = DraftLineKey(7, 3, "012", 9, LocalDate.of(2026, 12, 1))
        assertEquals(
            setOf(1),
            RepeatRules.draftRepeatIndices(
                emptyList(),
                listOf(earlierDraft, earlierDraft.copy(dateEarned = LocalDate.of(2026, 12, 3)), editedEventId = null
            )
        )
    }

    @Test
    fun `an unpaid repeat cannot be marked awarded, and a raffle is exempt`() {
        assertFalse(RepeatRules.mayMarkAwarded(repeat = true, repeatFeePaid = false))
        assertTrue(RepeatRules.mayMarkAwarded(repeat = true, repeatFeePaid = true))
        assertTrue(RepeatRules.mayMarkAwarded(repeat = false, repeatFeePaid = false))
    }
}
```

The `drafts` order is form order; a draft with the same `dateEarned` as a saved line counts after it. `optedForRaffle` is exempt through the click wiring (a raffle line is never gated), not through `mayMarkAwarded`. Editing an existing entry passes that entry's id as `editedEventId`, so its own saved lines are not treated as "other" — the card for its first award shows no checkbox and can be awarded, and only a second card of the same patch is a repeat.

- [ ] **Step 2: Run to verify it fails**

Run: `./gradlew.bat :app:testDebugUnitTest --tests '*RepeatRulesTest'`
Expected: FAIL to compile — `RepeatRules`, `DraftLineKey` and `PatchAwardLineDetails.repeatFeePaid` are unresolved until Task 1 lands.

- [ ] **Step 3: Implement `RepeatRules` and move the list's computation onto it**

`repeatLineIds` is `PatchListScreen`'s existing computation moved verbatim (group by `(playerId, patchTypeId, sessionId, division)`, drop `isCarriedOver`, sort by `(dateEarned, eventId, lineId)`, drop(1), map `lineId`). `draftRepeatIndices` first **drops the saved lines whose `eventId == editedEventId`**, then groups the rest by key and walks the drafts in order — a draft is a repeat when an entry sorts before it, meaning: an earlier draft shares its key, or a saved line shares its key and its `(dateEarned, eventId, lineId)` does not sort after the draft's. A draft tied on `dateEarned` with a saved line comes after it. `mayMarkAwarded` is `!repeat || repeatFeePaid`.

- [ ] **Step 4: Wire the Android list and form**

`PatchListScreen`: use `RepeatRules.repeatLineIds(patchAwards)`; on a repeat line whose `repeatFeePaid` is false, show a "Collect $1" `TextButton` (calls `viewModel.markRepeatFeePaid(lineId)`); `onMarkFulfilled` refuses when `!RepeatRules.mayMarkAwarded(repeat, line.repeatFeePaid)` and shows `FEE_REQUIRED` (a snackbar/`ConfirmDialog`-style message already used in the screen). `PatchEditScreen`: on a card whose index is in `RepeatRules.draftRepeatIndices(rawLines.orEmpty(), draftKeys, editedEventId = existing?.id)`, show a "Collected the $1" `Checkbox` bound to the card's `repeatFeePaid`; a repeat card with it false cannot select Awarded (the chip is disabled with `FEE_REQUIRED` as supporting text), and `canSave` ignores the fee so the line saves as Owed. `PatchLineState` gains `repeatFeePaid: Boolean`, loaded from the line and carried into `PatchAwardLine` on save; `PatchTrackerViewModel.markRepeatFeePaid` → `PatchRepository.markRepeatFeePaid` → `PatchAwardDao`.

- [ ] **Step 5: Run to verify they pass**

Run: `./gradlew.bat :app:compileDebugKotlin && ./gradlew.bat :app:testDebugUnitTest`
Expected: PASS — `RepeatRulesTest` and every existing test.

- [ ] **Step 6: Write the failing `RepeatRulesTests` on iOS**

In `SyncTests.swift`, mirror the seven Android cases with the Swift API (`RepeatRules.repeatLineIDs`, `draftRepeatIndices`, `mayMarkAwarded`), asserting the same sets and booleans — including the edited event's own first award being no repeat (passing that event's `persistentModelID` as `editedEventID`) and the `dateEarned` tie-break.

- [ ] **Step 7: Implement `RepeatRules.swift`, move `PatchListView`'s computation onto it and wire the views**

`repeatLineIDs` is `PatchListView.repeatLineIDs` moved verbatim (its `RepeatKey` struct moves with it). `PatchListView`: the gold badge keeps using it, a repeat with `repeatFeePaid == false` shows "Collect $1" (sets `line.repeatFeePaid = true` and saves), and `markFulfilled` refuses with `feeRequired` unless `mayMarkAwarded` passes. `PatchEditView`: a repeat card shows a "Collected the $1" `Toggle`; a repeat card with it off cannot select Awarded. A repeat card is one whose index is in `draftRepeatIndices(saved:drafts:editedEventID:)`, called with `existing?.persistentModelID` — so editing an entry's own first award is never a repeat.

- [ ] **Step 8: Parse-check and commit**

Run: `swiftc -parse ios/PatchTracker/Data/RepeatRules.swift ios/PatchTracker/UI/Patches/PatchListView.swift ios/PatchTracker/UI/Patches/PatchEditView.swift ios/PatchTrackerTests/SyncTests.swift`
Expected: clean, no diagnostics.

```bash
git add app/src/main/java/com/prolocity/patchtracker app/src/test/java/com/prolocity/patchtracker ios/PatchTracker ios/PatchTrackerTests/SyncTests.swift
git commit -m "feat: block awarding a repeat patch until its $1 is collected"
```

---

### Task 3: The synced-changes gate on both phones

**Files:**
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/SyncGate.kt`
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/PatchAwardDao.kt` (the synced marks and the removal rule)
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/PatchRepository.kt` (mark on success, unmark on every edit, and unmark the session's remaining lines on a delete)
- Create: `app/src/androidTest/java/com/prolocity/patchtracker/data/SyncMarksTest.kt` (the removal rule; Room needs the in-memory database)
- Modify: `app/src/main/java/com/prolocity/patchtracker/ui/sessions/SessionDetailScreen.kt` (pass `anyUnsynced`, mark on success)
- Modify: `app/src/test/java/com/prolocity/patchtracker/data/SyncGateTest.kt`
- Modify: `app/src/test/java/com/prolocity/patchtracker/data/SyncPayloadTest.kt` (if it drives the marks)
- Modify: `ios/PatchTracker/Data/SyncGate.swift`
- Create: `ios/PatchTracker/Data/SyncMarks.swift` (the removal rule)
- Modify: `ios/PatchTracker/UI/Sessions/SessionDetailView.swift`
- Modify: `ios/PatchTracker/UI/Patches/PatchListView.swift` (`markFulfilled` and "Collect $1" clear the mark)
- Modify: `ios/PatchTracker/UI/Patches/PatchEditView.swift` (the save replaces the event's lines, which start unsynced)
- Test: `ios/PatchTrackerTests/SyncTests.swift` (`SyncGateTests`)

**Interfaces:**
- Consumes: `PatchAwardLine.syncedAt` (Task 1); `PatchAwardLine.repeatFeePaid` (Task 1/2); `SyncGate.of` / `SyncGateState` and `maySendOpenBody` (existing); `SessionSyncState` (existing).
- Produces: Android `SyncGate.of(finalized: Boolean, lineCount: Int, uploadedBefore: Boolean, anyUnsynced: Boolean, hasPendingUpload: Boolean): SyncGateState` — finalized unchanged; an open session is READY when `anyUnsynced`, or when `lineCount == 0 && uploadedBefore`; `HIDDEN` when `lineCount == 0 && !uploadedBefore`; otherwise `NOTHING_TO_SYNC`.
- Produces: `PatchAwardDao.markSyncedForSession(sessionId, at)`, `markUnsyncedLine(lineId)`, `markUnsyncedSessionExceptEvent(sessionId, eventId)`; `PatchRepository.markSessionSynced(sessionId, at)` and `deletePatchAwardEvent(event)`, which unmarks the session's remaining lines **before** the delete.
- Produces: iOS `SyncGate.of(finalized:lineCount:uploadedBefore:anyUnsynced:hasPendingUpload:)` with the same table; `SessionDetailView` marks `line.syncedAt = .now` for each line after a successful before-finalize upload; `SyncMarks.markSessionUnsynced(except:in:)` unmarks the session's remaining lines before a delete.

- [ ] **Step 1: Write the failing Android `SyncGateTest` cases**

```kotlin
@Test
fun `an open session with an unsynced line is ready`() {
    assertEquals(SyncGateState.READY, SyncGate.of(finalized = false, lineCount = 2, uploadedBefore = true, anyUnsynced = true, hasPendingUpload = false))
}

@Test
fun `an open session with every line synced has nothing to sync`() {
    assertEquals(SyncGateState.NOTHING_TO_SYNC, SyncGate.of(finalized = false, lineCount = 2, uploadedBefore = true, anyUnsynced = false, hasPendingUpload = false))
}

@Test
fun `an empty session never uploaded is hidden and an uploaded one can clear`() {
    assertEquals(SyncGateState.HIDDEN, SyncGate.of(finalized = false, lineCount = 0, uploadedBefore = false, anyUnsynced = false, hasPendingUpload = false))
    assertEquals(SyncGateState.READY, SyncGate.of(finalized = false, lineCount = 0, uploadedBefore = true, anyUnsynced = false, hasPendingUpload = false))
}
```

Every existing `SyncGateTest` call gains the new argument; the finalized cases keep their expectations.

- [ ] **Step 2: Run to verify it fails**

Run: `./gradlew.bat :app:testDebugUnitTest --tests '*SyncGateTest'`
Expected: FAIL to compile — `anyUnsynced` is not a parameter.

- [ ] **Step 3: Implement the gate, the DAO marks and the repository helpers**

`SyncGate.of` as in the Interfaces block (the finalized branch is unchanged). `PatchAwardDao` gains the three statements (the `syncedAt = :at` write uses the event-to-session subquery; the unmark writes set `syncedAt = NULL` by line id, and for a session's events except the one being deleted). `PatchRepository`: `markSessionSynced(sessionId, at = System.currentTimeMillis())`, `deletePatchAwardEvent(event)` unmarks the session's remaining lines before the delete, and `markLineFulfilled`/`markRepeatFeePaid` also call `markUnsyncedLine(lineId)`; `addPatchAwardEvent`/`updatePatchAwardEvent` need no explicit clear (their lines are inserted with a null `syncedAt`), but the session's **other** lines are untouched, so an edit clears only the edited event's lines — the mark survives on the rest, and the gate's session-level "any unsynced" covers it.

- [ ] **Step 4: Wire `SessionDetailScreen` and run**

`SessionDetailScreen`: load the session's lines (the live body already does) and pass `anyUnsynced = lines.any { it.syncedAt == null }`; after a successful before-finalize upload (and only there) call `viewModel.markSessionSynced(session.id)`; the finalized branch is untouched.

Run: `./gradlew.bat :app:compileDebugKotlin && ./gradlew.bat :app:testDebugUnitTest`
Expected: PASS — the new gate cases and every existing test.

- [ ] **Step 5: Write the failing iOS `SyncGateTests` cases**

Mirror the three Android cases with `SyncGate.of(finalized:lineCount:uploadedBefore:anyUnsynced:hasPendingUpload:)`; every existing call gains the argument. Add `SyncMarksTests` for the removal rule (`SyncMarks.eventsToUnmark(except:)`), built from plain, uninserted models — no store.

- [ ] **Step 6: Implement the iOS gate, the marking and the edits, then parse-check**

`SyncGate.swift`: the new parameter and the table. `SessionDetailView`: `syncLive`'s success sets each line's `syncedAt = .now` and saves; the screen computes `anyUnsynced` from the session's lines. `SyncMarks.swift`: `markSessionUnsynced(except:in:)`, called by `PatchListView.delete` and `PatchEditView.deleteEvent` before the delete. `PatchListView`'s `markFulfilled` and "Collect $1", and `PatchEditView`'s save, replace/re-save their lines so the marks clear (the edit view re-creates the event's lines, exactly like the Android `setLines` convention — verify the file's current save and keep its shape).

Run: `swiftc -parse ios/PatchTracker/Data/SyncGate.swift ios/PatchTracker/UI/Sessions/SessionDetailView.swift ios/PatchTracker/UI/Patches/PatchListView.swift ios/PatchTracker/UI/Patches/PatchEditView.swift ios/PatchTrackerTests/SyncTests.swift`
Expected: clean, no diagnostics.

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/prolocity/patchtracker app/src/test/java/com/prolocity/patchtracker ios/PatchTracker ios/PatchTrackerTests/SyncTests.swift
git commit -m "feat: send a session's changes only, and mark them synced on success"
```

---

### Task 4: The Android restore carries the fee mark

**Files:**
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/SyncClient.kt` (`PullResponse`'s line mapping)
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/RestorePlan.kt` (`RestoredLine`, `RestorePlan.of`)
- Modify: `app/src/main/java/com/prolocity/patchtracker/data/PatchRepository.kt` (`restoreSessions`' line insert)
- Test: `app/src/test/java/com/prolocity/patchtracker/data/RestorePlanTest.kt`

**Interfaces:**
- Consumes: `PatchAwardLine.repeatFeePaid` (Task 1); `PullResponse`/`PullResult` and `RestorePlan.of(json:existingSyncIds:)` (existing).
- Produces: Android has no typed pull model — `RestorePlan.of` parses the sheet's lines, and `RestoredLine` gains `repeatFeePaid: Boolean`, read as `feePaid` with `?? true` (a report written before the fee deployment restores as paid); `restoreSessions` inserts `repeatFeePaid = line.repeatFeePaid` and leaves `syncedAt` null.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test
fun aRestoredLineCarriesItsFeeMark() {
    val withFee = """
        {"ok":true,"reporterName":"Dana","reporterPlayerNumber":"12345","reporterDivisions":[],
         "sessions":[{"syncId":"s-fee","name":"Fall 2026","createdDate":"2026-11-01","exportedAt":"2026-11-15","uploadedAt":"","lineCount":2}],
         "lines":[
           {"syncId":"s-fee","playerNumber":"12345","division":"012","dateEarned":"2026-11-02","patchName":"Mini Slam","awardedAtTime":true,"fulfilledDate":null,"optedForRaffle":false,"feePaid":true},
           {"syncId":"s-fee","playerNumber":"12345","division":"012","dateEarned":"2026-11-02","patchName":"8-Ball on the Break","awardedAtTime":true,"fulfilledDate":null,"optedForRaffle":false,"feePaid":false}
         ]}
    """.trimIndent()
    val lines = RestorePlan.of(withFee, emptySet())!!.sessions.single().awards.single().lines
    val byName = lines.associateBy { it.patchName }
    assertTrue(byName.getValue("Mini Slam").repeatFeePaid)
    assertFalse(byName.getValue("8-Ball on the Break").repeatFeePaid)
}

@Test
fun aLineWithoutAFeeMarkCountsAsPaid() {
    val lines = plan.sessions.flatMap { it.awards }.flatMap { it.lines }
    assertTrue(lines.isNotEmpty())
    assertTrue("every line in this fixture predates feePaid", lines.all { it.repeatFeePaid })
}
```

The file's existing `json` fixture has no `feePaid` key on any line, so it pins the missing-key default.

- [ ] **Step 2: Run to verify they fail**

Run: `./gradlew.bat :app:testDebugUnitTest --tests '*RestorePlanTest'`
Expected: FAIL to compile — `repeatFeePaid` is unresolved.

- [ ] **Step 3: Implement the parse, the plan and the insert, then run**

`RestoredLine` gains `repeatFeePaid: Boolean = true`, and `RestorePlan.of` copies it as `it.optBoolean("feePaid", true)` from each sheet line. `restoreSessions` inserts `repeatFeePaid = line.repeatFeePaid` (the new line's `syncedAt` stays null, so a restored session is still syncable).

Run: `./gradlew.bat :app:testDebugUnitTest`
Expected: PASS — the new cases and every existing test.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/prolocity/patchtracker/data app/src/test/java/com/prolocity/patchtracker/data
git commit -m "feat: bring a repeat's fee mark back on a restored Android phone"
```

---

### Task 5: The iOS restore carries the fee mark

**Files:**
- Modify: `ios/PatchTracker/Data/RestorePlan.swift` (`RestoredLine`, `RestorePlan.of` — iOS has no typed pull model: `pullResponse` only classifies the answer and `of` parses each sheet line, so the missing-key default lives there)
- Modify: `ios/PatchTracker/Data/SessionRestore.swift` (the line insert)
- Test: `ios/PatchTrackerTests/SyncTests.swift` (`RestorePlanTests`)

**Interfaces:**
- Consumes: `PatchAwardLine.repeatFeePaid` (Task 1); `RestorePlan.of(json:existingSyncIds:)` and `SessionRestore` (existing).
- Produces: `RestorePlan.of` reads each sheet line's `feePaid` with `as? Bool ?? true`; `RestoredLine.repeatFeePaid: Bool`; the restore inserts it and leaves `syncedAt` nil.

- [ ] **Step 1: Write the failing tests**

```swift
func testALineWithoutFeePaidComesBackPaid() {
    let lines = plan()?.sessions.flatMap(\.awards).flatMap(\.lines) ?? []
    XCTAssertFalse(lines.isEmpty)
    XCTAssertTrue(lines.allSatisfy(\.repeatFeePaid))
}

func testARestoredLineCarriesItsFeeMark() {
    // One award with "feePaid": true on ``Mini Slam`` and "feePaid": false on
    // ``8-Ball on the Break``, otherwise the file's existing fixture shape.
    let lines = plan(withFee)?.sessions.flatMap(\.awards).flatMap(\.lines) ?? []
    let byName = Dictionary(uniqueKeysWithValues: lines.map { ($0.patchName, $0.repeatFeePaid) })
    XCTAssertEqual(byName["Mini Slam"], true)
    XCTAssertEqual(byName["8-Ball on the Break"], false)
}
```

The file's existing `json` fixture has no `feePaid` key on any line, so it pins the missing-key default.

- [ ] **Step 2: Run to verify they fail**

Run: `swiftc -parse ios/PatchTrackerTests/SyncTests.swift`
Expected: syntax-only, so the plan's `repeatFeePaid` member is **not** shown as unresolved — the honest RED check is `ios-ci`'s build of the test target, which this machine cannot run. Record that, don't claim a local failure.

- [ ] **Step 3: Implement the parse, the plan and the insert**

`RestorePlan`'s `RestoredLine` gains `repeatFeePaid` and `of` copies it as `line["feePaid"] as? Bool ?? true` (every line, first awards included — their value is ignored). `SessionRestore` inserts `repeatFeePaid: line.repeatFeePaid` and passes `syncedAt: nil` explicitly, so a restored line is unsynced.

- [ ] **Step 4: Parse-check and commit**

Run: `swiftc -parse ios/PatchTracker/Data/RestorePlan.swift ios/PatchTracker/Data/SessionRestore.swift ios/PatchTrackerTests/SyncTests.swift`
Expected: clean, no diagnostics.

```bash
git add ios/PatchTracker ios/PatchTrackerTests/SyncTests.swift
git commit -m "feat: bring a repeat's fee mark back on a restored iPhone"
```

---

### Task 6: The docs

**Files:**
- Modify: `FEATURES.md` (the Repeat awards section ~114–149; the Sync tab's section; `last updated` only)
- Modify: `README.md` (the sheet's `Lines` columns, the pull's response shape)
- Modify: `docs/league-operator-setup.md` (the fee workflow, the nightly sync, the restore)
- Modify: `PROGRESS.md`, `NOTES.md` (one entry each for both changes and their rulings)
- Modify: `web/apps-script/README.md` (if Task 1's row left anything out)

**Interfaces:**
- Consumes: everything above; no code.

- [ ] **Step 1: FEATURES.md**

In **Repeat awards**: the first award of a patch type in a session and division is free; each repeat costs the $1, the rep marks it collected, and the patch is only handed over (Awarded) once it is — a repeat recorded before the player pays stays Owed, and a repeat opted for the Mini Mania raffle pays nothing. In the Sync tab's section: **any** session's Sync now sends only what changed since the last successful sync, and the button says "Nothing to sync" when nothing has. `last updated` moves; `Version` does not.

- [ ] **Step 2: README.md and the operator guide**

README's `Lines` columns gain `feePaid` (after `optedForRaffle`), and the pull's line shape gains it. The operator guide: ask reps to collect the $1 for a repeat before marking it handed over; Void and division fixes still belong to the final upload; a nightly Sync sends only the changes; a repeat's fee mark comes back on a restored phone, and a repeat restored from an older report counts as paid.

- [ ] **Step 3: PROGRESS.md and NOTES.md**

PROGRESS: one paragraph for the repeat fee and one for the changes-only sync, each with its verified checks and the tablet run. NOTES: the fee's rulings (a repeat is recorded but Awarded waits for the mark; a raffle repeat is exempt; the mark survives the status change; a deleted earlier line never refunds) and the sync's rulings (per-line marks, cleared by every edit; a pre-deployment report restores repeats as paid; the marker still guards the empty clear).

- [ ] **Step 4: Commit**

```bash
git add FEATURES.md README.md docs/league-operator-setup.md PROGRESS.md NOTES.md web/apps-script/README.md
git commit -m "docs: repeat fee and only syncing what changed"
```
