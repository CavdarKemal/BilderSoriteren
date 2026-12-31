package de.cavdar.bildersortierer.ui;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

/** Grundlage aller Seiten: zeigt Aussehen und Schriftgröße und baut sich neu auf, wenn sie sich geändert haben. */
public class Seite extends AppCompatActivity {
    private int shown;

    @Override
    protected void attachBaseContext(Context base) {
        float zoom = Ui.ZOOM[Ui.chosenSize(base)];
        if (zoom != 1) { // kommt zur Schriftgröße des Handys dazu
            Configuration bigger = new Configuration();
            bigger.fontScale = base.getResources().getConfiguration().fontScale * zoom;
            base = base.createConfigurationContext(bigger);
        }
        super.attachBaseContext(base);
    }

    @Override
    protected void onCreate(Bundle state) {
        Ui.look(this);
        shown = chosen();
        super.onCreate(state);
    }

    @Override
    protected void onPostCreate(Bundle state) {
        super.onPostCreate(state);
        Ui.tafeln(this, freeArea());
    }

    /** Teil der Seite, der im Spiele-Look ohne Tafel direkt auf der Welt liegt. */
    protected android.view.View freeArea() {
        return null;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (shown != chosen()) recreate();
    }

    private int chosen() {
        return Ui.chosenLook(this) * 10 + Ui.chosenSize(this);
    }
}
