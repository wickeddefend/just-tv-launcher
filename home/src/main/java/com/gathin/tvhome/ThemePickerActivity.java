package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Full-screen theme list: remote focus previews; explicit actions download or apply. */
public final class ThemePickerActivity extends Activity {
    private static final String TAG = "ThemePicker";
    private static final String DEFAULT = "default";
    private static final String SAVED_FOCUS = "focused_theme";
    private static final String SAVED_CHANGE = "theme_changed";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService reads = Executors.newFixedThreadPool(2);
    private final Map<String, TextView> rowsByKey = new LinkedHashMap<>();
    private final LruCache<String, Bitmap> images = new LruCache<String, Bitmap>(12 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap bitmap) { return bitmap.getByteCount(); }
    };
    private List<ThemeCatalog.Entry> catalog = new ArrayList<>();
    private boolean loading;
    private boolean catalogFailed;
    private String installing;
    private String preferred;
    private boolean changed;
    private Item shown;
    private Future<?> previewRead;
    private Runnable previewRequest;
    private PopupWindow options;
    private SettingsAuroraView aurora;
    private boolean motion;
    private TextView back;
    private ScrollView scroll;
    private LinearLayout rows;
    private ImageView image;
    private TextView previewStatus;
    private TextView caption;

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_theme_picker);
        if (getResources().getBoolean(R.bool.rtl_menu_bar)) {
            findViewById(android.R.id.content).setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        }
        back = findViewById(R.id.themePickerBack);
        back.setOnClickListener(v -> finish());
        rows = findViewById(R.id.themePickerRows);
        scroll = findViewById(R.id.themePickerScroll);
        image = findViewById(R.id.themePickerImage);
        previewStatus = findViewById(R.id.themePickerPreviewStatus);
        caption = findViewById(R.id.themePickerCaption);
        aurora = findViewById(R.id.themePickerAurora);
        Config config = Config.load(this);
        motion = config.animations && !config.reducedMotion;
        setupViewport();

        File active = ThemeLibrary.selectedDirectory(this);
        preferred = state == null ? key(active) : state.getString(SAVED_FOCUS, key(active));
        changed = state != null && state.getBoolean(SAVED_CHANGE);
        if (changed) setResult(RESULT_OK);
        loading = true;
        buildRows(true);
        loadCatalog();
    }

    private void setupViewport() {
        LinearLayout content = findViewById(R.id.themePickerContent);
        LinearLayout preview = findViewById(R.id.themePickerPreview);
        View frame = findViewById(R.id.themePickerPreviewFrame);
        frame.setClipToOutline(true);
        content.addOnLayoutChangeListener((v, left, top, right, bottom, oldL, oldT, oldR, oldB) -> {
            int width = right - left;
            if (width <= 0) return;
            float density = getResources().getDisplayMetrics().density;
            boolean columns = SettingsViewport.showAppearanceSideBySide(width, density,
                    getResources().getConfiguration().fontScale);
            int mode = columns ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL;
            if (content.getOrientation() != mode) {
                content.removeView(preview);
                content.setOrientation(mode);
                if (columns) {
                    LinearLayout.LayoutParams list = new LinearLayout.LayoutParams(0, -1, 7);
                    list.setMarginEnd(dp(24));
                    scroll.setLayoutParams(list);
                    content.addView(preview, new LinearLayout.LayoutParams(0, -2, 10));
                } else {
                    LinearLayout.LayoutParams card = new LinearLayout.LayoutParams(-1, -2);
                    card.bottomMargin = dp(8);
                    content.addView(preview, 0, card);
                    scroll.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1));
                }
            }
        });
        preview.addOnLayoutChangeListener((v, left, top, right, bottom, oldL, oldT, oldR, oldB) -> {
            int width = right - left;
            if (width <= 0) return;
            int max = Math.max(dp(80), (int) (content.getHeight()
                    * (content.getOrientation() == LinearLayout.HORIZONTAL ? 0.88f : 0.48f)));
            int height = Math.min(Math.round(width * 9f / 16f), max);
            if (frame.getLayoutParams().height != height) {
                frame.getLayoutParams().height = height;
                frame.requestLayout();
            }
        });
    }

    private void loadCatalog() {
        reads.execute(() -> {
            List<ThemeCatalog.Entry> loaded;
            boolean failed = false;
            try {
                loaded = ThemeCatalog.fetch();
            } catch (IOException | RuntimeException e) {
                Log.w(TAG, "Could not load catalog", e);
                loaded = new ArrayList<>();
                failed = true;
            }
            List<ThemeCatalog.Entry> entries = loaded;
            boolean error = failed;
            ui.post(() -> {
                if (!alive()) return;
                catalog = entries;
                catalogFailed = error;
                loading = false;
                buildRows(false);
            });
        });
    }

    private void buildRows(boolean enterList) {
        View previous = getCurrentFocus();
        boolean refocus = enterList || (previous != null && previous != back);
        int scrollY = scroll.getScrollY();
        rows.removeAllViews();
        rowsByKey.clear();
        File current = ThemeLibrary.selectedDirectory(this);
        List<File> saved = ThemeLibrary.installed(this);
        Set<String> fingerprints = new HashSet<>();
        Set<String> installedSlugs = new HashSet<>();
        header(R.string.theme_picker_local);
        add(new Item(DEFAULT, getString(R.string.theme_picker_default), null, null), current);
        for (File file : saved) {
            String name = ThemeLibrary.displayName(file);
            String fingerprint = ThemeLibrary.fingerprint(file);
            ThemeCatalog.Entry source = catalogSource(name, fingerprint);
            if (source != null) installedSlugs.add(source.slug);
            fingerprints.add(fingerprint);
            add(new Item(key(file), name, file, source), current);
        }
        header(R.string.theme_picker_available);
        if (loading) {
            header(R.string.theme_catalog_loading);
        } else if (catalogFailed) {
            header(R.string.theme_catalog_unavailable);
            TextView retry = newRow(getString(R.string.theme_picker_retry), "");
            retry.setOnClickListener(v -> {
                loading = true;
                catalogFailed = false;
                buildRows(true);
                loadCatalog();
            });
            rows.addView(retry);
        } else if (catalog.isEmpty()) {
            header(R.string.theme_catalog_empty);
        } else {
            boolean hasAvailable = false;
            for (ThemeCatalog.Entry entry : catalog) {
                if (!installedSlugs.contains(entry.slug) && !fingerprints.contains(entry.fingerprint())) {
                    add(new Item(entry.slug, entry.name, null, entry), current);
                    hasAvailable = true;
                }
            }
            if (!hasAvailable) header(R.string.theme_picker_all_saved);
        }

        TextView desired = rowsByKey.get(preferred);
        if (desired == null) desired = rowsByKey.get(key(current));
        if (refocus && desired != null) {
            final TextView focus = desired;
            focus.requestFocus();
        } else if (desired != null) {
            showPreview((Item) desired.getTag());
        }
        if (!refocus) scroll.post(() -> scroll.scrollTo(0, scrollY));
    }

    private ThemeCatalog.Entry catalogSource(String name, String fingerprint) {
        ThemeCatalog.Entry legacyMatch = null;
        for (ThemeCatalog.Entry entry : catalog) {
            if (!fingerprint.isEmpty()) {
                if (fingerprint.equals(entry.fingerprint())) return entry;
            } else if (entry.name.equals(name)) {
                if (legacyMatch != null) return null;
                legacyMatch = entry;
            }
        }
        // Older local/ADB installs have a title but no catalog metadata.
        return legacyMatch;
    }

    private void header(int label) {
        TextView title = new TextView(this);
        title.setText(label);
        title.setTextSize(15);
        title.setTextColor(0xFFD8B8FF);
        title.setPadding(dp(6), dp(6), dp(6), dp(8));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) title.setAccessibilityHeading(true);
        rows.addView(title);
    }

    private void add(Item item, File current) {
        int subtitle;
        if (item.downloadable()) {
            subtitle = item.id.equals(installing) ? R.string.theme_catalog_downloading : R.string.theme_picker_fetch;
        } else if (Objects.equals(item.file, current)) {
            subtitle = R.string.theme_picker_current;
        } else {
            subtitle = item.file == null ? R.string.theme_picker_saved : R.string.theme_picker_saved_manage;
        }
        TextView row = newRow(item.title, getString(subtitle));
        row.setTag(item);
        row.setOnFocusChangeListener((view, focus) -> {
            if (focus) showPreview(item);
        });
        row.setOnClickListener(view -> {
            showPreview(item);
            if (item.downloadable()) download(item);
            else if (!Objects.equals(item.file, ThemeLibrary.selectedDirectory(this))) confirmApply(item);
        });
        if (item.file != null) {
            row.setOnLongClickListener(view -> {
                showOptions(row, item);
                return true;
            });
        }
        rowsByKey.put(item.id, row);
        rows.addView(row);
    }

    private TextView newRow(String title, String subtitle) {
        TextView row = new TextView(this);
        row.setBackgroundResource(R.drawable.theme_picker_row);
        row.setTextColor(getColorStateList(R.color.theme_picker_text));
        row.setTextSize(21);
        row.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        row.setPadding(dp(14), dp(8), dp(14), dp(8));
        row.setMinHeight(dp(62));
        row.setFocusable(true);
        row.setClickable(true);
        if (subtitle.isEmpty()) row.setText(title);
        else {
            android.text.SpannableString label = new android.text.SpannableString(title + "\n" + subtitle);
            label.setSpan(new android.text.style.RelativeSizeSpan(0.65f), title.length() + 1,
                    label.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            row.setText(label);
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(6);
        row.setLayoutParams(params);
        return row;
    }

    private void confirmApply(Item item) {
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.theme_picker_apply_confirm, item.title))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.theme_picker_apply, (dialog, which) -> {
                    if (ThemeLibrary.select(this, item.file)) {
                        changed = true;
                        setResult(RESULT_OK);
                        buildRows(true);
                    }
                })
                .show().getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }

    private void showOptions(TextView anchor, Item item) {
        if (item.file.equals(ThemeLibrary.selectedDirectory(this))) {
            Toast.makeText(this, R.string.theme_library_remove_select_other, Toast.LENGTH_SHORT).show();
            return;
        }
        if (options != null) options.dismiss();
        TextView remove = newRow(getString(R.string.theme_library_remove), "");
        PopupWindow popup = new PopupWindow(remove, Math.min(anchor.getWidth(), dp(250)), -2, true);
        options = popup;
        popup.setBackgroundDrawable(getDrawable(R.drawable.theme_picker_preview));
        popup.setElevation(dp(8));
        popup.setOutsideTouchable(true);
        remove.setOnClickListener(v -> {
            popup.dismiss();
            new AlertDialog.Builder(this)
                    .setMessage(getString(R.string.theme_library_remove_confirm, item.title))
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.theme_library_remove, (dialog, which) -> {
                        if (ThemeLibrary.remove(this, item.file)) {
                            preferred = key(ThemeLibrary.selectedDirectory(this));
                            buildRows(true);
                        } else {
                            Toast.makeText(this, R.string.theme_library_remove_failed, Toast.LENGTH_LONG).show();
                        }
                    })
                    .show().getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
        });
        popup.showAsDropDown(anchor);
        remove.requestFocus();
    }

    private void download(Item item) {
        if (installing != null) return;
        installing = item.id;
        buildRows(true);
        Bitmap thumbnail = images.get(item.id);
        ThemeLibrary.install(this, item.source, thumbnail, file -> {
            if (!alive()) return;
            boolean stayed = item.id.equals(preferred);
            installing = null;
            if (file != null && stayed) {
                preferred = key(file);
                Bitmap cached = images.get(item.id);
                if (cached != null) images.put(preferred, cached);
            }
            buildRows(false);
            Toast.makeText(this, file == null ? R.string.theme_catalog_download_failed
                    : R.string.theme_picker_download_ready, Toast.LENGTH_LONG).show();
        });
    }

    private void showPreview(Item item) {
        preferred = item.id;
        if (shown != null && shown.id.equals(item.id) && shown.source == item.source) return;
        shown = item;
        if (previewRequest != null) ui.removeCallbacks(previewRequest);
        if (previewRead != null) previewRead.cancel(true);
        caption.setText(item.title);
        Bitmap cached = images.get(item.id);
        if (cached != null) {
            showImage(cached, false);
            return;
        }
        image.setImageDrawable(null);
        previewStatus.setVisibility(View.VISIBLE);
        previewStatus.setText(R.string.theme_catalog_preview_loading);
        previewRequest = () -> previewRead = reads.submit(() -> {
            Bitmap bitmap = null;
            boolean isWallpaper = false;
            try {
                File directory = item.downloadable() ? null : item.file != null ? item.file : Config.dir(this);
                if (directory != null) bitmap = decode(new File(directory, ThemeLibrary.PREVIEW));
                if (bitmap == null && item.source != null && item.source.preview != null) {
                    try {
                        bitmap = ThemeCatalog.loadPreview(item.source);
                    } catch (IOException | RuntimeException e) {
                        Log.w(TAG, "Could not load catalog screenshot", e);
                    }
                }
                if (bitmap == null && directory != null) {
                    isWallpaper = true;
                    bitmap = decode(new File(directory, Config.WALLPAPER_NAME));
                    if (bitmap == null) {
                        List<File> wallpapers = WallpaperRotation.images(new File(directory, ThemeFiles.WALLPAPERS));
                        if (!wallpapers.isEmpty()) bitmap = decode(wallpapers.get(0));
                    }
                }
            } catch (RuntimeException e) {
                Log.w(TAG, "Could not load local preview", e);
            }
            Bitmap result = bitmap;
            boolean wallpaper = isWallpaper;
            ui.post(() -> {
                if (!alive() || shown != item) return;
                if (result != null && !wallpaper) images.put(item.id, result);
                showImage(result, wallpaper);
            });
        });
        ui.postDelayed(previewRequest, 140);
    }

    private void showImage(Bitmap bitmap, boolean wallpaper) {
        image.setImageBitmap(bitmap);
        image.setScaleType(wallpaper ? ImageView.ScaleType.CENTER_CROP : ImageView.ScaleType.FIT_CENTER);
        previewStatus.setVisibility(bitmap == null ? View.VISIBLE : View.GONE);
        if (bitmap == null) previewStatus.setText(R.string.theme_catalog_preview_unavailable);
        if (wallpaper && bitmap != null && shown != null) {
            caption.setText(shown.title + " · " + getString(R.string.theme_picker_preview_wallpaper));
        }
    }

    private static Bitmap decode(File file) {
        if (!file.isFile()) return null;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), opts);
        if (opts.outWidth < 1 || opts.outHeight < 1) return null;
        opts.inSampleSize = 1;
        while (Math.max(opts.outWidth, opts.outHeight) / opts.inSampleSize > 1440) opts.inSampleSize *= 2;
        opts.inJustDecodeBounds = false;
        return BitmapFactory.decodeFile(file.getPath(), opts);
    }

    private boolean alive() { return !isFinishing() && !isDestroyed(); }
    private int dp(int value) { return Math.round(getResources().getDisplayMetrics().density * value); }
    private static String key(File file) { return file == null ? DEFAULT : file.getName(); }

    @Override protected void onResume() {
        super.onResume();
        aurora.setMotionEnabled(motion);
    }

    @Override protected void onPause() {
        aurora.setMotionEnabled(false);
        super.onPause();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putString(SAVED_FOCUS, preferred);
        state.putBoolean(SAVED_CHANGE, changed);
        super.onSaveInstanceState(state);
    }

    @Override protected void onDestroy() {
        if (options != null) options.dismiss();
        ui.removeCallbacksAndMessages(null);
        reads.shutdownNow();
        images.evictAll();
        super.onDestroy();
    }

    private static final class Item {
        final String id;
        final String title;
        final File file;
        final ThemeCatalog.Entry source;

        Item(String id, String title, File file, ThemeCatalog.Entry source) {
            this.id = id;
            this.title = title;
            this.file = file;
            this.source = source;
        }

        boolean downloadable() { return file == null && source != null; }
    }
}
