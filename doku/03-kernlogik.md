# 3. Kernlogik (`core/`)

| Klasse | Aufgabe |
|---|---|
| `Bild` | ein Eintrag der Liste |
| `Ordner` | einlesen, Ordnernamen bilden, Zielordner finden |
| `Namen`, `Listen` | Namen erkennen und gruppieren |
| `Dateien` | vergleichen, kopieren, verschieben |
| `Verschieben` | Aufträge ausführen, Rückgängig |
| `Journal` | Protokoll auf dem Speicher |
| `Zusammenfuehren` | zwei Ordner in „Merged“ |
| `Duplikate`, `Aehnlich` | gleiche und ähnliche Bilder |
| `Sicht` | Suchen, Filtern, Sortieren |
| `Wuensche`, `WunschSender` | Wunschliste, siehe [Kapitel 6](06-wunsch-server.md) |

## Das Datenmodell: `Bild`

| Feld | Bedeutung |
|---|---|
| `file` | aktuelle Datei, ändert sich beim Verschieben |
| `path` | Unterordner relativ zum gewählten Ordner, `""` = Hauptordner |
| `size`, `modified` | beim Einlesen gelesen |
| `group` | Gruppenname, `""` = ohne Zuordnung |
| `manual` | von Hand zugeordnet, die Erkennung fasst es nicht an |
| `selected` | in der Oberfläche markiert |
| `trashed` | aus der Liste genommen (Papierkorb, `_Duplikate`, woandershin verschoben) |
| `second` | stammt aus dem zweiten Ordner eines Vergleichs |

## Einlesen: `Ordner.scan`

- Dateiarten: `jpg jpeg jfif png gif webp avif bmp heic heif`
- Immer übersprungen: versteckte Dateien (Punkt am Anfang), Verknüpfungen auf Ordner
- Im gewählten Ordner selbst übersprungen: `_Duplikate`, `_Papierkorb`
- Im Stamm eines Speichers übersprungen: `Android`
- Unterordner nur mit `sub`, versteckte Ordner zusätzlich nur mit `hidden`

`Ordner.folderName` macht aus einem Gruppennamen einen gültigen Ordnernamen (verbotene Zeichen → `_`, keine Punkte oder Leerzeichen am Ende, reservierte Windows-Namen bekommen `_`). `Ordner.targetDir` benutzt einen vorhandenen Ordner auch bei anderer Schreibweise. `Ordner.isDone` heißt: Das Bild liegt schon im Ordner seiner Gruppe (eine Ebene unter dem gewählten Ordner).

## Namen erkennen: `Namen`

`fold(s)` ist der Vergleichsschlüssel für alles: ohne Akzente, `ı` → `i`, `ß` → `ss`, klein, Leerraum vereinheitlicht. „Zoé“, „ZOE“ und „zoe“ sind damit gleich.

`tokens(name)`:

1. Endung abschneiden, Unicode auf NFC
2. an allem trennen, was nicht Buchstabe, Ziffer oder Apostroph ist
3. Teile verwerfen, die wie Hash oder ID aussehen
4. CamelCase trennen (`annaSchmidt` → `anna Schmidt`)
5. Wörter mit mehr als einem Buchstaben behalten, die nicht in `Listen.NOISE` stehen (`img`, `foto`, `kopie` …)

`regroup(bilder, wortzahl, eigeneListe)`:

1. Je Bild beginnt der Name beim ersten bekannten Vornamen (`Listen.FIRST`), sonst beim ersten Wort.
2. **Die eigene Namensliste hat Vorrang**, längere Einträge zuerst. Ab 4 Zeichen wird sie auch in zusammengeschriebenen Dateinamen gefunden.
3. Wortzahl „automatisch“: ein Wort; zwei, wenn das Wortpaar mehrfach vorkommt und das zweite Wort immer auf dasselbe erste folgt.
4. Ein unbekannter Name (kein Vorname aus der Liste) zählt erst ab zwei Bildern.
5. Je Name gewinnt die häufigste Schreibweise, gleiche Namen werden zusammengelegt.

Bilder mit `manual` oder `trashed` werden nicht neu gruppiert.

## Verschieben: `Dateien` und `Verschieben`

`Dateien.move(von, nach, renamer)`:

1. `nach` darf nicht existieren.
2. Erst `rename` (schnell, Datum und EXIF bleiben).
3. Klappt das nicht (anderer Speicher): Zieldatei exklusiv neu anlegen, kopieren, `sync`, Byte für Byte prüfen, Datum setzen, dann erst das Original löschen.

`Dateien.freeName` prüft ohne Rücksicht auf Groß- und Kleinschreibung.

`Verschieben.run` bekommt eine Liste von `Auftrag`. Es gibt drei Arten:

| Erzeugt mit | Ziel |
|---|---|
| `new Auftrag(bild, gruppe)` oder `(bild, gruppe, stamm)` | Unterordner der Gruppe, wird bei Bedarf angelegt |
| `Auftrag.direct(bild, ordner)` | genau dieser vorhandene Ordner |
| `Auftrag.merge(bild, ziel, unterordner)` | Zusammenführen, siehe unten |

Fehler einzelner Dateien werden gesammelt (`Ergebnis.errors`), der Rest läuft weiter. Abbrechen wirkt zwischen zwei Dateien.

## Protokoll: `Journal`

Datei `journal.txt` im privaten App-Speicher. Eine Zeile je Ereignis, Felder mit Tab getrennt, am Ende ein `.`. Eine Zeile ohne Ende-Marke (Absturz beim Schreiben) wird ignoriert. Jede Zeile wird mit `fsync` geschrieben.

| Art | Felder nach Art und Stapelnummer | Bedeutung |
|---|---|---|
| `D` | Ordner | Ordner angelegt |
| `M` | von, nach, Größe, Datum | Verschiebung beabsichtigt |
| `X` | nach | diese Verschiebung gilt nicht mehr |
| `R` | gelöscht, behalten, Größe, Datum, Datum der behaltenen | zweite Kopie wird gelöscht |
| `Y` | gelöscht | wiederhergestellt oder doch nicht gelöscht |
| `E` | – | Stapel erledigt |

Ein **Stapel** ist eine Aktion des Nutzers. Ab mehr als 50 Stapeln wird beim Start verdichtet. Lässt sich das Protokoll nicht lesen, wird nichts verschoben.

**Wichtig:** Das Format liegt auf den Geräten. Bestehende Arten nicht umdeuten.

## Rückgängig: `Verschieben.undo`

Nimmt den letzten Stapel rückwärts zurück. Eine Datei bleibt liegen, wenn sich Größe oder Datum geändert haben (Toleranz 2 s wegen FAT auf USB-Sticks). Am alten Platz wird nie überschrieben. Angelegte Ordner verschwinden nur, wenn sie leer sind. Was nicht klappt, bleibt im Protokoll für einen neuen Versuch.

## Zusammenführen: `Zusammenfuehren`

`plan` liest nur und liefert die Vorschau; `Verschieben.run` führt sie aus.

- Ziel ist „Merged“ neben dem ersten Ordner (sonst „Merged (2)“ …).
- Abgelehnt: derselbe Ordner, ineinander liegende Ordner, ein ganzer Speicher.
- Alle Dateiarten und Unterordner wandern mit, versteckte bleiben (eine `.nomedia` würde sonst das Ziel aus der Galerie nehmen).
- Gleicher Name und anderer Inhalt: Umbenennen. Gleicher Name (auch „Name (2)“) und gleicher Inhalt: eine Kopie bleibt, die zweite wird gelöscht.
- Ob wirklich identisch, wird **unmittelbar vor dem Löschen** noch einmal geprüft.

## Duplikate: `Duplikate` und `Aehnlich`

`Duplikate.find` sortiert nach Größe vor und vergleicht dann Byte für Byte. Der Dateiname ist egal.

Behalten wird vorgeschlagen, was die kleinste Punktzahl hat: nicht im Gruppenordner +1000, „Kopie“ oder „(2)“ im Namen +500, plus Länge des Namens. `across` und `similarAcross` liefern nur Sätze, die in beiden Ordnern vorkommen.

`Aehnlich.Abdruck` besteht aus 256 Bit Helligkeitsverlauf (Raster 17 × 16) und einer Farbverteilung (8 × 8). `percent` ist der kleinere der beiden Werte. `similar` vergleicht jedes Bild mit dem größten Bild seiner Gruppe, so entstehen keine Ketten. **Bei ähnlichen Bildern ist nichts vorab markiert.**

## Nach Aussehen zuordnen: `Gruppieren`

`suggest` schlägt nur vor. Jedes Bild ohne Zuordnung wird mit allen zugeordneten verglichen; ab der gewählten Schwelle (90, 85, 75 %) gewinnt die Gruppe des ähnlichsten. Der Rest wird untereinander zu „Ähnlich 1“, „Ähnlich 2“ … gruppiert. Zugeordnet wird erst nach Bestätigung, verschoben wird nichts. **Es ist keine Gesichtserkennung.**

## Unterordner einsortieren: `Einsortieren`

`plan(quelle)` liefert je Unterordner mit Bildern ein Ziel **neben** der Quelle (`brautfotos/anna` → `anna`), vorhandene Ordner auch bei anderer Schreibweise. Verschoben wird mit `Auftrag.into`: fehlende Ordner entstehen, gleiche Namen werden umbenannt, **nichts wird gelöscht**, auch keine identische Datei. Die Bilder werden der Gruppe ihres Ordners zugeordnet. Bilder direkt in der Quelle bleiben. Nach dem Einsortieren und Einordnen löscht `Verschieben.removeEmptied` die dadurch **ganz leeren** Ordner unterhalb der Basis (im Web `pruneEmpty`); Rückgängig legt sie wieder an.

## Neue Bilder einordnen: `Einordnen`

Quellen sind Bilder direkt im Hauptordner und in Unterordnern, die keine Gruppe sind. `folders` schlägt als Gruppe vor, was Bilder mit dem Ordnernamen enthält; der Benutzer entscheidet. Passend ist zuerst der Ordnername als ganze Wörter im Dateinamen (längster gewinnt, bei Gleichstand bleibt das Bild liegen), sonst auf Wunsch das Aussehen. Verschoben wird mit `Auftrag.merge`: **inhaltsgleich schon im Ziel → Quelldatei löschen** (Rückgängig stellt sie her), gleicher Name mit anderem Inhalt → umbenennen.

## Suchen, Filtern, Sortieren: `Sicht`

| Feld | Werte |
|---|---|
| `query` | Suchtext, über Dateiname, Gruppe und Unterordner |
| `order` | Index in `ORDERS`; die Oberfläche zeigt ihn als Kriterium (`BY`) plus Richtung (`order(by, descending)`). „Anzahl Bilder“ wirkt nur auf Gruppen |
| `type` | Index in `TYPES` |
| `period` | Index in `PERIODS`, nach Änderungsdatum |
| `unassigned` | nur ohne Zuordnung |

`apply` filtert, `images()` und `groups()` sortieren. `narrowed()` sagt, ob etwas ausgeblendet ist. Gespeichert wird von den Feldern nur `order`.

Außerdem merkt sich die App die letzten zehn Suchen samt Filtern: `snapshot` macht aus der jetzigen Suche eine Zeile (Text, Dateiart, Zeitraum, ohne Zuordnung, mit Tab getrennt), `remember` setzt sie an den Anfang, `restore` und `label` lesen sie. Gemerkt wird, wenn man fertig ist (Eingabetaste, Feld verlassen, Filter übernehmen, Aktion), nicht bei jedem Buchstaben.

## Kopieren

`Store.copyTo` (Web: `#copySel`) kopiert die Auswahl mit `Dateien.copy` in einen Ordner, mit freiem Namen und geprüftem Inhalt. Kopieren ändert keine vorhandene Datei und steht deshalb **nicht im Protokoll**: „Rückgängig“ entfernt keine Kopien.
