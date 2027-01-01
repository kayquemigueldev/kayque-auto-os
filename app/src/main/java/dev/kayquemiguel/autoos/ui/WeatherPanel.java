package dev.kayquemiguel.autoos.ui;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import dev.kayquemiguel.autoos.R;
import dev.kayquemiguel.autoos.domain.WeatherCondition;
import dev.kayquemiguel.autoos.domain.WeatherSnapshot;
import dev.kayquemiguel.autoos.infrastructure.GpsFixPolicy;
import dev.kayquemiguel.autoos.infrastructure.OpenMeteoWeatherClient;
import dev.kayquemiguel.autoos.infrastructure.WeatherCache;

public final class WeatherPanel implements LocationListener {
    public interface ReadingListener {
        void onReading(CharSequence temperature, String detail, int iconResource);
    }

    private ReadingListener readingListener;

    public void setReadingListener(ReadingListener listener) {
        readingListener = listener;
    }

    public static final int LOCATION_REQUEST = 340;
    private static final long INTERVAL = WeatherCache.FRESH_AGE_MS;
    private static final long GPS_TIMEOUT_MS = 15000L;
    private static final long GPS_RETRY_MS = 60000L;
    private static final double FALLBACK_LATITUDE = -27.09861;
    private static final double FALLBACK_LONGITUDE = -48.91778;
    private static final String FALLBACK_KEY = FALLBACK_LATITUDE + "," + FALLBACK_LONGITUDE;
    private final Activity screen;
    private final LocationManager locations;
    private final TextView temperature, status;
    private final ImageView icon;
    private final WeatherCache cache;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final OpenMeteoWeatherClient client = new OpenMeteoWeatherClient();
    private final Runnable fallback = () -> load(null);
    private int generation;
    private long gpsRequestedAtNanos;
    private boolean active, waiting;
    private Future<?> request;

    public WeatherPanel(Activity screen) {
        this.screen = screen;
        locations = screen.getSystemService(LocationManager.class);
        temperature = screen.findViewById(R.id.temperatureText);
        status = screen.findViewById(R.id.weatherStatus);
        icon = screen.findViewById(R.id.weatherIcon);
        cache = new WeatherCache(screen.getSharedPreferences("weather_cache", Context.MODE_PRIVATE));
        temperature.setOnClickListener(v -> chooseLocation());
        status.setOnClickListener(v -> chooseLocation());
    }

    private boolean allowed() {
        return screen.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void chooseLocation() {
        if (allowed()) {
            start();
        } else {
            screen.requestPermissions(new String[]{
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION}, LOCATION_REQUEST);
        }
    }

    public void onLocationPermissionResult() {
        if (active) start();
    }

    @SuppressWarnings("MissingPermission")
    public void start() {
        stop();
        active = true;
        if (!allowed() || locations == null) {
            load(null);
            return;
        }
        try {
            if (!locations.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                load(null);
                return;
            }

            waiting = true;
            gpsRequestedAtNanos = SystemClock.elapsedRealtimeNanos();
            WeatherCache.Entry city = cache.read(false, FALLBACK_KEY, System.currentTimeMillis());
            if (city != null) {
                render(city.getSnapshot(), "Brusque", "Open-Meteo | cache "
                        + city.age(System.currentTimeMillis()) / 60000L + " min", "\nBuscando GPS...");
            } else {
                unavailable("Buscando GPS...", "");
            }

            // Do not accept a last-known fix or a network-derived location.
            locations.requestLocationUpdates(LocationManager.GPS_PROVIDER,
                    1000L, 0f, this, Looper.getMainLooper());
            handler.postDelayed(fallback, GPS_TIMEOUT_MS);
        } catch (SecurityException | IllegalArgumentException ignored) {
            load(null);
        }
    }

    @Override public void onLocationChanged(Location fix) {
        if (active && waiting && GpsFixPolicy.isUsable(
                fix, gpsRequestedAtNanos, SystemClock.elapsedRealtimeNanos())) {
            load(fix);
        }
    }
    @Override public void onProviderEnabled(String provider) {}
    @Override public void onProviderDisabled(String provider) {
        if (active && waiting && LocationManager.GPS_PROVIDER.equals(provider)) {
            load(null);
        }
    }
    @Override public void onStatusChanged(String provider, int state, Bundle extras) {}

    private void releaseLocation() {
        if (waiting && locations != null) {
            try { locations.removeUpdates(this); } catch (SecurityException ignored) {}
        }
        waiting = false;
        handler.removeCallbacks(fallback);
    }

    private void load(Location fix) {
        releaseLocation();
        final int token = generation;
        final boolean local = fix != null;
        final double lat = local ? Math.round(fix.getLatitude()*100)/100.0 : FALLBACK_LATITUDE;
        final double lon = local ? Math.round(fix.getLongitude()*100)/100.0 : FALLBACK_LONGITUDE;
        final String source = local ? "Local atual" : "Brusque";
        final String key = lat + "," + lon;
        final long refreshDelay = !local && allowed() ? GPS_RETRY_MS : INTERVAL;
        final String hint = allowed() ? "" : "\nToque para usar localização";
        final long now = System.currentTimeMillis();

        WeatherCache.Entry entry = cache.read(local, key, now);
        if (entry != null) {
            render(entry.getSnapshot(), source, "Open-Meteo | cache " + entry.age(now)/60000L + " min", hint);
            if (entry.isFresh(now)) {
                handler.postDelayed(this::start, Math.max(1000L, Math.min(refreshDelay, INTERVAL - entry.age(now))));
                return;
            }
        } else {
            unavailable(source + " · Consultando…", hint);
        }

        request = worker.submit(() -> {
            try {
                WeatherSnapshot value = client.fetch(lat, lon);
                handler.post(() -> {
                    if (!active || token != generation) return;
                    cache.save(local, key, value, System.currentTimeMillis());
                    render(value, source, "Open-Meteo", hint);
                    handler.postDelayed(this::start, refreshDelay);
                });
            } catch (Exception failure) {
                handler.post(() -> {
                    if (!active || token != generation) return;
                    long currentTime = System.currentTimeMillis();
                    WeatherCache.Entry cached = cache.read(local, key, currentTime);
                    if (cached != null) {
                        render(cached.getSnapshot(), source, "Open-Meteo | cache " + cached.age(currentTime)/60000L + " min", hint);
                    } else {
                        unavailable(source + "\nClima indisponível", hint);
                    }
                    handler.postDelayed(this::start, 60000L);
                });
            }
        });
    }

    private void render(WeatherSnapshot value, String source, String detail, String hint) {
        temperature.setText(Math.round(value.getTemperature()) + "°");
        status.setText(source + "\n" + value.getCondition().getDescription()
                + "\n" + detail + hint);
        int resource = iconFor(value.getCondition());
        icon.setImageResource(resource);
        if (readingListener != null) {
            String cache = detail.contains("cache") ? "\n" + detail.substring(detail.indexOf("cache")) : "";
            readingListener.onReading(temperature.getText(),
                    source + "\n" + value.getCondition().getDescription() + cache, resource);
        }
    }

    private void unavailable(String message, String hint) {
        temperature.setText("—°");
        status.setText(message + hint);
        icon.setImageResource(R.drawable.ic_weather_unknown);
        if (readingListener != null)
            readingListener.onReading(temperature.getText(), message, R.drawable.ic_weather_unknown);
    }

    private static int iconFor(WeatherCondition condition) {
        switch (condition) {
            case CLEAR: return R.drawable.ic_weather_clear;
            case PARTLY_CLOUDY: return R.drawable.ic_auto_weather;
            case CLOUDY: return R.drawable.ic_weather_cloud;
            case FOG: return R.drawable.ic_weather_fog;
            case DRIZZLE:
            case RAIN: return R.drawable.ic_weather_rain;
            case SNOW: return R.drawable.ic_weather_snow;
            case STORM: return R.drawable.ic_weather_storm;
            default: return R.drawable.ic_weather_unknown;
        }
    }

    public void stop() {
        active = false;
        generation++;
        releaseLocation();
        handler.removeCallbacksAndMessages(null);
        if (request != null) request.cancel(true);
    }

    public void close() {
        stop();
        worker.shutdownNow();
    }
}
