package de.cavdar.bildersortierer.ui;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.view.View;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import de.cavdar.bildersortierer.R;

final class Ui {
    static String version(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException x) {
            return "";
        }
    }

    /** Die braune Kopfzeile reicht hinter die Statusleiste, der Rest hält Abstand zu den Rändern. */
    static void header(Activity a) {
        View root = a.findViewById(R.id.root);
        View header = a.findViewById(R.id.header);
        int top = header.getPaddingTop();
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, all) -> {
            Insets i = all.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            v.setPadding(i.left, 0, i.right, i.bottom);
            header.setPadding(header.getPaddingLeft(), top + i.top, header.getPaddingRight(), header.getPaddingBottom());
            return WindowInsetsCompat.CONSUMED;
        });
        WindowCompat.getInsetsController(a.getWindow(), root).setAppearanceLightStatusBars(false);
        ((TextView) a.findViewById(R.id.version)).setText("v" + version(a));
    }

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
