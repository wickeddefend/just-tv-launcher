package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.lang.ref.WeakReference;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Non-interactive preview of what Home is set to display; no second theme or playback state. */
public final class SettingsThemePreview extends LinearLayout {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ThreadPoolExecutor DECODER = new ThreadPoolExecutor(
            1, 1, 10, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), runnable -> {
                Thread thread = new Thread(runnable, "settings-wallpaper-preview");
                thread.setDaemon(true);
                return thread;
            });
    static {
        DECODER.allowCoreThreadTimeOut(true);
    }

    private static final int[] MOOD_LABELS = {
            R.string.settings_preview_morning, R.string.settings_preview_evening, R.string.settings_preview_night
    };

    private final FrameLayout hero;
    private final ImageView mainArt;
    private final TextView label;
    private final LinearLayout moods;
    private final boolean compact;
    private Config config;
    private ImageView cardArt;
    private Future<?> pending;
    private int generation;

    public SettingsThemePreview(Context context) {
        this(context, null);
    }

    public SettingsThemePreview(Context context, AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        setFocusable(false);
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        compact = getResources().getConfiguration().screenHeightDp < 590;

        hero = panel(24);
        addView(hero, new LayoutParams(LayoutParams.MATCH_PARENT, dp(compact ? 132 : 193)));
        mainArt = picture();
        hero.addView(mainArt, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        View scrim = new View(context);
        scrim.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xDB0C1026, 0x330C1026, Color.TRANSPARENT}));
        hero.addView(scrim, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        label = caption(14);
        label.setGravity(Gravity.BOTTOM | Gravity.START);
        label.setPadding(dp(16), 0, dp(16), dp(12));
        hero.addView(label, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        moods = new LinearLayout(context);
        moods.setOrientation(HORIZONTAL);
        LayoutParams moodParams = new LayoutParams(LayoutParams.MATCH_PARENT, dp(compact ? 63 : 76));
        moodParams.topMargin = dp(8);
        addView(moods, moodParams);
        clearPreview();
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (width <= 0 || width == oldWidth) return;
        int availableDp = getResources().getConfiguration().screenHeightDp;
        int cap = dp(Math.max(132, Math.min(290, Math.round(availableDp * 0.53f))));
        int heroHeight = Math.min(width * 9 / 16, cap);
        LayoutParams params = (LayoutParams) hero.getLayoutParams();
        if (heroHeight > 0 && params.height != heroHeight) {
            // Defer one frame so the parent can settle after changing the preview column width.
            hero.post(() -> {
                if (width != getWidth()) return;
                params.height = heroHeight;
                hero.setLayoutParams(params);
            });
        }
    }

    /** The optional art layer is an ImageView behind the theme card's focusable content. */
    void bind(Config config, ImageView themeCardArt) {
        cancelLoad();
        if (cardArt != themeCardArt) setCardImage(cardArt, null);
        this.config = config;
        cardArt = themeCardArt;
        setCardImage(cardArt, null);
        clearPreview();
        if (isAttachedToWindow()) load();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        load();
    }

    @Override protected void onDetachedFromWindow() {
        cancelLoad();
        clearPreview();
        setCardImage(cardArt, null);
        super.onDetachedFromWindow();
    }

    private void cancelLoad() {
        generation++;
        if (pending != null) {
            pending.cancel(true);
            DECODER.remove((Runnable) pending); // Drop a cancelled task that has not started yet.
            pending = null;
        }
    }

    private void load() {
        if (config == null) return;
        Config snapshot = config;
        int request = generation;
        boolean addCardArt = cardArt != null;
        Context app = getContext().getApplicationContext();
        WeakReference<SettingsThemePreview> target = new WeakReference<>(this);
        pending = DECODER.submit(() -> {
            Preview preview = decodePreview(app, snapshot, addCardArt);
            if (Thread.currentThread().isInterrupted()) return;
            MAIN.post(() -> {
                SettingsThemePreview view = target.get();
                if (view == null || request != view.generation || !view.isAttachedToWindow()) return;
                view.pending = null;
                view.render(preview);
            });
        });
    }

    private void clearPreview() {
        mainArt.setImageDrawable(null);
        label.setText(config != null && !config.wallpaperEnabled
                ? R.string.settings_preview_wallpaper_off : R.string.settings_preview_wallpaper_missing);
        moods.removeAllViews();
        moods.setVisibility(GONE);
    }

    private void render(Preview preview) {
        if (preview.main != null) {
            mainArt.setImageBitmap(preview.main);
            label.setText(R.string.settings_preview_wallpaper_active);
        }
        setCardImage(cardArt, preview.accent);
        for (int i = 0; i < preview.moods.length; i++) {
            if (preview.moods[i] != null) addMood(preview.moods[i], MOOD_LABELS[i]);
        }
        moods.setVisibility(moods.getChildCount() == 0 ? GONE : VISIBLE);
    }

    private void addMood(Bitmap image, int title) {
        FrameLayout tile = panel(13);
        tile.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        tile.setContentDescription(getContext().getString(title));
        ImageView art = picture();
        art.setImageBitmap(image);
        tile.addView(art, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        TextView text = caption(12);
        text.setGravity(Gravity.CENTER_HORIZONTAL);
        text.setText(title);
        text.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xD9080915, Color.TRANSPARENT}));
        text.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        text.setPadding(dp(9), dp(8), dp(9), dp(5));
        tile.addView(text, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        LayoutParams tileParams = new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
        if (moods.getChildCount() != 0) tileParams.setMarginStart(dp(6));
        moods.addView(tile, tileParams);
    }

    private FrameLayout panel(int radius) {
        FrameLayout panel = new FrameLayout(getContext());
        GradientDrawable background = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF32254E, 0xFF101A32, 0xFF25385C});
        background.setCornerRadius(dp(radius));
        panel.setBackground(background);
        panel.setClipToOutline(true);
        GradientDrawable edge = new GradientDrawable();
        edge.setColor(Color.TRANSPARENT);
        edge.setCornerRadius(dp(radius));
        edge.setStroke(Math.max(1, dp(1)), 0x817F6AA4);
        panel.setForeground(edge);
        return panel;
    }

    private ImageView picture() {
        ImageView image = new ImageView(getContext());
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        return image;
    }

    private TextView caption(int sp) {
        TextView text = new TextView(getContext());
        text.setTextSize(sp);
        text.setTextColor(0xFFF8F4FF);
        text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return text;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static void setCardImage(ImageView image, Bitmap artwork) {
        if (image == null) return;
        image.setFocusable(false);
        image.setClickable(false);
        image.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        // Keep the baked fade at the left edge, even if a card has an unusual aspect ratio.
        image.setScaleType(ImageView.ScaleType.FIT_XY);
        image.setImageBitmap(artwork);
        image.setVisibility(artwork == null ? INVISIBLE : VISIBLE);
    }

    private static final class Preview {
        Bitmap main;
        Bitmap accent;
        final Bitmap[] moods = new Bitmap[MOOD_LABELS.length];
    }

    private static Preview decodePreview(Context context, Config config, boolean addCardArt) {
        Preview preview = new Preview();
        if (!config.wallpaperEnabled || config.wallpapers.isEmpty()) return preview;
        List<File> currentGroup = config.wallpapers;
        if (!config.wallpaperMoods.isEmpty()) {
            LocalDateTime now = LocalDateTime.now();
            int[] sun = WallpaperMood.sun(now.toLocalDate(), context.getString(R.string.latitude),
                    context.getString(R.string.longitude), ZoneId.systemDefault());
            String mood = WallpaperMood.timeOfDay(now.getHour() * 60 + now.getMinute(), sun[0], sun[1]);
            currentGroup = WallpaperMood.select(config.wallpapers, config.wallpaperMoods, mood);
        }

        // Match Home's saved image only when it belongs to its current collection.
        SharedPreferences rotation = context.getSharedPreferences("wallpaper_rotation", Context.MODE_PRIVATE);
        StringBuilder collection = new StringBuilder();
        for (File file : config.wallpapers) collection.append(file.getName()).append(':')
                .append(file.length()).append(';');
        File displayed = collection.toString().equals(rotation.getString("collection", ""))
                ? WallpaperRotation.find(currentGroup, rotation.getString("image", "")) : null;
        LinkedHashSet<File> candidates = new LinkedHashSet<>();
        if (displayed != null) candidates.add(displayed);
        candidates.addAll(currentGroup);
        candidates.addAll(config.wallpapers);
        preview.main = firstImage(candidates, 800, config.wallpaperDim);
        for (int i = 0; i < WallpaperMood.ALL.length && !Thread.currentThread().isInterrupted(); i++) {
            Set<String> names = config.wallpaperMoods.get(WallpaperMood.ALL[i]);
            if (names == null || names.isEmpty()) continue;
            List<File> group = new ArrayList<>();
            for (File file : config.wallpapers) {
                if (names.contains(file.getName())) group.add(file);
            }
            preview.moods[i] = firstImage(group, 260, config.wallpaperDim);
        }
        if (preview.main != null && addCardArt && !Thread.currentThread().isInterrupted()) {
            Bitmap green = preview.moods[0] != null ? preview.moods[0] : preview.main;
            preview.accent = makeAccent(green, 0x1545399F);
        }
        return preview;
    }

    private static Bitmap firstImage(Iterable<File> images, int maxEdge, int dim) {
        for (File file : images) {
            if (Thread.currentThread().isInterrupted()) return null;
            Bitmap image = decode(file, maxEdge, dim);
            if (image != null) return image;
        }
        return null;
    }

    private static Bitmap decode(File file, int maxEdge, int dim) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), options);
        int width = options.outWidth, height = options.outHeight;
        if (!WallpaperSize.accepted(width, height)) return null;
        options.inJustDecodeBounds = false;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        options.inSampleSize = 1;
        int longest = Math.max(width, height);
        while (longest / options.inSampleSize > maxEdge * 2) options.inSampleSize *= 2;
        Bitmap source = BitmapFactory.decodeFile(file.getPath(), options);
        if (source == null) return null;
        int edge = Math.max(source.getWidth(), source.getHeight());
        if (edge <= maxEdge && dim == 0) return source;
        float scale = Math.min(1f, (float) maxEdge / edge);
        Bitmap scaled = Bitmap.createBitmap(Math.max(1, Math.round(source.getWidth() * scale)),
                Math.max(1, Math.round(source.getHeight() * scale)), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(scaled);
        canvas.drawBitmap(source, null, new Rect(0, 0, scaled.getWidth(), scaled.getHeight()),
                new Paint(Paint.FILTER_BITMAP_FLAG));
        if (dim > 0) canvas.drawColor((dim * 255 / 100) << 24);
        source.recycle();
        return scaled;
    }

    /** Prepare small transparent art once off the UI thread, never a shader per frame. */
    private static Bitmap makeAccent(Bitmap source, int tint) {
        int width = 480, height = 126;
        Bitmap accent = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(accent);
        int sourceWidth = source.getWidth(), sourceHeight = source.getHeight();
        float cover = Math.max((float) width / sourceWidth, (float) height / sourceHeight);
        float dx = (width - sourceWidth * cover) / 2f, dy = (height - sourceHeight * cover) / 2f;
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        canvas.drawBitmap(source, null, new RectF(dx, dy, dx + sourceWidth * cover, dy + sourceHeight * cover), paint);
        canvas.drawColor(tint);
        paint.setShader(new LinearGradient(0, 0, width, 0,
                new int[]{Color.TRANSPARENT, Color.TRANSPARENT, 0x49332A6A, 0xEC260F55},
                new float[]{0f, .31f, .57f, 1f}, Shader.TileMode.CLAMP));
        paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        canvas.drawRect(0, 0, width, height, paint);
        return accent;
    }
}
