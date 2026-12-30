package de.cavdar.bildersortierer.core;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Byte-Vergleich, Kopieren und Verschieben. Es wird nie überschrieben. */
public final class Dateien {
    /** Austauschbar, damit Tests den Weg über die Kopie erzwingen können. */
    public interface Renamer {
        boolean rename(File from, File to);
    }

    public static final Renamer RENAME = File::renameTo;

    private static final Pattern NAME = Pattern.compile("(?s)^(.*?)(\\.[^.]+)?$");

    public static boolean sameBytes(File a, File b) throws IOException {
        if (a.length() != b.length()) return false;
        byte[] x = new byte[1 << 16];
        byte[] y = new byte[1 << 16];
        try (InputStream in = new FileInputStream(a); InputStream other = new FileInputStream(b)) {
            while (true) {
                int n = fill(in, x);
                int m = fill(other, y);
                if (n != m) return false;
                // Arrays.equals mit Bereich gibt es erst ab Android 13
                for (int i = 0; i < n; i++) if (x[i] != y[i]) return false;
                if (n < x.length) return true;
            }
        }
    }

    private static int fill(InputStream in, byte[] buf) throws IOException {
        int n = 0;
        while (n < buf.length) {
            int r = in.read(buf, n, buf.length - n);
            if (r < 0) break;
            n += r;
        }
        return n;
    }

    /** Freier Name im Zielordner: "x.jpg", "x (2).jpg", … Groß-/Kleinschreibung zählt wie auf dem Handy nicht. */
    public static String freeName(File dir, String name) {
        Set<String> taken = new HashSet<>();
        String[] list = dir.list();
        if (list != null) for (String s : list) taken.add(s.toLowerCase(Locale.ROOT));
        Matcher m = NAME.matcher(name);
        if (!m.matches()) return name;
        String ext = m.group(2) == null ? "" : m.group(2);
        String n = name;
        for (int i = 2; taken.contains(n.toLowerCase(Locale.ROOT)) || new File(dir, n).exists(); i++) {
            n = m.group(1) + " (" + i + ")" + ext;
        }
        return n;
    }

    /**
     * Verschiebt nach {@code to}, das noch nicht existieren darf. Erst rename (erhält Datum und EXIF);
     * sonst exklusiv anlegen, kopieren, Byte für Byte prüfen, Datum setzen und erst dann das Original entfernen.
     */
    public static void move(File from, File to, Renamer renamer) throws IOException {
        if (!from.isFile()) throw new IOException("Datei ist nicht mehr da");
        if (to.exists()) throw new IOException("Ziel existiert schon");
        if (renamer.rename(from, to)) return;
        copy(from, to, from.lastModified());
        if (!from.delete()) {
            to.delete(); // die eben selbst angelegte Kopie, das Original ist ja noch da
            throw new IOException("Original lässt sich nicht entfernen");
        }
    }

    /** Legt {@code to} neu an, kopiert, prüft Byte für Byte und setzt das Datum. */
    public static void copy(File from, File to, long modified) throws IOException {
        if (!to.createNewFile()) throw new IOException("Ziel existiert schon");
        boolean done = false;
        try {
            try (InputStream in = new FileInputStream(from); FileOutputStream out = new FileOutputStream(to)) {
                byte[] buf = new byte[1 << 16];
                for (int n; (n = in.read(buf)) >= 0; ) out.write(buf, 0, n);
                out.getFD().sync();
            }
            if (!sameBytes(from, to)) throw new IOException("Kopie stimmt nicht überein");
            if (!to.setLastModified(modified)) throw new IOException("Datum lässt sich nicht setzen");
            done = true;
        } finally {
            if (!done) to.delete();
        }
    }

    private Dateien() {}
}
