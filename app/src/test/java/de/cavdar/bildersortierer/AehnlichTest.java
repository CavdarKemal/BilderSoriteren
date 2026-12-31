package de.cavdar.bildersortierer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import de.cavdar.bildersortierer.core.Aehnlich;
import de.cavdar.bildersortierer.core.Bild;
import de.cavdar.bildersortierer.core.Duplikate;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class AehnlichTest {
    @Rule
    public final TemporaryFolder tmp = new TemporaryFolder();

    /** Ein "Foto" aus weichen Farbflecken, in beliebiger Größe neu berechnet. */
    private static Aehnlich.Abdruck photo(long seed, int w, int h, int noise) {
        Random r = new Random(seed);
        double[][] blobs = new double[12][6];
        for (double[] b : blobs) for (int i = 0; i < 6; i++) b[i] = r.nextDouble();
        Random n = new Random(seed + 1);
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double[] c = {60, 60, 60};
                for (double[] b : blobs) {
                    double dx = (double) x / w - b[0], dy = (double) y / h - b[1];
                    double f = Math.exp(-(dx * dx + dy * dy) * 30);
                    for (int i = 0; i < 3; i++) c[i] += f * (b[2 + i] * 300 - 100);
                }
                int p = 0xff000000;
                for (int i = 0; i < 3; i++) {
                    int v = (int) c[i] + (noise == 0 ? 0 : n.nextInt(noise * 2) - noise);
                    p |= Math.max(0, Math.min(255, v)) << (16 - 8 * i);
                }
                px[y * w + x] = p;
            }
        }
        return new Aehnlich.Abdruck(px, w, h, (long) w * h);
    }

    @Test
    public void verkleinertIstAehnlichFremdesNicht() {
        for (int seed = 0; seed < 20; seed++) {
            int same = Aehnlich.percent(photo(seed, 400, 300, 0), photo(seed, 160, 120, 4));
            int other = Aehnlich.percent(photo(seed, 400, 300, 0), photo(seed + 100, 400, 300, 0));
            assertTrue(seed + ": " + same, same >= 90);
            assertTrue(seed + ": " + other, other < 80);
        }
    }

    @Test
    public void saetzeBehaltenDasGroessteUndMarkierenNichts() throws Exception {
        Map<String, Aehnlich.Abdruck> prints = new HashMap<>();
        prints.put("klein.jpg", photo(1, 160, 120, 4));
        prints.put("gross.jpg", photo(1, 400, 300, 0));
        prints.put("anders.jpg", photo(2, 400, 300, 0));
        List<Bild> list = new ArrayList<>();
        for (String name : prints.keySet()) {
            File f = tmp.newFile(name);
            Files.write(f.toPath(), name.getBytes());
            list.add(new Bild(f, ""));
        }
        List<String> errors = new ArrayList<>();
        List<Duplikate.Satz> sets = Duplikate.similar(list, 90, e -> prints.get(e.name()), () -> false, i -> {}, errors);
        assertEquals(1, sets.size());
        Duplikate.Satz set = sets.get(0);
        assertTrue(set.similar);
        assertEquals("gross.jpg", set.files.get(0).name());
        assertEquals(2, set.files.size());
        for (Bild e : set.files) assertTrue(!set.removes(e));
    }
}
