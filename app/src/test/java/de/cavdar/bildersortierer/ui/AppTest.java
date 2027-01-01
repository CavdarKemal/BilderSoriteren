package de.cavdar.bildersortierer.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.widget.LinearLayout;
import android.app.Application;
import android.content.Intent;
import android.os.Environment;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;

import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;

import de.cavdar.bildersortierer.R;
import de.cavdar.bildersortierer.Testbilder;
import de.cavdar.bildersortierer.core.Bild;
import de.cavdar.bildersortierer.core.Verschieben;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowEnvironment;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Ein Durchlauf durch Oberfläche und Hintergrunddienst im simulierten Android. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, qualifiers = "w412dp-h915dp", shadows = AppTest.Berechtigung.class)
public class AppTest {
    /** Schaltet "Zugriff auf alle Dateien" im simulierten Android. */
    @Implements(Environment.class)
    public static class Berechtigung extends ShadowEnvironment {
        static boolean allowed;

        @Implementation
        protected static boolean isExternalStorageManager() {
            return allowed;
        }
    }

    private final Application app = ApplicationProvider.getApplicationContext();

    private void runJob(Store store) throws InterruptedException {
        Intent intent = shadowOf(app).getNextStartedService();
        assertNotNull("Dienst wurde nicht gestartet", intent);
        Robolectric.buildService(JobService.class, intent).create().startCommand(0, 1);
        for (int i = 0; i < 500 && store.busy; i++) {
            Thread.sleep(10);
            shadowOf(Looper.getMainLooper()).idle();
            Intent next = shadowOf(app).getNextStartedService(); // Folgearbeit, z. B. Neueinlesen
            if (next != null) Robolectric.buildService(JobService.class, next).create().startCommand(0, 1);
        }
        assertTrue("Arbeit nicht fertig", !store.busy);
    }

    private static void waitFor(WunschPost post) throws InterruptedException {
        for (int i = 0; i < 500 && post.sending; i++) {
            Thread.sleep(10);
            shadowOf(Looper.getMainLooper()).idle();
        }
        assertTrue(!post.sending);
    }

    private static RecyclerView laidOut(MainActivity a) {
        shadowOf(Looper.getMainLooper()).idle();
        View root = a.findViewById(R.id.root);
        root.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 1080, 2400);
        return a.findViewById(R.id.list);
    }

    private static List<String> buttons(MainActivity a) {
        ViewGroup bar = a.findViewById(R.id.actions);
        List<String> out = new ArrayList<>();
        for (int i = 0; i < bar.getChildCount(); i++) out.add(((Button) bar.getChildAt(i)).getText().toString());
        return out;
    }

    @Test
    public void durchlauf() throws Exception {
        Berechtigung.allowed = false;
        ActivityController<MainActivity> first = Robolectric.buildActivity(MainActivity.class).setup();
        assertEquals(View.VISIBLE, first.get().findViewById(R.id.start).getVisibility());
        first.pause().stop().destroy();

        Berechtigung.allowed = true;
        File root = new File(Environment.getExternalStorageDirectory(), "Test");
        Testbilder.write(root, "anna_1.png", 1);
        Testbilder.write(root, "anna_2.png", 1);
        Testbilder.write(root, "berta.png", 3);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = c.get();
        Store store = Store.get(app);
        store.setFolder(root);
        runJob(store);
        assertEquals(3, store.entries.size());
        // Alle Bilder, Ohne Zuordnung (berta, nur einmal), Anna
        assertEquals(3, laidOut(a).getAdapter().getItemCount());

        // Suchen und Filtern: nur das Gefundene wird gezeigt und verschoben
        android.widget.EditText search = a.findViewById(R.id.search);
        search.setText("BERTA");
        assertEquals(1, laidOut(a).getAdapter().getItemCount()); // gleich das gefundene Bild
        assertEquals(View.GONE, a.findViewById(R.id.moveAll).getVisibility()); // Anna ist ausgeblendet
        search.setText("anna_2");
        assertEquals("1 gefundene in Gruppenordner verschieben",
                ((android.widget.TextView) a.findViewById(R.id.moveAll)).getText().toString());
        search.setText("gibtsnicht");
        assertEquals(1, laidOut(a).getAdapter().getItemCount()); // nur der Hinweis
        a.findViewById(R.id.showAll).performClick();
        assertEquals("", search.getText().toString());
        assertEquals(3, laidOut(a).getAdapter().getItemCount());

        // Gefundenes kopieren und löschen; die Suche wird gemerkt
        search.setText("berta");
        store.live().stream().filter(e -> e.name().equals("berta.png")).forEach(e -> e.selected = true);
        search.setText("bert");
        File other = new File(Environment.getExternalStorageDirectory(), "Ziel");
        assertTrue(other.mkdirs());
        List<Bild> picked = new ArrayList<>();
        for (Bild e : store.live()) if (e.selected) picked.add(e);
        assertEquals(1, picked.size());
        store.copyTo(picked, other);
        runJob(store);
        assertTrue(new File(other, "berta.png").isFile() && new File(root, "berta.png").isFile());
        assertEquals(3, store.live().size());
        store.message = null;
        search.setText("berta");
        picked.get(0).selected = true;
        a.findViewById(R.id.showAll).performClick(); // merkt „berta“
        picked.get(0).selected = false;
        assertTrue(store.history(), store.history().startsWith("berta\t0\t0\t0"));
        search.setText("berta");
        ((ViewGroup) a.findViewById(R.id.actions)).getChildAt(0).performClick();
        a.findViewById(R.id.deleteSel).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        ((androidx.appcompat.app.AlertDialog) ShadowDialog.getLatestDialog())
                .getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        runJob(store);
        assertTrue(new File(root, "_Papierkorb/berta.png").isFile());
        assertEquals(2, store.live().size());
        store.message = null;
        store.undo();
        runJob(store);
        assertTrue(new File(root, "berta.png").isFile());
        store.message = null;
        a.findViewById(R.id.showAll).performClick();
        assertEquals(3, laidOut(a).getAdapter().getItemCount());

        // nach Aussehen zuordnen: berta sieht anders aus als Anna, erst eine Kopie davon passt
        Testbilder.write(root, "IMG_0001.png", 3);
        a.findViewById(R.id.refresh).performClick();
        runJob(store);
        assertEquals(4, store.live().size());
        store.suggest(90);
        runJob(store);
        shadowOf(Looper.getMainLooper()).idle();
        ((androidx.appcompat.app.AlertDialog) ShadowDialog.getLatestDialog())
                .getButton(android.content.DialogInterface.BUTTON_NEGATIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertNull(store.proposals);
        new File(root, "IMG_0001.png").delete();
        a.findViewById(R.id.refresh).performClick();
        runJob(store);
        store.message = null;

        a.group("Anna");
        assertEquals(2, laidOut(a).getAdapter().getItemCount());
        assertTrue(buttons(a).toString(), buttons(a).contains("2 verschieben"));

        // Drehen: Zustand bleibt
        c.recreate();
        a = c.get();
        assertEquals("Anna", store.current);
        assertEquals(2, laidOut(a).getAdapter().getItemCount());

        ((ViewGroup) a.findViewById(R.id.actions)).getChildAt(1).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        androidx.appcompat.app.AlertDialog ask = (androidx.appcompat.app.AlertDialog) ShadowDialog.getLatestDialog();
        ask.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        runJob(store);
        assertTrue(new File(root, "Anna/anna_1.png").isFile());
        assertTrue(store.message, store.message.startsWith("2 Bilder verschoben"));
        store.message = null;

        a.findViewById(R.id.navDups).performClick();
        store.findDups();
        runJob(store);
        assertEquals(1, store.dups.size());
        assertEquals(3, laidOut(a).getAdapter().getItemCount()); // Überschrift und zwei Kacheln
        Bild extra = store.dups.get(0).files.get(1);
        List<Verschieben.Auftrag> jobs = new ArrayList<>();
        jobs.add(new Verschieben.Auftrag(extra, "_Duplikate"));
        store.move(jobs, true);
        runJob(store);
        assertEquals(2, store.live().size());

        store.undo();
        runJob(store);
        assertEquals(3, store.live().size());
        store.undo();
        runJob(store);
        assertTrue(new File(root, "anna_1.png").isFile());
        assertTrue(new File(root, "anna_2.png").isFile());
        assertNull(store.lastBatch());
        store.message = null;

        File second = new File(Environment.getExternalStorageDirectory(), "Zweit");
        Testbilder.write(second, "egal.png", 3); // gleich wie berta.png
        store.compare(root);
        assertTrue(store.message, store.message.contains("nicht vergleichen"));
        store.message = null;
        store.compare(second);
        runJob(store);
        assertEquals(1, store.dups.size());
        // Ordnerangabe, Überschrift, zwei Kacheln
        assertEquals(4, laidOut(a).getAdapter().getItemCount());
        assertTrue(buttons(a).toString(), buttons(a).contains("1 überzählige Datei verschieben"));
        ((ViewGroup) a.findViewById(R.id.actions)).getChildAt(buttons(a).size() - 1).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        ((androidx.appcompat.app.AlertDialog) ShadowDialog.getLatestDialog())
                .getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        runJob(store);
        assertTrue(new File(second, "_Duplikate/egal.png").isFile());
        assertTrue(new File(root, "berta.png").isFile());
        store.message = null;
        store.undo();
        runJob(store);
        assertTrue(new File(second, "egal.png").isFile());
        store.message = null;

        // Zusammenführen: Vorschau, Bestätigung, Verschieben nach "Merged"
        File extraDir = new File(Environment.getExternalStorageDirectory(), "Quelle");
        Testbilder.write(extraDir, "berta.png", 9);
        store.planMerge(root, extraDir);
        runJob(store);
        assertEquals(1, store.merge.renamed);
        shadowOf(Looper.getMainLooper()).idle();
        ((androidx.appcompat.app.AlertDialog) ShadowDialog.getLatestDialog())
                .getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        runJob(store);
        File merged = new File(Environment.getExternalStorageDirectory(), "Merged");
        assertTrue(new File(merged, "berta.png").isFile());
        assertTrue(new File(merged, "berta (2).png").isFile());
        assertEquals(merged, store.root); // der neue Ordner ist gewählt und eingelesen
        assertEquals(4, store.entries.size());
        store.message = null;

        // Einsortieren: Vorschau, Bestätigung, Gruppe des Ordners
        File muse = new File(Environment.getExternalStorageDirectory(), "Muse");
        File braut = new File(muse, "brautfotos");
        Testbilder.write(new File(braut, "anna"), "freundin-1-anna.png", 11);
        store.planSort(braut);
        runJob(store);
        shadowOf(Looper.getMainLooper()).idle();
        ((androidx.appcompat.app.AlertDialog) ShadowDialog.getLatestDialog())
                .getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        runJob(store);
        File sorted = new File(muse, "anna/freundin-1-anna.png");
        assertTrue(sorted.isFile());
        assertEquals("Anna", a.getSharedPreferences("hand", 0).getString(sorted.getPath(), null));
        if (store.busy) runJob(store); // die Liste wird neu gelesen
        assertEquals(4, store.entries.size());
        store.message = null;

        // Neue Bilder einordnen: Ordner wählen, Vorschau, Bestätigung
        Testbilder.write(muse, "neu-anna-9.png", 12);
        store.arrange(muse);
        runJob(store);
        for (int step = 0; step < 2; step++) { // "Suchen", dann "Verschieben"
            shadowOf(Looper.getMainLooper()).idle();
            ((androidx.appcompat.app.AlertDialog) ShadowDialog.getLatestDialog())
                    .getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
            shadowOf(Looper.getMainLooper()).idle();
            runJob(store);
        }
        assertTrue(new File(muse, "anna/neu-anna-9.png").isFile());
        if (store.busy) runJob(store);
        store.message = null;

        // Menü, Startkarten, Über und Anleitung
        a.findViewById(R.id.navStart).performClick();
        laidOut(a);
        assertEquals(7, ((ViewGroup) a.findViewById(R.id.cards)).getChildCount()); // Reihen zu je zwei Karten
        a.findViewById(R.id.about).performClick();
        Intent about = shadowOf(app).getNextStartedActivity();
        ActivityController<InfoActivity> info = Robolectric.buildActivity(InfoActivity.class, about).setup();
        assertEquals(View.VISIBLE, info.get().findViewById(R.id.aboutPage).getVisibility());
        info.get().findViewById(R.id.toApps).performClick();
        info.get().findViewById(R.id.toHelp).performClick();
        assertTrue(shadowOf(app).getNextStartedActivity().getBooleanExtra(InfoActivity.HELP, false));
        a.findViewById(R.id.navHelp).performClick();
        Intent help = shadowOf(app).getNextStartedActivity();
        info = Robolectric.buildActivity(InfoActivity.class, help).setup();
        assertEquals(View.VISIBLE, info.get().findViewById(R.id.helpPage).getVisibility());

        // Wunschliste: ein Tipp sendet, ohne Netz bleibt der Wunsch vorgemerkt
        WunschPost.url = "http://127.0.0.1:1/"; // nichts hört dort: wie ohne Netz
        app.getSharedPreferences("wunsch", 0).edit().putString("kennwort", "test").apply();
        a.findViewById(R.id.navWishes).performClick();
        Intent wish = shadowOf(app).getNextStartedActivity();
        ActivityController<WunschActivity> w = Robolectric.buildActivity(WunschActivity.class, wish).setup();
        ((android.widget.EditText) w.get().findViewById(R.id.wishText)).setText("Bitte Videos & Töne\nzweite Zeile");
        w.get().findViewById(R.id.wishSave).performClick();
        assertEquals("Offen (1)", ((android.widget.TextView) w.get().findViewById(R.id.filterOpen)).getText().toString());
        WunschPost post = WunschPost.get(app);
        waitFor(post);
        assertEquals("Keine Verbindung", post.problem);
        assertTrue(post.wishes.list.get(0).queued);

        // mit Server: derselbe Wunsch geht beim nächsten Versuch raus
        List<String> received = new ArrayList<>();
        java.net.ServerSocket server = new java.net.ServerSocket(0);
        Thread answer = new Thread(() -> {
            try (java.net.Socket socket = server.accept()) {
                java.io.InputStream in = socket.getInputStream();
                StringBuilder request = new StringBuilder();
                byte[] part = new byte[4096];
                for (int n; request.indexOf("\"platform\"") < 0 && (n = in.read(part)) > 0; ) {
                    request.append(new String(part, 0, n, "UTF-8"));
                }
                received.add(request.toString());
                socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Length: 22\r\nConnection: close\r\n\r\n"
                        + "{\"ok\":true,\"number\":4}").getBytes());
            } catch (java.io.IOException x) {
                received.add(x.toString());
            }
        });
        answer.start();
        WunschPost.url = "http://127.0.0.1:" + server.getLocalPort() + "/";
        post.flush();
        waitFor(post);
        server.close();
        assertEquals(1, received.size());
        assertTrue(received.get(0), received.get(0).contains("Bearer test"));
        w.pause().stop().destroy();
        de.cavdar.bildersortierer.core.Wuensche saved =
                new de.cavdar.bildersortierer.core.Wuensche(new File(app.getFilesDir(), "wuensche.json"));
        assertEquals(1, saved.list.size());
        assertEquals(4, saved.list.get(0).number);
        assertTrue(!saved.list.get(0).queued && saved.list.get(0).delivered > 0);

        // jedes Aussehen lässt sich aufbauen
        for (int look = 0; look < Ui.LOOKS.length; look++) {
            app.getSharedPreferences("einstellungen", 0).edit().putInt("look", look).apply();
            ActivityController<MainActivity> l = Robolectric.buildActivity(MainActivity.class).setup();
            laidOut(l.get());
            l.pause().stop().destroy();
        }

        // Einstellungen: Kachel und Schriftgröße wirken auf die offene Seite dahinter
        app.getSharedPreferences("einstellungen", 0).edit().putInt("look", 0).apply();
        ActivityController<MainActivity> behind = Robolectric.buildActivity(MainActivity.class).setup();
        ActivityController<SettingsActivity> s = Robolectric.buildActivity(SettingsActivity.class).setup();
        LinearLayout looks = s.get().findViewById(R.id.looks);
        assertEquals(4, looks.getChildCount()); // sieben Kacheln
        ((LinearLayout) looks.getChildAt(1)).getChildAt(0).performClick(); // Blau
        ((android.view.ViewGroup) s.get().findViewById(R.id.sizes)).getChildAt(2).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(2, Ui.chosenLook(app));
        assertEquals(2, Ui.chosenSize(app));
        behind.pause().resume();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1.3f, behind.get().getResources().getConfiguration().fontScale, 0.01f);
        app.getSharedPreferences("einstellungen", 0).edit().clear().apply();

        // ähnliche Bilder: nichts ist vorab markiert
        File like = new File(Environment.getExternalStorageDirectory(), "Aehnlich");
        Testbilder.write(like, "gross.png", 1);
        Testbilder.write(like, "gleich.png", 1);
        store.setFolder(like);
        runJob(store);
        store.setThreshold(90);
        store.findDups();
        runJob(store);
        assertEquals(1, store.dups.size());

        store.viewerList = store.live();
        ActivityController<ViewerActivity> viewer = Robolectric.buildActivity(ViewerActivity.class).setup();
        shadowOf(Looper.getMainLooper()).idle();
        viewer.pause().stop().destroy();
        Robolectric.buildActivity(FolderActivity.class).setup();
    }
}
