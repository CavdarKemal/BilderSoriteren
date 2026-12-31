package de.cavdar.bildersortierer.ui;

import android.content.Context;
import android.os.Environment;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

/** Interner Speicher, USB-Sticks und Speicherkarten. */
final class Speicher {
    /** Stamm-Ordner → Name, der interne Speicher zuerst. */
    static Map<File, String> all(Context c) {
        Map<File, String> out = new LinkedHashMap<>();
        File primary = Environment.getExternalStorageDirectory();
        out.put(primary, "Interner Speicher");
        StorageManager manager = c.getSystemService(StorageManager.class);
        if (manager != null) {
            for (StorageVolume v : manager.getStorageVolumes()) {
                File dir = v.getDirectory(); // null, solange nicht eingehängt
                if (!v.isPrimary() && dir != null) out.put(dir, v.getDescription(c));
            }
        }
        // zur Sicherheit: was unter /storage lesbar ist, aber oben nicht gemeldet wurde
        File[] more = new File("/storage").listFiles();
        if (more != null) {
            for (File f : more) {
                String n = f.getName();
                if (!n.equals("emulated") && !n.equals("self") && f.list() != null && !out.containsKey(f)) {
                    out.put(f, "USB " + n);
                }
            }
        }
        return out;
    }

    static boolean inside(File root, File f) {
        return f.equals(root) || f.getPath().startsWith(root.getPath() + "/");
    }

    /** Stamm des Speichers, auf dem die Datei liegt; im Zweifel der interne. */
    static File rootOf(Context c, File f) {
        for (File root : all(c).keySet()) if (inside(root, f)) return root;
        return Environment.getExternalStorageDirectory();
    }

    /** z. B. "Interner Speicher/DCIM" */
    static String path(Context c, File f) {
        for (Map.Entry<File, String> v : all(c).entrySet()) {
            if (inside(v.getKey(), f)) return v.getValue() + f.getPath().substring(v.getKey().getPath().length());
        }
        return f.getPath();
    }

    private Speicher() {}
}
