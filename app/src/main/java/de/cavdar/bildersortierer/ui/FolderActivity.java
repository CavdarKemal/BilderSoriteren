package de.cavdar.bildersortierer.ui;

import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Environment;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;

import de.cavdar.bildersortierer.R;

import java.io.File;
import java.text.Collator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Ordner-Browser ab dem internen Speicher. */
public class FolderActivity extends AppCompatActivity {
    static final String PATH = "path";
    /** Wofür gewählt wird, z. B. "Quelle" */
    static final String PURPOSE = "purpose";
    private final File storage = Environment.getExternalStorageDirectory();
    private final List<String> names = new ArrayList<>();
    private ArrayAdapter<String> adapter;
    private File dir;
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
        dir = path == null ? storage : new File(path);
        if (!dir.isDirectory() || !(dir.equals(storage) || dir.getPath().startsWith(storage.getPath() + "/"))) {
            dir = storage;
        }
        ListView list = findViewById(R.id.list);
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, names);
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, i, id) -> open(new File(dir, names.get(i))));
        findViewById(R.id.up).setOnClickListener(v -> open(dir.getParentFile()));
        String purpose = getIntent().getStringExtra(PURPOSE);
        if (purpose != null) ((Button) findViewById(R.id.pick)).setText(purpose);
        findViewById(R.id.pick).setOnClickListener(v -> {
            setResult(RESULT_OK, new Intent().putExtra(PATH, dir.getPath()));
            finish();
        });
        back = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                open(dir.getParentFile());
            }
        };
        getOnBackPressedDispatcher().addCallback(this, back);
        open(dir);
    }

    private void open(File next) {
        dir = next;
        names.clear();
        File[] files = dir.listFiles(f -> f.isDirectory() && !f.getName().startsWith("."));
        if (files != null) for (File f : files) names.add(f.getName());
        names.sort(Collator.getInstance(Locale.GERMAN));
        adapter.notifyDataSetChanged();
        boolean top = dir.equals(storage);
        findViewById(R.id.up).setEnabled(!top);
        back.setEnabled(!top);
        ((TextView) findViewById(R.id.path)).setText(
                "Interner Speicher" + dir.getPath().substring(storage.getPath().length()));
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString(PATH, dir.getPath());
    }
}
