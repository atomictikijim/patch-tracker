# Patch Tracker — Web Reporting Repository Plan

An implementation plan for the **online reporting repository**: the web-hosted portion that
receives finished sessions from the Android/iOS apps and lets the league owner pull reports of
how many patches were given out and what they cost.

Companion to the apps documented in `CLAUDE.md` / `FEATURES.md`. This plan covers **only** the
web side and the app-side contract it needs; the app's own cost features are a separate, earlier
slice (see "Phases" below).

**Status:** plan of record. The Google pilot in `web/apps-script/` implements the ingest contract
and the issued/cost report below; neither app has sync code yet, and the host choice is still the
owner's to confirm.

---

## Scope

**In scope**

- An **ingest endpoint** that accepts a finalized session from **each rep's** phone into one shared league spreadsheet. *(Superseded 2026-12-04: a session may be uploaded before it is finalized, so the report shows a running count — see `docs/superpowers/specs/2026-12-04-sync-before-finalize-design.md`, which also adds a pull for restore, `…-restore-from-league-report-design.md`.)*
- A **store** that survives independent of any one device (the app's local SQLite stays the
  source of truth for data entry).
- **Owner-only reports**: patch counts by type/division/team/session/date, and their cost.
- A **price list** the owner maintains (patch type → unit cost, with effective dates).
- Per-device access control, so one rep's phone can upload and nothing else can.

**Explicitly out of scope for v1**

- Real-time two-way sync. The phone is authoritative; the repository is a reporting copy.
- Replacing the existing `.zip` backup. That remains the offline archive; `session.json` is
  reused as the wire format so the two stay aligned.
- Photos. Faces of players plus megabytes for zero reporting value.
- Player names, phone numbers, emails. Player **number** only; the owner already has the roster.
- Multi-league / multi-tenant. One league per deployment until proven otherwise.
- Editing awards on the web. Reports are read-only over what the phone sent.

---

## What the apps send (freeze this first)

This contract is deliberately **host-independent**, so choosing WordPress vs Google later
changes nothing on the phone. It is also the one part that is expensive to change once historical
reports exist, so it is designed before the host.

### Payload

`POST {ingestUrl}` — `Content-Type: application/json`, with the device token in the body as
`"token"` (see the rules table: Apps Script cannot read request headers, so a bearer header
would not work on the recommended host).

```json
{
  "schema": 1,
  "token": "<device-token>",
  "syncId": "6f1c2a9e-...",
  "platform": "android",
  "appVersionName": "1.0",
  "appVersionCode": 8,
  "session": {
    "name": "Summer 2026",
    "createdDate": "2026-05-01",
    "exportedAt": "2026-07-20"
  },
  "awards": [
    {
      "playerNumber": "12345",
      "division": "012",
      "dateEarned": "2026-06-02",
      "patches": [
        { "name": "8-Ball on the Break", "awardedAtTime": true,  "fulfilledDate": null, "optedForRaffle": false },
        { "name": "Mini Slam",          "awardedAtTime": false, "fulfilledDate": null, "optedForRaffle": false },
        { "name": "Rackless",           "awardedAtTime": false, "fulfilledDate": null, "optedForRaffle": true  }
      ]
    }
  ]
}
```

Every field already exists on both platforms — this is `SessionBackupData` minus photos and
minus player names. The app-side work is a serializer plus two model fields, not a new export
pipeline.

### Rules

| Rule | Why |
| --- | --- |
| **Dates are calendar days (`yyyy-MM-dd`), never instants.** | iOS stores `Date` at local midnight, so a timestamp would shift a day across timezones. Parse and store as a plain date string. |
| **`syncId` is a UUID generated on the device when the session is created.** | `Session.id` is a per-device autoincrement (Android) / `PersistentIdentifier` (iOS) — neither is globally unique. |
| **Idempotency key is `(leagueId, reporterId, syncId)`. Re-upload replaces *that reporter's* rows for that session, never another rep's.** | Finalize makes a session immutable, so replacement is a no-op. Never diff — the two platforms don't guarantee identical line ordering. |
| **League-session grouping is by normalized session name, not `syncId`.** | Each rep's phone has its own local `Session` row for "Summer 2026", so one league session arrives as N separate uploads that the report merges. |
| **`leagueId` comes from the token, never the body.** | Otherwise one rep can write into another league's reports. |
| **Patch types are referenced by `name`, not id.** | `patch_types.name` is unique on both platforms; the numeric id is per-device and meaningless elsewhere. |
| **The token travels in the JSON body, not an `Authorization` header.** | Apps Script cannot read request headers at all (Google closed the request as won't-fix), so a body field is the only transport that works on both hosts. The app keeps one code path. |
| **Failure is signalled by `{"ok":false,"error":"…"}` in the body, not by an HTTP status.** | Apps Script always returns HTTP 200 and cannot set 4xx/5xx. Clients must check `ok`. |
| **Prices are never sent.** The server prices each line at report time. | A stale phone must not be able to under-report spend. |
| **Rejections are machine-readable.** `{ "error": "unknown_token" }` / `invalid_date` / `payload_too_large` / `schema_unsupported` so the app can say something useful. | Silent failure is the default bug in this codebase's file paths (see the review notes); don't repeat it here. |
| **Caps:** ≤ 1,000 awards and ≤ 200 KB per request; one request per session. | Bounds the work any single token can cause. |
| **Unknown patch names are accepted and flagged `unpriced`**, not rejected. | A rep adding a custom patch type must never be blocked by the owner not having set a price yet. |

### App-side touchpoints (Phase W2/W3)

| Platform | Change |
| --- | --- |
| Both | `Session.syncId: String` (UUID) + `syncState` (`pending` / `synced` / `failed`). |
| ~~Both~~ | ~~`PatchType.unitCostCents`~~ — **dropped 2026-12-03**: prices stay on the `Prices` tab, and the app sends and stores no money at all. |
| Both | Optional `reporter: {name, playerNumber, division}` in the upload body (2026-12-03) — the phone names the rep it belongs to; the server adopts the name and roster number onto that token's `Devices` row (so the per-rep tabs read "Dana (#12345) · 012") and uses the division for awards that carry none. Reps are players, so the 5-digit `playerNumber` is the identity that is unique league-wide. The token stays the only gate and decides whose rows they are. |
| Android | Real `MIGRATION_13_14`. **Blocked on removing `fallbackToDestructiveMigration()`** — one migration mistake would otherwise erase the league's award history. |
| Android | `SyncClient` on `Dispatchers.IO` using `HttpURLConnection` (avoids adding OkHttp/Retrofit). Retry on app launch + a manual "Sync now" action; no WorkManager dependency in v1. |
| iOS | `URLSession` data task; endpoint in `@AppStorage`, **token in the Keychain** (not `UserDefaults`). Retry on launch + "Sync now". |
| Both | Upload is triggered **after** finalize succeeds, and its failure never blocks or reverts finalize. *(Superseded 2026-12-04: the upload is still the rep's explicit tap, but it may happen during the session as well, and export still prepares the final one — `docs/superpowers/specs/2026-12-04-sync-before-finalize-design.md`.)* |

---

### Several reps, one league session

**Yes, this works, and it is a small change.** Idempotency was never per-session — it is already
per-device-per-session, so every rep's upload stays independent. Three things change:

| Change | Detail |
| --- | --- |
| `reporterId` on every row | **Per-rep tokens become mandatory** (never one shared token) so rows can be attributed and one rep's resend cannot touch another rep's data. |
| Grouping key | Reports group by `sessionKey` = session name normalized (trim, lowercase, collapse whitespace), **not** by `syncId`. Each rep's local `Session` row is its own upload row. |
| Replace scope | A resend deletes and re-inserts only the `(reporterId, syncId)` rows, inside a `LockService` lock. |

What that buys: rep rows simply add up in the aggregates, and the owner gets a **"3 of 4 reps
reported"** completeness view per session — the question that actually gets asked before a season
is invoiced.

**Two problems you do not have with one rep:**

- **Double entry.** Two reps can both log the same patch for the same player. Do **not** auto-merge:
a legitimate repeat looks identical, and the app already carries a `Repeat` flag for exactly that.
Surface a *Possible duplicates* report instead (same `playerNumber` + `patchName` + `division` +
`dateEarned` from two different `reporterId`s) and record the void in a separate `Voids` tab so the
owner can exclude a row from cost **without deleting the audit trail**. Never delete rows from a
sheet that drives money — and never make the void an in-row column, because an upload rewrites
that reporter's rows and would silently clear it.
- **Session naming.** Reps must agree on the name and nothing currently makes them: each phone has its
own editable `Session` row, so "Summer 2026" / "summer" / "Summer '26" arrive as three sessions.
Start with a `SessionMap` tab the owner curates (raw name → canonical name) and flag unmapped names;
later, add an endpoint that returns the canonical session list for the app's picker.

**Use one spreadsheet per league, not one per session.** Reports span sessions (season totals, and
owed patches carried forward), which is a trivial `GROUP BY sessionKey` in one sheet and an
`IMPORTRANGE` pile-up across many.

## Report definitions (single source of truth)

Ambiguity here is what makes cost reports untrustworthy, so these are stated once and both the
server and any future app-side summary must match them.

| Term | Definition |
| --- | --- |
| **Patches issued** | Lines where `!optedForRaffle && (awardedAtTime || fulfilledDate != null)`. Counted by `dateEarned`. |
| **Outstanding liability** | Lines where `!optedForRaffle && !awardedAtTime && fulfilledDate == null` — promised, not yet handed over. |
| **Raffle** | `optedForRaffle` lines. **No physical patch, no cost.** Reported separately, never in the spend total. |
| **Cost** | The sum of each line's unit price effective on its own `dateEarned`, so a mid-season price change stays exact. Late price entry therefore still reconciles. |
| **Repeat** | Within `(playerNumber, division, patchName, session)` ordered by `(dateEarned, line index)`, everything after the first. Computed server-side only — the app's own repeat rules already disagree between its list and its backup review, so a third implementation is not welcome. |
| **Unpriced** | A patch name with no price row on or before its `dateEarned`. Surfaced as a task list, not silently costed at zero. |

Note that owed lines **move between sessions** on finalize (the carry-forward), which is why
attribution is by `dateEarned` and why "outstanding" is a separate number rather than a
subtraction.

### Reports to build

1. **Season overview** — issued, cost, outstanding, raffle; monthly bar chart.
2. **By patch type** — count, unit price, extended cost, share of spend; unpriced names flagged.
3. **By division** — issued/cost/outstanding per division.
4. **By team** — same, per team (division is a team property in this app).
5. **By player** — what each player has earned and what they are still owed.
6. **Sessions** — which sessions have arrived, when, line counts, and **which reps have reported each one** ("3 of 4").
7. **Possible duplicates** — same player + patch + division + date reported by two different reps in one session; owner voids or confirms.
8. **CSV export** of every one of the above (the accountant does not log into dashboards).

The pilot in `web/apps-script/` already produces the count-and-cost core of #1–#2 (issued and
cost by session and patch type, with per-session subtotals), the unpriced task list and #7 (the
possible-duplicates view, which lists the candidate lines and leaves the void to the owner). The league-wide division/team/player views (#3–#5) and CSV export are still to build; the per-rep
tabs answer #3 one rep at a time.

---

## Host options

Two were named ("possibly WordPress or a Google site"); a third is included because it is the
lowest-maintenance fit. Verified against vendor docs/pricing in November 2026.

| | **WordPress.com** | **Google (Sites + Apps Script + Sheets)** | **Cloudflare Worker + D1** |
| --- | --- | --- | --- |
| Can receive the app's POST | Yes — custom REST route in a plugin | **Not via Sites.** Only via a separate **Apps Script Web App** (`doPost`) | Yes, native |
| What Google Sites can do | — | Present only: embed charts from the Sheet, link to reports. No server code, no writes. | — |
| Database | MySQL (custom tables, real SQL, constraints) | Google Sheets — a spreadsheet, **not** a database: no unique constraints, no transactions | SQLite (D1) with real SQL |
| Owner login | Built in (WP users + admin UI) | Google account; reporting is really "shared sheet" | Needs an auth layer |
| Ops burden | You maintain your plugin's PHP; Automattic runs hosting/core | **None** — Google runs it; you maintain a JS file | None |
| Cost | Personal ~$4/mo (annual) can install plugins; Premium $8; Business $25 adds MySQL/phpMyAdmin + staging | Free (consumer quotas) | Free at this volume |
| Ceiling | High — it's a real app platform | ~20M cells/sheet, 6-min/execution, ~30 concurrent executions/user. Irrelevant at this volume, relevant if it ever grows. | High |
| Best fit when | You want a permanent system of record with a real login + DB and don't mind owning a PHP plugin | You want **zero ops, zero cost**, and the owner is comfortable reading a Sheet | You want a purpose-built API + SQL and no maintenance |

**Correction worth stating plainly:** a Google Site alone cannot hold this feature. Sites is a
page builder — no code execution, no endpoint, no writes. On Google the ingest must be an
**Apps Script Web App** that appends to a Sheet; Sites (or the Sheet itself) is only the viewing
surface. That is entirely workable, but it means planning an Apps Script deployment, not a page.

### Recommendation

**Start on Google (Sheets + Apps Script), keep WordPress as the promotion path.**

Reasons: this is a pilot whose main question is *"is the cost number right?"*, not *"can the
service scale?"* — and Google answers that for free with zero operational surface, while giving
the owner a deliverable they can pivot, filter, and re-sort themselves without waiting on a
developer. The real risk with Google is not capacity, it is **Sheets being a spreadsheet**: no
constraints, awkward idempotency, weak concurrency. At one league and a handful of uploads per
season that is a manageable risk, and the ingest contract above means moving to WordPress later
changes only a URL in the app.

Promote to WordPress when any of these becomes true: more than one league, invoice-grade audit
requirements, more than a handful of devices writing concurrently, or the owner wants the data
inside a WordPress they already run.

Whichever is chosen, **the apps do not change** — they know one URL and one token.

---

## Google pilot design (if chosen)

### Sheet layout (one spreadsheet per league)

| Tab | Columns |
| --- | --- |
| `Devices` | `tokenHash`, `reporterId`, `reporterName`, `createdAt`, `lastUploadAt`, `revoked` |
| `Sessions` | `syncId`, `reporterId`, `sessionName`, `sessionKey`, `createdDate`, `exportedAt`, `uploadedAt`, `lineCount`, `platform`, `appVersion` |
| `Lines` | `syncId`, `reporterId`, `sessionKey`, `playerNumber`, `division`, `dateEarned`, `patchName`, `awardedAtTime`, `fulfilledDate`, `optedForRaffle`, `lineIndex`, `rowKey` |
| `Prices` | `patchName`, `unitCostCents`, `effectiveFrom` |
| `SessionMap` | `rawName`, `canonicalName` — owner-curated, maps rep-typed session names onto one league session |
| `Voids` | `rowKey` (`reporterId\|syncId\|lineIndex`), `voidedAt`, `voidedBy`, `note` — excludes a line from cost without deleting it |
| `Duplicates` | **Generated**: same player, patch, division and date reported by two different reps in one session, one row per involved line with its `rowKey` so the owner can void the extra |
| `Report` | **Generated** by `refreshReport()`: issued counts and cost by session and patch type, plus per-session subtotals. Rewritten on upload and from a menu item; never hand-edited. |

Plus **one generated tab per (rep, division)**, named `Rep Name · 012`, totalling what that rep
gave out for that division by patch type and session — **counts only, no cost**, since that is the
tab most likely to be shared. Created on demand and removed on refresh when
empty, so the tab count follows the league's shape rather than growing forever.

`Lines` is one row per patch line (not per award) so aggregates are plain formulas/pivots. At
roughly 20 sessions × a few hundred lines per year, this stays trivially small for a decade.

### Apps Script endpoints

- `doPost(e)` — `/exec` ingest. Takes the token from the JSON body, hashes it and looks it up in
  `Devices`, rejects if unknown/revoked, validates `schema`/dates/size, then **deletes that reporter's existing `Lines` and `Sessions` rows for that `syncId` and appends the new ones** (the wholesale replace, scoped to one rep), stamps `lastUploadAt`, and refreshes the `Report` tab.
- `doGet(e)` — serves a phone-friendly test page that POSTs the fixture, so one upload can be
  proven from a device before any app-side client exists. It doubles as the connectivity check
  for a new deployment.

Deployment must be **"execute as: me"** + **"who has access: anyone"** — a phone cannot complete
Google OAuth — which makes the device token the *only* gate. Hence: long random token, hashed at
rest, revocable, payload caps, and no sensitive data beyond patch/player-number/date.

### Known limits of this path

- **No HTTP status codes, and a 302 after every POST.** `ContentService` always returns 200, and a
  POST is answered with a 302 to a one-time `script.googleusercontent.com` URL that serves the body
  over GET. The app's HTTP client must follow redirects and treat a `{"ok":false}` body as the
  failure signal. Test that on both platforms before trusting a sync button.
- **No request headers.** `doPost(e)` exposes none, so the token has to be a body field (see the
  rules table).
- No uniqueness enforcement: idempotency is "scan the `syncId` column, delete, re-append". Fine
  for these row counts, and must be written carefully (one bad `syncId` match could wipe rows).
- `doPost` holds a lock while it rewrites rows; two simultaneous uploads can interleave. Mitigate
  with `LockService` around the write.
- 6-minute execution cap and ~30 concurrent executions/user: irrelevant here, but it is the wall.
- A Sheet is easy to edit by hand and leave inconsistent. The `Sessions` tab should be treated as
  generated — report that in the plan's own docs so nobody hand-edits it.

---

## WordPress design (if chosen)

Ship it as a **plugin** (`patch-tracker-reports`), never in `functions.php` — theme edits are lost
on a theme switch.

- **Tables** via `dbDelta()`: `wp_ptr_devices`, `wp_ptr_sessions`, `wp_ptr_lines`, `wp_ptr_prices`
  (same column shape as the Sheet tabs, plus real `PRIMARY KEY`/`UNIQUE(syncId, lineIndex)`).
- **Route** `POST /wp-json/patch-tracker/v1/sessions` registered with `register_rest_route()`,
  a `permission_callback` that validates the bearer token (never `__return_true` for this route),
  and `args` validation for schema/size.
- **Admin**: one top-level menu page, capability-gated (`manage_options`), rendering the seven
  reports + the price list editor + device token management + CSV export. This is the main reason
  to pick WordPress: login, roles, and admin chrome come free.
- **Token at rest**: store `sha256(token)` only; show the plaintext once at generation.
- **Billing access** (MySQL/phpAdmin, staging) needs Business ($25/mo, annual); plugin install
  alone works on Personal (~$4/mo, annual). Monthly billing is roughly double.

---

## Security (both hosts)

- **No database credentials in either app.** The phone holds one token and speaks to one HTTPS
  URL. (A managed-DB integration would have shipped a connection string + API key inside the
  APK — anyone who unzips it could then read or write the league's data.)
- Device tokens: 32 random bytes, base64url; hashed at rest; **revocable per device**; never in a
  query string (they end up in logs). **One token per rep, never a shared league token** — otherwise
  rows cannot be attributed and one rep's resend can delete another's data.
- **Sheets permissions are per file, not per tab.** If you share the spreadsheet with reps so they can
  check that their awards landed, they also see the cost columns. Keep costs in a separate owner-only
  spreadsheet (or a second file the summary imports from) if non-owners must not see spend.
- Owner access: WordPress login, or Google account sharing — no custom password store.
- HTTPS only; reject plain HTTP.
- Cap request size and award count; log rejects with reason codes for support.
- Keep uploads **append-only versioned** (`uploadedAt`) in addition to the replace-by-`syncId`
  semantics, so a number quoted three months ago can still be explained.
- Backups: whoever hosts must state a backup/restore story before this is used for money.

## Data protection

Stored: player **number**, division, dates, patch name, status flags, session metadata, app
version. Not stored: names, phone, email, photos, device identifiers. Retention: sessions and
lines kept indefinitely (they are financial records); device tokens dropped when revoked.

---

## Phases

| Phase | Deliverable | Acceptance |
| --- | --- | --- |
| **W1** | This plan + agreed contract | Owner picks a host; report definitions signed off |
| ~~**W2**~~ | ~~**App-side costs, no network**: `unitCostCents`, a cost summary on Session detail, costs in the exported `session.json`, CSV report export~~ — **built, then removed 2026-12-03**: the owner prices patches on the Sheet, so the app stores none. The `Prices` tab is the only price source and the Report tab the only total. | Superseded — the Sheet bills from each line's `dateEarned`, which the app cannot reproduce |
| **W3** | Ingest happy path on the chosen host | `curl` a fixture payload → rows appear; re-post the same `syncId` → still exactly one copy |
| **W4** | Reports + price list + device management | Owner produces a season cost report and a CSV unaided |
| **W5** | Real uploads from two devices into the same league session; duplicate detection; token revoke; backup/restore | End-to-end on a real finalized session, with one rep's resend provably leaving the other's rows intact |

W2 is intentionally first and intentionally network-free: it is ~90% of the owner's value and
forces the price/date/raffle decisions while the historical record is still small. It also
finally gives the existing `.zip` export a reporting purpose.

---

## Open questions for the owner

1. **Host** — Google Sheet pilot (recommended), WordPress, or something else?
2. **Audience** — owner only, or do reps also need to *see* the sheet (which also exposes costs unless they live in a second file)?
3. **Reps** — how many upload to the same session, and do any of them share a player's awards?
4. **Prices** — one price per patch type, or different per division? (Changes the `Prices` key.)
5. **Basis** — list price per patch, or the league's actual bulk purchase cost?
6. **Currency** and whether costs need to appear on anything shared outside the league.

## Risks

- **Sheets is not a database.** Idempotency and concurrency are the weak points; acceptable for a
  pilot, not for a permanent financial record.
- **Multiple reps re-introduce double counting** that a single writer made impossible. It cannot be
  auto-resolved (a real repeat and a duplicate entry are indistinguishable from the data), so it
  becomes a small review task for the owner — budget for that, it is the main ongoing cost of the
  multi-rep design.
- **Reps must agree on session names** or the report fragments. Until the app can fetch a canonical
  session list, the owner curates `SessionMap` — a chore worth automating early if reps turn over.
- **Two platforms, one wire format.** Kotlin and Swift must serialize identically. Same drift risk
  that already produced a repeat-flag mismatch between the iOS list and the iOS backup review —
  so the fixture payload + expected report output belongs in the repo, tested on both sides.
- **Timezone.** iOS stores dates as local-midnight instants today; the server must never parse
  `dateEarned` as a timestamp.
- **Finalize is irreversible and drives money.** Upload after finalize, never as part of it; a
  failed upload must leave the session intact and retryable.
- **`fallbackToDestructiveMigration()`** must go before the cost column ships, or a migration
  mistake takes the league's history with it.
