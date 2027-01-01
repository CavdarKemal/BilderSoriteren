package de.cavdar.bildersortierer.ui;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.MediaScannerConnection;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;

import de.cavdar.bildersortierer.core.Sicht;
import de.cavdar.bildersortierer.core.Bild;
import de.cavdar.bildersortierer.core.Dateien;
import de.cavdar.bildersortierer.core.Duplikate;
import de.cavdar.bildersortierer.core.Einordnen;
import de.cavdar.bildersortierer.core.Einsortieren;
import de.cavdar.bildersortierer.core.Gruppieren;
import de.cavdar.bildersortierer.core.Journal;
import de.cavdar.bildersortierer.core.Namen;
import de.cavdar.bildersortierer.core.Ordner;
import de.cavdar.bildersortierer.core.Verschieben;
import de.cavdar.bildersortierer.core.Zusammenfuehren;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntConsumer;

/**
 * Zustand der App. Lebt so lange wie der Prozess, übersteht also Drehen und kurzes Verlassen.
 * Alles außer {@link Job#run()} läuft im Hauptthread.
 */
public final class Store {
    /** Arbeit im Hintergrund; das Ergebnis wird im Hauptthread übernommen. */
    public interface Job {
        Runnable run() throws Exception;
    }

    private static Store instance;

    public static Store get(Context c) {
        if (instance == null) instance = new Store(c.getApplicationContext());
        return instance;
    }

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final SharedPreferences prefs;
    private final SharedPreferences byHand;
    private Journal journal;

    public File root;
    public boolean sub;
    /** auch Ordner einlesen, deren Name mit einem Punkt beginnt */
    public boolean hidden;
    public int mode;
    /** Ähnlichkeit in Prozent, ab der Bilder als Duplikat gelten; 100 = nur identisch */
    public int threshold;
    public String names;
    public List<Bild> entries = new ArrayList<>();
    public List<Duplikate.Satz> dups;
    /** Vorschläge „nach Aussehen“, die auf Bestätigung warten */
    List<Gruppieren.Vorschlag> proposals;
    /** zweiter Ordner, wenn {@link #dups} aus einem Vergleich stammt, sonst null */
    public File compared;
    public File other;
    /** Zusammenführen: erster gewählter Ordner und die Vorschau, die auf Bestätigung wartet */
    public File mergeOne;
    public Zusammenfuehren.Plan merge;
    public boolean scanned;
    /** Einsortieren: die Quelle und die Vorschau, die auf Bestätigung wartet */
    File sortSource;
    public List<Einsortieren.Ziel> sorting;
    /** Neue Bilder einordnen: Hauptordner, seine Unterordner zur Auswahl, dann die Vorschau */
    File arrangeRoot;
    public List<Einordnen.Unterordner> arrangeFolders;
    public Einordnen.Plan arrangement;

    /** Ansicht: Reiter Duplikate; geöffnete Gruppe (null = Liste, "*" = alle, "" = ohne Zuordnung). */
    public boolean showDups;
    /** Startseite mit den Karten */
    public boolean home = true;
    public String current;
    /** Suche, Filter und Sortierung; nur die Sortierung bleibt über den Neustart */
    final Sicht view = new Sicht();
    public List<Bild> viewerList = new ArrayList<>();

    public boolean busy;
    public String busyText = "";
    public int done;
    public int total;
    public String message;
    public final AtomicBoolean stop = new AtomicBoolean();
    Job pending;
    Runnable listener;
    Runnable progressListener;

    private Store(Context app) {
        this.app = app;
        prefs = app.getSharedPreferences("einstellungen", Context.MODE_PRIVATE);
        byHand = app.getSharedPreferences("hand", Context.MODE_PRIVATE);
        String folder = prefs.getString("folder", null);
        root = folder == null ? null : new File(folder);
        String second = prefs.getString("other", null);
        other = second == null ? null : new File(second);
        sub = prefs.getBoolean("sub", false);
        view.order = Math.max(0, Math.min(Sicht.ORDERS.length - 1, prefs.getInt("order", 0)));
        hidden = prefs.getBoolean("hidden", false);
        mode = prefs.getInt("mode", Namen.AUTO);
        names = prefs.getString("names", "");
        threshold = prefs.getInt("threshold", 100);
        try {
            journal = new Journal(new File(app.getFilesDir(), "journal.txt"));
        } catch (IOException x) {
            message = "Das Rückgängig-Protokoll ist nicht lesbar: " + x.getMessage()
                    + "\nOhne Protokoll wird nichts verschoben.";
        }
    }

    public Journal.Batch lastBatch() {
        return journal == null ? null : journal.last();
    }

    private void changed() {
        if (listener != null) listener.run();
    }

    public void setFolder(File folder) {
        root = folder;
        prefs.edit().putString("folder", folder.getPath()).apply();
        view.showAll();
        current = null;
        showDups = false;
        home = false;
        scan();
    }

    String history() {
        return prefs.getString("verlauf", "");
    }

    /** Die jetzige Suche merken. */
    void remember() {
        String next = view.remember(history());
        if (!next.equals(history())) prefs.edit().putString("verlauf", next).apply();
    }

    void setOrder(int value) {
        view.order = value;
        prefs.edit().putInt("order", value).apply();
    }

    public void setSub(boolean value) {
        sub = value;
        prefs.edit().putBoolean("sub", value).apply();
        scan();
    }

    public void setHidden(boolean value) {
        hidden = value;
        prefs.edit().putBoolean("hidden", value).apply();
        scan();
    }

    public void setMode(int value) {
        mode = value;
        prefs.edit().putInt("mode", value).apply();
        regroup();
    }

    public void setThreshold(int value) {
        threshold = value;
        prefs.edit().putInt("threshold", value).apply();
        dups = null;
        compared = null;
        changed();
    }

    public void setNames(String value) {
        names = value;
        prefs.edit().putString("names", value).apply();
        regroup();
    }

    private void regroup() {
        Namen.regroup(entries, mode, names);
        changed();
    }

    public void assign(Collection<Bild> files, String group) {
        SharedPreferences.Editor edit = byHand.edit();
        for (Bild e : files) {
            e.group = group;
            e.manual = true;
            e.selected = false;
            edit.putString(e.file.getPath(), group);
        }
        edit.apply();
        changed();
    }

    private void restoreByHand(Bild e) {
        String group = byHand.getString(e.file.getPath(), null);
        if (group != null) {
            e.group = group;
            e.manual = true;
        }
    }

    private void start(Job job) {
        if (busy) return;
        busy = true;
        stop.set(false);
        busyText = "Wird vorbereitet";
        done = 0;
        total = 0;
        pending = job;
        try {
            app.startForegroundService(new Intent(app, JobService.class));
        } catch (RuntimeException x) {
            busy = false;
            pending = null;
            message = "Hintergrundarbeit lässt sich nicht starten: " + x.getMessage();
        }
        changed();
    }

    /** Aus dem Arbeitsthread. */
    private void progress(int i, int n, String text) {
        main.post(() -> {
            done = i;
            total = n;
            busyText = text;
            if (progressListener != null) progressListener.run();
        });
    }

    void finish(Runnable apply, Throwable error) {
        main.post(() -> {
            busy = false;
            if (apply != null) apply.run();
            if (error != null) message = "Fehler: " + error.getMessage();
            changed();
        });
    }

    public void scan() {
        if (root == null || busy) return;
        File folder = root;
        boolean withSub = sub, withHidden = hidden;
        entries = new ArrayList<>();
        dups = null;
        proposals = null;
        scanned = true;
        File volume = Speicher.rootOf(app, folder);
        start(() -> {
            progress(0, 0, "Ordner wird gelesen");
            List<Bild> found = Ordner.scan(folder, withSub, withHidden, volume, stop::get,
                    n -> progress(0, 0, n + " Bilder gefunden"));
            return () -> {
                for (Bild e : found) restoreByHand(e);
                entries = found;
                Namen.regroup(entries, mode, names);
                if (stop.get()) message = "Einlesen abgebrochen. Die Liste ist unvollständig.";
            };
        });
    }

    public List<Bild> live() {
        List<Bild> out = new ArrayList<>();
        for (Bild e : entries) if (!e.trashed) out.add(e);
        return out;
    }

    public void findDups() {
        if (busy) return;
        List<Bild> list = live();
        dups = null;
        compared = null;
        int min = threshold;
        start(() -> {
            List<String> errors = new ArrayList<>();
            IntConsumer step = i -> progress(i, list.size(), "Vergleichen: " + i + " von " + list.size());
            List<Duplikate.Satz> sets = min >= 100 ? Duplikate.find(list, stop::get, step, errors)
                    : Duplikate.similar(list, min, Fotos::print, stop::get, step, errors);
            return () -> {
                dups = sets;
                if (sets == null) message = "Suche abgebrochen.";
                else if (!errors.isEmpty()) message = "Nicht verglichen:\n" + String.join("\n", errors);
            };
        });
    }

    /** Sucht für die Bilder ohne Zuordnung nach dem Aussehen eine Gruppe; zugeordnet wird erst nach Rückfrage. */
    void suggest(int threshold) {
        if (busy) return;
        List<Bild> list = live();
        proposals = null;
        start(() -> {
            List<Gruppieren.Vorschlag> found = Gruppieren.suggest(list, threshold, Fotos::print, stop::get,
                    i -> progress(i, list.size(), "Ansehen: " + i + " von " + list.size()));
            return () -> {
                proposals = found;
                if (found == null) message = "Abgebrochen.";
                else if (found.isEmpty()) {
                    proposals = null;
                    message = "Keine Bilder gefunden, die sich zu mindestens " + threshold + " % ähneln.";
                }
            };
        });
    }

    /** Vergleicht den gewählten Ordner mit einem zweiten. */
    public void compare(File folder) {
        if (busy || root == null) return;
        try {
            if (Ordner.overlap(root, folder)) {
                message = "Diese beiden Ordner lassen sich nicht vergleichen: Sie sind derselbe Ordner, oder "
                        + "einer liegt im anderen.";
                changed();
                return;
            }
        } catch (IOException x) {
            message = "Ordner ist nicht lesbar: " + x.getMessage();
            changed();
            return;
        }
        other = folder;
        prefs.edit().putString("other", folder.getPath()).apply();
        List<Bild> list = live();
        boolean withSub = sub, withHidden = hidden;
        dups = null;
        compared = null;
        int min = threshold;
        File volume = Speicher.rootOf(app, folder);
        start(() -> {
            progress(0, 0, "Zweiter Ordner wird gelesen");
            List<Bild> two = Ordner.scan(folder, withSub, withHidden, volume, stop::get,
                    n -> progress(0, 0, n + " Bilder gefunden"));
            int total = list.size() + two.size();
            List<String> errors = new ArrayList<>();
            IntConsumer step = i -> progress(i, total, "Vergleichen: " + i + " von " + total);
            List<Duplikate.Satz> sets = stop.get() ? null
                    : min >= 100 ? Duplikate.across(list, two, stop::get, step, errors)
                    : Duplikate.similarAcross(list, two, min, Fotos::print, stop::get, step, errors);
            return () -> {
                dups = sets;
                compared = sets == null ? null : folder;
                if (sets == null) message = "Vergleich abgebrochen.";
                else if (!errors.isEmpty()) message = "Nicht verglichen:\n" + String.join("\n", errors);
            };
        });
    }

    public void planMerge(File one, File two) {
        if (busy || journal == null) return;
        merge = null;
        for (File folder : new File[]{one, two}) {
            if (Speicher.all(app).containsKey(folder)) {
                message = "Ein ganzer Speicher lässt sich nicht zusammenführen. Wähle bitte einen Ordner darauf.";
                changed();
                return;
            }
        }
        start(() -> {
            progress(0, 0, "Ordner werden verglichen");
            Zusammenfuehren.Plan plan = Zusammenfuehren.plan(one, two,
                    Environment.getExternalStorageDirectory(), stop::get,
                    i -> progress(0, 0, "Vergleichen: " + i + " Dateien"));
            return () -> {
                merge = plan;
                if (plan == null) message = "Abgebrochen.";
            };
        });
    }

    public void runMerge(Zusammenfuehren.Plan plan) {
        if (busy || journal == null) return;
        merge = null;
        List<Verschieben.Auftrag> jobs = plan.jobs;
        start(() -> {
            Verschieben.Ergebnis r = Verschieben.run(journal, plan.target, jobs, Dateien.RENAME, stop::get,
                    i -> progress(i, jobs.size(), "Zusammenführen: " + i + " von " + jobs.size()));
            mediaScan(r);
            return () -> {
                SharedPreferences.Editor edit = byHand.edit();
                for (Verschieben.Schritt s : r.moved) {
                    String group = byHand.getString(s.from.getPath(), null);
                    if (group != null) edit.remove(s.from.getPath()).putString(s.to.getPath(), group);
                }
                for (Verschieben.Schritt s : r.removed) edit.remove(s.from.getPath());
                edit.apply();
                report(r, "nach „" + plan.target.getName() + "“ verschoben", "Nicht verschoben");
                if (r.renamed > 0) message += "\nDavon umbenannt: " + r.renamed;
                if (!r.removed.isEmpty()) {
                    message += "\nDoppelte gelöscht (je eine Kopie liegt in „" + plan.target.getName()
                            + "“): " + r.removed.size();
                }
                dups = null;
                // zum neuen Ordner wechseln; gelesen wird er, sobald die App sichtbar ist
                if (!r.moved.isEmpty()) {
                    root = plan.target;
                    prefs.edit().putString("folder", root.getPath()).apply();
                    current = null;
                    entries = new ArrayList<>();
                    scanned = false;
                    message += "\n„" + root.getName() + "“ ist jetzt der gewählte Ordner.";
                }
            };
        });
    }

    public void arrange(File folder) {
        if (busy || journal == null) return;
        arrangeFolders = null;
        arrangement = null;
        start(() -> {
            progress(0, 0, "Unterordner werden gelesen");
            List<Einordnen.Unterordner> found = Einordnen.folders(folder, stop::get);
            return () -> {
                arrangeRoot = folder;
                arrangeFolders = found;
                if (stop.get()) {
                    arrangeFolders = null;
                    message = "Abgebrochen.";
                } else if (found.isEmpty()) {
                    arrangeFolders = null;
                    message = "In „" + folder.getName() + "“ gibt es keine Unterordner.";
                }
            };
        });
    }

    public void planArrange(List<File> groups, int threshold) {
        if (busy || journal == null) return;
        File folder = arrangeRoot;
        arrangeFolders = null;
        start(() -> {
            progress(0, 0, "Neue Bilder werden gesucht");
            Einordnen.Plan plan = Einordnen.plan(folder, groups, threshold, Fotos::print, stop::get,
                    i -> progress(0, 0, "Ansehen: " + i + " Bilder"));
            return () -> {
                arrangement = plan;
                if (plan == null) message = "Abgebrochen.";
                else if (plan.targets.isEmpty()) {
                    arrangement = null;
                    message = "Keine neuen Bilder gefunden, die in einen Gruppenordner passen."
                            + (plan.unmatched > 0 ? "\nOhne passenden Ordner: " + plan.unmatched : "");
                }
            };
        });
    }

    public void planSort(File source) {
        if (busy || journal == null) return;
        sorting = null;
        if (Speicher.all(app).containsKey(source)) {
            message = "Ein ganzer Speicher lässt sich nicht einsortieren. Wähle bitte einen Ordner darauf.";
            changed();
            return;
        }
        start(() -> {
            progress(0, 0, "Unterordner werden gelesen");
            List<Einsortieren.Ziel> found = Einsortieren.plan(source, stop::get);
            return () -> {
                sortSource = source;
                sorting = found;
                if (found == null) message = "Abgebrochen.";
                else if (found.isEmpty()) {
                    sorting = null;
                    message = "In „" + source.getName() + "“ gibt es keine Unterordner mit Bildern.";
                }
            };
        });
    }

    public void runSort(List<Einsortieren.Ziel> chosen) {
        if (busy || journal == null || chosen.isEmpty()) return;
        sorting = null;
        List<Verschieben.Auftrag> jobs = new ArrayList<>();
        java.util.Map<File, String> groups = new java.util.HashMap<>();
        for (Einsortieren.Ziel ziel : chosen) {
            jobs.addAll(ziel.jobs());
            for (Bild e : ziel.files) groups.put(e.file, ziel.group());
        }
        intoFolders(sortSource.getParentFile(), jobs, groups);
    }

    /** Verschiebt in Gruppenordner; {@code groups} nennt je Quelldatei die Gruppe. */
    public void intoFolders(File base, List<Verschieben.Auftrag> jobs, java.util.Map<File, String> groups) {
        if (busy || journal == null || jobs.isEmpty()) return;
        arrangement = null;
        start(() -> {
            Verschieben.Ergebnis r = Verschieben.run(journal, base, jobs, Dateien.RENAME, stop::get,
                    i -> progress(i, jobs.size(), "Einsortieren: " + i + " von " + jobs.size()));
            Verschieben.removeEmptied(base, r);
            mediaScan(r);
            return () -> {
                // die Bilder gehören zur Gruppe ihres Ordners; eine Zuordnung von Hand geht vor
                SharedPreferences.Editor edit = byHand.edit();
                for (Verschieben.Schritt s : r.moved) {
                    String group = byHand.getString(s.from.getPath(), groups.get(s.from));
                    edit.remove(s.from.getPath()).putString(s.to.getPath(), group);
                }
                for (Verschieben.Schritt s : r.removed) edit.remove(s.from.getPath());
                edit.apply();
                report(r, "einsortiert", "Nicht verschoben");
                if (r.renamed > 0) message += "\nDavon umbenannt: " + r.renamed;
                if (!r.removed.isEmpty()) {
                    StringBuilder names = new StringBuilder("\nSchon im Ziel vorhanden, Quelldatei gelöscht: "
                            + r.removed.size());
                    for (Verschieben.Schritt s : r.removed) {
                        names.append("\n• ").append(s.from.getName()).append(" (liegt in ")
                                .append(s.to.getParentFile().getName()).append(")");
                    }
                    message += names;
                }
                if (r.emptied > 0) message += "\nLeere Verzeichnisse gelöscht: " + r.emptied;
                // war der gewählte Ordner selbst leer geworden, gilt jetzt der übergeordnete
                if (root != null && !root.isDirectory()) {
                    root = base;
                    prefs.edit().putString("folder", root.getPath()).apply();
                }
                // die Liste neu lesen, sobald die App sichtbar ist
                if (!r.moved.isEmpty() || !r.removed.isEmpty()) {
                    current = null;
                    dups = null;
                    entries = new ArrayList<>();
                    scanned = false;
                }
            };
        });
    }

    public void move(List<Verschieben.Auftrag> jobs, boolean toTrash) {
        if (busy || journal == null || root == null) return;
        File target = root;
        start(() -> {
            Verschieben.Ergebnis r = Verschieben.run(journal, target, jobs, Dateien.RENAME, stop::get,
                    i -> progress(i, jobs.size(), "Verschieben: " + i + " von " + jobs.size()));
            mediaScan(r);
            return () -> {
                apply(r, toTrash);
                report(r, "verschoben", "Nicht verschoben");
            };
        });
    }

    /** Aus der Bildansicht: nach "_Papierkorb" im gewählten Ordner. */
    void trash(Bild e) {
        File base = e.second && compared != null ? compared : root;
        move(java.util.Collections.singletonList(new Verschieben.Auftrag(e, Ordner.PAPIERKORB, base)), true);
    }

    /** In einen beliebigen Ordner, aus der Bildansicht oder mit der Auswahl. */
    void moveTo(Collection<Bild> files, File dir) {
        List<Verschieben.Auftrag> jobs = new ArrayList<>();
        boolean leaves = false;
        for (Bild e : files) {
            if (dir.equals(e.file.getParentFile())) continue;
            // was den eingelesenen Ordner verlässt, gehört nicht mehr in die Liste
            leaves = !stays(e.second && compared != null ? compared : root, dir);
            jobs.add(Verschieben.Auftrag.direct(e, dir));
        }
        if (!jobs.isEmpty()) move(jobs, leaves);
    }

    void moveTo(Bild e, File dir) {
        moveTo(java.util.Collections.singletonList(e), dir);
    }

    /** Liegt der Ordner in dem, was beim Einlesen erfasst wird? */
    private boolean stays(File base, File dir) {
        return dir.equals(base) || (sub && Speicher.inside(base, dir)
                && (hidden || !dir.getPath().substring(base.getPath().length()).contains("/.")));
    }

    /** Kopiert in einen Ordner. Nichts wird überschrieben, die Originale bleiben. */
    void copyTo(List<Bild> files, File dir) {
        if (busy) return;
        start(() -> {
            List<Bild> from = new ArrayList<>();
            List<File> made = new ArrayList<>();
            List<String> errors = new ArrayList<>();
            int here = 0;
            int i = 0;
            for (Bild e : files) {
                if (stop.get()) break;
                progress(++i, files.size(), "Kopieren: " + i + " von " + files.size());
                if (dir.equals(e.file.getParentFile())) {
                    here++;
                    continue;
                }
                try {
                    File to = new File(dir, Dateien.freeName(dir, e.name()));
                    Dateien.copy(e.file, to, e.file.lastModified());
                    from.add(e);
                    made.add(to);
                } catch (IOException | RuntimeException x) {
                    errors.add(e.name() + ": " + x.getMessage());
                }
            }
            if (!made.isEmpty()) {
                String[] paths = new String[made.size()];
                for (int k = 0; k < paths.length; k++) paths[k] = made.get(k).getPath();
                MediaScannerConnection.scanFile(app, paths, null, null);
            }
            int skipped = here;
            boolean stopped = stop.get();
            return () -> {
                SharedPreferences.Editor edit = byHand.edit();
                for (int k = 0; k < made.size(); k++) {
                    Bild source = from.get(k);
                    source.selected = false;
                    if (source.manual) edit.putString(made.get(k).getPath(), source.group);
                    if (root == null || !stays(root, dir)) continue;
                    Bild copy = new Bild(made.get(k), relative(dir));
                    copy.group = source.group;
                    copy.manual = source.manual;
                    entries.add(copy);
                }
                edit.apply();
                StringBuilder s = new StringBuilder(made.size() + (made.size() == 1 ? " Bild" : " Bilder") + " kopiert.");
                if (skipped > 0) s.append("\nSchon in diesem Ordner: ").append(skipped);
                if (stopped) s.append("\nAbgebrochen, der Rest wurde nicht kopiert.");
                if (!errors.isEmpty()) s.append("\nNicht kopiert:\n").append(String.join("\n", errors));
                if (!made.isEmpty()) s.append("\nDie Originale sind unverändert. „Rückgängig“ betrifft Kopien nicht.");
                message = s.toString();
            };
        });
    }

    /** Eine neu gespeicherte Kopie neben {@code source} in die Liste aufnehmen. */
    Bild added(Bild source, File file) {
        Bild copy = new Bild(file, source.path);
        copy.second = source.second;
        copy.group = source.group;
        if (entries.contains(source)) entries.add(entries.indexOf(source) + 1, copy);
        if (source.manual) {
            copy.manual = true;
            byHand.edit().putString(file.getPath(), source.group).apply();
        }
        MediaScannerConnection.scanFile(app, new String[]{file.getPath()}, null, null);
        changed();
        return copy;
    }

    public void undo() {
        if (busy || lastBatch() == null) return;
        int n = lastBatch().ops.size();
        start(() -> {
            Verschieben.Ergebnis r = Verschieben.undo(journal, Dateien.RENAME, stop::get,
                    i -> progress(i, n, "Rückgängig: " + i + " von " + n));
            mediaScan(r);
            return () -> {
                apply(r, false);
                dups = null;
                Namen.regroup(entries, mode, names);
                report(r, "zurückverschoben", "Nicht möglich");
            };
        });
    }

    /** Liste und Handzuordnungen an die neuen Pfade anpassen. */
    private void apply(Verschieben.Ergebnis r, boolean toTrash) {
        SharedPreferences.Editor edit = byHand.edit();
        for (Verschieben.Schritt s : r.moved) {
            String group = s.copy ? null : byHand.getString(s.from.getPath(), null);
            if (group != null) edit.remove(s.from.getPath()).putString(s.to.getPath(), group);
        }
        edit.apply();
        for (Verschieben.Schritt s : r.moved) {
            Bild bild = s.bild;
            if (bild == null) {
                if (!s.copy) for (Bild e : entries) if (e.file.equals(s.from)) bild = e;
            }
            String path = relative(s.to.getParentFile());
            if (bild == null) { // Rückgängig nach Neustart: Bild taucht wieder auf
                if (path != null && (sub || path.isEmpty())) {
                    Bild back = new Bild(s.to, path);
                    restoreByHand(back);
                    entries.add(back);
                }
                continue;
            }
            bild.file = s.to;
            bild.path = path == null ? "" : path;
            bild.selected = false;
            bild.trashed = toTrash;
        }
    }

    /** Unterordner relativ zum gewählten Ordner, null wenn außerhalb. */
    private String relative(File dir) {
        if (root == null) return null;
        if (dir.equals(root)) return "";
        String prefix = root.getPath() + "/";
        return dir.getPath().startsWith(prefix) ? dir.getPath().substring(prefix.length()) : null;
    }

    private void mediaScan(Verschieben.Ergebnis r) {
        List<Verschieben.Schritt> steps = new ArrayList<>(r.moved);
        steps.addAll(r.removed);
        if (steps.isEmpty()) return;
        String[] paths = new String[steps.size() * 2];
        int i = 0;
        for (Verschieben.Schritt s : steps) {
            paths[i++] = s.from.getPath();
            paths[i++] = s.to.getPath();
        }
        MediaScannerConnection.scanFile(app, paths, null, null);
    }

    private void report(Verschieben.Ergebnis r, String verb, String failed) {
        int n = r.moved.size();
        boolean images = true; // beim Zusammenführen sind auch Videos und anderes dabei
        for (Verschieben.Schritt x : r.moved) images &= Ordner.isImage(x.to.getName());
        String noun = images ? (n == 1 ? " Bild " : " Bilder ") : (n == 1 ? " Datei " : " Dateien ");
        StringBuilder s = new StringBuilder(n + noun + verb + ".");
        if (r.stopped) s.append(" Abgebrochen, der Rest bleibt liegen.");
        if (!r.errors.isEmpty()) {
            s.append('\n').append(failed).append(" (").append(r.errors.size()).append("):\n")
                    .append(String.join("\n", r.errors));
        }
        message = s.toString();
    }
}
