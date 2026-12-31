package de.cavdar.bildersortierer.ui;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;

import de.cavdar.bildersortierer.core.Aehnlich;
import de.cavdar.bildersortierer.core.Bild;

import java.io.IOException;

/** Liest ein Bild verkleinert für den Ähnlichkeitsvergleich. */
final class Fotos {
    /** null, wenn das Bild nicht lesbar ist */
    static Aehnlich.Abdruck print(Bild e) {
        String path = e.file.getPath();
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, o);
        int width = o.outWidth, height = o.outHeight;
        if (width <= 0 || height <= 0) return null;
        o.inJustDecodeBounds = false;
        o.inSampleSize = 1;
        while (Math.max(width, height) / (o.inSampleSize * 2) >= 128) o.inSampleSize *= 2;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap small = BitmapFactory.decodeFile(path, o);
        if (small == null) return null;
        int turn = 0;
        try {
            int orientation = new ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
            if (orientation == ExifInterface.ORIENTATION_ROTATE_90) turn = 90;
            else if (orientation == ExifInterface.ORIENTATION_ROTATE_180) turn = 180;
            else if (orientation == ExifInterface.ORIENTATION_ROTATE_270) turn = 270;
        } catch (IOException ignored) {
            // ohne Angaben gilt das Bild als richtig herum
        }
        if (turn != 0) {
            Matrix m = new Matrix();
            m.postRotate(turn);
            small = Bitmap.createBitmap(small, 0, 0, small.getWidth(), small.getHeight(), m, true);
        }
        int w = small.getWidth(), h = small.getHeight();
        int[] pixels = new int[w * h];
        small.getPixels(pixels, 0, w, 0, 0, w, h);
        return new Aehnlich.Abdruck(pixels, w, h, (long) width * height);
    }

    private Fotos() {}
}
