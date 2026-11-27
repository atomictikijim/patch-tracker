# Google Sheets reporting pilot (Apps Script)

The ingest half of [`WEB_REPORTING_PLAN.md`](../../WEB_REPORTING_PLAN.md), drafted as a working
Apps Script web app so one upload can be tested from a phone before any app-side sync code exists.

**What this does:** receives a finalized session as JSON and merges it into one spreadsheet,
idempotently, scoped to the rep who sent it.

**What this does not do (yet):** compute costs, render reports, or talk to the apps. `Prices`,
`Voids` and the report formulas are laid out but empty — see "Next steps" at the bottom.

---

## Three Apps Script constraints that shaped this code

These are hard platform limits, not choices. They are the reason the payload looks the way it
does, so read them before changing the contract.

1. **`doPost(e)` cannot see request headers.** Google closed the feature request
   ([issuetracker 67764685](https://issuetracker.google.com/issues/67764685)) as unlikely to be
   implemented. An `Authorization: Bearer …` header never arrives. **The token therefore travels
   as a `token` field in the JSON body** — on both hosts, so the app keeps one code path.
2. **Responses always have HTTP status 200.** `ContentService` cannot set 401/400/429. Success and
   failure are carried by the JSON body instead: always check **`ok`**, never the HTTP status.
3. **A POST is answered with a 302** to a one-time `script.googleusercontent.com` URL that serves
   the body over GET. A client that refuses redirects on POST, or resends the POST to that URL,
   fails. Both `HttpURLConnection` and `URLSession` follow this by default — verify it on device
   before trusting a sync button.

---

## Setup (about 5 minutes)

1. Create a new Google Sheet. Name it something like `Patch Tracker — League Reports`.
2. **Extensions → Apps Script**. Delete the starter `myFunction`, paste [`Code.gs`](Code.gs).
3. Add the manifest: in the editor, **Project Settings → "Show `appsscript.json` manifest file"**,
   then paste [`appsscript.json`](appsscript.json). (`ANYONE_ANONYMOUS` is what lets a phone POST
   without a Google sign-in.)
4. Save, then run **`initSheet`** once from the editor and approve the authorization prompt. It
   creates every tab and header, then mints the first rep token.
5. Open **Execution log** and copy the token it printed. It is shown **once** — only its SHA-256
   hash is stored. If you lose it, run `addRep('Name')` to mint another.
6. **Deploy → New deployment → Web app**, with:
   - Execute as: **Me**
   - Who has access: **Anyone**
   Copy the `/exec` URL.
7. Open that URL **on the phone**. It's the test page.

## Test one upload from a phone

1. On the phone, open the `/exec` URL.
2. In the text box, replace `PASTE-YOUR-TOKEN-HERE` with the token from step 5.
3. Tap **Send test upload**. The JSON result appears in the browser, e.g.
   `{"ok":true,"reporterId":"rep-…","sessionKey":"summer 2026","lines":4,…}`.
4. Check the Sheet: one row in **Sessions**, four in **Lines**.

**Idempotency check:** tap Send again without changing anything. `Sessions` should still hold
exactly one row for that `syncId` and `Lines` the same four — a resend replaces that rep's rows
rather than appending. Change the `syncId` and you get a second session, as you should.

The same payload is in [`fixture-session.json`](fixture-session.json), which is also what the
test page is pre-filled with. From a computer:

```bash
curl -sS -L -X POST "$EXEC_URL" \
  -H 'Content-Type: application/json' \
  --data-binary @fixture-session.json
```

`-L` matters: without it you'll see the 302 and no body.

Expect `"unpriced"` to list all four patch names until you fill in the **Prices** tab — that's
intended, it's the owner's to-do list, not an error.

---

## Sheet tabs

| Tab | Purpose |
| --- | --- |
| `Devices` | One row per rep: `tokenHash`, `reporterId`, `reporterName`, `createdAt`, `lastUploadAt`, `revoked`. Never store a plaintext token here. |
| `Sessions` | One row per **upload** — `syncId`, `reporterId`, `sessionName`, `sessionKey`, `createdDate`, `exportedAt`, `uploadedAt`, `lineCount`, `platform`, `appVersion`. Several reps uploading the same league session produce several rows sharing one `sessionKey`. |
| `Lines` | One row per patch line. Group by `sessionKey` for league-level reports; `reporterId` says who recorded it. |
| `Prices` | `patchName`, `unitCostCents`, `effectiveFrom`. **Integer cents.** Empty means "unpriced". |
| `SessionMap` | `rawName` → `canonicalName`. Maps "summer" / "Summer '26" onto one league session. |
| `Voids` | `rowKey`, `voidedAt`, `voidedBy`, `note`. Excludes a line from cost without deleting it. |

### Why `Voids` is a separate tab

An upload **rewrites** `Sessions` and `Lines` for that reporter's `syncId`. A `voided` column
would therefore be silently cleared the next time that rep re-sent the session. Keeping voids in
their own tab, keyed by `reporterId|syncId|lineIndex`, survives every re-upload — and never
deletes the audit trail on a sheet that drives money.

## Managing reps

- **Add:** run `addRep('Dana')` from the editor; copy the token it prints.
- **Remove:** `revokeRep('rep-1a2b3c4d')`. Their existing rows stay; future uploads get
  `{"ok":false,"error":"unknown_token"}`.
- One token per rep, **never a shared league token** — rows must be attributable, and one rep's
  resend must not be able to touch another's data.

## Response reference

| `ok` | `error` | Meaning |
| --- | --- | --- |
| `true` | — | Stored. `lines`, `skippedAwards`, `unpriced`, `sessionReporters` returned. |
| `false` | `unknown_token` | Token missing, wrong, or revoked. |
| `false` | `schema_unsupported` | Payload `schema` is not `1`. |
| `false` | `invalid_json` / `empty_body` / `payload_too_large` | Malformed or > 200 KB. |
| `false` | `invalid_date` | A date isn't a real `yyyy-MM-dd` day (`2026-02-31` is rejected). |
| `false` | `invalid_player_number` / `invalid_division` | Must be 5 digits / 3 digits (or blank). |
| `false` | `busy` | Another upload held the script lock for 30 s. Retry. |
| `false` | `server_error` | Unexpected — check **Executions** in the Apps Script editor. |

## Troubleshooting

- **Blank page or "not found"** — the deployment URL changed. Re-copy it from
  **Deploy → Manage deployments** (each *new* deployment gets a new URL; edit the existing one to
  keep the same URL).
- **A change to `Code.gs` didn't take effect** — you must deploy a **new version**; editing the
  script doesn't update the live web app.
- **Rows appear but no photos/names** — by design. See the plan's "Data protection" section.

## Next steps (not built)

1. A `Report` tab: `QUERY`/`SUMIFS` over `Lines` grouped by `sessionKey` and `patchName`, excluding
   `optedForRaffle` and any `Voids` rows.
2. Price lookup with `effectiveFrom` so a re-price doesn't rewrite past seasons.
3. The "possible duplicates" view: same `playerNumber` + `patchName` + `division` + `dateEarned`
   from two different `reporterId`s.
4. App-side `SyncClient` (Android `HttpURLConnection`, iOS `URLSession`) — token in body, follow the
   302, check `ok`.
