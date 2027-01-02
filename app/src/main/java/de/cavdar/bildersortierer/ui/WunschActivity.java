package de.cavdar.bildersortierer.ui;

import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.text.format.DateFormat;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import de.cavdar.bildersortierer.R;
import de.cavdar.bildersortierer.core.Dateien;
import de.cavdar.bildersortierer.core.Wuensche;

/** Wunschliste wie bei Baglama: schreiben, einmal "Senden" tippen, fertig. */
public class WunschActivity extends Seite {
    private static final int OPEN = 0, DONE = 1, ALL = 2;
    private static final int[] FILTERS = {R.id.filterOpen, R.id.filterDone, R.id.filterAll};
    private static final String[] NAMES = {"Offen", "Erledigt", "Alle"};

    private WunschPost post;
    private Wuensche wishes;
    private int filter = OPEN;
    /** Wunsch, dessen Text gerade im Eingabefeld geändert wird, 0 = neuer Wunsch */
    private long editing;
    private EditText input;
    private final ActivityResultLauncher<String[]> picker = registerForActivityResult(
            new ActivityResultContracts.OpenMultipleDocuments(), this::attach);

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_wunsch);
        Ui.header(this);
        input = findViewById(R.id.wishText);
        findViewById(R.id.close).setOnClickListener(v -> finish());
        try {
            post = WunschPost.get(this);
            wishes = post.wishes;
        } catch (IOException x) {
            toast("Wunschliste nicht lesbar: " + x.getMessage());
            finish();
            return;
        }
        if (state != null) {
            filter = state.getInt("filter");
            editing = state.getLong("editing");
        }
        findViewById(R.id.wishSave).setOnClickListener(v -> saveInput());
        findViewById(R.id.wishAttach).setOnClickListener(v -> picker.launch(new String[]{"*/*"}));
        findViewById(R.id.wishCancel).setOnClickListener(v -> endEdit());
        findViewById(R.id.wishSync).setOnClickListener(v -> {
            if (post.password().isEmpty()) askPassword(this, post, post::sync);
            else post.sync();
        });
        for (int i = 0; i < FILTERS.length; i++) {
            int f = i;
            findViewById(FILTERS[i]).setOnClickListener(v -> {
                filter = f;
                render();
            });
        }
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (post == null) return;
        post.listener = this::render;
        post.flush();
        post.sync();
        render();
    }

    @Override
    protected void onPause() {
        if (post != null) post.listener = null;
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("filter", filter);
        state.putLong("editing", editing);
    }

    private void saveInput() {
        String text = input.getText().toString().trim();
        if (text.length() < Wuensche.MIN) {
            toast("Bitte schreibe zuerst deinen Wunsch.");
            return;
        }
        Wuensche.Wunsch old = wishes.find(editing);
        try {
            if (old == null) {
                Wuensche.Wunsch added = wishes.add(text, Ui.version(this), System.currentTimeMillis());
                filter = OPEN;
                endEdit();
                send(added);
                return;
            }
            if (!old.text.equals(text)) {
                old.text = text;
                old.delivered = 0; // die neue Fassung ist noch nicht beim Server
                old.number = 0;
                wishes.save();
            }
        } catch (IOException x) {
            toast("Nicht gespeichert: " + x.getMessage()); // der Text bleibt im Feld stehen
            return;
        }
        endEdit();
    }

    /** Kopiert die gewählten Dateien in den eigenen Speicher, damit sie auch später noch gesendet werden können. */
    private void attach(List<Uri> uris) {
        File dir = wishes.anhangOrdner(0);
        new Thread(() -> {
            String problem = null;
            for (Uri uri : uris) {
                if (wishes.anhaenge(0).size() >= Wuensche.DATEIEN) {
                    problem = "Höchstens " + Wuensche.DATEIEN + " Dateien je Wunsch.";
                    break;
                }
                File target = null;
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Ordner");
                    target = new File(dir, Dateien.freeName(dir, name(uri)));
                    long size = 0;
                    try (OutputStream out = new FileOutputStream(target)) {
                        byte[] part = new byte[65536];
                        for (int n; (n = in.read(part)) > 0 && size <= Wuensche.JE_DATEI; size += n) out.write(part, 0, n);
                    }
                    if (size == 0 || size > Wuensche.JE_DATEI) {
                        target.delete();
                        problem = name(uri) + (size == 0 ? " ist leer." : " ist größer als 10 MB.");
                    }
                } catch (IOException | RuntimeException x) {
                    if (target != null) target.delete();
                    problem = "Datei nicht lesbar.";
                }
            }
            String message = problem;
            runOnUiThread(() -> {
                if (message != null) toast(message);
                render();
            });
        }, "anhang").start();
    }

    private String name(Uri uri) {
        String name = null;
        try (Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) name = c.getString(0);
        }
        if (name == null) name = uri.getLastPathSegment();
        if (name == null) name = "datei";
        name = name.replaceAll("[\\\\/\\x00-\\x1f]", "_");
        return name.length() > 80 ? name.substring(name.length() - 80) : name;
    }

    private void endEdit() {
        editing = 0;
        input.setText("");
        render();
    }

    private void render() {
        boolean edit = wishes.find(editing) != null;
        ((TextView) findViewById(R.id.wishSave)).setText(edit ? "Änderung speichern" : "✉️ Senden");
        findViewById(R.id.wishCancel).setVisibility(edit ? View.VISIBLE : View.GONE);

        int[] count = new int[3];
        for (Wuensche.Wunsch w : wishes.list) {
            count[w.done ? DONE : OPEN]++;
            count[ALL]++;
        }
        for (int i = 0; i < FILTERS.length; i++) {
            TextView b = findViewById(FILTERS[i]);
            b.setText(NAMES[i] + " (" + count[i] + ")");
            b.setSelected(i == filter);
            b.setTypeface(null, i == filter ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        }
        TextView problem = findViewById(R.id.wishProblem);
        String trouble = post.problem != null ? post.problem + ". Der Wunsch bleibt vorgemerkt." : post.syncProblem;
        problem.setText(trouble == null ? "" : trouble);
        problem.setVisibility(trouble == null ? View.GONE : View.VISIBLE);
        findViewById(R.id.wishAttach).setVisibility(edit ? View.GONE : View.VISIBLE);
        LinearLayout chosen = findViewById(R.id.wishFiles);
        chosen.removeAllViews();
        if (!edit) {
            for (File f : wishes.anhaenge(0)) {
                action(chosen, "📎 " + f.getName() + "  ✕", () -> {
                    f.delete(); // nur die eigene Kopie
                    render();
                });
            }
        }
        LinearLayout list = findViewById(R.id.wishList);
        list.removeAllViews();
        for (Wuensche.Wunsch w : wishes.list) {
            if (filter == ALL || w.done == (filter == DONE)) list.addView(card(list, w));
        }
        if (list.getChildCount() == 0) {
            TextView none = new TextView(this);
            none.setText(filter == OPEN ? "Keine offenen Wünsche. 🎉" : "Keine Einträge.");
            none.setTextColor(Ui.color(this, R.attr.cSoft));
            list.addView(none);
        }
    }

    private View card(ViewGroup parent, Wuensche.Wunsch w) {
        View v = getLayoutInflater().inflate(R.layout.row_wunsch, parent, false);
        ((TextView) v.findViewById(R.id.wishHead)).setText(date(w.created) + (w.version.startsWith("Web") ? " · " : " · App ") + w.version
                + (w.delivered > 0 ? " · gesendet " + date(w.delivered) + (w.number > 0 ? " (#" + w.number + ")" : "")
                : w.queued ? " · noch nicht gesendet" : ""));
        ((TextView) v.findViewById(R.id.wishBody)).setText(w.text + (w.files > 0 ? "\n📎 Anhänge: " + w.files : ""));
        ((TextView) v.findViewById(R.id.wishState)).setText(w.done
                ? "✓ erledigt" + (w.doneVersion.isEmpty() ? "" : " in " + w.doneVersion) + " · " + date(w.doneAt)
                : "offen");
        ViewGroup actions = v.findViewById(R.id.wishActions);
        if (w.done) {
            action(actions, "↺ Wieder offen", () -> {
                w.done = false;
                stand(w);
            });
        } else {
            action(actions, "✓ Erledigt", () -> askDone(w));
            action(actions, "✏️ Ändern", () -> {
                editing = w.id;
                input.setText(w.text);
                input.requestFocus();
                input.setSelection(input.length());
                render();
            });
            if (w.delivered == 0) action(actions, "✉️ Senden", () -> send(w));
        }
        action(actions, "🗑 Entfernen", () -> askRemove(w));
        return v;
    }

    private void action(ViewGroup parent, String label, Runnable run) {
        MaterialButton b = new MaterialButton(this, null, androidx.appcompat.R.attr.borderlessButtonStyle);
        b.setText(label);
        b.setOnClickListener(v -> run.run());
        parent.addView(b);
    }

    private void askDone(Wuensche.Wunsch w) {
        EditText version = new EditText(this);
        version.setText(Ui.version(this));
        version.setSingleLine(true);
        new MaterialAlertDialogBuilder(this)
                .setTitle("Erledigt in Version")
                .setView(version)
                .setNegativeButton("Abbrechen", null)
                .setPositiveButton("✓ Erledigt", (d, i) -> {
                    w.done = true;
                    w.doneAt = System.currentTimeMillis();
                    w.doneVersion = version.getText().toString().trim();
                    if (editing == w.id) endEdit();
                    stand(w);
                })
                .show();
    }

    private void askRemove(Wuensche.Wunsch w) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Diesen Wunsch entfernen?")
                .setMessage("Das lässt sich nicht rückgängig machen.\n\n„" + w.text + "“")
                .setNegativeButton("Abbrechen", null)
                .setPositiveButton("Entfernen", (d, i) -> {
                    try {
                        wishes.remove(w);
                    } catch (IOException x) {
                        toast("Nicht gespeichert: " + x.getMessage());
                    }
                    if (editing == w.id) endEdit();
                    else render();
                })
                .show();
    }

    /** Ein Tipp: vormerken und abschicken. Nur beim ersten Mal wird nach dem Kennwort gefragt. */
    private void send(Wuensche.Wunsch w) {
        w.queued = true;
        post.problem = null;
        store();
        if (post.password().isEmpty()) askPassword(this, post, this::render);
        else post.flush();
        render();
    }

    static void askPassword(AppCompatActivity a, WunschPost post, Runnable then) {
        EditText input = new EditText(a);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        input.setHint("xxxx-xxxx-xxxx");
        new MaterialAlertDialogBuilder(a)
                .setTitle("Wunsch-Kennwort")
                .setMessage("Einmalig eingeben. Ohne Kennwort nimmt der Wunsch-Server nichts an.")
                .setView(input)
                .setNegativeButton("Später", null)
                .setPositiveButton("Speichern", (d, i) -> {
                    post.setPassword(input.getText().toString().toLowerCase(Locale.ROOT));
                    post.flush();
                    then.run();
                })
                .show();
    }

    private void stand(Wuensche.Wunsch w) {
        w.stand = System.currentTimeMillis();
        w.standOffen = true;
        store();
        post.sync();
    }

    private void store() {
        try {
            wishes.save();
        } catch (IOException x) {
            toast("Nicht gespeichert: " + x.getMessage());
        }
        render();
    }

    private String date(long ms) {
        return DateFormat.format("dd.MM.yyyy", new Date(ms)).toString();
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }
}
