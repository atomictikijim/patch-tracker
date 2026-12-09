# League pull — Lake and Osceola APA

Two things: the CSV files to upload into Patch Tracker, and `pull-roster.js`, the script that makes
them again.

| File | What it is |
| --- | --- |
| [pull-roster.js](pull-roster.js) | The pull script. Paste it into the browser console after you log in. |
| [players.csv](players.csv) | 730 players: name, player number, empty phone and email |
| [teams.csv](teams.csv) | 213 teams: name, division number, up to 8 player numbers |
| [divisions.csv](divisions.csv) | 30 divisions: number, name, team count, player count (reference, not importable) |

The script names each file after the session it pulled, so a new session writes new files and does
not overwrite these: `spring-2027-players.csv`, `spring-2027-teams.csv` and
`spring-2027-divisions.csv`.

Last pull: Fall 2026 session, 2026-12-09. 30 divisions, 230 roster slots, 17 of them **Bye**
(skipped) → 213 teams, 1,664 roster entries, 730 distinct players.

The files in `spring-2027/` are the same three files pulled from the **Spring 2027** session: 9
divisions, 71 teams, 217 roster entries, 152 players. They did not replace the Fall 2026 files.
Both pass the app's import: on an empty app they add 152 players and 71 teams. On top of the Fall
2026 data they add 31 players and skip 121 that already exist, then add all 71 teams.

## Run the script again

1. Log in at <https://league.poolplayers.com> and open any page of your league, for example
   `…/lakeosceola/divisions`.
2. Press F12 and open the **Console** tab.
3. Paste the whole of `pull-roster.js` and press Enter.
4. Pick the session when it asks, or set `SESSION = 'Spring 2027'` at the top of the script first.
5. It downloads three files named after the session you picked, for example `spring-2027-players.csv`,
   `spring-2027-teams.csv` and `spring-2027-divisions.csv`. Chrome may ask **Allow multiple
   downloads** — click Allow.

Run it in the same browser you logged in with: the script uses the token the site saved. A token
older than about 15 minutes fails with `Your token is no longer valid` — reload a league page once,
then run it again.

## Load the files into Patch Tracker

1. Put the session's players file and teams file on the tablet, for example `fall-2026-players.csv`
   and `fall-2026-teams.csv` in Downloads.
2. Open the **Players** tab, tap the upload icon and choose that players file. Expect **730 added**,
   0 skipped.
3. Open the **Teams** tab, tap the upload icon and choose that teams file. Expect **213 added**,
   0 skipped, no warnings. Import players first, or the team rows find no player numbers.
   On a later import, a team that is already in the app with the same roster is skipped. A team whose
   roster changed asks first: **Replace** overwrites it with the file's list, **Cancel** changes
   nothing.
4. Open the **Sessions** tab and start a session called `Fall 2026`. If it already exists, open it and
   tap **Set as Current**. Do this before you add awards: the import sets no session, and a new patch
   award takes the current session.
5. Add an award and check that its Session field shows `Fall 2026`.

The import adds players and teams only. It does not change or create a session.

## What the script does

It calls the site's own GraphQL endpoint with your token: the league, then its sessions, then the
divisions, then each division's rosters, five divisions at a time. It skips Bye teams and writes the
same three files every time, so a re-run replaces the old ones.

## Player numbers: why 5 digits

The site shows 8-digit member numbers (`#32100574`). The app accepts exactly 5 digits. Every number
in this league starts with `321`, and the last 5 digits were unique across all 730 players, so each
`playerNumber` here is the last 5 digits — `32100574` becomes `00574`. The script warns in the
console if a number does not start with `321`, or if two players share the last 5 digits, so a
future change shows up instead of passing silently.

## What the site does not give

Phone numbers and email addresses are not on the roster pages, so those two columns stay empty. Team
names are kept as the site shows them, including `T1&2`-style markers and `"Steele-ers"`.

## Checked

The script was run here against a logged-in session and its output matched the page: number format,
unique numbers, 3-digit divisions, rosters of at most 8, every team member present in
`players.csv`, and no player on two teams in one division. The site's API also returned one player
that the roster page hides, so `players.csv` has 730 rows.

Both files were also run through the app's own import code (`importPlayersCsv` and `importTeamsCsv`
in `PatchRepository.kt`, compiled with stand-in Room annotations and in-memory DAOs):

| File | Added | Skipped | Warnings |
| --- | --- | --- | --- |
| players.csv | 730 | 0 | 0 |
| teams.csv | 213 | 0 | 0 |

That leaves 730 players, 213 teams, 1,664 team slots and 30 divisions (6 to 8 players per team).
Running both files a second time adds nothing: every player number already exists and every team
name already exists in its division, so the rows come back as skips. Import players first, then
teams — a team row whose player numbers are not in the app yet gets the team but loses those
players, with a warning.
