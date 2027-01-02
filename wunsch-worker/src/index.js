// Nimmt Wünsche aus dem Bilder-Sortierer an (App und Web). Jeder Wunsch wird zuerst in KV gespeichert;
// gibt es das Secret GITHUB_TOKEN, entsteht daraus zusätzlich ein GitHub-Issue.
// POST JSON { id, text, version, platform, files }, Kopfzeile "Authorization: Bearer <Kennwort>".
// Anhänge danach einzeln: POST /anhang?platform=&id=&n= mit den Bytes, Dateiname in X-Name (URL-kodiert). Sie bleiben im KV
// (nicht öffentlich). Abgleich zwischen App und Web: POST /liste liefert alle Wünsche, POST /stand merkt „erledigt“; im öffentlichen Issue steht nur ihre Anzahl. Lesen: npx wrangler kv key list --binding WUENSCHE --remote --prefix anhang:
const REPO = 'CavdarKemal/BilderSoriteren';
const PRO_TAG = 30;          // so viele neue Wünsche nimmt der Worker pro Tag an
const DATEIEN = 3;                       // je Wunsch
const JE_DATEI = 10 * 1024 * 1024;
const ZUSAMMEN = 200 * 1024 * 1024;      // alle Anhänge; bleibt im kostenlosen KV (1 GB)
const HEADERS = {
  'Content-Type': 'application/json',
  'Access-Control-Allow-Origin': '*',  // die Web-Version läuft auch als lokale Datei; geschützt durch das Kennwort
  'Access-Control-Allow-Methods': 'POST, OPTIONS',
  'Access-Control-Allow-Headers': 'Content-Type, Authorization, X-Name',
};
const json = (obj, status = 200) => new Response(JSON.stringify(obj), { status, headers: HEADERS });

async function same(a, b) {
  const hash = async s => new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(s)));
  const [x, y] = [await hash(a), await hash(b)];
  return x.reduce((diff, v, i) => diff | (v ^ y[i]), 0) === 0;
}

// beim Einfügen ins Terminal geraten leicht unsichtbare Zeichen mit ins Secret
const tokenOf = env => (env.GITHUB_TOKEN || '').replace(/[^A-Za-z0-9_]/g, '');

// Nummern der geschlossenen Issues; sie gelten als erledigt, solange niemand den Stand selbst gesetzt hat.
// ponytail: nur die letzten 100, reicht lange
async function geschlossen(env) {
  const token = tokenOf(env);
  if (!token) return new Map();
  try {
    const res = await fetch(`https://api.github.com/repos/${REPO}/issues?state=closed&per_page=100`, {
      headers: { Authorization: 'Bearer ' + token, Accept: 'application/vnd.github+json', 'User-Agent': 'bildersortierer-wunsch' },
    });
    return res.ok ? new Map((await res.json()).map(i => [i.number, Date.parse(i.closed_at) || 0])) : new Map();
  } catch { return new Map(); }
}

async function liste(env) {
  const names = [];
  let cursor;
  do {
    const page = await env.WUENSCHE.list({ prefix: 'wunsch:', cursor });
    names.push(...page.keys.map(k => k.name));
    cursor = page.list_complete ? undefined : page.cursor;
  } while (cursor);
  const closed = await geschlossen(env);
  const wishes = [];
  for (const name of names) {
    const [, platform, id] = name.split(':');
    const w = await env.WUENSCHE.get(name, 'json');
    if (!w) continue;
    const own = await env.WUENSCHE.get(`stand:${platform}:${id}`, 'json');
    const at = closed.get(w.number);
    wishes.push({ platform, id, text: w.text, version: w.version, number: w.number || 0, files: w.files || 0,
      received: Date.parse(w.received) || 0,
      ...(own || { done: at !== undefined, doneAt: at || 0, doneVersion: '', stand: 0 }) });
  }
  return json({ ok: true, wishes });
}

async function stand(request, env) {
  let d;
  try { d = await request.json(); } catch { return json({ ok: false, error: 'Ungültige Anfrage.' }, 400); }
  const platform = d?.platform === 'Web' ? 'Web' : 'Android', id = String(d?.id ?? ''), at = Number(d?.stand);
  if (!/^\d{1,20}$/.test(id) || !(at > 0)) return json({ ok: false, error: 'Ungültige Anfrage.' }, 400);
  const key = `stand:${platform}:${id}`;
  const old = await env.WUENSCHE.get(key, 'json');
  if (!old || old.stand < at) {
    await env.WUENSCHE.put(key, JSON.stringify({ done: !!d.done, doneAt: Number(d.doneAt) || 0,
      doneVersion: String(d.doneVersion ?? '').slice(0, 20), stand: at }));
  }
  return json({ ok: true });
}

async function anhang(request, env, q) {
  const platform = q.get('platform') === 'Web' ? 'Web' : 'Android', id = q.get('id') || '', n = Number(q.get('n'));
  if (!/^\d{1,20}$/.test(id) || !Number.isInteger(n) || n < 0 || n >= DATEIEN) return json({ ok: false, error: 'Ungültige Anfrage.' }, 400);
  if (Number(request.headers.get('Content-Length')) > JE_DATEI) return json({ ok: false, error: 'Datei zu groß.' }, 413);
  const bytes = await request.arrayBuffer();
  if (!bytes.byteLength || bytes.byteLength > JE_DATEI) return json({ ok: false, error: 'Datei leer oder zu groß.' }, 413);
  const key = `anhang:${platform}:${id}:${n}`;
  let summe = 0, cursor;
  do {
    const seite = await env.WUENSCHE.list({ prefix: 'anhang:', cursor });
    for (const k of seite.keys) if (k.name !== key) summe += k.metadata?.size || 0;
    cursor = seite.list_complete ? undefined : seite.cursor;
  } while (cursor);
  if (summe + bytes.byteLength > ZUSAMMEN) return json({ ok: false, error: 'Ablage voll.' }, 507);
  let name = 'datei';
  try { name = decodeURIComponent(request.headers.get('X-Name') || name); } catch { }
  name = name.replace(/[\\/\x00-\x1f]/g, '_').slice(0, 100);
  await env.WUENSCHE.put(key, bytes, { metadata: { name, size: bytes.byteLength } });
  return json({ ok: true });
}

export default {
  async fetch(request, env) {
    if (request.method === 'OPTIONS') return new Response(null, { status: 204, headers: HEADERS });
    if (request.method !== 'POST') return json({ ok: false, error: 'Nur POST.' }, 405);
    if (!env.WUNSCH_KENNWORT) return json({ ok: false, error: 'Server nicht eingerichtet.' }, 500);
    const auth = request.headers.get('Authorization') || '';
    if (!(await same(auth, 'Bearer ' + env.WUNSCH_KENNWORT))) return json({ ok: false, error: 'Kennwort falsch.' }, 401);

    const url = new URL(request.url);
    if (url.pathname === '/anhang') return anhang(request, env, url.searchParams);
    if (url.pathname === '/liste') return liste(env);
    if (url.pathname === '/stand') return stand(request, env);

    let data;
    try { data = await request.json(); } catch { return json({ ok: false, error: 'Ungültige Anfrage.' }, 400); }
    const clip = (s, n) => String(s ?? '').slice(0, n).trim();
    const text = clip(data?.text, 4000);
    const version = clip(data?.version, 20);
    const platform = data?.platform === 'Web' ? 'Web' : 'Android';
    const id = clip(data?.id, 20);
    if (text.length < 3 || !/^\d{1,20}$/.test(id)) return json({ ok: false, error: 'Wunsch fehlt oder ist zu kurz.' }, 400);

    const files = Math.min(DATEIEN, Math.max(0, Math.floor(Number(data?.files) || 0)));

    // Die Kennung macht Wiederholungen harmlos: derselbe Wunsch wird nur einmal angelegt.
    const key = `wunsch:${platform}:${id}`;
    const old = await env.WUENSCHE.get(key, 'json');
    if (old && old.text === text) return json({ ok: true, number: old.number ?? null });

    const day = 'tag:' + new Date().toISOString().slice(0, 10);
    const count = Number(await env.WUENSCHE.get(day)) || 0;
    if (count >= PRO_TAG) return json({ ok: false, error: 'Für heute sind es zu viele Wünsche.' }, 429);
    await env.WUENSCHE.put(day, String(count + 1), { expirationTtl: 172800 });

    const wish = { text, version, platform, files, received: new Date().toISOString(), number: null };
    await env.WUENSCHE.put(key, JSON.stringify(wish));

    const token = tokenOf(env);
    if (env.GITHUB_TOKEN !== undefined && !token.startsWith('github_pat_')) {
      console.error(`Token sieht falsch aus: Länge ${env.GITHUB_TOKEN.length}, davon brauchbar ${token.length}`);
    }
    if (token) {
      const first = text.split('\n')[0];
      const res = await fetch(`https://api.github.com/repos/${REPO}/issues`, {
        method: 'POST',
        headers: {
          Authorization: 'Bearer ' + token,
          Accept: 'application/vnd.github+json',
          'User-Agent': 'bildersortierer-wunsch',
        },
        body: JSON.stringify({
          title: 'Wunsch: ' + (first.length > 60 ? first.slice(0, 60) + '…' : first),
          body: `${text}\n\nBilder-Sortierer ${version} · ${platform}` +
            (files ? `\n\n📎 Anhänge: ${files} (nicht öffentlich, Kennung ${platform}:${id})` : ''),
        }),
      });
      if (res.ok) {
        wish.number = (await res.json()).number;
        await env.WUENSCHE.put(key, JSON.stringify(wish));
      } else {
        // gespeichert ist der Wunsch trotzdem; vom Token nur die Form protokollieren, nie den Wert
        console.error(`GitHub ${res.status} ${(await res.text()).slice(0, 200)} | Token: Länge ${token.length}, ` +
          `entfernt ${env.GITHUB_TOKEN.length - token.length}, Form ${token.startsWith('github_pat_') ? 'ok' : 'falsch'}`);
      }
    }
    return json({ ok: true, number: wish.number });
  },
};
