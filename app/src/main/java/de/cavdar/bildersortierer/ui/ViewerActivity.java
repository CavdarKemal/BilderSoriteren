package de.cavdar.bildersortierer.ui;

import android.graphics.drawable.Drawable;
import android.os.Bundle;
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
    private ViewPager2 pager;

    @Override
    protected void onCreate(Bundle state) {
        Ui.look(this);
        super.onCreate(state);
        List<Bild> list = Store.get(this).viewerList;
        if (list.isEmpty()) { // Prozess wurde neu gestartet
            finish();
            return;
        }
        setContentView(R.layout.activity_viewer);
        Ui.insets(findViewById(R.id.root));
        pager = findViewById(R.id.pager);
        TextView name = findViewById(R.id.name);
        pager.setAdapter(new Pages(list));
        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int i) {
                name.setText(list.get(i).name() + " (" + (i + 1) + " von " + list.size() + ")");
            }
        });
        int start = state != null ? state.getInt(INDEX) : getIntent().getIntExtra(INDEX, 0);
        pager.setCurrentItem(Math.max(0, Math.min(start, list.size() - 1)), false);
        findViewById(R.id.close).setOnClickListener(v -> finish());
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (pager != null) out.putInt(INDEX, pager.getCurrentItem());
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
