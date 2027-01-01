# 4. Android-Oberfläche (`ui/`)

## Seiten und Klassen

| Klasse | Aufgabe |
|---|---|
| `Seite` | Basis aller Activities: Aussehen, Schriftgröße |
| `MainActivity` | Start, Gruppen, Bilder, Duplikate, alle Rückfragen |
| `FolderActivity` | eigene Ordnerwahl, auch USB-Stick |
| `ViewerActivity` | Bildansicht und Werkzeuge |
| `SettingsActivity` | Aussehen, Schriftgröße, Wunsch-Kennwort |
| `WunschActivity`, `WunschPost` | Wunschliste und Versand |
| `InfoActivity` | „Über“, Weitere Apps und Anleitung |
| `Store` | Zustand und Aktionen |
| `JobService` | Vordergrunddienst für lange Arbeiten |
| `ItemAdapter` | Liste: Gruppe, Überschrift, Kachel |
| `Bearbeiten` | Drehen, Zuschneiden, Verkleinern |
| `Fotos` | Abdruck für den Ähnlichkeitsvergleich |
| `Speicher` | interner Speicher, Sticks, Karten |
| `Ui`, `Welt` | Aussehen, Ränder, Spiele-Look |
| `ZoomImageView`, `CropView`, `SquareLayout` | eigene Ansichten |

## Der Zustand: `Store`

Ein Objekt für den ganzen Prozess (`Store.get`). Es übersteht Drehen und Seitenwechsel, nicht aber das Beenden des Prozesses.

- **Alles läuft im Hauptthread**, außer `Job.run()`.
- Ein `Job` rechnet im Hintergrund und gibt ein `Runnable` zurück, das das Ergebnis im Hauptthread übernimmt. So wird `entries` nie aus zwei Threads geändert.
- `busy` sperrt weitere Aktionen. Neue Knöpfe müssen darauf achten.
- Die sichtbare Activity meldet sich als `listener` an (`onResume`) und ab (`onPause`).

## Lange Arbeiten: `JobService`

`Store.start` legt den Job in `pending` und startet den Dienst (Typ `dataSync`). Der Dienst zeigt die Benachrichtigung mit Fortschritt und „Abbrechen“, hält einen Wake-Lock (höchstens eine Stunde) und führt den Job in einem eigenen Thread aus. Bei `onTimeout` wird abgebrochen.

## `MainActivity.render()`

Die Oberfläche wird bei jeder Änderung **komplett neu aufgebaut**. Ablauf:

1. Start- oder Arbeitsansicht wählen
2. Auswahl aufheben, wo Suche oder Filter Bilder ausblenden
3. `renderFinder`, dann `renderFound` (gesucht oder gefiltert), `renderGroups`, `renderImages` oder `renderDups`
4. Auswahlleiste und Knopf „verschieben“ setzen

Wo man gerade ist, steht im `Store`:

| `home` | `showDups` | `current` | Ansicht |
|---|---|---|---|
| true | | | Startseite |
| false | true | | Duplikate |
| false | false | null | Gruppenliste; gesucht oder gefiltert die passenden Bilder |
| false | false | `"*"` | alle Bilder |
| false | false | `""` | ohne Zuordnung |
| false | false | Name | diese Gruppe |

**Zwei Gruppenlisten auseinanderhalten:**

- `groups()` – nur die sichtbaren Bilder. Für Anzeigen und **Verschieben**.
- `seen` und `whole` – dasselbe, einmal je `render()` berechnet.
- `allGroups()` – alle Bilder. Für Umbenennen, Zusammenlegen, Auflösen, Zuordnen und den Haken „fertig“.

## Gespeicherte Daten

| Ort | Inhalt |
|---|---|
| Prefs `einstellungen` | `folder`, `other`, `sub`, `hidden`, `mode`, `names`, `threshold`, `order`, `verlauf`, `look`, `groesse`, `zeigen` (versteckte Ordner in der Ordnerwahl) |
| Prefs `hand` | Dateipfad → von Hand gewählte Gruppe |
| Prefs `wunsch` | `kennwort` |
| `files/journal.txt` | Rückgängig-Protokoll |
| `files/wuensche.json` | Wunschliste |

`android:allowBackup="false"`: Beim Deinstallieren ist alles weg, die Bilder bleiben.

## Bildansicht

`ViewerActivity` blättert durch `store.viewerList`. Sobald man dreht oder schneidet, entsteht eine `Bearbeiten.Aenderung` und die Vorschau ersetzt das Blättern. Gespeichert wird `name (bearbeitet).ext` neben dem Original:

- `png`/`gif` → PNG, `webp` → WEBP, alles andere → JPEG (Qualität 95)
- wichtige EXIF-Angaben und das Änderungsdatum werden übernommen
- reicht der Speicher nicht, wird in halber, dann in viertel Auflösung gerechnet; bei halber oder kleinerer meldet die App das

## Auswahl

Die Auswahlleiste (`selbar`, `selacts`) bietet Zuordnen, Verschieben, Kopieren und Löschen (nach `_Papierkorb`). Verschieben und Kopieren wählen den Ordner mit der `FolderActivity` und fragen dann nach.

## Berechtigungen

| Berechtigung | Wozu |
|---|---|
| `MANAGE_EXTERNAL_STORAGE` | Ordner lesen und verschieben ohne Rückfrage je Datei |
| `FOREGROUND_SERVICE`, `…_DATA_SYNC`, `WAKE_LOCK` | lange Arbeiten |
| `POST_NOTIFICATIONS` | Fortschritt anzeigen (ab Android 13 nachgefragt) |
| `INTERNET` | ausschließlich Wünsche senden |

## Aussehen

`Ui.LOOKS`: Klassisch (0), Dunkel (1), Blau (2), Kontrast (3), Kapadokien (4), Bosporus (5), Yayla (6). Ab `Ui.SPIEL` (4) gilt der Spiele-Look.

- Farben kommen **nur** aus den Attributen in `res/values/attrs.xml` (`cBg`, `cPanel`, `cInk`, `cMark` …), gesetzt in `themes.xml` je `Look.*`.
- Spiele-Look: zusätzlich `Look.Spiel` (Schrift Baloo 2, dicke Knöpfe), `Welt` als Hintergrund, Inhalte auf hellen Tafeln (`Ui.tafeln`). Die Bildansicht bleibt absichtlich dunkel und schlicht.
- Schriftgröße (1,0 / 1,15 / 1,3) wird in `Seite.attachBaseContext` **zusätzlich** zur Einstellung des Handys angewendet.
- Ändert sich Aussehen oder Größe, baut sich jede Seite in `onResume` neu auf.

Schriftlizenz: `app/src/main/assets/Baloo2-OFL.txt` und `web/Baloo2-OFL.txt`.

## Grundgerüst (ab 2.6, für alle Apps von Kemal gleich)

Vorbild ist `App-Template` (`app/geruest.css`, `geruest.js`, Abschnitt „Grundgerüst“ in `ENTWICKLER.md`).

- Kopf (`header_brand.xml`): Titel, darunter Version und Schildchen „Android“, rechts „Beenden“ (`finishAffinity`).
- Drei Felder Start, Menü, Einstellungen (`@id/nav`): bis 680dp Breite unten, darüber in der Kopfzeile.
- Menü (`@id/menu`) als Liste: Gruppen, Duplikate, Rückgängig, dann Wünsche, Anleitung, Weitere Apps, Über.
- Startseite: gleich große Kacheln, 2, 3 (ab 680dp) oder 4 Spalten (ab 1000dp); am Handy ohne Beschreibung, seit 2.7 flach (58dp, Bild links, Name daneben; bei großer Schrift darüber).
- Solange Bilder ausgewählt sind, steht die Auswahlleiste anstelle der Felder. „Löschen“ ist rot umrandet.
- In einer geöffneten Gruppe sind die Felder ausgeblendet (Arbeitsseite).
