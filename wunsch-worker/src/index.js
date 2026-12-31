// Nimmt Wünsche aus dem Bilder-Sortierer an (App und Web). Jeder Wunsch wird zuerst in KV gespeichert;
// gibt es das Secret GITHUB_TOKEN, entsteht daraus zusätzlich ein GitHub-Issue.
// POST JSON { id, text, version, platform }, Kopfzeile "Authorization: Bearer <Kennwort>".
const REPO = 'CavdarKemal/BilderSoriteren';
const PRO_TAG = 30;          // so viele neue Wünsche nimmt der Worker pro Tag an
const HEADERS = {
  'Content-Type': 'application/json',
  'Access-Control-Allow-Origin': '*',  // die Web-Version läuft auch als lokale Datei; geschützt durch das Kennwort
  'Access-Control-Allow-Methods': 'POST, OPTIONS',
  'Access-Control-Allow-Headers': 'Content-Type, Authorization',
};
const json = (obj, status = 200) => new Response(JSON.stringify(obj), { status, headers: HEADERS });

async function same(a, b) {
  const hash = async s => new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(s)));
  const [x, y] = [await hash(a), await hash(b)];
  return x.reduce((diff, v, i) => diff | (v ^ y[i]), 0) === 0;
}

export default {
  async fetch(request, env) {
    if (request.method === 'OPTIONS') return new Response(null, { status: 204, headers: HEADERS });
    if (request.method !== 'POST') return json({ ok: false, error: 'Nur POST.' }, 405);
    if (!env.WUNSCH_KENNWORT) return json({ ok: false, error: 'Server nicht eingerichtet.' }, 500);
    const auth = request.headers.get('Authorization') || '';
    if (!(await same(auth, 'Bearer ' + env.WUNSCH_KENNWORT))) return json({ ok: false, error: 'Kennwort falsch.' }, 401);

    let data;
    try { data = await request.json(); } catch { return json({ ok: false, error: 'Ungültige Anfrage.' }, 400); }
    const clip = (s, n) => String(s ?? '').slice(0, n).trim();
    const text = clip(data?.text, 4000);
    const version = clip(data?.version, 20);
    const platform = data?.platform === 'Web' ? 'Web' : 'Android';
    const id = clip(data?.id, 20);
    if (text.length < 3 || !/^\d{1,20}$/.test(id)) return json({ ok: false, error: 'Wunsch fehlt oder ist zu kurz.' }, 400);

    // Die Kennung macht Wiederholungen harmlos: derselbe Wunsch wird nur einmal angelegt.
    const key = `wunsch:${platform}:${id}`;
    const old = await env.WUENSCHE.get(key, 'json');
    if (old && old.text === text) return json({ ok: true, number: old.number ?? null });

    const day = 'tag:' + new Date().toISOString().slice(0, 10);
    const count = Number(await env.WUENSCHE.get(day)) || 0;
    if (count >= PRO_TAG) return json({ ok: false, error: 'Für heute sind es zu viele Wünsche.' }, 429);
    await env.WUENSCHE.put(day, String(count + 1), { expirationTtl: 172800 });

    const wish = { text, version, platform, received: new Date().toISOString(), number: null };
    await env.WUENSCHE.put(key, JSON.stringify(wish));

    // beim Einfügen ins Terminal geraten leicht unsichtbare Zeichen mit ins Secret
    const token = (env.GITHUB_TOKEN || '').replace(/[^A-Za-z0-9_]/g, '');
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
          body: `${text}\n\nBilder-Sortierer ${version} · ${platform}`,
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
