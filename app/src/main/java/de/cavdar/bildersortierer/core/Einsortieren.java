package de.cavdar.bildersortierer.core;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Unterordner eine Ebene höher einsortieren: die Bilder aus "brautfotos/anna" kommen nach "anna" neben
 * "brautfotos". Hier wird nur geplant, verschoben wird mit {@link Verschieben}.
 */
public final class Einsortieren {
    public static final class Ziel {
        /** Name des Unterordners in der Quelle, z. B. "anna" */
        public final String name;
        /** Zielordner neben der Quelle, vorhanden (auch andere Schreibweise) oder noch anzulegen */
        public final File dir;
        public final boolean fresh;
        /** Bilder; {@link Bild#path} ist der Rest unterhalb des Unterordners */
        public final List<Bild> files;

        private Ziel(String name, File dir, List<Bild> files) {
            this.name = name;
            this.dir = dir;
            this.fresh = !dir.isDirectory();
            this.files = files;
        }

        /** Gruppenname, unter dem die Bilder geführt werden: "anna maria" wird "Anna Maria". */
        public String group() {
            return groupName(dir.getName());
        }

        /** Aufträge in den Zielordner. Gleiche Namen werden umbenannt, nie gelöscht oder überschrieben. */
        public List<Verschieben.Auftrag> jobs() {
            List<Verschieben.Auftrag> out = new ArrayList<>();
            for (Bild e : files) {
                out.add(Verschieben.Auftrag.into(e, dir.getParentFile(),
                        e.path.isEmpty() ? dir.getName() : dir.getName() + "/" + e.path));
            }
            return out;
        }
    }

    public static String groupName(String folder) {
        StringBuilder s = new StringBuilder(folder);
        for (int i = 0; i < s.length(); i++) {
            if (i == 0 || s.charAt(i - 1) == ' ') s.setCharAt(i, Character.toUpperCase(s.charAt(i)));
        }
        return s.toString();
    }

    /**
     * Je Unterordner von {@code source} mit Bildern ein Ziel. Versteckte Ordner und die Ordner der App
     * ("_Duplikate", "_Papierkorb") bleiben außen vor, Bilder direkt in {@code source} auch.
     */
    public static List<Ziel> plan(File source, BooleanSupplier stop) throws IOException {
        File parent = source.getCanonicalFile().getParentFile();
        File[] folders = source.listFiles();
        if (parent == null || folders == null) throw new IOException("Ordner ist nicht lesbar: " + source);
        Arrays.sort(folders);
        List<Ziel> out = new ArrayList<>();
        for (File folder : folders) {
            String name = folder.getName();
            if (!folder.isDirectory() || Files.isSymbolicLink(folder.toPath()) || name.startsWith(".")
                    || name.equals(Ordner.TRASH) || name.equals(Ordner.PAPIERKORB)) continue;
            File dir = Zusammenfuehren.child(parent, name);
            // "brautfotos/brautfotos" hätte die Quelle selbst zum Ziel
            if (dir.getCanonicalFile().equals(source.getCanonicalFile())) continue;
            List<Bild> files = new ArrayList<>();
            for (Bild e : Ordner.scan(folder, true, false, null, stop, n -> {})) files.add(e);
            if (stop.getAsBoolean()) return null;
            if (!files.isEmpty()) out.add(new Ziel(name, dir, files));
        }
        return out;
    }

    private Einsortieren() {}
}
