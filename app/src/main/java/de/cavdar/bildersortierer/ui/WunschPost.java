package de.cavdar.bildersortierer.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import de.cavdar.bildersortierer.core.WunschSender;
import de.cavdar.bildersortierer.core.Wuensche;

import java.io.File;
import java.io.IOException;
import java.util.List;

/**
 * Die eine Wunschliste der App und ihr Versand. Alles läuft im Hauptthread, nur die Übertragung nicht.
 * Was nicht rausging, bleibt vorgemerkt und wird beim nächsten Öffnen der App erneut versucht.
 */
final class WunschPost {
    private static WunschPost instance;
    static String url = WunschSender.URL; // Tests setzen eine lokale Adresse

    static WunschPost get(Context c) throws IOException {
        File file = new File(c.getApplicationContext().getFilesDir(), "wuensche.json");
        if (instance == null || !instance.file.equals(file)) instance = new WunschPost(c, file);
        return instance;
    }

    private final File file;
    private final SharedPreferences prefs;
    private final Handler main = new Handler(Looper.getMainLooper());
    final Wuensche wishes;
    /** letzter Grund, warum etwas nicht rausging */
    String problem;
    boolean sending;
    Runnable listener;

    private WunschPost(Context c, File file) throws IOException {
        this.file = file;
        prefs = c.getApplicationContext().getSharedPreferences("wunsch", Context.MODE_PRIVATE);
        wishes = new Wuensche(file);
    }

    String password() {
        return prefs.getString("kennwort", "");
    }

    void setPassword(String value) {
        prefs.edit().putString("kennwort", value.trim()).apply();
    }

    /** Schickt den ältesten vorgemerkten Wunsch, danach den nächsten. */
    void flush() {
        if (sending || password().isEmpty()) return;
        Wuensche.Wunsch next = null;
        for (Wuensche.Wunsch w : wishes.list) if (w.queued) next = w; // neueste stehen vorn
        if (next == null) return;
        Wuensche.Wunsch wish = next;
        String text = wish.text, version = wish.version, password = password(), to = url;
        long id = wish.id;
        List<File> files = wishes.anhaenge(id);
        sending = true;
        new Thread(() -> {
            WunschSender.Antwort a = WunschSender.send(to, password, id, text, version, files);
            main.post(() -> done(wish, text, a));
        }, "wunsch").start();
    }

    private void done(Wuensche.Wunsch wish, String text, WunschSender.Antwort a) {
        sending = false;
        problem = a.error;
        if (a.denied) setPassword(""); // beim nächsten Senden neu fragen
        if (a.ok && wish.text.equals(text)) { // inzwischen geändert: die neue Fassung geht noch raus
            wish.queued = false;
            wish.delivered = System.currentTimeMillis();
            wish.number = a.number;
            try {
                wishes.save();
                wishes.vergiss(wish.id); // angekommen: die Kopien braucht es nicht mehr
            } catch (IOException x) {
                problem = "Nicht gespeichert: " + x.getMessage();
            }
        }
        if (listener != null) listener.run();
        if (a.ok) flush();
    }
}
