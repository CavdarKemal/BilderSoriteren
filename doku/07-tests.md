# 7. Tests

Grundregel: nur selbst erzeugte Dateien. `Testbilder` baut kleine echte PNGs.

## App

```sh
./gradlew testDebugUnitTest lintDebug
```

| Datei | Prüft |
|---|---|
| `NamenTest` | Schreibweisen, Türkisch und Umlaute, Wortzahl, eigene Liste, Handzuordnung, Ordnernamen |
| `VorlageTest` | 300 Fälle: dieselben Gruppen wie das JavaScript der ursprünglichen Vorlage (`referenz.tsv`) |
| `DateienTest` | Vergleich, Konflikte, Kopierweg, Rückgängig nach Absturz und Neustart, Zusammenführen, Einlesen, Suche |
| `AehnlichTest` | Ähnlichkeit |
| `BearbeitenTest` | Drehen, Zuschneiden, Verkleinern, Werkzeuge im Viewer |
| `AppTest` | Durchlauf durch Oberfläche und Dienst in Robolectric (SDK 36) |

`Dateien.Renamer` ist austauschbar: So erzwingen Tests den Weg über die Kopie.

`VorlageTest` vergleicht mit der **ursprünglichen Vorlage**, nicht mit `web/index.html`. Dass App und Web gleich gruppieren, prüft kein Test direkt.

## Web

```sh
npm install --no-save playwright && npx playwright install chromium
node web/test.js            # endet mit "Alles ok"
```

Die Testordner liegen im privaten Speicher des Browsers (OPFS), die Ordnerwahl wird durch eine Warteschlange ersetzt (`pickQueue`).

## Worker

```sh
node wunsch-worker/test.mjs   # endet mit "Worker: alles ok"
```

Die zwei Meldungen „Token sieht falsch aus“ sind dabei normal (der Test benutzt ein Platzhalter-Token).

## Was die Tests nicht abdecken

Robolectric ist kein Gerät. Nur auf dem Handy zeigen sich:

- tatsächliches Aussehen, große Schrift, Spiele-Look
- Gesten (Zoom, Zuschneiden)
- USB-Stick und Speicherkarte
- Dienst im Hintergrund bei langen Arbeiten und Energiesparen
- Verhalten mit vielen tausend Bildern

## Oberfläche ohne Gerät ansehen

Eine vorübergehende Testklasse mit `@GraphicsMode(GraphicsMode.Mode.NATIVE)` und `shadows = AppTest.Berechtigung.class` kann eine Activity aufbauen, `decorView` ausmessen und in ein Bitmap zeichnen. Danach wieder löschen, nicht einchecken.
