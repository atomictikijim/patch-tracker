/* pull-roster.js — rebuild the Patch Tracker upload CSVs from league.poolplayers.com
 *
 * HOW TO RUN
 *   1. Log in at https://league.poolplayers.com and open any page of your league
 *      (for example …/lakeosceola/divisions).
 *   2. Open the browser console (F12 → Console) and paste this whole file, then Enter.
 *   3. It downloads three files named after the session, for example
 *      spring-2027-players.csv, spring-2027-teams.csv and spring-2027-divisions.csv.
 *      Chrome may ask "Allow multiple downloads" — click Allow.
 *
 * The script reads the token the site stored when you logged in, so run it in the same
 * browser you logged in with. A stale token fails with "Your token is no longer valid":
 * reload a league page once and run it again.
 *
 * Import players.csv on the Players tab first, then teams.csv on the Teams tab.
 */

(async () => {
  // Set SESSION to a session name to skip the picker, e.g. 'Fall 2026'.
  const SESSION = '';
  // Set LEAGUE_SLUG to skip taking it from the page URL, e.g. 'lakeosceola'.
  const LEAGUE_SLUG = '';

  // The site shows 8-digit member numbers that all start with this; the app wants the last 5.
  const MEMBER_PREFIX = '321';
  const PLAYER_NUMBER_LENGTH = 5;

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

  const slug = LEAGUE_SLUG || location.pathname.split('/').filter(Boolean)[0];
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
  const divisions = divData.league.divisions;

  const ROSTERS = `query divisionRosters($id: Int!) {
    division(id: $id) {
      id
      teams {
        isBye
        name
        number
        roster { memberNumber displayName }
      }
    }
  }`;

  // Five divisions at a time keeps the site happy and the pull quick.
  const pulled = [];
  for (let i = 0; i < divisions.length; i += 5) {
    const batch = await Promise.all(
      divisions.slice(i, i + 5).map(async (d) => {
        const data = await gql(ROSTERS, { id: d.id });
        return { division: d, teams: data.division.teams || [] };
      })
    );
    pulled.push(...batch);
  }

  const short = (full) => String(full).slice(-PLAYER_NUMBER_LENGTH).padStart(PLAYER_NUMBER_LENGTH, '0');
  // The API keeps double spaces in some names; the site shows them as one.
  const clean = (s) => String(s == null ? '' : s).replace(/\s+/g, ' ').trim();
  const players = new Map(); // 5-digit number -> name
  const clashes = [];
  for (const { teams } of pulled) {
    for (const t of teams) {
      for (const p of t.roster || []) {
        const num = short(p.memberNumber);
        if (players.has(num) && players.get(num) !== clean(p.displayName)) clashes.push(num);
        players.set(num, clean(p.displayName));
      }
    }
  }
  const badPrefix = [];
  for (const { teams } of pulled) {
    for (const t of teams) for (const p of t.roster || []) {
      if (!String(p.memberNumber).startsWith(MEMBER_PREFIX)) badPrefix.push(p.memberNumber + ' ' + clean(p.displayName));
    }
  }

  const cell = (v) => {
    const s = String(v == null ? '' : v);
    return /[",\r\n]/.test(s) ? '"' + s.replace(/"/g, '""') + '"' : s;
  };
  const lines = (rows) => rows.map((r) => r.map(cell).join(',')).join('\r\n') + '\r\n';

  const playerRows = [['name', 'playerNumber', 'phoneNumber', 'email']];
  for (const [num, name] of [...players.entries()].sort((a, b) => a[0].localeCompare(b[0]))) {
    playerRows.push([name, num, '', '']);
  }

  const teamRows = [['name', 'division', 'player1', 'player2', 'player3', 'player4', 'player5', 'player6', 'player7', 'player8']];
  const divisionRows = [['division', 'divisionName', 'teams', 'players']];
  for (const { division, teams } of [...pulled].sort((a, b) => a.division.number.localeCompare(b.division.number))) {
    const real = teams.filter((t) => !t.isBye);
    for (const t of real) {
      const nums = (t.roster || []).map((p) => short(p.memberNumber)).slice(0, 8);
      teamRows.push([clean(t.name), division.number, ...nums, ...Array(8 - nums.length).fill('')]);
    }
    divisionRows.push([division.number, clean(division.name), real.length, real.reduce((n, t) => n + (t.roster || []).length, 0)]);
  }

  // Name each file after the session so two sessions never overwrite each other: 'Spring 2027'
  // becomes spring-2027-players.csv, spring-2027-teams.csv and spring-2027-divisions.csv.
  const filePrefix = session.name.toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '');
  const files = {
    [filePrefix + '-players.csv']: lines(playerRows),
    [filePrefix + '-teams.csv']: lines(teamRows),
    [filePrefix + '-divisions.csv']: lines(divisionRows),
  };
  window.rosterPull = { league, session, files };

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

  console.log(
    league.name + ' — ' + session.name + ': ' +
    divisionRows.length - 1 + ' divisions, ' + teamRows.length - 1 + ' teams, ' + playerRows.length - 1 + ' players.'
  );
  console.log('Saved as ' + Object.keys(files).join(', ') + '.');
  if (badPrefix.length) console.warn('Member numbers not starting with ' + MEMBER_PREFIX + ':', badPrefix);
  if (clashes.length) console.warn('Two players share the last ' + PLAYER_NUMBER_LENGTH + ' digits:', [...new Set(clashes)]);
  console.log('Files are also in window.rosterPull.files if a download was blocked.');
})();
