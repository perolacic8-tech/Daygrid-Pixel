// NBA scores from ESPN's public scoreboard. No key or account needed.

const CACHE_MS = 60000;
let cache = null;

const compact = (date) =>
  `${date.getFullYear()}${String(date.getMonth() + 1).padStart(2, '0')}${String(date.getDate()).padStart(2, '0')}`;

export function readGames(json) {
  return (json.events ?? []).map((event) => {
    const game = event.competitions[0];
    const side = (where) => {
      const c = game.competitors.find((x) => x.homeAway === where);
      return {
        name: c.team.shortDisplayName ?? c.team.displayName, short: c.team.abbreviation,
        color: /^[\da-f]{6}$/i.test(c.team.color) ? `#${c.team.color}` : '#7c5cf0',
        score: Number(c.score) || 0, record: c.records?.[0]?.summary ?? '',
      };
    };
    const { state, shortDetail } = event.status.type;
    return { id: event.id, date: new Date(event.date), state, detail: shortDetail, home: side('home'), away: side('away') };
  });
}

// Games run through the European night, so yesterday, today and tomorrow are loaded together.
export async function fetchNba() {
  if (cache && Date.now() - cache.at < CACHE_MS) return cache.games;
  const day = (offset) => compact(new Date(Date.now() + offset * 86400000));
  const response = await fetch(
    `https://site.api.espn.com/apis/site/v2/sports/basketball/nba/scoreboard?dates=${day(-1)}-${day(1)}&limit=60`,
    { signal: AbortSignal.timeout(10000) },
  );
  if (!response.ok) throw new Error(`HTTP ${response.status}`);
  cache = { at: Date.now(), games: readGames(await response.json()) };
  return cache.games;
}
