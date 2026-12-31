# 2. Einrichten und Bauen

## Werkzeuge

| Werkzeug | Version | Festgelegt in |
|---|---|---|
| JDK | 17 oder neuer | `app/build.gradle` (`compileOptions`) |
| Gradle (Wrapper) | 9.9.4 | `gradle/wrapper/gradle-wrapper.properties` |
| Android Gradle Plugin | 9.5.3 | `build.gradle` |
| compileSdk / targetSdk / minSdk | 37 / 37 / 30 | `app/build.gradle` |

Bibliotheken: Material 1.14.0, RecyclerView 1.4.0, ViewPager2 1.1.0, Glide 5.0.10. Für Tests: JUnit 4.13.2, Robolectric 4.16.1, AndroidX Test Core 1.7.0.

`local.properties` (nicht im Repo) muss `sdk.dir` enthalten.

## Befehle

```sh
export JAVA_HOME=/snap/android-studio/current/jbr   # auf dem Entwicklungsrechner
./gradlew testDebugUnitTest lintDebug               # Tests und Lint
./gradlew assembleRelease                           # APK bauen
```

Ergebnis: `app/build/outputs/apk/release/Bilder-Sortierer-<Version>.apk`.

Nach `assembleRelease` läuft automatisch die Aufgabe `apkNachDownloads`: Sie kopiert die APK nach `~/Downloads` und **löscht dort ältere** `Bilder-Sortierer-<Zahlen>.apk`. Andere Dateien bleiben.

## Signierschlüssel

Liegt außerhalb des Repos:

- `~/.android-keys/bildersortierer.jks` (Alias `bildersortierer`)
- `~/.android-keys/bildersortierer.properties` mit `storeFile=…` und `password=…`

**Beide sichern.** Ohne denselben Schlüssel lässt sich eine neue Version nicht über die installierte installieren. Fehlt die `.properties`-Datei, baut Gradle ohne Fehler eine **unsignierte** APK. Vor einem Release also prüfen:

```sh
~/Android/Sdk/build-tools/36.0.0/apksigner verify app/build/outputs/apk/release/*.apk
```

Niemals Schlüssel oder Passwörter einchecken; das Repo ist öffentlich.

## Auf dem Handy installieren

Steht in der [README](../README.md#installieren-galaxy-s25-ultra).
