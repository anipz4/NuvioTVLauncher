// A league's season from its own site, in the shape of ESPN's scoreboard, for the leagues with two sources: the whole
// season, which is saved, and the scores of the games on now, which aren't.
const MINUTE = 60_000;
const HOUR = 60 * MINUTE;
/** How old the saved season may get: around games, for their results, and otherwise. */
const NEAR_AGE = 30 * MINUTE;
const QUIET_AGE = 6 * HOUR;
/** A game can be on from its start until this much later. */
const GAME = 3 * HOUR;

export const ask = async (url, type = "application/json") => {
  const r = await fetch(url, { headers: { accept: type, "user-agent": "nuvio-launcher-sports" }, signal: AbortSignal.timeout(8000) });
  if (!r.ok) throw new Error(new URL(url).host + " answered " + r.status);
  return type === "application/json" ? r.json() : r.text();
};

const STATES = { pre: ["Scheduled", ""], in: ["In Progress", "Live"], post: ["Final", "Final"] };

/** One game: [home] and [away] are { team, score }, [detail] is "Final/OT" or "Q3 04:12". */
export function game({ id, date, state, detail, venue, home, away }) {
  const type = { name: "", state, description: STATES[state][0], shortDetail: detail || STATES[state][1] };
  const side = (homeAway, own, other) => ({
    homeAway, team: own.team, score: state === "pre" || own.score == null ? "" : String(own.score), winner: state === "post" && Number(own.score) > Number(other.score),
  });
  const competition = { status: { type }, competitors: [side("home", home, away), side("away", away, home)] };
  if (venue) competition.venue = { fullName: venue };
  return { id, date, status: { type }, name: `${away.team.displayName} at ${home.team.displayName}`, competitions: [competition] };
}

const start = (e) => Date.parse(e.date);
/** The games of [events] that may be on at [now]. */
export const onNow = (events, now) => events.filter((e) => e.status.type.state !== "post" && now >= start(e) && now < start(e) + GAME);

function fileOf(source, events, now) {
  events.sort((a, b) => start(a) - start(b));
  const teams = new Map(events.flatMap((e) => e.competitions[0].competitors.map((c) => [c.team.id, c.team])));
  return { source, generatedAt: now, teams: [...teams.values()], events };
}

/**
 * { body, seconds } to answer with; null when neither the site nor a saved copy has anything. [league]: its [name] and
 * [source], [season] (all its games) and [live] (new versions of the games that may be on, by id).
 */
export async function season(league, env, now) {
  const key = `own/${league.name}.json`;
  const { value, metadata } = await env.COPIES.getWithMetadata(key, "arrayBuffer");
  const age = value ? now - metadata.savedAt : Infinity;
  // [last] and [next]: the starts of the games either side of the moment it was saved.
  const near = value && [metadata.last, metadata.next].some((t) => t && now > t && now < t + 2 * GAME);
  let file = null;
  if (age >= (near ? NEAR_AGE : QUIET_AGE)) {
    try {
      const events = await league.season(now);
      if (!events.length) throw new Error("no games listed");
      file = fileOf(league.source, events, now);
      const starts = file.events.map(start);
      const saved = { savedAt: now, last: starts.findLast((t) => t <= now), next: starts.find((t) => t > now) };
      await env.COPIES.put(key, JSON.stringify(file), { metadata: saved });
    } catch (error) {
      console.warn(league.name, error?.message);
    }
  }
  if (!file && !value) return null;
  if (!file && !near) return { body: value, seconds: 300 };
  file ??= JSON.parse(new TextDecoder().decode(value));
  const playing = onNow(file.events, now);
  if (!playing.length) return { body: JSON.stringify(file), seconds: 300 };
  const fresh = await league.live(playing, now).catch((error) => { console.warn(league.name, "live", error?.message); return new Map(); });
  return { body: JSON.stringify({ ...file, events: file.events.map((e) => fresh.get(e.id) ?? e) }), seconds: 60 };
}
