package de.cavdar.bildersortierer.core;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.regex.Pattern;

/** Erst nach Größe vorsortieren, dann Byte für Byte vergleichen. */
public final class Duplikate {
    private static final Pattern COPY = Pattern.compile("(?i)kopie|copy|\\(\\d+\\)");

    public static final class Satz {
        public final List<Bild> files;
        public final long size;
        public Bild keep;
        /** nur ähnlich, nicht identisch: entfernt wird dann ausschließlich, was von Hand markiert ist */
        public final boolean similar;
        public final Set<Bild> remove = new HashSet<>();

        Satz(List<Bild> files) {
            this(files, false);
        }

        Satz(List<Bild> files, boolean similar) {
            this.similar = similar;
            this.files = files;
            this.size = files.get(0).size;
            keep = files.get(0);
            for (Bild e : files) if (rank(e) < rank(keep)) keep = e;
        }

        /** Soll diese Datei beim Verschieben der überzähligen weg? */
        public boolean removes(Bild e) {
            return similar ? remove.contains(e) : e != keep;
        }

        /** Markiert die beste Datei aus Ordner 1 oder Ordner 2 zum Behalten. */
        public void keepSide(boolean second) {
            Bild best = null;
            for (Bild e : files) {
                if (e.second == second && !e.trashed && (best == null || rank(e) < rank(best))) best = e;
            }
            if (best != null) keep = best;
        }
    }

    private static int rank(Bild e) {
        return (Ordner.isDone(e) ? 0 : 1000) + (COPY.matcher(e.name()).find() ? 500 : 0) + e.name().length();
    }

    /**
     * Nur Bilder, die in beiden Ordnern vorkommen. Behalten wird zunächst die Datei aus Ordner 1.
     * Liefert null, wenn abgebrochen wurde.
     */
    public static List<Satz> across(List<Bild> one, List<Bild> two, BooleanSupplier stop, IntConsumer progress,
                                    List<String> errors) {
        List<Bild> all = new ArrayList<>(one);
        all.addAll(two);
        for (Bild e : two) e.second = true;
        List<Satz> sets = find(all, stop, progress, errors);
        if (sets == null) return null;
        return inBoth(sets);
    }

    /** Wie {@link #across}, aber für ähnliche Bilder. */
    public static List<Satz> similarAcross(List<Bild> one, List<Bild> two, int threshold,
                                           Function<Bild, Aehnlich.Abdruck> read, BooleanSupplier stop,
                                           IntConsumer progress, List<String> errors) {
        List<Bild> all = new ArrayList<>(one);
        all.addAll(two);
        for (Bild e : two) e.second = true;
        List<Satz> sets = similar(all, threshold, read, stop, progress, errors);
        return sets == null ? null : inBoth(sets);
    }

    private static List<Satz> inBoth(List<Satz> sets) {
        List<Satz> both = new ArrayList<>();
        for (Satz s : sets) {
            boolean first = false;
            boolean other = false;
            for (Bild e : s.files) {
                if (e.second) other = true;
                else first = true;
            }
            if (first && other) {
                if (!s.similar) s.keepSide(false);
                both.add(s);
            }
        }
        return both;
    }

    /**
     * Fasst Bilder zusammen, die sich zu mindestens {@code threshold} Prozent gleichen. Jedes Bild wird mit dem
     * größten seiner Gruppe verglichen, so entstehen keine Ketten. Sind alle einer Gruppe Byte für Byte gleich,
     * gilt sie als gewöhnlicher Duplikatsatz. {@code read} liefert null, wenn ein Bild nicht lesbar ist.
     * Liefert null, wenn abgebrochen wurde.
     */
    public static List<Satz> similar(List<Bild> entries, int threshold, Function<Bild, Aehnlich.Abdruck> read,
                                     BooleanSupplier stop, IntConsumer progress, List<String> errors) {
        Map<Bild, Aehnlich.Abdruck> prints = new LinkedHashMap<>();
        int i = 0;
        for (Bild e : entries) {
            if (stop.getAsBoolean()) return null;
            progress.accept(++i);
            Aehnlich.Abdruck print = read.apply(e);
            if (print == null) errors.add(e.name() + ": nicht lesbar");
            else prints.put(e, print);
        }
        List<Bild> order = new ArrayList<>(prints.keySet());
        order.sort((a, b) -> {
            int c = Long.compare(prints.get(b).pixels, prints.get(a).pixels);
            return c != 0 ? c : Long.compare(b.size, a.size);
        });
        List<List<Bild>> groups = new ArrayList<>();
        for (Bild e : order) {
            if (stop.getAsBoolean()) return null;
            List<Bild> found = null;
            for (List<Bild> g : groups) {
                if (Aehnlich.percent(prints.get(g.get(0)), prints.get(e)) >= threshold) {
                    found = g;
                    break;
                }
            }
            if (found == null) groups.add(found = new ArrayList<>());
            found.add(e);
        }
        List<Satz> sets = new ArrayList<>();
        for (List<Bild> g : groups) {
            if (g.size() < 2) continue;
            boolean identical = true;
            try {
                for (Bild e : g) identical &= e == g.get(0) || Dateien.sameBytes(g.get(0).file, e.file);
            } catch (IOException x) {
                errors.add(g.get(0).name() + ": " + x.getMessage());
                identical = false;
            }
            sets.add(new Satz(g, !identical));
        }
        return sets;
    }

    /** Liefert null, wenn abgebrochen wurde. */
    public static List<Satz> find(List<Bild> entries, BooleanSupplier stop, IntConsumer progress,
                                  List<String> errors) {
        Map<Long, List<Bild>> sizes = new LinkedHashMap<>();
        for (Bild e : entries) {
            if (e.file.isFile()) sizes.computeIfAbsent(e.file.length(), k -> new ArrayList<>()).add(e);
            else errors.add(e.name() + ": nicht lesbar");
        }
        List<Satz> sets = new ArrayList<>();
        int i = 0;
        for (List<Bild> same : sizes.values()) {
            List<List<Bild>> classes = new ArrayList<>();
            for (Bild e : same) {
                if (stop.getAsBoolean()) return null;
                progress.accept(++i);
                List<Bild> found = null;
                try {
                    if (same.size() > 1) {
                        for (List<Bild> c : classes) {
                            if (Dateien.sameBytes(c.get(0).file, e.file)) { found = c; break; }
                        }
                    }
                } catch (IOException x) {
                    errors.add(e.name() + ": " + x.getMessage());
                    continue;
                }
                if (found == null) classes.add(found = new ArrayList<>());
                found.add(e);
            }
            for (List<Bild> c : classes) if (c.size() > 1) sets.add(new Satz(c));
        }
        return sets;
    }

    private Duplikate() {}
}
