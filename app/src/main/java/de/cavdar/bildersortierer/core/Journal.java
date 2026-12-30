package de.cavdar.bildersortierer.core;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Rückgängig-Protokoll. Jede Verschiebung wird VOR dem Ausführen auf den Speicher geschrieben, damit sie
 * auch nach Absturz oder Neustart zurückgenommen werden kann.
 */
public final class Journal {
    private static final int KEEP = 50;

    public static final class Op {
        public final File from;
        public final File to;
        public final long size;
        public final long modified;
        /** true: {@link #from} war mit {@link #to} identisch und wurde gelöscht */
        public final boolean removed;
        /** Datum der behaltenen Datei, nur bei {@link #removed} */
        public final long kept;

        Op(File from, File to, long size, long modified) {
            this(from, to, size, modified, false, 0);
        }

        Op(File from, File to, long size, long modified, boolean removed, long kept) {
            this.removed = removed;
            this.kept = kept;
            this.from = from;
            this.to = to;
            this.size = size;
            this.modified = modified;
        }
    }

    public static final class Batch {
        public final long id;
        public final List<Op> ops = new ArrayList<>();
        public final List<File> made = new ArrayList<>();

        Batch(long id) {
            this.id = id;
        }
    }

    private final File file;
    private final LinkedHashMap<Long, Batch> batches = new LinkedHashMap<>();
    private long next = 1;

    public Journal(File file) throws IOException {
        this.file = file;
        if (!file.exists()) return;
        for (String line : new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8).split("\n")) {
            replay(line.split("\t", -1));
        }
        try (RandomAccessFile f = new RandomAccessFile(file, "rw")) { // abgerissene letzte Zeile abschließen
            if (f.length() > 0) {
                f.seek(f.length() - 1);
                if (f.read() != '\n') f.write('\n');
            }
        }
        if (batches.size() > KEEP) compact();
    }

    /** Zeilenformat: Art, Stapel, Felder, "." als Ende-Marke. Unvollständige Zeilen werden ignoriert. */
    private void replay(String[] f) {
        if (f.length < 3 || !f[f.length - 1].equals(".")) return;
        try {
            long id = Long.parseLong(f[1]);
            next = Math.max(next, id + 1);
            Batch b = batches.computeIfAbsent(id, Batch::new);
            switch (f[0]) {
                case "D": b.made.add(new File(unescape(f[2]))); break;
                case "M":
                    b.ops.add(new Op(new File(unescape(f[2])), new File(unescape(f[3])),
                            Long.parseLong(f[4]), Long.parseLong(f[5])));
                    break;
                case "X": { // Verschiebung fehlgeschlagen oder zurückgenommen
                    File to = new File(unescape(f[2]));
                    b.ops.removeIf(o -> !o.removed && o.to.equals(to));
                    break;
                }
                case "R":
                    b.ops.add(new Op(new File(unescape(f[2])), new File(unescape(f[3])),
                            Long.parseLong(f[4]), Long.parseLong(f[5]), true, Long.parseLong(f[6])));
                    break;
                case "Y": { // doch nicht gelöscht oder wiederhergestellt
                    File from = new File(unescape(f[2]));
                    b.ops.removeIf(o -> o.removed && o.from.equals(from));
                    break;
                }
                case "E": batches.remove(id); break;
                default: break;
            }
        } catch (NumberFormatException | ArrayIndexOutOfBoundsException ignored) {
            // beschädigte Zeile
        }
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n");
    }

    private static String unescape(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char d = s.charAt(++i);
                c = d == 't' ? '\t' : d == 'n' ? '\n' : d;
            }
            out.append(c);
        }
        return out.toString();
    }

    private void append(String line) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file, true)) {
            out.write((line + "\t.\n").getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        }
    }

    private static String moveLine(long id, Op o) {
        return (o.removed ? "R\t" : "M\t") + id + "\t" + escape(o.from.getPath()) + "\t" + escape(o.to.getPath())
                + "\t" + o.size + "\t" + o.modified + (o.removed ? "\t" + o.kept : "");
    }

    public synchronized Batch begin() {
        Batch b = new Batch(next++);
        batches.put(b.id, b);
        return b;
    }

    public synchronized void madeDir(Batch b, File dir) throws IOException {
        append("D\t" + b.id + "\t" + escape(dir.getPath()));
        b.made.add(dir);
    }

    public synchronized Op intend(Batch b, File from, File to) throws IOException {
        Op o = new Op(from, to, from.length(), from.lastModified());
        append(moveLine(b.id, o));
        b.ops.add(o);
        return o;
    }

    /** Merkt vor dem Löschen, aus welcher Datei sich {@code gone} wiederherstellen lässt. */
    public synchronized Op intendRemove(Batch b, File gone, File kept) throws IOException {
        Op o = new Op(gone, kept, gone.length(), gone.lastModified(), true, kept.lastModified());
        append(moveLine(b.id, o));
        b.ops.add(o);
        return o;
    }

    public synchronized void drop(Batch b, Op o) throws IOException {
        append((o.removed ? "Y\t" : "X\t") + b.id + "\t" + escape((o.removed ? o.from : o.to).getPath()));
        b.ops.remove(o);
    }

    /** Entfernt den Stapel, wenn nichts mehr zurückzunehmen ist. */
    public synchronized void closeIfEmpty(Batch b) throws IOException {
        if (!b.ops.isEmpty() || !batches.containsKey(b.id)) return;
        append("E\t" + b.id);
        batches.remove(b.id);
    }

    public synchronized Batch last() {
        Batch last = null;
        for (Batch b : batches.values()) if (!b.ops.isEmpty()) last = b;
        return last;
    }

    private void compact() throws IOException {
        List<Long> ids = new ArrayList<>(batches.keySet());
        for (int i = 0; i < ids.size() - KEEP; i++) batches.remove(ids.get(i));
        StringBuilder s = new StringBuilder();
        for (Map.Entry<Long, Batch> e : batches.entrySet()) {
            for (File d : e.getValue().made) s.append("D\t").append(e.getKey()).append('\t').append(escape(d.getPath())).append("\t.\n");
            for (Op o : e.getValue().ops) s.append(moveLine(e.getKey(), o)).append("\t.\n");
        }
        File tmp = new File(file.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(s.toString().getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        }
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
