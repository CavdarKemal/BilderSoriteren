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
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Die Wunschliste, gespeichert auf dem Gerät. Neueste Wünsche stehen vorn. */
public final class Wuensche {
    public static final int MIN = 3;
    /** Höchstlänge eines Wunsches */
    public static final int MAX = 1500;
    /** Anhänge je Wunsch und Höchstgröße; der Server prüft dasselbe */
    public static final int DATEIEN = 3;
    public static final long JE_DATEI = 10L * 1024 * 1024;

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
        /** wie viele Dateien angehängt wurden */
        public int files;
        /** "Android" oder "Web": wo der Wunsch entstanden ist */
        public String platform = "Android";
        /** wann „erledigt“ zuletzt gesetzt wurde; der neuere Stand gewinnt */
        public long stand;
        /** Stand noch nicht beim Server */
        public boolean standOffen;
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
                w.files = o.optInt("files");
                w.platform = o.optString("platform", "Android");
                w.stand = o.optLong("stand");
                w.standOffen = o.optBoolean("standOffen");
                list.add(w);
            }
        } catch (JSONException x) {
            // unlesbare Datei beiseitelegen, statt sie beim nächsten Speichern zu überschreiben
            list.clear();
            Files.move(file.toPath(), new File(file.getParentFile(),
                    Dateien.freeName(file.getParentFile(), file.getName() + ".kaputt")).toPath());
        }
    }

    /** Ordner mit den Kopien der Anhänge, 0 = für den Wunsch, der gerade geschrieben wird */
    public File anhangOrdner(long id) {
        return new File(file.getParentFile(), "anhang/" + id);
    }

    public List<File> anhaenge(long id) {
        File[] all = anhangOrdner(id).listFiles();
        if (all == null) return new ArrayList<>();
        Arrays.sort(all);
        return new ArrayList<>(Arrays.asList(all));
    }

    /** Löscht die eigenen Kopien; die ausgewählten Dateien bleiben, wo sie sind. */
    public void vergiss(long id) {
        for (File f : anhaenge(id)) f.delete();
        anhangOrdner(id).delete();
    }

    /** Auf diesem Gerät entfernte Wünsche; der Abgleich holt sie nicht wieder. */
    private File entferntDatei() {
        return new File(file.getPath() + ".entfernt");
    }

    private Set<String> entfernt() throws IOException {
        File f = entferntDatei();
        return f.exists() ? new HashSet<>(Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) : new HashSet<>();
    }

    private void merkeEntfernt(long id) throws IOException {
        Files.write(entferntDatei().toPath(), (id + "\n").getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    /** Früher als erledigt markierte Wünsche haben noch keinen Stand; so erfährt die andere App davon. */
    public void ergaenzeStand() {
        for (Wunsch w : list) {
            if (w.done && w.stand == 0 && w.delivered > 0) {
                w.stand = w.doneAt > 0 ? w.doneAt : 1;
                w.standOffen = true;
            }
        }
    }

    /** Übernimmt die Liste vom Server: Unbekanntes kommt dazu, beim „erledigt“ gewinnt der neuere Stand. */
    public void abgleichen(JSONArray server) throws IOException, JSONException {
        Set<String> weg = entfernt();
        for (int i = 0; i < server.length(); i++) {
            JSONObject o = server.getJSONObject(i);
            long id = Long.parseLong(o.getString("id"));
            if (weg.contains(String.valueOf(id))) continue;
            Wunsch w = find(id);
            if (w == null) {
                w = new Wunsch();
                w.id = id;
                w.created = id; // die Kennung ist der Zeitpunkt des Anlegens
                w.platform = o.optString("platform", "Android");
                w.version = o.optString("version");
                w.text = o.getString("text");
                w.delivered = o.optLong("received", id);
                w.files = o.optInt("files");
                list.add(w);
                apply(w, o);
            } else {
                // hier geändert und noch nicht gesendet: die eigene Fassung bleibt
                if (w.delivered > 0 && !w.queued) w.text = o.getString("text");
                if (o.optLong("stand") > w.stand || (w.stand == 0 && o.optBoolean("done"))) apply(w, o);
            }
            if (w.delivered > 0 && !w.queued && o.optInt("number") > 0) w.number = o.optInt("number");
        }
        Collections.sort(list, (a, b) -> Long.compare(b.created, a.created));
        save();
    }

    private static void apply(Wunsch w, JSONObject o) {
        w.done = o.optBoolean("done");
        w.doneAt = o.optLong("doneAt");
        w.doneVersion = o.optString("doneVersion");
        w.stand = o.optLong("stand");
        w.standOffen = false;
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
        File ordner = anhangOrdner(w.id);
        vergiss(w.id);
        if (!anhaenge(0).isEmpty() && anhangOrdner(0).renameTo(ordner)) w.files = anhaenge(w.id).size();
        list.add(0, w);
        save();
        return w;
    }

    public void remove(Wunsch w) throws IOException {
        list.remove(w);
        merkeEntfernt(w.id);
        save();
        vergiss(w.id);
    }

    public void save() throws IOException {
        JSONArray all = new JSONArray();
        try {
            for (Wunsch w : list) {
                all.put(new JSONObject().put("id", w.id).put("created", w.created).put("version", w.version)
                        .put("text", w.text).put("done", w.done).put("doneAt", w.doneAt)
                        .put("doneVersion", w.doneVersion).put("sent", w.sent)
                        .put("queued", w.queued).put("delivered", w.delivered).put("number", w.number).put("files", w.files).put("platform", w.platform)
                        .put("stand", w.stand).put("standOffen", w.standOffen));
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
