package de.cavdar.bildersortierer.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Environment;
import android.os.Looper;
import android.view.ViewGroup;
import android.widget.Button;

import de.cavdar.bildersortierer.R;
import de.cavdar.bildersortierer.core.Bild;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36)
public class BearbeitenTest {
    /** 40 × 20, linke Hälfte rot, rechte blau */
    private static File picture(String name) throws Exception {
        File dir = new File(Environment.getExternalStorageDirectory(), "Bearbeiten");
        dir.mkdirs();
        Bitmap b = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888);
        for (int y = 0; y < 20; y++) for (int x = 0; x < 40; x++) b.setPixel(x, y, x < 20 ? Color.RED : Color.BLUE);
        File f = new File(dir, name);
        try (FileOutputStream out = new FileOutputStream(f)) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        return f;
    }

    @Test
    public void drehenZuschneidenVerkleinernLaesstDasOriginal() throws Exception {
        File source = picture("anna.png");
        source.setLastModified(1_600_000_000_000L);
        byte[] before = java.nio.file.Files.readAllBytes(source.toPath());

        Bearbeiten.Aenderung a = new Bearbeiten.Aenderung();
        a.turn(1); // 20 × 40, rot oben
        File turned = Bearbeiten.save(source, a).file;
        assertEquals("anna (bearbeitet).png", turned.getName());
        Bitmap b = BitmapFactory.decodeFile(turned.getPath());
        assertEquals(20, b.getWidth());
        assertEquals(Color.RED, b.getPixel(10, 5));
        assertEquals(Color.BLUE, b.getPixel(10, 35));
        assertEquals(source.lastModified(), turned.lastModified());

        a.crop.set(0, 0.5f, 1, 1); // untere Hälfte, also blau
        a.percent = 50;
        File small = Bearbeiten.save(source, a).file;
        assertEquals("anna (bearbeitet) (2).png", small.getName());
        b = BitmapFactory.decodeFile(small.getPath());
        assertEquals(10, b.getWidth());
        assertEquals(10, b.getHeight());
        assertEquals(Color.BLUE, b.getPixel(5, 5));
        assertTrue(java.util.Arrays.equals(before, java.nio.file.Files.readAllBytes(source.toPath())));
    }

    @Test
    public void ausschnittDrehtMit() {
        Bearbeiten.Aenderung a = new Bearbeiten.Aenderung();
        a.crop.set(0.1f, 0.2f, 0.5f, 0.6f);
        a.turn(1);
        a.turn(-1);
        assertEquals(0.1f, a.crop.left, 0.001f);
        assertEquals(0.6f, a.crop.bottom, 0.001f);
    }

    @Test
    public void werkzeugeImViewer() throws Exception {
        Store store = Store.get(org.robolectric.RuntimeEnvironment.getApplication());
        File f = picture("berta.png");
        store.root = f.getParentFile();
        List<Bild> list = new ArrayList<>();
        list.add(new Bild(f, ""));
        store.entries = list;
        store.viewerList = list;
        while (shadowOf(org.robolectric.RuntimeEnvironment.getApplication()).getNextStartedService() != null) {
        }
        ViewerActivity v = Robolectric.buildActivity(ViewerActivity.class).setup().visible().get();
        ViewGroup tools = v.findViewById(R.id.tools);
        assertEquals(6, tools.getChildCount());
        tools.getChildAt(1).performClick(); // rechts drehen
        assertEquals("💾 Als Kopie speichern", ((Button) tools.getChildAt(4)).getText().toString());
        tools.getChildAt(4).performClick();
        File copy = new File(f.getParentFile(), "berta (bearbeitet).png");
        for (int i = 0; i < 500 && store.entries.size() < 2; i++) {
            Thread.sleep(10);
            shadowOf(Looper.getMainLooper()).idle();
        }
        assertEquals(2, store.entries.size());
        assertTrue(copy.isFile());

        // Löschen: nach _Papierkorb, Rückgängig holt zurück
        store.trash(store.entries.get(0));
        run(store);
        assertTrue(new File(f.getParentFile(), "_Papierkorb/berta.png").isFile());
        assertEquals(1, store.live().size());
        store.undo();
        run(store);
        assertTrue(f.isFile());
        assertEquals(2, store.live().size());

        // Verschieben in einen anderen Ordner: aus der Liste, Rückgängig holt zurück
        File other = new File(Environment.getExternalStorageDirectory(), "Anderswo");
        other.mkdirs();
        store.moveTo(store.entries.get(0), other);
        run(store);
        assertTrue(new File(other, "berta.png").isFile());
        assertEquals(1, store.live().size());
        store.undo();
        run(store);
        assertTrue(f.isFile());
        assertEquals(2, store.live().size());
    }

    private static void run(Store store) throws InterruptedException {
        android.app.Application app = org.robolectric.RuntimeEnvironment.getApplication();
        android.content.Intent intent = shadowOf(app).getNextStartedService();
        Robolectric.buildService(JobService.class, intent).create().startCommand(0, 1);
        for (int i = 0; i < 500 && store.busy; i++) {
            Thread.sleep(10);
            shadowOf(Looper.getMainLooper()).idle();
        }
        assertTrue(!store.busy);
    }
}
