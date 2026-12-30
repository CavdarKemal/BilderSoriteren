package de.cavdar.bildersortierer.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.io.IOException;
import java.util.Date;

import de.cavdar.bildersortierer.R;
import de.cavdar.bildersortierer.core.Wuensche;

/**
 * Wunschliste wie bei Baglama, aber ohne Internet: die Wünsche liegen auf dem Gerät. "Senden" öffnet im
 * Browser ein ausgefülltes GitHub-Issue, abgeschickt wird es dort von Hand.
 */
public class WunschActivity extends AppCompatActivity {
    static final String ISSUES = "https://github.com/CavdarKemal/BilderSoriteren/issues/new";
    private static final int OPEN = 0, DONE = 1, ALL = 2;
    private static final int[] FILTERS = {R.id.filterOpen, R.id.filterDone, R.id.filterAll};
    private static final String[] NAMES = {"Offen", "Erledigt", "Alle"};

    private Wuensche wishes;
    private int filter = OPEN;
    /** Wunsch, dessen Text gerade im Eingabefeld geändert wird, 0 = neuer Wunsch */
    private long editing;
    private EditText input;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_wunsch);
        Ui.header(this);
        input = findViewById(R.id.wishText);
        findViewById(R.id.about).setVisibility(View.GONE);
        findViewById(R.id.close).setOnClickListener(v -> finish());
        try {
            wishes = new Wuensche(new File(getFilesDir(), "wuensche.json"));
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
        findViewById(R.id.wishCancel).setOnClickListener(v -> endEdit());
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
                wishes.add(text, Ui.version(this), System.currentTimeMillis());
                filter = OPEN;
            } else {
                old.text = text;
                wishes.save();
            }
        } catch (IOException x) {
            toast("Nicht gespeichert: " + x.getMessage()); // der Text bleibt im Feld stehen
            return;
        }
        endEdit();
    }

    private void endEdit() {
        editing = 0;
        input.setText("");
        render();
    }

    private void render() {
        boolean edit = wishes.find(editing) != null;
        ((TextView) findViewById(R.id.wishSave)).setText(edit ? "Änderung speichern" : "Wunsch speichern");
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
        LinearLayout list = findViewById(R.id.wishList);
        list.removeAllViews();
        for (Wuensche.Wunsch w : wishes.list) {
            if (filter == ALL || w.done == (filter == DONE)) list.addView(card(list, w));
        }
        if (list.getChildCount() == 0) {
            TextView none = new TextView(this);
            none.setText(filter == OPEN ? "Keine offenen Wünsche. 🎉" : "Keine Einträge.");
            none.setTextColor(getColor(R.color.soft));
            list.addView(none);
        }
    }

    private View card(ViewGroup parent, Wuensche.Wunsch w) {
        View v = getLayoutInflater().inflate(R.layout.row_wunsch, parent, false);
        ((TextView) v.findViewById(R.id.wishHead)).setText(date(w.created) + " · App " + w.version
                + (w.sent > 0 ? " · an GitHub geöffnet " + date(w.sent) : ""));
        ((TextView) v.findViewById(R.id.wishBody)).setText(w.text);
        ((TextView) v.findViewById(R.id.wishState)).setText(w.done
                ? "✓ erledigt" + (w.doneVersion.isEmpty() ? "" : " in " + w.doneVersion) + " · " + date(w.doneAt)
                : "offen");
        ViewGroup actions = v.findViewById(R.id.wishActions);
        if (w.done) {
            action(actions, "↺ Wieder offen", () -> {
                w.done = false;
                store();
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
            action(actions, "✉️ Senden", () -> askSend(w));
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
                    store();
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

    private void askSend(Wuensche.Wunsch w) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("An GitHub senden?")
                .setMessage("Der Browser öffnet ein ausgefülltes Issue, du schickst es dort mit „Create“ ab."
                        + "\n\nDas Projekt ist öffentlich: jeder kann den Text lesen.\n\n„" + w.text + "“")
                .setNegativeButton("Abbrechen", null)
                .setPositiveButton("Im Browser öffnen", (d, i) -> send(w))
                .show();
    }

    static Uri issue(Wuensche.Wunsch w) {
        String first = w.text.split("\n", 2)[0];
        if (first.length() > 60) first = first.substring(0, 60) + "…";
        return Uri.parse(ISSUES).buildUpon()
                .appendQueryParameter("title", "Wunsch: " + first)
                .appendQueryParameter("body", w.text + "\n\nBilder-Sortierer " + w.version + " · Android")
                .build();
    }

    private void send(Wuensche.Wunsch w) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, issue(w)));
        } catch (ActivityNotFoundException x) {
            toast("Kein Browser gefunden");
            return;
        }
        w.sent = System.currentTimeMillis();
        store();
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
