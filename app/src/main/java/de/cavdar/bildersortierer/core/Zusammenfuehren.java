package de.cavdar.bildersortierer.core;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/** Zwei Ordner zusammenführen: Bilder der Quelle wandern mit ihren Unterordnern ins Ziel. */
public final class Zusammenfuehren {
    public static final class Plan {
        public File source;
        public File target;
        public final List<Verschieben.Auftrag> jobs = new ArrayList<>();
        /** davon bekommen wegen gleichen Namens einen neuen */
        public int renamed;
        /** im Ziel schon inhaltsgleich vorhanden, bleiben in der Quelle */
        public int identical;
        public final List<String> errors = new ArrayList<>();
    }

    /** Sieht nur nach, was passieren würde. Liefert null, wenn abgebrochen wurde. */
    public static Plan plan(File source, File target, File storage, BooleanSupplier stop, IntConsumer progress)
            throws IOException {
        if (Ordner.overlap(source, target)) {
            throw new IOException("Quelle und Ziel sind derselbe Ordner, oder einer liegt im anderen.");
        }
        if (!target.isDirectory()) throw new IOException("Zielordner fehlt: " + target);
        Plan plan = new Plan();
        plan.source = source;
        plan.target = target;
        List<Bild> files = Ordner.scan(source, true, storage, stop, n -> {});
        int i = 0;
        for (Bild e : files) {
            if (stop.getAsBoolean()) return null;
            progress.accept(++i);
            File dir = resolve(target, e.path);
            try {
                if (findSame(dir, e.file) != null) {
                    plan.identical++;
                    continue;
                }
            } catch (IOException x) {
                plan.errors.add(e.name() + ": " + x.getMessage());
                continue;
            }
            if (!Dateien.freeName(dir, e.name()).equals(e.name())) plan.renamed++;
            plan.jobs.add(Verschieben.Auftrag.merge(e, target, e.path));
        }
        return stop.getAsBoolean() ? null : plan;
    }

    /** Unterordner im Ziel; vorhandene werden auch bei anderer Schreibweise benutzt. */
    static File resolve(File target, String path) {
        File dir = target;
        if (path.isEmpty()) return dir;
        for (String part : path.split("/")) dir = child(dir, part);
        return dir;
    }

    static File child(File dir, String name) {
        File exact = new File(dir, name);
        if (exact.isDirectory()) return exact;
        File[] files = dir.listFiles();
        if (files != null) {
            Arrays.sort(files);
            for (File f : files) {
                if (f.isDirectory() && Namen.fold(f.getName()).equals(Namen.fold(name))) return f;
            }
        }
        return exact;
    }

    /**
     * Inhaltsgleiche Datei im Ordner unter demselben Namen oder unter "Name (2)", "Name (3)" …,
     * sonst null.
     */
    static File findSame(File dir, File file) throws IOException {
        String[] names = dir.list();
        if (names == null) return null;
        String name = file.getName().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        String stem = dot < 0 ? name : name.substring(0, dot);
        String ext = dot < 0 ? "" : name.substring(dot);
        for (String other : names) {
            String o = other.toLowerCase(Locale.ROOT);
            boolean candidate = o.equals(name);
            if (!candidate && o.startsWith(stem + " (") && o.endsWith(")" + ext)) {
                candidate = isNumber(o.substring(stem.length() + 2, o.length() - ext.length() - 1));
            }
            File f = new File(dir, other);
            if (candidate && f.isFile() && Dateien.sameBytes(file, f)) return f;
        }
        return null;
    }

    private static boolean isNumber(String s) {
        for (int i = 0; i < s.length(); i++) if (!Character.isDigit(s.charAt(i))) return false;
        return !s.isEmpty();
    }

    private Zusammenfuehren() {}
}
