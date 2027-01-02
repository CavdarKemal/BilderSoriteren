package de.cavdar.bildersortierer;

import de.cavdar.bildersortierer.core.Wuensche;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.nio.file.Files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Anhänge: Der Entwurf wandert zum neuen Wunsch, beim Entfernen verschwinden nur die eigenen Kopien. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36)
public class AnhangTest {
    @Rule
    public final TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void anhaenge() throws Exception {
        File list = new File(tmp.getRoot(), "wuensche.json");
        Wuensche w = new Wuensche(list);
        assertTrue(w.anhangOrdner(0).mkdirs());
        Files.write(new File(w.anhangOrdner(0), "fehler.txt").toPath(), new byte[]{1});
        Wuensche.Wunsch wish = w.add("Mit Anhang", "t", 5);
        assertEquals(1, wish.files);
        assertEquals("fehler.txt", w.anhaenge(5).get(0).getName());
        assertTrue(w.anhaenge(0).isEmpty());
        assertEquals(1, new Wuensche(list).find(5).files);
        w.remove(wish);
        assertTrue(!w.anhangOrdner(5).exists());
    }
}
