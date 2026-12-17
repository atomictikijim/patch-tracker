/* pull-roster.js — build the Patch Tracker import CSVs from league.poolplayers.com
 *
 * HOW TO RUN
 *   1. Log in at https://league.poolplayers.com and open the page that lists all the
 *      divisions, https://league.poolplayers.com/lakeosceola/divisions. Any page of the
 *      same league works: the league comes from the address.
 *   2. Open the browser console (F12 → Console), paste this whole file, press Enter.
 *   3. Pick the session when it asks. It downloads three files named after the session:
 *      spring-2027-players.csv, spring-2027-teams.csv and spring-2027-divisions.csv.
 *      Chrome may ask "Allow multiple downloads" — click Allow.
 *      Set DIVISIONS at the top of this file to pull only some divisions; the files then carry
 *      their numbers, for example spring-2027-066-682-684-players.csv.
 *   4. In Patch Tracker, import the players file on the Players tab first, then the teams
 *      file on the Teams tab. A team row names its players by number, so the players must
 *      be in the app first.
 *
 * The script reads the token the site stored when you logged in, so run it in the same
 * browser you logged in with. A stale token fails with "Your token is no longer valid":
 * reload a league page once and run it again.
 *
 * WHAT THE FILES HOLD
 *   players.csv  name, playerNumber        — the 8-digit member number with the league part
 *                                            (321) taken off, so 32100574 becomes 00574.
 *                                            Leading zeros stay.
 *   teams.csv    name, division, player1..player8
 *                                          — division is always 3 digits (014, not 14).
 *                                          — the players are in the site's own order, with
 *                                            the captain first. player1 is the captain slot
 *                                            in Patch Tracker.
 *   divisions.csv division, divisionName, teams, players
 *                                          — a summary to check the pull against the site.
 */

(async () => {
  // Set SESSION to a session name to skip the picker, e.g. 'Fall 2026'.
  const SESSION = '';
  // Only pull these divisions, for a rep who reports in a few of them. Use the 3-digit number;
  // 66 and '066' both mean 066. Leave it empty, [], to pull every division in the session.
  const DIVISIONS = ['066', '682', '684', '692', '694'];
  // The league comes from the page address. Set this to skip that, e.g. 'lakeosceola'.
  const LEAGUE_SLUG = '';
  // Used when the address has no league in it; the owner's league.
  const LEAGUE_SLUG_FALLBACK = 'lakeosceola';

  // The league part of the site's 8-digit member number. 32100574 -> 00574.
  const MEMBER_PREFIX = '321';
  // What Patch Tracker stores: exactly 5 digits.
  const PLAYER_NUMBER_LENGTH = 5;
  // What Patch Tracker stores for a division: always 3 digits, leading zeros kept.
  const DIVISION_LENGTH = 3;
  // Patch Tracker holds 8 players per team.
  const MAX_TEAM_PLAYERS = 8;

  const GQL = 'https://gql.poolplayers.com/graphql';
  const token = localStorage.getItem('accessToken');
  if (!token) throw new Error('No accessToken. Log in at league.poolplayers.com first.');

  const gql = async (query, variables) => {
    const res = await fetch(GQL, {
      method: 'POST',
      // The site sends the stored token as-is, with no "Bearer " prefix.
      headers: { 'content-type': 'application/json', authorization: token },
      body: JSON.stringify([{ query, variables }]),
    });
    const body = await res.json();
    const first = Array.isArray(body) ? body[0] : body;
    if (first.errors) throw new Error(first.errors[0].message);
    return first.data;
  };

  const slug = LEAGUE_SLUG || location.pathname.split('/').filter(Boolean)[0] || LEAGUE_SLUG_FALLBACK;
  if (!slug) throw new Error('Open a page of your league first, or set LEAGUE_SLUG.');

  const leagueData = await gql(
    'query league($slug: String!) { league(slug: $slug) { id name sessions { id name } } }',
    { slug }
  );
  const league = leagueData.league;
  if (!league) throw new Error('League "' + slug + '" not found for this account.');
  const sessions = league.sessions || [];
  if (!sessions.length) throw new Error('No sessions on this league.');

  let session = sessions.find((s) => s.name === SESSION);
  if (!session) {
    const wanted = SESSION || prompt('Which session?\n' + sessions.map((s) => s.name).join('\n'), sessions[0].name);
    session = sessions.find((s) => s.name === wanted);
    if (!session) throw new Error('Session "' + wanted + '" not found.');
  }

  const divData = await gql(
    'query divisions($id: Int, $session: Int) { league(id: $id) { divisions(session: $session) { id number name } } }',
    { id: league.id, session: session.id }
  );
  const divisions = divData.league.divisions || [];
  if (!divisions.length) throw new Error('No divisions in "' + session.name + '".');

  // A division is always 3 digits: 14 -> 014, and a stored "014" stays "014".
  const pad3 = (n) => String(n == null ? '' : n).trim().padStart(DIVISION_LENGTH, '0');

  // DIVISIONS narrows the pull. Empty means every division in the session.
  const wantedCodes = DIVISIONS.map((d) => pad3(d)).filter(Boolean);
  const chosen = wantedCodes.length
    ? divisions.filter((d) => wantedCodes.includes(pad3(d.number)))
    : divisions;
  const missingCodes = wantedCodes.filter((code) => !chosen.some((d) => pad3(d.number) === code));
  if (missingCodes.length) {
    console.warn('Not in "' + session.name + '", so left out: ' + missingCodes.join(', '));
  }
  if (!chosen.length) {
    throw new Error(
      'None of the divisions in DIVISIONS (' + wantedCodes.join(', ') + ') are in "' + session.name +
      '". The divisions there are: ' + divisions.map((d) => pad3(d.number)).join(', ') + '.'
    );
  }

  // The roster fields to ask for. The site's API marks the captain with `teamCaptain` on a
  // roster player (the name comes from the API's own error when a guess is wrong: it answers
  // `Cannot query field "isCaptain" on type "Player". Did you mean "teamCaptain"?`). The other
  // names are older guesses, tried next in case the API changes. The first answer that works is
  // used for every division, and division 1's rosters are reused, so no request is wasted.
  const ROSTER_FIELDS = [
    'roster { memberNumber displayName teamCaptain }',
    'roster { memberNumber displayName isCaptain }',
    'roster { memberNumber displayName captain }',
    'roster { memberNumber displayName }',
  ];
  // Any of these on a roster player means "this player is the captain".
  const CAPTAIN_FLAGS = ['teamCaptain', 'isCaptain', 'captain'];
  const isCaptain = (p) => CAPTAIN_FLAGS.some((k) => p[k] === true);
  const rosterQuery = (fields) =>
    'query divisionRosters($id: Int!) { division(id: $id) { id teams { isBye name number ' +
    fields +
    ' } } }';

  let rosterFields = null;
  let firstDivisionTeams = null;
  let lastError = null;
  for (const fields of ROSTER_FIELDS) {
    try {
      const data = await gql(rosterQuery(fields), { id: chosen[0].id });
      rosterFields = fields;
      firstDivisionTeams = (data.division && data.division.teams) || [];
      break;
    } catch (e) {
      // That roster shape did not work: an unknown field, or no permission for the rosters.
      lastError = e;
    }
  }
  if (!rosterFields) {
    throw new Error(
      'The rosters did not load: ' + (lastError ? lastError.message : 'no answer from the site') +
      '. A permission error means the site is not logged in: log in, reload a league page, run it again.'
    );
  }
  const rosterHasCaptainFlag = /teamCaptain|isCaptain|\bcaptain\b/.test(rosterFields);

  // Five divisions at a time keeps the site happy and the pull quick.
  const pulled = [{ division: chosen[0], teams: firstDivisionTeams }];
  for (let i = 1; i < chosen.length; i += 5) {
    const batch = await Promise.all(
      chosen.slice(i, i + 5).map(async (d) => {
        const data = await gql(rosterQuery(rosterFields), { id: d.id });
        return { division: d, teams: (data.division && data.division.teams) || [] };
      })
    );
    pulled.push(...batch);
  }

  // The site's 8-digit member number with the league part taken off: 32100574 -> 00574.
  // Leading zeros are kept because the app stores a 5-character string.
  const shortNumber = (full) => {
    const s = String(full == null ? '' : full).trim();
    return s.startsWith(MEMBER_PREFIX) ? s.slice(MEMBER_PREFIX.length) : s;
  };
  // The API keeps double spaces in some names; the site shows them as one.
  const clean = (s) => String(s == null ? '' : s).replace(/\s+/g, ' ').trim();

  // The site's roster order, with the captain moved to the front if the API marks one.
  // Patch Tracker's player1 column is the captain slot.
  const orderedRoster = (team) => {
    const list = (team.roster || []).slice();
    const at = list.findIndex(isCaptain);
    if (at > 0) list.unshift(list.splice(at, 1)[0]);
    return list;
  };

  const players = new Map(); // 5-digit number -> name
  const badNumbers = [];
  const badDivisions = divisions
    .map((d) => String(d.number == null ? '' : d.number).trim())
    .filter((n) => !/^\d{3}$/.test(n));
  const clashes = [];
  const longTeams = [];
  const multiCaptain = [];
  let teamCount = 0;
  let captainAtFront = 0; // teams whose captain the site marks and the file puts in player1
  let captainMoved = 0; // of those, teams where the captain was further down the site's list

  for (const { teams } of pulled) {
    for (const t of teams) {
      if (t.isBye) continue;
      const raw = t.roster || [];
      const at = raw.findIndex(isCaptain);
      const flagged = raw.filter(isCaptain).length;
      const roster = orderedRoster(t);
      teamCount++;
      if (at >= 0) captainAtFront++;
      if (at > 0) captainMoved++;
      if (flagged > 1) multiCaptain.push(clean(t.name) + ' (' + flagged + ' players marked captain)');
      if (roster.length > MAX_TEAM_PLAYERS) longTeams.push(clean(t.name) + ' (' + roster.length + ')');
      for (const p of roster) {
        const num = shortNumber(p.memberNumber);
        const name = clean(p.displayName);
        if (!/^\d+$/.test(num) || num.length !== PLAYER_NUMBER_LENGTH) {
          badNumbers.push(String(p.memberNumber) + ' ' + name + ' -> "' + num + '"');
          continue;
        }
        if (players.has(num) && players.get(num) !== name) clashes.push(num);
        players.set(num, name);
      }
    }
  }

  const escaped = (v) => {
    const s = String(v == null ? '' : v);
    return /[",\r\n]/.test(s) ? '"' + s.replace(/"/g, '""') + '"' : s;
  };
  const lines = (rows) => rows.map((r) => r.map(escaped).join(',')).join('\r\n') + '\r\n';

  // Plain string order, not localeCompare: a locale sort ignores leading zeros, so "00999"
  // would come before "00007". The files read in number order.
  const byText = (a, b) => (a < b ? -1 : a > b ? 1 : 0);

  const playerRows = [['name', 'playerNumber']];
  for (const [num, name] of [...players.entries()].sort((a, b) => byText(a[0], b[0]))) {
    playerRows.push([name, num]);
  }

  const teamRows = [
    ['name', 'division', 'player1', 'player2', 'player3', 'player4', 'player5', 'player6', 'player7', 'player8'],
  ];
  const divisionRows = [['division', 'divisionName', 'teams', 'players']];
  const byDivision = [...pulled].sort((a, b) => byText(pad3(a.division.number), pad3(b.division.number)));
  for (const { division, teams } of byDivision) {
    const real = teams.filter((t) => !t.isBye);
    for (const t of real) {
      const nums = orderedRoster(t)
        .map((p) => shortNumber(p.memberNumber))
        .filter((num) => /^\d+$/.test(num) && num.length === PLAYER_NUMBER_LENGTH)
        .slice(0, MAX_TEAM_PLAYERS);
      teamRows.push([
        clean(t.name),
        pad3(division.number),
        ...nums,
        ...Array(MAX_TEAM_PLAYERS - nums.length).fill(''),
      ]);
    }
    divisionRows.push([
      pad3(division.number),
      clean(division.name),
      real.length,
      real.reduce((n, t) => n + orderedRoster(t).length, 0),
    ]);
  }

  // Name each file after the session so two sessions never overwrite each other: 'Spring 2027'
  // becomes spring-2027-players.csv, spring-2027-teams.csv and spring-2027-divisions.csv.
  // A pull of named divisions adds their numbers, so it never overwrites a full pull:
  // spring-2027-066-682-684-players.csv.
  const filePrefix =
    session.name.toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '') +
    (wantedCodes.length ? '-' + wantedCodes.join('-') : '');
  const files = {
    [filePrefix + '-players.csv']: lines(playerRows),
    [filePrefix + '-teams.csv']: lines(teamRows),
    [filePrefix + '-divisions.csv']: lines(divisionRows),
  };
  const warnings = {
    badNumbers,
    badDivisions,
    multiCaptain,
    clashes: [...new Set(clashes)],
    longTeams,
  };
  window.rosterPull = { league, session, files, warnings, rosterHasCaptainFlag };

  const save = (name, text) => {
    const url = URL.createObjectURL(new Blob([text], { type: 'text/csv' }));
    const a = document.createElement('a');
    a.href = url;
    a.download = name;
    document.body.appendChild(a);
    a.click();
    a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 30000);
  };
  for (const [name, text] of Object.entries(files)) save(name, text);

  const divisionCount = divisionRows.length - 1;
  console.log(
    league.name + ' — ' + session.name + ': ' +
    (wantedCodes.length
      ? divisionCount + ' of ' + divisions.length + ' divisions (' + wantedCodes.join(', ') + ')'
      : divisionCount + ' divisions') +
    ', ' + (teamRows.length - 1) + ' teams, ' + (playerRows.length - 1) + ' players.'
  );
  console.log('Saved as ' + Object.keys(files).join(', ') + '.');
  if (wantedCodes.length) {
    console.log('Only the divisions in DIVISIONS were pulled. Set DIVISIONS = [] to pull all ' + divisions.length + '.');
  }
  if (rosterHasCaptainFlag) {
    console.log(
      'Captain: the site marks it. ' + captainAtFront + ' of ' + teamCount + ' teams have the player the site ' +
      'marks as captain in player1 (' + captainMoved + ' of them were moved there from further down the site\'s list).'
    );
    if (multiCaptain.length) console.warn('Teams the site marks with more than one captain:', multiCaptain);
  } else {
    console.warn(
      'Captain: the site does not say which player is the captain, so player1 is the site\'s own ' +
      'first name on the roster. Open one team in Patch Tracker and check the captain slot.'
    );
  }
  if (badDivisions.length) console.warn('Division numbers that are not 3 digits:', badDivisions);
  if (badNumbers.length) console.warn('Member numbers that are not ' + MEMBER_PREFIX + '+5 digits:', badNumbers);
  if (warnings.clashes.length) {
    console.warn('Two players share the last ' + PLAYER_NUMBER_LENGTH + ' digits:', warnings.clashes);
  }
  if (longTeams.length) console.warn('Teams with more than ' + MAX_TEAM_PLAYERS + ' players (only the first 8 go in):', longTeams);
  console.log('Files are also in window.rosterPull.files if a download was blocked.');
})();
