package com.gathin.tvhome;

import android.content.Context;
import android.service.dreams.DreamService;
import android.view.View;

/** Non-interactive system screensaver: a clock and the app's AirPlay receiver on black. */
public final class ClockDream extends DreamService {
    private View root;
    private ClockScene scene;

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));
    }

    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        setScreenBright(false);
        setContentView(R.layout.dream_clock);
        root = getWindow().getDecorView();
        ClockFormat.apply(root, Config.load(this).clockFormat);
        scene = new ClockScene(root);
        root.findViewById(R.id.airplayPlayPause).setVisibility(View.GONE);
    }

    @Override public void onDreamingStarted() {
        super.onDreamingStarted();
        if (root == null || scene == null) return;
        AirPlayStatus.bind(root.findViewById(R.id.airplayStatus));
        AirPlayMusic.bind(root.findViewById(R.id.airplayMusic), null);
        AirPlayStatus.ensureReceiver(this);
        scene.start();
    }

    @Override public void onDreamingStopped() {
        stopScene();
        super.onDreamingStopped();
    }

    @Override public void onDetachedFromWindow() {
        stopScene();
        root = null;
        scene = null;
        super.onDetachedFromWindow();
    }

    private void stopScene() {
        if (root != null) {
            AirPlayMusic.unbind(root.findViewById(R.id.airplayMusic));
            AirPlayStatus.unbind(root.findViewById(R.id.airplayStatus));
        }
        if (scene != null) scene.stop();
    }
}
