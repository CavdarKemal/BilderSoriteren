package de.cavdar.bildersortierer.ui;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.button.MaterialButton;

import java.io.IOException;

import de.cavdar.bildersortierer.R;

/** Einstellungen wie in den anderen Apps: Aussehen als Kacheln, Schriftgröße, darunter was nur diese App hat. */
public class SettingsActivity extends Seite {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_settings);
        Ui.header(this);
        findViewById(R.id.about).setVisibility(View.GONE);
        findViewById(R.id.close).setOnClickListener(v -> finish());

        LinearLayout looks = findViewById(R.id.looks);
        LinearLayout row = null;
        for (int i = 0; i < Ui.LOOKS.length; i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(this);
                row.setWeightSum(2); // eine einzelne letzte Kachel bleibt halb breit
                looks.addView(row, -1, -2);
            }
            LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -1, 1);
            cell.setMargins(dp(4), dp(4), dp(4), dp(4));
            row.addView(tile(i), cell);
        }

        com.google.android.material.chip.ChipGroup sizes = findViewById(R.id.sizes);
        for (int i = 0; i < Ui.SIZES.length; i++) {
            int size = i;
            boolean on = i == Ui.chosenSize(this);
            MaterialButton b = new MaterialButton(this, null, on
                    ? com.google.android.material.R.attr.materialButtonStyle
                    : com.google.android.material.R.attr.materialButtonOutlinedStyle);
            b.setText(Ui.SIZES[i]);
            b.setSelected(on);
            b.setOnClickListener(v -> choose("groesse", size, Ui.chosenSize(this)));
            sizes.addView(b);
        }

        findViewById(R.id.password).setOnClickListener(v -> {
            try {
                WunschActivity.askPassword(this, WunschPost.get(this), () -> {});
            } catch (IOException x) {
                Toast.makeText(this, "Wunschliste nicht lesbar: " + x.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void choose(String key, int value, int old) {
        if (value == old) return;
        getSharedPreferences("einstellungen", MODE_PRIVATE).edit().putInt(key, value).apply();
        recreate();
    }

    /** Eine Kachel in den Farben ihres Aussehens: Kopfzeile, Karte mit Titel und Knopf. */
    private View tile(int look) {
        Context app = getApplicationContext();
        Configuration config = new Configuration(app.getResources().getConfiguration());
        if (look == 1 || look >= Ui.SPIEL) {
            config.uiMode = config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK
                    | (look == 1 ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
        }
        Context colors = new ContextThemeWrapper(app.createConfigurationContext(config), R.style.Thema);
        colors.getTheme().applyStyle(Ui.style(look), true);

        boolean on = look == Ui.chosenLook(this);
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(10), dp(10), dp(10), dp(10));
        tile.setBackground(box(Ui.color(this, R.attr.cPanel), Ui.color(this, on ? R.attr.cMark : R.attr.cLine),
                on ? 3 : 1));
        tile.setSelected(on);
        tile.setContentDescription(Ui.LOOKS[look] + ", " + Ui.LOOK_TEXTS[look] + (on ? ", gewählt" : ""));
        tile.setOnClickListener(v -> choose("look", look, Ui.chosenLook(this)));

        LinearLayout picture = new LinearLayout(this);
        picture.setOrientation(LinearLayout.VERTICAL);
        picture.setBackground(look >= Ui.SPIEL ? Ui.welt(this, look, 0.28f)
                : box(Ui.color(colors, R.attr.cBg), Ui.color(colors, R.attr.cLine), 1));
        picture.setPadding(dp(1), dp(1), dp(1), dp(1));
        picture.addView(bar(Ui.color(colors, R.attr.cHeadTop)), -1, dp(12));
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(6), dp(6), dp(6), dp(6));
        card.setBackground(box(Ui.color(colors, R.attr.cPanel), Ui.color(colors, R.attr.cLine), 1));
        card.addView(bar(Ui.color(colors, R.attr.cTitle)), dp(48), dp(5));
        LinearLayout.LayoutParams button = new LinearLayout.LayoutParams(dp(30), dp(10));
        button.topMargin = dp(6);
        card.addView(bar(Ui.color(colors, R.attr.cMark)), button);
        LinearLayout.LayoutParams inner = new LinearLayout.LayoutParams(-1, -2);
        inner.setMargins(dp(6), dp(6), dp(6), dp(6));
        picture.addView(card, inner);
        tile.addView(picture, -1, -2);

        TextView name = text(Ui.LOOKS[look], 15, R.attr.cInk);
        name.setTypeface(null, Typeface.BOLD);
        tile.addView(name);
        tile.addView(text(Ui.LOOK_TEXTS[look], 12, R.attr.cSoft));
        return tile;
    }

    private View bar(int color) {
        View v = new View(this);
        v.setBackgroundColor(color);
        return v;
    }

    private TextView text(String value, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(sp);
        t.setTextColor(Ui.color(this, color));
        return t;
    }

    private GradientDrawable box(int fill, int line, int width) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setStroke(dp(width), line);
        d.setCornerRadius(dp(8));
        return d;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
