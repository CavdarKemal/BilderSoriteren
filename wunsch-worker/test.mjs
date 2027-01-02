// node wunsch-worker/test.mjs
import assert from 'node:assert';
import worker from './src/index.js';

const map = new Map();
const env = {
  WUNSCH_KENNWORT: 'geheim',
  WUENSCHE: {
    get: async (k, t) => !map.has(k) ? null : t === 'json' ? JSON.parse(map.get(k)) : map.get(k),
    put: async (k, v) => void map.set(k, v),
  },
};
const post = async (body, pass = 'geheim') => {
  const r = await worker.fetch(new Request('https://x/', { method: 'POST',
    headers: { Authorization: 'Bearer ' + pass }, body: JSON.stringify(body) }), env);
  return [r.status, await r.json()];
};
assert.equal((await post({ id: '1', text: 'Hallo' }, 'falsch'))[0], 401);
assert.equal((await post({ id: '1', text: 'x' }))[0], 400);
assert.equal((await post({ id: '../a', text: 'Hallo' }))[0], 400);
assert.deepEqual(await post({ id: '1', text: 'Hallo', version: '1.8' }), [200, { ok: true, number: null }]);
assert.equal((await post({ id: '1', text: 'Hallo' }))[0], 200);
assert.equal(map.get([...map.keys()].find(k => k.startsWith('tag:'))), '1');  // Wiederholung zählt nicht
let call;
globalThis.fetch = async (url, o) => { call = [url, JSON.parse(o.body)]; return Response.json({ number: 7 }); };
env.GITHUB_TOKEN = 't';
assert.deepEqual(await post({ id: '2', text: 'Zweiter\nWunsch', platform: 'Web' }), [200, { ok: true, number: 7 }]);
assert.equal(call[1].title, 'Wunsch: Zweiter');
for (let i = 3; i < 40; i++) await post({ id: String(i), text: 'Noch einer' });
assert.equal((await post({ id: '99', text: 'Zu viel' }))[0], 429);
const datei = async (q, bytes, pass = 'geheim', name = 'Bild%20%C3%A4.png') => (await worker.fetch(new Request('https://x/anhang?' + q,
  { method: 'POST', headers: { Authorization: 'Bearer ' + pass, 'X-Name': name }, body: bytes }), env)).status;
const meta = new Map();
env.WUENSCHE.put = async (k, v, o) => { map.set(k, v); if (o?.metadata) meta.set(k, o.metadata); };
env.WUENSCHE.list = async ({ prefix }) => ({ list_complete: true, keys: [...meta].filter(([k]) => k.startsWith(prefix)).map(([name, metadata]) => ({ name, metadata })) });
assert.equal(await datei('id=1&n=0', 'abc', 'falsch'), 401);
assert.equal(await datei('id=1&n=3', 'abc'), 400);
assert.equal(await datei('id=1&n=0', ''), 413);
assert.equal(await datei('id=1&n=0', new Uint8Array(10 * 1024 * 1024 + 1)), 413);
assert.equal(await datei('id=1&n=0', 'abc', 'geheim', '..%2Fx.png'), 200);
assert.deepEqual(meta.get('anhang:Android:1:0'), { name: '.._x.png', size: 3 });
meta.set('anhang:voll', { size: 200 * 1024 * 1024 });
assert.equal(await datei('id=1&n=1', 'abc'), 507);
map.clear(); map.set('tag:' + new Date().toISOString().slice(0, 10), '0');
await post({ id: '7', text: 'Mit Anhang', files: 2 });
assert.match(call[1].body, /Anhänge: 2 \(nicht öffentlich, Kennung Android:7\)/);
const call2 = async (path, body, pass = 'geheim') => {
  const r = await worker.fetch(new Request('https://x' + path, { method: 'POST', headers: { Authorization: 'Bearer ' + pass }, body: JSON.stringify(body) }), env);
  return [r.status, await r.json()];
};
env.WUENSCHE.list = async ({ prefix }) => ({ list_complete: true, keys: [...map.keys()].filter(k => k.startsWith(prefix)).map(name => ({ name })) });
globalThis.fetch = async () => Response.json([{ number: 7, closed_at: '2027-01-01T00:00:00Z' }]);
assert.equal((await call2('/liste', {}, 'falsch'))[0], 401);
let all = (await call2('/liste', {}))[1].wishes;
assert.deepEqual([all.length, all[0].id, all[0].platform, all[0].files, all[0].done], [1, '7', 'Android', 2, true]);
assert.equal((await call2('/stand', { id: '7', platform: 'Android', done: false, stand: 20 }))[0], 200);
await call2('/stand', { id: '7', platform: 'Android', done: true, stand: 10 });  // älter: bleibt ohne Wirkung
assert.equal((await call2('/liste', {}))[1].wishes[0].done, false);
assert.equal((await call2('/stand', { id: '../x', stand: 1 }))[0], 400);
console.log('Worker: alles ok');
