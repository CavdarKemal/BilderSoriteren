# 6. Wunsch-Server (`wunsch-worker/`)

Cloudflare-Worker `bildersortierer-wunsch`. Er speichert jeden Wunsch in KV (`WUENSCHE`) und legt, wenn ein Token gesetzt ist, ein GitHub-Issue an.

## Schnittstelle

```
POST https://bildersortierer-wunsch.kemal-a67.workers.dev
Authorization: Bearer <Kennwort>
Content-Type: application/json

{ "id": "1767200000000", "text": "…", "version": "1.17", "platform": "Android" }
```

| Antwort | Bedeutung |
|---|---|
| 200 `{ "ok": true, "number": 9 }` | gespeichert; `number` ist `null` ohne Issue |
| 400 | Text kürzer als 3 Zeichen oder Kennung ungültig |
| 401 | Kennwort falsch |
| 405 / 500 | falsche Methode / Server nicht eingerichtet |
| 429 | mehr als 30 neue Wünsche an einem Tag |

Dieselbe `id` mit demselben Text wird nur einmal angelegt, Wiederholen ist also harmlos. Text wird bei 4000 Zeichen gekürzt (die App erlaubt 1500).

## Verhalten in App und Web

Ein Wunsch wird zuerst lokal gespeichert und als „vorgemerkt“ markiert. Gelingt der Versand nicht, wird beim nächsten Öffnen (Web: auch wenn das Netz wiederkommt) neu versucht. Bei falschem Kennwort wird es vergessen und neu erfragt. Wird ein gesendeter Wunsch geändert, gilt er als noch nicht gesendet.

## Betreiben

```sh
node wunsch-worker/test.mjs                      # Test ohne Netz
cd wunsch-worker
npx wrangler deploy
npx wrangler secret put WUNSCH_KENNWORT
npx wrangler secret put GITHUB_TOKEN             # fine-grained, nur dieses Repo, Issues: Read/Write
npx wrangler kv key list --binding WUENSCHE --remote
```

Das Kennwort steht nur auf dem Entwicklungsrechner (`~/.android-keys/bildersortierer-wunsch.txt`). Kennwort und Token nie einchecken, nie protokollieren.

**Issues sind öffentlich.** Der Wunschtext steht im öffentlichen Repo, also nichts Privates hineinschreiben.
