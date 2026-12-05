package com.gathin.tvhome;

import android.graphics.Bitmap;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Process-local connection to this app's receiver, not to other apps' media sessions. */
public final class AirPlayMusic {
    private static final Map<View, Consumer<Boolean>> CARDS = new IdentityHashMap<>();
    private static Snapshot snapshot;

    private AirPlayMusic() {}

    // Called on the main thread by the home activity and the receiver lifecycle scope.
    static void bind(View card, Consumer<Boolean> onCardVisibility) {
        if (card != null) {
            CARDS.put(card, onCardVisibility);
            render(card, onCardVisibility);
        }
    }

    static void unbind(View card) {
        CARDS.remove(card);
    }

    public static void publish(String title, String artist, Bitmap cover, boolean playing, Runnable toggle) {
        snapshot = new Snapshot(title, artist, cover, playing, toggle);
        render();
    }

    public static void clear() {
        snapshot = null;
        render();
    }

    private static void render() {
        CARDS.forEach(AirPlayMusic::render);
    }

    private static void render(View card, Consumer<Boolean> onVisibility) {
        Snapshot state = snapshot;
        if (onVisibility != null) onVisibility.accept(state != null);
        ImageView art = card.findViewById(R.id.airplayArtwork);
        ImageButton control = card.findViewById(R.id.airplayPlayPause);
        if (state == null) {
            card.setVisibility(View.GONE);
            art.setImageDrawable(null);
            control.setOnClickListener(null);
            return;
        }

        TextView title = card.findViewById(R.id.airplayTrack);
        TextView artist = card.findViewById(R.id.airplayArtist);
        title.setText(state.title.isEmpty() ? card.getResources().getString(R.string.builtin_airplay) : state.title);
        artist.setText(state.artist);
        artist.setVisibility(state.artist.isEmpty() ? View.GONE : View.VISIBLE);
        if (state.cover != null) {
            art.setImageBitmap(state.cover);
        } else {
            art.setImageResource(R.drawable.ic_airplay_music);
        }
        control.setImageResource(state.playing ? R.drawable.ic_airplay_pause : R.drawable.ic_airplay_play);
        control.setContentDescription(card.getResources().getString(
            state.playing ? R.string.builtin_airplay_pause : R.string.builtin_airplay_play));
        control.setOnClickListener(v -> state.toggle.run());
        card.setVisibility(View.VISIBLE);
    }

    private static final class Snapshot {
        final String title;
        final String artist;
        final Bitmap cover;
        final boolean playing;
        final Runnable toggle;

        Snapshot(String title, String artist, Bitmap cover, boolean playing, Runnable toggle) {
            this.title = title;
            this.artist = artist;
            this.cover = cover;
            this.playing = playing;
            this.toggle = toggle;
        }
    }
}
