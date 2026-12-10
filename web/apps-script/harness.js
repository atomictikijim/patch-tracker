/**
 * The Apps Script sandbox: Code.gs loaded into a `vm` context with every Google global stubbed,
 * including an in-memory spreadsheet. Shared by `Code.test.js` (the unit tests) and
 * `verify-clients.js` (the phone-payload contract check) so there is one fake, not two.
 */

'use strict';

const fs = require('fs');
const path = require('path');
const vm = require('vm');
const crypto = require('crypto');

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

  // Recorded per row, and deliberately not cleared by clearContents, because Sheets does not clear
  // formatting there either — that is what a stale bold title does on a shorter refresh.
  setFontWeight(weight) {
    const bold = String(weight).toLowerCase() === 'bold';
    for (let r = 0; r < this.numRows; r++) {
      if (bold) this.sheet.boldRows.add(this.row + r);
      else this.sheet.boldRows.delete(this.row + r);
    }
    return this;
  }

  setNumberFormat() {
    return this;
  }
}

class FakeSheet {
  constructor(name) {
    this.name = name;
    this.rows = [];
    this.boldRows = new Set();
  }

  getLastRow() {
    return this.rows.length;
  }

  /** A new spreadsheet has 1000 rows, and a refresh can only reset the grid it can see. */
  getMaxRows() {
    return Math.max(this.rows.length, 1000);
  }

  getDataRange() {
    const numCols = this.rows.reduce((max, r) => Math.max(max, r.length), 1);
    return new FakeRange(this, 1, 1, Math.max(this.rows.length, 1), numCols);
  }

  getRange(row, col, numRows, numCols) {
    return new FakeRange(this, row, col, numRows || 1, numCols || 1);
  }

  insertColumnAfter(position) {
    this.rows.forEach((row) => { row.splice(position, 0, ''); });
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

  const properties = new Map();

  const spreadsheet = {
    getSheetByName: (name) => sheets.get(name) || null,
    insertSheet: (name) => {
      const sh = new FakeSheet(name);
      sheets.set(name, sh);
      return sh;
    },
    deleteSheet: (sh) => { sheets.delete(sh.name); }
  };

  // The menu/prompt/dialog surface is scripted rather than drawn: `uiResponses` is a queue of
  // { button: 'OK' | 'CANCEL', text: 'typed' } that each prompt() consumes in turn, and `uiAlerts`
  // records every alert() so a test can read what the owner was told.
  const uiResponses = [];
  const uiAlerts = [];

  const sandbox = {
    sheets,
    logs,
    console: { error: (...args) => logs.push(args.join(' ')), log: () => {} },
    Logger: { log: (...args) => logs.push(args.join(' ')) },
    SpreadsheetApp: {
      getActive: () => spreadsheet,
      openById: () => spreadsheet,
      Button: { OK: 'OK', CANCEL: 'CANCEL' },
      ButtonSet: { OK: 'OK_BUTTONS', OK_CANCEL: 'OK_CANCEL_BUTTONS' },
      getUi: () => ({
        // The Ui object carries Button and ButtonSet itself, which is how prompt() callers spell
        // them: ui.ButtonSet.OK_CANCEL and ui.Button.OK.
        Button: { OK: 'OK', CANCEL: 'CANCEL' },
        ButtonSet: { OK: 'OK_BUTTONS', OK_CANCEL: 'OK_CANCEL_BUTTONS' },
        createMenu: () => {
          const menu = {
            items: [],
            addItem(caption, fn) {
              menu.items.push([caption, fn]);
              return menu;
            },
            addToUi() {
              sandbox.uiMenu = menu;
              return menu;
            }
          };
          return menu;
        },
        prompt: () => {
          const next = uiResponses.shift() || { button: 'CANCEL' };
          return {
            getSelectedButton: () => next.button,
            getResponseText: () => String(next.text == null ? '' : next.text)
          };
        },
        alert: (message) => {
          uiAlerts.push(String(message));
        }
      })
    },
    PropertiesService: {
      getScriptProperties: () => ({
        getProperty: (key) => (properties.has(key) ? properties.get(key) : null),
        setProperty: (key, value) => { properties.set(key, String(value)); }
      })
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

  sandbox.uiResponses = uiResponses;
  sandbox.uiAlerts = uiAlerts;
  sandbox.uiMenu = null;

  vm.createContext(sandbox);
  vm.runInContext(fs.readFileSync(path.join(__dirname, 'Code.gs'), 'utf8'), sandbox, {
    filename: 'Code.gs'
  });
  return sandbox;
}

// --- Helpers ---------------------------------------------------------------------------------

/** Fresh spreadsheet with headers and one rep. */
function freshEnv(repName) {
  const env = makeSandbox();
  env.initSheet();
  return { env, token: env.addRep(repName || 'Test Rep') };
}

/** A copy of the script's own fixture, so the two can never drift apart. */
function fixture(env, overrides) {
  const base = JSON.parse(JSON.stringify(env.FIXTURE_JSON));
  return Object.assign(base, overrides || {});
}

function post(env, payload) {
  const out = env.doPost({ postData: { contents: JSON.stringify(payload), type: 'application/json' } });
  return JSON.parse(out.content);
}

function rowsOf(env, name) {
  return env.sheets.get(name).rows;
}

/** The report's detail row for a (session, patch) pair, or undefined. */
function reportRow(env, sessionKey, patchName) {
  return rowsOf(env, 'Report').find(
    (r) => String(r[0]) === sessionKey && String(r[1]) === patchName
  );
}

function totalRow(env) {
  return rowsOf(env, 'Report').find((r) => String(r[0]) === 'Total');
}

function priceRow(env, patchName, cents, effectiveFrom) {
  env.sheets.get('Prices').appendRow([patchName, cents, effectiveFrom || '']);
}

/** A generated per-rep tab's rows, or undefined when the tab does not exist. */
function repTab(env, repName, division) {
  const sh = env.sheets.get(repName + ' · ' + division);
  return sh ? sh.rows : undefined;
}

function voidRow(env, rowKey) {
  env.sheets.get('Voids').appendRow([rowKey, '2026-07-21', 'owner', 'duplicate']);
}

/** The 1-based rows a tab has in bold, sorted — the sheet keeps bold on a row clearContents emptied. */
function boldRows(env, name) {
  return Array.from(env.sheets.get(name).boldRows).sort((a, b) => a - b);
}

module.exports = {
  makeSandbox,
  freshEnv,
  fixture,
  post,
  rowsOf,
  reportRow,
  totalRow,
  repTab,
  priceRow,
  voidRow,
  boldRows
};
