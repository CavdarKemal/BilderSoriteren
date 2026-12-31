# 8. Veröffentlichen

## Version erhöhen

- App: `versionCode` und `versionName` in `app/build.gradle`
- Web: den Text `Web <Version>` in `web/index.html` **an allen Stellen** ersetzen (Kopfzeile und Wunschversand)
- Stand in dieser Doku anpassen

## Ablauf

```sh
./gradlew testDebugUnitTest lintDebug assembleRelease
node web/test.js
git commit …            # ohne Hinweise auf KI-Werkzeuge in der Nachricht
git push origin main
V=1.18
cp app/build/outputs/apk/release/Bilder-Sortierer-$V.apk /tmp/Bilder-Sortierer.apk
gh release create v$V app/build/outputs/apk/release/Bilder-Sortierer-$V.apk /tmp/Bilder-Sortierer.apk \
  --title "Bilder-Sortierer $V" --notes "…"
```

Die Datei ohne Versionsnummer sorgt dafür, dass der feste Link immer die neueste Fassung liefert:
https://github.com/CavdarKemal/BilderSoriteren/releases/latest/download/Bilder-Sortierer.apk

## Web-Seite

`.github/workflows/pages.yml` veröffentlicht `index.html`, `kemal_cavdar.jpg` und `Baloo2-OFL.txt` nach https://cavdarkemal.github.io/BilderSoriteren/. Er läuft bei Änderungen an `index.html`, am Foto oder am Workflow; ändert sich nur die Lizenzdatei, von Hand starten (`gh workflow run pages.yml`).

## Prüfen

```sh
gh run list --workflow pages.yml --limit 1        # bei Fehlschlag: gh run rerun <id>
curl -sL https://github.com/CavdarKemal/BilderSoriteren/releases/latest/download/Bilder-Sortierer.apk | sha256sum
sha256sum app/build/outputs/apk/release/Bilder-Sortierer-$V.apk
curl -s https://cavdarkemal.github.io/BilderSoriteren/ | grep -o "Web 1\.[0-9]*" | sort -u
```

## Mail

`.github/workflows/mail.yml` soll über Gmail eine Nachricht an `MAIL_TO` schicken (Secrets `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_TO`). **Stand 31.12.2026: Die bisherigen Läufe sind fehlgeschlagen.** Vermutete Ursache sind die Secrets; geklärt ist das nicht.
