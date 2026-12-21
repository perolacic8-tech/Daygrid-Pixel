// Writes nba.json, the copy of all teams' games for places where the app cannot load ESPN itself.
import { writeFile } from 'node:fs/promises';
import { TEAMS, readGames, pickGames } from '../js/live.js';

// In Node, fetch only uses the proxy settings of the machine when NODE_USE_ENV_PROXY=1 is set.
const teams = {};
for (const { id } of TEAMS) {
  const response = await fetch(`https://site.api.espn.com/apis/site/v2/sports/basketball/nba/teams/${id}/schedule`);
  if (!response.ok) throw new Error(`Team ${id}: HTTP ${response.status}`);
  teams[id] = pickGames(readGames(await response.json()), Date.now());
}
await writeFile(new URL('../nba.json', import.meta.url), JSON.stringify({ at: new Date().toISOString(), teams }));
console.log(`Saved ${TEAMS.length} teams`);
