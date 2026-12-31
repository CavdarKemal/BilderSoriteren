package de.cavdar.bildersortierer.ui;

import android.graphics.drawable.Drawable;
import android.os.Bundle;
import java.util.ArrayList;
import java.io.IOException;
import java.io.File;
import de.cavdar.bildersortierer.core.Ordner;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.button.MaterialButton;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.OnBackPressedCallback;
import android.widget.Toast;
import android.widget.ImageView;
import android.graphics.RectF;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.load.resource.bitmap.DownsampleStrategy;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.bumptech.glide.signature.ObjectKey;

import de.cavdar.bildersortierer.R;
import de.cavdar.bildersortierer.core.Bild;

import java.util.List;

public class ViewerActivity extends AppCompatActivity {
    static final String INDEX = "index";
    private static final int MOVE = 1;
    private ViewPager2 pager;
    private Store store;
    private List<Bild> list;
    private Pages pages;
    private TextView name;
    /** offene Änderung am gezeigten Bild, null = nur ansehen */
    private Bearbeiten.Aenderung edit;
    private boolean cropping;
    private boolean saving;
    /** verkleinerte Fassung für die Vorschau */
    private Bitmap preview;
    private Bild moving;

    private final ActivityResultLauncher<Intent> folderPicker = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null && moving != null) {
                    store.moveTo(moving, new File(result.getData().getStringExtra(FolderActivity.PATH)));
                }
                moving = null;
            });

    @Override
    protected void onCreate(Bundle state) {
        Ui.look(this);
        super.onCreate(state);
        store = Store.get(this);
        list = new ArrayList<>(store.viewerList);
        list.removeIf(e -> e.trashed || !e.file.isFile());
        if (list.isEmpty()) { // Prozess wurde neu gestartet
            finish();
            return;
        }
        setContentView(R.layout.activity_viewer);
        Ui.insets(findViewById(R.id.root));
        pager = findViewById(R.id.pager);
        name = findViewById(R.id.name);
        pages = new Pages(list);
        pager.setAdapter(pages);
        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int i) {
                title();
            }
        });
        int start = state != null ? state.getInt(INDEX) : getIntent().getIntExtra(INDEX, 0);
        pager.setCurrentItem(Math.max(0, Math.min(start, list.size() - 1)), false);
        findViewById(R.id.close).setOnClickListener(v -> finish());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (edit != null) discard();
                else finish();
            }
        });
        if (state != null && state.getFloatArray("crop") != null) {
            edit = new Bearbeiten.Aenderung();
            edit.quarters = state.getInt("quarters");
            edit.percent = state.getInt("percent");
            float[] c = state.getFloatArray("crop");
            edit.crop.set(c[0], c[1], c[2], c[3]);
            cropping = state.getBoolean("cropping");
        }
        title();
        showEdit();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (store == null) return;
        store.listener = this::changed;
        changed();
    }

    @Override
    protected void onPause() {
        if (store != null) store.listener = null;
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (pager != null) out.putInt(INDEX, pager.getCurrentItem());
        if (edit != null) {
            out.putInt("quarters", edit.quarters);
            out.putInt("percent", edit.percent);
            out.putFloatArray("crop", new float[]{edit.crop.left, edit.crop.top, edit.crop.right, edit.crop.bottom});
            out.putBoolean("cropping", cropping);
        }
    }

    private Bild current() {
        return list.get(Math.min(pager.getCurrentItem(), list.size() - 1));
    }

    private void title() {
        if (list.isEmpty()) return;
        int i = Math.min(pager.getCurrentItem(), list.size() - 1);
        name.setText(list.get(i).name() + " (" + (i + 1) + " von " + list.size() + ")");
    }

    /** Nach Verschieben oder Löschen: weg ist, was nicht mehr zum Ordner gehört. */
    private void changed() {
        if (store.busy) return;
        if (store.message != null) {
            Toast.makeText(this, store.message + "\nZurück geht es mit „↩ Rückgängig“.", Toast.LENGTH_LONG).show();
            store.message = null;
        }
        boolean gone = list.removeIf(e -> e.trashed || !e.file.isFile());
        if (list.isEmpty()) {
            finish();
            return;
        }
        if (gone) pages.notifyDataSetChanged();
        title();
    }

    private void tool(ViewGroup bar, String label, Runnable run) {
        MaterialButton b = new MaterialButton(this, null, androidx.appcompat.R.attr.borderlessButtonStyle);
        b.setText(label);
        b.setTextColor(Color.WHITE);
        b.setEnabled(!saving);
        b.setOnClickListener(v -> {
            if (!store.busy && !saving) run.run();
        });
        bar.addView(b);
    }

    private void showEdit() {
        ViewGroup bar = findViewById(R.id.tools);
        bar.removeAllViews();
        tool(bar, "⟲ Links", () -> turn(-1));
        tool(bar, "⟳ Rechts", () -> turn(1));
        tool(bar, "✂ Ausschneiden", () -> {
            begin();
            cropping = true;
            showEdit();
        });
        tool(bar, "⤢ Größe", this::askSize);
        if (edit == null) {
            tool(bar, "📁 Verschieben", this::askFolder);
            tool(bar, "🗑 Löschen", this::askDelete);
        } else {
            tool(bar, saving ? "Speichert …" : "💾 Als Kopie speichern", this::save);
            tool(bar, "✕ Verwerfen", this::discard);
        }
        boolean on = edit != null;
        findViewById(R.id.pager).setVisibility(on ? View.INVISIBLE : View.VISIBLE);
        ImageView image = findViewById(R.id.preview);
        CropView frame = findViewById(R.id.crop);
        image.setVisibility(on ? View.VISIBLE : View.GONE);
        frame.setVisibility(on && cropping ? View.VISIBLE : View.GONE);
        if (!on) {
            image.setImageDrawable(null);
            preview = null;
            return;
        }
        if (preview == null) {
            File file = current().file;
            int[] full = Bearbeiten.size(file);
            int sample = 1;
            while (Math.max(full[0], full[1]) / sample > 2048) sample *= 2;
            preview = Bearbeiten.read(file, sample);
        }
        if (preview == null) {
            Toast.makeText(this, "Bild ist nicht lesbar", Toast.LENGTH_SHORT).show();
            discard();
            return;
        }
        Bitmap turned = Bearbeiten.turned(preview, edit.quarters);
        image.setImageBitmap(turned);
        frame.show(edit.crop, turned.getWidth(), turned.getHeight());
    }

    private void begin() {
        if (edit == null) edit = new Bearbeiten.Aenderung();
    }

    private void turn(int direction) {
        begin();
        edit.turn(direction);
        showEdit();
    }

    private void discard() {
        edit = null;
        cropping = false;
        showEdit();
    }

    private void askSize() {
        int[] full = Bearbeiten.size(current().file);
        if (full[0] == 0) return;
        begin();
        showEdit();
        if (edit == null) return;
        boolean side = edit.quarters % 2 != 0;
        float w = (side ? full[1] : full[0]) * edit.crop.width();
        float h = (side ? full[0] : full[1]) * edit.crop.height();
        int[] percents = {100, 75, 50, 25};
        String[] labels = new String[percents.length];
        for (int i = 0; i < percents.length; i++) {
            labels[i] = percents[i] + " %  (" + Math.round(w * percents[i] / 100) + " × "
                    + Math.round(h * percents[i] / 100) + ")";
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle("Größe der Kopie")
                .setItems(labels, (d, i) -> {
                    if (edit != null) edit.percent = percents[i];
                })
                .setNegativeButton("Abbrechen", null)
                .show();
    }

    private void save() {
        if (edit == null) return;
        if (!edit.any()) {
            Toast.makeText(this, "Es wurde nichts geändert.", Toast.LENGTH_SHORT).show();
            return;
        }
        Bild source = current();
        Bearbeiten.Aenderung change = edit;
        saving = true;
        showEdit();
        new Thread(() -> {
            Bearbeiten.Ergebnis done = null;
            String error = null;
            try {
                done = Bearbeiten.save(source.file, change);
            } catch (IOException | RuntimeException x) {
                error = x.getMessage();
            }
            Bearbeiten.Ergebnis result = done;
            String problem = error;
            runOnUiThread(() -> saved(source, result, problem));
        }, "speichern").start();
    }

    private void saved(Bild source, Bearbeiten.Ergebnis result, String problem) {
        saving = false;
        Bild copy = result == null ? null : store.added(source, result.file);
        if (isDestroyed()) return;
        if (copy == null) {
            Toast.makeText(this, "Nicht gespeichert: " + problem, Toast.LENGTH_LONG).show();
            showEdit();
            return;
        }
        int at = list.indexOf(source) + 1;
        list.add(at, copy);
        pages.notifyDataSetChanged();
        discard();
        pager.setCurrentItem(at, false);
        title();
        Toast.makeText(this, "Gespeichert als " + copy.name()
                + (result.halved ? "\nWegen der Größe in halber Auflösung." : ""), Toast.LENGTH_LONG).show();
    }

    private void askFolder() {
        moving = current();
        folderPicker.launch(new Intent(this, FolderActivity.class)
                .putExtra(FolderActivity.PATH, moving.file.getParent())
                .putExtra(FolderActivity.PURPOSE, "Hierhin verschieben"));
    }

    private void askDelete() {
        Bild e = current();
        new MaterialAlertDialogBuilder(this)
                .setTitle("Bild löschen?")
                .setMessage(e.name() + "\n\nEs wandert nach „" + Ordner.PAPIERKORB + "“ und lässt sich mit "
                        + "„↩ Rückgängig“ zurückholen. Den Papierkorb leerst du selbst.")
                .setNegativeButton("Abbrechen", null)
                .setPositiveButton("Löschen", (d, i) -> store.trash(e))
                .show();
    }

    private static final class Page extends RecyclerView.ViewHolder {
        Page(View v) {
            super(v);
        }
    }

    private final class Pages extends RecyclerView.Adapter<Page> {
        private final List<Bild> list;

        Pages(List<Bild> list) {
            this.list = list;
        }

        @Override
        public Page onCreateViewHolder(ViewGroup parent, int type) {
            return new Page(getLayoutInflater().inflate(R.layout.page_image, parent, false));
        }

        @Override
        public void onBindViewHolder(Page page, int i) {
            Bild e = list.get(i);
            ZoomImageView image = page.itemView.findViewById(R.id.image);
            View error = page.itemView.findViewById(R.id.error);
            error.setVisibility(View.GONE);
            image.setContentDescription(e.name());
            Glide.with(ViewerActivity.this)
                    .load(e.file)
                    .signature(new ObjectKey(e.modified + ":" + e.size))
                    .override(4096, 4096)
                    .downsample(DownsampleStrategy.CENTER_INSIDE)
                    .dontTransform()
                    .listener(new RequestListener<Drawable>() {
                        @Override
                        public boolean onLoadFailed(GlideException x, Object model, Target<Drawable> t,
                                                    boolean first) {
                            error.setVisibility(View.VISIBLE);
                            return false;
                        }

                        @Override
                        public boolean onResourceReady(Drawable d, Object model, Target<Drawable> t,
                                                       DataSource source, boolean first) {
                            return false;
                        }
                    })
                    .into(image);
        }

        @Override
        public int getItemCount() {
            return list.size();
        }
    }
}
