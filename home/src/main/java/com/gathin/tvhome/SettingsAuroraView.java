package com.gathin.tvhome;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

/** A slow aurora behind the settings UI, with the light and haze baked into separate, reusable layers. */
public final class SettingsAuroraView extends View {
    private static final long FRAME_MS = 42; // About 24 fps; the controls above still use their usual refresh rate.
    private static final long CYCLE_MS = 19_000;
    private static final double TAU = Math.PI * 2;

    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF hazeBounds = new RectF();
    private final RectF lightBounds = new RectF();
    private final SettingsAuroraMesh mesh = new SettingsAuroraMesh();
    private final float[] vertices = new float[SettingsAuroraMesh.COORDINATES];
    private Bitmap haze;
    private Bitmap light;
    private boolean motionEnabled;
    private boolean running;
    private long startedAt;
    private long phaseMillis;
    private final Runnable frame = this::advanceFrame;

    public SettingsAuroraView(Context context) {
        this(context, null);
    }

    public SettingsAuroraView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public SettingsAuroraView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Turn animation on while the owning settings page is resumed. Off keeps the static backdrop. */
    public void setMotionEnabled(boolean enabled) {
        motionEnabled = enabled;
        updateMotion();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateMotion();
    }

    @Override protected void onDetachedFromWindow() {
        stopMotion();
        super.onDetachedFromWindow();
    }

    @Override public void onVisibilityAggregated(boolean isVisible) {
        super.onVisibilityAggregated(isVisible);
        if (isVisible) updateMotion();
        else stopMotion();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) updateMotion();
        else stopMotion();
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        if (width <= 0 || height <= 0) return;
        if (haze == null) {
            haze = BitmapFactory.decodeResource(getResources(), R.drawable.settings_aurora_haze);
            light = BitmapFactory.decodeResource(getResources(), R.drawable.settings_aurora_light);
        }
        if (haze != null && light != null) {
            fit(hazeBounds, haze, width, height, 1f);
            fit(lightBounds, light, width, height, 1.10f);
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (haze == null || light == null) {
            canvas.drawColor(0xFF0B0817);
            return;
        }

        paint.setAlpha(255);
        canvas.drawBitmap(haze, null, hazeBounds, paint);

        double phase = phaseMillis * TAU / CYCLE_MS;
        mesh.fill(vertices, lightBounds.left, lightBounds.top,
                lightBounds.width(), lightBounds.height(), phase);
        paint.setAlpha(225 + (int) (22 * Math.sin(phase)));
        canvas.drawBitmapMesh(light, SettingsAuroraMesh.COLUMNS, SettingsAuroraMesh.ROWS,
                vertices, 0, null, 0, paint);
    }

    private static void fit(RectF bounds, Bitmap source, int width, int height, float overscan) {
        float scale = Math.max(width / (float) source.getWidth(), height / (float) source.getHeight()) * overscan;
        float dx = (source.getWidth() * scale - width) / 2f;
        float dy = (source.getHeight() * scale - height) / 2f;
        bounds.set(-dx, -dy, width + dx, height + dy);
    }

    private void updateMotion() {
        boolean animate = motionEnabled && isAttachedToWindow() && isShown()
                && getWindowVisibility() == VISIBLE && ValueAnimator.areAnimatorsEnabled();
        if (!animate) {
            stopMotion();
        } else if (!running) {
            running = true;
            startedAt = SystemClock.uptimeMillis() - phaseMillis;
            post(frame);
        }
    }

    private void advanceFrame() {
        if (!running) return;
        if (!ValueAnimator.areAnimatorsEnabled()) {
            stopMotion();
            return;
        }
        phaseMillis = (SystemClock.uptimeMillis() - startedAt) % CYCLE_MS;
        invalidate();
        postDelayed(frame, FRAME_MS);
    }

    private void stopMotion() {
        if (!running) return;
        running = false;
        removeCallbacks(frame);
    }
}
