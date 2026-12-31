package de.cavdar.bildersortierer.core;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.regex.Pattern;

/** Einlesen und Benennen von Ordnern. */
public final class Ordner {
    public static final String TRASH = "_Duplikate";
    /** dorthin "löscht" die Bildansicht; geleert wird er nur von Hand */
    public static final String PAPIERKORB = "_Papierkorb";
    private static final Pattern IMAGE = Pattern.compile("(?i).*\\.(jpe?g|jfif|png|gif|webp|avif|bmp|heic|heif)$");
    private static final Pattern BAD = Pattern.compile("[\\\\/:*?\"<>|\\x00-\\x1f]");
    private static final Pattern TAIL = Pattern.compile("[. ]+$");
    private static final Pattern RESERVED = Pattern.compile("(?i)con|prn|aux|nul|com\\d|lpt\\d");

    public static boolean isImage(String name) {
        return IMAGE.matcher(name).matches();
    }

    public static String folderName(String label) {
        String s = TAIL.matcher(BAD.matcher(label).replaceAll("_")).replaceAll("").trim();
        if (s.isEmpty()) s = "_";
        if (s.startsWith(".")) s = "_" + s; // sonst wäre der Ordner versteckt
        return RESERVED.matcher(s).matches() ? s + "_" : s;
    }

    /** Liegt das Bild schon im Ordner seiner Gruppe? */
    public static boolean isDone(Bild e) {
        return !e.group.isEmpty() && !e.path.contains("/")
                && Namen.fold(e.path).equals(Namen.fold(folderName(e.group)));
    }

    /**
     * Liest alle Bilder ein. Versteckte Dateien, versteckte Ordner (außer mit {@code hidden}), Verknüpfungen auf Ordner, "_Duplikate" und "_Papierkorb" im gewählten
     * Ordner und der Systemordner "Android" im Speicher-Stamm werden übersprungen.
     */
    public static List<Bild> scan(File root, boolean sub, File storage, BooleanSupplier stop,
                                  IntConsumer found) throws IOException {
        return scan(root, sub, false, storage, stop, found);
    }

    public static List<Bild> scan(File root, boolean sub, boolean hidden, File storage, BooleanSupplier stop,
                                  IntConsumer found) throws IOException {
        if (root.list() == null) throw new IOException("Ordner ist nicht lesbar: " + root);
        List<Bild> out = new ArrayList<>();
        walk(root, "", sub, hidden, root.equals(storage), stop, found, out);
        return out;
    }

    private static void walk(File dir, String path, boolean sub, boolean hidden, boolean atStorage, BooleanSupplier stop,
                             IntConsumer found, List<Bild> out) {
        File[] files = dir.listFiles();
        if (files == null) return;
        Arrays.sort(files);
        for (File f : files) {
            if (stop.getAsBoolean()) return;
            String name = f.getName();
            boolean dot = name.startsWith(".");
            if (f.isFile()) {
                if (!dot && isImage(name)) { // versteckte Dateien nie: z. B. ".trashed-…" aus der Galerie

                    out.add(new Bild(f, path));
                    if (out.size() % 25 == 0) found.accept(out.size());
                }
            } else if (sub && (hidden || !dot) && f.isDirectory() && !Files.isSymbolicLink(f.toPath())) {
                if (path.isEmpty() && (name.equals(TRASH) || name.equals(PAPIERKORB) || (atStorage && name.equals("Android")))) continue;
                walk(f, path.isEmpty() ? name : path + "/" + name, sub, hidden, atStorage, stop, found, out);
            }
        }
    }

    /** Gleicher Ordner oder einer liegt im anderen? Dann würde eine Datei mit sich selbst verglichen. */
    public static boolean overlap(File a, File b) throws IOException {
        String x = a.getCanonicalPath() + "/";
        String y = b.getCanonicalPath() + "/";
        return x.startsWith(y) || y.startsWith(x);
    }

    /** Vorhandener passender Unterordner (auch andere Schreibweise), sonst der neue, noch nicht angelegte. */
    public static File targetDir(File root, String label) {
        String want = folderName(label);
        File exact = new File(root, want);
        if (exact.isDirectory()) return exact;
        File[] files = root.listFiles();
        if (files != null) {
            Arrays.sort(files);
            for (File f : files) {
                if (f.isDirectory() && Namen.fold(f.getName()).equals(Namen.fold(want))) return f;
            }
        }
        return exact;
    }

    private Ordner() {}
}
