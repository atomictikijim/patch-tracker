/**
 * Patch Tracker — Google Sheets reporting pilot (Apps Script).
 *
 * Receives a finalized session from a rep's phone and merges it into this spreadsheet.
 * See README.md in this folder for setup and for the three Apps Script platform constraints
 * that shaped this code (no request headers, no HTTP status codes, 302-after-POST).
 *
 * Deploy as: Execute as = Me, Who has access = Anyone. The device token is the only gate.
 */

// ---------------------------------------------------------------------------------------------
// Layout
// ---------------------------------------------------------------------------------------------

var SHEETS = {
  devices: 'Devices',
  sessions: 'Sessions',
  lines: 'Lines',
  prices: 'Prices',
  sessionMap: 'SessionMap',
  voids: 'Voids'
};

var HEADERS = {
  devices: ['tokenHash', 'reporterId', 'reporterName', 'createdAt', 'lastUploadAt', 'revoked'],
  sessions: [
    'syncId', 'reporterId', 'sessionName', 'sessionKey', 'createdDate', 'exportedAt',
    'uploadedAt', 'lineCount', 'platform', 'appVersion'
  ],
  lines: [
    'syncId', 'reporterId', 'sessionKey', 'playerNumber', 'division', 'dateEarned',
    'patchName', 'awardedAtTime', 'fulfilledDate', 'optedForRaffle', 'lineIndex'
  ],
  prices: ['patchName', 'unitCostCents', 'effectiveFrom'],
  sessionMap: ['rawName', 'canonicalName'],
  voids: ['rowKey', 'voidedAt', 'voidedBy', 'note']
};

// syncId is column 0 and reporterId column 1 in both Sessions and Lines — replaceUpload_()
// depends on that, so don't reorder those headers.
var LIMITS = {
  maxAwards: 1000,
  maxBytes: 200 * 1024,
  lockMs: 30 * 1000
};

var PLAYER_NUMBER_LENGTH = 5;
var DIVISION_LENGTH = 3;
var SUPPORTED_SCHEMA = 1;

// Used only to pre-fill the tester page.
var FIXTURE_JSON = {
  schema: 1,
  syncId: '11111111-1111-4111-8111-111111111111',
  token: 'PASTE-YOUR-TOKEN-HERE',
  platform: 'android',
  appVersionName: '1.0',
  appVersionCode: 8,
  session: { name: 'Summer 2026', createdDate: '2026-05-01', exportedAt: '2026-07-20' },
  awards: [
    {
      playerNumber: '12345',
      division: '012',
      dateEarned: '2026-06-02',
      patches: [
        { name: '8-Ball on the Break', awardedAtTime: true, fulfilledDate: null, optedForRaffle: false },
        { name: 'Mini Slam', awardedAtTime: false, fulfilledDate: null, optedForRaffle: false }
      ]
    },
    {
      playerNumber: '67890',
      division: '012',
      dateEarned: '2026-06-09',
      patches: [
        { name: 'Rackless', awardedAtTime: false, fulfilledDate: null, optedForRaffle: true },
        { name: '9-Ball on the Break', awardedAtTime: true, fulfilledDate: null, optedForRaffle: false }
      ]
    }
  ]
};

// ---------------------------------------------------------------------------------------------
// One-time setup — run initSheet() from the editor, then copy the token out of the log.
// ---------------------------------------------------------------------------------------------

/**
 * Creates any missing tabs and headers, and mints the first rep token if the Devices tab is
 * empty. Safe to run repeatedly. Prints the plaintext token ONCE — it is stored hashed only.
 */
function initSheet() {
  var ss = spreadsheet_();

  Object.keys(SHEETS).forEach(function (key) {
    var name = SHEETS[key];
    var sh = ss.getSheetByName(name);
    if (!sh) sh = ss.insertSheet(name);
    var headers = HEADERS[key];
    var current = sh.getRange(1, 1, 1, headers.length).getValues()[0];
    var matches = headers.every(function (h, i) { return String(current[i]) === h; });
    if (!matches) {
      sh.getRange(1, 1, 1, headers.length).setValues([headers]).setFontWeight('bold');
      sh.setFrozenRows(1);
    }
  });

  var devices = sheet_(SHEETS.devices);
  if (devices.getLastRow() < 2) {
    addRep('Rep One');
  } else {
    Logger.log('Devices already has %s rep(s); no new token minted.', devices.getLastRow() - 1);
  }
}

/**
 * Mints a new per-rep token and returns it. Copy the value NOW — only its SHA-256 hash is kept.
 * @param {string} reporterName Friendly label shown in reports, e.g. "Dana".
 * @return {string} the plaintext token to paste into that rep's phone.
 */
function addRep(reporterName) {
  var token = newToken_();
  var reporterId = 'rep-' + Utilities.getUuid().slice(0, 8);
  sheet_(SHEETS.devices).appendRow([
    sha256Hex_(token),
    reporterId,
    String(reporterName || reporterId),
    new Date().toISOString(),
    '',
    'FALSE'
  ]);
  Logger.log('New rep "%s" (%s). Token (copy now, shown once):\n%s',
    reporterName || reporterId, reporterId, token);
  return token;
}

/**
 * Revokes a rep by id. Their existing rows stay; only future uploads are rejected.
 * @param {string} reporterId e.g. "rep-1a2b3c4d"
 */
function revokeRep(reporterId) {
  var sh = sheet_(SHEETS.devices);
  var values = sh.getDataRange().getValues();
  for (var i = 1; i < values.length; i++) {
    if (String(values[i][1]) === String(reporterId)) {
      sh.getRange(i + 1, 6).setValue('TRUE');
      Logger.log('Revoked %s', reporterId);
      return;
    }
  }
  Logger.log('No such reporterId: %s', reporterId);
}

// ---------------------------------------------------------------------------------------------
// HTTP
// ---------------------------------------------------------------------------------------------

/**
 * Ingest endpoint. The app POSTs JSON here; the tester page POSTs a form field named `payload`.
 * Always returns HTTP 200 — Apps Script can't set status codes — so callers must check the
 * `ok` field of the JSON body, not the HTTP status.
 */
function doPost(e) {
  var lock = LockService.getScriptLock();
  if (!lock.tryLock(LIMITS.lockMs)) {
    return json_({ ok: false, error: 'busy' });
  }
  try {
    return handleUpload_(e);
  } catch (err) {
    console.error(err);
    return json_({ ok: false, error: 'server_error', detail: String(err) });
  } finally {
    lock.releaseLock();
  }
}

/**
 * GET is the phone tester page, or a small JSON read for the owner's own use:
 *   ?action=sessions  -> known session keys and names
 *   ?action=health    -> { ok: true }
 */
function doGet(e) {
  var action = e && e.parameter ? String(e.parameter.action || '') : '';

  if (action === 'health') {
    return json_({ ok: true, schema: SUPPORTED_SCHEMA });
  }
  if (action === 'sessions') {
    return json_({ ok: true, sessions: knownSessions_() });
  }
  return testerPage_();
}

function handleUpload_(e) {
  var body = readPayload_(e);
  if (!body) return json_({ ok: false, error: 'empty_body' });
  if (body.length > LIMITS.maxBytes) return json_({ ok: false, error: 'payload_too_large' });

  var p;
  try {
    p = JSON.parse(body);
  } catch (_) {
    return json_({ ok: false, error: 'invalid_json' });
  }

  // Token travels in the JSON body: doPost(e) exposes no request headers at all, so an
  // "Authorization: Bearer" header never reaches this function.
  var device = authenticate_(p.token);
  if (!device) return json_({ ok: false, error: 'unknown_token' });

  if (Number(p.schema) !== SUPPORTED_SCHEMA) {
    return json_({ ok: false, error: 'schema_unsupported', supported: SUPPORTED_SCHEMA });
  }

  var syncId = String(p.syncId || '').trim();
  if (!syncId) return json_({ ok: false, error: 'missing_syncId' });

  var session = p.session || {};
  var sessionName = String(session.name || '').trim();
  if (!sessionName) return json_({ ok: false, error: 'missing_session_name' });

  var createdDate = dateOrNull_(session.createdDate);
  if (!createdDate) return json_({ ok: false, error: 'invalid_date', field: 'session.createdDate' });
  var exportedAt = dateOrNull_(session.exportedAt);
  if (!exportedAt) return json_({ ok: false, error: 'invalid_date', field: 'session.exportedAt' });

  var awards = Array.isArray(p.awards) ? p.awards : [];
  if (awards.length > LIMITS.maxAwards) {
    return json_({ ok: false, error: 'too_many_awards', max: LIMITS.maxAwards });
  }

  // The league session this upload belongs to: an owner-curated canonical name if the rep's
  // typing has been mapped, otherwise the name as typed (normalized).
  var canonical = canonicalSessionName_(sessionName);
  var sessionKey = normalizeName_(canonical || sessionName);

  var lineRows = [];
  var skippedAwards = 0;
  var lineIndex = 0;

  for (var i = 0; i < awards.length; i++) {
    var award = awards[i] || {};

    var playerNumber = digits_(award.playerNumber, PLAYER_NUMBER_LENGTH);
    if (!playerNumber) {
      return json_({ ok: false, error: 'invalid_player_number', awardIndex: i });
    }

    var division = String(award.division == null ? '' : award.division).trim();
    if (division !== '' && !digits_(division, DIVISION_LENGTH)) {
      return json_({ ok: false, error: 'invalid_division', awardIndex: i });
    }

    var dateEarned = dateOrNull_(award.dateEarned);
    if (!dateEarned) {
      return json_({ ok: false, error: 'invalid_date', field: 'awards[].dateEarned', awardIndex: i });
    }

    var patches = Array.isArray(award.patches) ? award.patches : [];
    if (!patches.length) {
      skippedAwards++;
      continue; // an award entry with no patch lines carries nothing to report
    }

    for (var j = 0; j < patches.length; j++) {
      var patch = patches[j] || {};
      var patchName = String(patch.name || '').trim();
      if (!patchName) {
        return json_({ ok: false, error: 'missing_patch_name', awardIndex: i, patchIndex: j });
      }

      var awardedAtTime = truthy_(patch.awardedAtTime);
      var optedForRaffle = truthy_(patch.optedForRaffle);

      // Mirrors the app: a raffle-opted or awarded-at-the-time line never carries a
      // fulfilled date, and a date would only confuse the reports.
      var fulfilledDate = null;
      if (!awardedAtTime && !optedForRaffle) {
        var rawFulfilled = patch.fulfilledDate;
        if (rawFulfilled !== null && rawFulfilled !== undefined && String(rawFulfilled).trim() !== '') {
          fulfilledDate = dateOrNull_(rawFulfilled);
          if (!fulfilledDate) {
            return json_({
              ok: false, error: 'invalid_date', field: 'awards[].patches[].fulfilledDate',
              awardIndex: i, patchIndex: j
            });
          }
        }
      }

      lineRows.push([
        syncId, device.reporterId, sessionKey, playerNumber, division, dateEarned,
        patchName,
        awardedAtTime ? 'TRUE' : 'FALSE',
        fulfilledDate || '',
        optedForRaffle ? 'TRUE' : 'FALSE',
        lineIndex
      ]);
      lineIndex++;
    }
  }

  var sessionRow = [
    syncId, device.reporterId, canonical || sessionName, sessionKey, createdDate, exportedAt,
    new Date().toISOString(), lineRows.length,
    String(p.platform || ''), buildAppVersion_(p)
  ];

  // Replace this rep's rows for this syncId, leaving every other rep's rows untouched.
  replaceUpload_(SHEETS.sessions, HEADERS.sessions, syncId, device.reporterId, [sessionRow]);
  replaceUpload_(SHEETS.lines, HEADERS.lines, syncId, device.reporterId, lineRows);
  touchDevice_(device.reporterId);

  return json_({
    ok: true,
    reporterId: device.reporterId,
    sessionKey: sessionKey,
    lines: lineRows.length,
    skippedAwards: skippedAwards,
    unpriced: unpricedPatches_(lineRows),
    sessionReporters: reportersFor_(sessionKey)
  });
}

// ---------------------------------------------------------------------------------------------
// Storage
// ---------------------------------------------------------------------------------------------

/**
 * Replaces every row of [sheetName] whose (column 0, column 1) match (syncId, reporterId).
 * Rewrites the sheet, which means hand edits to Sessions/Lines are lost on that rep's next
 * upload — that is exactly why `voided` lives in its own Voids tab, keyed by rowKey, instead of
 * being a column that a rewrite would silently clear.
 */
function replaceUpload_(sheetName, headers, syncId, reporterId, newRows) {
  var sh = sheet_(sheetName);
  var values = sh.getLastRow() > 0 ? sh.getDataRange().getValues() : [];
  var keep = [];
  for (var i = 1; i < values.length; i++) {
    var row = values[i];
    if (String(row[0]) === syncId && String(row[1]) === reporterId) continue;
    keep.push(row);
  }

  sh.clearContents();
  sh.getRange(1, 1, 1, headers.length).setValues([headers]).setFontWeight('bold');
  sh.setFrozenRows(1);
  if (keep.length) {
    sh.getRange(2, 1, keep.length, headers.length).setValues(keep);
  }
  if (newRows.length) {
    sh.getRange(2 + keep.length, 1, newRows.length, headers.length).setValues(newRows);
  }
}

function authenticate_(token) {
  if (!token) return null;
  var hash = sha256Hex_(String(token));
  var values = sheet_(SHEETS.devices).getDataRange().getValues();
  for (var i = 1; i < values.length; i++) {
    var row = values[i];
    if (String(row[0]) !== hash) continue;
    if (truthy_(row[5])) return null; // revoked
    return { reporterId: String(row[1]), reporterName: String(row[2]) };
  }
  return null;
}

function touchDevice_(reporterId) {
  var sh = sheet_(SHEETS.devices);
  var values = sh.getDataRange().getValues();
  for (var i = 1; i < values.length; i++) {
    if (String(values[i][1]) === reporterId) {
      sh.getRange(i + 1, 5).setValue(new Date().toISOString());
      return;
    }
  }
}

/** Patch names that appear in this upload but have no price row at all. */
function unpricedPatches_(lineRows) {
  var priced = {};
  var priceValues = sheet_(SHEETS.prices).getDataRange().getValues();
  for (var i = 1; i < priceValues.length; i++) {
    var name = String(priceValues[i][0]).trim();
    if (name) priced[normalizeName_(name)] = true;
  }
  var missing = {};
  for (var r = 0; r < lineRows.length; r++) {
    var patchName = String(lineRows[r][6]);
    if (!priced[normalizeName_(patchName)]) missing[patchName] = true;
  }
  return Object.keys(missing).sort();
}

/** Which reps have uploaded to this league session, for a "3 of 4 reported" view. */
function reportersFor_(sessionKey) {
  var seen = {};
  var values = sheet_(SHEETS.sessions).getDataRange().getValues();
  for (var i = 1; i < values.length; i++) {
    if (String(values[i][3]) === sessionKey) seen[String(values[i][1])] = true;
  }
  return Object.keys(seen).sort();
}

function knownSessions_() {
  var byKey = {};
  var values = sheet_(SHEETS.sessions).getDataRange().getValues();
  for (var i = 1; i < values.length; i++) {
    var key = String(values[i][3]);
    if (!key) continue;
    byKey[key] = String(values[i][2]);
  }
  return Object.keys(byKey).sort().map(function (k) {
    return { sessionKey: k, sessionName: byKey[k] };
  });
}

function canonicalSessionName_(rawName) {
  var key = normalizeName_(rawName);
  var values = sheet_(SHEETS.sessionMap).getDataRange().getValues();
  for (var i = 1; i < values.length; i++) {
    if (normalizeName_(values[i][0]) === key) {
      var canonical = String(values[i][1]).trim();
      return canonical || null;
    }
  }
  return null;
}

// ---------------------------------------------------------------------------------------------
// Phone tester page
// ---------------------------------------------------------------------------------------------

function testerPage_() {
  var payload = JSON.stringify(FIXTURE_JSON, null, 2);
  var html = [
    '<!doctype html><html><head><meta charset="utf-8">',
    '<meta name="viewport" content="width=device-width, initial-scale=1">',
    '<title>Patch Tracker — test upload</title>',
    '<style>',
    'body{font:16px system-ui,sans-serif;margin:0;padding:16px;max-width:640px}',
    'h1{font-size:20px;margin:0 0 4px}p{color:#444;margin:0 0 12px}',
    'textarea{width:100%;height:300px;font:13px ui-monospace,monospace;padding:8px;box-sizing:border-box}',
    'button{margin-top:12px;padding:14px 20px;font-size:17px;width:100%}',
    'code{background:#f2f2f2;padding:1px 4px}',
    '</style></head><body>',
    '<h1>Patch Tracker — test upload</h1>',
    '<p>1. Paste the rep token over <code>PASTE-YOUR-TOKEN-HERE</code>.',
    ' 2. Tap <em>Send test upload</em>. 3. The JSON result appears, and the row lands in the',
    ' <code>Sessions</code> and <code>Lines</code> tabs.</p>',
    '<form method="post" action="', escapeAttribute_(ScriptApp.getService().getUrl()), '">',
    '<textarea name="payload" spellcheck="false">', escapeHtml_(payload), '</textarea>',
    '<button type="submit">Send test upload</button>',
    '</form>',
    '<p>Send it twice with the same <code>syncId</code> and the sheet should still hold exactly',
    ' one session and the same line count — that is the idempotency check.</p>',
    '</body></html>'
  ].join('');

  return HtmlService.createHtmlOutput(html).setTitle('Patch Tracker — test upload');
}

// ---------------------------------------------------------------------------------------------
// Helpers
// ---------------------------------------------------------------------------------------------

function readPayload_(e) {
  // Form posts from the tester page arrive as a field; the app posts a raw JSON body.
  if (e && e.parameter && e.parameter.payload) return String(e.parameter.payload);
  return e && e.postData ? String(e.postData.contents || '') : '';
}

function json_(obj) {
  // Apps Script cannot set an HTTP status code, so success/failure is carried by `ok`.
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}

function spreadsheet_() {
  var id = PropertiesService.getScriptProperties().getProperty('SPREADSHEET_ID');
  if (id) return SpreadsheetApp.openById(id);
  var active = SpreadsheetApp.getActive();
  if (!active) {
    throw new Error('No active spreadsheet. Bind this script to the Sheet, or set the ' +
      'SPREADSHEET_ID script property.');
  }
  return active;
}

function sheet_(name) {
  var sh = spreadsheet_().getSheetByName(name);
  if (!sh) throw new Error('Missing tab "' + name + '". Run initSheet() once from the editor.');
  return sh;
}

function normalizeName_(value) {
  return String(value == null ? '' : value).trim().replace(/\s+/g, ' ').toLowerCase();
}

function digits_(value, length) {
  var s = String(value == null ? '' : value).replace(/\s+/g, '');
  return new RegExp('^\\d{' + length + '}$').test(s) ? s : null;
}

/** Accepts a strict yyyy-MM-dd calendar day; rejects 2026-02-31 and other rollovers. */
function dateOrNull_(value) {
  if (value === null || value === undefined) return null;
  var s = String(value).trim();
  if (!/^\d{4}-\d{2}-\d{2}$/.test(s)) return null;
  var parts = s.split('-');
  var y = Number(parts[0]), m = Number(parts[1]), d = Number(parts[2]);
  var dt = new Date(Date.UTC(y, m - 1, d));
  if (dt.getUTCFullYear() !== y || dt.getUTCMonth() !== m - 1 || dt.getUTCDate() !== d) return null;
  return s;
}

/** Sheet booleans come back as boolean or 'TRUE'/'FALSE' depending on how they were written. */
function truthy_(value) {
  if (value === true) return true;
  if (value === false || value === null || value === undefined) return false;
  var s = String(value).trim().toLowerCase();
  return s === 'true' || s === '1' || s === 'yes';
}

function buildAppVersion_(payload) {
  var name = payload.appVersionName == null ? '' : String(payload.appVersionName);
  var code = payload.appVersionCode == null ? '' : String(payload.appVersionCode);
  if (name && code) return name + ' (' + code + ')';
  return name || code;
}

function newToken_() {
  // 64 hex chars of randomness (two UUIDs, dashes stripped).
  return (Utilities.getUuid() + Utilities.getUuid()).replace(/-/g, '');
}

function sha256Hex_(value) {
  return Utilities.computeDigest(Utilities.DigestAlgorithm.SHA_256, value)
    .map(function (b) {
      var v = (b < 0 ? b + 256 : b).toString(16);
      return v.length === 1 ? '0' + v : v;
    })
    .join('');
}

function escapeHtml_(value) {
  return String(value)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;');
}

function escapeAttribute_(value) {
  return escapeHtml_(value).replace(/"/g, '&quot;');
}
