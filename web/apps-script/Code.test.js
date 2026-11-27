/**
 * Tests for Code.gs, runnable in plain Node with no Google account:
 *
 *   node web/apps-script/Code.test.js
 *
 * Code.gs is loaded into a `vm` context with the Apps Script globals stubbed, including an
 * in-memory spreadsheet. That covers the parts worth checking without a deployment: validation,
 * the flattened row layout, and — the one that actually bites — that re-sending the same session
 * replaces that reporter's rows instead of appending duplicates, while leaving other reps alone.
 */

'use strict';

const fs = require('fs');
const path = require('path');
const vm = require('vm');
const crypto = require('crypto');
const assert = require('assert');

// --- In-memory Apps Script stubs -------------------------------------------------------------

class FakeRange {
  constructor(sheet, row, col, numRows, numCols) {
    this.sheet = sheet;
    this.row = row;
    this.col = col;
    this.numRows = numRows;
    this.numCols = numCols;
  }

  getValues() {
    const out = [];
    for (let r = 0; r < this.numRows; r++) {
      const source = this.sheet.rows[this.row - 1 + r] || [];
      const line = [];
      for (let c = 0; c < this.numCols; c++) {
        const v = source[this.col - 1 + c];
        line.push(v === undefined ? '' : v);
      }
      out.push(line);
    }
    return out;
  }

  setValues(values) {
    for (let r = 0; r < values.length; r++) {
      const index = this.row - 1 + r;
      if (!this.sheet.rows[index]) this.sheet.rows[index] = [];
      for (let c = 0; c < values[r].length; c++) {
        this.sheet.rows[index][this.col - 1 + c] = values[r][c];
      }
    }
    return this;
  }

  setValue(value) {
    return this.setValues([[value]]);
  }

  setFontWeight() {
    return this;
  }
}

class FakeSheet {
  constructor(name) {
    this.name = name;
    this.rows = [];
  }

  getLastRow() {
    return this.rows.length;
  }

  getDataRange() {
    const numCols = this.rows.reduce((max, r) => Math.max(max, r.length), 1);
    return new FakeRange(this, 1, 1, Math.max(this.rows.length, 1), numCols);
  }

  getRange(row, col, numRows, numCols) {
    return new FakeRange(this, row, col, numRows || 1, numCols || 1);
  }

  appendRow(values) {
    this.rows.push(values.slice());
  }

  clearContents() {
    this.rows = [];
  }

  setFrozenRows() {}
}

function makeSandbox() {
  const sheets = new Map();
  const logs = [];

  const spreadsheet = {
    getSheetByName: (name) => sheets.get(name) || null,
    insertSheet: (name) => {
      const sh = new FakeSheet(name);
      sheets.set(name, sh);
      return sh;
    }
  };

  const sandbox = {
    sheets,
    logs,
    console: { error: (...args) => logs.push(args.join(' ')), log: () => {} },
    Logger: { log: (...args) => logs.push(args.join(' ')) },
    SpreadsheetApp: {
      getActive: () => spreadsheet,
      openById: () => spreadsheet
    },
    PropertiesService: {
      getScriptProperties: () => ({ getProperty: () => null })
    },
    LockService: {
      getScriptLock: () => ({ tryLock: () => true, releaseLock: () => {} })
    },
    ContentService: {
      MimeType: { JSON: 'application/json' },
      createTextOutput: (content) => {
        const out = { content, mime: null };
        out.setMimeType = (mime) => { out.mime = mime; return out; };
        return out;
      }
    },
    HtmlService: {
      createHtmlOutput: (html) => {
        const out = { html };
        out.setTitle = () => out;
        return out;
      }
    },
    ScriptApp: { getService: () => ({ getUrl: () => 'https://example.test/exec' }) },
    Utilities: {
      DigestAlgorithm: { SHA_256: 'SHA_256' },
      getUuid: () => crypto.randomUUID(),
      computeDigest: (_algorithm, value) =>
        Array.from(crypto.createHash('sha256').update(String(value), 'utf8').digest())
    }
  };

  vm.createContext(sandbox);
  const source = fs.readFileSync(path.join(__dirname, 'Code.gs'), 'utf8');
  vm.runInContext(source, sandbox, { filename: 'Code.gs' });
  return sandbox;
}

// --- Helpers ---------------------------------------------------------------------------------

function post(env, payload) {
  const e = { postData: { contents: JSON.stringify(payload), type: 'application/json' } };
  const out = env.doPost(e);
  return JSON.parse(out.content);
}

function sheetRows(env, name) {
  const sh = env.sheets.get(name);
  return sh ? sh.rows.length : 0;
}

function fixture(env, overrides) {
  const base = JSON.parse(
    fs.readFileSync(path.join(__dirname, 'fixture-session.json'), 'utf8')
  );
  return Object.assign(base, overrides || {});
}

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

test('initSheet creates every tab with headers', () => {
  env = makeSandbox();
  env.initSheet();
  ['Devices', 'Sessions', 'Lines', 'Prices', 'SessionMap', 'Voids'].forEach((name) => {
    assert.ok(env.sheets.get(name), 'missing tab ' + name);
    assert.ok(env.sheets.get(name).rows.length >= 1, 'missing headers in ' + name);
  });
});

test('addRep mints a token that is stored only as a hash', () => {
  token = env.addRep('Test Rep');
  assert.ok(/^[0-9a-f]{64}$/.test(token), 'token should be 64 hex chars');
  const rows = env.sheets.get('Devices').rows;
  assert.strictEqual(rows.length, 3, 'initSheet mints "Rep One", then this adds a second');
  const stored = String(rows[2][0]);
  assert.strictEqual(stored.length, 64);
  assert.notStrictEqual(stored, token, 'plaintext token must never be stored');
  // Same digest the server will compute when the phone presents this token.
  assert.strictEqual(stored, crypto.createHash('sha256').update(token, 'utf8').digest('hex'));
});

test('date validation rejects impossible and malformed days', () => {
  assert.strictEqual(env.dateOrNull_('2026-02-31'), null);
  assert.strictEqual(env.dateOrNull_('2026-13-01'), null);
  assert.strictEqual(env.dateOrNull_('20-06-02'), null);
  assert.strictEqual(env.dateOrNull_('2026-06-02T00:00:00Z'), null);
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
  assert.strictEqual(sheetRows(env, 'Sessions'), 2, 'header + 1 session');
  assert.strictEqual(sheetRows(env, 'Lines'), 5, 'header + 4 lines');
});

test('lines are flattened per patch, raffle/owed flags preserved', () => {
  const rows = env.sheets.get('Lines').rows.slice(1);
  const byName = {};
  rows.forEach((r) => { byName[r[6]] = r; });

  assert.strictEqual(byName['Rackless'][9], 'TRUE', 'raffle flag');
  assert.strictEqual(byName['Mini Slam'][7], 'FALSE', 'owed line is not awarded-at-time');
  assert.strictEqual(byName['8-Ball on the Break'][7], 'TRUE');
  assert.strictEqual(byName['8-Ball on the Break'][5], '2026-06-02');
  assert.strictEqual(byName['8-Ball on the Break'][3], '12345');
  assert.strictEqual(rows.length, 4);
  assert.deepStrictEqual(rows.map((r) => r[10]), [0, 1, 2, 3], 'lineIndex is sequential');
});

test('re-sending the same session is idempotent', () => {
  const res = post(env, fixture(env, { token }));
  assert.strictEqual(res.ok, true);
  assert.strictEqual(sheetRows(env, 'Sessions'), 2, 'no duplicate session');
  assert.strictEqual(sheetRows(env, 'Lines'), 5, 'no duplicate lines');
});

test('a second rep on the same session adds rows and is independent', () => {
  const other = env.addRep('Other Rep');
  const rowsBefore = env.sheets.get('Lines').rows.length;

  const res = post(env, fixture(env, {
    token: other,
    syncId: '22222222-2222-4222-8222-222222222222'
  }));
  assert.strictEqual(res.ok, true, JSON.stringify(res));
  assert.strictEqual(sheetRows(env, 'Sessions'), 3, 'two uploads, one league session');
  assert.strictEqual(env.sheets.get('Lines').rows.length, rowsBefore + 4);
  assert.strictEqual(res.sessionReporters.length, 2, 'completeness should see both reps');

  // Rep #1 re-sends: only their own slice is replaced.
  post(env, fixture(env, { token }));
  assert.strictEqual(env.sheets.get('Sessions').rows.length, 3, 'other rep untouched');
  assert.strictEqual(env.sheets.get('Lines').rows.length, rowsBefore + 4);
});

test('SessionMap canonicalizes a differently-typed session name', () => {
  env.sheets.get('SessionMap').appendRow(['Summer  2026 ', 'Summer 2026']);
  const rowsBefore = env.sheets.get('Sessions').rows.length;
  const res = post(env, fixture(env, {
    token,
    syncId: '33333333-3333-4333-8333-333333333333',
    session: { name: 'summer 26', createdDate: '2026-05-01', exportedAt: '2026-07-20' }
  }));
  assert.strictEqual(res.ok, true);
  assert.strictEqual(env.sheets.get('Sessions').rows.length, rowsBefore + 1);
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
});

test('a rejected upload writes nothing', () => {
  const before = env.sheets.get('Lines').rows.length;
  post(env, fixture(env, { token: 'nope' }));
  assert.strictEqual(env.sheets.get('Lines').rows.length, before);
});

test('revoking a rep blocks future uploads but keeps their rows', () => {
  const linesBefore = env.sheets.get('Lines').rows.length;
  const hash = crypto.createHash('sha256').update(token, 'utf8').digest('hex');
  const row = env.sheets.get('Devices').rows.find((r) => String(r[0]) === hash);
  assert.ok(row, 'the rep that holds `token` should be findable by hash');
  const reporterId = String(row[1]);
  env.revokeRep(reporterId);
  const res = post(env, fixture(env, { token }));
  assert.strictEqual(res.ok, false);
  assert.strictEqual(res.error, 'unknown_token');
  assert.strictEqual(env.sheets.get('Lines').rows.length, linesBefore, 'rows are kept');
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

let failed = 0;
results.forEach(([status, name, message]) => {
  if (status === 'FAIL') failed++;
  console.log(`${status === 'PASS' ? 'ok  ' : 'FAIL'}  ${name}${message ? ' — ' + message : ''}`);
});
console.log(`\n${results.length - failed}/${results.length} passed`);
process.exit(failed === 0 ? 0 : 1);
