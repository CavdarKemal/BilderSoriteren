package de.cavdar.bildersortierer.core;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.IntConsumer;

/**
 * Neue Bilder in vorhandene Gruppenordner einordnen. Quellen sind die Bilder direkt im Hauptordner und in den
 * Unterordnern, die keine Gruppe sind. Hier wird nur geplant, verschoben wird mit {@link Verschieben}.
 */
public final class Einordnen {
    public static final class Unterordner {
        public final File dir;
        /** Vorschlag: enthält Bilder, die den Ordnernamen tragen */
        public final boolean group;

        private Unterordner(File dir, boolean group) {
            this.dir = dir;
            this.group = group;
        }
    }

    public static final class Treffer {
        public final Bild bild;
        /** nach dem Aussehen zugeordnet, nicht nach dem Namen */
        public final boolean byLook;
        /** liegt inhaltsgleich schon im Ziel: die Quelldatei wird gelöscht */
        public final boolean same;

        private Treffer(Bild bild, boolean byLook, boolean same) {
            this.bild = bild;
            this.byLook = byLook;
            this.same = same;
        }

        /** Gleicher Inhalt: löschen; gleicher Name, anderer Inhalt: umbenennen. */
        public Verschieben.Auftrag job(File dir) {
            return Verschieben.Auftrag.merge(bild, dir.getParentFile(), dir.getName());
        }
    }

    public static final class Ziel {
        public final File dir;
        public final List<Treffer> files = new ArrayList<>();

        private Ziel(File dir) {
            this.dir = dir;
        }
    }

    public static final class Plan {
        public final List<Ziel> targets = new ArrayList<>();
        /** Bilder, die zu keinem oder zu mehreren Ordnern passen und liegen bleiben */
        public int unmatched;
    }

    public static List<Unterordner> folders(File root, BooleanSupplier stop) throws IOException {
        File[] files = root.listFiles();
        if (files == null) throw new IOException("Ordner ist nicht lesbar: " + root);
        Arrays.sort(files);
        List<Unterordner> out = new ArrayList<>();
        for (File f : files) {
            String name = f.getName();
            if (!f.isDirectory() || Files.isSymbolicLink(f.toPath()) || name.startsWith(".")
                    || name.equals(Ordner.TRASH) || name.equals(Ordner.PAPIERKORB)) continue;
            if (stop.getAsBoolean()) break;
            boolean group = false;
            for (Bild e : Ordner.scan(f, false, null, stop, n -> {})) group |= contains(words(e.name()), words(name));
            out.add(new Unterordner(f, group));
        }
        return out;
    }

    /**
     * @param threshold Ähnlichkeit in Prozent für Bilder ohne passenden Namen, 0 = nur nach dem Namen
     * @return null, wenn abgebrochen wurde
     */
    public static Plan plan(File root, List<File> groups, int threshold, Function<Bild, Aehnlich.Abdruck> read,
                            BooleanSupplier stop, IntConsumer progress) throws IOException {
        List<Bild> sources = new ArrayList<>(Ordner.scan(root, false, null, stop, n -> {}));
        for (Unterordner u : folders(root, stop)) {
            if (!groups.contains(u.dir)) sources.addAll(Ordner.scan(u.dir, true, null, stop, n -> {}));
        }
        Map<File, Ziel> targets = new LinkedHashMap<>();
        List<Bild> rest = new ArrayList<>();
        Plan plan = new Plan();
        for (Bild e : sources) {
            if (stop.getAsBoolean()) return null;
            // der längste passende Ordnername gewinnt ("anna maria" vor "anna"), bei Gleichstand keiner
            File best = null;
            int length = 0;
            boolean tie = false;
            List<String> name = words(e.name());
            for (File dir : groups) {
                List<String> want = words(dir.getName());
                if (!contains(name, want)) continue;
                if (want.size() > length) {
                    best = dir;
                    length = want.size();
                    tie = false;
                } else if (want.size() == length) {
                    tie = true;
                }
            }
            if (tie) plan.unmatched++;
            else if (best != null) add(targets, best, e, false);
            else rest.add(e);
        }
        if (threshold > 0 && !rest.isEmpty() && !groups.isEmpty()) {
            List<Bild> all = new ArrayList<>(rest);
            Map<String, File> byName = new LinkedHashMap<>();
            for (File dir : groups) {
                byName.put(dir.getName(), dir);
                for (Bild e : Ordner.scan(dir, true, null, stop, n -> {})) {
                    e.group = dir.getName();
                    all.add(e);
                }
            }
            List<Gruppieren.Vorschlag> found = Gruppieren.suggest(all, threshold, read, stop, progress);
            if (found == null) return null;
            for (Gruppieren.Vorschlag v : found) {
                if (v.fresh) continue;
                for (Bild e : v.files) {
                    add(targets, byName.get(v.group), e, true);
                    rest.remove(e);
                }
            }
        }
        plan.unmatched += rest.size();
        plan.targets.addAll(targets.values());
        return stop.getAsBoolean() ? null : plan;
    }

    private static void add(Map<File, Ziel> targets, File dir, Bild e, boolean byLook) throws IOException {
        boolean same = Zusammenfuehren.findSame(dir, e.file) != null;
        targets.computeIfAbsent(dir, Ziel::new).files.add(new Treffer(e, byLook, same));
    }

    /** Wörter eines Datei- oder Ordnernamens ohne Endung, Zahlen und Zeichen trennen. */
    private static List<String> words(String name) {
        int dot = name.lastIndexOf('.');
        if (dot > 0 && Ordner.isImage(name)) name = name.substring(0, dot);
        List<String> out = new ArrayList<>();
        for (String w : Namen.fold(name).split("[^\\p{L}]+")) if (!w.isEmpty()) out.add(w);
        return out;
    }

    private static boolean contains(List<String> all, List<String> part) {
        return !part.isEmpty() && java.util.Collections.indexOfSubList(all, part) >= 0;
    }

    private Einordnen() {}
}
