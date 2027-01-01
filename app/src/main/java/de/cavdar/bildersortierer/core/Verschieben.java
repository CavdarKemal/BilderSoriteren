package de.cavdar.bildersortierer.core;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/** Verschieben und Rückgängig mit Protokoll. Fehler einzelner Dateien werden gesammelt. */
public final class Verschieben {
    public static final class Auftrag {
        final Bild bild;
        final String label;

        /** Ordner, in dem der Zielordner liegt; null = der gewählte Ordner */
        final File root;
        /** beim Zusammenführen: Unterordner unter {@link #root}, sonst null */
        String into;
        /** nur mit {@link #into}: auch gleiche Dateien behalten und umbenennen statt löschen */
        boolean keep;

        static Auftrag merge(Bild bild, File target, String path) {
            Auftrag a = new Auftrag(bild, "", target);
            a.into = path;
            return a;
        }

        /** in einen Unterordner von {@code base}, der bei Bedarf angelegt wird; nichts wird gelöscht */
        static Auftrag into(Bild bild, File base, String path) {
            Auftrag a = merge(bild, base, path);
            a.keep = true;
            return a;
        }

        /** genau in diesen Ordner, der schon da ist */
        public static Auftrag direct(Bild bild, File dir) {
            return new Auftrag(bild, null, dir);
        }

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
        /** Rückgängig: {@link #to} ist eine neue Kopie, {@link #from} bleibt bestehen */
        public boolean copy;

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
        public int renamed;
        /** danach gelöschte, leer gewordene Ordner */
        public int emptied;
        /** beim Zusammenführen gelöscht, weil inhaltsgleich vorhanden: from = gelöscht, to = behalten */
        public final List<Schritt> removed = new ArrayList<>();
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
                File dir = job.into != null ? Zusammenfuehren.resolve(base, job.into) : dirs.get(key);
                if (job.into != null) {
                    // erst im Ausführen prüfen, das Ziel kann sich seit der Vorschau geändert haben
                    File same = job.keep ? null : Zusammenfuehren.findSame(dir, from);
                    if (same != null) {
                        remove(journal, batch, job.bild, same, result);
                        continue;
                    }
                    create(journal, batch, dir);
                } else if (job.label == null) {
                    dir = job.root;
                    if (!dir.isDirectory()) throw new IOException("Zielordner fehlt");
                } else if (dir == null) {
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
                if (!to.getName().equals(from.getName())) result.renamed++;
            } catch (IOException | RuntimeException x) {
                result.errors.add(from.getName() + ": " + x.getMessage());
            }
        }
        try {
            if (batch.ops.isEmpty()) {
                removeEmpty(batch.made);
                journal.closeIfEmpty(batch);
            }
        } catch (IOException x) {
            result.errors.add("Protokoll: " + x.getMessage());
        }
        return result;
    }

    /**
     * Löscht die Ordner unterhalb von {@code base}, die durch das Verschieben ganz leer geworden sind. Ein Ordner
     * mit irgendeiner Datei bleibt, auch mit einer versteckten. Rückgängig legt die Ordner wieder an.
     */
    public static void removeEmptied(File base, Ergebnis result) {
        List<Schritt> steps = new ArrayList<>(result.moved);
        steps.addAll(result.removed);
        String prefix = base.getPath() + "/";
        for (Schritt s : steps) {
            File dir = s.from.getParentFile();
            while (dir != null && dir.getPath().startsWith(prefix)) {
                String[] left = dir.list();
                if (left == null || left.length > 0 || !dir.delete()) break;
                result.emptied++;
                dir = dir.getParentFile();
            }
        }
    }

    /** Löscht die zweite Kopie. {@code kept} wurde unmittelbar davor Byte für Byte verglichen. */
    private static void remove(Journal journal, Journal.Batch batch, Bild bild, File kept, Ergebnis result)
            throws IOException {
        File gone = bild.file;
        if (gone.getCanonicalFile().equals(kept.getCanonicalFile())) return;
        Journal.Op op = journal.intendRemove(batch, gone, kept);
        if (!gone.delete()) {
            journal.drop(batch, op);
            throw new IOException("Doppelte Datei lässt sich nicht löschen");
        }
        result.removed.add(new Schritt(bild, gone, kept));
    }

    /** Stellt eine gelöschte Kopie aus der behaltenen Datei wieder her. */
    private static void restore(Journal journal, Journal.Batch batch, Journal.Op op, Ergebnis result)
            throws IOException {
        if (op.from.isFile() && op.to.isFile() && Dateien.sameBytes(op.from, op.to)) {
            journal.drop(batch, op); // wurde nie gelöscht
            return;
        }
        if (!op.to.isFile() || op.to.length() != op.size || Math.abs(op.to.lastModified() - op.kept) > 2000) {
            throw new IOException("lässt sich nicht wiederherstellen, die behaltene Datei fehlt oder ist verändert");
        }
        File dir = op.from.getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Ursprungsordner fehlt");
        File back = new File(dir, Dateien.freeName(dir, op.from.getName()));
        Dateien.copy(op.to, back, op.modified);
        Schritt step = new Schritt(null, op.to, back);
        step.copy = true;
        result.moved.add(step);
        journal.drop(batch, op);
    }

    /** Legt den Ordner samt fehlender Elternordner an und merkt sich jeden fürs Rückgängig. */
    private static void create(Journal journal, Journal.Batch batch, File dir) throws IOException {
        if (dir.isDirectory()) return;
        create(journal, batch, dir.getParentFile());
        journal.madeDir(batch, dir);
        if (!dir.mkdir()) throw new IOException("Ordner lässt sich nicht anlegen: " + dir.getName());
    }

    /** Entfernt nur leere Ordner, die innersten zuerst. */
    private static void removeEmpty(List<File> made) {
        for (int i = made.size() - 1; i >= 0; i--) made.get(i).delete();
    }

    public static Ergebnis undo(Journal journal, Dateien.Renamer renamer, BooleanSupplier stop,
                                IntConsumer progress) {
        Ergebnis result = new Ergebnis();
        Journal.Batch batch = journal.last();
        if (batch == null) return result;
        List<Journal.Op> ops = new ArrayList<>(batch.ops);
        int i = 0;
        // behaltene Dateien, die noch gebraucht werden, weil eine Wiederherstellung nicht geklappt hat
        Set<File> needed = new HashSet<>();
        for (int k = ops.size() - 1; k >= 0; k--) {
            if (stop.getAsBoolean()) { result.stopped = true; break; }
            progress.accept(++i);
            Journal.Op op = ops.get(k);
            try {
                if (op.removed) {
                    restore(journal, batch, op, result);
                    continue;
                }
                if (needed.contains(op.to)) continue;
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
                if (op.removed) needed.add(op.to);
                // bleibt für einen neuen Versuch
                result.errors.add((op.removed ? op.from : op.to).getName() + ": " + x.getMessage());
            }
        }
        if (batch.ops.isEmpty()) removeEmpty(batch.made);
        try {
            journal.closeIfEmpty(batch);
        } catch (IOException x) {
            result.errors.add("Protokoll: " + x.getMessage());
        }
        return result;
    }

    private Verschieben() {}
}
