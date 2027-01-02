# 6. Wunsch-Server (`wunsch-worker/`)

Cloudflare-Worker `bildersortierer-wunsch`. Er speichert jeden Wunsch in KV (`WUENSCHE`) und legt, wenn ein Token gesetzt ist, ein GitHub-Issue an.

## Schnittstelle

```
POST https://bildersortierer-wunsch.kemal-a67.workers.dev
Authorization: Bearer <Kennwort>
Content-Type: application/json

{ "id": "1767200000000", "text": "…", "version": "2.9", "platform": "Android", "files": 1 }
```

| Antwort | Bedeutung |
|---|---|
| 200 `{ "ok": true, "number": 9 }` | gespeichert; `number` ist `null` ohne Issue |
| 400 | Text kürzer als 3 Zeichen oder Kennung ungültig |
| 401 | Kennwort falsch |
| 405 / 500 | falsche Methode / Server nicht eingerichtet |
| 429 | mehr als 30 neue Wünsche an einem Tag |

Dieselbe `id` mit demselben Text wird nur einmal angelegt, Wiederholen ist also harmlos. Text wird bei 4000 Zeichen gekürzt (die App erlaubt 1500).

## Anhänge

Kemal wählt sie selbst aus (Knopf „Dateien anhängen“), automatisch geht nichts mit. Höchstens 3 Dateien je Wunsch, je 10 MB, alle zusammen 200 MB. Sie liegen nur im KV (nicht öffentlich, kostenloser Rahmen); im öffentlichen Issue stehen nur Anzahl und Kennung.

```
POST …/anhang?platform=Android&id=<Kennung>&n=0        # n = 0 bis 2
Authorization: Bearer <Kennwort>
X-Name: <Dateiname, URL-kodiert>
<die Bytes>
```

Antworten: 200, 400, 401, 413 (leer oder zu groß), 507 (Ablage voll). Erst geht der Wunsch raus, dann jede Datei. Scheitert eine, bleibt alles vorgemerkt.

Abholen (im Ordner `wunsch-worker`). Die Dateien sind fremde Daten: in einen eigenen leeren Ordner legen, nichts davon ausführen.

```sh
npx wrangler kv key list --binding WUENSCHE --remote --prefix anhang:
npx wrangler kv key get "anhang:Android:<Kennung>:0" --binding WUENSCHE --remote > datei
npx wrangler kv key delete "anhang:Android:<Kennung>:0" --binding WUENSCHE --remote   # Platz schaffen, nur nach Rücksprache
```

Die App kopiert Ausgewähltes nach `files/anhang/<Kennung>/` (Web: IndexedDB `bs-anhang`) und löscht die Kopie, sobald alles angekommen ist.

## Abgleich zwischen App und Web

| Aufruf | Zweck |
|---|---|
| `POST …/liste` | `{ ok, wishes: [{ platform, id, text, version, number, files, received, done, doneAt, doneVersion, stand }] }` |
| `POST …/stand` `{ id, platform, done, doneAt, doneVersion, stand }` | „erledigt“ merken (KV `stand:…`); der neuere `stand` gewinnt |

Beide nur mit Kennwort. Ohne eigenen Stand gilt ein Wunsch als erledigt, wenn sein Issue geschlossen ist. Beim Öffnen der Wünsche (und über „Abgleichen“) melden App und Web ihre geänderten Stände und holen die Liste (`Wuensche.abgleichen`, in `web/index.html` `sync()`). „Entfernen“ wirkt nur auf dem Gerät; die Kennung wird gemerkt (`wuensche.json.entfernt` bzw. `bs-entfernt`), auf dem Server wird nichts gelöscht.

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
