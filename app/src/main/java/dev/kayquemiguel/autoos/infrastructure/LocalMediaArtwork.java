package dev.kayquemiguel.autoos.infrastructure;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadata;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** Optional session-provided content URIs only. Never fetch remote artwork or arbitrary files. */
public final class LocalMediaArtwork {
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    private static final int MAX_SOURCE_EDGE = 16384;
    private static final int MAX_EDGE = 512;

    private LocalMediaArtwork() {}

    public static List<Uri> uris(MediaMetadata metadata) {
        List<Uri> result = new ArrayList<>();
        if (metadata == null) return result;
        for (String key : new String[]{MediaMetadata.METADATA_KEY_ART_URI,
                MediaMetadata.METADATA_KEY_ALBUM_ART_URI, MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI}) {
            String value = metadata.getString(key);
            if (value == null || value.isEmpty()) continue;
            Uri uri = Uri.parse(value);
            if (ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())
                    && uri.getAuthority() != null && !uri.getAuthority().isEmpty()
                    && !result.contains(uri)) result.add(uri);
        }
        return result;
    }

    public static Bitmap load(ContentResolver resolver, List<Uri> uris) {
        for (Uri uri : uris) {
            if (Thread.currentThread().isInterrupted()) return null;
            if (!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) continue;
            try (InputStream stream = resolver.openInputStream(uri)) {
                Bitmap bitmap = decode(stream);
                if (bitmap != null) return bitmap;
            } catch (IOException | RuntimeException ignored) {
                // Not every player grants access to its content provider.
            }
        }
        return null;
    }

    public static Bitmap decode(InputStream input) throws IOException {
        if (input == null) return null;
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int length;
        while ((length = input.read(chunk)) != -1) {
            if (Thread.currentThread().isInterrupted() || length > MAX_BYTES - data.size()) return null;
            if (length == 0) return null;
            data.write(chunk, 0, length);
        }
        byte[] bytes = data.toByteArray();
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        if (options.outWidth <= 0 || options.outHeight <= 0
                || options.outWidth > MAX_SOURCE_EDGE || options.outHeight > MAX_SOURCE_EDGE) return null;
        options.inSampleSize = 1;
        while ((Math.max(options.outWidth, options.outHeight) + options.inSampleSize - 1)
                / options.inSampleSize > MAX_EDGE)
            options.inSampleSize *= 2;
        options.inJustDecodeBounds = false;
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
    }
}
