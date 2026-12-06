package com.gathin.tvhome;

import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;

import java.util.Random;

/** Moves the always-on clock and status together, keeping the group within the screen. */
final class ClockScene {
    private static final long MOVE_MS = 60_000L;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private final View content;
    private final View musicCard;
    private final ClockRefresh clockRefresh;
    private ClockAuroraView aurora;
    private boolean running;
    private float anchorX = 0.5f;
    private float anchorY = 0.5f;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            anchorX = 0.18f + 0.64f * random.nextFloat();
            anchorY = 0.18f + 0.64f * random.nextFloat();
            positionForLayout();
            handler.postDelayed(this, MOVE_MS);
        }
    };

    ClockScene(View root) {
        content = root.findViewById(R.id.dreamContent);
        musicCard = root.findViewById(R.id.airplayMusic);
        musicCard.findViewById(R.id.airplayPlayPause).setVisibility(View.GONE);
        clockRefresh = new ClockRefresh(content);
        content.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> positionForLayout());
    }

    void start() {
        if (running) return;
        running = true;
        if (ClockScreensaverSettings.showAurora(content.getContext())) {
            ViewGroup background = (ViewGroup) content.getParent();
            aurora = new ClockAuroraView(content.getContext());
            background.addView(aurora, 0, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            aurora.start();
        }
        if (ClockScreensaverSettings.showNowPlaying(musicCard.getContext())) {
            AirPlayMusic.bind(musicCard, null);
        } else {
            musicCard.setVisibility(View.GONE);
        }
        anchorX = 0.5f;
        anchorY = 0.5f;
        positionForLayout();
        clockRefresh.start();
        handler.postDelayed(tick, MOVE_MS);
    }

    void stop() {
        if (!running) return;
        running = false;
        if (aurora != null) {
            aurora.stop();
            ((ViewGroup) aurora.getParent()).removeView(aurora);
            aurora = null;
        }
        AirPlayMusic.unbind(musicCard);
        handler.removeCallbacks(tick);
        clockRefresh.stop();
    }

    private void positionForLayout() {
        if (!running || content.getWidth() == 0 || content.getHeight() == 0) return;
        View parent = (View) content.getParent();
        if (parent.getWidth() == 0 || parent.getHeight() == 0) return;
        // A visible music card can change both dimensions. Use the same anchor, not the old top-left.
        content.setX(Math.max(0, parent.getWidth() - content.getWidth()) * anchorX);
        content.setY(Math.max(0, parent.getHeight() - content.getHeight()) * anchorY);
    }
}
