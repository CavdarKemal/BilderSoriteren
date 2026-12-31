package de.cavdar.bildersortierer.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/** Rahmen zum Zuschneiden über dem Bild: an den Ecken ziehen oder in der Mitte verschieben. */
public class CropView extends View {
    private static final float MIN = 0.05f;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float grip;
    /** Lage des Bildes innerhalb dieser Ansicht */
    private final RectF image = new RectF();
    /** Ausschnitt in Anteilen des Bildes; gehört dem Aufrufer */
    private RectF crop;
    private int imageWidth, imageHeight;
    private int handle = -1;
    private float lastX, lastY;

    public CropView(Context c, AttributeSet a) {
        super(c, a);
        grip = 28 * getResources().getDisplayMetrics().density;
    }

    void show(RectF crop, int imageWidth, int imageHeight) {
        this.crop = crop;
        this.imageWidth = imageWidth;
        this.imageHeight = imageHeight;
        invalidate();
    }

    /** Jedes Mal neu: die Ansicht ändert ihre Höhe, wenn die Werkzeugleiste umbricht. */
    private boolean place() {
        if (crop == null || imageWidth <= 0 || getWidth() == 0) return false;
        // derselbe Rand wie bei der Vorschau darunter, so passen auch die Eckpunkte ganz ins Bild
        float margin = 16 * getResources().getDisplayMetrics().density;
        float scale = Math.min((getWidth() - 2 * margin) / imageWidth, (getHeight() - 2 * margin) / imageHeight);
        float w = imageWidth * scale, h = imageHeight * scale;
        image.set((getWidth() - w) / 2, (getHeight() - h) / 2, (getWidth() + w) / 2, (getHeight() + h) / 2);
        return !image.isEmpty();
    }

    private RectF frame() {
        return new RectF(image.left + crop.left * image.width(), image.top + crop.top * image.height(),
                image.left + crop.right * image.width(), image.top + crop.bottom * image.height());
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!place()) return;
        RectF f = frame();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xA0000000);
        canvas.drawRect(image.left, image.top, image.right, f.top, paint);
        canvas.drawRect(image.left, f.bottom, image.right, image.bottom, paint);
        canvas.drawRect(image.left, f.top, f.left, f.bottom, paint);
        canvas.drawRect(f.right, f.top, image.right, f.bottom, paint);
        paint.setColor(0xFFFFFFFF);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(grip / 14);
        canvas.drawRect(f, paint);
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 4; i++) {
            canvas.drawCircle((i & 1) == 0 ? f.left : f.right, (i & 2) == 0 ? f.top : f.bottom, grip / 3, paint);
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!place()) return false;
        float x = e.getX(), y = e.getY();
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            RectF f = frame();
            handle = -1;
            for (int i = 0; i < 4; i++) {
                if (Math.hypot(x - ((i & 1) == 0 ? f.left : f.right), y - ((i & 2) == 0 ? f.top : f.bottom)) < grip) {
                    handle = i;
                }
            }
            if (handle < 0 && f.contains(x, y)) handle = 4;
        } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE && handle >= 0) {
            drag(handle, (x - lastX) / image.width(), (y - lastY) / image.height());
            invalidate();
        }
        lastX = x;
        lastY = y;
        return handle >= 0;
    }

    private void drag(int which, float dx, float dy) {
        if (which == 4) {
            dx = Math.max(-crop.left, Math.min(1 - crop.right, dx));
            dy = Math.max(-crop.top, Math.min(1 - crop.bottom, dy));
            crop.offset(dx, dy);
            return;
        }
        if ((which & 1) == 0) crop.left = Math.max(0, Math.min(crop.right - MIN, crop.left + dx));
        else crop.right = Math.min(1, Math.max(crop.left + MIN, crop.right + dx));
        if ((which & 2) == 0) crop.top = Math.max(0, Math.min(crop.bottom - MIN, crop.top + dy));
        else crop.bottom = Math.min(1, Math.max(crop.top + MIN, crop.bottom + dy));
    }
}
