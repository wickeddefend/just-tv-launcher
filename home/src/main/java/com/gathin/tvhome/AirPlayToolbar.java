package com.gathin.tvhome;

import android.content.Context;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

/** Manual cast entry point and receiver controls for the Home toolbar. */
final class AirPlayToolbar {
    private AirPlayToolbar() {}

    static void bind(TextView button, View.OnLongClickListener onMenu) {
        if (button == null) return;
        Context context = button.getContext();
        float density = button.getResources().getDisplayMetrics().density;
        int pad = Math.round(10 * density);
        button.getLayoutParams().width = Math.round(42 * density);
        button.setPaddingRelative(pad, 0, pad, 0);
        button.setGravity(Gravity.CENTER);
        button.setCompoundDrawablePadding(0);
        button.setFocusable(true);
        button.setOnClickListener(v -> {
            if (!AirPlayStatus.openCast(context)) {
                Toast.makeText(context, R.string.airplay_no_active_cast, Toast.LENGTH_SHORT).show();
            }
        });
        button.setOnLongClickListener(onMenu);
        AirPlayStatus.bindIcon(button);
    }

    static void unbind(TextView button) {
        AirPlayStatus.unbind(button);
    }

    static void openSettings(Context context) {
        context.startActivity(new Intent().setClassName(context, "io.github.jqssun.airplay.AirPlaySettingsActivity"));
    }
}
