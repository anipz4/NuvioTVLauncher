// The EuroLeague and the EuroCup, from the services behind their own site (not official ones for others to use).
import { ask, game } from "./season.js";

const SITE = "https://api-live.euroleague.net/v2/competitions/";
const LIVE = "https://live.euroleague.net/api/Header";
const MINUTES = 40;

const side = (s) => {
  const c = s?.club;
  if (!c?.code || !c.name || c.isVirtual) return null; // A playoff game whose teams aren't known yet
  return { team: { id: c.code, displayName: c.name.trim(), shortDisplayName: (c.abbreviatedName || c.name).trim(), abbreviation: c.tvCode || c.code, logo: c.images?.crest || null }, score: s.score };
};

/** One game of the season, or null while its teams aren't known. */
export function event(g) {
  const home = side(g.local);
  const away = side(g.road);
  if (!g.identifier || !home || !away || !Number.isFinite(Date.parse(g.utcDate))) return null;
  const extra = Object.keys(g.local.partials?.extraPeriods ?? {}).length > 0;
  return game({ id: g.identifier, date: g.utcDate, state: g.played ? "post" : "pre", detail: g.played && extra ? "Final/OT" : "", venue: g.venue?.name, home, away });
}

/** [e] with what the live service says of it, or null when it has nothing yet. */
export function withScore(e, h) {
  if (!h || !(Number(h.ScoreA) + Number(h.ScoreB) > 0 || h.Live)) return null;
  const [home, away] = e.competitions[0].competitors;
  const played = parseInt(h.GameTime, 10) || 0;
  const over = !h.Live && played >= MINUTES;
  const quarter = parseInt(h.Quarter, 10);
  const detail = over ? (played > MINUTES ? "Final/OT" : "Final") : quarter ? `${quarter > 4 ? "OT" : "Q" + quarter} ${h.RemainingPartialTime ?? ""}`.trim() : "Live";
  return game({
    id: e.id, date: e.date, state: over ? "post" : "in", detail, venue: e.competitions[0].venue?.fullName,
    home: { team: home.team, score: Number(h.ScoreA) }, away: { team: away.team, score: Number(h.ScoreB) },
  });
}

const league = (name, code) => ({
  name,
  source: "euroleaguebasketball.net",
  async season(now) {
    const d = new Date(now);
    const year = d.getUTCMonth() >= 7 ? d.getUTCFullYear() : d.getUTCFullYear() - 1; // From August on, the new season
    return ((await ask(`${SITE}${code}/seasons/${code}${year}/games`)).data ?? []).map(event).filter(Boolean);
  },
  async live(playing) {
    const found = await Promise.all(playing.map(async (e) => {
      const [seasonCode, gameCode] = e.id.split("_");
      return withScore(e, await ask(`${LIVE}?gamecode=${gameCode}&seasoncode=${seasonCode}`).catch(() => null));
    }));
    return new Map(found.filter(Boolean).map((e) => [e.id, e]));
  },
});

export const euroleague = league("euroleague", "E");
export const eurocup = league("eurocup", "U");
