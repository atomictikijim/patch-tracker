/**
 * Contract check for the two phone clients, runnable in plain Node with no Google account:
 *
 *   node web/apps-script/verify-clients.js
 *
 * `Code.test.js` proves the endpoint's own behaviour against a hand-built fixture. This proves the
 * *clients*: `fixtures/android-payload.json` and `fixtures/ios-payload.json` are dumps from the
 * shipping serializers, not retyped here, so a field renamed on either phone fails here instead of
 * failing silently in a rep's spreadsheet.
 *
 *   - android-payload.json — written by `SyncPayload.build` in the Android app
 *     (`:app:testDebugUnitTest` against a throwaway test that was deleted after the dump).
 *   - ios-payload.json — written by `SyncPayload.makeBody` + `SyncPayload.awards(for:)` compiled
 *     straight from `ios/PatchTracker/Data/SyncPayload.swift` with swiftc. The two version fields
 *     are passed explicitly there because a scratch build has no `Bundle.main` Info.plist; every
 *     other byte comes from the shipping builder.
 *
 * Both dumps deliberately cover the awkward cases: a padded player number, a no-division award, a
 * fulfilled (previously owed) patch, a raffle-opted patch, a still-owed patch and a patch two reps
 * both reported.
 */

'use strict';

const fs = require('fs');
const path = require('path');
const assert = require('assert');
const {
  makeSandbox, post, rowsOf, reportRow, totalRow, repTab, priceRow, voidRow
} = require('./harness');

const CONTRACT_KEYS = ['schema', 'syncId', 'platform', 'appVersionName', 'appVersionCode', 'session', 'awards'];
const SESSION_KEYS = ['name', 'createdDate', 'exportedAt'];
const AWARD_KEYS = ['playerNumber', 'division', 'dateEarned', 'patches'];
const PATCH_KEYS = ['name', 'awardedAtTime', 'fulfilledDate', 'optedForRaffle', 'feePaid'];

const results = [];
function check(name, fn) {
  try {
    fn();
    results.push(['ok', name]);
  } catch (err) {
    results.push(['FAIL', name, err && err.message]);
  }
}

function fixture(name) {
  return JSON.parse(fs.readFileSync(path.join(__dirname, 'fixtures', name), 'utf8'));
}

function sortedKeys(object) {
  return Object.keys(object).sort();
}

function duplicatesReported(env) {
  // Real entries carry a rowKey in the last column; the four header/placeholder rows do not.
  return rowsOf(env, 'Duplicates').filter((r) => /^rep-[0-9a-f]{8}\|/.test(String(r[6])));
}

const android = fixture('android-payload.json');
const ios = fixture('ios-payload.json');

// --- 1. What must (and must not) be on the wire ----------------------------------------------

function checkShape(label, payload, platform) {
  check(`${label} payload carries exactly the contract's keys`, () => {
    assert.deepStrictEqual(sortedKeys(payload), CONTRACT_KEYS.slice().sort());
    assert.strictEqual(payload.schema, 1);
    assert.strictEqual(payload.platform, platform);
    assert.strictEqual(typeof payload.syncId, 'string');
    assert.ok(payload.syncId.length > 0, 'syncId is the idempotency key and cannot be blank');
    assert.deepStrictEqual(sortedKeys(payload.session), SESSION_KEYS.slice().sort());
    assert.match(payload.session.createdDate, /^\d{4}-\d{2}-\d{2}$/);
    assert.match(payload.session.exportedAt, /^\d{4}-\d{2}-\d{2}$/);
    assert.ok(payload.awards.length > 0, 'expected at least one award');

    payload.awards.forEach((award, i) => {
      assert.deepStrictEqual(sortedKeys(award), AWARD_KEYS.slice().sort(), `award ${i}`);
      assert.match(award.dateEarned, /^\d{4}-\d{2}-\d{2}$/, `award ${i} date`);
      assert.ok(award.patches.length > 0, `award ${i} has no patches`);
      award.patches.forEach((patch, j) => {
        assert.deepStrictEqual(sortedKeys(patch), PATCH_KEYS.slice().sort(), `award ${i} patch ${j}`);
        assert.strictEqual(typeof patch.awardedAtTime, 'boolean');
        assert.strictEqual(typeof patch.optedForRaffle, 'boolean');
        assert.ok(
          patch.fulfilledDate === null || /^\d{4}-\d{2}-\d{2}$/.test(patch.fulfilledDate),
          `award ${i} patch ${j} fulfilledDate must be null or a day`
        );
      });
    });
  });

  check(`${label} payload carries no token, names, photos or prices`, () => {
    const text = JSON.stringify(payload);
    assert.ok(!('token' in payload), 'the token is added at send time, never stored');
    assert.ok(!text.includes('Redacted Player'), 'player names stay on the device');
    assert.ok(!/"photo/i.test(text), 'photo paths stay on the device');
    assert.ok(!/"(cost|unitCostCents|price)"/i.test(text), 'pricing is the server\'s job');
  });
}

checkShape('android', android, 'android');
checkShape('ios', ios, 'ios');

// --- 2. Feed both through the real Code.gs ---------------------------------------------------

const env = makeSandbox();
env.initSheet();
const danaToken = env.addRep('Dana');
const samToken = env.addRep('Sam');

// Three of the four patch types are priced; Mini Slam and Rackless deliberately are not.
priceRow(env, '8-Ball on the Break', 500);
priceRow(env, '9-Ball on the Break', 300);
priceRow(env, 'Break and Run', 700);

check('a client payload with no token is refused', () => {
  const result = post(env, Object.assign({}, ios));
  assert.strictEqual(result.ok, false);
  assert.strictEqual(result.error, 'unknown_token');
});

const androidResult = post(env, Object.assign({}, android, { token: danaToken }));
const iosResult = post(env, Object.assign({}, ios, { token: samToken }));

check('the Android payload is accepted', () => {
  assert.strictEqual(androidResult.ok, true, JSON.stringify(androidResult));
  assert.strictEqual(androidResult.lines, 4, 'all four patch lines stored');
});

check('the Android payload names every patch the league has not priced', () => {
  // Rackless is a raffle line, so it is never costed — but it still needs a price to be reported,
  // which is why it belongs on this list.
  assert.deepStrictEqual(androidResult.unpriced, ['Mini Slam', 'Rackless']);
});

check('the iOS payload is accepted', () => {
  assert.strictEqual(iosResult.ok, true, JSON.stringify(iosResult));
  assert.strictEqual(iosResult.lines, 3);
});

check('the iOS payload names its unpriced patch', () => {
  assert.deepStrictEqual(iosResult.unpriced, ['Mini Slam']);
});

check('both phones land in the same league session', () => {
  assert.strictEqual(androidResult.sessionKey, 'summer 2026');
  assert.strictEqual(iosResult.sessionKey, androidResult.sessionKey);
});

// --- 3. What the sheet ends up holding ------------------------------------------------------

check('every line from both phones is stored with a rowKey', () => {
  const lines = rowsOf(env, 'Lines').slice(1);
  assert.strictEqual(lines.length, 7);
  lines.forEach((row) => {
    assert.match(String(row[12]), /^rep-[0-9a-f]{8}\|.+\|\d+$/, 'bad rowKey: ' + JSON.stringify(row));
  });
});

check('the Android client\'s padded player number arrives trimmed', () => {
  const numbers = rowsOf(env, 'Lines').map((r) => String(r[3]));
  assert.ok(numbers.includes('12345'), 'expected 12345');
  assert.ok(!numbers.includes(' 12345 '), 'whitespace should not survive');
});

check('a no-division award is accepted and kept distinct', () => {
  const nine = rowsOf(env, 'Lines').find((r) => String(r[6]) === '9-Ball on the Break');
  assert.strictEqual(String(nine[4]), '', 'division should be empty, not invented');
});

check('the raffle line is stored as raffle, with no fulfilment date', () => {
  const rackless = rowsOf(env, 'Lines').find((r) => String(r[6]) === 'Rackless');
  assert.strictEqual(String(rackless[7]), 'FALSE', 'not awarded at the time');
  assert.strictEqual(String(rackless[9]), 'TRUE', 'opted for the raffle');
  assert.strictEqual(String(rackless[8]), '', 'the endpoint drops a fulfilled date on a raffle line');
});

check('a fulfilled date survives the trip', () => {
  const mini = rowsOf(env, 'Lines').find(
    (r) => String(r[6]) === 'Mini Slam' && String(r[8]) === '2026-06-09'
  );
  assert.ok(mini, 'expected the Android Mini Slam line to keep its fulfillment date');
});

check('the server records which client each session came from', () => {
  const sessions = rowsOf(env, 'Sessions').slice(1);
  assert.strictEqual(sessions.length, 2);
  assert.deepStrictEqual(sessions.map((r) => String(r[8])).sort(), ['android', 'ios']);
});

check('re-sending a payload replaces its rows instead of doubling them', () => {
  const linesBefore = rowsOf(env, 'Lines').length;
  const retry = post(env, Object.assign({}, android, { token: danaToken }));
  assert.strictEqual(retry.ok, true, JSON.stringify(retry));
  assert.strictEqual(rowsOf(env, 'Lines').length, linesBefore, 'line rows changed on a retry');
  assert.strictEqual(rowsOf(env, 'Sessions').length, 3, 'session rows changed on a retry');
});

// --- 4. The report the owner reads -----------------------------------------------------------

check('the Report totals both clients: counts, cost and the unpriced to-do', () => {
  const eight = reportRow(env, 'summer 2026', '8-Ball on the Break');
  assert.strictEqual(eight[2], 2, 'both reps reported this patch');
  assert.strictEqual(eight[4], 10, 'two at $5.00');

  const nine = reportRow(env, 'summer 2026', '9-Ball on the Break');
  assert.strictEqual(nine[2], 1);
  assert.strictEqual(nine[4], 3, 'one at $3.00');

  const breakRun = reportRow(env, 'summer 2026', 'Break and Run');
  assert.strictEqual(breakRun[2], 1);
  assert.strictEqual(breakRun[4], 7, 'one at $7.00');

  const mini = reportRow(env, 'summer 2026', 'Mini Slam');
  assert.strictEqual(mini[2], 1, 'only the issued Mini Slam is a patch given out');
  assert.strictEqual(mini[5], 1, 'and it is counted as unpriced rather than costed at zero');

  assert.ok(!reportRow(env, 'summer 2026', 'Rackless'), 'a raffle line is not a patch given out');

  const total = totalRow(env);
  assert.strictEqual(total[2], 5, 'issued across both phones');
  assert.strictEqual(total[4], 20, 'cost across both phones');
  assert.strictEqual(total[5], 1, 'one unpriced line');
});

check('the same patch from two reps is flagged, never merged', () => {
  const entries = duplicatesReported(env);
  assert.strictEqual(entries.length, 2, 'expected both sides of the pair');
  assert.deepStrictEqual(entries.map((r) => String(r[5])).sort(), ['Dana', 'Sam']);
  entries.forEach((r) => {
    assert.strictEqual(String(r[1]), '8-Ball on the Break');
    assert.strictEqual(String(r[2]), '12345');
  });
});

check('voiding one side clears the pair and the spend', () => {
  const iosEntry = duplicatesReported(env).find((r) => String(r[5]) === 'Sam');
  assert.ok(iosEntry, 'expected the iOS line among the duplicates');
  voidRow(env, String(iosEntry[6]));
  env.refreshReport();

  const eight = reportRow(env, 'summer 2026', '8-Ball on the Break');
  assert.strictEqual(eight[2], 1, 'count after the void');
  assert.strictEqual(eight[4], 5, 'cost after the void');
  assert.strictEqual(totalRow(env)[2], 4);
  assert.strictEqual(totalRow(env)[4], 15);
  assert.strictEqual(duplicatesReported(env).length, 0, 'the pair is resolved');
});

check('each rep gets a counts-only tab, one per division', () => {
  const dana012 = repTab(env, 'Dana', '012');
  const danaNoDivision = repTab(env, 'Dana', 'no division');
  const sam012 = repTab(env, 'Sam', '012');
  assert.ok(dana012 && danaNoDivision && sam012, 'expected one tab per (rep, division)');

  [dana012, danaNoDivision, sam012].forEach((rows) => {
    rows.forEach((r) => {
      assert.strictEqual(r.length, 5, 'every row is padded to the widest table: ' + JSON.stringify(r));
      assert.ok(!/\$/.test(r.join('')), 'a rep tab must not carry cost: ' + JSON.stringify(r));
    });
  });

  const total = (rows) => rows.find((r) => String(r[0]) === 'Total')[2];
  assert.strictEqual(total(dana012), 2, 'Dana gave out 8-Ball and Mini Slam in 012');
  assert.strictEqual(total(danaNoDivision), 1, 'and the no-division 9-Ball');
  assert.strictEqual(total(sam012), 1, 'Sam has one issued line left after the void');
});

// --- 4. The rep identity a phone declares ----------------------------------------------------
//
// The checked-in dumps in `fixtures/` were captured before the `reporter` block existed, which is
// exactly why they are still useful: they prove the endpoint keeps accepting an older phone's body
// (asserted just below). The block itself is merged in here rather than dumped, so this check does
// not pretend the fixture carries it.

check('a payload with no reporter block keeps the token\'s name', () => {
  assert.strictEqual(androidResult.reporterName, 'Dana', 'the Devices row stays the identity');
});

check('a declared reporter relabels that rep\'s own tab', () => {
  const declared = Object.assign({}, android, {
    syncId: '44444444-4444-4444-8444-444444444444',
    token: danaToken,
    reporter: { name: 'Dana R.', playerNumber: '12345', division: '014' }
  });
  const result = post(env, declared);
  assert.strictEqual(result.ok, true, JSON.stringify(result));
  assert.strictEqual(result.reporterName, 'Dana R.', 'the response echoes the adopted name');
  assert.strictEqual(result.reporterPlayerNumber, '12345', 'and the rep\'s roster number');

  // A rep is a roster player, so their league number rides along in the label: two reps called
  // "Dana" can never share a tab.
  assert.ok(repTab(env, 'Dana R. (#12345)', '014'), 'the tab follows the name, number and division');

  const devices = rowsOf(env, 'Devices');
  const row = devices.find((r) => String(r[1]) === result.reporterId);
  assert.strictEqual(String(row[2]), 'Dana R.', 'only that token\'s own row was relabelled');
  assert.strictEqual(String(row[6]), '12345', 'its roster number is recorded too');
});

check('two declared divisions leave an undivisioned line blank, never guessed', () => {
  // The checked-in dumps predate the block, so it is merged in here rather than dumped.
  const merged = Object.assign({}, android, {
    syncId: '55555555-5555-4555-8555-555555555555',
    token: danaToken,
    reporter: { name: 'Dana', playerNumber: '12345', divisions: ['012', '034'] }
  });
  merged.awards = merged.awards.map((award) => Object.assign({}, award, { division: '' }));

  const result = post(env, merged);
  assert.strictEqual(result.ok, true, JSON.stringify(result));
  assert.deepStrictEqual(result.reporterDivisions, ['012', '034'], 'the response echoes the list');

  const lines = rowsOf(env, 'Lines').filter((r) => String(r[0]) === merged.syncId);
  assert.strictEqual(lines.length, 4, 'all four lines of the Android payload were stored');
  lines.forEach((r) => {
    assert.strictEqual(String(r[4]), '', 'a division must never be guessed');
  });
  assert.ok(
    repTab(env, 'Dana (#12345)', 'no division'),
    'they land on the division-less tab'
  );
});

check('pull answers with the sessions and lines the phones read', () => {
  const result = post(env, { schema: 1, token: danaToken, action: 'pull' });
  assert.strictEqual(result.ok, true, JSON.stringify(result));
  assert.strictEqual(result.schema, 1);
  assert.ok(result.sessions.length > 0, 'Dana has uploaded at least one session');
  assert.deepStrictEqual(
    sortedKeys(result.sessions[0]),
    ['createdDate', 'exportedAt', 'lineCount', 'name', 'syncId', 'uploadedAt'].sort()
  );
  assert.deepStrictEqual(
    sortedKeys(result.lines[0]),
    ['awardedAtTime', 'dateEarned', 'division', 'feePaid', 'fulfilledDate', 'optedForRaffle',
      'patchName', 'playerNumber', 'syncId'].sort()
  );
  // The Android fixture marks its owed Mini Slam's $1 paid; that mark reaches the sheet.
  const feeColumn = rowsOf(env, 'Lines')[0].indexOf('feePaid');
  assert.ok(feeColumn > 0, 'Lines has the feePaid column');
  const markedLine = rowsOf(env, 'Lines').find(
    (r) => String(r[6]) === 'Mini Slam' && String(r[1]) === androidResult.reporterId
  );
  assert.strictEqual(String(markedLine[feeColumn]), 'TRUE', 'the $1 mark lands on the sheet');
  // The list the merged upload declared above, so a replacement phone has nothing to retype.
  assert.deepStrictEqual(
    result.reporterDivisions,
    ['012', '034'],
    'the declared divisions come back for the restore'
  );
  assert.strictEqual(result.reporterPlayerNumber, '12345', 'the roster number comes back');

  const syncIds = result.sessions.map((session) => session.syncId);
  assert.ok(syncIds.includes(android.syncId), 'the Android upload is there');
  assert.ok(!syncIds.includes(ios.syncId), 'another rep\'s upload is not');
  result.lines.forEach((line) =>
    assert.ok(syncIds.includes(line.syncId), 'every line belongs to one of those sessions')
  );
  assert.strictEqual(result.reporterId, androidResult.reporterId);
  assert.strictEqual(result.reporterName, 'Dana', 'the adopted name comes back');
});

// --- Summary ---------------------------------------------------------------------------------

let failed = 0;
results.forEach(([status, name, message]) => {
  if (status === 'FAIL') failed++;
  console.log(`${status === 'ok' ? 'ok  ' : 'FAIL'}  ${name}${message ? ' — ' + message : ''}`);
});
console.log(
  `\n${results.length - failed}/${results.length} passed` +
  ` · android: ${androidResult.lines} lines (${androidResult.unpriced.join(', ') || 'all priced'})` +
  ` · ios: ${iosResult.lines} lines (${iosResult.unpriced.join(', ') || 'all priced'})`
);
process.exit(failed === 0 ? 0 : 1);
