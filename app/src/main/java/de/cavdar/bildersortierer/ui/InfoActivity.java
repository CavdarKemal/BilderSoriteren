package de.cavdar.bildersortierer.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import de.cavdar.bildersortierer.R;

/** "Über das Projekt" und "Anleitung". */
public class InfoActivity extends Seite {
    static final String HELP = "help";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_info);
        Ui.header(this);
        boolean help = getIntent().getBooleanExtra(HELP, false);
        findViewById(R.id.aboutPage).setVisibility(help ? View.GONE : View.VISIBLE);
        findViewById(R.id.helpPage).setVisibility(help ? View.VISIBLE : View.GONE);
        findViewById(R.id.about).setVisibility(help ? View.VISIBLE : View.GONE);
        findViewById(R.id.about).setOnClickListener(v -> {
            startActivity(new Intent(this, InfoActivity.class));
            finish();
        });
        findViewById(R.id.close).setOnClickListener(v -> finish());
        findViewById(R.id.toHelp).setOnClickListener(v ->
                startActivity(new Intent(this, InfoActivity.class).putExtra(HELP, true)));
        findViewById(R.id.toApps).setOnClickListener(v -> {
            View apps = findViewById(R.id.apps);
            Rect r = new Rect(0, 0, apps.getWidth(), apps.getHeight());
            ScrollView scroll = findViewById(R.id.scroll);
            scroll.offsetDescendantRectToMyCoords(apps, r);
            scroll.smoothScrollTo(0, r.top);
        });
        link(R.id.namazApk, "https://namaz-apk.kemal-a67.workers.dev/NamazTutor.apk");
        link(R.id.digital, "https://digital-simulator.kemal-a67.workers.dev/");
        link(R.id.digitalApk, "https://digital-simulator-apk.kemal-a67.workers.dev/digital-simulator.apk");
        link(R.id.web, "https://cavdarkemal.github.io/BilderSoriteren/");
        link(R.id.baglamaApk, "https://baglama-apk.kemal-a67.workers.dev/Baglama.apk");
        link(R.id.baglama, "https://baglamaturkuler.kemal-a67.workers.dev/");
        link(R.id.namaz, "https://namaz-tutor.kemal-a67.workers.dev/");
        ((TextView) findViewById(R.id.build)).setText("Bilder-Sortierer v" + Ui.version(this) + " · Android");
    }

    /** Öffnet der Browser; die App selbst braucht dafür kein Internet. */
    private void link(int id, String url) {
        findViewById(id).setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (ActivityNotFoundException x) {
                Toast.makeText(this, "Kein Browser gefunden", Toast.LENGTH_SHORT).show();
            }
        });
    }
}
