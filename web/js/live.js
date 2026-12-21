// NBA scores from ESPN's public scoreboard. No key or account needed.

const CACHE_MS = 60000;
let cache = null;

// ESPN sorts games by the date in New York and only answers for one date at a time.
export const gameDate = (time) =>
  new Intl.DateTimeFormat('en-CA', { timeZone: 'America/New_York' }).format(time).replaceAll('-', '');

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

async function gamesOn(date) {
  const response = await fetch(
    `https://site.api.espn.com/apis/site/v2/sports/basketball/nba/scoreboard?dates=${date}`,
    { signal: AbortSignal.timeout(10000) },
  );
  if (!response.ok) throw new Error(`HTTP ${response.status}`);
  return readGames(await response.json());
}

// Yesterday, today and tomorrow. One failed day does not hide the other two.
export async function fetchNba() {
  if (cache && Date.now() - cache.at < CACHE_MS) return cache.games;
  const days = await Promise.allSettled([-1, 0, 1].map((offset) => gamesOn(gameDate(Date.now() + offset * 86400000))));
  const loaded = days.filter((d) => d.status === 'fulfilled');
  if (!loaded.length) throw days[0].reason;
  cache = { at: Date.now(), games: loaded.flatMap((d) => d.value) };
  return cache.games;
}
