package de.cavdar.bildersortierer;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import de.cavdar.bildersortierer.core.Bild;
import de.cavdar.bildersortierer.core.Dateien;
import de.cavdar.bildersortierer.core.Duplikate;
import de.cavdar.bildersortierer.core.Journal;
import de.cavdar.bildersortierer.core.Ordner;
import de.cavdar.bildersortierer.core.Verschieben;
import de.cavdar.bildersortierer.core.Zusammenfuehren;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class DateienTest {
    @Rule
    public final TemporaryFolder tmp = new TemporaryFolder();

    private File root;
    private File log;
    private static final Dateien.Renamer NEVER = (a, b) -> false;

    @Before
    public void setUp() throws IOException {
        root = tmp.newFolder("bilder");
        log = new File(tmp.getRoot(), "journal.txt");
    }

    private static byte[] bytes(File f) throws IOException {
        return Files.readAllBytes(f.toPath());
    }

    private Verschieben.Ergebnis move(Journal j, Dateien.Renamer r, String label, File... files) {
        List<Verschieben.Auftrag> jobs = new ArrayList<>();
        for (File f : files) jobs.add(new Verschieben.Auftrag(new Bild(f, ""), label));
        return Verschieben.run(j, root, jobs, r, () -> false, i -> {});
    }

    private static Verschieben.Ergebnis undo(Journal j) {
        return Verschieben.undo(j, Dateien.RENAME, () -> false, i -> {});
    }

    @Test
    public void byteVergleich() throws IOException {
        byte[] big = new byte[200_000];
        big[199_999] = 1;
        File a = new File(root, "a");
        File b = new File(root, "b");
        Files.write(a.toPath(), big);
        Files.write(b.toPath(), big);
        assertTrue(Dateien.sameBytes(a, b));
        big[199_999] = 2;
        Files.write(b.toPath(), big);
        assertFalse(Dateien.sameBytes(a, b));
        Files.write(b.toPath(), new byte[10]);
        assertFalse(Dateien.sameBytes(a, b));
    }

    @Test
    public void duplikateNurBeiGleichemInhalt() throws IOException {
        List<Bild> list = new ArrayList<>();
        list.add(new Bild(Testbilder.write(root, "a.png", 0xff0000), ""));
        list.add(new Bild(Testbilder.write(root, "Kopie von a.png", 0xff0000), ""));
        File other = Testbilder.write(root, "b.png", 0xff0000);
        byte[] changed = bytes(other);
        changed[changed.length - 1] ^= 1; // gleiche Größe, anderer Inhalt
        Files.write(other.toPath(), changed);
        list.add(new Bild(other, ""));
        assertEquals(list.get(0).size, list.get(2).size);
        List<Duplikate.Satz> sets = Duplikate.find(list, () -> false, i -> {}, new ArrayList<>());
        assertEquals(1, sets.size());
        assertEquals(2, sets.get(0).files.size());
        assertEquals("a.png", sets.get(0).keep.name());
        assertNull(Duplikate.find(list, () -> true, i -> {}, new ArrayList<>()));
    }

    @Test
    public void namenskonflikteUeberschreibenNie() throws IOException {
        File there = Testbilder.write(new File(root, "anna"), "X.png", 1);
        File there2 = Testbilder.write(new File(root, "anna"), "x (2).png", 2);
        File src = Testbilder.write(root, "x.png", 3);
        Verschieben.Ergebnis r = move(new Journal(log), Dateien.RENAME, "Anna", src);
        assertTrue(r.errors.toString(), r.errors.isEmpty());
        assertEquals("x (3).png", r.moved.get(0).to.getName());
        assertEquals("anna", r.moved.get(0).to.getParentFile().getName()); // vorhandener Ordner
        assertFalse(new File(root, "Anna").exists());
        assertArrayEquals(Testbilder.png(1), bytes(there));
        assertArrayEquals(Testbilder.png(2), bytes(there2));
        assertArrayEquals(Testbilder.png(3), bytes(r.moved.get(0).to));
    }

    @Test(expected = IOException.class)
    public void vorhandenesZielWirdAbgelehnt() throws IOException {
        Dateien.move(Testbilder.write(root, "a.png", 1), Testbilder.write(root, "b.png", 2), Dateien.RENAME);
    }

    @Test
    public void kopieWennRenameScheitert() throws IOException {
        File src = Testbilder.write(root, "a.png", 7);
        src.setLastModified(1_600_000_000_000L);
        File to = new File(root, "b.png");
        Dateien.move(src, to, NEVER);
        assertFalse(src.exists());
        assertArrayEquals(Testbilder.png(7), bytes(to));
        assertEquals(1_600_000_000_000L, to.lastModified());
    }

    @Test
    public void fehlerEinzelnerDateienWerdenGesammelt() throws IOException {
        File a = Testbilder.write(root, "a.png", 1);
        File b = new File(root, "fehlt.png");
        File c = Testbilder.write(root, "c.png", 3);
        Verschieben.Ergebnis r = move(new Journal(log), Dateien.RENAME, "Anna", a, b, c);
        assertEquals(2, r.moved.size());
        assertEquals(1, r.errors.size());
    }

    @Test
    public void rueckgaengigNachNeustart() throws IOException {
        File a = Testbilder.write(root, "a.png", 1);
        File b = Testbilder.write(root, "b.png", 2);
        move(new Journal(log), Dateien.RENAME, "Anna Schmidt", a, b);
        assertFalse(a.exists());

        Verschieben.Ergebnis r = undo(new Journal(log));
        assertEquals(2, r.moved.size());
        assertArrayEquals(Testbilder.png(1), bytes(a));
        assertArrayEquals(Testbilder.png(2), bytes(b));
        assertFalse(new File(root, "Anna Schmidt").exists()); // war neu und ist leer
        assertNull(new Journal(log).last());
    }

    @Test
    public void rueckgaengigMehrereSchritte() throws IOException {
        File a = Testbilder.write(root, "a.png", 1);
        File b = Testbilder.write(root, "b.png", 2);
        Journal j = new Journal(log);
        move(j, Dateien.RENAME, "Eins", a);
        move(j, NEVER, "Zwei", b);
        undo(j);
        assertTrue(b.exists());
        assertFalse(a.exists());
        undo(new Journal(log));
        assertTrue(a.exists());
    }

    @Test
    public void rueckgaengigUeberschreibtNicht() throws IOException {
        File a = Testbilder.write(root, "a.png", 1);
        Journal j = new Journal(log);
        move(j, Dateien.RENAME, "Anna", a);
        Testbilder.write(root, "a.png", 9);
        undo(j);
        assertArrayEquals(Testbilder.png(9), bytes(a));
        assertArrayEquals(Testbilder.png(1), bytes(new File(root, "a (2).png")));
    }

    @Test
    public void veraenderteDateiBleibtLiegen() throws IOException {
        File a = Testbilder.write(root, "a.png", 1);
        Journal j = new Journal(log);
        File to = move(j, Dateien.RENAME, "Anna", a).moved.get(0).to;
        Files.write(to.toPath(), new byte[3]);
        Verschieben.Ergebnis r = undo(j);
        assertEquals(1, r.errors.size());
        assertTrue(to.exists());
        assertFalse(a.exists());
    }

    @Test
    public void absturzVorDemVerschiebenUndAbgerisseneZeile() throws IOException {
        File a = Testbilder.write(root, "a.png", 1);
        Journal j = new Journal(log);
        move(j, Dateien.RENAME, "Anna", a);
        j.intend(j.begin(), Testbilder.write(root, "b.png", 2), new File(root, "Anna/b.png")); // nie ausgeführt
        Files.write(log.toPath(), "M\t9\t/abgeriss".getBytes(), java.nio.file.StandardOpenOption.APPEND);
        Journal again = new Journal(log);
        assertTrue(undo(again).errors.isEmpty());
        assertTrue(new File(root, "b.png").exists());
        undo(new Journal(log));
        assertTrue(a.exists());
    }

    @Test
    public void vergleichZweierOrdner() throws IOException {
        File one = new File(root, "eins");
        File two = new File(root, "zwei");
        Testbilder.write(one, "a.png", 1);
        Testbilder.write(one, "nur1.png", 0x445566);
        Testbilder.write(one, "nur1 Kopie.png", 0x445566); // doppelt, aber nur in Ordner 1
        Testbilder.write(two, "x.png", 1);
        Testbilder.write(two, "nur2.png", 0x778899);
        List<Duplikate.Satz> sets = Duplikate.across(
                Ordner.scan(one, false, null, () -> false, i -> {}),
                Ordner.scan(two, false, null, () -> false, i -> {}), () -> false, i -> {}, new ArrayList<>());
        assertEquals(1, sets.size());
        Duplikate.Satz set = sets.get(0);
        assertEquals("a.png", set.keep.name());
        set.keepSide(true);
        assertEquals("x.png", set.keep.name());

        // Überzählige landen im _Duplikate des jeweils eigenen Ordners
        Journal j = new Journal(log);
        List<Verschieben.Auftrag> jobs = new ArrayList<>();
        jobs.add(new Verschieben.Auftrag(set.files.get(0), Ordner.TRASH, one));
        jobs.add(new Verschieben.Auftrag(set.files.get(1), Ordner.TRASH, two));
        Verschieben.run(j, one, jobs, Dateien.RENAME, () -> false, i -> {});
        assertTrue(new File(one, "_Duplikate/a.png").isFile());
        assertTrue(new File(two, "_Duplikate/x.png").isFile());
        undo(new Journal(log));
        assertTrue(new File(one, "a.png").isFile());
        assertTrue(new File(two, "x.png").isFile());
        assertFalse(new File(two, "_Duplikate").exists());
    }

    @Test
    public void ineinanderLiegendeOrdnerWerdenErkannt() throws IOException {
        assertTrue(Ordner.overlap(root, root));
        assertTrue(Ordner.overlap(root, new File(root, "u")));
        assertTrue(Ordner.overlap(new File(root, "u"), root));
        assertFalse(Ordner.overlap(new File(root, "u"), new File(root, "u2")));
    }

    @Test
    public void zusammenfuehrenNimmtAlleDateienMit() throws IOException {
        File one = new File(root, "q1");
        File two = new File(root, "q2");
        for (File f : new File[]{one, two, new File(one, "_Duplikate")}) assertTrue(f.mkdirs());
        for (String n : new String[]{"q1/film.mp4", "q1/notiz", "q2/notiz", "q1/_Duplikate/film.mp4",
                "q2/film.mp4", "q1/.nomedia"}) {
            java.nio.file.Files.write(new File(root, n).toPath(),
                    (n.equals("q2/notiz") ? "anders" : "gleich").getBytes("UTF-8"));
        }
        Zusammenfuehren.Plan plan = Zusammenfuehren.plan(one, two, null, () -> false, i -> {});
        assertEquals(5, plan.jobs.size());
        assertEquals(1, plan.renamed);
        assertEquals(1, plan.identical);
        assertEquals(1, plan.staying);
        de.cavdar.bildersortierer.core.Journal journal =
                new de.cavdar.bildersortierer.core.Journal(new File(root, "journal.txt"));
        de.cavdar.bildersortierer.core.Verschieben.Ergebnis r = de.cavdar.bildersortierer.core.Verschieben.run(
                journal, plan.target, plan.jobs, de.cavdar.bildersortierer.core.Dateien.RENAME, () -> false, i -> {});
        assertTrue(r.errors.isEmpty());
        assertEquals(1, r.removed.size());
        assertFalse(new File(two, "film.mp4").exists());
        for (String n : new String[]{"film.mp4", "notiz", "notiz (2)", "film.mp4",
                "_Duplikate/film.mp4"}) {
            assertTrue(n, new File(plan.target, n).isFile());
        }
        assertTrue(new File(one, ".nomedia").isFile());
        de.cavdar.bildersortierer.core.Verschieben.undo(
                journal, de.cavdar.bildersortierer.core.Dateien.RENAME, () -> false, i -> {});
        assertTrue(new File(one, "_Duplikate/film.mp4").isFile());
        assertTrue(new File(two, "film.mp4").isFile());
        assertTrue(!plan.target.exists());
    }


    @Test
    public void geloeschteKopieBleibtWiederherstellbar() throws IOException {
        File one = new File(root, "q1");
        File two = new File(root, "q2");
        File a = Testbilder.write(one, "a.png", 1);
        File b = Testbilder.write(two, "a.png", 1);
        long datum = 1_500_000_000_000L;
        assertTrue(b.setLastModified(datum));
        File log = new File(root, "journal.txt");
        de.cavdar.bildersortierer.core.Journal journal = new de.cavdar.bildersortierer.core.Journal(log);
        Zusammenfuehren.Plan plan = Zusammenfuehren.plan(one, two, null, () -> false, i -> {});
        de.cavdar.bildersortierer.core.Verschieben.run(
                journal, plan.target, plan.jobs, de.cavdar.bildersortierer.core.Dateien.RENAME, () -> false, i -> {});
        assertFalse(a.exists());
        assertFalse(b.exists());
        File kept = new File(plan.target, "a.png");
        assertTrue(kept.isFile());

        // behaltene Datei verändert: nichts wird angefasst, auch ein zweiter Versuch bleibt möglich
        long keptDate = kept.lastModified();
        assertTrue(kept.setLastModified(keptDate - 100_000));
        journal = new de.cavdar.bildersortierer.core.Journal(log); // wie nach einem Neustart
        de.cavdar.bildersortierer.core.Verschieben.Ergebnis r = de.cavdar.bildersortierer.core.Verschieben.undo(
                journal, de.cavdar.bildersortierer.core.Dateien.RENAME, () -> false, i -> {});
        assertEquals(1, r.errors.size());
        assertTrue(kept.isFile());
        assertFalse(b.exists());

        assertTrue(kept.setLastModified(keptDate));
        journal = new de.cavdar.bildersortierer.core.Journal(log);
        r = de.cavdar.bildersortierer.core.Verschieben.undo(
                journal, de.cavdar.bildersortierer.core.Dateien.RENAME, () -> false, i -> {});
        assertTrue(r.errors.isEmpty());
        assertTrue(a.isFile());
        assertTrue(de.cavdar.bildersortierer.core.Dateien.sameBytes(a, b));
        assertEquals(datum, b.lastModified());
        assertFalse(plan.target.exists());
    }

    @Test
    public void zusammenfuehren() throws IOException {
        File one = new File(root, "eins");
        File two = new File(root, "zwei");
        File a = Testbilder.write(one, "a.png", 1);
        File b = Testbilder.write(one, "b.png", 2);
        File andersA = Testbilder.write(two, "a.png", 4); // gleicher Name, anderer Inhalt
        File gleichB = Testbilder.write(two, "b.png", 2); // gleicher Name, gleicher Inhalt
        File tief = Testbilder.write(new File(two, "x/y"), "t.png", 5);

        Zusammenfuehren.Plan plan = Zusammenfuehren.plan(one, two, null, () -> false, i -> {});
        File merged = new File(root, "Merged");
        assertEquals(merged, plan.target);
        assertFalse(merged.exists()); // die Vorschau legt nichts an
        assertEquals(2, plan.fromOne);
        assertEquals(2, plan.fromTwo);
        assertEquals(1, plan.renamed);
        assertEquals(1, plan.identical);
        assertEquals(4 + 1, plan.jobs.size());
        assertEquals(0, plan.staying);

        Verschieben.Ergebnis r = Verschieben.run(new Journal(log), plan.target, plan.jobs, Dateien.RENAME,
                () -> false, i -> {});
        assertTrue(r.errors.toString(), r.errors.isEmpty());
        assertEquals(1, r.renamed);
        assertArrayEquals(Testbilder.png(1), bytes(new File(merged, "a.png")));
        assertArrayEquals(Testbilder.png(4), bytes(new File(merged, "a (2).png")));
        assertTrue(new File(merged, "b.png").isFile());
        assertTrue(new File(merged, "x/y/t.png").isFile());
        assertFalse(gleichB.exists()); // die Quellordner sind leer
        assertFalse(new File(merged, "_Duplikate").exists()); // die zweite Kopie ist gelöscht
        assertFalse(new File(merged, "b (2).png").exists());
        assertEquals(1, r.removed.size());
        assertEquals(0, Ordner.scan(one, true, null, () -> false, i -> {}).size());
        assertEquals(0, Ordner.scan(two, true, null, () -> false, i -> {}).size());

        // beim nächsten Mal entsteht ein weiterer Ordner, der alte bleibt unberührt
        Testbilder.write(one, "neu.png", 6);
        assertEquals("Merged (2)", Zusammenfuehren.plan(one, two, null, () -> false, i -> {}).target.getName());
        new File(one, "neu.png").delete();

        undo(new Journal(log));
        assertArrayEquals(Testbilder.png(1), bytes(a));
        assertArrayEquals(Testbilder.png(4), bytes(andersA));
        assertTrue(b.isFile());
        assertTrue(gleichB.isFile());
        assertTrue(tief.isFile());
        assertFalse(merged.exists());
    }

    @Test(expected = IOException.class)
    public void zusammenfuehrenInSichSelbstWirdAbgelehnt() throws IOException {
        Zusammenfuehren.plan(root, new File(root, "u"), null, () -> false, i -> {});
    }

    @Test
    public void einlesen() throws IOException {
        Testbilder.write(root, "a.png", 1);
        Testbilder.write(new File(root, "u"), "b.PNG", 1);
        Testbilder.write(new File(root, Ordner.TRASH), "c.png", 1);
        Testbilder.write(new File(root, ".versteckt"), "d.png", 1);
        Testbilder.write(root, "notiz.txt", 1);
        assertEquals(1, Ordner.scan(root, false, null, () -> false, i -> {}).size());
        Testbilder.write(new File(root, ".versteckt"), "drin.png", 7);
        Testbilder.write(new File(root, ".versteckt"), ".trashed-1.png", 8);
        List<Bild> with = Ordner.scan(root, true, true, null, () -> false, i -> {});
        assertTrue(with.stream().anyMatch(e -> e.name().equals("drin.png")));
        assertTrue(with.stream().noneMatch(e -> e.name().startsWith(".")));
        List<Bild> all = Ordner.scan(root, true, null, () -> false, i -> {});
        assertEquals(Arrays.asList("a.png", "b.PNG"), Arrays.asList(all.get(0).name(), all.get(1).name()));
        assertEquals("u", all.get(1).path);
    }
    @Test
    public void sucheFilterSortierung() throws Exception {
        File root = tmp.newFolder("sicht");
        Testbilder.write(root, "Zoe.png", 1);
        Testbilder.write(root, "adam.jpg", 2);
        List<Bild> all = Ordner.scan(root, false, null, () -> false, i -> {});
        for (Bild e : all) e.group = e.name().startsWith("Z") ? "Zoé Kaya" : "";
        long now = System.currentTimeMillis();
        de.cavdar.bildersortierer.core.Sicht view = new de.cavdar.bildersortierer.core.Sicht();
        view.query = "zoe k"; // auch ohne Akzent und über den Gruppennamen
        assertEquals("Zoe.png", view.apply(all, now).get(0).name());
        assertEquals(1, view.apply(all, now).size());
        view.showAll();
        view.type = 1;
        assertEquals("adam.jpg", view.apply(all, now).get(0).name());
        view.showAll();
        view.period = 1;
        assertEquals(2, view.apply(all, now).size());
        all.get(0).modified = now - 400L * 86400000;
        view.period = 3;
        assertEquals(1, view.apply(all, now).size());
        view.order = 2; // neueste zuerst
        all.sort(view.images());
        assertTrue(all.get(0).modified > all.get(1).modified);
        view.order = 1;
        all.sort(view.images());
        assertEquals("Zoe.png", all.get(0).name());
    }

    @Test
    public void sucheWirdGemerkt() {
        de.cavdar.bildersortierer.core.Sicht view = new de.cavdar.bildersortierer.core.Sicht();
        assertEquals("", view.remember(""));
        String history = "";
        for (int i = 0; i < 12; i++) {
            view.query = "s" + i;
            history = view.remember(history);
        }
        assertEquals(10, history.split("\n").length);
        view.query = "s5";
        history = view.remember(history);
        assertEquals(10, history.split("\n").length);
        view.showAll();
        view.restore(history.split("\n")[0]);
        assertEquals("s5", view.query);
        view.type = 2;
        view.unassigned = true;
        assertEquals("„s5“ · PNG · ohne Zuordnung",
                de.cavdar.bildersortierer.core.Sicht.label(view.snapshot()));
    }

    @Test
    public void nachAussehenZuordnen() throws Exception {
        java.util.List<Bild> all = new java.util.ArrayList<>();
        int[] colors = {0xff0000, 0xfa0000, 0x00ff00, 0x00fa00, 0x0000ff};
        for (int c : colors) {
            Bild e = new Bild(new File("/nirgends/" + all.size() + ".png"), "");
            e.size = c;
            all.add(e);
        }
        all.get(0).group = "Anna";
        java.util.function.Function<Bild, de.cavdar.bildersortierer.core.Aehnlich.Abdruck> read = e -> {
            int[] pixels = new int[64];
            java.util.Arrays.fill(pixels, (int) e.size);
            return new de.cavdar.bildersortierer.core.Aehnlich.Abdruck(pixels, 8, 8, 64);
        };
        java.util.List<de.cavdar.bildersortierer.core.Gruppieren.Vorschlag> found =
                de.cavdar.bildersortierer.core.Gruppieren.suggest(all, 90, read, () -> false, i -> {});
        assertEquals(2, found.size());
        assertEquals("Anna", found.get(0).group);
        assertEquals(all.get(1), found.get(0).files.get(0));
        assertEquals("Ähnlich 1", found.get(1).group);
        assertEquals(2, found.get(1).files.size()); // Blau bleibt allein und ohne Vorschlag
        assertEquals("", all.get(1).group); // nur ein Vorschlag, noch nichts geändert
    }

    @Test
    public void sortierenNachUndRichtung() {
        de.cavdar.bildersortierer.core.Sicht view = new de.cavdar.bildersortierer.core.Sicht();
        for (int by = 0; by < de.cavdar.bildersortierer.core.Sicht.BY.length; by++) {
            for (boolean down : new boolean[]{false, true}) {
                view.order = de.cavdar.bildersortierer.core.Sicht.order(by, down);
                assertEquals(by, view.by());
                assertEquals(down, view.descending());
            }
        }
        view.order = 2; // „Neueste zuerst“ aus 2.1 bleibt, was es war
        assertEquals("↓ neueste", view.direction());
    }

    @Test
    public void unterordnerEinsortieren() throws IOException {
        File muse = tmp.newFolder("muse");
        File source = new File(muse, "brautfotos");
        File anna = new File(source, "anna");
        File berta = new File(source, "berta");
        assertTrue(new File(anna, "tief").mkdirs());
        assertTrue(berta.mkdirs());
        assertTrue(new File(muse, "Anna").mkdir());
        Testbilder.write(anna, "a.png", 1);
        Testbilder.write(new File(anna, "tief"), "t.png", 2);
        Testbilder.write(berta, "b.png", 3);
        Testbilder.write(source, "bleibt.png", 4);
        Testbilder.write(new File(muse, "Anna"), "a.png", 1); // gleiche Datei: umbenennen, nicht löschen

        List<de.cavdar.bildersortierer.core.Einsortieren.Ziel> plan =
                de.cavdar.bildersortierer.core.Einsortieren.plan(source, () -> false);
        assertEquals(2, plan.size());
        assertFalse(plan.get(0).fresh);
        assertTrue(plan.get(1).fresh);
        assertEquals("Berta", plan.get(1).group());
        List<Verschieben.Auftrag> jobs = new ArrayList<>(plan.get(0).jobs());
        jobs.addAll(plan.get(1).jobs());
        Journal journal = new Journal(log);
        Verschieben.Ergebnis r = Verschieben.run(journal, muse, jobs, Dateien.RENAME, () -> false, i -> {});

        assertTrue(r.errors.toString(), r.errors.isEmpty());
        assertTrue(r.removed.isEmpty());
        assertEquals(1, r.renamed);
        assertTrue(new File(muse, "Anna/a.png").isFile());
        assertTrue(new File(muse, "Anna/a (2).png").isFile());
        assertTrue(new File(muse, "Anna/tief/t.png").isFile());
        assertTrue(new File(muse, "berta/b.png").isFile());
        assertTrue(new File(source, "bleibt.png").isFile());
        Verschieben.removeEmptied(muse, r);
        assertEquals(3, r.emptied); // anna/tief, anna, berta
        assertFalse(anna.exists() || berta.exists());
        assertTrue(source.isDirectory());

        undo(journal);
        assertTrue(new File(anna, "a.png").isFile());
        assertTrue(new File(anna, "tief/t.png").isFile());
        assertTrue(new File(berta, "b.png").isFile());
        assertFalse(new File(muse, "berta").exists());
    }

    @Test
    public void neueBilderEinordnen() throws IOException {
        File muse = tmp.newFolder("muse2");
        File anna = new File(muse, "anna");
        File berta = new File(muse, "berta");
        File neu = new File(muse, "eingang");
        assertTrue(anna.mkdir() && berta.mkdir() && neu.mkdir());
        Testbilder.write(anna, "x-1-anna-tanz.png", 1);
        Testbilder.write(berta, "berta_1.png", 2);
        Testbilder.write(neu, "IMG_7.png", 3);
        Testbilder.write(muse, "y-anna-2.png", 4);
        Testbilder.write(muse, "annalena.png", 5);
        Testbilder.write(muse, "anna und berta.png", 6);
        File twin = Testbilder.write(neu, "berta_1.png", 2);

        List<de.cavdar.bildersortierer.core.Einordnen.Unterordner> folders =
                de.cavdar.bildersortierer.core.Einordnen.folders(muse, () -> false);
        assertEquals(3, folders.size());
        assertTrue(folders.get(0).group && folders.get(1).group);
        assertFalse(folders.get(2).group);

        de.cavdar.bildersortierer.core.Einordnen.Plan plan = de.cavdar.bildersortierer.core.Einordnen.plan(
                muse, Arrays.asList(anna, berta), 0, e -> null, () -> false, i -> {});
        assertEquals(3, plan.unmatched); // annalena, beide Namen, IMG_7
        List<Verschieben.Auftrag> jobs = new ArrayList<>();
        int same = 0;
        for (de.cavdar.bildersortierer.core.Einordnen.Ziel z : plan.targets) {
            for (de.cavdar.bildersortierer.core.Einordnen.Treffer t : z.files) {
                jobs.add(t.job(z.dir));
                if (t.same) same++;
            }
        }
        assertEquals(1, same);
        Journal journal = new Journal(log);
        Verschieben.Ergebnis r = Verschieben.run(journal, muse, jobs, Dateien.RENAME, () -> false, i -> {});
        assertTrue(r.errors.toString(), r.errors.isEmpty());
        assertEquals(1, r.removed.size());
        assertTrue(new File(anna, "y-anna-2.png").isFile());
        assertFalse(twin.exists());
        undo(journal);
        assertTrue(twin.isFile());
        assertTrue(new File(muse, "y-anna-2.png").isFile());
    }

}
