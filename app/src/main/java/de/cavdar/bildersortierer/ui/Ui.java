package de.cavdar.bildersortierer.ui;

import android.view.View;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

final class Ui {
    /** Abstand zu Statusleiste, Navigationsleiste, Kamera-Aussparung und Tastatur. */
    static void insets(View root) {
        int l = root.getPaddingLeft(), t = root.getPaddingTop(), r = root.getPaddingRight(), b = root.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, all) -> {
            Insets i = all.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            v.setPadding(l + i.left, t + i.top, r + i.right, b + i.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    private Ui() {}
}
