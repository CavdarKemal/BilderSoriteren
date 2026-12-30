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
    }

    private static int rank(Bild e) {
        return (Ordner.isDone(e) ? 0 : 1000) + (COPY.matcher(e.name()).find() ? 500 : 0) + e.name().length();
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
