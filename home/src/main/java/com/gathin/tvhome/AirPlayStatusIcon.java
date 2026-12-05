package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;

/** Keep the status dot coloured when the glass pill changes the icon from light to dark on focus. */
final class AirPlayStatusIcon extends Drawable {
    private final Drawable glyph;
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int size;
    private AirPlayStatus.State state = AirPlayStatus.State.OFF;
    private boolean focused;
    private int alpha = 255;

    AirPlayStatusIcon(Context context) {
        size = Math.round(22 * context.getResources().getDisplayMetrics().density);
        glyph = context.getDrawable(R.drawable.ic_airplay_toolbar).mutate();
        updateGlyph();
    }

    void setAirPlayState(AirPlayStatus.State state) {
        if (this.state == state) return;
        this.state = state;
        updateGlyph();
        invalidateSelf();
    }

    @Override public int getIntrinsicWidth() { return size; }
    @Override public int getIntrinsicHeight() { return size; }
    @Override public boolean isStateful() { return true; }

    @Override protected boolean onStateChange(int[] states) {
        boolean next = false;
        for (int value : states) {
            if (value == android.R.attr.state_focused) next = true;
        }
        if (focused == next) return false;
        focused = next;
        updateGlyph();
        return true;
    }

    @Override protected void onBoundsChange(Rect bounds) {
        glyph.setBounds(bounds);
    }

    @Override public void draw(@NonNull Canvas canvas) {
        glyph.draw(canvas);
        Rect b = getBounds();
        float radius = b.width() * .11f;
        float rim = radius + b.width() * .045f;
        float x = b.right - rim, y = b.top + rim;
        dot.setColor(focused ? 0xFFEDEDED : 0xFF353B47);
        dot.setAlpha(alpha);
        canvas.drawCircle(x, y, rim, dot);
        switch (state) {
            case OFF: dot.setColor(0xFF777D87); break;
            case READY: dot.setColor(focused ? 0xFF525C6C : 0xFFF0F4FA); break;
            case CONNECTED: dot.setColor(focused ? 0xFF168544 : 0xFF58E08E); break;
            case STARTING: dot.setColor(focused ? 0xFFA95900 : 0xFFFFBD63); break;
            default: dot.setColor(focused ? 0xFFBA2532 : 0xFFFF7884); break;
        }
        dot.setAlpha(alpha);
        canvas.drawCircle(x, y, radius, dot);
    }

    @Override public void setAlpha(int alpha) {
        this.alpha = alpha;
        updateGlyph();
        invalidateSelf();
    }

    @Override public void setColorFilter(ColorFilter filter) {
        glyph.setColorFilter(filter);
        invalidateSelf();
    }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

    private void updateGlyph() {
        glyph.setTint(focused ? 0xFF111111 : 0xFFFFFFFF);
        glyph.setAlpha(state == AirPlayStatus.State.OFF ? alpha * 58 / 100 : alpha);
    }
}
