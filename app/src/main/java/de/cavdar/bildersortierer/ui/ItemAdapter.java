package de.cavdar.bildersortierer.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.signature.ObjectKey;

import de.cavdar.bildersortierer.R;
import de.cavdar.bildersortierer.core.Bild;
import de.cavdar.bildersortierer.core.Duplikate;

import java.util.ArrayList;
import java.util.List;

/** Ein Adapter für Gruppenliste, Bildraster und Duplikate. */
class ItemAdapter extends RecyclerView.Adapter<ItemAdapter.Holder> {
    static final int GROUP = 0;
    static final int HEADER = 1;
    static final int TILE = 2;

    static final class Item {
        int type;
        String key;
        String title;
        String info;
        boolean done;
        Bild bild;
        /** nur bei Duplikaten */
        Duplikate.Satz set;
        List<Bild> list;
    }

    interface Clicks {
        void group(String key);
        void tile(Item item);
        void longTile(Item item);
        void keep(Item item);
    }

    static final class Holder extends RecyclerView.ViewHolder {
        Holder(View v) {
            super(v);
        }
    }

    private final Clicks clicks;
    private List<Item> items = new ArrayList<>();
    boolean selecting;

    ItemAdapter(Clicks clicks) {
        this.clicks = clicks;
    }

    void show(List<Item> next, boolean selecting) {
        items = next;
        this.selecting = selecting;
        notifyDataSetChanged();
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    @Override
    public int getItemViewType(int i) {
        return items.get(i).type;
    }

    @Override
    public Holder onCreateViewHolder(ViewGroup parent, int type) {
        int layout = type == GROUP ? R.layout.row_group : type == HEADER ? R.layout.row_header : R.layout.row_tile;
        return new Holder(LayoutInflater.from(parent.getContext()).inflate(layout, parent, false));
    }

    @Override
    public void onBindViewHolder(Holder h, int i) {
        Item item = items.get(i);
        View v = h.itemView;
        if (item.type == HEADER) {
            ((TextView) v).setText(item.title);
        } else if (item.type == GROUP) {
            ((TextView) v.findViewById(R.id.name)).setText(item.title);
            TextView count = v.findViewById(R.id.count);
            count.setText(item.info);
            count.setTextColor(Ui.color(v.getContext(), item.done ? R.attr.cOk : R.attr.cSoft));
            v.setOnClickListener(x -> clicks.group(item.key));
        } else {
            bindTile(v, item);
        }
    }

    private void bindTile(View v, Item item) {
        Bild e = item.bild;
        View box = v.findViewById(R.id.box);
        ImageView image = v.findViewById(R.id.image);
        String name = e.name();
        ((TextView) v.findViewById(R.id.ext)).setText(name.substring(name.lastIndexOf('.') + 1));
        ((TextView) v.findViewById(R.id.name)).setText(name);
        ((TextView) v.findViewById(R.id.group)).setText(item.info);
        v.findViewById(R.id.check).setVisibility(e.selected && item.set == null ? View.VISIBLE : View.GONE);
        box.setBackgroundColor(Ui.color(v.getContext(), e.selected && item.set == null ? R.attr.cMark : R.attr.cTile));
        box.setContentDescription(name + (e.selected ? ", ausgewählt" : ""));
        box.setOnClickListener(x -> clicks.tile(item));
        box.setOnLongClickListener(x -> {
            clicks.longTile(item);
            return true;
        });
        Button keep = v.findViewById(R.id.keep);
        keep.setVisibility(item.set == null ? View.GONE : View.VISIBLE);
        if (item.set != null) {
            boolean marked;
            if (item.set.similar) { // ähnliche Bilder: nichts ist vorab markiert
                marked = item.set.remove.contains(e);
                keep.setText(marked ? "✓ Entfernen" : "Entfernen");
            } else {
                marked = item.set.keep == e;
                keep.setText(marked ? "✓ Bleibt" : "Behalten");
            }
            keep.setTextColor(Ui.color(v.getContext(), marked ? R.attr.cOk : R.attr.cInk));
            keep.setOnClickListener(x -> clicks.keep(item));
        }
        // nicht lesbare Bilder: das Dateikürzel dahinter bleibt als Platzhalter stehen
        Glide.with(image)
                .load(e.file)
                .signature(new ObjectKey(e.modified + ":" + e.size))
                .override(360, 360)
                .centerInside()
                .into(image);
    }

    @Override
    public void onViewRecycled(Holder h) {
        ImageView image = h.itemView.findViewById(R.id.image);
        if (image != null) Glide.with(image).clear(image);
    }
}
