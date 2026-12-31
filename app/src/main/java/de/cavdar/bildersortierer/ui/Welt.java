package de.cavdar.bildersortierer.ui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/** Die gemalte Welt hinter dem Spiele-Look: füllt die Fläche ohne Verzerren, der Boden bleibt unten. */
final class Welt extends Drawable {
    private final Bitmap picture;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);

    /** welcher Teil bei Überhang zu sehen ist: 0 = oben, 1 = unten */
    private final float focus;

    Welt(Bitmap picture, float focus) {
        this.picture = picture;
        this.focus = focus;
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        float scale = Math.max((float) b.width() / picture.getWidth(), (float) b.height() / picture.getHeight());
        Matrix m = new Matrix();
        m.setScale(scale, scale);
        m.postTranslate(b.left + (b.width() - picture.getWidth() * scale) / 2, b.top + (b.height() - picture.getHeight() * scale) * focus);
        canvas.save();
        canvas.clipRect(b);
        canvas.drawBitmap(picture, m, paint);
        canvas.restore();
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
        paint.setColorFilter(filter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.OPAQUE;
    }
}
