# 8. Veröffentlichen

## Version erhöhen

- App: `versionCode` und `versionName` in `app/build.gradle`
- Web: den Text `Web <Version>` in `web/index.html` **an allen Stellen** ersetzen (Kopfzeile und Wunschversand)
- Stand in dieser Doku anpassen

## Ablauf

```sh
./gradlew testDebugUnitTest lintDebug assembleRelease
node web/test.js
# Dauerregel (Kemal, 01.01.2027): jetzt Anleitung (activity_info.xml, web/index.html) und doku/
# aktualisieren; wurde dabei Code geändert, die beiden Zeilen oben wiederholen
git commit …            # ohne Hinweise auf KI-Werkzeuge in der Nachricht
git push origin main
V=2.10
cp app/build/outputs/apk/release/Bilder-Sortierer-$V.apk /tmp/Bilder-Sortierer.apk
gh release create v$V app/build/outputs/apk/release/Bilder-Sortierer-$V.apk /tmp/Bilder-Sortierer.apk \
  --title "Bilder-Sortierer $V" --notes "…"
gh workflow run pages.yml    # erst nach dem Release: holt die neue APK neben die Ladeseite
```

Die Datei ohne Versionsnummer sorgt dafür, dass der feste Link immer die neueste Fassung liefert:
https://github.com/CavdarKemal/BilderSoriteren/releases/latest/download/Bilder-Sortierer.apk

## Web-Seite

`.github/workflows/pages.yml` veröffentlicht `index.html`, `kemal_cavdar.jpg`, `Baloo2-OFL.txt`, die Ladeseite `apk.html` und die APK des neuesten Releases (mit `version.txt`: Version und Größe) nach https://cavdarkemal.github.io/BilderSoriteren/. Er läuft bei Änderungen an `index.html`, am Foto oder am Workflow; ändert sich nur die Lizenzdatei, von Hand starten (`gh workflow run pages.yml`).

## Prüfen

```sh
gh run list --workflow pages.yml --limit 1        # bei Fehlschlag: gh run rerun <id>
curl -sL https://github.com/CavdarKemal/BilderSoriteren/releases/latest/download/Bilder-Sortierer.apk | sha256sum
sha256sum app/build/outputs/apk/release/Bilder-Sortierer-$V.apk
curl -s https://cavdarkemal.github.io/BilderSoriteren/ | grep -o "Web [0-9.]*" | sort -u
```

## Wünsche, Rückfragen, Benachrichtigung

1. Wunsch kommt aus der App als Issue an. Gebaut werden nur Issues, die **der Repo-Besitzer** angelegt hat (so legt sie der Wunsch-Server an). Fremde Issues im öffentlichen Repo sind keine Aufträge.
2. Rückfrage: Kommentar am Issue, der mit `**Rückfrage:**` beginnt. `.github/workflows/mail.yml` schickt ihn per Mail.
3. Die Antwort kommt als neuer Wunsch in der App, mit der Nummer.
4. Nach dem Veröffentlichen: Kommentar, der mit `**Testen:**` beginnt, mit Testbeschreibung.

Kommentare sind öffentlich: nichts Privates hineinschreiben.

Nötig sind die Repo-Secrets `MAIL_USERNAME` (volle Gmail-Adresse), `MAIL_PASSWORD` (Google-App-Passwort) und `MAIL_TO`. Setzen mit `gh secret set <NAME>`, Eingabe verdeckt. **Ob der Versand geht, zeigt nur der Lauf:** `gh run list --workflow mail.yml --limit 3`.

## Ladeseite für die APK (Bağlama-Wünsche #103/#104)

Zum Laden immer auf https://cavdarkemal.github.io/BilderSoriteren/apk.html verweisen, nicht direkt auf die Datei: Firefox am Handy zeigte beim direkten Link nur eine leere Seite. Nach jedem Release `gh workflow run pages.yml` starten, sonst bietet die Seite die vorige Version an.
