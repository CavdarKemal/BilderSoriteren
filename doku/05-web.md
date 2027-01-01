# 5. Web-Version (`web/index.html`)

Eine einzige Datei: Stil, Seitenaufbau, Code und eingebettete Schrift. Kein Build, keine Bibliotheken. Doppelklick genügt; `kemal_cavdar.jpg` und `Baloo2-OFL.txt` liegen daneben.

Die Datei enthält lange Base64-Blöcke. Zum Suchen besser:

```sh
grep -n "^/\* ----------" web/index.html          # Abschnitte
grep -n "function render" web/index.html | cut -c1-200
```

## Abschnitte des Skripts

| Abschnitt | Wichtige Funktionen |
|---|---|
| Namen erkennen | `tokens`, `regroup`, `groupMap` |
| Suchen, Filtern, Sortieren | `matches`, `visible`, `imageOrder`, `groupOrder`, `readStats` |
| Oberfläche | `work`, `render`, `renderGrid`, `thumb`, `openBig` |
| Bildwerkzeuge | `startEdit`, `draw`, `saveCopy`, `withExif` |
| Ordner einlesen | `pick`, `walkImages`, `scan` |
| Verschieben | `copyFile`, `moveFile`, `runMoves`, `moveGroups` |
| Protokoll | `logMove`, `logRemove`, `undoRecord` |
| Zusammenführen | `planMerge`, `runMerge` |
| Ähnliche Bilder, Duplikate | `printOf`, `similarSets`, `findDups`, `renderDups` |
| Wünsche | `flush`, `send`, `renderWishes` |
| Einstellungen | `applyLook`, `male` |

## Zustand

Globale Variablen: `root`, `root2`, `entries`, `cur`, `view`, `dupSets`, `compared`, `lastBatch`, `busy`, `find`, `order`.

Ein Eintrag: `{handle, dir, path, name, group, manual, sel, trashed, second, root, key, mod, bytes, thumb}`.

Lange Arbeiten laufen über `work(label, total, fn)`: setzt `busy`, zeigt den Fortschritt, ruft am Ende `render()`. Neue Bedienelemente gehören in die Sperrliste in `controls()`.

## Gespeicherte Daten

| Ort | Inhalt |
|---|---|
| IndexedDB `bildersortierer`, Speicher `log` | Rückgängig-Protokoll mit Ordner-Zugriffen (`batch`, `kind`: `dir`, `move`, `gone`) |
| `localStorage` | `bs-namen`, `bs-versteckt`, `bs-sortierung`, `bs-verlauf`, `bs-aehnlich`, `bs-look`, `bs-groesse`, `bs-wuensche`, `bs-kennwort` |

Browserdaten löschen entfernt auch das Protokoll.

## Unterschiede zur App

| Thema | App | Web |
|---|---|---|
| Einsortieren | Ordner mit den Unterordnern wählen | übergeordneten Ordner wählen, dann die Quelle (der Browser darf nicht nach oben) |
| Zuordnung von Hand | bleibt gespeichert | bleibt beim Neueinlesen, **geht beim Neuladen der Seite verloren** |
| „Unterordner einbeziehen“, Wortzahl | gespeichert | nach Neuladen zurückgesetzt |
| Dateiarten | ohne SVG und TIFF | auch `svg`, `tif`, `tiff` |
| Namenssortierung | deutsche Sortierung | zusätzlich zahlenrichtig (`bild2` vor `bild10`) |
| Änderungsdatum beim Kopieren | bleibt | wird heute |
| Zusammenführen | „Merged“ neben Ordner 1 | Zielordner wird als dritter Ordner gewählt |
| Datum und Größe | beim Einlesen | erst, wenn Sortierung oder Zeitraum sie brauchen (`readStats`) |

## Browser

Nötig ist `showDirectoryPicker` (Chrome, Edge). Ohne ihn zeigt die Seite einen Hinweis. iPhone und iPad gehen nicht.

## Grundgerüst (ab 2.6)

Wie in der App: Kopf mit Schildchen „WEB“, Felder Start/Menü/Einstellungen (bis 680px unten), Menü als Liste, gleich große Kacheln. „Beenden“ erscheint nur, wenn die Seite als installierte App läuft. Im Test öffnet `inMenu(id)` zuerst das Menü.
