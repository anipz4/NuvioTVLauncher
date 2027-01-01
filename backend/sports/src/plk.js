// The Polish Basketball League, from the pages of its own site: they carry their games as data (not an official service).
import { ask, game } from "./season.js";

const SITE = "https://plk.pl/";
/** The page sends its data in pieces; a game can be cut in two by this. */
const SEAM = /"\]\)<\/script><script>self\.__next_f\.push\(\[1,"/g;

const side = (t, score) => (t?.id && t.name ? { team: { id: String(t.id), displayName: t.name, shortDisplayName: t.shortName || t.name, abbreviation: short(t.name), logo: t.logoUrl || null }, score } : null);
/** "WKS Śląsk Wrocław" is "WRO": the site has no short codes, and names begin with a sponsor. */
const short = (name) => name.split(" ").at(-1).slice(0, 3).toUpperCase();

/** One game, or null while its teams aren't known. A game that has begun counts as on, with its score once the site gives one. */
export function event(g, now) {
  const home = side(g.homeTeam, g.resultHome);
  const away = side(g.guestTeam, g.resultGuest);
  const start = Date.parse(g.date);
  if (!g.id || !home || !away || !Number.isFinite(start)) return null;
  const state = g.isFinished ? "post" : now >= start && now < start + 3 * 3_600_000 ? "in" : "pre";
  return game({ id: "plk-" + g.id, date: g.date, state, detail: state === "post" && g.overtime?.length ? "Final/OT" : "", home, away });
}

/** The games in a page's data. */
export function games(html, now) {
  const text = html.replace(SEAM, "");
  const found = new Map();
  for (let at = text.indexOf('\\"gameNo\\"'); at >= 0; at = text.indexOf('\\"gameNo\\"', at + 1)) {
    const from = text.lastIndexOf('{\\"id\\":\\"', at);
    const to = text.indexOf(',\\"tvBroadcasts\\"', at);
    if (from < 0 || to < 0) continue;
    const id = text.slice(from + 10, text.indexOf('\\"', from + 10));
    if (found.has(id)) continue; // The page lists many games twice
    try {
      const e = event(JSON.parse(JSON.parse(`"${text.slice(from, to)}}"`)), now);
      if (e) found.set(id, e);
    } catch {
      // Not a whole game
    }
  }
  return [...found.values()];
}

export const plk = {
  name: "plk",
  source: "plk.pl",
  season: async (now) => games(await ask(SITE + "terminarz", "text/html"), now),
  // The front page has the games of these days, and is a tenth of the size.
  live: async (playing, now) => {
    const ids = new Set(playing.map((e) => e.id));
    const front = games(await ask(SITE, "text/html"), now).filter((e) => ids.has(e.id));
    return new Map([...playing.map((e) => [e.id, begun(e)]), ...front.map((e) => [e.id, e])]);
  },
};

/** A saved game that has begun since. */
const begun = (e) => {
  const [home, away] = e.competitions[0].competitors;
  return game({ id: e.id, date: e.date, state: "in", home: { team: home.team }, away: { team: away.team } });
};
