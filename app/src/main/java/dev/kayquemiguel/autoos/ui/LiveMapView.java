package dev.kayquemiguel.autoos.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.util.LruCache;
import android.view.View;

import dev.kayquemiguel.autoos.infrastructure.LiveMapPosition;
import dev.kayquemiguel.autoos.infrastructure.MapTileClient;
import dev.kayquemiguel.autoos.infrastructure.MapTileProjection;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Response;

/** North-up follow-only raster map; Canvas rendering suits low-end head units. */
public final class LiveMapView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF destination = new RectF();
    private final LruCache<String, Bitmap> tiles = new LruCache<>(24);
    private final LruCache<String, Long> retryAfter = new LruCache<>(96);
    private final Map<String, Call> pending = new HashMap<>();
    private final Set<String> wanted = new HashSet<>();
    private boolean serverBlocked;
    private boolean tileSourceUnavailable;
    private int zoom = MapTileProjection.DEFAULT_ZOOM;
    private boolean active;
    private LiveMapPosition position;

    public LiveMapView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setContentDescription("Mapa integrado seguindo a posição GPS");
    }

    public void setActive(boolean active) {
        this.active = active;
        if (!active) {
            cancelPending();
            position = null;
            tiles.evictAll();
        }
        invalidate();
    }

    public void setPosition(LiveMapPosition position) {
        this.position = position;
        if (position == null) cancelPending();
        invalidate();
    }

    public void adjustZoom(int delta) {
        int next = MapTileProjection.clampZoom(zoom + delta);
        if (next == zoom) return;
        zoom = next;
        cancelPending();
        invalidate();
    }

    public int getZoom() { return zoom; }

    private void cancelPending() {
        for (Call call : pending.values()) call.cancel();
        pending.clear();
        wanted.clear();
    }

    @Override protected void onDetachedFromWindow() {
        setActive(false);
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(Color.rgb(25, 29, 36));
        LiveMapPosition fix = position;
        if (!active || fix == null || !fix.isFresh(SystemClock.elapsedRealtimeNanos())
                || getWidth() == 0 || getHeight() == 0) {
            cancelPending();
            drawMessage(canvas, "Aguardando posição GPS");
            return;
        }
        final float size = Math.max(256f, 256f * getResources().getDisplayMetrics().density);
        double cx = MapTileProjection.tileX(fix.longitude, zoom);
        double cy = MapTileProjection.tileY(fix.latitude, zoom);
        double left = cx - getWidth() / (2.0 * size);
        double top = cy - getHeight() / (2.0 * size);
        int x0 = (int)Math.floor(left), x1 = (int)Math.ceil(left + getWidth()/size) - 1;
        int y0 = (int)Math.floor(top), y1 = (int)Math.ceil(top + getHeight()/size) - 1;
        wanted.clear();
        for (int y = y0; y <= y1; y++) {
            if (!MapTileProjection.validY(y, zoom)) continue;
            for (int px = x0; px <= x1; px++) {
                wanted.add(key(zoom, MapTileProjection.wrapX(px, zoom), y));
            }
        }
        Iterator<Map.Entry<String, Call>> iterator = pending.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Call> entry = iterator.next();
            if (!wanted.contains(entry.getKey())) {
                entry.getValue().cancel();
                iterator.remove();
            }
        }

        int drawn = 0;
        for (int y = y0; y <= y1; y++) {
            if (!MapTileProjection.validY(y, zoom)) continue;
            for (int px = x0; px <= x1; px++) {
                int x = MapTileProjection.wrapX(px, zoom);
                String key = key(zoom, x, y);
                float dx = (float)((px - left) * size), dy = (float)((y - top) * size);
                Bitmap bitmap = tiles.get(key);
                if (bitmap != null) {
                    destination.set(dx, dy, dx + size + 1, dy + size + 1);
                    paint.setColor(Color.WHITE);
                    canvas.drawBitmap(bitmap, null, destination, paint);
                    drawn++;
                } else {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setColor(Color.rgb(39, 43, 51));
                    paint.setStrokeWidth(1f);
                    canvas.drawRect(dx, dy, dx + size, dy + size, paint);
                    paint.setStyle(Paint.Style.FILL);
                    requestTile(zoom, x, y, key);
                }
            }
        }
        if (drawn == 0) {
            drawMessage(canvas, tileSourceUnavailable ? "Imagens do mapa indisponíveis"
                    : pending.isEmpty() ? "Mapa sem imagens disponíveis" : "Carregando mapa...");
        }
        float mx = getWidth() / 2f, my = getHeight() / 2f;
        float radius = (float)(fix.accuracyMeters / MapTileProjection.metersPerPixel(fix.latitude, zoom, size));
        radius = Math.max(dp(10), Math.min(radius, Math.max(getWidth(), getHeight())));
        paint.setColor(0x35B2FA42);
        canvas.drawCircle(mx, my, radius, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(2));
        paint.setColor(0xC0B2FA42);
        canvas.drawCircle(mx, my, radius, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.rgb(31, 33, 40));
        canvas.drawCircle(mx, my, dp(12), paint);
        paint.setColor(fix.simulated ? Color.rgb(174,117,240) : Color.rgb(178,250,66));
        canvas.drawCircle(mx, my, dp(8), paint);
    }

    private void drawMessage(Canvas canvas, String message) {
        paint.setColor(Color.rgb(215, 214, 222));
        paint.setTextSize(dp(13));
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(message, getWidth()/2f, Math.max(dp(18), getHeight()/2f - dp(26)), paint);
        paint.setTextAlign(Paint.Align.LEFT);
    }

    private void requestTile(int z, int x, int y, String key) {
        if (!active || !isShown() || serverBlocked || tileSourceUnavailable || pending.containsKey(key)) return;
        Long retry = retryAfter.get(key);
        if (retry != null && SystemClock.elapsedRealtime() < retry) return;
        try {
            MapTileClient source = MapTileClient.get(getContext());
            Call call = source.newCall(z, x, y);
            pending.put(key, call);
            call.enqueue(new Callback() {
                @Override public void onFailure(Call request, IOException error) {
                    Bitmap fallback = request.isCanceled() ? null : source.cached(z, x, y);
                    finish(request, key, fallback, false);
                }

                @Override public void onResponse(Call request, Response response) {
                    Bitmap bitmap = null;
                    boolean blocked = response.code() == 403 || response.code() == 429;
                    try (Response closeable = response) {
                        bitmap = MapTileClient.decode(closeable);
                    } catch (IOException | RuntimeException ignored) {}
                    if (bitmap == null && !request.isCanceled()) bitmap = source.cached(z, x, y);
                    finish(request, key, bitmap, blocked);
                }
            });
        } catch (LinkageError | RuntimeException failure) {
            // Map imagery is optional. Preserve the GPS marker and other dashboard controls.
            // Never log tile URLs (which identify the vehicle's area).
            tileSourceUnavailable = true;
            for (Call other : pending.values()) {
                try { other.cancel(); } catch (LinkageError | RuntimeException ignored) {}
            }
            pending.clear();
            android.util.Log.e("LiveMap", "Tile client unavailable: " + failure.getClass().getSimpleName());
            invalidate();
        }
    }

    private void finish(Call call, String key, Bitmap bitmap, boolean blocked) {
        post(() -> {
            if (pending.get(key) != call) return;
            pending.remove(key);
            if (blocked) {
                // Stop contacting the tile service after a denial/rate limit this session.
                serverBlocked = true;
                for (Call other : pending.values()) other.cancel();
                pending.clear();
            }
            if (bitmap != null) tiles.put(key, bitmap);
            else retryAfter.put(key, SystemClock.elapsedRealtime() + 60_000L);
            if (active) invalidate();
        });
    }

    private static String key(int zoom, int x, int y) { return zoom + "/" + x + "/" + y; }
    private float dp(int value) { return value * getResources().getDisplayMetrics().density; }
}
