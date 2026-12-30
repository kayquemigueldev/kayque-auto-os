package dev.kayquemiguel.autoos.infrastructure;

import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.PlaybackState;

public final class MediaSessionPolicy {

    private static final long TRANSPORT_ACTIONS = PlaybackState.ACTION_PLAY
            | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
            | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS;

    private MediaSessionPolicy() {}

    public static boolean supports(PlaybackState state, long action) {
        return state != null && (state.getActions() & action) != 0;
    }

    public static boolean isPlaying(PlaybackState state) {
        if (state == null) return false;
        switch (state.getState()) {
            case PlaybackState.STATE_PLAYING:
            case PlaybackState.STATE_BUFFERING:
            case PlaybackState.STATE_CONNECTING:
            case PlaybackState.STATE_FAST_FORWARDING:
            case PlaybackState.STATE_REWINDING:
                return true;
            default:
                return false;
        }
    }

    public static boolean canToggle(PlaybackState state) {
        return supports(state, PlaybackState.ACTION_PLAY_PAUSE)
                || supports(state, isPlaying(state) ? PlaybackState.ACTION_PAUSE : PlaybackState.ACTION_PLAY);
    }

    /** Negative means the session does not expose useful media data or controls. */
    public static int rank(PlaybackState state, MediaMetadata metadata) {
        if (title(metadata).isEmpty() && !supports(state, TRANSPORT_ACTIONS)) return -1;
        if (isPlaying(state)) return 2;
        if (state != null && state.getState() == PlaybackState.STATE_PAUSED) return 1;
        return 0;
    }

    public static String title(MediaMetadata metadata) {
        return firstText(metadata, MediaMetadata.METADATA_KEY_TITLE,
                MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
    }

    public static String artist(MediaMetadata metadata) {
        return firstText(metadata, MediaMetadata.METADATA_KEY_ARTIST,
                MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
    }

    private static String firstText(MediaMetadata metadata, String... keys) {
        if (metadata == null) return "";
        for (String key : keys) {
            CharSequence value = metadata.getText(key);
            if (value != null && !value.toString().trim().isEmpty()) {
                return value.toString().trim();
            }
        }
        return "";
    }

    public static Bitmap artwork(MediaMetadata metadata) {
        if (metadata == null) return null;
        for (String key : new String[]{
                MediaMetadata.METADATA_KEY_ART,
                MediaMetadata.METADATA_KEY_ALBUM_ART,
                MediaMetadata.METADATA_KEY_DISPLAY_ICON}) {
            Bitmap art = metadata.getBitmap(key);
            if (art != null && !art.isRecycled()) return art;
        }
        return null;
    }
}
