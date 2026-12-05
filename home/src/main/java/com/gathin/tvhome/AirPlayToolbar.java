package com.gathin.tvhome;

import android.content.Context;
import android.view.Gravity;
import android.widget.TextView;
import android.widget.Toast;

/** Manual cast entry point and receiver controls for the Home toolbar. */
final class AirPlayToolbar {
    private AirPlayToolbar() {}

    static void bind(TextView button) {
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
                int hint = AirPlayStatus.isReceiverEnabled(context)
                        ? R.string.airplay_no_active_cast : R.string.airplay_receiver_off_hint;
                Toast.makeText(context, hint, Toast.LENGTH_SHORT).show();
            }
        });
        button.setOnLongClickListener(v -> {
            boolean enabled = !AirPlayStatus.isReceiverEnabled(context);
            AirPlayStatus.setReceiverEnabled(context, enabled);
            Toast.makeText(context, enabled ? R.string.airplay_receiver_on : R.string.airplay_status_off,
                    Toast.LENGTH_SHORT).show();
            return true;
        });
        AirPlayStatus.bindIcon(button);
    }

    static void unbind(TextView button) {
        AirPlayStatus.unbind(button);
    }

}
