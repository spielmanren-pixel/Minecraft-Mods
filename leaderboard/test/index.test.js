import assert from 'node:assert/strict';
import { DatabaseSync } from 'node:sqlite';
import { beforeEach, test } from 'node:test';
import worker, { forget } from '../src/index.js';

/** Cloudflare's database, as far as the leaderboard uses it, on top of the one that comes with Node. */
class Database {
	constructor() {
		this.db = new DatabaseSync(':memory:');
	}

	prepare(sql) {
		const statement = (values) => ({
			bind: (...v) => statement(v),
			first: async () => this.db.prepare(sql).get(...values) ?? null,
			all: async () => ({ results: this.db.prepare(sql).all(...values) }),
			run: async () => this.db.prepare(sql).run(...values),
			now: () => this.db.prepare(sql).run(...values),
		});
		return statement([]);
	}

	async batch(all) {
		this.db.exec('BEGIN');
		try {
			const done = all.map((s) => s.now());
			this.db.exec('COMMIT');
			return done;
		} catch (e) {
			this.db.exec('ROLLBACK');
			throw e;
		}
	}
}

let env;
const id = (n) => `00000000-0000-4000-8000-${String(n).padStart(12, '0')}`;
const secret = 'a-secret-nobody-knows';

beforeEach(() => {
	forget();
	env = { DB: new Database() };
});

async function get(path) {
	const r = await worker.fetch(new Request(`https://board.example${path}`), env);
	return { status: r.status, body: await r.json() };
}

async function post(path, body) {
	const r = await worker.fetch(new Request(`https://board.example${path}`, { method: 'POST', body: JSON.stringify(body) }), env);
	return { status: r.status, body: await r.json() };
}

const game = (n, players, more = {}) => ({ id: id(1000 + n), host: id(1), secret, goal: 'BEDWARS', players, ...more });
const played = (n, name, more = {}) => ({ id: id(n), name, rounds: 1, xp: 20, ...more });

test('starts empty, without any set-up', async () => {
	assert.deepEqual((await get('/')).body, { name: 'Matchpoint leaderboard', works: true, players: 0 });
	assert.deepEqual((await get('/top')).body.players, []);
	assert.equal((await get('/nothing')).status, 404);
});

test('adds up rounds from different hosts', async () => {
	assert.equal((await post('/round', game(1, [played(1, 'Ana', { wins: 1, kills: 4, streak: 4, xp: 80 }), played(2, 'Ben', { deaths: 4 })]))).body.ok, true);
	assert.equal((await post('/round', { ...game(2, [played(1, 'Ana2', { kills: 1, streak: 1 }), played(3, 'Cleo', { wins: 1, kills: 2, xp: 60 })]), host: id(3), goal: 'SPLEEF' })).body.ok, true);
	const { body } = await get('/top');
	assert.equal(body.total, 3);
	assert.deepEqual(body.players.map((p) => p.name), ['Ana2', 'Cleo', 'Ben']);
	assert.equal(body.players[0].kills, 5);
	assert.equal(body.players[0].streak, 4);
	assert.equal(body.players[0].rounds, 2);
	const beds = (await get('/top?goal=BEDWARS&by=wins')).body;
	assert.deepEqual(beds.players.map((p) => p.name), ['Ana2', 'Ben']);
	const ana = (await get(`/player/${id(1)}`)).body;
	assert.equal(ana.place, 1);
	assert.deepEqual(ana.goals.map((g) => g.goal).sort(), ['BEDWARS', 'SPLEEF']);
	assert.equal((await get(`/player/${id(99)}`)).status, 404);
});

test('counts a round once, however often it is sent', async () => {
	for (let i = 0; i < 3; i++) assert.equal((await post('/round', game(1, [played(1, 'Ana', { kills: 4 })]))).body.ok, true);
	assert.equal((await get('/top')).body.players[0].kills, 4);
});

test('nobody else can send games in a host\'s name', async () => {
	await post('/round', game(1, [played(1, 'Ana')]));
	const other = await post('/round', { ...game(2, [played(2, 'Ben', { wins: 1 })]), secret: 'another-secret-entirely' });
	assert.equal(other.status, 403);
	assert.equal((await get('/top')).body.total, 1);
});

test('cuts off numbers that can not be, and keeps the rest', async () => {
	await post('/round', game(1, [played(1, 'Ana', { kills: 1e9, wins: 50, shot: -4, xp: 'lots', beds: 2 }), { id: 'nobody' }, played(1, 'Ana again'), null, played(2, '<b>Ben</b>')]));
	const { players } = (await get('/top')).body;
	const ana = players.find((p) => p.name === 'Ana');
	assert.equal(players.length, 2);
	assert.equal(ana.kills, 300);
	assert.equal(ana.wins, 1);
	assert.equal(ana.shot, 0);
	assert.equal(ana.xp, 0);
	assert.equal(ana.beds, 2);
	assert.ok(players.some((p) => p.name === '?'));
	for (const bad of [{}, { ...game(3, []) }, { ...game(4, [played(1, 'Ana')]), id: 'x' }, { ...game(5, [played(1, 'Ana')]), secret: 'short' }]) assert.equal((await post('/round', bad)).status, 400);
	const r = await worker.fetch(new Request('https://board.example/round', { method: 'POST', body: 'nonsense' }), env);
	assert.equal(r.status, 400);
});

test('older results come along once', async () => {
	const old = { host: id(1), secret, players: [{ ...played(1, 'Ana'), rounds: 300, wins: 120, kills: 900, xp: 9000, goals: { BEDWARS: { rounds: 100, wins: 50, kills: 300 }, 'bad goal': { rounds: 1 } } }] };
	assert.equal((await post('/bring', old)).body.brought, 1);
	assert.equal((await post('/bring', old)).body.brought, 0);
	const ana = (await get(`/player/${id(1)}`)).body;
	assert.equal(ana.wins, 120);
	assert.deepEqual(ana.goals.map((g) => ({ ...g })), [{ goal: 'BEDWARS', rounds: 100, wins: 50, kills: 300 }]);
});

test('someone can stay off it, and come back', async () => {
	await post('/round', game(1, [played(1, 'Ana', { kills: 3 }), played(2, 'Ben')]));
	await post('/hide', { host: id(1), secret, player: id(1), hidden: true });
	assert.deepEqual((await get('/top')).body.players.map((p) => p.name), ['Ben']);
	assert.equal((await get(`/player/${id(1)}`)).status, 404);
	await post('/hide', { host: id(1), secret, player: id(1), hidden: false });
	assert.equal((await get('/top')).body.players[0].kills, 3);
});

test('someone who stays off it before their first round is never on it', async () => {
	await post('/hide', { host: id(1), secret, player: id(1), hidden: true });
	await post('/round', game(1, [played(1, 'Ana', { kills: 3 }), played(2, 'Ben')]));
	assert.deepEqual((await get('/top')).body.players.map((p) => p.name), ['Ben']);
	await post('/hide', { host: id(1), secret, player: id(3), hidden: false });
	assert.equal((await get('/top')).body.total, 1);
	await post('/hide', { host: id(1), secret, player: id(1), hidden: false });
	assert.deepEqual((await get('/top')).body.players[0].name, 'Ana');
});

test('sorts by everything it offers', async () => {
	for (let i = 1; i <= 6; i++) await post('/round', game(i, [played(1, 'Ana', { wins: i % 2, kills: 1, deaths: 1 }), played(2, 'Ben', { wins: 1 - (i % 2 ? 1 : 0), kills: 3, deaths: 1, beds: 1, shot: 40 })]));
	for (const by of ['xp', 'rounds', 'wins', 'kills', 'deaths', 'assists', 'finals', 'beds', 'nights', 'seconds', 'damage', 'streak', 'shot', 'rate', 'ratio', 'nonsense; DROP TABLE players']) assert.equal((await get(`/top?by=${encodeURIComponent(by)}`)).status, 200, by);
	assert.equal((await get('/top?by=ratio')).body.players[0].name, 'Ben');
	assert.equal((await get('/top?by=shot&limit=1')).body.players.length, 1);
});

test('says so when the database is missing', async () => {
	assert.equal((await worker.fetch(new Request('https://board.example/'), {})).status, 500);
});

const best = (host, bests) => post('/best', { host: id(host), secret: `${secret}-${host}`, bests });
const did = (n, name, what, value) => ({ id: id(n), name, what, value });

test('the lobby has the ten best of everyone, the fastest first', async () => {
	assert.deepEqual((await get('/bests')).body, { bests: {} });
	assert.equal((await best(1, Array.from({ length: 12 }, (_, i) => did(i + 1, `P${i + 1}`, 'parkour', 500 + i)))).status, 200);
	await best(2, [did(50, 'Quick', 'parkour', 450), did(50, 'Quick', 'pit', 7), did(1, 'P1', 'pit', 9), did(1, 'P1', 'practice_platforms', 300)]);
	const { bests } = (await get('/bests')).body;
	assert.deepEqual(Object.keys(bests).sort(), ['parkour', 'pit', 'practice_platforms']);
	assert.equal(bests.parkour.length, 10);
	assert.deepEqual(bests.parkour.slice(0, 2), [{ id: id(50), name: 'Quick', value: 450 }, { id: id(1), name: 'P1', value: 500 }]);
	assert.deepEqual(bests.pit.map((b) => b.value), [9, 7]);
});

test('only something better changes a best, and it can be sent twice', async () => {
	await best(1, [did(1, 'A', 'sky', 900), did(1, 'A', 'dropper', 4)]);
	await best(1, [did(1, 'A', 'sky', 950), did(1, 'A', 'dropper', 3)]);
	await best(1, [did(1, 'A', 'sky', 900), did(1, 'A', 'dropper', 4)]);
	await best(2, [did(1, 'A', 'sky', 800), did(1, 'A', 'dropper', 2)]);
	const { bests } = (await get('/bests')).body;
	assert.deepEqual(bests.sky, [{ id: id(1), name: 'A', value: 800 }]);
	assert.deepEqual(bests.dropper, [{ id: id(1), name: 'A', value: 4 }]);
});

test('goals from everywhere someone plays count together', async () => {
	await best(1, [did(1, 'A', 'goals', 3)]);
	await best(1, [did(1, 'A', 'goals', 5)]);
	await best(2, [did(1, 'A', 'goals', 2), did(2, 'B', 'goals', 6)]);
	assert.deepEqual((await get('/bests')).body.bests.goals, [{ id: id(1), name: 'A', value: 7 }, { id: id(2), name: 'B', value: 6 }]);
});

test('what nobody could have done in the lobby is left out', async () => {
	await best(1, [did(1, 'A', 'parkour', 3), did(1, 'A', 'parkour', 1.5), did(1, 'A', 'pit', 5000), did(1, 'A', 'constructor', 5), did(1, 'A', "x'; DROP TABLE lobby", 500), { what: 'pit' }, null, did('x', 'A', 'pit', 5)]);
	assert.deepEqual((await get('/bests')).body, { bests: {} });
	assert.equal((await post('/best', { host: id(1), secret: 'somebody-else-entirely', bests: [did(1, 'A', 'pit', 5)] })).status, 403);
	assert.equal((await best(1, 'all of them')).status, 400);
});

test('whoever is hidden is not in the lobby either, and nobody in it is on the other board without a round', async () => {
	await best(1, [did(1, 'A', 'pit', 5), did(2, 'B', 'pit', 4)]);
	await post('/hide', { host: id(1), secret: `${secret}-1`, player: id(1), hidden: true });
	assert.deepEqual((await get('/bests')).body.bests.pit, [{ id: id(2), name: 'B', value: 4 }]);
	assert.equal((await get('/')).body.players, 0);
});
