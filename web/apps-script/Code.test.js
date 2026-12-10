/**
 * Tests for Code.gs, runnable in plain Node with no Google account:
 *
 *   node web/apps-script/Code.test.js
 *
 * The sandbox (Code.gs in a vm with the Google globals stubbed, including an in-memory
 * spreadsheet) lives in harness.js. These tests cover the parts worth checking without a
 * deployment: validation, the flattened row layout, the idempotent re-send, and the report
 * arithmetic — which is the part that turns into money if it is wrong.
 */

'use strict';

const assert = require('assert');
const crypto = require('crypto');
const {
  makeSandbox, freshEnv, fixture, post, rowsOf, reportRow, totalRow, repTab, priceRow, voidRow,
  boldRows
} = require('./harness');

// --- Tests -----------------------------------------------------------------------------------

const results = [];
function test(name, fn) {
  try {
    fn();
    results.push(['PASS', name]);
  } catch (err) {
    results.push(['FAIL', name, err && err.message]);
  }
}

let env;
let token;

test('initSheet creates every tab', () => {
  env = makeSandbox();
  env.initSheet();
  ['Devices', 'Sessions', 'Lines', 'Prices', 'SessionMap', 'Voids', 'Report'].forEach((name) => {
    assert.ok(env.sheets.get(name), 'missing tab ' + name);
    assert.ok(env.sheets.get(name).rows.length >= 1, 'missing content in ' + name);
  });
  assert.strictEqual(env.sheets.get('Lines').rows[0].length, 13, 'Lines has feePaid and a rowKey column');
});

test('addRep mints a token that is stored only as a hash', () => {
  token = env.addRep('Test Rep');
  assert.ok(/^[0-9a-f]{64}$/.test(token), 'token should be 64 hex chars');
  const rows = rowsOf(env, 'Devices');
  assert.strictEqual(rows.length, 3, 'initSheet mints "Rep One", then this adds a second');
  const stored = String(rows[2][0]);
  assert.strictEqual(stored, crypto.createHash('sha256').update(token, 'utf8').digest('hex'));
  assert.notStrictEqual(stored, token, 'plaintext token must never be stored');
});

test('date validation rejects impossible and malformed days', () => {
  assert.strictEqual(env.dateOrNull_('2026-02-31'), null);
  assert.strictEqual(env.dateOrNull_('2026-13-01'), null);
  assert.strictEqual(env.dateOrNull_('20-06-02'), null);
  assert.strictEqual(env.dateOrNull_('2026-06-02T00:00:00Z'), null);
  assert.strictEqual(env.dateOrNull_('2024-02-29'), '2024-02-29');
  assert.strictEqual(env.dateOrNull_('2026-06-02'), '2026-06-02');
  assert.strictEqual(env.dateOrNull_(null), null);
});

test('digit/normalize/boolean helpers', () => {
  assert.strictEqual(env.digits_('12345', 5), '12345');
  assert.strictEqual(env.digits_(' 12345 ', 5), '12345');
  assert.strictEqual(env.digits_('1234', 5), null);
  assert.strictEqual(env.digits_('123456', 5), null);
  assert.strictEqual(env.digits_('12a45', 5), null);
  assert.strictEqual(env.normalizeName_('  Summer   2026 '), 'summer 2026');
  assert.strictEqual(env.truthy_('TRUE'), true);
  assert.strictEqual(env.truthy_(true), true);
  assert.strictEqual(env.truthy_('FALSE'), false);
  assert.strictEqual(env.truthy_(null), false);
});

test('one upload writes one session and four lines', () => {
  const res = post(env, fixture(env, { token }));
  assert.strictEqual(res.ok, true, JSON.stringify(res));
  assert.strictEqual(res.lines, 4);
  assert.strictEqual(res.sessionKey, 'summer 2026');
  assert.deepStrictEqual(res.unpriced.sort(), [
    '8-Ball on the Break', '9-Ball on the Break', 'Mini Slam', 'Rackless'
  ]);
  assert.strictEqual(rowsOf(env, 'Sessions').length, 2, 'header + 1 session');
  assert.strictEqual(rowsOf(env, 'Lines').length, 5, 'header + 4 lines');
});

test('lines are flattened per patch, raffle/owed flags preserved', () => {
  const rows = rowsOf(env, 'Lines').slice(1);
  const byName = {};
  rows.forEach((r) => { byName[r[6]] = r; });

  assert.strictEqual(byName['Rackless'][9], 'TRUE', 'raffle flag');
  assert.strictEqual(byName['Mini Slam'][7], 'FALSE', 'owed line is not awarded-at-time');
  assert.strictEqual(byName['8-Ball on the Break'][7], 'TRUE');
  assert.strictEqual(byName['8-Ball on the Break'][5], '2026-06-02');
  assert.strictEqual(byName['8-Ball on the Break'][3], '12345');
  assert.deepStrictEqual(rows.map((r) => r[11]), [0, 1, 2, 3], 'lineIndex is sequential');
  assert.ok(/^rep-[0-9a-f]{8}\|.+\|0$/.test(String(rows[0][12])), 'rowKey joins the void key');
});

test('a repeat patch carries its $1 mark to the sheet and back', () => {
  const feeEnv = makeSandbox();
  feeEnv.initSheet();
  const feeToken = feeEnv.addRep('Fee Rep');
  const payload = fixture(feeEnv, { token: feeToken });
  payload.awards[1].patches[0].feePaid = true; // 'Rackless', a repeat's mark
  assert.strictEqual(post(feeEnv, payload).ok, true);

  const header = rowsOf(feeEnv, 'Lines')[0];
  const feeColumn = header.indexOf('feePaid');
  assert.ok(feeColumn > 0, 'Lines has the feePaid column');
  const line = rowsOf(feeEnv, 'Lines').find((r) => String(r[6]) === 'Rackless');
  assert.strictEqual(line[feeColumn], 'TRUE', 'the mark is stored');

  const pulled = post(feeEnv, { schema: 1, token: feeToken, action: 'pull' });
  assert.strictEqual(pulled.ok, true, JSON.stringify(pulled));
  assert.strictEqual(pulled.lines.find((l) => l.patchName === 'Rackless').feePaid, true);
});

test('a line that says not paid stores false', () => {
  const feeEnv = makeSandbox();
  feeEnv.initSheet();
  const feeToken = feeEnv.addRep('Fee Rep');
  const payload = fixture(feeEnv, { token: feeToken });
  payload.awards.forEach((award) => {
    award.patches.forEach((patch) => { patch.feePaid = true; });
  });
  payload.awards[1].patches[0].feePaid = false; // 'Rackless', a repeat the player chose not to pay for
  assert.strictEqual(post(feeEnv, payload).ok, true);

  const pulled = post(feeEnv, { schema: 1, token: feeToken, action: 'pull' });
  assert.strictEqual(pulled.lines.length, 4);
  assert.strictEqual(pulled.lines.find((l) => l.patchName === 'Rackless').feePaid, false);
  pulled.lines
    .filter((l) => l.patchName !== 'Rackless')
    .forEach((line) => assert.strictEqual(line.feePaid, true, 'the present marks are kept'));
});

test('an upload from a phone that sends no feePaid stores false', () => {
  const olderEnv = makeSandbox();
  olderEnv.initSheet();
  const olderToken = olderEnv.addRep('Older Phone');
  const payload = fixture(olderEnv, { token: olderToken });
  payload.awards.forEach((award) => {
    award.patches.forEach((patch) => { delete patch.feePaid; });
  });
  assert.strictEqual(post(olderEnv, payload).ok, true, 'the upload is accepted');

  const pulled = post(olderEnv, { schema: 1, token: olderToken, action: 'pull' });
  assert.strictEqual(pulled.lines.length, 4);
  // A body without feePaid is written as today (false): waiving the $1 for every repeat an
  // unupdated phone records is the money this feature exists to collect.
  pulled.lines.forEach((line) => assert.strictEqual(line.feePaid, false));
});

test('a pull from a Lines tab that predates feePaid leaves the key out', () => {
  const oldEnv = makeSandbox();
  oldEnv.initSheet();
  const oldToken = oldEnv.addRep('Old Deployment');
  // A tab written by a deployment that predates feePaid: drop the header cell and seed one row
  // with the 12 cells the old script wrote (feePaid, lineIndex and rowKey are not among them
  // in the new order, so the old row ends with its own lineIndex/rowKey).
  const sh = oldEnv.sheets.get('Lines');
  const feeIndex = sh.rows[0].indexOf('feePaid');
  assert.ok(feeIndex > 0, 'the fresh tab has the header to drop');
  sh.rows[0].splice(feeIndex, 1);
  const reporterId = String(rowsOf(oldEnv, 'Devices')[2][1]);
  sh.appendRow([
    'old-sync-1', reporterId, 'old-session-key', '12345', '012', '2026-06-02',
    'Mini Slam', 'TRUE', '', 'FALSE', 0, reporterId + '|old-sync-1|0'
  ]);

  const pulled = post(oldEnv, { schema: 1, token: oldToken, action: 'pull' });
  assert.strictEqual(pulled.ok, true, JSON.stringify(pulled));
  assert.strictEqual(pulled.lines.length, 1);
  assert.ok(!('feePaid' in pulled.lines[0]), 'a pre-fee tab yields no feePaid key');
  assert.strictEqual(pulled.lines[0].patchName, 'Mini Slam');
});

test('a Lines tab created before feePaid gets it by name, not in the wrong cell', () => {
  const oldEnv = makeSandbox();
  oldEnv.initSheet();
  const oldToken = oldEnv.addRep('Old Tab Rep');
  // Simulate a tab made before this change: drop the feePaid header cell, leaving the 12 the old
  // script wrote (and no data rows yet).
  const sh = oldEnv.sheets.get('Lines');
  const feeIndex = sh.rows[0].indexOf('feePaid');
  assert.ok(feeIndex > 0, 'the fresh tab has the header to drop');
  sh.rows[0].splice(feeIndex, 1);

  const payload = fixture(oldEnv, { token: oldToken });
  payload.awards[1].patches[0].feePaid = true;
  assert.strictEqual(post(oldEnv, payload).ok, true);

  const header = rowsOf(oldEnv, 'Lines')[0];
  assert.strictEqual(header[feeIndex], 'feePaid', 'the header is inserted at its own index');
  assert.strictEqual(header[feeIndex + 1], 'lineIndex', 'lineIndex keeps its column');
  assert.strictEqual(header[feeIndex + 2], 'rowKey', 'rowKey keeps its column');
  const line = rowsOf(oldEnv, 'Lines').find((r) => String(r[6]) === 'Rackless');
  assert.strictEqual(line[feeIndex], 'TRUE', 'the mark lands in the feePaid cell');
});

test('re-sending the same session is idempotent', () => {
  const res = post(env, fixture(env, { token }));
  assert.strictEqual(res.ok, true);
  assert.strictEqual(rowsOf(env, 'Sessions').length, 2, 'no duplicate session');
  assert.strictEqual(rowsOf(env, 'Lines').length, 5, 'no duplicate lines');
});

test('a second rep on the same session adds rows and is independent', () => {
  const other = env.addRep('Other Rep');
  const linesBefore = rowsOf(env, 'Lines').length;

  const res = post(env, fixture(env, {
    token: other,
    syncId: '22222222-2222-4222-8222-222222222222'
  }));
  assert.strictEqual(res.ok, true, JSON.stringify(res));
  assert.strictEqual(rowsOf(env, 'Sessions').length, 3, 'two uploads, one league session');
  assert.strictEqual(rowsOf(env, 'Lines').length, linesBefore + 4);

  // Rep #1 re-sends: only their own slice is replaced.
  post(env, fixture(env, { token }));
  assert.strictEqual(rowsOf(env, 'Sessions').length, 3, 'other rep untouched');
  assert.strictEqual(rowsOf(env, 'Lines').length, linesBefore + 4);
});

test('SessionMap canonicalizes a differently-typed session name', () => {
  rowsOf(env, 'SessionMap').length; // touch, keeps the assertion below honest
  env.sheets.get('SessionMap').appendRow(['Summer  2026 ', 'Summer 2026']);
  const rowsBefore = rowsOf(env, 'Sessions').length;
  const res = post(env, fixture(env, {
    token,
    syncId: '33333333-3333-4333-8333-333333333333',
    session: { name: 'summer 26' + ' ', createdDate: '2026-05-01', exportedAt: '2026-07-20' }
  }));
  assert.strictEqual(res.ok, true);
  assert.strictEqual(rowsOf(env, 'Sessions').length, rowsBefore + 1, 'stored as its own upload');
});

test('rejects an unknown token', () => {
  const res = post(env, fixture(env, { token: 'not-a-real-token' }));
  assert.strictEqual(res.ok, false);
  assert.strictEqual(res.error, 'unknown_token');
});

test('rejects an unsupported schema', () => {
  const res = post(env, fixture(env, { token, schema: 2 }));
  assert.strictEqual(res.ok, false);
  assert.strictEqual(res.error, 'schema_unsupported');
});

test('rejects invalid dates and player numbers', () => {
  const bad = fixture(env, { token });
  bad.awards[0].dateEarned = '2026-02-31';
  assert.strictEqual(post(env, bad).error, 'invalid_date');

  const badNumber = fixture(env, { token });
  badNumber.awards[0].playerNumber = '1234';
  assert.strictEqual(post(env, badNumber).error, 'invalid_player_number');

  const badDivision = fixture(env, { token });
  badDivision.awards[0].division = '12';
  assert.strictEqual(post(env, badDivision).error, 'invalid_division');

  const badFulfilled = fixture(env, { token });
  badFulfilled.awards[0].patches[1].fulfilledDate = '2026-02-30';
  assert.strictEqual(post(env, badFulfilled).error, 'invalid_date');
});

test('a rejected upload writes nothing', () => {
  const before = rowsOf(env, 'Lines').length;
  post(env, fixture(env, { token: 'nope' }));
  assert.strictEqual(rowsOf(env, 'Lines').length, before);
});

test('revoking a rep blocks future uploads but keeps their rows', () => {
  const linesBefore = rowsOf(env, 'Lines').length;
  const hash = crypto.createHash('sha256').update(token, 'utf8').digest('hex');
  const row = rowsOf(env, 'Devices').find((r) => String(r[0]) === hash);
  assert.ok(row, 'the rep that holds `token` should be findable by hash');
  env.revokeRep(String(row[1]));

  const res = post(env, fixture(env, { token }));
  assert.strictEqual(res.ok, false);
  assert.strictEqual(res.error, 'unknown_token');
  assert.strictEqual(rowsOf(env, 'Lines').length, linesBefore, 'rows are kept');
});

test('division may be blank (a player with no team)', () => {
  const other = env.addRep('No Division Rep');
  const payload = fixture(env, {
    token: other,
    syncId: '44444444-4444-4444-8444-444444444444'
  });
  payload.awards[0].division = '';
  assert.strictEqual(post(env, payload).ok, true);
});

// --- Report ----------------------------------------------------------------------------------

test('report counts issued patches only: no raffle, no still-owed', () => {
  const fresh = freshEnv();
  assert.strictEqual(post(fresh.env, fixture(fresh.env, { token: fresh.token })).ok, true);

  priceRow(fresh.env, '8-Ball on the Break', 500);
  priceRow(fresh.env, '9-Ball on the Break', 300);
  fresh.env.refreshReport();

  const eight = reportRow(fresh.env, 'summer 2026', '8-Ball on the Break');
  assert.ok(eight, 'missing 8-Ball row');
  assert.strictEqual(eight[2], 1, 'one patch issued');
  assert.strictEqual(eight[3], 5, 'unit cost in dollars');
  assert.strictEqual(eight[4], 5, 'cost in dollars');

  const nine = reportRow(fresh.env, 'summer 2026', '9-Ball on the Break');
  assert.strictEqual(nine[2], 1);
  assert.strictEqual(nine[4], 3);

  assert.strictEqual(reportRow(fresh.env, 'summer 2026', 'Rackless'), undefined, 'raffle excluded');
  assert.strictEqual(reportRow(fresh.env, 'summer 2026', 'Mini Slam'), undefined, 'owed excluded');

  const total = totalRow(fresh.env);
  assert.strictEqual(total[2], 2, 'total issued');
  assert.strictEqual(total[4], 8, 'total cost');

  const bySession = rowsOf(fresh.env, 'Report').find((r) => String(r[0]) === 'summer 2026' && r[1] === 2);
  assert.ok(bySession, 'missing per-session subtotal');
  assert.strictEqual(bySession[2], 8);
});

test('report excludes voided rows', () => {
  const fresh = freshEnv();
  post(fresh.env, fixture(fresh.env, { token: fresh.token }));
  priceRow(fresh.env, '8-Ball on the Break', 500);
  priceRow(fresh.env, '9-Ball on the Break', 300);

  const eightLine = rowsOf(fresh.env, 'Lines').find((r) => String(r[6]) === '8-Ball on the Break');
  voidRow(fresh.env, String(eightLine[12]));
  fresh.env.refreshReport();

  assert.strictEqual(reportRow(fresh.env, 'summer 2026', '8-Ball on the Break'), undefined);
  const total = totalRow(fresh.env);
  assert.strictEqual(total[2], 1, 'only the 9-Ball line remains');
  assert.strictEqual(total[4], 3);
});

test('a blank effectiveFrom price applies to every date', () => {
  const fresh = freshEnv();
  post(fresh.env, fixture(fresh.env, { token: fresh.token }));
  priceRow(fresh.env, '8-Ball on the Break', 500);
  fresh.env.refreshReport();
  assert.strictEqual(reportRow(fresh.env, 'summer 2026', '8-Ball on the Break')[4], 5);
});

test('a price is not used before its effectiveFrom date', () => {
  const fresh = freshEnv();
  post(fresh.env, fixture(fresh.env, { token: fresh.token }));
  priceRow(fresh.env, '8-Ball on the Break', 900, '2026-07-01'); // after dateEarned 2026-06-02
  priceRow(fresh.env, '9-Ball on the Break', 300);               // priced, so only 8-Ball is missing
  fresh.env.refreshReport();

  const eight = reportRow(fresh.env, 'summer 2026', '8-Ball on the Break');
  assert.strictEqual(eight[2], 1, 'still issued');
  assert.strictEqual(eight[4], 0, 'not yet priced on that date');
  assert.strictEqual(eight[5], 1, 'counted as unpriced rather than silently free');

  const total = totalRow(fresh.env);
  assert.strictEqual(total[4], 3, 'the priced line still totals');
  assert.strictEqual(total[5], 1, 'totals surface the unpriced line');
});

test('a later dated price wins over a blank one', () => {
  const fresh = freshEnv();
  post(fresh.env, fixture(fresh.env, { token: fresh.token }));
  priceRow(fresh.env, '8-Ball on the Break', 500);              // "since forever"
  priceRow(fresh.env, '8-Ball on the Break', 400, '2026-01-01'); // more recent, still applies
  fresh.env.refreshReport();
  assert.strictEqual(reportRow(fresh.env, 'summer 2026', '8-Ball on the Break')[4], 4);
});

test('report sums across reps and flags a mid-session price change as "varies"', () => {
  const fresh = freshEnv();
  post(fresh.env, fixture(fresh.env, { token: fresh.token }));

  // Second rep, same league session, earned after the re-price.
  const other = fresh.env.addRep('Later Rep');
  const later = fixture(fresh.env, {
    token: other,
    syncId: '22222222-2222-4222-8222-222222222222'
  });
  later.awards.forEach((a) => { a.dateEarned = '2026-07-02'; });
  assert.strictEqual(post(fresh.env, later).ok, true);

  priceRow(fresh.env, '8-Ball on the Break', 500);               // used on 2026-06-02
  priceRow(fresh.env, '8-Ball on the Break', 600, '2026-07-01'); // used on 2026-07-02
  fresh.env.refreshReport();

  const eight = reportRow(fresh.env, 'summer 2026', '8-Ball on the Break');
  assert.strictEqual(eight[2], 2, 'both reps counted');
  assert.strictEqual(eight[3], 'varies', 'unit cost differs across the session');
  assert.strictEqual(eight[4], 11, 'cost is summed per line: 5.00 + 6.00');
});

test('a patch that also entered the raffle is still issued and costed', () => {
  const fresh = freshEnv();
  const payload = fixture(fresh.env, { token: fresh.token });
  // Rackless is the fixture's raffle line; taking the patch as well makes it an add-on entry.
  payload.awards[1].patches[0].awardedAtTime = true;
  assert.strictEqual(post(fresh.env, payload).ok, true);

  priceRow(fresh.env, 'Rackless', 400);
  fresh.env.refreshReport();

  const row = reportRow(fresh.env, 'summer 2026', 'Rackless');
  assert.ok(row, 'the patch was handed over, so it costs');
  assert.strictEqual(row[2], 1, 'one issued');
  assert.strictEqual(row[4], 4, 'cost in dollars');
});

test('report survives an upload with no issued patches', () => {
  const fresh = freshEnv();
  const payload = fixture(fresh.env, { token: fresh.token });
  payload.awards.forEach((a) => {
    a.patches.forEach((p) => { p.awardedAtTime = false; p.optedForRaffle = false; });
  });
  assert.strictEqual(post(fresh.env, payload).ok, true);
  const total = totalRow(fresh.env);
  assert.strictEqual(total[2], 0);
  assert.ok(rowsOf(fresh.env, 'Report').some((r) => String(r[0]).startsWith('No issued patches')));
});

test('an award carrying no patches is skipped, not fatal', () => {
  const fresh = freshEnv();
  const payload = fixture(fresh.env, { token: fresh.token });
  payload.awards.push({ playerNumber: '11111', division: '', dateEarned: '2026-06-10', patches: [] });
  const res = post(fresh.env, payload);
  assert.strictEqual(res.ok, true);
  assert.strictEqual(res.skippedAwards, 1);
  assert.strictEqual(res.lines, 4);
});

// --- Duplicates ------------------------------------------------------------------------------

/** Duplicates-tab data rows (skipping title, note, blank and header). */
function duplicateRows(env) {
  return rowsOf(env, 'Duplicates').slice(4).filter((r) => String(r[0]) !== '');
}

function twoRepsSameSession() {
  const fresh = freshEnv();
  post(fresh.env, fixture(fresh.env, { token: fresh.token }));
  const other = fresh.env.addRep('Second Rep');
  post(fresh.env, fixture(fresh.env, {
    token: other,
    syncId: '22222222-2222-4222-8222-222222222222'
  }));
  return fresh;
}

test('flags the same player/patch/division/date from two different reps', () => {
  const fresh = twoRepsSameSession();
  const rows = duplicateRows(fresh.env);

  // The fixture has one awarded 8-Ball, one owed Mini Slam and one awarded 9-Ball per rep;
  // Rackless is raffle-opted, so it is excluded by design.
  assert.strictEqual(rows.length, 6, 'three pairs, one row per involved line');
  const patches = rows.map((r) => String(r[1])).sort();
  assert.deepStrictEqual(patches, [
    '8-Ball on the Break', '8-Ball on the Break',
    '9-Ball on the Break', '9-Ball on the Break',
    'Mini Slam', 'Mini Slam'
  ]);
  assert.ok(!patches.includes('Rackless'), 'raffle lines are not duplicates');

  // Each pair names the rep that reported it, and carries a rowKey usable in Voids.
  assert.strictEqual(new Set(rows.map((r) => String(r[5]))).size, 2, 'both reps named');
  assert.strictEqual(String(rows[0][6]).split('|').length, 3, 'rowKey has three parts');
  assert.strictEqual(String(rows[0][2]), '12345');
  assert.strictEqual(String(rows[0][4]), '2026-06-02');

  const note = String(rowsOf(fresh.env, 'Report')[1][0]);
  assert.ok(note.includes('3 possible duplicate'), 'report points at the tab: ' + note);
});

test('does not flag one rep re-sending their own awards', () => {
  const fresh = freshEnv();
  post(fresh.env, fixture(fresh.env, { token: fresh.token }));
  post(fresh.env, fixture(fresh.env, {
    token: fresh.token,
    syncId: '22222222-2222-4222-8222-222222222222'
  }));
  assert.ok(
    duplicateRows(fresh.env).some((r) => String(r[0]) === 'No possible duplicates.'),
    'a repeat within one rep is the app\'s Repeat flag, not a cross-rep duplicate'
  );
});

test('voiding the extra line clears the duplicate', () => {
  const fresh = twoRepsSameSession();
  duplicateRows(fresh.env)
    .filter((r) => String(r[5]) === 'Second Rep')
    .forEach((r) => voidRow(fresh.env, String(r[6])));
  fresh.env.refreshReport();

  assert.ok(
    duplicateRows(fresh.env).some((r) => String(r[0]) === 'No possible duplicates.'),
    'every pair resolved, so nothing is left to review'
  );
  const note = String(rowsOf(fresh.env, 'Report')[1][0]);
  assert.ok(note.includes('no possible duplicates'), note);

  // And the voided lines are out of the cost report too.
  assert.strictEqual(rowsOf(fresh.env, 'Report').some((r) => String(r[0]) === 'Total' && r[2] === 6), false);
});

// --- Per-rep, per-division tabs ---------------------------------------------------------------

test('gives every rep and division its own tab totalling what they gave out', () => {
  const fresh = freshEnv();
  post(fresh.env, fixture(fresh.env, { token: fresh.token }));
  priceRow(fresh.env, '8-Ball on the Break', 500);
  priceRow(fresh.env, '9-Ball on the Break', 300);
  fresh.env.refreshReport();

  const rows = repTab(fresh.env, 'Test Rep', '012');
  assert.ok(rows, 'missing the "Test Rep · 012" tab');
  assert.ok(String(rows[0][0]).startsWith('Test Rep'), 'tab is titled with the rep');
  assert.deepStrictEqual(rows[3].slice(0, 3), ['Session', 'Patch type', 'Issued']);

  const eight = rows.find((r) => String(r[1]) === '8-Ball on the Break');
  assert.strictEqual(String(eight[0]), 'summer 2026', 'grouped by session');
  assert.strictEqual(eight[2], 1, 'issued count');

  const names = rows.map((r) => String(r[1]));
  assert.ok(names.includes('9-Ball on the Break'));
  assert.ok(!names.includes('Mini Slam'), 'a still-owed patch is not given out');
  assert.ok(!names.includes('Rackless'), 'a raffle line is not given out');

  const total = rows.find((r) => String(r[0]) === 'Total');
  assert.strictEqual(total[2], 2);

  // Counts only, never money: the tab that gets shared carries no cost anywhere on it.
  rows.forEach((r) => {
    assert.strictEqual(r.length, 5, 'every row is padded to the widest table: ' + JSON.stringify(r));
    assert.ok(!/\$/.test(r.join('')), 'rep tab must not carry cost: ' + JSON.stringify(r));
  });

  // The spend is still in the league Report, just not on the tab that gets shared.
  assert.strictEqual(
    reportRow(fresh.env, 'summer 2026', '8-Ball on the Break')[4], 5, 'cost stays in the Report'
  );
});

test('keeps each division in its own tab', () => {
  const fresh = freshEnv();
  const payload = fixture(fresh.env, { token: fresh.token });
  payload.awards[1].division = '013';
  post(fresh.env, payload);

  const first = repTab(fresh.env, 'Test Rep', '012');
  const second = repTab(fresh.env, 'Test Rep', '013');
  assert.ok(first && second, 'expected one tab per division');

  assert.ok(first.some((r) => String(r[1]) === '8-Ball on the Break'));
  assert.ok(second.some((r) => String(r[1]) === '9-Ball on the Break'));
  assert.ok(!first.some((r) => String(r[1]) === '9-Ball on the Break'), 'no bleed between tabs');
});

// The data rows under a titled section on a rep tab, e.g. 'Owed patches' or 'Repeat patches'.
function section(rows, title) {
  const start = rows.findIndex((r) => String(r[0]) === title);
  if (start < 0) return null;
  const out = [];
  for (let i = start + 2; i < rows.length; i++) {
    if (String(rows[i][0]) === '' || /^Total/.test(String(rows[i][0]))) break;
    // "No repeats." / "Nothing owed." sit alone in column A, so they are not data rows.
    if (rows[i].slice(1).every((cell) => String(cell) === '')) continue;
    out.push(rows[i]);
  }
  return out;
}

function totalOn(rows, label) {
  const row = rows.find((r) => String(r[0]) === label);
  return row ? row[2] : undefined;
}

test('a rep division tab says which patches it still owes, and to which player', () => {
  const fresh = freshEnv();
  post(fresh.env, fixture(fresh.env, { token: fresh.token }));

  const rows = repTab(fresh.env, 'Test Rep', '012');
  assert.deepStrictEqual(
    rows[rows.findIndex((r) => String(r[0]) === 'Owed patches') + 1].slice(0, 4),
    ['Player', 'Session', 'Patch type', 'Date earned'],
    'the owed table names the player'
  );

  const owed = section(rows, 'Owed patches');
  assert.deepStrictEqual(owed.map((r) => r.slice(0, 4)), [
    ['12345', 'summer 2026', 'Mini Slam', '2026-06-02']
  ]);
  assert.strictEqual(totalOn(rows, 'Total owed'), 1);
});

test('a rep division with nothing given out still gets its tab, for the owed list', () => {
  const fresh = freshEnv();
  const payload = fixture(fresh.env, { token: fresh.token });
  // Only the still-owed line is left: the two awarded ones and the raffle one are dropped.
  payload.awards[0].patches = payload.awards[0].patches.filter((p) => p.name === 'Mini Slam');
  payload.awards[1].patches = [];
  assert.strictEqual(post(fresh.env, payload).ok, true);

  const rows = repTab(fresh.env, 'Test Rep', '012');
  assert.ok(rows, 'the tab exists although nothing was given out');
  assert.strictEqual(totalOn(rows, 'Total'), 0, 'nothing given out');
  assert.strictEqual(totalOn(rows, 'Total owed'), 1, 'but one patch is owed');
});

test('a second patch of the same type in one session is listed as a repeat', () => {
  const fresh = freshEnv();
  const line = (fee) => ({
    name: '8-Ball on the Break', awardedAtTime: true, fulfilledDate: null, optedForRaffle: false,
    feePaid: fee
  });
  const payload = fixture(fresh.env, { token: fresh.token });
  payload.awards[0].patches = [line(false), line(true)]; // first is free, second is the repeat
  payload.awards[1].patches = [];
  assert.strictEqual(post(fresh.env, payload).ok, true);

  const rows = repTab(fresh.env, 'Test Rep', '012');
  const repeats = section(rows, 'Repeat patches');
  assert.strictEqual(repeats.length, 1, 'only the second line is a repeat');
  assert.deepStrictEqual(
    [repeats[0][0], repeats[0][2], repeats[0][3]],
    ['12345', '8-Ball on the Break', 2],
    'the player number and which patch came back'
  );
  assert.strictEqual(totalOn(rows, 'Total repeats'), 1);
});

test('the same patch in another division is not a repeat', () => {
  const fresh = freshEnv();
  const payload = fixture(fresh.env, { token: fresh.token });
  payload.awards[0].patches = [
    { name: '8-Ball on the Break', awardedAtTime: true, fulfilledDate: null, optedForRaffle: false }
  ];
  payload.awards[1].division = '013';
  payload.awards[1].patches = [
    { name: '8-Ball on the Break', awardedAtTime: true, fulfilledDate: null, optedForRaffle: false }
  ];
  assert.strictEqual(post(fresh.env, payload).ok, true);

  ['012', '013'].forEach((division) => {
    const rows = repTab(fresh.env, 'Test Rep', division);
    assert.deepStrictEqual(section(rows, 'Repeat patches'), [], 'no repeat in ' + division);
    assert.strictEqual(totalOn(rows, 'Total repeats'), 0);
  });
});

test('a voided line leaves both the owed and the repeat list', () => {
  const fresh = freshEnv();
  post(fresh.env, fixture(fresh.env, { token: fresh.token }));

  const owedLine = rowsOf(fresh.env, 'Lines').find((r) => String(r[6]) === 'Mini Slam');
  voidRow(fresh.env, String(owedLine[12]));
  fresh.env.refreshReport();

  const rows = repTab(fresh.env, 'Test Rep', '012');
  assert.deepStrictEqual(section(rows, 'Owed patches'), [], 'the reviewed line is not owed');
  assert.strictEqual(totalOn(rows, 'Total owed'), 0);
});

// Rows 1 and 4, plus each block's title and column header: the only rows the Report bolds.
function expectedBoldReportRows(rows) {
  const out = [1, 4];
  [
    'By session', 'Owed patches by division', 'Owed patches', 'Repeat patches by division',
    'Repeat patches', 'Raffle opt-ins by session'
  ]
    .forEach((title) => {
      const i = rows.findIndex((r) => String(r[0]) === title);
      assert.ok(i >= 0, 'missing block ' + title);
      out.push(i + 1, i + 2);
    });
  return out.sort((a, b) => a - b);
}

test('the Report bolds only its titles and headers, however much shorter it gets', () => {
  const fresh = freshEnv();
  const owedLine = (division, name) => ({
    playerNumber: '12345',
    division: division,
    dateEarned: '2026-06-02',
    patches: [{ name: name, awardedAtTime: false, fulfilledDate: null, optedForRaffle: false }]
  });
  const first = fixture(fresh.env, {
    token: fresh.token,
    awards: [owedLine('012', 'Mini Slam'), owedLine('013', 'Rackless'), owedLine('034', '9-Ball on the Break')]
  });
  assert.strictEqual(post(fresh.env, first).ok, true);
  assert.strictEqual(
    boldRows(fresh.env, 'Report').length,
    expectedBoldReportRows(rowsOf(fresh.env, 'Report')).length,
    'the first report bolds its own titles only'
  );

  // Void everything, so the report is shorter than the one drawn a moment ago.
  rowsOf(fresh.env, 'Lines').forEach((r) => {
    if (String(r[0]) && String(r[0]) !== 'syncId') voidRow(fresh.env, String(r[12]));
  });
  fresh.env.refreshReport();

  const rows = rowsOf(fresh.env, 'Report');
  assert.deepStrictEqual(
    boldRows(fresh.env, 'Report'),
    expectedBoldReportRows(rows),
    'no bold stays behind on a row the shorter report gave to data'
  );
});

// The Report's owed list: the rows under the plain 'Owed patches' title (not '... by division').
function owedList(rows) {
  const start = rows.findIndex((r) => String(r[0]) === 'Owed patches');
  if (start < 0) return null;
  const out = [];
  for (let i = start + 1; i < rows.length; i++) {
    if (String(rows[i][0]) === 'Repeat patches by division') break;
    if (String(rows[i][0]) === '') continue; // the blank rows between blocks
    out.push(rows[i]);
  }
  return out;
}

// The Report's owed block: the rows from its title to the row before 'Total owed'.
function owedBlock(rows) {
  const start = rows.findIndex((r) => String(r[0]) === 'Owed patches by division');
  if (start < 0) return null;
  const out = [];
  for (let i = start + 1; i < rows.length; i++) {
    if (/^Total owed/.test(String(rows[i][0]))) break;
    out.push(rows[i]);
  }
  return out;
}

test('the Report totals the patches the league still owes, by division', () => {
  const fresh = freshEnv();
  const payload = fixture(fresh.env, { token: fresh.token });
  const owed = (name) => ({ name, awardedAtTime: false, fulfilledDate: null, optedForRaffle: false });
  payload.awards[0].patches = [owed('Mini Slam'), owed('Rackless')];
  payload.awards[1].division = '013';
  payload.awards[1].patches = [owed('9-Ball on the Break')];
  assert.strictEqual(post(fresh.env, payload).ok, true);

  const rows = rowsOf(fresh.env, 'Report');
  assert.deepStrictEqual(owedBlock(rows).map((r) => r.slice(0, 2)), [
    ['Division', 'Owed patches'],
    ['012', 2],
    ['013', 1]
  ]);
  assert.deepStrictEqual(
    rows.find((r) => String(r[0]) === 'Total owed').slice(0, 2),
    ['Total owed', 3],
    'one row per division, and a league total'
  );
  assert.deepStrictEqual(
    owedList(rows).map((r) => r.slice(0, 5)),
    [
      ['Division', 'Player', 'Patch type', 'Session', 'Date earned'],
      ['012', '12345', 'Mini Slam', 'summer 2026', '2026-06-02'],
      ['012', '12345', 'Rackless', 'summer 2026', '2026-06-02'],
      ['013', '67890', '9-Ball on the Break', 'summer 2026', '2026-06-09']
    ],
    'each owed patch names the player, the patch and the division'
  );

  const header = String(rows[1][0]);
  assert.ok(header.includes('3 patch(es) still owed'), 'the header line carries the count: ' + header);
  assert.ok(
    header.indexOf('still owed') > header.indexOf('duplicate'),
    'it sits beside the duplicate and fix counts: ' + header
  );
});

test('the header line says so when nothing is owed', () => {
  const fresh = freshEnv();
  const payload = fixture(fresh.env, { token: fresh.token });
  payload.awards.forEach((award) => {
    award.patches.forEach((patch) => { patch.awardedAtTime = true; });
  });
  assert.strictEqual(post(fresh.env, payload).ok, true);

  const header = String(rowsOf(fresh.env, 'Report')[1][0]);
  assert.ok(header.includes('nothing still owed'), header);
});

test('a division-less owed line is listed last, and a void takes it out of the Report', () => {
  const fresh = freshEnv();
  const owedLine = (division, name) => ({
    playerNumber: '12345',
    division: division,
    dateEarned: '2026-06-02',
    patches: [{ name: name, awardedAtTime: false, fulfilledDate: null, optedForRaffle: false }]
  });
  const payload = fixture(fresh.env, {
    token: fresh.token,
    awards: [owedLine('034', 'Mini Slam'), owedLine('', 'Rackless')]
  });
  assert.strictEqual(post(fresh.env, payload).ok, true);

  assert.deepStrictEqual(
    owedBlock(rowsOf(fresh.env, 'Report')).map((r) => r.slice(0, 2)),
    [['Division', 'Owed patches'], ['034', 1], ['no division', 1]],
    'the line the owner still has to sort out goes last'
  );
  assert.deepStrictEqual(
    owedList(rowsOf(fresh.env, 'Report')).map((r) => r.slice(0, 3)),
    [
      ['Division', 'Player', 'Patch type'],
      ['034', '12345', 'Mini Slam'],
      ['no division', '12345', 'Rackless']
    ],
    'the list keeps the same order, and never guesses a division'
  );

  const line = rowsOf(fresh.env, 'Lines').find((r) => String(r[6]) === 'Rackless');
  voidRow(fresh.env, String(line[12]));
  fresh.env.refreshReport();

  const rows = rowsOf(fresh.env, 'Report');
  assert.deepStrictEqual(
    owedBlock(rows).map((r) => r.slice(0, 2)),
    [['Division', 'Owed patches'], ['034', 1]]
  );
  assert.deepStrictEqual(rows.find((r) => String(r[0]) === 'Total owed').slice(0, 2), ['Total owed', 1]);
  assert.deepStrictEqual(
    owedList(rows).map((r) => r.slice(0, 3)),
    [['Division', 'Player', 'Patch type'], ['034', '12345', 'Mini Slam']],
    'the voided line leaves the list too'
  );
});

// The Report's repeat block: the rows from its header to the row before 'Total repeats'.
function repeatBlock(rows) {
  const start = rows.findIndex((r) => String(r[0]) === 'Repeat patches by division');
  if (start < 0) return null;
  const out = [];
  for (let i = start + 1; i < rows.length; i++) {
    if (/^Total repeats/.test(String(rows[i][0]))) break;
    // "No repeats." sits alone in column A, so it is not a data row.
    if (String(rows[i][0]) === 'No repeats.') continue;
    out.push(rows[i]);
  }
  return out;
}

// The Report's repeat list: the rows under the plain 'Repeat patches' title.
function repeatList(rows) {
  const start = rows.findIndex((r) => String(r[0]) === 'Repeat patches');
  if (start < 0) return null;
  const out = [];
  for (let i = start + 1; i < rows.length; i++) {
    if (String(rows[i][0]) === 'Raffle opt-ins by session') break;
    if (String(rows[i][0]) === '' || String(rows[i][0]) === 'No repeats.') continue;
    out.push(rows[i]);
  }
  return out;
}

test('the Report totals the repeat patches, and which patch came back, per division', () => {
  const fresh = freshEnv();
  const award = (division, name) => ({
    playerNumber: '12345',
    division: division,
    dateEarned: '2026-06-02',
    patches: [{ name: name, awardedAtTime: true, fulfilledDate: null, optedForRaffle: false }]
  });
  const payload = fixture(fresh.env, {
    token: fresh.token,
    awards: [
      award('012', '8-Ball on the Break'),
      award('012', '8-Ball on the Break'), // the repeat
      award('013', 'Mini Slam'),
      award('013', 'Mini Slam') // the repeat
    ]
  });
  assert.strictEqual(post(fresh.env, payload).ok, true);

  assert.deepStrictEqual(repeatBlock(rowsOf(fresh.env, 'Report')).map((r) => r.slice(0, 3)), [
    ['Division', 'Patch type', 'Repeats'],
    ['012', '8-Ball on the Break', 1],
    ['012', 'Division total', 1],
    ['013', 'Mini Slam', 1],
    ['013', 'Division total', 1]
  ]);
  assert.deepStrictEqual(
    rowsOf(fresh.env, 'Report').find((r) => String(r[0]) === 'Total repeats').slice(0, 3),
    ['Total repeats', '', 2],
    'one division total each, and a league total'
  );
  assert.deepStrictEqual(
    repeatList(rowsOf(fresh.env, 'Report')).map((r) => r.slice(0, 5)),
    [
      ['Division', 'Player', 'Patch type', 'Repeat no.', 'Date earned'],
      ['012', '12345', '8-Ball on the Break', 2, '2026-06-02'],
      ['013', '12345', 'Mini Slam', 2, '2026-06-02']
    ],
    'each repeat is listed with its division, player, patch and repeat number'
  );

  const header = String(rowsOf(fresh.env, 'Report')[1][0]);
  assert.ok(header.includes('2 repeat patch(es)'), 'the header line carries the count: ' + header);
  assert.ok(
    header.indexOf('repeat patch(es)') > header.indexOf('duplicate'),
    'it sits beside the owed and duplicate counts: ' + header
  );
});

test('the repeat list numbers each repeat of one player, per patch and division', () => {
  const fresh = freshEnv();
  const award = (playerNumber, dateEarned) => ({
    playerNumber: playerNumber,
    division: '012',
    dateEarned: dateEarned,
    patches: [{ name: 'Rackless', awardedAtTime: true, fulfilledDate: null, optedForRaffle: false }]
  });
  const payload = fixture(fresh.env, {
    token: fresh.token,
    awards: [
      award('67890', '2026-05-26'), // another player: their first Rackless, so not a repeat
      award('12345', '2026-06-02'),
      award('12345', '2026-06-09'), // repeat no. 2
      award('12345', '2026-06-16') // repeat no. 3
    ]
  });
  assert.strictEqual(post(fresh.env, payload).ok, true);

  assert.deepStrictEqual(
    repeatList(rowsOf(fresh.env, 'Report')).map((r) => r.slice(0, 5)),
    [
      ['Division', 'Player', 'Patch type', 'Repeat no.', 'Date earned'],
      ['012', '12345', 'Rackless', 2, '2026-06-09'],
      ['012', '12345', 'Rackless', 3, '2026-06-16']
    ]
  );
  assert.deepStrictEqual(
    rowsOf(fresh.env, 'Report').find((r) => String(r[0]) === 'Total repeats').slice(0, 3),
    ['Total repeats', '', 2],
    'the count above and the list agree'
  );
});

test('a date cell is shown as a date, never with a time', () => {
  const fresh = freshEnv();
  const award = (dateEarned, name) => ({
    playerNumber: '12345',
    division: '012',
    dateEarned: dateEarned,
    patches: [{ name: name, awardedAtTime: false, fulfilledDate: null, optedForRaffle: false }]
  });
  const payload = fixture(fresh.env, {
    token: fresh.token,
    // A repeat so the repeat list has a row too.
    awards: [award('2026-06-02', 'Rackless'), award('2026-06-09', 'Rackless')]
  });
  assert.strictEqual(post(fresh.env, payload).ok, true);

  // Sheets turns a date it recognises into a real Date, and a hand-edited cell can carry a
  // timestamp; the report has to read both as the day.
  rowsOf(fresh.env, 'Lines').forEach((r) => {
    if (String(r[6]) !== 'Rackless') return;
    r[5] = String(r[5]).slice(0, 10) === '2026-06-02' ? new Date(2026, 5, 2) : '2026-06-09T00:00:00.000Z';
  });
  fresh.env.refreshReport();

  const rows = rowsOf(fresh.env, 'Report');
  assert.deepStrictEqual(
    owedList(rows).map((r) => r[4]),
    ['Date earned', '2026-06-02', '2026-06-09'],
    'a Date cell and a timestamp both read as the day'
  );
  assert.deepStrictEqual(repeatList(rows).map((r) => r[4]), ['Date earned', '2026-06-09']);

  // A rep's own tab reads the same lines, so it gets the same day and never a time.
  const tab = repTab(fresh.env, 'Test Rep', '012');
  assert.deepStrictEqual(section(tab, 'Owed patches').map((r) => r[3]), ['2026-06-02', '2026-06-09']);
  assert.deepStrictEqual(section(tab, 'Repeat patches').map((r) => r[4]), ['2026-06-09']);
  tab.forEach((row, i) => {
    if (i === 1) return; // the "Refreshed …" line carries the time on purpose
    row.forEach((cell) => {
      assert.ok(
        !/\d{1,2}:\d{2}/.test(String(cell)),
        'row ' + (i + 1) + ' carries a time: ' + JSON.stringify(row)
      );
    });
  });
});

test('the Report says so when nothing has come back yet', () => {
  const fresh = freshEnv();
  post(fresh.env, fixture(fresh.env, { token: fresh.token }));

  const rows = rowsOf(fresh.env, 'Report');
  assert.deepStrictEqual(
    repeatBlock(rows).map((r) => r.slice(0, 3)),
    [['Division', 'Patch type', 'Repeats']]
  );
  assert.ok(rows.some((r) => String(r[0]) === 'No repeats.'), 'the empty block is labelled');
  assert.ok(
    String(rows[1][0]).includes('no repeat patches'),
    'the header line says so too: ' + String(rows[1][0])
  );
  assert.deepStrictEqual(
    repeatList(rows).map((r) => r.slice(0, 2)),
    [['Division', 'Player']],
    'the list is empty too, and says nothing it cannot back up'
  );
  assert.deepStrictEqual(
    rows.find((r) => String(r[0]) === 'Total repeats').slice(0, 3),
    ['Total repeats', '', 0]
  );
});

test('the repeat block counts the repeats still unpaid and not given', () => {
  const fresh = freshEnv();
  const line = (feePaid, awardedAtTime) => ({
    name: '8-Ball on the Break', awardedAtTime: awardedAtTime, fulfilledDate: null,
    optedForRaffle: false, feePaid: feePaid
  });
  const award = (dateEarned, patch) => ({
    playerNumber: '12345', division: '012', dateEarned: dateEarned, patches: [patch]
  });
  const payload = fixture(fresh.env, {
    token: fresh.token,
    // First award is settled; the repeat is still owed and its $1 not collected.
    awards: [award('2026-06-02', line(true, true)), award('2026-06-09', line(false, false))]
  });
  assert.strictEqual(post(fresh.env, payload).ok, true);

  const rows = rowsOf(fresh.env, 'Report');
  assert.deepStrictEqual(repeatBlock(rows)[1].slice(0, 5), [
    '012', '8-Ball on the Break', 1, 1, 1
  ], 'one repeat, unpaid, and not handed over');
  assert.deepStrictEqual(
    rows.find((r) => String(r[0]) === 'Total repeats').slice(0, 5),
    ['Total repeats', '', 1, 1, 1]
  );
  assert.deepStrictEqual(
    repeatList(rows).map((r) => r.slice(0, 5)),
    [
      ['Division', 'Player', 'Patch type', 'Repeat no.', 'Date earned'],
      ['012', '12345', '8-Ball on the Break', 2, '2026-06-09']
    ],
    'the repeat that is still open is listed like the settled ones'
  );
  assert.deepStrictEqual(
    repeatList(rows).map((r) => r[5]),
    ['Unpaid', 'unpaid'],
    'the row says which player still owes the $1'
  );
});

test('a handed-over repeat with no fee mark counts as paid, and Not given counts only the never-awarded', () => {
  const fresh = freshEnv();
  const line = (awardedAtTime, fulfilledDate, feePaid) => ({
    name: 'Mini Slam', awardedAtTime: awardedAtTime, fulfilledDate: fulfilledDate,
    optedForRaffle: false, feePaid: feePaid
  });
  const award = (dateEarned, patch) => ({
    playerNumber: '12345', division: '012', dateEarned: dateEarned, patches: [patch]
  });
  const payload = fixture(fresh.env, {
    token: fresh.token,
    awards: [
      award('2026-05-26', line(true, null, true)), // the first award, not a repeat
      award('2026-06-02', line(true, null, false)), // repeat 2: awarded, $1 not paid
      award('2026-06-09', line(false, '2026-06-20', true)), // repeat 3: awarded later
      award('2026-06-16', line(false, null, true)) // repeat 4: never awarded
    ]
  });
  assert.strictEqual(post(fresh.env, payload).ok, true);

  const rows = rowsOf(fresh.env, 'Report');
  assert.deepStrictEqual(
    repeatBlock(rows)[1].slice(0, 5),
    ['012', 'Mini Slam', 3, '', 1],
    'three repeats, none unpaid, and only one never awarded'
  );
  assert.deepStrictEqual(
    repeatList(rows).map((r) => r.slice(0, 7)),
    [
      ['Division', 'Player', 'Patch type', 'Repeat no.', 'Date earned', 'Unpaid', 'Not given'],
      // Handed over with no fee mark: recorded before the $1 gate existed, so it counts as paid.
      ['012', '12345', 'Mini Slam', 2, '2026-06-02', '', ''],
      ['012', '12345', 'Mini Slam', 3, '2026-06-09', '', ''],
      ['012', '12345', 'Mini Slam', 4, '2026-06-16', '', 'not given']
    ]
  );
});

test('a repeat recorded before the $1 mark still owed keeps its unpaid marker', () => {
  const fresh = freshEnv();
  const award = (dateEarned, awardedAtTime, fulfilledDate, feePaid) => ({
    playerNumber: '12345',
    division: '012',
    dateEarned: dateEarned,
    patches: [{ name: 'Rackless', awardedAtTime, fulfilledDate, optedForRaffle: false, feePaid }]
  });
  const payload = fixture(fresh.env, {
    token: fresh.token,
    awards: [
      award('2026-10-01', true, null, true), // the first award
      award('2026-10-08', false, null, false), // repeat 2: still owed, $1 not collected
      award('2026-10-15', false, '2026-10-22', false) // repeat 3: handed over, no mark on record
    ]
  });
  assert.strictEqual(post(fresh.env, payload).ok, true);

  const rows = rowsOf(fresh.env, 'Report');
  assert.deepStrictEqual(
    repeatList(rows).map((r) => r.slice(3, 7)),
    [
      ['Repeat no.', 'Date earned', 'Unpaid', 'Not given'],
      [2, '2026-10-08', 'unpaid', 'not given'],
      [3, '2026-10-15', '', '']
    ],
    'the owed repeat stays unpaid; the one handed over without a mark reads paid'
  );
  assert.deepStrictEqual(
    rows.find((r) => String(r[0]) === 'Total repeats').slice(2, 5),
    [2, 1, 1],
    'two repeats, one unpaid, one never awarded'
  );
});

test('a blank fee cell counts as paid, and an explicit no counts as unpaid', () => {
  const fresh = freshEnv();
  const award = (dateEarned, awardedAtTime, feePaid) => ({
    playerNumber: '12345',
    division: '012',
    dateEarned: dateEarned,
    patches: [{ name: 'Mini Slam', awardedAtTime, fulfilledDate: null, optedForRaffle: false, feePaid }]
  });
  const payload = fixture(fresh.env, {
    token: fresh.token,
    awards: [
      award('2026-06-02', true, true), // the first award
      award('2026-06-09', false, false) // repeat 2: owed, and the phone says unpaid
    ]
  });
  assert.strictEqual(post(fresh.env, payload).ok, true);

  // A sheet written before the column existed: blank the repeat's fee cell.
  const line = rowsOf(fresh.env, 'Lines').find((r) => String(r[6]) === 'Mini Slam' && String(r[5]) === '2026-06-09');
  line[10] = '';
  fresh.env.refreshReport();

  const rows = rowsOf(fresh.env, 'Report');
  assert.deepStrictEqual(
    repeatList(rows).map((r) => r.slice(4, 7)),
    [['Date earned', 'Unpaid', 'Not given'], ['2026-06-09', '', 'not given']],
    'no fee record is not the same as an unpaid one'
  );
  assert.deepStrictEqual(
    rows.find((r) => String(r[0]) === 'Total repeats').slice(2, 5),
    [1, '', 1],
    'and the count says the same'
  );
});

test('every row in the repeat list is marked exactly when the counts above say so', () => {
  const fresh = freshEnv();
  const line = (awardedAtTime, fulfilledDate, feePaid) => ({
    name: 'Rackless', awardedAtTime: awardedAtTime, fulfilledDate: fulfilledDate,
    optedForRaffle: false, feePaid: feePaid
  });
  const award = (playerNumber, dateEarned, patch) => ({
    playerNumber: playerNumber, division: '012', dateEarned: dateEarned, patches: [patch]
  });
  const payload = fixture(fresh.env, {
    token: fresh.token,
    awards: [
      award('12345', '2026-05-26', line(true, null, true)), // first awards, not repeats
      award('67890', '2026-05-26', line(true, null, true)),
      award('12345', '2026-06-02', line(false, null, false)), // repeat 2: owed and unpaid
      award('12345', '2026-06-09', line(false, '2026-06-20', true)), // repeat 3: fulfilled
      award('67890', '2026-06-02', line(false, null, false)) // repeat 2 of another player
    ]
  });
  assert.strictEqual(post(fresh.env, payload).ok, true);

  const rows = rowsOf(fresh.env, 'Report');
  assert.deepStrictEqual(
    rows.find((r) => String(r[0]) === 'Total repeats').slice(0, 5),
    ['Total repeats', '', 3, 2, 2],
    'three repeats, two unpaid, two never awarded'
  );

  const list = repeatList(rows).slice(1); // drop the header
  const marked = (name) => list.filter((r) => r[6] === name).length;
  assert.strictEqual(marked('not given'), 2, 'two repeats were never awarded, as the count says');
  assert.strictEqual(list.filter((r) => r[5] === 'unpaid').length, 2, 'two repeats are unpaid');
  assert.deepStrictEqual(
    list.map((r) => r.slice(3, 7)),
    [
      [2, '2026-06-02', 'unpaid', 'not given'],
      [3, '2026-06-09', '', ''],
      [2, '2026-06-02', 'unpaid', 'not given']
    ],
    'each row carries its own markers, in player order'
  );
});

// The Report's raffle block: the rows from its header to the row before 'Total opt-ins'.
function raffleBlock(rows) {
  const start = rows.findIndex((r) => String(r[0]) === 'Raffle opt-ins by session');
  if (start < 0) return null;
  const out = [];
  for (let i = start + 1; i < rows.length; i++) {
    if (/^Total opt-ins/.test(String(rows[i][0]))) break;
    if (String(rows[i][0]) === 'No raffle opt-ins yet.') continue;
    out.push(rows[i]);
  }
  return out;
}

test('the Report counts each player\'s raffle opt-ins per session', () => {
  const fresh = freshEnv();
  const raffle = (name, awardedAtTime) => ({
    name: name, awardedAtTime: awardedAtTime, fulfilledDate: null, optedForRaffle: true
  });
  const payload = fixture(fresh.env, {
    token: fresh.token,
    awards: [
      {
        playerNumber: '12345', division: '012', dateEarned: '2026-06-02',
        patches: [raffle('Mini Slam', false), raffle('Rackless', true)] // instead of, and as well as
      },
      {
        playerNumber: '67890', division: '012', dateEarned: '2026-06-09',
        patches: [raffle('Mini Slam', false)]
      }
    ]
  });
  assert.strictEqual(post(fresh.env, payload).ok, true);

  // A second session, so the block is shown to group by session and not just add up.
  const next = fixture(fresh.env, {
    token: fresh.token,
    syncId: '22222222-2222-4222-8222-222222222222',
    session: { name: 'Fall 2026', createdDate: '2026-08-01', exportedAt: '2026-09-01' },
    awards: [
      {
        playerNumber: '12345', division: '012', dateEarned: '2026-08-08',
        patches: [raffle('Mini Slam', false)]
      }
    ]
  });
  assert.strictEqual(post(fresh.env, next).ok, true);

  const rows = rowsOf(fresh.env, 'Report');
  assert.deepStrictEqual(raffleBlock(rows).map((r) => r.slice(0, 3)), [
    ['Session', 'Player', 'Opt-ins'],
    ['fall 2026', '12345', 1],
    ['summer 2026', '12345', 2],
    ['summer 2026', '67890', 1]
  ]);
  assert.deepStrictEqual(
    rows.find((r) => String(r[0]) === 'Total opt-ins').slice(0, 3),
    ['Total opt-ins', '', 4]
  );
});

test('a voided raffle line is not counted', () => {
  const fresh = freshEnv();
  post(fresh.env, fixture(fresh.env, { token: fresh.token })); // Rackless is the raffle line

  const line = rowsOf(fresh.env, 'Lines').find((r) => String(r[6]) === 'Rackless');
  voidRow(fresh.env, String(line[12]));
  fresh.env.refreshReport();

  const rows = rowsOf(fresh.env, 'Report');
  assert.deepStrictEqual(raffleBlock(rows).map((r) => r.slice(0, 3)), [['Session', 'Player', 'Opt-ins']]);
  assert.deepStrictEqual(
    rows.find((r) => String(r[0]) === 'Total opt-ins').slice(0, 3),
    ['Total opt-ins', '', 0]
  );
});

test('drops a generated tab once it has nothing left to show', () => {
  const fresh = freshEnv();
  const payload = fixture(fresh.env, { token: fresh.token });
  payload.awards[1].division = '013';
  post(fresh.env, payload);
  assert.ok(repTab(fresh.env, 'Test Rep', '013'), 'precondition: tab exists');

  // The only issued line in 013 is the 9-Ball; void it.
  const line = rowsOf(fresh.env, 'Lines').find((r) => String(r[6]) === '9-Ball on the Break');
  voidRow(fresh.env, String(line[12]));
  fresh.env.refreshReport();

  assert.strictEqual(repTab(fresh.env, 'Test Rep', '013'), undefined, 'empty tab removed');
  assert.ok(repTab(fresh.env, 'Test Rep', '012'), 'the tab that still has data is kept');
});

test('never removes the fixed tabs when cleaning up', () => {
  const fresh = freshEnv();
  post(fresh.env, fixture(fresh.env, { token: fresh.token }));
  fresh.env.refreshReport();
  fresh.env.refreshReport();

  ['Devices', 'Sessions', 'Lines', 'Prices', 'SessionMap', 'Voids', 'Report', 'Duplicates']
    .forEach((name) => assert.ok(fresh.env.sheets.get(name), 'missing tab ' + name));
});

// --- DivisionFixes: a division corrected on the sheet ------------------------------------------

test('a DivisionFixes row corrects a division-less line, and survives a re-upload', () => {
  const fresh = freshEnv('Dana');
  const payload = declared(fixture(fresh.env, { token: fresh.token }), ['012', '034']);
  post(fresh.env, payload);

  const line = rowsOf(fresh.env, 'Lines').slice(1).find((r) => String(r[6]) === '8-Ball on the Break');
  fresh.env.sheets.get('DivisionFixes').appendRow([String(line[12]), '012', '2026-12-04', 'owner', '']);

  post(fresh.env, payload); // the rep's next re-upload of the same syncId
  const fixed = rowsOf(fresh.env, 'Lines').find((r) => String(r[12]) === String(line[12]));
  assert.strictEqual(String(fixed[4]), '012', 'the fix is applied on write');
  assert.ok(repTab(fresh.env, 'Dana', '012'), 'and the per-rep tab reads the corrected division');
});

test('a bad DivisionFixes row is ignored and counted, never applied', () => {
  const fresh = freshEnv('Dana');
  post(fresh.env, declared(fixture(fresh.env, { token: fresh.token }), ['012', '034']));

  const line = rowsOf(fresh.env, 'Lines').slice(1)[0];
  fresh.env.sheets.get('DivisionFixes').appendRow([String(line[12]), '12', '2026-12-04', 'owner', 'typo']);

  fresh.env.refreshReport();
  const reloaded = rowsOf(fresh.env, 'Lines').find((r) => String(r[12]) === String(line[12]));
  assert.strictEqual(String(reloaded[4]), '', 'the line is not invented');
  const header = rowsOf(fresh.env, 'Report')[1][0];
  assert.ok(
    String(header).includes('1 division fix(es) ignored'),
    'the refresh counts it: ' + header
  );
});

test('the DivisionFixes tab is created lazily when an older sheet lacks it', () => {
  const fresh = freshEnv('Dana');
  fresh.env.sheets.delete('DivisionFixes');
  post(fresh.env, fixture(fresh.env, { token: fresh.token }));

  const sh = fresh.env.sheets.get('DivisionFixes');
  assert.ok(sh, 'the tab exists after an upload');
  assert.deepStrictEqual(sh.rows[0], ['rowKey', 'division', 'fixedAt', 'fixedBy', 'note']);
});

test('an upload adopts the reporter name the phone declares', () => {
  const fresh = freshEnv('Rep One');
  const res = post(
    fresh.env,
    fixture(fresh.env, { token: fresh.token, reporter: { name: '  Dana  ', division: '012' } })
  );
  assert.strictEqual(res.ok, true, JSON.stringify(res));
  assert.strictEqual(res.reporterName, 'Dana', 'the response echoes the adopted name');

  const row = rowsOf(fresh.env, 'Devices').find((r) => String(r[1]) === res.reporterId);
  assert.strictEqual(String(row[2]), 'Dana', 'the token\'s own Devices row is relabelled');
  assert.ok(repTab(fresh.env, 'Dana', '012'), 'the per-rep tab is named from the phone');
  assert.strictEqual(repTab(fresh.env, 'Rep One', '012'), undefined, 'the old label is not kept');
});

/** Same payload with every award carrying no division. */
function withoutDivisions(payload) {
  payload.awards.forEach((award) => { award.division = ''; });
  return payload;
}

test('an award with no division inherits the reporter division', () => {
  const fresh = freshEnv('Dana');
  const res = post(
    fresh.env,
    withoutDivisions(fixture(fresh.env, { token: fresh.token, reporter: { name: 'Dana', division: '013' } }))
  );
  assert.strictEqual(res.ok, true, JSON.stringify(res));

  const lines = rowsOf(fresh.env, 'Lines').slice(1);
  assert.ok(lines.length > 0, 'precondition: lines were written');
  assert.ok(
    lines.every((r) => String(r[4]) === '013'),
    'every line carries the rep division, got ' + JSON.stringify(lines.map((r) => String(r[4])))
  );
  assert.ok(repTab(fresh.env, 'Dana', '013'), 'the tab is keyed by the rep division');
});

/** The same payload with every award stripped of its division and a declared list attached. */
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
  assert.ok(
    lines.every((r) => String(r[4]) === ''),
    'no division is guessed: ' + JSON.stringify(lines.map((r) => String(r[4])))
  );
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
  const res = post(
    fresh.env,
    declared(fixture(fresh.env, { token: fresh.token }), ['034', '012', '034'])
  );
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
  assert.ok(
    rowsOf(fresh.env, 'Lines').slice(1).every((r) => String(r[4]) === ''),
    'and nothing is guessed'
  );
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

test('a rep is also a player, so their number is stored and shown', () => {
  const fresh = freshEnv('Rep One');
  const res = post(
    fresh.env,
    fixture(fresh.env, {
      token: fresh.token,
      reporter: { name: 'Dana', playerNumber: '12345', division: '012' }
    })
  );
  assert.strictEqual(res.ok, true, JSON.stringify(res));
  assert.strictEqual(res.reporterPlayerNumber, '12345', 'the response echoes the roster number');

  const row = rowsOf(fresh.env, 'Devices').find((r) => String(r[1]) === res.reporterId);
  assert.strictEqual(String(row[6]), '12345', 'the number is stored on that rep\'s own row');
  assert.ok(
    repTab(fresh.env, 'Dana (#12345)', '012'),
    'the tab names the rep and their league number, so two Danas stay apart'
  );
});

test('a rep with no name keeps the token label and adds their number', () => {
  const fresh = freshEnv('Rep One');
  const res = post(
    fresh.env,
    fixture(fresh.env, { token: fresh.token, reporter: { playerNumber: '67890', division: '012' } })
  );
  assert.strictEqual(res.ok, true, JSON.stringify(res));
  assert.ok(repTab(fresh.env, 'Rep One (#67890)', '012'), 'the Devices name plus the number');
});

test('the playerNumber column is added to an older Devices tab on demand', () => {
  const fresh = freshEnv('Rep One');
  const devices = fresh.env.sheets.get('Devices');
  devices.rows[0][6] = ''; // a sheet created before reps carried a roster number
  devices.rows[0][7] = ''; // and before they declared a list

  fresh.env.ensureDeviceColumns_();
  assert.strictEqual(String(devices.rows[0][6]), 'playerNumber');
  assert.strictEqual(String(devices.rows[0][7]), 'divisions');
  assert.strictEqual(String(rowsOf(fresh.env, 'Devices')[1][1]).slice(0, 4), 'rep-', 'rows untouched');
});

test('addRep writes the roster number it is given onto the new row', () => {
  const env2 = makeSandbox();
  env2.initSheet();
  env2.addRep('Dana', '12345');

  const dana = rowsOf(env2, 'Devices').find((r) => String(r[2]) === 'Dana');
  assert.ok(dana, 'the new rep should be listed');
  assert.strictEqual(String(dana[6]), '12345', 'column G holds the roster number');
  assert.strictEqual(String(dana[1]).slice(0, 4), 'rep-');
});

test('addRep adds the roster-number column on an older Devices tab', () => {
  const env2 = makeSandbox();
  env2.initSheet();
  const devices = env2.sheets.get('Devices');
  devices.rows[0][6] = ''; // a sheet created before reps carried a roster number

  env2.addRep('Dana', '12345');

  assert.strictEqual(String(devices.rows[0][6]), 'playerNumber', 'the header is added by name');
  const rows = rowsOf(env2, 'Devices');
  assert.strictEqual(String(rows.find((r) => String(r[2]) === 'Dana')[6]), '12345');
  assert.ok(
    rows[1][6] == null || String(rows[1][6]) === '',
    'the existing rep keeps no number'
  );
  assert.strictEqual(String(rows[1][1]).slice(0, 4), 'rep-', 'and is not relabelled');
});

test('addRep refuses a roster number that is not 5 digits and mints nothing', () => {
  const env2 = makeSandbox();
  env2.initSheet();
  const before = rowsOf(env2, 'Devices').length;

  assert.throws(() => env2.addRep('Dana', '1234'), /5 digits/);

  assert.strictEqual(rowsOf(env2, 'Devices').length, before, 'no rep is added');
});

test('the menu asks for a name and roster number, then shows the one-time token', () => {
  const env2 = makeSandbox();
  env2.initSheet();
  env2.uiResponses.push({ button: 'OK', text: ' Dana ' }, { button: 'OK', text: '12345' });

  env2.addRepFromMenu();

  const dana = rowsOf(env2, 'Devices').find((r) => String(r[2]) === 'Dana');
  assert.ok(dana, 'the rep is added under the trimmed name');
  assert.strictEqual(String(dana[6]), '12345');
  assert.strictEqual(env2.uiAlerts.length, 1, 'the token is shown once, in one alert');
  const token = env2.uiAlerts[0].split('\n').pop().trim();
  assert.strictEqual(
    crypto.createHash('sha256').update(token, 'utf8').digest('hex'),
    String(dana[0]),
    'the alert shows the plaintext token whose hash the sheet stored'
  );
});

test('Cancel at either menu box adds no rep and shows no token', () => {
  const env2 = makeSandbox();
  env2.initSheet();
  const before = rowsOf(env2, 'Devices').length;

  env2.uiResponses.push({ button: 'CANCEL' });
  env2.addRepFromMenu();
  env2.uiResponses.push({ button: 'OK', text: 'Dana' }, { button: 'CANCEL' });
  env2.addRepFromMenu();
  env2.uiResponses.push({ button: 'OK', text: '' });
  env2.addRepFromMenu();

  assert.strictEqual(rowsOf(env2, 'Devices').length, before, 'nothing was minted');
  assert.ok(env2.uiAlerts.every((m) => !/Token/.test(m)), 'no token is ever shown');
});

test('the menu refuses a bad roster number and adds no rep', () => {
  const env2 = makeSandbox();
  env2.initSheet();
  const before = rowsOf(env2, 'Devices').length;
  env2.uiResponses.push({ button: 'OK', text: 'Dana' }, { button: 'OK', text: '1234' });

  env2.addRepFromMenu();

  assert.strictEqual(rowsOf(env2, 'Devices').length, before, 'nothing was minted');
  assert.ok(/5 digits/.test(env2.uiAlerts.join('\n')), 'the owner is told why');
});

test('onOpen puts "Add rep…" on the Patch Tracker menu', () => {
  const env2 = makeSandbox();
  env2.onOpen();

  assert.ok(env2.uiMenu, 'a menu is added');
  const captions = env2.uiMenu.items.map(([caption]) => caption);
  assert.ok(captions.includes('Add rep…'), captions.join(', '));
  assert.ok(captions.includes('Refresh reports'));
});

test('invalid reporter fields are rejected and write nothing', () => {
  const fresh = freshEnv();

  const tooLong = post(
    fresh.env,
    fixture(fresh.env, { token: fresh.token, reporter: { name: 'x'.repeat(41), division: '' } })
  );
  assert.strictEqual(tooLong.ok, false);
  assert.strictEqual(tooLong.error, 'invalid_reporter_name');
  assert.strictEqual(tooLong.max, 40);

  const badDivision = post(
    fresh.env,
    fixture(fresh.env, { token: fresh.token, reporter: { name: 'Dana', division: '12' } })
  );
  assert.strictEqual(badDivision.ok, false);
  assert.strictEqual(badDivision.error, 'invalid_division');
  assert.strictEqual(badDivision.field, 'reporter.divisions');

  const badNumber = post(
    fresh.env,
    fixture(fresh.env, { token: fresh.token, reporter: { name: '', playerNumber: '1234' } })
  );
  assert.strictEqual(badNumber.ok, false);
  assert.strictEqual(badNumber.error, 'invalid_player_number');
  assert.strictEqual(badNumber.field, 'reporter.playerNumber');

  assert.strictEqual(rowsOf(fresh.env, 'Lines').length, 1, 'a rejected upload writes no lines');
  const devices = rowsOf(fresh.env, 'Devices');
  assert.ok(
    devices.every((r) => String(r[2]) !== 'Dana'),
    'a rejected upload must not relabel the token'
  );
});

test('an upload with no reporter block keeps the token\'s name', () => {
  const fresh = freshEnv('Rep One');
  const payload = fixture(fresh.env, { token: fresh.token });
  delete payload.reporter; // exactly what a build before this field sends

  const res = post(fresh.env, payload);
  assert.strictEqual(res.ok, true, JSON.stringify(res));
  assert.strictEqual(res.reporterName, 'Rep One');
  const row = rowsOf(fresh.env, 'Devices').find((r) => String(r[1]) === res.reporterId);
  assert.strictEqual(String(row[2]), 'Rep One', 'the owner-set name is untouched');
});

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
    ['awardedAtTime', 'dateEarned', 'division', 'feePaid', 'fulfilledDate', 'optedForRaffle',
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

// --- Reissued tokens and the declared divisions -----------------------------------------------

test('reissueRepToken keeps the reporterId and replaces the token', () => {
  const reEnv = makeSandbox();
  reEnv.initSheet();
  const oldToken = reEnv.addRep('Dana');
  const reporterId = String(rowsOf(reEnv, 'Devices')[2][1]);
  const newToken = reEnv.reissueRepToken(reporterId);
  assert.ok(/^[0-9a-f]{64}$/.test(String(newToken)), 'a 64-hex token');
  assert.strictEqual(String(rowsOf(reEnv, 'Devices')[2][1]), reporterId, 'the rep keeps its id');
  assert.strictEqual(
    String(rowsOf(reEnv, 'Devices')[2][0]),
    crypto.createHash('sha256').update(newToken, 'utf8').digest('hex'),
    'only the hash is stored'
  );
  assert.strictEqual(post(reEnv, { schema: 1, token: oldToken, action: 'pull' }).error, 'unknown_token');
  assert.strictEqual(post(reEnv, { schema: 1, token: newToken, action: 'pull' }).ok, true);
});

test('reissueRepToken refuses an unknown or revoked reporterId', () => {
  const reEnv = makeSandbox();
  reEnv.initSheet();
  reEnv.addRep('Dana');
  const reporterId = String(rowsOf(reEnv, 'Devices')[2][1]);
  assert.strictEqual(reEnv.reissueRepToken('rep-nope'), null);
  reEnv.revokeRep(reporterId);
  assert.strictEqual(reEnv.reissueRepToken(reporterId), null);
});

test('an upload stores the declared divisions on that rep\'s own row', () => {
  const divEnv = makeSandbox();
  divEnv.initSheet();
  const dana = divEnv.addRep('Dana');
  divEnv.addRep('Sam');
  const danaId = String(rowsOf(divEnv, 'Devices')[2][1]);
  post(divEnv, fixture(divEnv, {
    token: dana,
    reporter: { name: 'Dana', playerNumber: '12345', divisions: ['012', '034'] }
  }));
  const row = rowsOf(divEnv, 'Devices').find((r) => String(r[1]) === danaId);
  assert.strictEqual(String(row[6]), '12345');
  assert.strictEqual(String(row[7]), '012,034');
  const samRow = rowsOf(divEnv, 'Devices').slice(1).find((r) => String(r[1]) !== danaId);
  assert.ok(!String(samRow[6] || '').trim(), 'another rep has no number');
  assert.ok(!String(samRow[7] || '').trim(), 'another rep has no divisions');
});

test('a Devices tab created before the columns still gets each value in its own column', () => {
  const oldEnv = makeSandbox();
  oldEnv.initSheet();
  const sheet = oldEnv.sheets.get('Devices');
  // A sheet created before the two columns has only the first six header cells.
  sheet.rows[0] = sheet.rows[0].slice(0, 6);
  sheet.rows.forEach((row, i) => { if (i > 0) row.length = 6; });
  const tokenNow = oldEnv.addRep('Dana');
  const result = post(oldEnv, fixture(oldEnv, {
    token: tokenNow,
    reporter: { name: 'Dana', playerNumber: '12345', divisions: ['012', '034'] }
  }));
  assert.strictEqual(result.ok, true, JSON.stringify(result));
  const header = oldEnv.sheets.get('Devices').rows[0];
  assert.strictEqual(String(header[6]), 'playerNumber');
  assert.strictEqual(String(header[7]), 'divisions');
  assert.strictEqual(String(oldEnv.sheets.get('Devices').rows[2][6]), '12345');
  assert.strictEqual(String(oldEnv.sheets.get('Devices').rows[2][7]), '012,034');
});

test('an upload with no reporter block leaves the divisions blank', () => {
  const blankEnv = makeSandbox();
  blankEnv.initSheet();
  const tokenNow = blankEnv.addRep('Dana');
  assert.strictEqual(post(blankEnv, fixture(blankEnv, { token: tokenNow })).ok, true);
  const row = blankEnv.sheets.get('Devices').rows[2];
  assert.ok(!String(row[7] || '').trim(), 'no divisions were sent, so none are stored');
});

test('a pull returns the divisions the upload declared', () => {
  const pullEnv = makeSandbox();
  pullEnv.initSheet();
  const tokenNow = pullEnv.addRep('Dana');
  post(pullEnv, fixture(pullEnv, {
    token: tokenNow,
    reporter: { name: 'Dana', playerNumber: '12345', divisions: ['012', '034'] }
  }));
  const result = post(pullEnv, { schema: 1, token: tokenNow, action: 'pull' });
  assert.strictEqual(result.ok, true, JSON.stringify(result));
  assert.deepStrictEqual(result.reporterDivisions, ['012', '034']);
  assert.strictEqual(result.reporterPlayerNumber, '12345');
  assert.strictEqual(result.reporterName, 'Dana');
});

test('an empty upload clears that rep\'s rows', () => {
  // Removing every patch is the one way to clear a session's rows, and the empty body must
  // reach the sheet: the phones offer that tap once an upload has succeeded.
  const clearEnv = makeSandbox();
  clearEnv.initSheet();
  const tokenNow = clearEnv.addRep('Dana');
  const first = post(clearEnv, fixture(clearEnv, { token: tokenNow }));
  assert.strictEqual(first.ok, true, JSON.stringify(first));

  const cleared = post(clearEnv, fixture(clearEnv, { token: tokenNow, awards: [] }));
  assert.strictEqual(cleared.ok, true, JSON.stringify(cleared));
  assert.strictEqual(cleared.lines, 0);

  const pull = post(clearEnv, { schema: 1, token: tokenNow, action: 'pull' });
  assert.strictEqual(pull.ok, true, JSON.stringify(pull));
  assert.strictEqual(pull.sessions.length, 1, 'the session row stays, with no lines');
  assert.strictEqual(pull.sessions[0].lineCount, 0);
  assert.strictEqual(pull.lines.length, 0);
});

// --- Summary ---------------------------------------------------------------------------------

let failed = 0;
results.forEach(([status, name, message]) => {
  if (status === 'FAIL') failed++;
  console.log(`${status === 'PASS' ? 'ok  ' : 'FAIL'}  ${name}${message ? ' — ' + message : ''}`);
});
console.log(`\n${results.length - failed}/${results.length} passed`);
process.exit(failed === 0 ? 0 : 1);
