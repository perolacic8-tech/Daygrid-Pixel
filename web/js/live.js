// NBA games of the picked teams, from ESPN's public pages. No key or account needed.

export const TEAMS = [
  ['1', 'ATL', 'Atlanta Hawks', '#c8102e'],
  ['2', 'BOS', 'Boston Celtics', '#008348'],
  ['17', 'BKN', 'Brooklyn Nets', '#000000'],
  ['30', 'CHA', 'Charlotte Hornets', '#008ca8'],
  ['4', 'CHI', 'Chicago Bulls', '#ce1141'],
  ['5', 'CLE', 'Cleveland Cavaliers', '#860038'],
  ['6', 'DAL', 'Dallas Mavericks', '#0064b1'],
  ['7', 'DEN', 'Denver Nuggets', '#0e2240'],
  ['8', 'DET', 'Detroit Pistons', '#1d428a'],
  ['9', 'GS', 'Golden State Warriors', '#fdb927'],
  ['10', 'HOU', 'Houston Rockets', '#ce0e2d'],
  ['11', 'IND', 'Indiana Pacers', '#0c2340'],
  ['12', 'LAC', 'LA Clippers', '#12173f'],
  ['13', 'LAL', 'Los Angeles Lakers', '#552583'],
  ['29', 'MEM', 'Memphis Grizzlies', '#5d76a9'],
  ['14', 'MIA', 'Miami Heat', '#98002e'],
  ['15', 'MIL', 'Milwaukee Bucks', '#00471b'],
  ['16', 'MIN', 'Minnesota Timberwolves', '#266092'],
  ['3', 'NO', 'New Orleans Pelicans', '#0a2240'],
  ['18', 'NY', 'New York Knicks', '#1d428a'],
  ['25', 'OKC', 'Oklahoma City Thunder', '#007ac1'],
  ['19', 'ORL', 'Orlando Magic', '#0150b5'],
  ['20', 'PHI', 'Philadelphia 76ers', '#1d428a'],
  ['21', 'PHX', 'Phoenix Suns', '#29127a'],
  ['22', 'POR', 'Portland Trail Blazers', '#e03a3e'],
  ['23', 'SAC', 'Sacramento Kings', '#5a2d81'],
  ['24', 'SA', 'San Antonio Spurs', '#000000'],
  ['28', 'TOR', 'Toronto Raptors', '#d91244'],
  ['26', 'UTAH', 'Utah Jazz', '#4e008e'],
  ['27', 'WSH', 'Washington Wizards', '#e31837'],
].map(([id, short, name, color]) => ({ id, short, name, color }));
export const teamById = (id) => TEAMS.find((t) => t.id === String(id));

const API = 'https://site.api.espn.com/apis/site/v2/sports/basketball/nba';
const LIVE_MS = 5 * 3600000;

// ESPN sorts games by the date in New York.
export const gameDate = (time) =>
  new Intl.DateTimeFormat('en-CA', { timeZone: 'America/New_York' }).format(time).replaceAll('-', '');

export function readGames(json) {
  return (json.events ?? []).flatMap((event) => {
    const game = event.competitions[0];
    const side = (where) => {
      const c = game.competitors.find((x) => x.homeAway === where);
      const records = c?.record ?? c?.records ?? [];
      return c && {
        id: c.team.id, short: c.team.abbreviation, name: c.team.shortDisplayName ?? c.team.displayName,
        score: Number(c.score?.value ?? c.score) || 0, record: records[0]?.displayValue ?? records[0]?.summary ?? '',
      };
    };
    const { state, shortDetail } = (game.status ?? event.status).type;
    const [home, away] = [side('home'), side('away')];
    return home && away ? [{ id: event.id, date: event.date, state, detail: shortDetail, home, away }] : [];
  });
}

// The last five results, a running game and the next three games of one team.
export function pickGames(games, now) {
  const sorted = [...games].sort((a, b) => a.date.localeCompare(b.date));
  return {
    results: sorted.filter((g) => g.state === 'post').slice(-5).reverse(),
    live: sorted.filter((g) => g.state === 'in'),
    next: sorted.filter((g) => g.state === 'pre' && Date.parse(g.date) > now - LIVE_MS).slice(0, 3),
  };
}

async function getJson(url) {
  const response = await fetch(url, { signal: AbortSignal.timeout(15000) });
  if (!response.ok) throw new Error(`HTTP ${response.status}`);
  return response.json();
}

export async function fetchTeam(id, now = Date.now()) {
  const games = readGames(await getJson(`${API}/teams/${id}/schedule`));
  const running = games.find((g) => g.state !== 'post' && Date.parse(g.date) < now && Date.parse(g.date) > now - LIVE_MS);
  if (running) {
    // The team page lags behind during a game, the scoreboard does not.
    const board = readGames(await getJson(`${API}/scoreboard?dates=${gameDate(Date.parse(running.date))}`));
    const current = board.find((g) => g.id === running.id);
    if (current) games[games.indexOf(running)] = current;
  }
  return pickGames(games, now);
}

// Inside Claude, pages cannot load ESPN. There, nba.json holds a copy that is made with scripts/nba.mjs.
export async function fetchNba(ids) {
  try {
    return { teams: Object.fromEntries(await Promise.all(ids.map(async (id) => [id, await fetchTeam(id)]))), at: null };
  } catch (error) {
    const copy = await getJson('nba.json').catch(() => { throw error; });
    return { teams: Object.fromEntries(ids.map((id) => [id, copy.teams[id]])), at: copy.at };
  }
}
