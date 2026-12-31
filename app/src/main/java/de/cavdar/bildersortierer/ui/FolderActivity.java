package de.cavdar.bildersortierer.ui;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Environment;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ListView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.core.view.WindowCompat;

import de.cavdar.bildersortierer.R;

import java.io.File;
import java.text.Collator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Ordner-Browser ab dem internen Speicher. */
public class FolderActivity extends Seite {
    static final String PATH = "path";
    /** Wofür gewählt wird, z. B. "Quelle" */
    static final String PURPOSE = "purpose";
    private final File storage = Environment.getExternalStorageDirectory();
    private final List<String> names = new ArrayList<>();
    private ArrayAdapter<String> adapter;
    private File dir;
    private Map<File, String> volumes;
    private OnBackPressedCallback back;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_folder);
        Ui.insets(findViewById(R.id.root));
        // sonst sind Uhr und Akku im hellen Modus weiß auf hellem Grund
        boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        WindowCompat.getInsetsController(getWindow(), findViewById(R.id.root)).setAppearanceLightStatusBars(!night);
        String path = state != null ? state.getString(PATH) : getIntent().getStringExtra(PATH);
        volumes = Speicher.all(this);
        dir = path == null ? storage : new File(path);
        if (!dir.isDirectory() || volumes.keySet().stream().noneMatch(v -> Speicher.inside(v, dir))) {
            dir = storage;
        }
        ListView list = findViewById(R.id.list);
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, names);
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, i, id) -> open(dir == null
                ? new ArrayList<>(volumes.keySet()).get(i) : new File(dir, names.get(i))));
        findViewById(R.id.up).setOnClickListener(v -> up());
        String purpose = getIntent().getStringExtra(PURPOSE);
        if (purpose != null) ((Button) findViewById(R.id.pick)).setText(purpose);
        findViewById(R.id.pick).setOnClickListener(v -> {
            setResult(RESULT_OK, new Intent().putExtra(PATH, dir.getPath()));
            finish();
        });
        back = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                up();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, back);
        SharedPreferences prefs = getSharedPreferences("einstellungen", MODE_PRIVATE);
        showHidden = prefs.getBoolean("zeigen", Store.get(this).hidden);
        CheckBox box = findViewById(R.id.hidden);
        box.setChecked(showHidden);
        box.setOnCheckedChangeListener((v, on) -> {
            showHidden = on;
            prefs.edit().putBoolean("zeigen", on).apply();
            open(dir);
        });
        open(dir);
    }

    /** Über dem Stamm eines Speichers liegt die Auswahl der Speicher (dir == null). */
    private void up() {
        volumes = Speicher.all(this); // ein Stick kann inzwischen dazugekommen sein
        open(volumes.containsKey(dir) ? null : dir.getParentFile());
    }

    private boolean showHidden;

    private void open(File next) {
        dir = next;
        names.clear();
        if (dir == null) {
            names.addAll(volumes.values());
        } else {
            File[] files = dir.listFiles(f -> f.isDirectory() && (showHidden || !f.getName().startsWith(".")));
            if (files != null) for (File f : files) names.add(f.getName());
            names.sort(Collator.getInstance(Locale.GERMAN));
        }
        adapter.notifyDataSetChanged();
        boolean top = dir == null;
        findViewById(R.id.up).setEnabled(!top);
        findViewById(R.id.pick).setEnabled(!top);
        ((Button) findViewById(R.id.up)).setText(
                !top && volumes.containsKey(dir) ? "↑ Speicher wählen (USB-Stick)" : "↑ Eine Ebene höher");
        back.setEnabled(!top);
        ((TextView) findViewById(R.id.path)).setText(top ? "Speicher wählen" : Speicher.path(this, dir));
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (dir != null) out.putString(PATH, dir.getPath());
    }
}
