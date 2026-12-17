/* pull-mvp.js — list the 1st and 2nd place MVP players in each division from league.poolplayers.com
 *
 * HOW TO RUN
 *   1. Log in at https://league.poolplayers.com and open the page that lists all the
 *      divisions, https://league.poolplayers.com/lakeosceola/divisions. Any page of the
 *      same league works: the league comes from the address.
 *   2. Open the browser console (F12 → Console), paste this whole file, press Enter.
 *   3. Pick the session when it asks. It pulls every division in that session and downloads one
 *      file named after the session: spring-2027-mvp.csv. Set DIVISIONS at the top of this file
 *      to pull only some divisions; the file then carries their numbers, for example
 *      spring-2027-066-682-684-mvp.csv.
 *   4. The console prints a table of the players and starts the download.
 *
 * The script reads the token the site stored when you logged in, so run it in the same
 * browser you logged in with. A stale token fails with "Your token is no longer valid":
 * reload a league page once and run it again.
 *
 * WHAT THE FILE HOLDS
 *   name, playerNumber, skillLevel, division, divisionName, tier, rank
 *     — name is the player's display name as the site shows it.
 *     — playerNumber is the 5-digit member number with the league part (321) taken off,
 *       the same rule as pull-roster.js: 32100574 becomes 00574. Leading zeros stay.
 *     — skillLevel is the player's skill level (the site's skillLevel field).
 *     — division is always 3 digits (014, not 14); divisionName is the site's name for it.
 *     — rank is 1 or 2 in the player's Skill Level Grouping (tier).
 *     — tier is the Skill Level Grouping name, for example SL 4-5 or SL 2-3 (8-Ball).
 *
 * HOW THE PLACES ARE CHOSEN
 *   The MVP standings are per division and per Skill Level Grouping (tier), as the site's
 *   MVP page shows them. Only qualified players are used: the site's default "Qualified"
 *   view, which leaves out players who have not played the division's minimum matches.
 *   A player is listed when their rank in their tier is 1 or 2 (PLACES below).
 */

(async () => {
  // Printed first so a run that stops early never looks like nothing happened.
  console.log('MVP pull: starting.');

  // Set SESSION to a session name to skip the picker, e.g. 'Fall 2026'.
  const SESSION = '';
  // Empty means every division in the session, the whole league. To pull only some divisions,
  // for a rep who reports in a few of them, list them here: ['066', '682', '684']. Use the
  // 3-digit number; 66 and '066' both mean 066.
  const DIVISIONS = [];
  // The league comes from the page address. Set this to skip that, e.g. 'lakeosceola'.
  const LEAGUE_SLUG = '';
  // Used when the address has no league in it; the owner's league.
  const LEAGUE_SLUG_FALLBACK = 'lakeosceola';

  // Which places in each Skill Level Grouping (tier) to list. [1, 2] is 1st and 2nd place.
  const PLACES = [1, 2];

  // The league part of the site's 8-digit member number. 32100574 -> 00574.
  const MEMBER_PREFIX = '321';
  // What Patch Tracker stores: exactly 5 digits.
  const PLAYER_NUMBER_LENGTH = 5;
  // What Patch Tracker stores for a division: always 3 digits, leading zeros kept.
  const DIVISION_LENGTH = 3;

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
    if (!wanted) {
      const cancel = new Error('No session picked.');
      cancel.cancelled = true;
      throw cancel;
    }
    session = sessions.find((s) => s.name === wanted);
    if (!session) {
      throw new Error(
        'Session "' + wanted + '" not found. The sessions are: ' + sessions.map((s) => s.name).join(', ') + '.'
      );
    }
  }
  console.log('MVP pull: league "' + league.name + '", session "' + session.name + '".');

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

  // The site's MVP page asks for these fields. The rank, pa and ppm fields live on the
  // EightBallPlayer and NineBallPlayer types, not on the Player type, so they come through
  // inline fragments the same way the site asks for them.
  const PLAYER_FIELDS =
    'id displayName memberNumber skillLevel matchesPlayed matchesWon member { id } ' +
    '... on EightBallPlayer { matchesNeededToQualify pa ppm rank } ' +
    '... on NineBallPlayer { matchesNeededToQualify pa ppm rank } ';
  // qualified: true is the MVP page's default (the qualified-only standings). mvp.players is
  // the "All Skill Levels" table and is only used as a fallback when the site sends no tiers.
  const mvpQuery =
    'query divisionMvp($id: Int!, $qualified: Boolean) { division(id: $id) { id mvp { ' +
    'id active programTitle notes minimumMatchesToQualify ' +
    'tiers { id tierName beginningSkill endingSkill players(qualified: $qualified) { ' +
    PLAYER_FIELDS +
    '} } ' +
    'players(qualified: $qualified) { ' +
    PLAYER_FIELDS +
    '} } } }';

  const fetchMvp = async (d) => {
    try {
      const data = await gql(mvpQuery, { id: d.id, qualified: true });
      return { division: d, mvp: data.division && data.division.mvp };
    } catch (e) {
      return { division: d, mvp: null, error: e };
    }
  };

  // The first division is fetched alone so a permission problem stops the run with one
  // clear message instead of half a file.
  const pulled = [];
  const first = await fetchMvp(chosen[0]);
  if (first.error) {
    const msg = first.error.message || String(first.error);
    throw new Error(
      'The MVP standings did not load: ' + msg + '. ' +
      (/not allowed|forbidden/i.test(msg)
        ? 'Log in at league.poolplayers.com, reload a league page, then run it again. ' +
          'The site only shows a division\'s MVP standings to the league operator or that division\'s members.'
        : 'Reload the league page and run it again.')
    );
  }
  pulled.push(first);

  // Five divisions at a time keeps the site happy and the pull quick.
  for (let i = 1; i < chosen.length; i += 5) {
    const batch = await Promise.all(chosen.slice(i, i + 5).map(fetchMvp));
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

  // A tier's name, with a fallback made from its skill numbers when the site sends none.
  const tierLabel = (t) => {
    const name = clean(t.tierName);
    if (name) return name;
    const a = t.beginningSkill;
    const b = t.endingSkill;
    if (a != null && b != null) return 'SL ' + a + (String(a) === String(b) ? '' : '-' + b);
    if (a != null) return 'SL ' + a;
    if (b != null) return 'SL ' + b;
    return '';
  };

  const seen = new Map(); // division|player key -> row, so a player is listed once per division
  const badNumbers = [];
  const noProgram = [];
  const failed = [];

  for (const { division, mvp, error } of pulled) {
    const code = pad3(division.number);
    const divisionName = clean(division.name);
    if (error) {
      failed.push(code + ' ' + divisionName + ' (' + (error.message || error) + ')');
      continue;
    }
    if (!mvp || mvp.active === false) {
      noProgram.push(code + ' ' + divisionName);
      continue;
    }

    // The official divisional MVP standings are per Skill Level Grouping (tier). If the site
    // sends no tiers, fall back to the one combined list so a division still comes out.
    let groups = (mvp.tiers || []).map((t) => ({
      tier: tierLabel(t),
      start: t.beginningSkill,
      players: t.players || [],
    }));
    if (!groups.length && (mvp.players || []).length) {
      groups = [{ tier: 'All Skill Levels', start: null, players: mvp.players }];
    }

    for (const group of groups) {
      for (const p of group.players) {
        const rank = Number(p.rank);
        if (!Number.isFinite(rank) || !PLACES.includes(rank)) continue;

        const name = clean(p.displayName);
        const num = shortNumber(p.memberNumber);
        if (!/^\d+$/.test(num) || num.length !== PLAYER_NUMBER_LENGTH) {
          badNumbers.push(String(p.memberNumber == null ? '' : p.memberNumber) + ' ' + name + ' (' + code + ')');
        }
        const skillLevel = p.skillLevel == null ? '' : String(p.skillLevel);
        const row = {
          name,
          playerNumber: num,
          skillLevel,
          division: code,
          divisionName,
          tier: group.tier,
          rank,
          _start: group.start == null ? Number.MAX_SAFE_INTEGER : Number(group.start),
        };
        const key = code + '|' + (num || name);
        const prior = seen.get(key);
        if (prior && prior.rank <= rank) continue;
        seen.set(key, row);
      }
    }
  }

  const finalRows = [...seen.values()];

  const escaped = (v) => {
    const s = String(v == null ? '' : v);
    return /[",\r\n]/.test(s) ? '"' + s.replace(/"/g, '""') + '"' : s;
  };
  const lines = (table) => table.map((r) => r.map(escaped).join(',')).join('\r\n') + '\r\n';

  // Plain string order, not localeCompare: a locale sort ignores leading zeros, so "00999"
  // would come before "00007". The file reads in number order.
  const byText = (a, b) => (a < b ? -1 : a > b ? 1 : 0);

  const columns = ['name', 'playerNumber', 'skillLevel', 'division', 'divisionName', 'tier', 'rank'];
  finalRows.sort(
    (a, b) =>
      byText(a.division, b.division) ||
      a._start - b._start ||
      byText(a.tier, b.tier) ||
      a.rank - b.rank ||
      byText(a.playerNumber, b.playerNumber) ||
      byText(a.name, b.name)
  );

  const csvRows = [columns.slice()];
  for (const r of finalRows) csvRows.push(columns.map((c) => r[c]));

  // Name the file after the session so two sessions never overwrite each other: 'Spring 2027'
  // becomes spring-2027-mvp.csv. A pull of named divisions adds their numbers, so it never
  // overwrites a full pull: spring-2027-066-682-684-mvp.csv.
  const filePrefix =
    session.name.toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '') +
    (wantedCodes.length ? '-' + wantedCodes.join('-') : '');
  const files = {
    [filePrefix + '-mvp.csv']: lines(csvRows),
  };
  const warnings = { badNumbers, noProgram, failed };
  window.mvpPull = { league, session, files, rows: finalRows, warnings };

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

  if (finalRows.length) {
    console.table(
      finalRows.map((r) => ({
        division: r.division,
        tier: r.tier,
        rank: r.rank,
        name: r.name,
        playerNumber: r.playerNumber,
        skillLevel: r.skillLevel,
      }))
    );
  }
  const pulledCodes = chosen.map((d) => pad3(d.number));
  console.log(
    league.name + ' — ' + session.name + ': ' +
    finalRows.length + ' player(s) in ' +
    (PLACES.length === 1 ? 'place ' : 'places ') + PLACES.join(' or ') + ', ' +
    (wantedCodes.length
      ? 'from ' + chosen.length + ' of ' + divisions.length + ' divisions (' + pulledCodes.join(', ') + ')'
      : 'from ' + chosen.length + ' divisions') + '.'
  );
  console.log('Saved as ' + Object.keys(files).join(', ') + '.');
  if (wantedCodes.length) {
    console.log('Only the divisions in DIVISIONS were pulled. Set DIVISIONS = [] to pull all ' + divisions.length + '.');
  }
  if (!finalRows.length) {
    console.warn('No player was in a listed place. Check the division and the session, or whether the MVP program has started.');
  }
  if (noProgram.length) {
    console.warn('No active MVP program, so left out:', noProgram);
  }
  if (failed.length) {
    console.warn('The MVP standings did not load for:', failed);
  }
  if (badNumbers.length) {
    console.warn(
      'Member numbers that are not ' + MEMBER_PREFIX + '+5 digits (kept as the site sent them):',
      badNumbers
    );
  }
  console.log('Files are also in window.mvpPull.files if a download was blocked.');
})().catch((e) => {
  // Without this handler an error inside the async script is only a rejected promise,
  // which some consoles hide, so the run ends with no prompt and no visible reason.
  const msg = (e && e.message) || String(e);
  window.mvpPull = { error: msg };
  if (e && e.cancelled) {
    console.log('MVP pull: stopped. ' + msg);
    return;
  }
  console.error('MVP pull failed:', msg, e);
  try {
    alert('MVP pull failed: ' + msg);
  } catch (_) {
    // The alert can be blocked; the console error above still says why.
  }
});
