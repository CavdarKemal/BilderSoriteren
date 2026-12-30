package de.cavdar.bildersortierer.core;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.regex.Pattern;

/** Erst nach Größe vorsortieren, dann Byte für Byte vergleichen. */
public final class Duplikate {
    private static final Pattern COPY = Pattern.compile("(?i)kopie|copy|\\(\\d+\\)");

    public static final class Satz {
        public final List<Bild> files;
        public final long size;
        public Bild keep;

        Satz(List<Bild> files) {
            this.files = files;
            this.size = files.get(0).size;
            keep = files.get(0);
            for (Bild e : files) if (rank(e) < rank(keep)) keep = e;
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
        List<Satz> both = new ArrayList<>();
        for (Satz s : sets) {
            boolean first = false;
            boolean other = false;
            for (Bild e : s.files) {
                if (e.second) other = true;
                else first = true;
            }
            if (first && other) {
                s.keepSide(false);
                both.add(s);
            }
        }
        return both;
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
