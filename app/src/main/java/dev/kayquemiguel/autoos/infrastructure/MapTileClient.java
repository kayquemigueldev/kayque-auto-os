package dev.kayquemiguel.autoos.infrastructure;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;
import okhttp3.Cache;
import okhttp3.CacheControl;
import okhttp3.Call;
import okhttp3.Dispatcher;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** On-demand raster tiles with HTTP expiry, conditional requests and cached fallback. */
public final class MapTileClient {
    private static final String BASE = "https://tile.openstreetmap.org/";
    private static final String USER_AGENT = "KayqueAutoOS/2.0 (+https://github.com/kayquemigueldev/kayque-auto-os)";
    private static final int MAX_TILE_BYTES = 1024 * 1024;
    private static MapTileClient instance;
    private final OkHttpClient client;

    public static synchronized MapTileClient get(Context context) {
        if (instance == null) instance = new MapTileClient(context.getApplicationContext());
        return instance;
    }

    private MapTileClient(Context context) {
        Dispatcher dispatcher = new Dispatcher();
        dispatcher.setMaxRequests(2);
        dispatcher.setMaxRequestsPerHost(2);
        client = new OkHttpClient.Builder()
                .dispatcher(dispatcher)
                .cache(new Cache(new File(context.getCacheDir(), "osm-visible-tiles"), 32L * 1024 * 1024))
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .callTimeout(12, TimeUnit.SECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                .addNetworkInterceptor(chain -> {
                    Response response = chain.proceed(chain.request());
                    if (response.isSuccessful() && response.header("Cache-Control") == null
                            && response.header("Expires") == null) {
                        return response.newBuilder().header("Cache-Control", "public, max-age=604800").build();
                    }
                    return response;
                })
                .build();
    }

    public Call newCall(int zoom, int x, int y) {
        return client.newCall(request(zoom, x, y, false));
    }

    private Request request(int zoom, int x, int y, boolean cacheOnly) {
        Request.Builder request = new Request.Builder()
                .url(BASE + zoom + "/" + x + "/" + y + ".png")
                .header("User-Agent", USER_AGENT);
        if (cacheOnly) request.cacheControl(CacheControl.FORCE_CACHE);
        return request.build();
    }

    public Bitmap cached(int zoom, int x, int y) {
        try (Response response = client.newCall(request(zoom, x, y, true)).execute()) {
            return decode(response);
        } catch (IOException | RuntimeException ignored) { return null; }
    }

    public static Bitmap decode(Response response) throws IOException {
        if (!response.isSuccessful()) return null;
        ResponseBody body = response.body();
        if (body == null || body.contentLength() > MAX_TILE_BYTES) return null;
        String contentType = response.header("Content-Type", "");
        if (!contentType.toLowerCase(java.util.Locale.ROOT).startsWith("image/png")) return null;
        try (InputStream in = body.byteStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = in.read(buffer)) != -1) {
                if (out.size() + count > MAX_TILE_BYTES) return null;
                out.write(buffer, 0, count);
            }
            byte[] bytes = out.toByteArray();
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
            if (bounds.outWidth != 256 || bounds.outHeight != 256) return null;
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        }
    }
}
