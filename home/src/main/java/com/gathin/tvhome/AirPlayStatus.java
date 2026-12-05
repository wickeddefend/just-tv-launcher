package com.gathin.tvhome;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.Log;
import android.widget.TextView;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/** Receiver state shared by Home and the screensaver. Main thread only. */
public final class AirPlayStatus {
    public enum State {
        STARTING(R.string.airplay_status_starting, "#D5B870"),
        READY(R.string.airplay_status_ready, "#79D5A1"),
        CONNECTED(R.string.airplay_status_connected, "#8FC5FF"),
        UNAVAILABLE(R.string.airplay_status_unavailable, "#BDBFC7");

        final int label;
        final int color;

        State(int label, String color) {
            this.label = label;
            this.color = Color.parseColor(color);
        }
    }

    private static State state = State.UNAVAILABLE;
    private static final Set<TextView> VIEWS = Collections.newSetFromMap(new IdentityHashMap<>());

    private AirPlayStatus() {}

    static void bind(TextView view) {
        if (view != null) {
            VIEWS.add(view);
            render(view);
        }
    }

    static void unbind(TextView view) {
        VIEWS.remove(view);
    }

    static void ensureReceiver(Context context) {
        if (state != State.UNAVAILABLE) return;
        Intent start = new Intent().setClassName(context, "io.github.jqssun.airplay.service.AirPlayService")
                .setAction("io.github.jqssun.airplay.START_SERVER");
        try {
            publish(State.STARTING);
            context.startForegroundService(start);
        } catch (IllegalStateException | SecurityException e) {
            publish(State.UNAVAILABLE);
            Log.w("CleanHomeAirPlay", "Unable to start AirPlay", e);
        }
    }

    public static void publish(State next) {
        if (state == next) return;
        state = next;
        for (TextView view : VIEWS) render(view);
    }

    private static void render(TextView view) {
        float density = view.getResources().getDisplayMetrics().density;
        int diameter = Math.round(7 * density);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(state.color);
        dot.setBounds(0, 0, diameter, diameter);
        Drawable icon = view.getContext().getDrawable(R.drawable.ic_airplay_glyph);
        if (icon != null) icon.setBounds(0, 0, icon.getIntrinsicWidth(), icon.getIntrinsicHeight());
        view.setText(state.label);
        view.setCompoundDrawableTintList(null);
        view.setCompoundDrawablesRelative(icon, null, dot, null);
    }
}
