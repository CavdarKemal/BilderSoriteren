package de.cavdar.bildersortierer.ui;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.util.TypedValue;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import de.cavdar.bildersortierer.R;

final class Ui {
    static final String[] LOOKS = {"Klassisch", "Dunkel", "Blau", "Kontrast"};

    static final String[] LOOK_TEXTS = {"die Farben der App", "angenehm am Abend", "hell, mit Türkisblau",
            "schwarz auf weiß, gut lesbar"};
    static final String[] SIZES = {"Normal", "Groß", "Sehr groß"};
    static final float[] ZOOM = {1f, 1.15f, 1.3f};

    static int chosenSize(Context c) {
        return c.getSharedPreferences("einstellungen", Context.MODE_PRIVATE).getInt("groesse", 0);
    }

    static int chosenLook(Context c) {
        return c.getSharedPreferences("einstellungen", Context.MODE_PRIVATE).getInt("look", 0);
    }

    /** Vor super.onCreate aufrufen. */
    static void look(Activity a) {
        int look = chosenLook(a);
        AppCompatDelegate.setDefaultNightMode(look == 1 ? AppCompatDelegate.MODE_NIGHT_YES
                : AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        a.getTheme().applyStyle(style(look), true);
    }

    static int style(int look) {
        return look == 2 ? R.style.Look_Blau : look == 3 ? R.style.Look_Kontrast : R.style.Look_Klassisch;
    }

    static int color(Context c, int attr) {
        TypedValue value = new TypedValue();
        c.getTheme().resolveAttribute(attr, value, true);
        return value.data;
    }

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
