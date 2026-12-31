package de.cavdar.bildersortierer.core;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Schickt einen Wunsch an den Wunsch-Server. Übertragen werden nur Kennung, Text und Versionsnummer. */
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
                        .put("version", version).put("platform", "Android")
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
