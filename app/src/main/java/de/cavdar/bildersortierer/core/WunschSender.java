package de.cavdar.bildersortierer.core;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;

/** Schickt einen Wunsch an den Wunsch-Server. Übertragen werden Kennung, Text, Versionsnummer und die Dateien, die man selbst angehängt hat. */
public final class WunschSender {
    public static final String URL = "https://bildersortierer-wunsch.kemal-a67.workers.dev";

    public static final class Antwort {
        public final boolean ok;
        /** Kennwort abgelehnt */
        public final boolean denied;
        /** Nummer des GitHub-Issues, 0 = nur auf dem Server gespeichert */
        public final int number;
        public final String error;

        Antwort(boolean ok, boolean denied, int number, String error) {
            this.ok = ok;
            this.denied = denied;
            this.number = number;
            this.error = error;
        }
    }

    public static Antwort send(String url, String password, long id, String text, String version) {
        return send(url, password, id, text, version, Collections.emptyList());
    }

    /** Erst der Wunsch, dann jede Datei. Scheitert eine, gilt alles als nicht gesendet; Wiederholen ist harmlos. */
    public static Antwort send(String url, String password, long id, String text, String version, List<File> files) {
        return send(url, password, id, text, version, files, "Android");
    }

    public static Antwort send(String url, String password, long id, String text, String version, List<File> files,
                               String platform) {
        Antwort wish = wunsch(url, password, id, text, version, files.size(), platform);
        for (int n = 0; wish.ok && n < files.size(); n++) {
            Antwort file = datei(url + (url.endsWith("/") ? "" : "/") + "anhang?platform=" + platform + "&id=" + id + "&n=" + n,
                    password, files.get(n));
            if (!file.ok) return file;
        }
        return wish;
    }

    /** POST an einen Unterpfad (liste, stand); liefert die Antwort oder wirft. */
    public static JSONObject ruf(String url, String password, String path, JSONObject body) throws IOException, JSONException {
        HttpURLConnection c = (HttpURLConnection) new URL(url + (url.endsWith("/") ? "" : "/") + path).openConnection();
        try {
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            c.setInstanceFollowRedirects(false);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("Authorization", "Bearer " + password);
            try (OutputStream out = c.getOutputStream()) {
                out.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            int status = c.getResponseCode();
            if (status != 200) throw new IOException(status == 401 ? "Das Kennwort ist falsch." : "Server meldet Fehler " + status);
            try (InputStream in = c.getInputStream()) {
                java.io.ByteArrayOutputStream all = new java.io.ByteArrayOutputStream();
                byte[] part = new byte[4096];
                for (int n; (n = in.read(part)) > 0 && all.size() < 2_000_000; ) all.write(part, 0, n);
                return new JSONObject(all.toString("UTF-8"));
            }
        } finally {
            c.disconnect();
        }
    }

    private static Antwort datei(String url, String password, File file) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            try {
                c.setConnectTimeout(15000);
                c.setReadTimeout(60000);
                c.setInstanceFollowRedirects(false);
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setFixedLengthStreamingMode(file.length());
                c.setRequestProperty("Content-Type", "application/octet-stream");
                c.setRequestProperty("Authorization", "Bearer " + password);
                c.setRequestProperty("X-Name", URLEncoder.encode(file.getName(), "UTF-8").replace("+", "%20"));
                try (OutputStream out = c.getOutputStream()) {
                    Files.copy(file.toPath(), out);
                }
                int status = c.getResponseCode();
                if (status == 200) return new Antwort(true, false, 0, null);
                if (status == 401) return new Antwort(false, true, 0, "Das Kennwort ist falsch.");
                return new Antwort(false, false, 0, status == 413 ? "Ein Anhang ist zu groß"
                        : status == 507 ? "Die Ablage für Anhänge ist voll" : "Server meldet Fehler " + status);
            } finally {
                c.disconnect();
            }
        } catch (IOException x) {
            return new Antwort(false, false, 0, "Anhang nicht übertragen");
        }
    }

    private static Antwort wunsch(String url, String password, long id, String text, String version, int files,
                                  String platform) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            try {
                c.setConnectTimeout(15000);
                c.setReadTimeout(20000);
                c.setInstanceFollowRedirects(false);
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                c.setRequestProperty("Authorization", "Bearer " + password);
                byte[] body = new JSONObject().put("id", String.valueOf(id)).put("text", text)
                        .put("version", version).put("platform", platform).put("files", files)
                        .toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream out = c.getOutputStream()) {
                    out.write(body);
                }
                int status = c.getResponseCode();
                if (status == 401) return new Antwort(false, true, 0, "Das Kennwort ist falsch.");
                if (status != 200) return new Antwort(false, false, 0, "Server meldet Fehler " + status);
                try (InputStream in = c.getInputStream()) {
                    java.io.ByteArrayOutputStream all = new java.io.ByteArrayOutputStream();
                    byte[] part = new byte[1024];
                    for (int n; (n = in.read(part)) > 0 && all.size() < 4096; ) all.write(part, 0, n);
                    JSONObject answer = new JSONObject(all.toString("UTF-8"));
                    if (!answer.getBoolean("ok")) return new Antwort(false, false, 0, "Nicht angenommen");
                    return new Antwort(true, false, answer.optInt("number", 0), null);
                }
            } finally {
                c.disconnect();
            }
        } catch (IOException x) {
            return new Antwort(false, false, 0, "Keine Verbindung");
        } catch (JSONException | IllegalArgumentException x) {
            return new Antwort(false, false, 0, "Unerwartete Antwort");
        }
    }

    private WunschSender() {}
}
