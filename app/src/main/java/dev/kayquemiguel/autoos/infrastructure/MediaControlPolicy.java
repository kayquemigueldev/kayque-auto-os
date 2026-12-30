package dev.kayquemiguel.autoos.infrastructure;

import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import android.os.SystemClock;
import android.view.KeyEvent;

/** Exactly one command path per tap; compatibility keys target the selected session only. */
public final class MediaControlPolicy {
    private MediaControlPolicy() {}

    public enum Command { NONE, TRANSPORT, KEY }

    public static int rank(String preferredPackage, String sessionPackage,
                           PlaybackState state, MediaMetadata metadata) {
        int standard = MediaSessionPolicy.rank(state, metadata);
        if (preferredPackage == null) return standard;
        return preferredPackage.equals(sessionPackage) ? Math.max(0, standard) : -1;
    }

    public static Command command(PlaybackState state, long action, boolean useKeys) {
        if (keyCode(action) == KeyEvent.KEYCODE_UNKNOWN) return Command.NONE;
        if (useKeys) return Command.KEY;
        if (action == PlaybackState.ACTION_PLAY_PAUSE) {
            long direct = MediaSessionPolicy.isPlaying(state) ? PlaybackState.ACTION_PAUSE
                    : PlaybackState.ACTION_PLAY;
            if (MediaSessionPolicy.supports(state, direct)) return Command.TRANSPORT;
            if (MediaSessionPolicy.supports(state, action)) return Command.KEY;
            return Command.NONE;
        }
        return MediaSessionPolicy.supports(state, action) ? Command.TRANSPORT : Command.NONE;
    }

    public static int keyCode(long action) {
        if (action == PlaybackState.ACTION_SKIP_TO_PREVIOUS) return KeyEvent.KEYCODE_MEDIA_PREVIOUS;
        if (action == PlaybackState.ACTION_SKIP_TO_NEXT) return KeyEvent.KEYCODE_MEDIA_NEXT;
        if (action == PlaybackState.ACTION_PLAY_PAUSE) return KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
        return KeyEvent.KEYCODE_UNKNOWN;
    }

    public static boolean sendKey(MediaController session, long action) {
        int key = keyCode(action);
        if (session == null || key == KeyEvent.KEYCODE_UNKNOWN) return false;
        long down = SystemClock.uptimeMillis();
        boolean sentDown = session.dispatchMediaButtonEvent(
                new KeyEvent(down, down, KeyEvent.ACTION_DOWN, key, 0));
        boolean sentUp = session.dispatchMediaButtonEvent(
                new KeyEvent(down, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, key, 0));
        return sentDown && sentUp;
    }
}
