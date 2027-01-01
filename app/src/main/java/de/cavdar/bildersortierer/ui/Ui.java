package de.cavdar.bildersortierer.ui;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import de.cavdar.bildersortierer.R;

final class Ui {
    static final String[] LOOKS = {"Klassisch", "Dunkel", "Blau", "Kontrast", "Kapadokien", "Bosporus", "Yayla"};
    /** ab hier Spiele-Look */
    static final int SPIEL = 4;

    static final String[] LOOK_TEXTS = {"die Farben der App", "angenehm am Abend", "hell, mit Türkisblau",
            "schwarz auf weiß, gut lesbar", "Spiele-Look mit Ballons", "Spiele-Look bei Nacht",
            "Spiele-Look in den Bergen"};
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
                : look >= SPIEL ? AppCompatDelegate.MODE_NIGHT_NO : AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        // die Bildansicht bleibt dunkel und schlicht: dort zählt das Bild
        if (look >= SPIEL && !(a instanceof ViewerActivity)) a.getTheme().applyStyle(R.style.Look_Spiel, true);
        a.getTheme().applyStyle(style(look), true);
    }

    static int style(int look) {
        switch (look) {
            case 2: return R.style.Look_Blau;
            case 3: return R.style.Look_Kontrast;
            case 4: return R.style.Look_Kapadokya;
            case 5: return R.style.Look_Bogaz;
            case 6: return R.style.Look_Yayla;
            default: return R.style.Look_Klassisch;
        }
    }

    static boolean spiel(Context c) {
        return chosenLook(c) >= SPIEL;
    }

    static Welt welt(Context c, int look, float focus) {
        return new Welt(BitmapFactory.decodeResource(c.getResources(), look == 4 ? R.drawable.welt_kapadokya
                : look == 5 ? R.drawable.welt_bogaz : R.drawable.welt_yayla), focus);
    }

    /**
     * Spiele-Look: die Welt füllt das Fenster, die Inhalte liegen als helle Tafeln davor. {@code free} bleibt
     * ohne Tafel (Startseite).
     */
    static void tafeln(Activity a, View free) {
        ViewGroup root = a.findViewById(R.id.root);
        if (root == null || !spiel(a) || a instanceof ViewerActivity) return;
        a.getWindow().setBackgroundDrawable(welt(a, chosenLook(a), 1f));
        View header = a.findViewById(R.id.header);
        if (header == null) { // Ordnerwahl: eine Tafel um alles
            root.setBackgroundColor(color(a, R.attr.cBg));
            return;
        }
        float d = a.getResources().getDisplayMetrics().density;
        for (int i = 0; i < root.getChildCount(); i++) {
            View v = root.getChildAt(i);
            if (v == header || v == free) continue;
            if (!(v instanceof ScrollView) && v.getId() != R.id.work) {
                if (v.getBackground() == null) v.setBackgroundColor(color(a, R.attr.cBg));
                continue;
            }
            GradientDrawable sheet = new GradientDrawable();
            sheet.setColor(color(a, R.attr.cBg));
            sheet.setStroke(Math.round(3 * d), 0xFFFFFFFF);
            sheet.setCornerRadius(24 * d);
            v.setBackground(sheet);
            v.setClipToOutline(true);
            ViewGroup.MarginLayoutParams p = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
            p.setMargins(Math.round(8 * d), Math.round(8 * d), Math.round(8 * d), Math.round(8 * d));
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop() + Math.round(4 * d), v.getPaddingRight(),
                    v.getPaddingBottom() + Math.round(4 * d));
        }
    }

    /** dunkles Schild für Schrift, die frei auf der Welt liegt */
    static void schild(TextView t) {
        float d = t.getResources().getDisplayMetrics().density;
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF1B1030);
        g.setCornerRadius(18 * d);
        t.setBackground(g);
        t.setTextColor(0xFFFFFFFF);
        t.setPadding(Math.round(14 * d), Math.round(6 * d), Math.round(14 * d), Math.round(6 * d));
    }

    private static final int[][] KACHELN = {{0xFFFF8B7B, 0xFFE5303F, 0xFF8A1022}, {0xFFE58CFF, 0xFFA63AE0, 0xFF5F1590},
            {0xFF57C7FF, 0xFF1479E6, 0xFF0A4080}, {0xFFFFD84A, 0xFFF29B00, 0xFF8A4600}, {0xFF8EE53F, 0xFF37A80F, 0xFF1C6A06}};

    /** bunte Spielkachel mit Kante, weiße Schrift mit Umriss */
    static void kachel(View card, int number, TextView... texts) {
        int[] c = KACHELN[number % KACHELN.length];
        float d = card.getResources().getDisplayMetrics().density;
        GradientDrawable edge = new GradientDrawable();
        edge.setColor(c[2]);
        edge.setCornerRadius(24 * d);
        GradientDrawable face = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{c[0], c[1], c[1]});
        face.setCornerRadius(24 * d);
        LayerDrawable both = new LayerDrawable(new Drawable[]{edge, face});
        both.setLayerInset(1, 0, 0, 0, Math.round(6 * d));
        card.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), both, null));
        for (TextView t : texts) {
            t.setTextColor(0xFFFFFFFF);
            t.setShadowLayer(3 * d, 0, 1.5f * d, c[2]);
        }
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
        a.findViewById(R.id.ende).setOnClickListener(v -> a.finishAffinity());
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
