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
    public void abgleich() throws Exception {
        File list = new File(tmp.getRoot(), "w.json");
        Wuensche w = new Wuensche(list);
        Wuensche.Wunsch own = w.add("Eigener", "2.10", 100);
        org.json.JSONArray server = new org.json.JSONArray("[{\"platform\":\"Web\",\"id\":\"200\",\"text\":\"Aus dem Web\","
                + "\"version\":\"Web 2.11\",\"number\":9,\"done\":true,\"doneAt\":5,\"stand\":0},"
                + "{\"platform\":\"Android\",\"id\":\"100\",\"text\":\"Eigener\",\"done\":true,\"stand\":7}]");
        w.abgleichen(server);
        assertEquals(2, w.list.size());
        assertEquals("Web", w.list.get(0).platform);
        assertTrue(w.list.get(0).done);
        assertTrue(own.done);
        own.text = "Geändert";
        own.done = false; // hier neuer als der Server
        own.stand = 8;
        w.abgleichen(server);
        assertTrue(!own.done);
        assertEquals("Geändert", own.text);
        w.remove(w.find(200));
        w.abgleichen(server);
        assertEquals(1, new Wuensche(list).list.size());
    }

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
