# Bilder-Sortierer

Native Android-App (Java, Material 3), die Bilder anhand der Namen im Dateinamen gruppiert und in Ordner
verschiebt, Duplikate findet (exakt gleich oder ab einer einstellbaren Ähnlichkeit, in einem Ordner oder im
Vergleich zweier Ordner), zwei Ordner zusammenführt und jede Verschiebung rückgängig machen kann. In der
Bildansicht: drehen, ausschneiden, verkleinern (immer als Kopie), verschieben, nach „_Papierkorb“ löschen. Auch auf
USB-Sticks, mit sieben Designs (Klassisch, Dunkel, Blau, Kontrast, Kapadokien, Bosporus, Yayla) und einer Wunschliste mit „Senden“ per Tipp.
Die Internet-Berechtigung dient nur diesem Versand: übertragen werden Text und Version eines Wunsches und die Dateien, die man selbst anhängt, sonst keine
Bilder und keine Dateinamen. Vorlage: `Bilder-Sortierer.html`, Auftrag: `Prompt-Android-App.txt`.

Ausführlich für Entwickler: [doku/](doku/README.md).

## Bauen

Benötigt JDK 17 oder neuer und ein Android SDK mit Plattform 37. `local.properties` muss `sdk.dir` enthalten.

    export JAVA_HOME=/snap/android-studio/current/jbr
    ./gradlew testDebugUnitTest assembleRelease

Die fertige APK liegt danach auch in `~/Downloads`; ältere `Bilder-Sortierer-<Version>.apk` werden dort entfernt.

APK: `app/build/outputs/apk/release/Bilder-Sortierer-<Version>.apk`

## Signierschlüssel

Liegt außerhalb des Repos: `~/.android-keys/bildersortierer.jks`, Passwort in
`~/.android-keys/bildersortierer.properties` (`storeFile=…`, `password=…`).
**Beide Dateien sichern.** Ohne sie lässt sich eine neue Version nicht über die installierte installieren.
Fehlen sie, entsteht eine unsignierte Release-APK.

## Installieren (Galaxy S25 Ultra)

1. APK per USB-Kabel in den Ordner *Download* des Handys kopieren (am Handy „Dateiübertragung“ wählen).
2. Einstellungen → Sicherheit und Datenschutz → Automatischer Blocker → **aus**.
3. App *Eigene Dateien* → Downloads → `Bilder-Sortierer-<Version>.apk` antippen.
4. Falls gefragt: *Eigene Dateien* das Installieren unbekannter Apps erlauben, zurück, **Installieren**.
   Warnt Play Protect: „Weitere Details“ → „Trotzdem installieren“.
5. Automatischen Blocker **wieder einschalten**.
6. App öffnen, Benachrichtigungen erlauben, „Einstellungen öffnen“ → „Zugriff auf alle Dateien“ einschalten.

Ab 2027 führt Google weltweit die Entwickler-Verifizierung ein. Wird die Installation deshalb abgelehnt:
per `adb install Bilder-Sortierer-<Version>.apk` installieren (USB-Debugging nötig) oder in den Entwickleroptionen die
Installation von nicht verifizierten Entwicklern freischalten (mit Wartezeit).

## Tests

Nur mit selbst erzeugten Testbildern. `VorlageTest` vergleicht die Gruppierung mit Ergebnissen des
JavaScripts der Vorlage (`app/src/test/resources/referenz.tsv`, erfundene Namen). `AppTest` läuft mit
Robolectric im simulierten Android, nicht auf einem Gerät.

## Mail bei fertiger Version

`.github/workflows/mail.yml` schickt eine Mail über Gmail. Nötig sind die Repo-Secrets `MAIL_USERNAME`,
`MAIL_PASSWORD` (Gmail-App-Passwort) und `MAIL_TO`. Starten: `gh workflow run mail.yml -f betreff=... -f text=...`

## Wunsch-Server

`wunsch-worker/` ist ein Cloudflare-Worker (`bildersortierer-wunsch`). Er speichert jeden Wunsch samt Anhängen in KV und legt
zusätzlich ein GitHub-Issue an, wenn das Secret `GITHUB_TOKEN` gesetzt ist. Er nimmt nur Anfragen mit dem Secret
`WUNSCH_KENNWORT` an; das Kennwort steht auf diesem Rechner in `~/.android-keys/bildersortierer-wunsch.txt`.

    node wunsch-worker/test.mjs
    cd wunsch-worker && npx wrangler deploy
    npx wrangler kv key list --binding WUENSCHE --remote    # eingegangene Wünsche

## Veröffentlichung

- Web: https://cavdarkemal.github.io/BilderSoriteren/ (`.github/workflows/pages.yml`, bei jeder Änderung an `web/`).
- APK: https://cavdarkemal.github.io/BilderSoriteren/apk.html
  Neue Version: `gh release create v<Version> <APK> <Kopie namens Bilder-Sortierer.apk>`.

## Web-Version

`web/index.html` in Google Chrome oder Microsoft Edge am PC oder Mac öffnen (Doppelklick genügt, der Ordner `web`
bleibt zusammen). Auf iPhone und iPad geht es nicht. `Bilder-Sortierer.html` ist die ursprüngliche Fassung.

Browser-Test (nur selbst erzeugte Dateien): `npm install --no-save playwright && npx playwright install chromium && node web/test.js`
