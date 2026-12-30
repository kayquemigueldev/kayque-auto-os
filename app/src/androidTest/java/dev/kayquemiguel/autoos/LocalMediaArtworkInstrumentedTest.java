package dev.kayquemiguel.autoos;

import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.net.Uri;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import dev.kayquemiguel.autoos.infrastructure.LocalMediaArtwork;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Collections;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class LocalMediaArtworkInstrumentedTest {
    @Test public void onlyLocalContentUrisAreAccepted() {
        MediaMetadata metadata = new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_ART_URI, "https://example.invalid/cover.png")
                .putString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI, "file:///private/cover.jpg")
                .putString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI, "content://vendor.media/cover/1")
                .build();
        assertEquals(Collections.singletonList(Uri.parse("content://vendor.media/cover/1")),
                LocalMediaArtwork.uris(metadata));
        assertTrue(LocalMediaArtwork.uris(null).isEmpty());
    }

    @Test public void decodesAndDownsamplesLocalArtwork() throws Exception {
        Bitmap original = Bitmap.createBitmap(1024, 1024, Bitmap.Config.ARGB_8888);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        assertTrue(original.compress(Bitmap.CompressFormat.PNG, 100, bytes));
        original.recycle();
        Bitmap decoded = LocalMediaArtwork.decode(new ByteArrayInputStream(bytes.toByteArray()));
        assertNotNull(decoded);
        assertEquals(512, decoded.getWidth());
        assertEquals(512, decoded.getHeight());
        decoded.recycle();
    }

    @Test public void rejectsMalformedAndOversizedInputs() throws Exception {
        assertNull(LocalMediaArtwork.decode(null));
        assertNull(LocalMediaArtwork.decode(new ByteArrayInputStream(new byte[]{1,2,3})));
        assertNull(LocalMediaArtwork.decode(new ByteArrayInputStream(new byte[4 * 1024 * 1024 + 1])));
    }
}
