# Roster pull — league.poolplayers.com → Patch Tracker CSVs

`pull-roster.js` reads your league's divisions, teams and rosters from
[league.poolplayers.com](https://league.poolplayers.com) and writes the two files the app
imports, plus a one-page divisions summary to check the pull against the site.

`pull-mvp.js`, in the same folder, lists the 1st and 2nd place MVP players in each division;
see **MVP pull** below.

## Run it

1. Log in at <https://league.poolplayers.com> and open the page that lists all the divisions:
   <https://league.poolplayers.com/lakeosceola/divisions>.
2. Press **F12**, open the **Console** tab, paste the whole of `pull-roster.js`, press Enter.
3. Pick the session when it asks (or set `SESSION = 'Fall 2026'` at the top of the file first).
4. It downloads three files named after the session, for example `fall-2026-players.csv`,
   `fall-2026-teams.csv` and `fall-2026-divisions.csv`. If Chrome asks **Allow multiple
   downloads**, click Allow.

The script takes the league from the address of the page (`lakeosceola` above). If it cannot read
one, it uses `lakeosceola`.

Run it in the browser you logged in with: the script uses the token the site saved. A token
older than about 15 minutes fails with `Your token is no longer valid` — reload a league page,
then run it again.

## Load the files into Patch Tracker

1. Copy the players file and the teams file to the phone or tablet.
2. Open the **Players** tab, tap the upload icon, choose the players file.
3. Open the **Teams** tab, tap the upload icon, choose the teams file.
   **Players first**: a team row names its players by number.
4. If a team is already in the app with a different roster, the app asks before it replaces it.

## What the files hold

| File | Columns | Notes |
| --- | --- | --- |
| `…-players.csv` | `name`, `playerNumber` | The site shows 8-digit member numbers that start with the league part (`321`). The script takes that off, so `32100574` becomes `00574`, which is the 5 digits the app stores. Leading zeros stay. Phone and email stay empty: the site does not give them. |
| `…-teams.csv` | `name`, `division`, `player1` … `player8` | `division` is always 3 digits, leading zeros kept: division 14 is `014`, division 3 is `003`. `player1` is the captain slot, then the rest of the roster in order. Bye teams are left out. |
| `…-divisions.csv` | `division`, `divisionName`, `teams`, `players` | A summary to compare with the site. Not imported. |

## Pull only some divisions

A rep who reports in a few divisions does not need the whole league. Set `DIVISIONS` at the top of
`pull-roster.js`:

```js
const DIVISIONS = ['066', '682', '684'];
```

Leave it as `[]` to pull every division in the session. A number can be written `66`, `'66'` or
`'066'`; all of them mean `066`, and the leading zeros stay in the files.

The files then carry the division numbers in their names, so they sit beside a full pull instead of
overwriting it: `spring-2027-066-682-684-players.csv`, `…-teams.csv` and `…-divisions.csv`. The
players file holds only the players on those teams. The console says how many of the session's
divisions were pulled, for example `3 of 13 divisions (066, 682, 684)`.

A named division that is not in the session is listed in a console warning and left out. If none of
the named divisions are in the session, the script stops and lists the divisions it does have.

## The captain slot

The site marks the captain with `teamCaptain` on the roster player, and the script asks for that
field and puts the captain first. Checked against the site on the `Spring 2027` pull: all 106 teams
carried the mark, and the console said
`Captain: the site marks it. 106 of 106 teams have the player the site marks as captain in player1`.
The name in a team name is **not** a guide — `Oscar's Team T-9` really is captained by Andrew
Johnson, and `Will Power T-2` by Peggy Wojnicki; the site's mark was right both times.

If a future version of the site drops the field, the script still writes the files, keeps the site's
own order and the console prints a warning saying so.

## You must be logged in

The divisions list loads without a login, but the **rosters do not**. The site answers
`You are not allowed to access this data.` for a roster when the browser is not logged in, and the
script stops and says so. Log in at the site, reload the divisions page, then run it again.

## Warnings in the console

- **Division numbers that are not 3 digits** — the app refuses a division that is not 3 digits,
  so check the site's division number for that division.

- **Member numbers that are not `321` + 5 digits** — the row is left out of the teams file and
  the player is not added. Usually a number from another league.
- **Two players share the last 5 digits** — the app's number is not unique any more, so one of
  those rows will be skipped on import.
- **Teams with more than 8 players** — Patch Tracker holds 8, so only the first 8 go in.

## MVP pull — 1st and 2nd place in each division

`pull-mvp.js` works like `pull-roster.js`: log in at the site, open a league page, paste the
whole file into the browser console and pick the session. It reads the site's MVP standings
for every division in the picked session — the whole league, all Lake & Osceola divisions —
and downloads one file, for example `spring-2027-mvp.csv` (or `spring-2027-066-682-684-mvp.csv`
when `DIVISIONS` names some, with the same number rules as the roster pull).

The file lists every qualified player whose rank in their **Skill Level Grouping (tier)** is
1 or 2 — the Divisional MVP places the site shows on its MVP page. Only the qualified
standings are used (the MVP page's default view), so a player who has not played the
division's minimum matches is left out. Each row carries:

| Column | Meaning |
| --- | --- |
| `name` | The player's display name as the site shows it. |
| `playerNumber` | The same 5-digit number as the players file: the league part (`321`) is taken off, leading zeros kept. |
| `skillLevel` | The player's skill level, as the site sends it. |
| `division` | Always 3 digits, leading zeros kept (`066`). |
| `divisionName` | The site's name for the division. |
| `tier` | The Skill Level Grouping name, for example `SL 4-5`; `All Skill Levels` only if the site sends no tiers. |
| `rank` | 1 or 2 within that tier. |

Change the places with `PLACES` at the top of `pull-mvp.js` (`const PLACES = [1, 2];`).
`DIVISIONS` is `[]` by default, so every division in the session is pulled. To narrow it, list
divisions in the same way as the roster pull; a named division that is not in the session is
named in a warning and left out.

The MVP standings need the login, like the rosters. If the account cannot see a division's
MVP page, the script stops on the first division with the site's message and says to log in
and reload. A division with no active MVP program is left out and named in a console
warning. A member number that is not `321` + 5 digits stays in the row as the site sent it
and is named in a warning, because the player was still in a listed place. The console also
prints a table of the players found and keeps the same file in `window.mvpPull.files` if a
download was blocked.

The script prints `MVP pull: starting.` before anything else. If it stops, the console shows
`MVP pull failed: …` and an alert shows the same reason; `window.mvpPull.error` holds it too.
Cancelling the session prompt prints `MVP pull: stopped. No session picked.` and downloads
nothing. If nothing at all appears after Enter, the paste did not run: check you are in the
console of the league page itself (not an extension or another tab) and that the console has
no red error at the bottom.
