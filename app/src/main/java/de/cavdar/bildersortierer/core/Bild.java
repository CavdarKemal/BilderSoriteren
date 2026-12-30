package de.cavdar.bildersortierer.core;

import java.io.File;

/** Ein Bild in der Liste. {@code path} ist der Unterordner relativ zum gewählten Ordner ("" = Hauptordner). */
public final class Bild {
    public File file;
    public String path;
    public long size;
    public long modified;
    public String group = "";
    public boolean manual;
    public boolean selected;
    public boolean trashed;
    /** aus dem zweiten Ordner eines Vergleichs */
    public boolean second;

    public Bild(File file, String path) {
        this.file = file;
        this.path = path;
        this.size = file.length();
        this.modified = file.lastModified();
    }

    public String name() {
        return file.getName();
    }
}
