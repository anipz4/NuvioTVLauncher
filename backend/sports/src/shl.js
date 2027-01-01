// The Swedish Hockey League, from its own site (not an official service), in the shape of ESPN's scoreboard that the app reads.
// The site gives a season in one large answer: it is asked here once for everybody, and kept.
const SITE = "https://www.shl.se/api/sports-v2/";
const SERIES = "qQ9-bb0bzEWUk";
/** The regular season, the playoffs and the relegation series. */
const PARTS = ["qQ9-af37Ti40B", "qQ9-7debq38kX", "qRf-347BaDIOc"];
const NAME = "own/shl.json";
const MINUTE = 60_000;
/** How old the copy may get: with a game on, and otherwise. Every new copy is a save, and those are limited (README.md). */
const BUSY_AGE = 2 * MINUTE;
const QUIET_AGE = 30 * MINUTE;

async function ask(path) {
  const r = await fetch(SITE + path, { headers: { accept: "application/json", "user-agent": "nuvio-launcher-sports" }, signal: AbortSignal.timeout(8000) });
  if (!r.ok) throw new Error("shl.se answered " + r.status);
  return r.json();
}

const team = (info) => {
  const names = info?.names;
  if (!info?.uuid || !names?.long) return null; // A playoff game whose teams aren't known yet
  return { id: info.uuid, displayName: names.long, shortDisplayName: names.short || names.long, abbreviation: names.code || names.long.slice(0, 3).toUpperCase(), logo: info.icon || null };
};

function status(g) {
  if (g.state === "pre-game") return { state: "pre", description: "Scheduled", shortDetail: "" };
  if (g.state !== "post-game") return { state: "in", description: "In Progress", shortDetail: "Live" };
  return { state: "post", description: "Final", shortDetail: g.shootout ? "Final/SO" : g.overtime ? "Final/OT" : "Final" };
}

/** One game as ESPN writes it, or null while its teams or time aren't known. */
export function event(g) {
  const home = team(g.homeTeamInfo);
  const away = team(g.awayTeamInfo);
  if (!g.uuid || !home || !away || !Number.isFinite(Date.parse(g.rawStartDateTime))) return null;
  const type = { name: "", ...status(g) };
  const [h, a] = [g.homeTeamInfo.score, g.awayTeamInfo.score];
  const side = (homeAway, t, own, other) => ({
    homeAway, team: t, score: type.state === "pre" || own == null ? "" : String(own), winner: type.state === "post" && Number(own) > Number(other),
  });
  const competition = { status: { type }, competitors: [side("home", home, h, a), side("away", away, a, h)] };
  if (g.venueInfo?.name) competition.venue = { fullName: g.venueInfo.name };
  return { id: "shl-" + g.uuid, date: g.rawStartDateTime, status: { type }, name: `${away.displayName} at ${home.displayName}`, competitions: [competition] };
}

/** Whether one of [events] is on at [now], or about to be. */
export const busy = (events, now) => events.some((e) => {
  const start = Date.parse(e.date);
  return e.status.type.state !== "post" && now > start - 10 * MINUTE && now < start + 5 * 60 * MINUTE;
});

async function season(now) {
  const { defaultSsgtFilter } = await ask("season-series-game-types-filter");
  if (!defaultSsgtFilter?.season) throw new Error("shl.se named no season");
  const parts = await Promise.all(PARTS.map((part, i) =>
    ask(`game-schedule?seasonUuid=${encodeURIComponent(defaultSsgtFilter.season)}&seriesUuid=${SERIES}&gameTypeUuid=${part}&gamePlace=all&played=all`)
      // Without the regular season there is nothing worth keeping; the other two are a bonus.
      .catch((e) => { if (i === 0) throw e; return {}; })));
  const events = parts.flatMap((p) => (p.gameInfo ?? []).map(event)).filter(Boolean).sort((a, b) => (a.date < b.date ? -1 : 1));
  if (!events.length) throw new Error("shl.se listed no games");
  const teams = new Map(events.flatMap((e) => e.competitions[0].competitors.map((c) => [c.team.id, c.team])));
  return { source: "shl.se", generatedAt: now, teams: [...teams.values()], events };
}

/** { body, seconds } to answer with; null when neither the site nor a saved copy has anything. */
export async function shl(env, now) {
  const { value, metadata } = await env.COPIES.getWithMetadata(NAME, "arrayBuffer");
  // [busyFrom]: the next game's start, so a quiet copy doesn't outlive the face-off.
  const age = value ? now - metadata.savedAt : Infinity;
  const limit = metadata?.busy || now > (metadata?.busyFrom ?? Infinity) ? BUSY_AGE : QUIET_AGE;
  if (age < limit) return { body: value, seconds: limit === BUSY_AGE ? 60 : 300 };
  try {
    const file = await season(now);
    const on = busy(file.events, now);
    const next = file.events.map((e) => Date.parse(e.date)).find((t) => t > now);
    const body = JSON.stringify(file);
    await env.COPIES.put(NAME, body, { metadata: { savedAt: now, busy: on, busyFrom: next } });
    return { body, seconds: on ? 60 : 300 };
  } catch (error) {
    console.warn("shl", error?.message);
    return value ? { body: value, seconds: 60 } : null;
  }
}
