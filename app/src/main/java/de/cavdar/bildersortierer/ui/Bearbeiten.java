package de.cavdar.bildersortierer.ui;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.media.ExifInterface;

import de.cavdar.bildersortierer.core.Dateien;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Locale;

/** Drehen, Zuschneiden und Verkleinern. Gespeichert wird immer eine neue Datei, das Original bleibt. */
final class Bearbeiten {
    /** Was am Bild geändert werden soll. Der Ausschnitt bezieht sich auf das schon gedrehte Bild (0 bis 1). */
    static final class Aenderung {
        int quarters;
        final RectF crop = new RectF(0, 0, 1, 1);
        int percent = 100;

        boolean any() {
            return quarters != 0 || percent != 100 || crop.left > 0.001f || crop.top > 0.001f
                    || crop.right < 0.999f || crop.bottom < 0.999f;
        }

        /** Vierteldrehung im Uhrzeigersinn (+1) oder dagegen (-1); der Ausschnitt dreht mit. */
        void turn(int direction) {
            quarters = (quarters + direction + 4) % 4;
            RectF c = new RectF(crop);
            if (direction > 0) crop.set(1 - c.bottom, c.left, 1 - c.top, c.right);
            else crop.set(c.top, 1 - c.right, c.bottom, 1 - c.left);
        }
    }

    private static final String[] TAGS = {
            ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_OFFSET_TIME, ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL, ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF, ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF, ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_EXPOSURE_TIME,
            ExifInterface.TAG_ISO_SPEED_RATINGS, ExifInterface.TAG_FOCAL_LENGTH, ExifInterface.TAG_FLASH};

    /** Bild richtig herum (laut EXIF), jede Seite durch {@code sample} geteilt; null, wenn nicht lesbar. */
    static Bitmap read(File file, int sample) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap b = BitmapFactory.decodeFile(file.getPath(), o);
        if (b == null) return null;
        Matrix m = new Matrix();
        try {
            switch (new ExifInterface(file.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                case ExifInterface.ORIENTATION_FLIP_HORIZONTAL: m.setScale(-1, 1); break;
                case ExifInterface.ORIENTATION_ROTATE_180: m.setRotate(180); break;
                case ExifInterface.ORIENTATION_FLIP_VERTICAL: m.setScale(1, -1); break;
                case ExifInterface.ORIENTATION_TRANSPOSE: m.setRotate(90); m.postScale(-1, 1); break;
                case ExifInterface.ORIENTATION_ROTATE_90: m.setRotate(90); break;
                case ExifInterface.ORIENTATION_TRANSVERSE: m.setRotate(-90); m.postScale(-1, 1); break;
                case ExifInterface.ORIENTATION_ROTATE_270: m.setRotate(270); break;
                default: return b;
            }
        } catch (IOException x) {
            return b;
        }
        return Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
    }

    /** Maße des Originals richtig herum, {0, 0} wenn nicht lesbar */
    static int[] size(File file) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), o);
        int orientation = 1;
        try {
            orientation = new ExifInterface(file.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
        } catch (IOException ignored) {
            // ohne Angaben gilt das Bild als richtig herum
        }
        int w = Math.max(0, o.outWidth), h = Math.max(0, o.outHeight);
        return orientation >= ExifInterface.ORIENTATION_TRANSPOSE ? new int[]{h, w} : new int[]{w, h};
    }

    static Bitmap turned(Bitmap b, int quarters) {
        if (quarters == 0) return b;
        Matrix m = new Matrix();
        m.setRotate(90 * quarters);
        return Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
    }

    static final class Ergebnis {
        File file;
        /** reichte der Speicher nicht, wurde in halber Auflösung gerechnet */
        boolean halved;
    }

    /** Schreibt "name (bearbeitet).ext" neben das Original, mit dessen Datum und Aufnahmeangaben. */
    static Ergebnis save(File source, Aenderung a) throws IOException {
        Ergebnis result = new Ergebnis();
        for (int sample = 1; sample <= 4; sample *= 2) {
            try {
                result.halved = sample > 1;
                result.file = write(source, a, sample);
                return result;
            } catch (OutOfMemoryError x) {
                // kleiner noch einmal versuchen
            }
        }
        throw new IOException("Das Bild ist zu groß für den Speicher");
    }

    private static File write(File source, Aenderung a, int sample) throws IOException {
        Bitmap b = read(source, sample);
        if (b == null) throw new IOException("Bild ist nicht lesbar");
        b = turned(b, a.quarters);
        int x = Math.max(0, Math.round(a.crop.left * b.getWidth()));
        int y = Math.max(0, Math.round(a.crop.top * b.getHeight()));
        int w = Math.max(1, Math.min(b.getWidth() - x, Math.round(a.crop.width() * b.getWidth())));
        int h = Math.max(1, Math.min(b.getHeight() - y, Math.round(a.crop.height() * b.getHeight())));
        b = Bitmap.createBitmap(b, x, y, w, h);
        if (a.percent < 100) {
            b = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(w * a.percent / 100f)),
                    Math.max(1, Math.round(h * a.percent / 100f)), true);
        }
        String name = source.getName();
        int dot = name.lastIndexOf('.');
        String ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);
        Bitmap.CompressFormat format;
        String end;
        if (ext.equals("png") || ext.equals("gif")) {
            format = Bitmap.CompressFormat.PNG;
            end = ".png";
        } else if (ext.equals("webp")) {
            format = Bitmap.CompressFormat.WEBP_LOSSY;
            end = ".webp";
        } else {
            format = Bitmap.CompressFormat.JPEG;
            end = ext.equals("jpg") || ext.equals("jpeg") || ext.equals("jfif") ? name.substring(dot) : ".jpg";
        }
        File dir = source.getParentFile();
        File target = new File(dir, Dateien.freeName(dir, name.substring(0, dot) + " (bearbeitet)" + end));
        if (!target.createNewFile()) throw new IOException("Ziel existiert schon");
        boolean done = false;
        try {
            try (FileOutputStream out = new FileOutputStream(target)) {
                if (!b.compress(format, 95, out)) throw new IOException("Speichern ist fehlgeschlagen");
                out.getFD().sync();
            }
            copyExif(source, target);
            target.setLastModified(source.lastModified()); // bleibt beim Sortieren nach Datum beim Original
            done = true;
        } finally {
            if (!done) target.delete();
        }
        return target;
    }

    private static void copyExif(File from, File to) {
        try {
            ExifInterface old = new ExifInterface(from.getPath());
            ExifInterface next = new ExifInterface(to.getPath());
            boolean any = false;
            for (String tag : TAGS) {
                String value = old.getAttribute(tag);
                if (value != null) {
                    next.setAttribute(tag, value);
                    any = true;
                }
            }
            if (any) next.saveAttributes();
        } catch (IOException | IllegalArgumentException ignored) {
            // die Aufnahmeangaben sind Beiwerk, das Bild ist gespeichert
        }
    }

    private Bearbeiten() {}
}
