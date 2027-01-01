package de.cavdar.bildersortierer.ui;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.slider.Slider;

import com.bumptech.glide.Glide;
import de.cavdar.bildersortierer.R;
import de.cavdar.bildersortierer.core.Einordnen;
import de.cavdar.bildersortierer.core.Einsortieren;
import de.cavdar.bildersortierer.core.Sicht;
import de.cavdar.bildersortierer.core.Bild;
import de.cavdar.bildersortierer.core.Duplikate;
import de.cavdar.bildersortierer.core.Gruppieren;
import de.cavdar.bildersortierer.core.Journal;
import de.cavdar.bildersortierer.core.Namen;
import de.cavdar.bildersortierer.core.Ordner;
import de.cavdar.bildersortierer.core.Verschieben;
import de.cavdar.bildersortierer.core.Zusammenfuehren;

import java.io.File;
import java.util.Set;
import java.util.HashSet;
import java.text.Collator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

public class MainActivity extends Seite implements ItemAdapter.Clicks {
    private static final int COLUMNS = 3;
    private Store store;
    private ItemAdapter adapter;
    private RecyclerView list;
    private AlertDialog messageDialog;
    private OnBackPressedCallback back;
    private String shownKey = "";
    private boolean menu;
    private List<ItemAdapter.Item> items = new ArrayList<>();

    private final ActivityResultLauncher<Intent> folderPicker = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    String path = result.getData().getStringExtra(FolderActivity.PATH);
                    if (path != null) store.setFolder(new File(path));
                }
            });
    private final ActivityResultLauncher<Intent> secondPicker = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    String path = result.getData().getStringExtra(FolderActivity.PATH);
                    if (path != null) store.compare(new File(path));
                }
            });
    private final ActivityResultLauncher<Intent> firstPicker = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    store.mergeOne = new File(result.getData().getStringExtra(FolderActivity.PATH));
                    pickMergeSecond();
                }
            });
    private final ActivityResultLauncher<Intent> secondMergePicker = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null && store.mergeOne != null) {
                    store.planMerge(store.mergeOne, new File(result.getData().getStringExtra(FolderActivity.PATH)));
                }
            });
    private final ActivityResultLauncher<Intent> sortPicker = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    store.planSort(new File(result.getData().getStringExtra(FolderActivity.PATH)));
                }
            });
    private final ActivityResultLauncher<Intent> arrangePicker = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    store.arrange(new File(result.getData().getStringExtra(FolderActivity.PATH)));
                }
            });
    private final ActivityResultLauncher<Intent> movePicker = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    confirmSelected(new File(result.getData().getStringExtra(FolderActivity.PATH)), false);
                }
            });
    private final ActivityResultLauncher<Intent> copyPicker = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    confirmSelected(new File(result.getData().getStringExtra(FolderActivity.PATH)), true);
                }
            });
    private AlertDialog mergeDialog;
    private AlertDialog proposalDialog;
    private AlertDialog sortDialog;
    private AlertDialog arrangeDialog;
    private final ActivityResultLauncher<String> notifications =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {});

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = Store.get(this);
        setContentView(R.layout.activity_main);
        Ui.header(this);

        adapter = new ItemAdapter(this);
        list = findViewById(R.id.list);
        GridLayoutManager grid = new GridLayoutManager(this,
                Math.max(COLUMNS, getResources().getConfiguration().screenWidthDp / 130));
        grid.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int i) {
                return adapter.getItemViewType(i) == ItemAdapter.TILE ? 1 : grid.getSpanCount();
            }
        });
        list.setLayoutManager(grid);
        list.setAdapter(adapter);
        list.setItemAnimator(null);

        click(R.id.navStart, () -> navigate(true, false));
        click(R.id.navMenu, () -> {
            menu = !menu;
            render();
        });
        // breite Bildschirme: die Felder stehen in der Kopfzeile statt unten
        if (getResources().getConfiguration().screenWidthDp > 680) {
            View nav = findViewById(R.id.nav);
            ((ViewGroup) nav.getParent()).removeView(nav);
            nav.setBackground(null);
            ViewGroup brand = findViewById(R.id.brand); // eine Zeile: Titel, Felder, Beenden
            brand.addView(nav, brand.getChildCount() - 1, new LinearLayout.LayoutParams(
                    (int) (360 * getResources().getDisplayMetrics().density), -2));
        }
        click(R.id.navGroups, () -> navigate(false, false));
        click(R.id.navDups, () -> navigate(false, true));
        click(R.id.navUndo, () -> {
            closeMenu();
            confirmUndo();
        });
        click(R.id.navHelp, () -> open(new Intent(this, InfoActivity.class).putExtra(InfoActivity.HELP, true)));
        click(R.id.about, () -> open(new Intent(this, InfoActivity.class)));
        click(R.id.navApps, () -> open(new Intent(this, InfoActivity.class).putExtra(InfoActivity.APPS, true)));
        click(R.id.navWishes, () -> open(new Intent(this, WunschActivity.class)));
        click(R.id.choose, this::chooseFolder);
        click(R.id.navSettings, this::settings);
        if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE) {
            // quer: Ordner und Optionen nebeneinander, damit Platz für die Bilder bleibt
            LinearLayout options = findViewById(R.id.options);
            options.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = 0; i < options.getChildCount(); i++) {
                options.getChildAt(i).setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            }
        }
        CheckBox sub = findViewById(R.id.sub);
        sub.setChecked(store.sub);
        sub.setOnCheckedChangeListener((v, on) -> {
            if (on != store.sub) store.setSub(on);
        });
        CheckBox hidden = findViewById(R.id.hidden);
        hidden.setChecked(store.hidden);
        hidden.setOnCheckedChangeListener((v, on) -> {
            if (on != store.hidden) store.setHidden(on);
        });
        Spinner mode = findViewById(R.id.mode);
        mode.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Name: automatisch", "Name: 1 Wort", "Name: 2 Wörter", "Name: 3 Wörter"}));
        mode.setSelection(store.mode);
        mode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> p, View v, int i, long id) {
                if (i != store.mode && !store.busy) store.setMode(i);
            }

            @Override
            public void onNothingSelected(AdapterView<?> p) {
            }
        });
        click(R.id.unsel, () -> {
            clearSelection();
            render();
        });
        click(R.id.assign, this::assignSelected);
        click(R.id.moveAll, () -> confirmMove(null));
        click(R.id.moveSel, () -> movePicker.launch(folderIntent(store.root, "Hierhin verschieben")));
        click(R.id.copySel, () -> copyPicker.launch(folderIntent(store.root, "Hierhin kopieren")));
        click(R.id.deleteSel, this::confirmDelete);
        click(R.id.recent, this::showRecent);
        click(R.id.refresh, () -> {
            if (!store.busy) store.scan();
        });
        Spinner order = findViewById(R.id.order);
        order.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, Sicht.BY));
        order.setSelection(store.view.by());
        click(R.id.direction, () -> {
            store.setOrder(Sicht.order(store.view.by(), !store.view.descending()));
            render();
        });
        order.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> p, View v, int i, long id) {
                if (i != store.view.by()) {
                    store.setOrder(Sicht.order(i, store.view.descending()));
                    render();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> p) {
            }
        });
        click(R.id.filter, this::askFilter);
        click(R.id.showAll, () -> {
            store.remember();
            store.view.showAll();
            render();
        });
        // gemerkt wird, wenn man mit dem Suchen fertig ist, nicht bei jedem Buchstaben
        ((EditText) findViewById(R.id.search)).setOnEditorActionListener((v, action, event) -> {
            store.remember();
            renderFinder();
            return false;
        });
        findViewById(R.id.search).setOnFocusChangeListener((v, focus) -> {
            if (!focus) {
                store.remember();
                renderFinder();
            }
        });
        ((EditText) findViewById(R.id.search)).addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                if (s.toString().equals(store.view.query)) return;
                store.view.query = s.toString();
                render();
            }
        });
        click(R.id.stop, () -> store.stop.set(true));

        back = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                if (menu) {
                    closeMenu();
                } else if (!selected().isEmpty()) {
                    clearSelection();
                    render();
                } else if (!store.showDups && store.current != null) {
                    openGroup(null);
                } else if (!store.showDups && store.view.narrowed()) {
                    store.remember();
                    store.view.showAll();
                    render();
                } else {
                    navigate(true, false);
                }
            }
        };
        getOnBackPressedDispatcher().addCallback(this, back);

        if (Build.VERSION.SDK_INT >= 33 && state == null
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        store.listener = this::refresh;
        store.progressListener = this::renderProgress;
        refresh();
        try {
            WunschPost.get(this).flush(); // Wünsche nachsenden, die ohne Netz liegen blieben
        } catch (java.io.IOException x) {
            // die Wunschliste meldet das selbst, wenn man sie öffnet
        }
    }

    /** Nur solange die App sichtbar ist: liest den Ordner bei Bedarf ein und zeichnet neu. */
    private void refresh() {
        if (Environment.isExternalStorageManager() && !store.scanned && !store.busy && store.root != null
                && store.root.isDirectory()) {
            store.scan(); // ruft refresh erneut auf
            return;
        }
        render();
    }

    @Override
    protected void onPause() {
        store.remember();
        store.listener = null;
        store.progressListener = null;
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (mergeDialog != null) {
            mergeDialog.setOnDismissListener(null);
            mergeDialog.dismiss();
        }
        if (arrangeDialog != null) {
            arrangeDialog.setOnDismissListener(null);
            arrangeDialog.dismiss();
        }
        if (sortDialog != null) {
            sortDialog.setOnDismissListener(null);
            sortDialog.dismiss();
        }
        if (proposalDialog != null) {
            proposalDialog.setOnDismissListener(null);
            proposalDialog.dismiss();
        }
        if (messageDialog != null) {
            messageDialog.setOnDismissListener(null);
            messageDialog.dismiss();
        }
        super.onDestroy();
    }

    private void click(int id, Runnable action) {
        findViewById(id).setOnClickListener(v -> action.run());
    }

    private void show(int id, boolean visible) {
        findViewById(id).setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void text(int id, String value) {
        ((TextView) findViewById(id)).setText(value);
    }

    private void chooseFolder() {
        folderPicker.launch(new Intent(this, FolderActivity.class)
                .putExtra(FolderActivity.PATH, store.root == null ? null : store.root.getPath()));
    }

    private void openPermission() {
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        } catch (ActivityNotFoundException x) {
            startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
        }
    }

    // ---------- Darstellung ----------

    private void renderProgress() {
        text(R.id.busyText, store.busyText);
        LinearProgressIndicator bar = findViewById(R.id.progress);
        boolean unknown = store.total == 0;
        if (bar.isIndeterminate() != unknown) {
            bar.setVisibility(View.INVISIBLE); // Umschalten geht nur unsichtbar
            bar.setIndeterminate(unknown);
            bar.setVisibility(View.VISIBLE);
        }
        if (!unknown) {
            bar.setMax(store.total);
            bar.setProgress(store.done);
        }
    }

    private void render() {
        boolean allowed = Environment.isExternalStorageManager();
        boolean ready = allowed && store.root != null && store.root.isDirectory();
        boolean home = !ready || store.home;
        show(R.id.menu, menu);
        show(R.id.start, home && !menu);
        show(R.id.work, !home && !menu);
        show(R.id.busy, store.busy);
        renderProgress();

        boolean inGroup = !home && !store.showDups && store.current != null;
        show(R.id.nav, !inGroup || menu); // in einer Gruppe den Platz für die Bilder frei machen
        findViewById(R.id.navMenu).setSelected(menu);
        findViewById(R.id.navStart).setSelected(home && !menu);
        findViewById(R.id.navGroups).setSelected(!home && !store.showDups);
        findViewById(R.id.navDups).setSelected(!home && store.showDups);
        enable(R.id.navGroups, ready);
        enable(R.id.navDups, ready);
        enable(R.id.navUndo, allowed && !store.busy && store.lastBatch() != null);
        showMessage();
        showMergePlan();
        showSortPlan();
        showArrangeFolders();
        showArrangement();
        showProposals();

        if (home) {
            renderStart(allowed, ready);
            back.setEnabled(menu);
            return;
        }

        text(R.id.folder, shortPath(store.root));
        // beim Suchen gehört der Platz den gefundenen Bildern
        show(R.id.options, !inGroup && !store.showDups && !store.view.narrowed());
        for (int id : new int[]{R.id.choose, R.id.sub, R.id.hidden, R.id.mode, R.id.assign, R.id.moveSel,
                R.id.copySel, R.id.deleteSel}) {
            findViewById(id).setEnabled(!store.busy);
        }

        // was Suche oder Filter ausblenden, ist auch nicht mehr ausgewählt
        long now = System.currentTimeMillis();
        for (Bild e : store.live()) if (e.selected && !store.view.matches(e, now)) e.selected = false;
        seen = visible();
        whole = allGroups();
        Map<String, List<Bild>> groups = grouped(seen);
        // während des Neueinlesens ist die Liste leer: dann nicht aus der Gruppe werfen
        if (!store.busy && store.current != null && !store.current.equals("*") && !whole.containsKey(store.current)) {
            store.current = null;
        }
        renderFinder();
        items = new ArrayList<>();
        ViewGroup actions = findViewById(R.id.actions);
        actions.removeAllViews();
        if (store.showDups) renderDups(actions);
        else if (store.current == null && store.view.narrowed()) renderFound(actions);
        else if (store.current == null) {
            renderGroups(groups);
            if (whole.containsKey("")) {
                action(actions, "Nach Aussehen zuordnen (" + whole.get("").size() + ")", false, this::askLikeness);
            }
        }
        else renderImages(groups, actions);

        int selected = selected().size();
        // die Auswahlleiste steht anstelle der Felder
        if (selected > 0 && !store.showDups && !menu) show(R.id.nav, false);
        adapter.show(items, selected > 0);
        String key = store.showDups + "|" + store.current + "|" + store.view.narrowed();
        if (!key.equals(shownKey)) {
            list.scrollToPosition(0);
            shownKey = key;
        }
        show(R.id.selbar, selected > 0 && !store.showDups);
        show(R.id.selacts, selected > 0 && !store.showDups);
        text(R.id.selcount, selected + " ausgewählt");
        boolean movable = false;
        int found = 0;
        for (Bild e : seen) {
            if (!e.group.isEmpty() && !Ordner.isDone(e)) {
                movable = true;
                found++;
            }
        }
        text(R.id.moveAll, store.view.narrowed() ? found + " gefundene in Gruppenordner verschieben" : "Alle Gruppen verschieben");
        show(R.id.moveAll, !store.showDups && store.current == null && movable && selected == 0);
        findViewById(R.id.moveAll).setEnabled(!store.busy);
        back.setEnabled(true);
    }

    private void enable(int id, boolean on) {
        View v = findViewById(id);
        v.setEnabled(on);
        v.setAlpha(on ? 1f : 0.4f);
    }

    private void open(Intent intent) {
        closeMenu();
        startActivity(intent);
    }

    private void closeMenu() {
        if (!menu) return;
        menu = false;
        render();
    }

    private void navigate(boolean home, boolean dups) {
        menu = false;
        store.home = home;
        store.showDups = dups;
        store.current = null;
        clearSelection();
        render();
    }

    private void renderFinder() {
        show(R.id.finder, !store.showDups);
        show(R.id.sortRow, !store.showDups);
        text(R.id.direction, store.view.direction());
        enable(R.id.refresh, !store.busy);
        show(R.id.found, !store.showDups && store.view.narrowed());
        EditText search = findViewById(R.id.search);
        if (!search.getText().toString().equals(store.view.query)) search.setText(store.view.query);
        int n = store.view.filters();
        text(R.id.filter, n == 0 ? "Filter" : "Filter (" + n + ")");
        text(R.id.foundText, seen.size() + " von " + store.live().size() + " Bildern");
        enable(R.id.recent, !store.history().isEmpty()); // immer da, damit beim Tippen nichts springt
    }

    private void showRecent() {
        List<String> lines = new ArrayList<>();
        for (String line : store.history().split("\n")) if (!line.isEmpty()) lines.add(line);
        PopupMenu menu = new PopupMenu(this, findViewById(R.id.recent));
        for (int i = 0; i < lines.size(); i++) menu.getMenu().add(0, i, i, Sicht.label(lines.get(i)));
        menu.setOnMenuItemClickListener(item -> {
            store.view.restore(lines.get(item.getItemId()));
            store.remember();
            render();
            return true;
        });
        menu.show();
    }

    private Spinner choice(LinearLayout box, String label, String[] values, int chosen) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setPadding(0, (int) (10 * getResources().getDisplayMetrics().density), 0, 0);
        box.addView(t);
        Spinner s = new Spinner(this);
        s.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, values));
        s.setSelection(chosen);
        s.setContentDescription(label);
        box.addView(s);
        return s;
    }

    private void askFilter() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        Spinner type = choice(box, "Dateiart", Sicht.TYPES, store.view.type);
        Spinner period = choice(box, "Zeitraum (letzte Änderung)", Sicht.PERIODS, store.view.period);
        CheckBox unassigned = new CheckBox(this);
        unassigned.setText("Nur Bilder ohne Zuordnung");
        unassigned.setChecked(store.view.unassigned);
        box.addView(unassigned);
        new MaterialAlertDialogBuilder(this)
                .setTitle("Filtern")
                .setView(padded(box))
                .setNegativeButton("Abbrechen", null)
                .setPositiveButton("Übernehmen", (d, w) -> {
                    store.view.type = type.getSelectedItemPosition();
                    store.view.period = period.getSelectedItemPosition();
                    store.view.unassigned = unassigned.isChecked();
                    store.remember();
                    render();
                })
                .show();
    }

    private void renderStart(boolean allowed, boolean ready) {
        LinearLayout cards = findViewById(R.id.cards);
        cards.removeAllViews();
        text(R.id.startTitle, allowed ? "Bilder-Sortierer" : "Zugriff auf deine Bilder");
        show(R.id.startButton, !allowed);
        if (!allowed) {
            text(R.id.startText, "Die App muss Bilder in Ordnern lesen, neue Ordner anlegen und Bilder dorthin "
                    + "verschieben, ohne dass Android bei jeder Datei nachfragt. Dafür braucht sie die "
                    + "Berechtigung „Zugriff auf alle Dateien“.\n\nDie App hat keinen Internetzugriff, alles "
                    + "bleibt auf dem Gerät.\n\nTippe auf den Knopf, schalte die Berechtigung ein und komm zurück.");
            text(R.id.startButton, "Einstellungen öffnen");
            click(R.id.startButton, this::openPermission);
            return;
        }
        text(R.id.startText, ready
                ? shortPath(store.root) + " · " + store.live().size() + " Bilder"
                : "Ordner wählen, Namen erkennen, in Ordner sortieren. Verschoben wird erst, wenn du es bestätigst.");

        List<View> list = new ArrayList<>();
        list.add(card("📁", "Ordner wählen", ready ? "Einen anderen Ordner einlesen." : "Hier geht es los.",
                !store.busy, this::chooseFolder));
        list.add(card("🖼", "Gruppen", "Bilder nach Namen ansehen, korrigieren und verschieben.", ready,
                () -> navigate(false, false)));
        list.add(card("📑", "Duplikate", "Gleiche Bilder in einem Ordner finden.", ready,
                () -> navigate(false, true)));
        list.add(card("⚖️", "Zwei Ordner vergleichen", "Was liegt in beiden Ordnern?", ready && !store.busy, () -> {
            navigate(false, true);
            chooseSecond();
        }));
        list.add(card("🔀", "Zusammenführen", "Zwei Ordner in einen neuen Ordner „Merged“.", !store.busy,
                this::pickMergeFirst));
        list.add(card("📂", "Einsortieren", "Unterordner eine Ebene höher: „brautfotos/anna“ nach „anna“ daneben.",
                !store.busy, () -> sortPicker.launch(folderIntent(store.root,
                        "Ordner mit den Unterordnern wählen"))));
        list.add(card("🧲", "Neue Bilder einordnen", "In die vorhandenen Gruppenordner, nach Name oder Aussehen.",
                !store.busy, () -> arrangePicker.launch(folderIntent(store.root,
                        "Hauptordner mit den Gruppenordnern wählen"))));
        list.add(card("🔄", "Neu einlesen", "Den Ordner noch einmal lesen.", ready && !store.busy, () -> {
            navigate(false, false);
            store.scan();
        }));
        list.add(card("✏️", "Eigene Namen", "Namen, die beim Erkennen Vorrang haben.", !store.busy, this::editNames));
        list.add(card("↩", "Rückgängig", "Die letzte Aktion zurücknehmen.",
                !store.busy && store.lastBatch() != null, this::confirmUndo));

        if (Ui.spiel(this)) {
            for (int i = 0; i < list.size(); i++) {
                View c = list.get(i);
                Ui.kachel(c, i, c.findViewById(R.id.cardTitle), c.findViewById(R.id.cardText));
                if (!c.isEnabled()) c.setAlpha(0.65f); // blasser scheint die Welt durch die Schrift
            }
            Ui.schild(findViewById(R.id.startTitle));
            Ui.schild(findViewById(R.id.startText));
            Ui.schild(findViewById(R.id.credit));
        }
        int width = getResources().getConfiguration().screenWidthDp;
        int columns = width > 1000 ? 4 : width > 680 ? 3 : 2;
        for (int i = 0; i < list.size(); i += columns) {
            LinearLayout row = new LinearLayout(this);
            for (int k = i; k < i + columns; k++) {
                if (k < list.size()) row.addView(list.get(k));
                // am Handy füllt eine übrige Kachel die Zeile
                else if (columns > 2) row.addView(new View(this), new LinearLayout.LayoutParams(0, 0, 1));
            }
            cards.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    @Override
    protected View freeArea() {
        return findViewById(R.id.start);
    }

    /** Handy: flache Kachel mit Bild links und Name daneben; bei großer Schrift steht das Bild darüber. */
    private void compact(LinearLayout card) {
        float d = getResources().getDisplayMetrics().density;
        boolean large = getResources().getConfiguration().fontScale > 1.1f;
        TextView icon = card.findViewById(R.id.icon);
        TextView title = card.findViewById(R.id.cardTitle);
        card.findViewById(R.id.cardText).setVisibility(View.GONE);
        icon.setTextSize(24);
        title.setTextSize(14);
        card.setMinimumHeight((int) (58 * d));
        card.setPadding((int) (8 * d), (int) (6 * d), (int) (6 * d), (int) (6 * d));
        ((LinearLayout.LayoutParams) card.getLayoutParams()).setMargins((int) (4 * d), (int) (4 * d),
                (int) (4 * d), (int) (4 * d));
        card.setOrientation(large ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        card.setGravity(large ? Gravity.CENTER : Gravity.CENTER_VERTICAL);
        if (large) title.setGravity(Gravity.CENTER);
        else ((LinearLayout.LayoutParams) title.getLayoutParams()).setMarginStart((int) (6 * d));
    }

    private View card(String icon, String title, String info, boolean on, Runnable run) {
        View v = getLayoutInflater().inflate(R.layout.card_start, findViewById(R.id.cards), false);
        ((TextView) v.findViewById(R.id.icon)).setText(icon);
        ((TextView) v.findViewById(R.id.cardTitle)).setText(title);
        ((TextView) v.findViewById(R.id.cardText)).setText(info);
        if (getResources().getConfiguration().screenWidthDp <= 680) compact((LinearLayout) v);
        v.setEnabled(on);
        v.setAlpha(on ? 1f : 0.45f);
        v.setOnClickListener(x -> run.run());
        return v;
    }

    private void action(ViewGroup bar, String label, boolean main, Runnable run) {
        MaterialButton b = main ? new MaterialButton(this)
                : new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        b.setText(label);
        b.setEnabled(!store.busy);
        b.setOnClickListener(v -> run.run());
        bar.addView(b);
    }

    /** Stand des laufenden render(): einmal berechnet, sonst stockt das Suchen bei vielen Bildern */
    private List<Bild> seen = new ArrayList<>();
    private Map<String, List<Bild>> whole;

    /** Die Bilder, die Suche und Filter übrig lassen. */
    private List<Bild> visible() {
        return store.view.apply(store.live(), System.currentTimeMillis());
    }

    /** Gruppen der sichtbaren Bilder; nur das wird gezeigt und verschoben. */
    private Map<String, List<Bild>> groups() {
        return grouped(visible());
    }

    /** Alle Gruppen mit allen Bildern, für Umbenennen, Zusammenlegen und Zuordnen. */
    private Map<String, List<Bild>> allGroups() {
        return grouped(store.live());
    }

    private Map<String, List<Bild>> grouped(List<Bild> files) {
        Collator de = Collator.getInstance(Locale.GERMAN);
        Map<String, List<Bild>> found = new HashMap<>();
        for (Bild e : files) found.computeIfAbsent(e.group, k -> new ArrayList<>()).add(e);
        // erst jetzt sortieren: so wird je Gruppe verglichen, nicht je Bild
        Map<String, List<Bild>> out = new TreeMap<>((a, b) -> {
            int c = de.compare(a, b);
            return c != 0 ? c : a.compareTo(b);
        });
        out.putAll(found);
        return out;
    }

    private ItemAdapter.Item groupItem(String key, String title, List<Bild> files) {
        ItemAdapter.Item item = new ItemAdapter.Item();
        item.type = ItemAdapter.GROUP;
        item.key = key;
        item.title = title;
        item.done = !key.isEmpty() && !key.equals("*");
        List<Bild> all = item.done ? whole.get(key) : files;
        for (Bild e : all) item.done &= Ordner.isDone(e);
        item.info = (item.done ? "✓ " : "") + files.size();
        return item;
    }

    private void header(String title) {
        ItemAdapter.Item item = new ItemAdapter.Item();
        item.type = ItemAdapter.HEADER;
        item.title = title;
        items.add(item);
    }

    private ItemAdapter.Item tile(Bild e, List<Bild> in, String info) {
        ItemAdapter.Item item = new ItemAdapter.Item();
        item.type = ItemAdapter.TILE;
        item.bild = e;
        item.list = in;
        item.info = info;
        items.add(item);
        return item;
    }

    private void renderGroups(Map<String, List<Bild>> groups) {
        List<Bild> all = seen;
        show(R.id.title, false);
        if (all.isEmpty()) {
            if (!store.busy) {
                header("Hier liegen keine Bilder. Falls sie in Unterordnern stecken, setze den Haken bei "
                        + "„Unterordner einbeziehen“.");
            }
            return;
        }
        items.add(groupItem("*", "Alle Bilder", all));
        if (groups.containsKey("")) items.add(groupItem("", "Ohne Zuordnung", groups.get("")));
        for (String g : store.view.groups(groups)) {
            if (!g.isEmpty()) items.add(groupItem(g, g, groups.get(g)));
        }
    }

    /** Ergebnis von Suche und Filter: die passenden Bilder selbst. */
    private void renderFound(ViewGroup actions) {
        show(R.id.title, false);
        if (seen.isEmpty()) {
            header("Nichts gefunden. „Alles zeigen“ hebt Suche und Filter auf.");
            return;
        }
        List<Bild> files = new ArrayList<>(seen);
        files.sort(store.view.images());
        action(actions, "Alle auswählen", false, () -> {
            for (Bild e : files) e.selected = true;
            render();
        });
        for (Bild e : files) tile(e, files, e.group.isEmpty() ? "ohne Zuordnung" : e.group);
    }

    private void renderImages(Map<String, List<Bild>> groups, ViewGroup actions) {
        String current = store.current;
        boolean all = current.equals("*");
        List<Bild> found = all ? seen : groups.get(current);
        List<Bild> files = found == null ? new ArrayList<>() : new ArrayList<>(found);
        files.sort(store.view.images());
        show(R.id.title, true);
        text(R.id.title, (all ? "Alle Bilder" : current.isEmpty() ? "Ohne Zuordnung" : current)
                + " (" + files.size() + ")");

        action(actions, "← Gruppen", false, () -> openGroup(null));
        int open = 0;
        for (Bild e : files) if (!e.group.isEmpty() && !Ordner.isDone(e)) open++;
        if (!all && !current.isEmpty()) {
            if (open > 0) action(actions, open + " verschieben", true, () -> confirmMove(current));
            action(actions, "Umbenennen", false, () -> rename(current));
            action(actions, "Zusammenlegen", false, () -> merge(current));
            action(actions, "Auflösen", false, () -> {
                store.current = "";
                store.assign(allGroups().get(current), "");
            });
        }
        if (!all && current.isEmpty()) action(actions, "Nach Aussehen zuordnen", false, this::askLikeness);
        action(actions, "Alle auswählen", false, () -> {
            for (Bild e : files) e.selected = true;
            render();
        });
        for (Bild e : files) {
            tile(e, files, all ? (e.group.isEmpty() ? "ohne Zuordnung" : e.group) : where(e));
        }
    }

    private String shortPath(File f) {
        return Speicher.path(this, f);
    }

    private void settings() {
        startActivity(new Intent(this, SettingsActivity.class));
    }

    private void askThreshold() {
        View box = getLayoutInflater().inflate(R.layout.dialog_threshold, null);
        Slider slider = box.findViewById(R.id.slider);
        TextView value = box.findViewById(R.id.value);
        slider.setValue(Math.max(70, Math.min(100, store.threshold)));
        value.setText(likeness((int) slider.getValue()));
        slider.addOnChangeListener((s, v, user) -> value.setText(likeness((int) v)));
        new MaterialAlertDialogBuilder(this)
                .setTitle("Ab wann ist es ein Duplikat?")
                .setView(box)
                .setNegativeButton("Abbrechen", null)
                .setPositiveButton("Übernehmen", (d, i) -> store.setThreshold((int) slider.getValue()))
                .show();
    }

    private static String likeness(int percent) {
        return percent >= 100 ? "100 %: nur exakt gleiche Dateien"
                : percent + " %: auch ähnlich aussehende Bilder";
    }

    private void chooseSecond() {
        File start = store.other != null ? store.other : store.root;
        secondPicker.launch(new Intent(this, FolderActivity.class)
                .putExtra(FolderActivity.PATH, start.getPath()));
    }

    /** Ordner und Unterordner einer Datei beim Vergleich, z. B. "Ordner 2 · Urlaub". */
    private String side(Bild e) {
        File base = e.second ? store.compared : store.root;
        String dir = e.file.getParent();
        String rest = dir.startsWith(base.getPath() + "/") ? " · " + dir.substring(base.getPath().length() + 1) : "";
        return (e.second ? "Ordner 2" : "Ordner 1") + rest;
    }

    private static String where(Bild e) {
        return e.path.isEmpty() ? "Hauptordner" : e.path;
    }

    private static String size(long n) {
        return n < 1048576 ? Math.max(1, Math.round(n / 1024.0)) + " KB"
                : String.format(Locale.GERMAN, "%.1f MB", n / 1048576.0);
    }

    private void renderDups(ViewGroup actions) {
        show(R.id.title, true);
        File second = store.compared;
        boolean searched = store.dups != null;
        action(actions, searched && second == null ? "Neu suchen" : "In diesem Ordner suchen",
                !searched, store::findDups);
        if (searched && second != null) action(actions, "Neu vergleichen", false, () -> store.compare(second));
        action(actions, second != null ? "Anderer zweiter Ordner" : "Mit zweitem Ordner vergleichen",
                false, this::chooseSecond);
        action(actions, "Ähnlichkeit: " + store.threshold + " %", false, this::askThreshold);
        if (!searched) {
            text(R.id.title, "Duplikate");
            header((store.threshold >= 100
                    ? "Vergleicht Bilder Byte für Byte. Nur vollständig identische Dateien gelten als Duplikat, "
                    + "der Dateiname spielt keine Rolle."
                    : "Sucht auch Bilder, die sich zu mindestens " + store.threshold + " % ähnlich sehen. Bei "
                    + "ähnlichen Bildern ist nichts vorab markiert, du entscheidest selbst.")
                    + "\n\nOrdner 1: " + shortPath(store.root) + " ("
                    + store.live().size() + " Bilder)\nUnterordner: "
                    + (store.sub ? "werden einbezogen" : "werden nicht einbezogen")
                    + " (Haken unter „Gruppen“, gilt für beide Ordner)");
            return;
        }
        if (second != null) header("Ordner 1: " + shortPath(store.root) + "\nOrdner 2: " + shortPath(second));
        List<Verschieben.Auftrag> extra = new ArrayList<>();
        int fromSecond = 0;
        int sets = 0;
        boolean exact = false;
        boolean similar = false;
        for (Duplikate.Satz set : store.dups) {
            List<Bild> files = new ArrayList<>();
            for (Bild e : set.files) if (!e.trashed) files.add(e);
            if (files.size() < 2) continue;
            sets++;
            exact |= !set.similar;
            similar |= set.similar;
            header(set.similar ? files.size() + " ähnliche Bilder"
                    : files.size() + " identische Dateien, je " + size(set.size));
            for (Bild e : files) {
                String at = second == null ? where(e) : side(e);
                tile(e, files, set.similar ? at + " · " + size(e.size) : at).set = set;
                if (set.removes(e)) {
                    extra.add(new Verschieben.Auftrag(e, Ordner.TRASH, e.second ? second : store.root));
                    if (e.second) fromSecond++;
                }
            }
        }
        String found = similar ? sets + (sets == 1 ? " Gruppe" : " Gruppen") + " gleicher oder ähnlicher Bilder"
                : sets + (sets == 1 ? " Bild" : " Bilder")
                + (second == null ? " mehrfach vorhanden" : " in beiden Ordnern");
        text(R.id.title, sets == 0 ? "Keine Duplikate" : found);
        if (sets == 0) {
            header(second == null ? "Alle Dateien unterscheiden sich im Inhalt."
                    : "Kein Bild aus Ordner 1 kommt in Ordner 2 vor.");
        }
        if (exact && second != null) {
            action(actions, "Überall Ordner 1 behalten", false, () -> keepSide(false));
            action(actions, "Überall Ordner 2 behalten", false, () -> keepSide(true));
        }
        if (!extra.isEmpty()) {
            String n = extra.size() + (extra.size() == 1 ? " überzählige Datei" : " überzählige Dateien");
            String targets = second == null
                    ? "Ziel: " + shortPath(new File(store.root, Ordner.TRASH))
                    : "Aus Ordner 1: " + (extra.size() - fromSecond) + " nach "
                            + shortPath(new File(store.root, Ordner.TRASH))
                            + "\nAus Ordner 2: " + fromSecond + " nach "
                            + shortPath(new File(second, Ordner.TRASH));
            action(actions, n + " verschieben", true, () -> confirm(n + " verschieben?",
                    targets + "\n\nBei identischen Dateien bleibt die markierte liegen, bei ähnlichen Bildern geht "
                            + "nur, was du selbst markiert hast. Gelöscht wird nichts.",
                    "Verschieben", () -> store.move(extra, true)));
        }
    }

    private void keepSide(boolean second) {
        for (Duplikate.Satz set : store.dups) if (!set.similar) set.keepSide(second);
        render();
    }

    // ---------- Aktionen ----------

    private void openGroup(String key) {
        store.home = false;
        store.showDups = false;
        store.current = key;
        clearSelection();
        render();
    }

    private List<Bild> selected() {
        List<Bild> out = new ArrayList<>();
        for (Bild e : store.entries) if (e.selected && !e.trashed) out.add(e);
        return out;
    }

    private void clearSelection() {
        for (Bild e : store.entries) e.selected = false;
    }

    @Override
    public void group(String key) {
        openGroup(key);
    }

    /** Verschieben oder Kopieren der Auswahl in den gewählten Ordner, nach Rückfrage. */
    private void confirmSelected(File dir, boolean copy) {
        List<Bild> files = selected();
        if (files.isEmpty() || store.busy) return;
        String n = files.size() + (files.size() == 1 ? " Bild" : " Bilder");
        confirm(n + (copy ? " kopieren?" : " verschieben?"),
                "Ziel: " + shortPath(dir) + "\n\nVorhandene Dateien werden nicht überschrieben."
                        + (copy ? " Die Originale bleiben." : ""),
                copy ? "Kopieren" : "Verschieben", () -> {
                    store.remember();
                    if (copy) store.copyTo(files, dir);
                    else store.moveTo(files, dir);
                });
    }

    private void confirmDelete() {
        List<Bild> files = selected();
        if (files.isEmpty() || store.busy) return;
        confirm(files.size() + (files.size() == 1 ? " Bild löschen?" : " Bilder löschen?"),
                "Ziel: " + shortPath(new File(store.root, Ordner.PAPIERKORB))
                        + "\n\nMit „↩ Rückgängig“ kommen sie zurück. Den Papierkorb leerst du selbst.",
                "Löschen", () -> {
                    store.remember();
                    List<Verschieben.Auftrag> jobs = new ArrayList<>();
                    for (Bild e : files) jobs.add(new Verschieben.Auftrag(e, Ordner.PAPIERKORB, store.root));
                    store.move(jobs, true);
                });
    }

    @Override
    public void tile(ItemAdapter.Item item) {
        if (item.set == null && adapter.selecting) {
            longTile(item);
            return;
        }
        store.viewerList = new ArrayList<>(item.list);
        startActivity(new Intent(this, ViewerActivity.class)
                .putExtra(ViewerActivity.INDEX, item.list.indexOf(item.bild)));
    }

    @Override
    public void longTile(ItemAdapter.Item item) {
        if (item.set != null) return;
        item.bild.selected = !item.bild.selected;
        render();
    }

    @Override
    public void keep(ItemAdapter.Item item) {
        if (store.busy) return;
        if (item.set.similar) {
            if (!item.set.remove.remove(item.bild)) {
                int left = 0;
                for (Bild e : item.set.files) if (!e.trashed && !item.set.remove.contains(e)) left++;
                if (left > 1) item.set.remove.add(item.bild); // eines bleibt immer
                else Toast.makeText(this, "Ein Bild muss bleiben.", Toast.LENGTH_SHORT).show();
            }
        } else {
            item.set.keep = item.bild;
        }
        render();
    }

    private Intent folderIntent(File start, String purpose) {
        return new Intent(this, FolderActivity.class)
                .putExtra(FolderActivity.PATH, start == null ? null : start.getPath())
                .putExtra(FolderActivity.PURPOSE, purpose);
    }

    private void pickMergeFirst() {
        firstPicker.launch(folderIntent(store.root, "Als ERSTEN Ordner wählen"));
    }

    private void pickMergeSecond() {
        secondMergePicker.launch(folderIntent(store.mergeOne.getParentFile(), "Als ZWEITEN Ordner wählen"));
    }

    /** Erster Schritt: welche Unterordner sind Gruppen, und soll auch das Aussehen zählen? */
    private void showArrangeFolders() {
        List<Einordnen.Unterordner> folders = store.arrangeFolders;
        if (folders == null || store.busy || (arrangeDialog != null && arrangeDialog.isShowing())) return;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView intro = new TextView(this);
        intro.setText("Welche Ordner sind Gruppen? Dorthin werden Bilder einsortiert. In den anderen und direkt "
                + "im Hauptordner wird nach neuen Bildern gesucht.");
        box.addView(intro);
        List<CheckBox> checks = new ArrayList<>();
        for (Einordnen.Unterordner u : folders) {
            CheckBox check = new CheckBox(this);
            check.setText(u.dir.getName());
            check.setChecked(u.group);
            checks.add(check);
            box.addView(check);
        }
        int[] percent = {0, 90, 85, 75};
        Spinner likeness = new Spinner(this);
        likeness.setContentDescription("Auch nach Aussehen");
        likeness.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Nur nach dem Dateinamen", "Auch nach Aussehen: streng (90 %)",
                        "Auch nach Aussehen: mittel (85 %)", "Auch nach Aussehen: locker (75 %)"}));
        likeness.setSelection(1);
        box.addView(likeness);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        arrangeDialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Neue Bilder einordnen")
                .setView(padded(scroll))
                .setNegativeButton("Abbrechen", null)
                .setPositiveButton("Suchen", (dialog, w) -> {
                    List<File> groups = new ArrayList<>();
                    for (int i = 0; i < folders.size(); i++) {
                        if (checks.get(i).isChecked()) groups.add(folders.get(i).dir);
                    }
                    store.planArrange(groups, percent[likeness.getSelectedItemPosition()]);
                })
                .setOnDismissListener(dialog -> store.arrangeFolders = null)
                .show();
    }

    /** Zweiter Schritt: Vorschau mit kleinen Bildern; ein Tipp auf ein Bild nimmt es aus. */
    private void showArrangement() {
        Einordnen.Plan plan = store.arrangement;
        if (plan == null || store.busy || (arrangeDialog != null && arrangeDialog.isShowing())) return;
        float d = getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView intro = new TextView(this);
        intro.setText("Ein Tipp auf ein Bild nimmt es aus. „doppelt“: Im Ziel liegt schon dieselbe Datei, die "
                + "Quelldatei wird gelöscht („Rückgängig“ holt sie zurück)."
                + (plan.unmatched > 0 ? "\nOhne passenden Ordner, bleiben liegen: " + plan.unmatched : ""));
        box.addView(intro);
        Set<Einordnen.Treffer> off = new HashSet<>();
        for (Einordnen.Ziel ziel : plan.targets) {
            TextView head = new TextView(this);
            int n = ziel.files.size();
            head.setText("→ " + ziel.dir.getName() + ": " + n + (n == 1 ? " Bild" : " Bilder"));
            head.setPadding(0, (int) (12 * d), 0, (int) (4 * d));
            box.addView(head);
            HorizontalScrollView scroll = new HorizontalScrollView(this);
            LinearLayout row = new LinearLayout(this);
            for (Einordnen.Treffer t : ziel.files) {
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                ImageView image = new ImageView(this);
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                image.setContentDescription(t.bild.name());
                cell.addView(image, new LinearLayout.LayoutParams((int) (72 * d), (int) (72 * d)));
                TextView mark = new TextView(this);
                mark.setText(t.same ? "doppelt" : t.byLook ? "Aussehen" : "Name");
                mark.setTextSize(11);
                cell.addView(mark);
                cell.setOnClickListener(v -> {
                    if (!off.remove(t)) off.add(t);
                    v.setAlpha(off.contains(t) ? 0.3f : 1f);
                });
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                p.setMarginEnd((int) (4 * d));
                row.addView(cell, p);
                Glide.with(this).load(t.bild.file).override(200, 200).into(image);
            }
            scroll.addView(row);
            box.addView(scroll);
        }
        ScrollView all = new ScrollView(this);
        all.addView(box);
        arrangeDialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Vorschau")
                .setView(padded(all))
                .setNegativeButton("Abbrechen", null)
                .setPositiveButton("Verschieben", (dialog, w) -> {
                    List<Verschieben.Auftrag> jobs = new ArrayList<>();
                    Map<File, String> groups = new HashMap<>();
                    for (Einordnen.Ziel ziel : plan.targets) {
                        for (Einordnen.Treffer t : ziel.files) {
                            if (off.contains(t)) continue;
                            jobs.add(t.job(ziel.dir));
                            groups.put(t.bild.file, Einsortieren.groupName(ziel.dir.getName()));
                        }
                    }
                    store.intoFolders(plan.targets.get(0).dir.getParentFile(), jobs, groups);
                })
                .setOnDismissListener(dialog -> store.arrangement = null)
                .show();
    }

    /** Vorschau: je Unterordner ein Haken; erst „Verschieben“ bewegt etwas. */
    private void showSortPlan() {
        List<Einsortieren.Ziel> plan = store.sorting;
        if (plan == null || store.busy || (sortDialog != null && sortDialog.isShowing())) return;
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        list.setPadding(pad, 0, pad, 0);
        TextView intro = new TextView(this);
        intro.setText("Nach „" + shortPath(plan.get(0).dir.getParentFile()) + "“. Gleiche Dateinamen werden "
                + "umbenannt, nichts wird überschrieben oder gelöscht.");
        list.addView(intro);
        List<CheckBox> boxes = new ArrayList<>();
        for (Einsortieren.Ziel ziel : plan) {
            CheckBox box = new CheckBox(this);
            int n = ziel.files.size();
            box.setText(ziel.name + " → " + ziel.dir.getName() + (ziel.fresh ? " (neu)" : " (vorhanden)")
                    + ": " + n + (n == 1 ? " Bild" : " Bilder"));
            box.setChecked(true);
            boxes.add(box);
            list.addView(box);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        sortDialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Unterordner einsortieren?")
                .setView(scroll)
                .setNegativeButton("Abbrechen", null)
                .setPositiveButton("Verschieben", (d, w) -> {
                    List<Einsortieren.Ziel> chosen = new ArrayList<>();
                    for (int i = 0; i < boxes.size(); i++) if (boxes.get(i).isChecked()) chosen.add(plan.get(i));
                    store.runSort(chosen);
                })
                .setOnDismissListener(d -> store.sorting = null)
                .show();
    }

    private void showMergePlan() {
        Zusammenfuehren.Plan plan = store.merge;
        if (plan == null || store.busy || (mergeDialog != null && mergeDialog.isShowing())) return;
        int n = plan.jobs.size();
        StringBuilder text = new StringBuilder("Ordner 1: " + shortPath(plan.one) + " (" + plan.fromOne + ")"
                + "\nOrdner 2: " + shortPath(plan.two) + " (" + plan.fromTwo + ")"
                + "\n\nNeuer Ordner: " + shortPath(plan.target)
                + "\nDorthin werden verschoben: " + (n - plan.identical)
                + "\n  davon umbenannt (gleicher Name, anderer Inhalt): " + plan.renamed
                + "\nDoppelte (gleicher Name und Inhalt), die zweite Kopie wird gelöscht: " + plan.identical
                + "\nBleiben in den alten Ordnern (versteckte oder nicht lesbare Dateien): "
                + plan.staying
                + "\n\nUnterordner werden mitgenommen. Nichts wird überschrieben. Gelöscht werden nur identische zweite Kopien; "
                + "„Rückgängig“ stellt sie wieder her, solange die Datei in „" + plan.target.getName()
                + "“ unverändert ist.");
        if (!plan.errors.isEmpty()) text.append("\n\nNicht lesbar:\n").append(String.join("\n", plan.errors));
        MaterialAlertDialogBuilder ask = new MaterialAlertDialogBuilder(this)
                .setTitle(n == 0 ? "Nichts zu verschieben" : "Ordner zusammenführen?")
                .setMessage(text)
                .setNegativeButton(n == 0 ? "Schließen" : "Abbrechen", null)
                .setOnDismissListener(d -> store.merge = null);
        if (n > 0) ask.setPositiveButton("Zusammenführen", (d, w) -> store.runMerge(plan));
        mergeDialog = ask.show();
    }

    private void showMessage() {
        if (store.message == null || (messageDialog != null && messageDialog.isShowing())) return;
        messageDialog = new MaterialAlertDialogBuilder(this)
                .setMessage(store.message)
                .setPositiveButton("Schließen", null)
                .setOnDismissListener(d -> store.message = null)
                .show();
    }

    private void askLikeness() {
        int[] percent = {90, 85, 75};
        String[] labels = {"Streng: fast identisch (90 %)", "Mittel (85 %)", "Locker: auch nur ungefähr (75 %)"};
        new MaterialAlertDialogBuilder(this)
                .setTitle("Wie ähnlich müssen die Bilder sein?")
                .setItems(labels, (d, i) -> store.suggest(percent[i]))
                .setNegativeButton("Abbrechen", null)
                .show();
    }

    /** Die Vorschläge mit kleinen Bildern; jeder lässt sich abwählen. */
    private void showProposals() {
        List<Gruppieren.Vorschlag> found = store.proposals;
        if (found == null || store.busy || (proposalDialog != null && proposalDialog.isShowing())) return;
        float d = getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        List<CheckBox> checks = new ArrayList<>();
        for (Gruppieren.Vorschlag v : found) {
            CheckBox check = new CheckBox(this);
            check.setText((v.fresh ? "Neue Gruppe „" + v.group + "“: " : "Zu „" + v.group + "“: ") + v.files.size()
                    + (v.files.size() == 1 ? " Bild" : " Bilder"));
            check.setChecked(true);
            checks.add(check);
            box.addView(check);
            HorizontalScrollView scroll = new HorizontalScrollView(this);
            LinearLayout row = new LinearLayout(this);
            for (Bild e : v.files.subList(0, Math.min(12, v.files.size()))) {
                ImageView image = new ImageView(this);
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                image.setContentDescription(e.name());
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams((int) (64 * d), (int) (64 * d));
                p.setMarginEnd((int) (4 * d));
                row.addView(image, p);
                Glide.with(this).load(e.file).override(200, 200).into(image);
            }
            scroll.addView(row);
            box.addView(scroll);
        }
        ScrollView all = new ScrollView(this);
        all.addView(box);
        proposalDialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Vorschläge nach Aussehen")
                .setView(padded(all))
                .setNegativeButton("Abbrechen", null)
                .setPositiveButton("Zuordnen", (dialog, w) -> {
                    for (int i = 0; i < found.size(); i++) {
                        if (checks.get(i).isChecked()) store.assign(found.get(i).files, found.get(i).group);
                    }
                })
                .setOnDismissListener(dialog -> store.proposals = null)
                .show();
    }

    private void confirm(String title, String message, String ok, Runnable run) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton("Abbrechen", null)
                .setPositiveButton(ok, (d, w) -> run.run())
                .show();
    }

    /** Fragt vor dem Verschieben nach; label null = alle Gruppen. */
    private void confirmMove(String label) {
        List<Verschieben.Auftrag> jobs = new ArrayList<>();
        StringBuilder targets = new StringBuilder();
        for (Map.Entry<String, List<Bild>> g : groups().entrySet()) {
            if (g.getKey().isEmpty() || (label != null && !label.equals(g.getKey()))) continue;
            int n = 0;
            for (Bild e : g.getValue()) {
                if (!Ordner.isDone(e)) {
                    jobs.add(new Verschieben.Auftrag(e, g.getKey()));
                    n++;
                }
            }
            if (n > 0) targets.append("\n• ").append(Ordner.targetDir(store.root, g.getKey()).getName())
                    .append(": ").append(n);
        }
        if (jobs.isEmpty()) return;
        confirm(jobs.size() + (jobs.size() == 1 ? " Bild verschieben?" : " Bilder verschieben?"),
                (store.view.narrowed() ? "Nur die gefundenen Bilder, ausgeblendete bleiben liegen.\n" : "")
                        + "Ziel in " + store.root.getPath() + ":" + targets
                        + "\n\nVorhandene Dateien werden nicht überschrieben.",
                "Verschieben", () -> store.move(jobs, false));
    }

    private void confirmUndo() {
        Journal.Batch batch = store.lastBatch();
        if (batch == null || store.busy) return;
        boolean one = true;
        for (Journal.Op op : batch.ops) one &= op.from.getParentFile().equals(batch.ops.get(0).from.getParentFile());
        confirm("Letzte Aktion rückgängig machen?",
                batch.ops.size() + (batch.ops.size() == 1 ? " Datei wird" : " Dateien werden")
                        + (one ? " zurückverschoben nach " + shortPath(batch.ops.get(0).from.getParentFile())
                        : " an die alten Plätze zurückverschoben"),
                "Rückgängig", store::undo);
    }

    private FrameLayout padded(View view) {
        FrameLayout box = new FrameLayout(this);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 3, pad, 0);
        box.addView(view);
        return box;
    }

    private List<String> otherGroups(String except) {
        List<String> out = new ArrayList<>(allGroups().keySet());
        out.remove("");
        out.remove(except);
        return out;
    }

    private String existing(String name) {
        for (String g : allGroups().keySet()) if (!g.isEmpty() && Namen.fold(g).equals(Namen.fold(name))) return g;
        return name;
    }

    private void assignSelected() {
        List<Bild> files = selected();
        AutoCompleteTextView input = new AutoCompleteTextView(this);
        input.setHint("Name der Gruppe (antippen zeigt vorhandene)");
        input.setSingleLine(true);
        input.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, otherGroups("")));
        input.setThreshold(1);
        input.setOnClickListener(v -> input.showDropDown());
        new MaterialAlertDialogBuilder(this)
                .setTitle(files.size() + (files.size() == 1 ? " Bild zuordnen" : " Bilder zuordnen"))
                .setView(padded(input))
                .setNegativeButton("Abbrechen", null)
                .setPositiveButton("Zuordnen", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (!name.isEmpty() && !store.busy) store.assign(files, existing(name));
                })
                .show();
    }

    private void rename(String old) {
        EditText input = new EditText(this);
        input.setText(old);
        input.setSingleLine(true);
        input.selectAll();
        new MaterialAlertDialogBuilder(this)
                .setTitle("Gruppe umbenennen")
                .setMessage("Gilt für alle Bilder der Gruppe. Gibt es den neuen Namen schon, werden beide Gruppen zusammengelegt.")
                .setView(padded(input))
                .setNegativeButton("Abbrechen", null)
                .setPositiveButton("Umbenennen", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty() || name.equals(old) || store.busy) return;
                    String target = Namen.fold(name).equals(Namen.fold(old)) ? name : existing(name);
                    List<Bild> files = allGroups().get(old);
                    if (files == null) return;
                    store.current = target;
                    store.assign(files, target);
                })
                .show();
    }

    private void merge(String from) {
        List<String> others = otherGroups(from);
        new MaterialAlertDialogBuilder(this)
                .setTitle("„" + from + "“ zusammenlegen mit")
                .setItems(others.toArray(new String[0]), (d, i) -> {
                    List<Bild> files = allGroups().get(from);
                    if (files == null || store.busy) return;
                    store.current = others.get(i);
                    store.assign(files, others.get(i));
                })
                .setNegativeButton("Abbrechen", null)
                .show();
    }

    private void editNames() {
        EditText input = new EditText(this);
        input.setText(store.names);
        input.setHint("Ein Name pro Zeile");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setMinLines(5);
        input.setMaxLines(10);
        new MaterialAlertDialogBuilder(this)
                .setTitle("Eigene Namensliste")
                .setView(padded(input))
                .setNegativeButton("Abbrechen", null)
                .setPositiveButton("Anwenden", (d, w) -> {
                    if (!store.busy) store.setNames(input.getText().toString());
                })
                .show();
    }
}
