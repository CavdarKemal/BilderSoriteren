# 9. Ändern und erweitern

Vorab: [Grundregeln](01-ueberblick.md#grundregeln). Und fast jede Änderung braucht **App und Web**.

## Rezepte

### Neue Dateiart

1. `Ordner.IMAGE` und `Sicht.type` (falls eigener Filter, auch `Sicht.TYPES`)
2. Web: `EXT`, `typeOf`, `TYPES`
3. Prüfen, ob Anzeige, Ähnlichkeit (`Fotos`) und Bearbeiten (`Bearbeiten.write`) damit umgehen

### Neuer Filter oder neue Sortierung

1. `Sicht`: Feld, `matches`, `narrowed`, `filters`, `showAll`, gegebenenfalls `images`/`groups`
2. `MainActivity.askFilter`
3. Web: `find`, `matches`, `narrowed`, `showAll`, Element in `#finder`, Sperrliste in `controls()`
4. Neue Sortierungen **hinten** anhängen, der Index ist gespeichert.

### Neues Aussehen

1. Stil `Look.*` in `themes.xml` mit allen Farben aus `attrs.xml`
2. `Ui.LOOKS`, `Ui.LOOK_TEXTS`, `Ui.style`; beim Spiele-Look auch `Ui.welt`
3. Web: Farben für `data-look`, Eintrag in `LOOKS`, beim Spiele-Look `W` und `WELT_ID`
4. Die Zahlen 0 bis 6 sind gespeichert, also nicht umsortieren.

### Neue Aktion, die Dateien verändert

1. Über `Verschieben` und `Journal` gehen, nie direkt `File.delete` oder `renameTo`
2. Als `Job` über `Store.start`, nicht im Hauptthread
3. Rückfrage mit Anzahl und Ziel
4. Danach `MediaScannerConnection`, sonst zeigt die Galerie alte Stände (`Store.mediaScan`)
5. Test für Abbruch, Namenskonflikt und Rückgängig

### Neuer Vorname oder Füllwort

`core/Listen.java` und in `web/index.html` die Listen `FIRST` und `NOISE`, klein und ohne Akzente.

## Fallstricke

- Android benutzt eine andere Regex-Bibliothek als der PC: Flags wie `(?U)` gibt es dort nicht, der Unit-Test merkt das nicht.
- `Arrays.equals` mit Bereich gibt es erst ab Android 13, minSdk ist 30.
- Im Web skaliert die Schriftgröße per CSS `zoom`; Breiten in `vw` müssen durch `var(--z)` geteilt werden.
- Spiele-Look im Web: Knöpfe im Hauptbereich brauchen sehr spezifische Selektoren.
- USB-Sticks mit FAT runden das Änderungsdatum; deshalb die 2-Sekunden-Toleranz.
- Zustand in einer Activity geht beim Drehen verloren; er gehört in den `Store` oder in `onSaveInstanceState`.

## Bekannte Grenzen

Beim Schreiben dieser Doku aus dem Code abgelesen, **nicht nachgemessen oder nachgestellt**:

1. **App, Tempo bei vielen Bildern:** `render()` läuft bei jedem Tastendruck im Suchfeld, ruft `visible()` mehrfach auf und in `groupItem` für jede Gruppe `allGroups()`. Bei einigen tausend Bildern und vielen Gruppen dürfte das Tippen stocken. Abhilfe: `visible()` und `allGroups()` einmal je `render()` berechnen.
2. **Web, Auswahl und Zeitraumfilter:** Wählt man zum ersten Mal einen Zeitraum, ist das Datum noch nicht gelesen. `render()` hält die Bilder solange für ausgeblendet und hebt die Auswahl auf.
3. **WhatsApp-Dateien:** Aus „WhatsApp“ werden durch die CamelCase-Trennung die Wörter „Whats“ und „App“. Ohne erkannten Vornamen kann so eine Gruppe „Whats App“ entstehen.
4. **Web:** Handzuordnungen überleben das Neueinlesen nicht.
5. **Duplikate-Ansicht:** hat weder Suche noch Filter.
