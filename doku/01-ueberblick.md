# 1. Überblick

## Was die App tut

Der Bilder-Sortierer erkennt Personennamen in Dateinamen, bildet daraus Gruppen und verschiebt die Bilder in gleichnamige Unterordner. Dazu kommen:

- Duplikatsuche (byte-gleich oder ab einer Ähnlichkeit von 70 bis 99 %), in einem Ordner oder zwischen zwei Ordnern
- Zusammenführen zweier Ordner in einen neuen Ordner „Merged“
- Rückgängig für jede Verschiebung, auch nach Neustart
- Bildansicht mit Drehen, Ausschneiden, Verkleinern, Verschieben, Löschen
- Suchen, Sortieren, Filtern
- Wunschliste mit Versand und selbst gewählten Anhängen

Es gibt zwei Ausgaben mit demselben Verhalten:

| | Android-App | Web-Version |
|---|---|---|
| Quelle | `app/` (Java) | `web/index.html` (eine Datei, reines JavaScript) |
| Läuft in | Android ab 11 (minSdk 30) | Chrome oder Edge am PC/Mac |
| Dateizugriff | „Zugriff auf alle Dateien“, `java.io.File` | File System Access API |

**Es gibt keinen gemeinsamen Code.** Jede fachliche Änderung muss an zwei Stellen gemacht werden.

## Grundregeln

Diese Regeln sind der Kern des Projekts. Keine Änderung darf sie brechen.

1. **Nie überschreiben.** Bei Namensgleichheit bekommt die ankommende Datei „ (2)“, „ (3)“ …
2. **Nie endgültig löschen.** „Löschen“ heißt: nach `_Papierkorb` verschieben. Überzählige Duplikate gehen nach `_Duplikate`. Ausnahmen: Beim Zusammenführen und beim Einordnen neuer Bilder wird eine zweite, Byte für Byte identische Kopie gelöscht, und beim Einsortieren und Einordnen verschwinden Verzeichnisse, die dabei ganz leer werden. Rückgängig stellt beides wieder her.
3. **Erst protokollieren, dann handeln.** Jeder Schritt steht im Protokoll, bevor er ausgeführt wird.
4. **Original erst entfernen, wenn die Kopie geprüft ist.**
5. **Bearbeiten speichert immer eine Kopie.**
6. **Verschoben wird nur nach Rückfrage, und nur, was zu sehen ist.**
7. **Bilder verlassen das Gerät nicht.** Ins Netz gehen nur der Text eines Wunsches, die Version und Dateien, die man selbst an den Wunsch anhängt.
8. **Tests nur mit selbst erzeugten Dateien.**

## Aufbau des Projekts

```
app/
  src/main/java/de/cavdar/bildersortierer/
    core/     Fachlogik ohne Oberfläche
    ui/       Activities, Zustand, Dienst, eigene Ansichten
  src/main/res/          Layouts, Aussehen, Schrift, Hintergrundbilder
  src/test/              Tests (JUnit und Robolectric)
web/          index.html, test.js, Foto, Schriftlizenz
wunsch-worker/           Cloudflare-Worker für die Wunschliste
.github/workflows/       pages.yml (Web veröffentlichen), mail.yml
Bilder-Sortierer.html    ursprüngliche Vorlage, wird nicht mehr geändert
Prompt-Android-App.txt   ursprünglicher Auftrag
```

## Architektur der App

```mermaid
flowchart LR
  subgraph ui
    A[Activities] -->|Aktion| S[Store]
    S -->|listener| A
    S -->|startForegroundService| J[JobService]
    J -->|run im Arbeitsthread| S
  end
  subgraph core
    O[Ordner] 
    N[Namen]
    V[Verschieben] --> Jo[Journal]
    D[Duplikate] --> AE[Aehnlich]
    Z[Zusammenfuehren]
    Si[Sicht]
  end
  S --> O & N & V & D & Z
  A --> Si
```

`core` kennt keine Oberfläche und lässt sich mit normalen Unit-Tests prüfen. (Ausnahme: `Wuensche` und `WunschSender` benutzen `org.json` aus Android.) `ui` hält den Zustand in einem einzigen Objekt, dem `Store`.
