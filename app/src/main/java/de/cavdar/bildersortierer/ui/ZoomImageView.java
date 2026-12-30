package de.cavdar.bildersortierer.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;

import androidx.appcompat.widget.AppCompatImageView;

/** Zoomen mit zwei Fingern oder Doppeltippen; verschieben, solange vergrößert. */
public class ZoomImageView extends AppCompatImageView {
    private static final float MAX = 8f;
    private final Matrix matrix = new Matrix();
    private final ScaleGestureDetector pinch;
    private final GestureDetector gestures;
    private float zoom = 1f;

    public ZoomImageView(Context c, AttributeSet a) {
        super(c, a);
        setScaleType(ScaleType.MATRIX);
        pinch = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                zoomBy(d.getScaleFactor(), d.getFocusX(), d.getFocusY());
                return true;
            }
        });
        gestures = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                zoomBy(zoom > 1.05f ? 1f / zoom : 3f, e.getX(), e.getY());
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                if (zoom > 1f) {
                    matrix.postTranslate(-dx, -dy);
                    clamp();
                }
                return true;
            }
        });
    }

    @Override
    public void setImageDrawable(Drawable d) {
        super.setImageDrawable(d);
        if (matrix != null) reset();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        reset();
    }

    public float zoom() {
        return zoom;
    }

    private void reset() {
        Drawable d = getDrawable();
        zoom = 1f;
        matrix.reset();
        if (d != null && getWidth() > 0 && d.getIntrinsicWidth() > 0 && d.getIntrinsicHeight() > 0) {
            float scale = Math.min((float) getWidth() / d.getIntrinsicWidth(),
                    (float) getHeight() / d.getIntrinsicHeight());
            matrix.postScale(scale, scale);
            matrix.postTranslate((getWidth() - d.getIntrinsicWidth() * scale) / 2,
                    (getHeight() - d.getIntrinsicHeight() * scale) / 2);
        }
        setImageMatrix(matrix);
    }

    private void zoomBy(float factor, float x, float y) {
        float next = Math.max(1f, Math.min(MAX, zoom * factor));
        matrix.postScale(next / zoom, next / zoom, x, y);
        zoom = next;
        clamp();
    }

    private void clamp() {
        Drawable d = getDrawable();
        if (d == null) return;
        RectF r = new RectF(0, 0, d.getIntrinsicWidth(), d.getIntrinsicHeight());
        matrix.mapRect(r);
        float dx = r.width() <= getWidth() ? (getWidth() - r.width()) / 2 - r.left
                : r.left > 0 ? -r.left : r.right < getWidth() ? getWidth() - r.right : 0;
        float dy = r.height() <= getHeight() ? (getHeight() - r.height()) / 2 - r.top
                : r.top > 0 ? -r.top : r.bottom < getHeight() ? getHeight() - r.bottom : 0;
        matrix.postTranslate(dx, dy);
        setImageMatrix(matrix);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        pinch.onTouchEvent(e);
        gestures.onTouchEvent(e);
        // solange gezoomt wird, darf der Wischer nicht weiterblättern
        getParent().requestDisallowInterceptTouchEvent(zoom > 1f || e.getPointerCount() > 1);
        return true;
    }
}
