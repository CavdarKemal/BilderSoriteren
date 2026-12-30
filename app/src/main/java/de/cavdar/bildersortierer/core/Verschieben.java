package de.cavdar.bildersortierer.core;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/** Verschieben und Rückgängig mit Protokoll. Fehler einzelner Dateien werden gesammelt. */
public final class Verschieben {
    public static final class Auftrag {
        final Bild bild;
        final String label;

        /** Ordner, in dem der Zielordner liegt; null = der gewählte Ordner */
        final File root;

        public Auftrag(Bild bild, String label) {
            this(bild, label, null);
        }

        public Auftrag(Bild bild, String label, File root) {
            this.bild = bild;
            this.label = label;
            this.root = root;
        }
    }

    public static final class Schritt {
        public final File from;
        public final File to;
        /** null bei Rückgängig */
        public final Bild bild;

        Schritt(Bild bild, File from, File to) {
            this.bild = bild;
            this.from = from;
            this.to = to;
        }
    }

    public static final class Ergebnis {
        public final List<Schritt> moved = new ArrayList<>();
        public final List<String> errors = new ArrayList<>();
        public boolean stopped;
    }

    public static Ergebnis run(Journal journal, File root, List<Auftrag> jobs, Dateien.Renamer renamer,
                               BooleanSupplier stop, IntConsumer progress) {
        Ergebnis result = new Ergebnis();
        Journal.Batch batch = journal.begin();
        Map<String, File> dirs = new HashMap<>();
        int i = 0;
        for (Auftrag job : jobs) {
            if (stop.getAsBoolean()) { result.stopped = true; break; }
            progress.accept(++i);
            File from = job.bild.file;
            try {
                File base = job.root == null ? root : job.root;
                String key = base.getPath() + "/" + job.label;
                File dir = dirs.get(key);
                if (dir == null) {
                    dir = Ordner.targetDir(base, job.label);
                    if (!dir.isDirectory()) {
                        journal.madeDir(batch, dir);
                        if (!dir.mkdir()) throw new IOException("Ordner lässt sich nicht anlegen: " + dir.getName());
                    }
                    dirs.put(key, dir);
                }
                if (dir.equals(from.getParentFile())) continue;
                File to = new File(dir, Dateien.freeName(dir, from.getName()));
                Journal.Op op = journal.intend(batch, from, to);
                try {
                    Dateien.move(from, to, renamer);
                } catch (IOException | RuntimeException x) {
                    journal.drop(batch, op);
                    throw x;
                }
                result.moved.add(new Schritt(job.bild, from, to));
            } catch (IOException | RuntimeException x) {
                result.errors.add(from.getName() + ": " + x.getMessage());
            }
        }
        try {
            if (batch.ops.isEmpty()) {
                for (File d : batch.made) d.delete(); // nur leere Ordner
                journal.closeIfEmpty(batch);
            }
        } catch (IOException x) {
            result.errors.add("Protokoll: " + x.getMessage());
        }
        return result;
    }

    public static Ergebnis undo(Journal journal, Dateien.Renamer renamer, BooleanSupplier stop,
                                IntConsumer progress) {
        Ergebnis result = new Ergebnis();
        Journal.Batch batch = journal.last();
        if (batch == null) return result;
        List<Journal.Op> ops = new ArrayList<>(batch.ops);
        int i = 0;
        for (int k = ops.size() - 1; k >= 0; k--) {
            if (stop.getAsBoolean()) { result.stopped = true; break; }
            progress.accept(++i);
            Journal.Op op = ops.get(k);
            try {
                if (!op.to.exists()) {
                    // nie ausgeführt (Absturz vor dem Verschieben) oder von außen entfernt
                    if (!op.from.exists()) result.errors.add(op.to.getName() + ": nicht mehr vorhanden");
                    journal.drop(batch, op);
                    continue;
                }
                if (op.to.length() != op.size || Math.abs(op.to.lastModified() - op.modified) > 2000) {
                    result.errors.add(op.to.getName() + ": wurde seitdem verändert oder ist unvollständig, bleibt liegen");
                    journal.drop(batch, op);
                    continue;
                }
                File dir = op.from.getParentFile();
                if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Ursprungsordner fehlt");
                File back = new File(dir, Dateien.freeName(dir, op.from.getName()));
                Dateien.move(op.to, back, renamer);
                result.moved.add(new Schritt(null, op.to, back));
                journal.drop(batch, op);
            } catch (IOException | RuntimeException x) {
                result.errors.add(op.to.getName() + ": " + x.getMessage()); // bleibt für einen neuen Versuch
            }
        }
        if (batch.ops.isEmpty()) {
            for (File d : batch.made) d.delete(); // nur leere Ordner
        }
        try {
            journal.closeIfEmpty(batch);
        } catch (IOException x) {
            result.errors.add("Protokoll: " + x.getMessage());
        }
        return result;
    }

    private Verschieben() {}
}
