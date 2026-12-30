package dev.kayquemiguel.autoos;

import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.PlaybackState;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import dev.kayquemiguel.autoos.infrastructure.MediaSessionPolicy;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class MediaSessionPolicyInstrumentedTest {

    @Test
    public void playingSessionRanksAbovePausedSession() {
        MediaMetadata metadata = new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, "Faixa")
                .build();
        assertTrue(MediaSessionPolicy.rank(state(PlaybackState.STATE_PLAYING, PlaybackState.ACTION_PAUSE), metadata)
                > MediaSessionPolicy.rank(state(PlaybackState.STATE_PAUSED, PlaybackState.ACTION_PLAY), metadata));
    }

    @Test
    public void ignoresSessionsWithoutMetadataOrTransport() {
        assertEquals(-1, MediaSessionPolicy.rank(null, null));
        assertEquals(-1, MediaSessionPolicy.rank(state(PlaybackState.STATE_NONE, 0), null));
        assertTrue(MediaSessionPolicy.rank(state(PlaybackState.STATE_PAUSED, PlaybackState.ACTION_PLAY), null) >= 0);
    }

    @Test
    public void respectsIndividualTransportActions() {
        PlaybackState state = state(PlaybackState.STATE_PAUSED,
                PlaybackState.ACTION_PLAY | PlaybackState.ACTION_SKIP_TO_NEXT);
        assertTrue(MediaSessionPolicy.canToggle(state));
        assertTrue(MediaSessionPolicy.supports(state, PlaybackState.ACTION_SKIP_TO_NEXT));
        assertFalse(MediaSessionPolicy.supports(state, PlaybackState.ACTION_SKIP_TO_PREVIOUS));
    }

    @Test
    public void toggleRequiresActionAppropriateToCurrentState() {
        assertFalse(MediaSessionPolicy.canToggle(null));
        assertFalse(MediaSessionPolicy.canToggle(state(PlaybackState.STATE_PLAYING, PlaybackState.ACTION_PLAY)));
        assertTrue(MediaSessionPolicy.canToggle(state(PlaybackState.STATE_PLAYING, PlaybackState.ACTION_PAUSE)));
        assertTrue(MediaSessionPolicy.canToggle(state(PlaybackState.STATE_PAUSED, PlaybackState.ACTION_PLAY_PAUSE)));
        assertTrue(MediaSessionPolicy.canToggle(state(PlaybackState.STATE_PLAYING, PlaybackState.ACTION_PLAY_PAUSE)));
    }

    @Test
    public void readsMetadataWithFallbackAndHandlesMissingFields() {
        MediaMetadata metadata = new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, " ")
                .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, "Faixa de teste")
                .putString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST, "Artista de teste")
                .build();
        assertEquals("Faixa de teste", MediaSessionPolicy.title(metadata));
        assertEquals("Artista de teste", MediaSessionPolicy.artist(metadata));
        assertEquals("", MediaSessionPolicy.title(null));
        assertEquals("", MediaSessionPolicy.artist(null));
    }

    @Test
    public void selectsProvidedBitmapAndHandlesMissingArtwork() {
        Bitmap cover = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888);
        MediaMetadata metadata = new MediaMetadata.Builder()
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, cover)
                .build();
        assertNotNull(MediaSessionPolicy.artwork(metadata));
        assertEquals(20, MediaSessionPolicy.artwork(metadata).getWidth());
        assertNull(MediaSessionPolicy.artwork(null));
    }

    @Test
    public void distinguishesReproducingFromPaused() {
        assertTrue(MediaSessionPolicy.isPlaying(state(PlaybackState.STATE_PLAYING, 0)));
        assertTrue(MediaSessionPolicy.isPlaying(state(PlaybackState.STATE_BUFFERING, 0)));
        assertFalse(MediaSessionPolicy.isPlaying(state(PlaybackState.STATE_PAUSED, 0)));
        assertFalse(MediaSessionPolicy.isPlaying(null));
    }

    private PlaybackState state(int state, long actions) {
        return new PlaybackState.Builder()
                .setState(state, 0L, state == PlaybackState.STATE_PLAYING ? 1f : 0f)
                .setActions(actions)
                .build();
    }
}
