package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.TransitionDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.widget.ImageView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Offline photo rotation with no wakeups between photos. */
public final class NightWallpaperView extends ImageView {
    private static final int[] PHOTOS = {
            R.drawable.night_yellowstone, R.drawable.night_arches,
            R.drawable.night_death_valley, R.drawable.night_big_bend
    };
    private static final int FADE_MS = 850;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable rotate = this::decodeNext;
    private final Runnable settle = this::finishTransition;
    private ExecutorService decoder;
    private Drawable current;
    private int index;
    private int generation;
    private boolean running;
    private boolean fade;
    private long intervalMs;

    public NightWallpaperView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    void show(boolean night, boolean foreground, boolean animate, long interval) {
        setVisibility(night ? VISIBLE : GONE);
        if (!night) {
            stopRotation();
            setImageDrawable(null);
            current = null;
            return;
        }
        if (current == null) {
            setImageResource(PHOTOS[index]);
            current = getDrawable();
        }
        if (!foreground || interval <= 0) {
            stopRotation();
            return;
        }
        fade = animate;
        intervalMs = interval;
        if (!running) {
            running = true;
            main.postDelayed(rotate, intervalMs);
        }
    }

    private void decodeNext() {
        int next = (index + 1) % PHOTOS.length;
        int request = generation;
        if (decoder == null) decoder = Executors.newSingleThreadExecutor();
        decoder.execute(() -> {
            Bitmap bitmap = BitmapFactory.decodeResource(getResources(), PHOTOS[next]);
            main.post(() -> {
                if (!running || request != generation) {
                    if (bitmap != null) bitmap.recycle();
                    return;
                }
                index = next;
                if (bitmap != null) present(new BitmapDrawable(getResources(), bitmap));
                main.postDelayed(rotate, intervalMs);
            });
        });
    }

    private void present(Drawable next) {
        if (fade && current != null) {
            TransitionDrawable transition = new TransitionDrawable(new Drawable[]{current, next});
            setImageDrawable(transition);
            transition.startTransition(FADE_MS);
            main.postDelayed(settle, FADE_MS);
        } else {
            setImageDrawable(next);
        }
        current = next;
    }

    private void finishTransition() {
        if (getDrawable() instanceof TransitionDrawable) setImageDrawable(current);
    }

    void stopRotation() {
        running = false;
        generation++;
        main.removeCallbacks(rotate);
        main.removeCallbacks(settle);
        finishTransition();
    }

    @Override protected void onDetachedFromWindow() {
        stopRotation();
        if (decoder != null) {
            decoder.shutdownNow();
            decoder = null;
        }
        super.onDetachedFromWindow();
    }
}
