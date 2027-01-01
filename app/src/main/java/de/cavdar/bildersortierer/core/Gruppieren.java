package de.cavdar.bildersortierer.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.IntConsumer;

/**
 * Schlägt für Bilder ohne Zuordnung nach dem Aussehen eine Gruppe vor. Erkannt werden nur fast gleich
 * aussehende Bilder (Serien, bearbeitete Fassungen), keine Personen. Geändert wird hier nichts.
 */
public final class Gruppieren {
    public static final class Vorschlag {
        public final String group;
        /** die Gruppe gibt es noch nicht */
        public final boolean fresh;
        public final List<Bild> files = new ArrayList<>();

        Vorschlag(String group, boolean fresh) {
            this.group = group;
            this.fresh = fresh;
        }
    }

    /** Liefert null, wenn abgebrochen wurde. */
    public static List<Vorschlag> suggest(List<Bild> entries, int threshold, Function<Bild, Aehnlich.Abdruck> read,
                                          BooleanSupplier stop, IntConsumer progress) {
        Map<Bild, Aehnlich.Abdruck> prints = new LinkedHashMap<>();
        Set<String> names = new HashSet<>();
        int i = 0;
        for (Bild e : entries) {
            if (stop.getAsBoolean()) return null;
            progress.accept(++i);
            if (!e.group.isEmpty()) names.add(Namen.fold(e.group));
            Aehnlich.Abdruck print = read.apply(e);
            if (print != null) prints.put(e, print);
        }
        // 1. wer gleicht einem Bild aus einer vorhandenen Gruppe? Das ähnlichste entscheidet.
        Map<String, Vorschlag> join = new LinkedHashMap<>();
        List<Bild> rest = new ArrayList<>();
        for (Bild e : prints.keySet()) {
            if (stop.getAsBoolean()) return null;
            if (!e.group.isEmpty()) continue;
            String best = null;
            int most = threshold - 1;
            for (Map.Entry<Bild, Aehnlich.Abdruck> other : prints.entrySet()) {
                if (other.getKey().group.isEmpty()) continue;
                int percent = Aehnlich.percent(prints.get(e), other.getValue());
                if (percent > most) {
                    most = percent;
                    best = other.getKey().group;
                }
            }
            if (best == null) rest.add(e);
            else join.computeIfAbsent(best, g -> new Vorschlag(g, false)).files.add(e);
        }
        // 2. der Rest untereinander, jeweils mit dem ersten verglichen, so entstehen keine Ketten
        List<List<Bild>> groups = new ArrayList<>();
        for (Bild e : rest) {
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
        List<Vorschlag> out = new ArrayList<>(join.values());
        int n = 0;
        for (List<Bild> g : groups) {
            if (g.size() < 2) continue;
            String name;
            do {
                name = "Ähnlich " + ++n;
            } while (names.contains(Namen.fold(name)));
            Vorschlag v = new Vorschlag(name, true);
            v.files.addAll(g);
            out.add(v);
        }
        return out;
    }

    private Gruppieren() {}
}
