/**
 * The worldwide leaderboard of Matchpoint. Every game that ends is sent here by whoever hosted it, and added to
 * everyone's totals. It makes its own tables the first time it's used, so there is nothing to set up.
 */

/** What is added up for every player, and the most one round can add. Anything higher is cut off, not refused. */
const SUMS = { xp: 2000, rounds: 1, wins: 1, kills: 300, deaths: 300, assists: 300, finals: 100, beds: 20, nights: 1, seconds: 14400, damage: 20000 };
/** What only ever goes up to someone's best. */
const BESTS = { streak: 300, shot: 500 };
const COLUMNS = [...Object.keys(SUMS), ...Object.keys(BESTS)];
/** What people do in the lobby. More is better in these, and everything else is a time in ticks. */
const LOBBY = { goals: 1000000, pit: 1000, dropper: 1000 };
/** Games in the lobby that are about time, and the fastest anyone could ever be. */
const TIMED = /^(parkour|sky|practice_[a-z_]{1,24})$/;
const FASTEST = 20, SLOWEST = 1728000;
/** What the board can be sorted by. */
const SORTS = [...COLUMNS, 'rate', 'ratio'];
/** Rounds one host can send in a day. The mod keeps what's over for the next day. */
const PER_DAY = 600;
const DAY = 86400000;

const TABLES = [
	`CREATE TABLE IF NOT EXISTS players (id TEXT PRIMARY KEY, name TEXT NOT NULL, first INTEGER NOT NULL, seen INTEGER NOT NULL, hidden INTEGER NOT NULL DEFAULT 0, ${COLUMNS.map((c) => `${c} INTEGER NOT NULL DEFAULT 0`).join(', ')})`,
	'CREATE TABLE IF NOT EXISTS goals (id TEXT NOT NULL, goal TEXT NOT NULL, rounds INTEGER NOT NULL DEFAULT 0, wins INTEGER NOT NULL DEFAULT 0, kills INTEGER NOT NULL DEFAULT 0, PRIMARY KEY (id, goal))',
	'CREATE TABLE IF NOT EXISTS rounds (id TEXT PRIMARY KEY, at INTEGER NOT NULL)',
	'CREATE TABLE IF NOT EXISTS hosts (id TEXT PRIMARY KEY, secret TEXT NOT NULL, day INTEGER NOT NULL DEFAULT 0, sent INTEGER NOT NULL DEFAULT 0)',
	'CREATE TABLE IF NOT EXISTS brought (host TEXT NOT NULL, id TEXT NOT NULL, PRIMARY KEY (host, id))',
	'CREATE TABLE IF NOT EXISTS lobby (what TEXT NOT NULL, id TEXT NOT NULL, host TEXT NOT NULL, value INTEGER NOT NULL, at INTEGER NOT NULL, PRIMARY KEY (what, id, host))',
];

let ready = null;

function tables(db) {
	ready ??= db.batch(TABLES.map((t) => db.prepare(t))).catch((e) => {
		ready = null;
		throw e;
	});
	return ready;
}

/** For the tests, which start with an empty database every time. */
export function forget() {
	ready = null;
}

class Refused extends Error {
	constructor(status, message) {
		super(message);
		this.status = status;
	}
}

const HEADERS = { 'content-type': 'application/json; charset=utf-8', 'access-control-allow-origin': '*' };

function answer(body, status = 200, more = {}) {
	return new Response(JSON.stringify(body), { status, headers: { ...HEADERS, ...more } });
}

const isId = (id) => typeof id === 'string' && /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/.test(id);
const number = (n, most) => (Number.isFinite(n) ? Math.min(Math.max(0, Math.round(n)), most) : 0);
const nameOf = (name) => (typeof name === 'string' && /^[\w .\-]{1,32}$/.test(name) ? name : '?');
const goalOf = (goal) => (typeof goal === 'string' && /^[A-Z_]{1,32}$/.test(goal) ? goal : null);

async function read(request) {
	const text = await request.text();
	if (text.length > 200000) throw new Refused(413, 'Too long');
	try {
		const body = JSON.parse(text);
		if (body && typeof body === 'object') return body;
	} catch {
		// Falls through.
	}
	throw new Refused(400, 'Not something this can read');
}

/** The first game a host sends sets their secret. After that, nobody else can send games in their name. */
async function host(db, body) {
	if (!isId(body.host) || typeof body.secret !== 'string' || body.secret.length < 16 || body.secret.length > 100) throw new Refused(400, 'Who is this?');
	const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(body.secret));
	const secret = [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, '0')).join('');
	await db.prepare('INSERT INTO hosts (id, secret) VALUES (?, ?) ON CONFLICT (id) DO NOTHING').bind(body.host, secret).run();
	const known = await db.prepare('SELECT secret, day, sent FROM hosts WHERE id = ?').bind(body.host).first();
	if (known.secret !== secret) throw new Refused(403, 'Someone else already sends games in that name');
	const today = Math.floor(Date.now() / DAY);
	return { id: body.host, today, sent: known.day === today ? known.sent : 0 };
}

/** Adds one player's numbers to their totals. */
function add(db, p, now, most) {
	const values = COLUMNS.map((c) => number(p[c], (SUMS[c] ?? BESTS[c]) * (c in SUMS ? most : 1)));
	return db.prepare(`INSERT INTO players (id, name, first, seen, ${COLUMNS.join(', ')}) VALUES (?, ?, ?, ?, ${COLUMNS.map(() => '?').join(', ')})
		ON CONFLICT (id) DO UPDATE SET name = excluded.name, seen = excluded.seen, ${Object.keys(SUMS).map((c) => `${c} = ${c} + excluded.${c}`).join(', ')}, ${Object.keys(BESTS).map((c) => `${c} = MAX(${c}, excluded.${c})`).join(', ')}`)
		.bind(p.id, nameOf(p.name), now, now, ...values);
}

function addGoal(db, id, goal, rounds, wins, kills) {
	return db.prepare('INSERT INTO goals (id, goal, rounds, wins, kills) VALUES (?, ?, ?, ?, ?) ON CONFLICT (id, goal) DO UPDATE SET rounds = rounds + excluded.rounds, wins = wins + excluded.wins, kills = kills + excluded.kills')
		.bind(id, goal, rounds, wins, kills);
}

function players(body, most) {
	if (!Array.isArray(body.players)) throw new Refused(400, 'Nobody played');
	const seen = new Set();
	return body.players.slice(0, most).filter((p) => p && isId(p.id) && !seen.has(p.id) && seen.add(p.id));
}

/** One finished round, or one crown at the end of a game night. */
async function round(db, body) {
	if (!isId(body.id)) throw new Refused(400, 'Which round?');
	const from = await host(db, body);
	const played = players(body, 60);
	if (played.length === 0) throw new Refused(400, 'Nobody played');
	if (from.sent >= PER_DAY) throw new Refused(429, 'That is enough for today');
	const now = Date.now();
	const goal = goalOf(body.goal);
	const all = [
		db.prepare('INSERT INTO rounds (id, at) VALUES (?, ?)').bind(body.id, now),
		db.prepare('UPDATE hosts SET day = ?, sent = ? WHERE id = ?').bind(from.today, from.sent + 1, from.id),
	];
	for (const p of played) {
		all.push(add(db, p, now, 1));
		if (goal && p.rounds) all.push(addGoal(db, p.id, goal, 1, number(p.wins, 1), number(p.kills, SUMS.kills)));
	}
	if (from.sent === 0) all.push(db.prepare('DELETE FROM rounds WHERE at < ?').bind(now - 60 * DAY));
	try {
		await db.batch(all);
	} catch (e) {
		// Sent twice, because the answer to the first one got lost. It's in, so all is well.
		if (/UNIQUE|constraint/i.test(String(e?.message ?? e))) return answer({ ok: true, known: true });
		throw e;
	}
	return answer({ ok: true });
}

/** What a host's players did before there was a board. Counts once for each of them. */
async function bring(db, body) {
	const from = await host(db, body);
	let brought = 0;
	for (const p of players(body, 200)) {
		const goals = Object.entries(p.goals ?? {}).filter(([goal, g]) => goalOf(goal) && g).slice(0, 60);
		try {
			await db.batch([
				db.prepare('INSERT INTO brought (host, id) VALUES (?, ?)').bind(from.id, p.id),
				add(db, p, Date.now(), 5000),
				...goals.map(([goal, g]) => addGoal(db, p.id, goal, number(g.rounds, 5000), number(g.wins, 5000), number(g.kills, 100000))),
			]);
			brought++;
		} catch (e) {
			if (!/UNIQUE|constraint/i.test(String(e?.message ?? e))) throw e;
		}
	}
	return answer({ ok: true, brought });
}

/** What counts as a best there, or null when nobody could have done that. */
function bestOf(what, value) {
	if (typeof what !== 'string' || !Number.isInteger(value)) return null;
	if (Object.hasOwn(LOBBY, what)) return value > 0 && value <= LOBBY[what] ? value : null;
	return TIMED.test(what) && value >= FASTEST && value <= SLOWEST ? value : null;
}

/** The best some players ever did in a host's lobby. It can be sent as often as anyone likes: only something better changes it. */
async function best(db, body) {
	const from = await host(db, body);
	if (!Array.isArray(body.bests)) throw new Refused(400, 'The best at what?');
	const now = Date.now();
	const good = body.bests.slice(0, 400).filter((b) => b && isId(b.id) && bestOf(b.what, b.value) !== null);
	if (good.length === 0) return answer({ ok: true });
	const more = good.filter((b) => Object.hasOwn(LOBBY, b.what)), less = good.filter((b) => !Object.hasOwn(LOBBY, b.what));
	// Everything in a few statements, however many there are.
	const scores = (list, better) => db.prepare(`INSERT INTO lobby (what, id, host, value, at) SELECT value ->> 'what', value ->> 'id', ?, value ->> 'value', ? FROM json_each(?) WHERE true ON CONFLICT (what, id, host) DO UPDATE SET value = excluded.value, at = excluded.at WHERE excluded.value ${better} lobby.value`)
		.bind(from.id, now, JSON.stringify(list.map(({ what, id, value }) => ({ what, id, value }))));
	const names = Object.entries(Object.fromEntries(good.map((b) => [b.id, nameOf(b.name)]))).map(([id, name]) => ({ id, name }));
	await db.batch([
		scores(more, '>'),
		scores(less, '<'),
		db.prepare("INSERT INTO players (id, name, first, seen) SELECT value ->> 'id', value ->> 'name', ?, ? FROM json_each(?) WHERE true ON CONFLICT (id) DO UPDATE SET name = CASE WHEN excluded.name = '?' THEN players.name ELSE excluded.name END").bind(now, now, JSON.stringify(names)),
	]);
	return answer({ ok: true });
}

/** The ten best at everything in the lobby. Goals are counted together from wherever someone plays, and of everything else only the best counts. */
async function bests(db) {
	const more = Object.keys(LOBBY).map((w) => `'${w}'`).join(', ');
	const { results } = await db.prepare(`WITH mine AS (SELECT what, id, CASE WHEN what = 'goals' THEN SUM(value) WHEN what IN (${more}) THEN MAX(value) ELSE MIN(value) END AS value, MIN(at) AS at FROM lobby GROUP BY what, id),
		placed AS (SELECT m.what, m.id, p.name, m.value, ROW_NUMBER() OVER (PARTITION BY m.what ORDER BY CASE WHEN m.what IN (${more}) THEN -m.value ELSE m.value END, m.at, m.id) AS place FROM mine m JOIN players p ON p.id = m.id WHERE p.hidden = 0)
		SELECT what, id, name, value FROM placed WHERE place <= 10 ORDER BY what, place`).all();
	const all = {};
	for (const { what, ...one } of results) (all[what] ??= []).push(one);
	return answer({ bests: all }, 200, { 'cache-control': 'public, max-age=30' });
}

/** Someone who doesn't want to be on it, or does again. Their numbers stay, in case they change their mind. */
async function hide(db, body) {
	await host(db, body);
	if (!isId(body.player)) throw new Refused(400, 'Who?');
	// Also when they aren't on it yet, so they never will be.
	const now = Date.now();
	await db.prepare("INSERT INTO players (id, name, first, seen, hidden) VALUES (?, '?', ?, ?, ?) ON CONFLICT (id) DO UPDATE SET hidden = excluded.hidden").bind(body.player, now, now, body.hidden ? 1 : 0).run();
	return answer({ ok: true });
}

function sorting(by) {
	if (by === 'rate') return 'CASE WHEN rounds >= 5 THEN wins * 1.0 / rounds ELSE -1 END';
	if (by === 'ratio') return 'CASE WHEN rounds >= 5 THEN kills * 1.0 / MAX(deaths, 1) ELSE -1 END';
	return by;
}

async function top(db, url) {
	const by = SORTS.includes(url.searchParams.get('by')) ? url.searchParams.get('by') : 'xp';
	const goal = goalOf(url.searchParams.get('goal'));
	const limit = number(Number(url.searchParams.get('limit') ?? 100), 100) || 100;
	const { total } = await db.prepare('SELECT COUNT(*) AS total FROM players WHERE hidden = 0 AND rounds > 0').first();
	let rows;
	if (goal) {
		const sort = ['wins', 'kills', 'rounds'].includes(by) ? `g.${by}` : 'g.wins';
		rows = await db.prepare(`SELECT p.id, p.name, p.xp, g.rounds, g.wins, g.kills FROM goals g JOIN players p ON p.id = g.id WHERE g.goal = ? AND p.hidden = 0 ORDER BY ${sort} DESC, g.kills DESC, p.name LIMIT ?`).bind(goal, limit).all();
	} else {
		rows = await db.prepare(`SELECT id, name, seen, ${COLUMNS.join(', ')} FROM players WHERE hidden = 0 AND rounds > 0 ORDER BY ${sorting(by)} DESC, wins DESC, kills DESC, name LIMIT ?`).bind(limit).all();
	}
	return answer({ by, goal, total, players: rows.results }, 200, { 'cache-control': 'public, max-age=30' });
}

async function player(db, id, url) {
	if (!isId(id)) throw new Refused(400, 'Who?');
	const p = await db.prepare(`SELECT id, name, first, seen, ${COLUMNS.join(', ')} FROM players WHERE id = ? AND hidden = 0`).bind(id).first();
	if (!p) throw new Refused(404, 'Not on the board yet');
	const by = COLUMNS.includes(url.searchParams.get('by')) ? url.searchParams.get('by') : 'xp';
	const ahead = await db.prepare(`SELECT COUNT(*) AS n FROM players WHERE hidden = 0 AND ${by} > ?`).bind(p[by]).first();
	const goals = await db.prepare('SELECT goal, rounds, wins, kills FROM goals WHERE id = ? ORDER BY rounds DESC').bind(id).all();
	return answer({ ...p, place: ahead.n + 1, goals: goals.results });
}

export default {
	async fetch(request, env) {
		try {
			if (!env.DB) throw new Refused(500, 'There is no database connected to this worker yet. Its name has to be DB.');
			const url = new URL(request.url);
			await tables(env.DB);
			const path = url.pathname.replace(/\/+$/, '') || '/';
			if (request.method === 'GET') {
				if (path === '/') {
					const { total } = await env.DB.prepare('SELECT COUNT(*) AS total FROM players WHERE hidden = 0 AND rounds > 0').first();
					return answer({ name: 'Matchpoint leaderboard', works: true, players: total });
				}
				if (path === '/top') return await top(env.DB, url);
				if (path === '/bests') return await bests(env.DB);
				if (path.startsWith('/player/')) return await player(env.DB, path.slice(8), url);
			}
			if (request.method === 'POST') {
				const body = await read(request);
				if (path === '/round') return await round(env.DB, body);
				if (path === '/bring') return await bring(env.DB, body);
				if (path === '/best') return await best(env.DB, body);
				if (path === '/hide') return await hide(env.DB, body);
			}
			throw new Refused(404, 'Nothing here');
		} catch (e) {
			if (e instanceof Refused) return answer({ ok: false, error: e.message }, e.status);
			console.error(e);
			return answer({ ok: false, error: 'Something went wrong' }, 500);
		}
	},
};
