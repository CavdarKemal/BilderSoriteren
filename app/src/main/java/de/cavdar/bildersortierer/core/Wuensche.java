package de.cavdar.bildersortierer.core;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/** Die Wunschliste, gespeichert auf dem Gerät. Neueste Wünsche stehen vorn. */
public final class Wuensche {
    public static final int MIN = 3;
    /** Höchstlänge eines Wunsches */
    public static final int MAX = 1500;

    public static final class Wunsch {
        public long id;
        public long created;
        /** App-Version, in der der Wunsch entstand */
        public String version = "";
        public String text = "";
        public boolean done;
        public long doneAt;
        public String doneVersion = "";
        /** bis 1.7: wann zum Senden im Browser geöffnet, 0 = nie */
        public long sent;
        /** soll an den Server, ist aber noch nicht angekommen */
        public boolean queued;
        /** wann beim Server angekommen, 0 = noch nicht */
        public long delivered;
        /** Nummer des GitHub-Issues, 0 = keine */
        public int number;
    }

    private final File file;
    public final List<Wunsch> list = new ArrayList<>();

    public Wuensche(File file) throws IOException {
        this.file = file;
        if (!file.exists()) return;
        try {
            JSONArray all = new JSONArray(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            for (int i = 0; i < all.length(); i++) {
                JSONObject o = all.getJSONObject(i);
                Wunsch w = new Wunsch();
                w.id = o.getLong("id");
                w.created = o.getLong("created");
                w.version = o.optString("version");
                w.text = o.getString("text");
                w.done = o.optBoolean("done");
                w.doneAt = o.optLong("doneAt");
                w.doneVersion = o.optString("doneVersion");
                w.sent = o.optLong("sent");
                w.queued = o.optBoolean("queued");
                w.delivered = o.optLong("delivered");
                w.number = o.optInt("number");
                list.add(w);
            }
        } catch (JSONException x) {
            // unlesbare Datei beiseitelegen, statt sie beim nächsten Speichern zu überschreiben
            list.clear();
            Files.move(file.toPath(), new File(file.getParentFile(),
                    Dateien.freeName(file.getParentFile(), file.getName() + ".kaputt")).toPath());
        }
    }

    public Wunsch find(long id) {
        for (Wunsch w : list) if (w.id == id) return w;
        return null;
    }

    public Wunsch add(String text, String version, long now) throws IOException {
        Wunsch w = new Wunsch();
        w.id = now;
        while (find(w.id) != null) w.id++;
        w.created = now;
        w.version = version;
        w.text = text;
        list.add(0, w);
        save();
        return w;
    }

    public void remove(Wunsch w) throws IOException {
        list.remove(w);
        save();
    }

    public void save() throws IOException {
        JSONArray all = new JSONArray();
        try {
            for (Wunsch w : list) {
                all.put(new JSONObject().put("id", w.id).put("created", w.created).put("version", w.version)
                        .put("text", w.text).put("done", w.done).put("doneAt", w.doneAt)
                        .put("doneVersion", w.doneVersion).put("sent", w.sent)
                        .put("queued", w.queued).put("delivered", w.delivered).put("number", w.number));
            }
        } catch (JSONException x) {
            throw new IOException(x);
        }
        File tmp = new File(file.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(all.toString().getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        }
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
