import assert from "node:assert/strict";
import { beforeEach, test } from "node:test";
import worker from "../src/index.js";
import { refreshCopies, round, worthKeeping } from "../src/copies.js";
import { easternDay } from "../src/espn.js";
import { mergeWrestling } from "../src/wrestling.js";

const bytes = (text) => new TextEncoder().encode(text).buffer;
function store() {
  const all = new Map();
  return {
    all,
    async getWithMetadata(name, type) {
      const v = all.get(name);
      return v ? { value: type === "stream" ? new Blob([v.value]).stream() : v.value, metadata: v.metadata } : { value: null, metadata: null };
    },
    async get(name) { return all.has(name) ? JSON.parse(new TextDecoder().decode(all.get(name).value)) : null; },
    async put(name, value, { metadata }) { all.set(name, { value, metadata }); },
  };
}
let env, asked, web;
beforeEach(() => {
  env = { COPIES: store(), TSDB_ON: "false" };
  asked = [];
  web = () => new Response("", { status: 500 });
  globalThis.fetch = async (url, init) => { asked.push(String(url)); return web(String(url), init); };
});
const get = (path) => worker.fetch(new Request("https://x.test/" + path), env, { waitUntil() {} });
const soon = new Date(Date.now() + 3 * 86_400_000).toISOString();
const show = (league, id) => ({ id, league, name: league + id, start: soon });

test("a file comes from its own address, and from the saved copy when that fails", async () => {
  web = () => new Response('{"leagues":[],"note":"fresh enough"}');
  assert.equal((await (await get("v1/sportsdb/118.json")).json()).note, "fresh enough");
  await env.COPIES.put("nuvioone/sportsdb/118.json", bytes('{"note":"saved"}'), { metadata: { savedAt: 1 } });
  web = () => { throw new Error("blocked"); };
  const saved = await get("v1/sportsdb/118.json");
  assert.equal((await saved.json()).note, "saved");
  assert.equal(saved.headers.get("x-saved-at"), "1970-01-01T00:00:00.001Z");
  assert.equal((await get("v1/sportsdb/119.json")).status, 503);
  web = () => new Response("", { status: 404 });
  assert.equal((await get("v1/sportsdb/119.json")).status, 404);
});

test("ESPN's three days are passed on as they came", async () => {
  web = () => new Response('{"events":[{"name":"A \\"quoted\\" game"}]}');
  const file = await (await get("v1/espn/football_nfl.json")).json();
  const today = easternDay(Date.now());
  assert.equal(Object.keys(file.days).length, 3);
  assert.equal(JSON.parse(file.days[today].raw).events[0].name, 'A "quoted" game');
  assert.ok(asked.every((u) => u.startsWith("https://site.api.espn.com/apis/site/v2/sports/football/nfl/scoreboard?dates=")));
  assert.equal(easternDay(Date.UTC(2026, 11, 25, 3)), "20261224");
});

test("only our own paths are answered, and nothing else is fetched", async () => {
  for (const path of ["", "v1/espn/toString.json", "v1/espn/nope.json", "v1/players/1.json", "v1/sportsdb/../x.json", "v1/tsdb/searchteams.php?t=A", "v1/sportsdb/tv.json"]) {
    assert.equal((await get(path)).status, 404, path);
  }
  assert.equal(asked.length, 0);
  assert.equal((await worker.fetch(new Request("https://x.test/health", { method: "POST" }), env, {})).status, 405);
});

test("each promotion's shows come from the source that has most of them", () => {
  const one = { leagues: [{ key: "wwe", badge: "one" }, { key: "aew", badge: "one" }], events: [show("wwe", 1), show("wwe", 2), show("tna", 1)] };
  const npi = { leagues: [{ key: "wwe", badge: "npi" }, { key: "aew", badge: "npi" }], events: [show("wwe", 9), show("aew", 1), show("boxing", 1)] };
  const merged = mergeWrestling([one, npi, null], Date.now());
  assert.deepEqual(merged.events.map((e) => e.name).sort(), ["aew1", "boxing1", "tna1", "wwe1", "wwe2"]);
  assert.deepEqual(merged.leagues.map((l) => l.badge), ["one", "npi"]);
  assert.equal(mergeWrestling([null, { events: [{ ...show("wwe", 1), start: "2020-01-01T00:00:00Z" }] }], Date.now()), null);
});

test("a round saves what changed, never an empty or broken file", async () => {
  const good = JSON.stringify({ leagues: Array.from({ length: 98 }, (_, i) => ({ id: String(i + 1) })) });
  web = (url, init) => init.headers["if-none-match"] === "same" ? new Response(null, { status: 304 }) : new Response(good, { headers: { etag: "same" } });
  await refreshCopies(env, 0);
  assert.equal(env.COPIES.all.size, 4);
  await refreshCopies(env, 3_600_000);
  assert.equal(env.COPIES.all.size, 4 + 5);
  const before = env.COPIES.all.get("nuvioone/colors.json");
  web = () => new Response('{"leagues":[],"events":[]}');
  await refreshCopies(env, 7_200_000);
  assert.equal(env.COPIES.all.get("nuvioone/colors.json"), before);
  assert.equal(worthKeeping(bytes("<html>an error page</html>")), false);
  const seen = new Set(Array.from({ length: 24 }, (_, h) => h).flatMap((h) => round(JSON.parse(good), h * 3_600_000)));
  assert.equal(seen.size, 4 + 98);
});

test("TheSportsDB works once it's switched on, for the app's own calls only", async () => {
  env = { ...env, TSDB_ON: "true", TSDB_KEY: "k" };
  web = (url) => new Response(url.includes("eventstv") ? '{"tvevents":[{"idEvent":"1","strEvent":"A vs B","strTimeStamp":"2026-12-26T15:00:00","strCountry":"Spain","strChannel":"DAZN"}]}' : '{"teams":[]}');
  assert.equal((await get("v1/tsdb/searchteams.php?t=Arsenal&x=1")).status, 200);
  assert.equal(asked[0], "https://www.thesportsdb.com/api/v1/json/k/searchteams.php?t=Arsenal");
  assert.equal((await get("v1/tsdb/eventsday.php")).status, 404);
  assert.deepEqual((await (await get("v1/sportsdb/tv.json")).json()).events, [{ n: "A vs B", t: "2026-12-26T15:00:00Z", c: { Spain: ["DAZN"] } }]);
});

const club = (id, score) => ({ uuid: id, code: id, names: { code: id, short: id, long: id + " Hockey" }, score, icon: `https://logos.test/${id}.svg` });
const hockey = (uuid, start, state, home, away, more = {}) => ({ uuid, rawStartDateTime: new Date(start).toISOString(), state, overtime: false, shootout: false, homeTeamInfo: home, awayTeamInfo: away, venueInfo: { name: "Arena" }, ...more });
const shlSite = (games) => (url) => new Response(JSON.stringify(
  url.includes("filter") ? { defaultSsgtFilter: { season: "s1" } } : { gameInfo: url.includes("qQ9-af37Ti40B") ? games : [{ uuid: "later", state: "pre-game", rawStartDateTime: soon, homeTeamInfo: {}, awayTeamInfo: {} }] }));

test("Swedish hockey comes in ESPN's shape, without games whose teams aren't known", async () => {
  const now = Date.now();
  web = shlSite([
    hockey("g2", now + 86_400_000, "pre-game", club("C"), club("D")),
    hockey("g1", now - 86_400_000, "post-game", club("A", 2), club("B", 3), { overtime: true, shootout: true }),
  ]);
  const file = await (await get("v1/shl.json")).json();
  assert.deepEqual(file.events.map((e) => e.id), ["shl-g1", "shl-g2"]);
  const [done, next] = file.events.map((e) => e.competitions[0]);
  assert.equal(done.status.type.shortDetail, "Final/SO");
  assert.deepEqual(done.competitors.map((c) => [c.homeAway, c.team.displayName, c.score, c.winner]), [["home", "A Hockey", "2", false], ["away", "B Hockey", "3", true]]);
  assert.deepEqual([next.status.type.state, next.competitors[0].score], ["pre", ""]);
  assert.equal(file.teams.length, 4);
  assert.ok(asked.every((u) => u.startsWith("https://www.shl.se/api/sports-v2/")));
});

test("the hockey site is asked again after 2 minutes with a game on and 30 without, and its last answer outlives it", async () => {
  const { shl } = await import("../src/shl.js");
  const at = Date.UTC(2027, 0, 2, 12);
  web = shlSite([hockey("g1", at + 3_600_000, "pre-game", club("A"), club("B"))]);
  const asks = async (now) => { asked = []; const file = await shl(env, now); return [asked.length > 0, !!file]; };
  assert.deepEqual(await asks(at), [true, true]);
  assert.deepEqual(await asks(at + 20 * 60_000), [false, true]);
  assert.deepEqual(await asks(at + 31 * 60_000), [true, true]);
  web = shlSite([hockey("g1", at + 3_600_000, "ongoing", club("A", 1), club("B", 0))]);
  assert.deepEqual(await asks(at + 61 * 60_000), [true, true]); // the face-off ends the quiet copy
  assert.deepEqual(await asks(at + 62 * 60_000), [false, true]);
  assert.deepEqual(await asks(at + 64 * 60_000), [true, true]);
  web = () => { throw new Error("blocked"); };
  assert.deepEqual(await asks(at + 90 * 60_000), [true, true]);
  env.COPIES.all.clear();
  assert.deepEqual(await asks(at + 90 * 60_000), [true, false]);
});

const euro = (n, start, played, home, away, more = {}) => ({ identifier: "E2026_" + n, utcDate: new Date(start).toISOString(), played, venue: { name: "Hall" },
  local: { club: { code: "HOM", name: "Home Club", abbreviatedName: "Home", tvCode: "HCL" }, score: home, partials: { extraPeriods: {} } },
  road: { club: { code: "AWA", name: "Away Club", abbreviatedName: "Away", tvCode: "ACL" }, score: away }, ...more });

test("the EuroLeague's season is saved seldom, and live scores come without a save", async () => {
  const at = Date.UTC(2027, 0, 6, 19);
  const { season } = await import("../src/season.js");
  const { euroleague } = await import("../src/euroleague.js");
  const head = { Live: true, ScoreA: "41", ScoreB: "38", Quarter: "3", RemainingPartialTime: "04:12", GameTime: "25:48" };
  web = (url) => new Response(JSON.stringify(url.includes("Header") ? head : { data: [
    euro(1, at - 86_400_000, true, 80, 77, { local: { ...euro(1, at, true, 80).local, partials: { extraPeriods: { 1: 9 } } } }), euro(2, at + 3_600_000, false, 0, 0),
    euro(3, at + 86_400_000 * 90, false, 0, 0, { road: { club: { code: "TBD", name: "TBD", isVirtual: true } } })] }));
  let saves = 0;
  const put = env.COPIES.put;
  env.COPIES.put = (name, body, more) => { saves++; return put.call(env.COPIES, name, bytes(body), more); };
  const read = async (now) => { asked = []; const f = await season(euroleague, env, now); return JSON.parse(typeof f.body === "string" ? f.body : new TextDecoder().decode(f.body)).events.map((e) => [e.id, e.status.type.state, e.status.type.shortDetail, ...e.competitions[0].competitors.map((c) => c.score)]); };
  assert.deepEqual(await read(at), [["E2026_1", "post", "Final/OT", "80", "77"], ["E2026_2", "pre", "", "", ""]]);
  assert.ok(asked[0].endsWith("/E/seasons/E2026/games"));
  await read(at + 20 * 60_000);
  assert.deepEqual([asked.length, saves], [0, 1]);
  assert.deepEqual((await read(at + 100 * 60_000))[1], ["E2026_2", "in", "Q3 04:12", "41", "38"]);
  assert.equal(saves, 2);
  await read(at + 105 * 60_000);
  assert.deepEqual([asked.map((u) => u.includes("Header")), saves], [[true], 2]);
  Object.assign(head, { Live: false, ScoreA: "90", ScoreB: "88", GameTime: "45:00" });
  assert.deepEqual((await read(at + 110 * 60_000))[1], ["E2026_2", "post", "Final/OT", "90", "88"]);
  web = () => { throw new Error("blocked"); };
  assert.equal((await read(at + 170 * 60_000)).length, 2);
});

test("the Polish league's games are read out of its pages, also one cut in two", async () => {
  const { games } = await import("../src/plk.js");
  const at = Date.UTC(2027, 0, 1, 17);
  const one = (id, date, more) => JSON.stringify({ id, seasonId: "29", league: { id: 2 }, gameNo: "1", homeTeamName: "x", isFinished: false, date, ...more, playerIDs: [1],
    homeTeam: { id: 110, name: "WKS Śląsk \"Wrocław", logoUrl: "https://l.test/110.png" }, guestTeam: { id: 11, name: "Legia Warszawa" }, tvBroadcasts: [{ id: "1" }] });
  const data = JSON.stringify(`5:[${one("1", "2026-12-30T17:00:00.000Z", { isFinished: true, resultHome: 75, resultGuest: 72, overtime: ["9:6"] })},${one("2", "2027-01-01T16:30:00.000Z")},${one("3", "2027-01-02T16:30:00.000Z")}]`).slice(1, -1);
  const cut = data.indexOf("Legia") + 2;
  const html = `<script>self.__next_f.push([1,"${data.slice(0, cut)}"])</script><script>self.__next_f.push([1,"${data.slice(cut)}"])</script>`;
  const found = games(html + html, at);
  assert.deepEqual(found.map((e) => [e.id, e.status.type.state, e.status.type.shortDetail, e.competitions[0].competitors[0].score]), [["plk-1", "post", "Final/OT", "75"], ["plk-2", "in", "Live", ""], ["plk-3", "pre", "", ""]]);
  assert.deepEqual(found[0].competitions[0].competitors.map((c) => [c.team.displayName, c.winner]), [["WKS Śląsk \"Wrocław", true], ["Legia Warszawa", false]]);
});
