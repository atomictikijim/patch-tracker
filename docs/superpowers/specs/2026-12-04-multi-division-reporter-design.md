# One token, several divisions — design

2026-12-04. Status: awaiting the league operator's approval.

## Intent

A division rep can cover several divisions — the owner's case is one rep for five. The token is
per **rep**, never per division, so that already works for the lines themselves: each award carries
its own division, and the sheet opens one per-rep tab per rep-and-division (`Dana · 012`,
`Dana · 034`, …). What is wrong today is the one place a division is declared: **Your division**
in League Reporting is a single 3-digit code, it reads as if the rep has one division, and it is
used as the fallback for an award logged without one. A five-division rep either picks one and gets
wrong fallbacks, or leaves it blank and loses the fallback entirely.

Why it matters: that fallback is silent. An award logged without a division lands on a
division-less tab and is easy to miss on the sheet. Getting it right is the difference between a
tab the rep can check and a row nobody notices.

## Goals

- One field holds **several divisions**: `Your divisions`, up to what a rep actually covers
  (five in the owner's case; no arbitrary cap), each a 3-digit code.
- The identity line on the phone shows them all: `Reporting as Dana (#12345) · 012, 034`.
- The fallback keeps working for a rep who declares **one** division (today's behaviour exactly),
  and no award is ever **guessed** into a division when the rep declares several.
- The phone **warns before export** when an award in the session has no division, so the rep can
  still fix it (exporting finalizes and locks the session, so there is no later chance).
- The operator can **correct a division-less line on the sheet** with a `DivisionFixes` tab keyed by
  `rowKey`, so the fix survives that rep's next re-upload (the same reason `Voids` is its own tab).
- Old phones and old deployments keep working unchanged.

## Non-goals

- Per-division tokens; the token stays per rep.
- Limiting which divisions a rep may log — the award's own division always decides its tab.
- Storing declared divisions on the `Devices` row or anywhere on the sheet.
- A division picker inside the award form keyed off the declared set.

## Anti-goals

- Silently choosing one of several declared divisions for an award.
- **Blocking** export because an award has no division — the rep may mean "no division", so it is a
  warning they can pass through, not a gate.
- Rejecting an upload because a rep declared more divisions than some arbitrary limit.
- Breaking a single-division rep's existing fallback, or a phone that has never filled the field in.

## The how (decided in conversation)

**Wire format.** `reporter.divisions` is an optional array of 3-digit strings.

```json
"reporter": { "name": "Dana", "playerNumber": "12345", "divisions": ["012", "034", "056"] }
```

- Each entry is trimmed and must be exactly 3 digits; an entry that is not rejects the whole
  upload with `invalid_division` (`field: "reporter.divisions"`), as a single bad division does
  today.
- Duplicates collapse; the entered order is kept. An empty array and an absent field are the same
  thing: no declared divisions, old behaviour exactly.
- **Legacy `reporter.division`** (a string) is still accepted and treated as a one-item list. When
  both are present, `divisions` wins.
- Schema stays `1`: this is an optional field older servers ignore and older phones don't send.

**Fallback rule** (the award's own division always wins):

| Award has | Declared | Award's line division |
| --- | --- | --- |
| a division | anything | the award's own |
| none | none | blank (as today) |
| none | exactly one | that one (as today) |
| none | several | **blank** — "no division", never guessed |

**Adoption.** A non-blank name and player number are still adopted onto that token's own
`Devices` row. Declared divisions are **not** stored in the sheet: they are per-upload UI state,
they already show up as the lines' divisions, and a new column would mean a sheet change for no
report value. The upload response echoes `reporterDivisions` (array) instead.

**Phone settings.** One field, `Your divisions`, placeholder `012, 034`:

- Android: `AppSettings.syncReporterDivisions: List<String>`, stored comma-joined under
  `sync_reporter_divisions`. A stored value under the old key `sync_reporter_division` is read as a
  one-item list, so an upgraded phone keeps its fallback.
- iOS: `SyncSettings.reporterDivisions: [String]`, stored comma-joined under
  `league_report_reporter_divisions`, with the old `league_report_reporter_division` key read the
  same way.
- Input filters to digits and separators and splits on the separators; a run of digits that is not
  exactly 3 disables Sync with a red reason naming it (the endpoint rejects the whole upload), so
  a half-typed `0` behaves like today's half-typed division.
- The identity line joins them: `Reporting as Dana (#12345) · 012, 034`.

**Payload builder, both phones.** Trim, drop empties, dedupe, keep order. Send `divisions` when
non-empty, and **only** send the legacy `division` when exactly one is declared — so a phone
talking to an older deployment fills a single-division rep's awards exactly as today, leaves a
multiple-division rep's blank (matching the new rule), and never writes a wrong division.

**Server changes** are the parse/validate, the fallback rule, the echo, and the `DivisionFixes`
tab (below). `Lines` keeps one row per patch line with that line's division, so `Report`,
`Duplicates`, the per-rep tabs and `SessionMap` need no change beyond applying a fix.

### Before export — warn, don't block

Exporting is final: it locks the awards and deletes the awarded lines, so it is the last moment an
award's division can be changed. Both phones therefore check the session **before** exporting and,
when any award has no division, ask first:

```
Export this session? 2 awards have no division
- Ariel Lopez · 8-Ball on the Break · 2026-07-14
- Angel Ponce · Mini Slam · 2026-07-14
[Cancel] [Export anyway]
```

- The list is the phone's own `(player, patches, date earned)` summary — the award fields the
  rep already sees — not a new data source.
- **Cancel** returns to the session so the rep can edit those awards; **Export anyway** proceeds
  exactly as export does today, division-less lines included.
- No division-less awards means no extra prompt: export behaves exactly as it does today.
- This is a warning, not a gate: an award genuinely logged with no division is allowed through.

### `DivisionFixes` — a division corrected on the sheet, kept across re-uploads

A hand-edit of the `Lines` row would be silently wiped by that rep's next re-upload of the same
`syncId`, and voiding the line would drop its cost (under-reporting spend that really happened).
So a correction gets its own tab, the same convention as `Voids`:

| Column | Meaning |
| --- | --- |
| `rowKey` | The line to correct — `reporterId\|syncId\|lineIndex`, the key `Voids` and `Duplicates` already use |
| `division` | The 3-digit division it should have had |
| `fixedAt` | When the operator fixed it |
| `fixedBy` | Who |
| `note` | Why (optional) |

- **Where the operator finds the `rowKey`:** the `Lines` tab's last column, filtered to the
  division-less rows (session, player number, patch). No extra generated column is needed.
- **When it is applied:** as each line row is written, before the report and refresh maths, so the
  `Lines` row itself carries the corrected division and `Report`, `Duplicates`, `Voids` and the
  per-rep tabs all read the corrected value. It therefore **survives** a re-upload of that session:
  the rewritten row is re-corrected from the tab, exactly why voids survive.
- **Validation:** an override that is not 3 digits is ignored, and the refresh notes how many it
  ignored in the Report header line (never silently applied, never assumed).
- **Creation:** `initSheet` creates the tab and headers; an upload or refresh that finds it missing
  creates it lazily with the same headers, so an existing sheet needs no `initSheet` re-run.
- Applying a fix does **not** delete it — the correction has to keep applying to every future retry.

## What is left to the builder

- Exact wording of the red reason (must name the bad code).
- Whether the settings field is one comma-separated line or a small add/remove list on each phone
  (one comma-separated field is the smaller change and is what this design assumes).
- Test naming.

My calls, settled here so they aren't questions: the warning lists the awards' player, patches and
`dateEarned` rather than a count alone; `DivisionFixes` is ignored-and-counted on a bad code instead
of rejecting the whole refresh, since it is an operator's typo on the sheet, not a phone's upload;
and a fix is applied to the `Lines` row on write rather than only at report time, so the per-rep tab
and the `Lines` tab agree with the report.

## Tests

- **Server (`Code.test.js`)**: a `divisions` array is accepted and echoed; an award with no
  division fills from a one-item list; it stays blank with two or more; an entry that is not three
  digits is rejected with `invalid_division` and nothing written; legacy `division` alone still
  fills; `divisions` wins when both are present; duplicates collapse. For `DivisionFixes`: an
  override lands on the rewritten line and on its per-rep tab; it survives a re-upload of the same
  session; a bad override is ignored and counted; the tab is created when missing.
- **`verify-clients.js`**: the merged reporter block carries `divisions`; both shipping payload
  shapes are still accepted; two declared divisions leave an undivisioned line blank while the
  divisioned one keeps its own.
- **Android `SyncPayloadTest`**: the body carries `divisions`; legacy `division` is sent only when
  exactly one is declared; `divisionProblem` fails for any bad entry; the pre-export list names an
  award with no division and is empty when every award has one.
- **iOS `SyncTests`**: the same four cases.

## Compatibility and rollout

The league owner deploys `Code.gs` **before** reps update phones: a new phone talking to an old
deployment still fills a single-division rep's awards (via the legacy `division` field it sends
only in that case), and a multiple-division rep's awards stay blank, which the new deployment would
also do. After the deployment, old phones keep sending `division` and are accepted unchanged.

## Docs

`FEATURES.md` ("Your divisions", the fallback rule and the before-export warning in Syncing to the
league report), the Apps Script `README.md` (wire format, fallback table, the `DivisionFixes` tab in
the tabs table), plus `PROGRESS.md`/`NOTES.md` entries, in the same change. No version bump unless
the release is cut then.

## Approaches considered (and why the others lost)

1. **List of divisions (chosen).** One field, several codes, fallback only when unambiguous.
   Keeps one token, no sheet change.
2. **Keep one default division, clearer copy only.** Smallest change, but a five-division rep still
   has to pick one default that is wrong for the other four.
3. **Remove the declared division entirely.** Forces every award to carry its own division; honest
   but breaks the existing single-division fallback that ships today and that the sheet relies on.

The builder check (two questions, both answered by the operator) is why this design grew two more
surfaces: without a **before-export** warning the fallback gap can only be seen once the awards are
locked, and without `DivisionFixes` the only sheet-side corrections either drop the line's cost
(`Voids`) or are wiped by the next re-upload (a hand-edited `Lines` row).
