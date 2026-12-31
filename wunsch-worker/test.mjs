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
console.log('Worker: alles ok');
