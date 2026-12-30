package de.cavdar.bildersortierer.core;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/** Zwei Ordner zusammenführen: alle Dateien beider wandern mit ihren Unterordnern in einen neuen Ordner. */
public final class Zusammenfuehren {
    public static final String NAME = "Merged";

    public static final class Plan {
        public File one;
        public File two;
        /** wird erst beim Ausführen angelegt */
        public File target;
        public final List<Verschieben.Auftrag> jobs = new ArrayList<>();
        public int fromOne;
        public int fromTwo;
        /** davon bekommen wegen gleichen Namens einen neuen */
        public int renamed;
        /** gleicher Name und Inhalt wie eine schon eingeplante Datei, davon bleibt nur eine, die zweite wird gelöscht */
        public int identical;
        /** Dateien, die in den alten Ordnern bleiben: versteckte und nicht lesbare */
        public int staying;
        public final List<String> errors = new ArrayList<>();
    }

    /** "Merged" neben dem ersten Ordner; gibt es den schon, "Merged (2)" usw. */
    static File newTarget(File one) throws IOException {
        File parent = one.getCanonicalFile().getParentFile();
        if (parent == null) throw new IOException("Neben diesem Ordner lässt sich nichts anlegen.");
        File parentAsGiven = one.getParentFile() == null ? parent : one.getParentFile();
        return new File(parentAsGiven, Dateien.freeName(parentAsGiven, NAME));
    }

    /** Sieht nur nach, was passieren würde. Liefert null, wenn abgebrochen wurde. */
    public static Plan plan(File one, File two, File storage, BooleanSupplier stop, IntConsumer progress)
            throws IOException {
        if (Ordner.overlap(one, two)) {
            throw new IOException("Das ist derselbe Ordner, oder einer liegt im anderen.");
        }
        if (one.equals(storage) || two.equals(storage)) {
            throw new IOException("Der ganze interne Speicher lässt sich nicht zusammenführen.");
        }
        Plan plan = new Plan();
        plan.one = one;
        plan.two = two;
        plan.target = newTarget(one);
        if (one.list() == null || two.list() == null) throw new IOException("Ordner ist nicht lesbar.");
        // was nach dem Verschieben in welchem Unterordner unter welchem Namen läge
        Map<String, Map<String, File>> planned = new HashMap<>();
        int i = 0;
        for (File source : new File[]{one, two}) {
            for (Bild e : all(source, "", new ArrayList<>())) {
                if (stop.getAsBoolean()) return null;
                progress.accept(++i);
                Map<String, File> dir = planned.computeIfAbsent(Namen.fold(e.path), k -> new HashMap<>());
                String name = e.name().toLowerCase(Locale.ROOT);
                try {
                    boolean same = false;
                    for (Map.Entry<String, File> other : dir.entrySet()) {
                        if (variant(other.getKey(), name) && Dateien.sameBytes(other.getValue(), e.file)) {
                            same = true;
                            break;
                        }
                    }
                    if (same) {
                        plan.identical++;
                        plan.jobs.add(Verschieben.Auftrag.merge(e, plan.target, e.path));
                        continue;
                    }
                } catch (IOException x) {
                    plan.errors.add(e.name() + ": " + x.getMessage());
                    continue;
                }
                String free = name;
                int dot = name.lastIndexOf('.');
                for (int n = 2; dir.containsKey(free); n++) {
                    free = dot < 0 ? name + " (" + n + ")" : name.substring(0, dot) + " (" + n + ")" + name.substring(dot);
                }
                if (!free.equals(name)) plan.renamed++;
                dir.put(free, e.file);
                if (source == one) plan.fromOne++;
                else plan.fromTwo++;
                plan.jobs.add(Verschieben.Auftrag.merge(e, plan.target, e.path));
            }
        }
        plan.staying = Math.max(0, count(one) + count(two) - plan.jobs.size());
        return stop.getAsBoolean() ? null : plan;
    }

    /**
     * Alle Dateien samt Unterordnern, auch aus "_Duplikate". Versteckte bleiben, wo sie sind: eine
     * mitgenommene ".nomedia" würde sonst den ganzen neuen Ordner vor der Galerie verstecken.
     */
    private static List<Bild> all(File dir, String path, List<Bild> out) {
        File[] files = dir.listFiles();
        if (files == null) return out;
        Arrays.sort(files);
        for (File f : files) {
            String name = f.getName();
            if (name.startsWith(".")) continue;
            if (f.isFile()) out.add(new Bild(f, path));
            else if (f.isDirectory() && !Files.isSymbolicLink(f.toPath())) {
                all(f, path.isEmpty() ? name : path + "/" + name, out);
            }
        }
        return out;
    }

    private static int count(File dir) {
        File[] files = dir.listFiles();
        int n = 0;
        if (files != null) {
            for (File f : files) {
                if (f.isFile()) n++;
                else if (f.isDirectory() && !Files.isSymbolicLink(f.toPath())) n += count(f);
            }
        }
        return n;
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

    /** Ist {@code other} derselbe Name oder "Name (2)", "Name (3)" …? Beide in Kleinbuchstaben. */
    private static boolean variant(String other, String name) {
        if (other.equals(name)) return true;
        int dot = name.lastIndexOf('.');
        String stem = dot < 0 ? name : name.substring(0, dot);
        String ext = dot < 0 ? "" : name.substring(dot);
        return other.startsWith(stem + " (") && other.endsWith(")" + ext)
                && isNumber(other.substring(stem.length() + 2, other.length() - ext.length() - 1));
    }

    /** Inhaltsgleiche Datei im Ordner unter demselben Namen oder einer Nummer-Fassung, sonst null. */
    static File findSame(File dir, File file) throws IOException {
        String[] names = dir.list();
        if (names == null) return null;
        String name = file.getName().toLowerCase(Locale.ROOT);
        for (String other : names) {
            File f = new File(dir, other);
            if (variant(other.toLowerCase(Locale.ROOT), name) && f.isFile() && Dateien.sameBytes(file, f)) return f;
        }
        return null;
    }

    private static boolean isNumber(String s) {
        for (int i = 0; i < s.length(); i++) if (!Character.isDigit(s.charAt(i))) return false;
        return !s.isEmpty();
    }

    private Zusammenfuehren() {}
}
