package dev.kayquemiguel.autoos.ui;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.TextView;

import dev.kayquemiguel.autoos.R;
import dev.kayquemiguel.autoos.infrastructure.GpsSpeedDisplayState;
import dev.kayquemiguel.autoos.infrastructure.GpsSpeedPolicy;
import dev.kayquemiguel.autoos.infrastructure.PhoneGpsBridge;
import dev.kayquemiguel.autoos.infrastructure.PhoneGpsReceiver;

/** Foreground-only GPS subscription. Does not require an Internet connection. */
public final class SpeedometerPanel implements LocationListener {

    public static final int LOCATION_REQUEST = 341;
    private static final long UPDATE_INTERVAL_MS = 1000L;

    public interface StatusListener {
        void onStatusChanged(String status);
    }

    private final Activity screen;
    private final LocationManager locations;
    private final TextView speedText;
    private final StatusListener statusListener;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private boolean active;
    private boolean listening;
    private long requestedAtNanos;
    private long lastProcessedNanos = -1L;
    private final GpsSpeedDisplayState readings = new GpsSpeedDisplayState();
    private final PhoneGpsBridge phone = PhoneGpsBridge.get();
    private String lastStatus;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!active) return;

            if (phone.isEnabled()) {
                if (listening) release();
                displayPhoneReading();
                handler.postDelayed(this, UPDATE_INTERVAL_MS);
                return;
            }
            updateSubscription();
            long now = SystemClock.elapsedRealtimeNanos();

            if (listening) {
                if (lastProcessedNanos >= 0L) {
                    displayReading(now);
                } else if (!GpsSpeedPolicy.isFresh(requestedAtNanos, now)) {
                    unavailable("Sem sinal GPS");
                }
            }
            handler.postDelayed(this, UPDATE_INTERVAL_MS);
        }
    };

    public SpeedometerPanel(Activity screen, StatusListener statusListener) {
        this.screen = screen;
        this.statusListener = statusListener;
        locations = screen.getSystemService(LocationManager.class);
        speedText = screen.findViewById(R.id.speedText);
        speedText.setOnClickListener(v -> chooseLocation());
    }

    private boolean allowed() {
        return screen.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void chooseLocation() {
        if (phone.isEnabled()) {
            new PhoneGpsSettingsPanel(screen).show();
            return;
        }
        if (allowed()) {
            start();
        } else {
            screen.requestPermissions(new String[]{
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
            }, LOCATION_REQUEST);
        }
    }

    public void onLocationPermissionResult() {
        if (active) start();
    }

    public void start() {
        stop();
        active = true;
        if (phone.isEnabled()) phone.start(screen);
        tick.run();
    }

    @SuppressWarnings("MissingPermission")
    private void updateSubscription() {
        if (!allowed()) {
            release();
            unavailable("Toque para autorizar GPS");
            return;
        }
        if (locations == null) {
            release();
            unavailable("GPS indisponível");
            return;
        }
        try {
            if (!locations.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                release();
                unavailable("GPS desativado");
                return;
            }
            if (!listening) {
                requestedAtNanos = SystemClock.elapsedRealtimeNanos();
                lastProcessedNanos = -1L;
                unavailable("Aguardando GPS...");
                locations.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER, UPDATE_INTERVAL_MS, 0f,
                        this, Looper.getMainLooper());
                listening = true;
            }
        } catch (SecurityException | IllegalArgumentException failure) {
            release();
            unavailable("GPS indisponível");
        }
    }

    @Override public void onLocationChanged(Location fix) {
        if (!active || !listening || phone.isEnabled() || fix == null
                || !LocationManager.GPS_PROVIDER.equals(fix.getProvider())) {
            return;
        }
        long now = SystemClock.elapsedRealtimeNanos();
        long timestamp = fix.getElapsedRealtimeNanos();
        if (timestamp < requestedAtNanos || timestamp <= lastProcessedNanos
                || timestamp > now) {
            return;
        }
        lastProcessedNanos = timestamp;

        Integer kmh = GpsSpeedPolicy.toKilometersPerHour(fix, requestedAtNanos, now);
        readings.accept(kmh, timestamp, now);
        displayReading(now);
    }

    private void displayPhoneReading() {
        PhoneGpsReceiver.Received received = phone.latest();
        if (received == null) {
            unavailable(phone.waitingStatus(screen));
            return;
        }
        Integer kmh = received.fix.speedKmh();
        String suffix = received.fix.simulated ? " (teste)" : "";
        if (kmh == null) {
            unavailable("GPS celular sem velocidade" + suffix);
            return;
        }
        long age = received.ageMillis(SystemClock.elapsedRealtimeNanos());
        if (age >= dev.kayquemiguel.autoos.infrastructure.PhoneGpsFix.MAX_AGE_MS) {
            unavailable("Aguardando celular");
            return;
        }
        render(kmh + " km/h", (age < 2000 ? "GPS celular" : "Celular: última leitura") + suffix);
    }

    private void displayReading(long now) {
        Integer kmh = readings.valueAt(now);
        if (kmh == null) {
            unavailable(readings.hasReading() ? "Sem sinal GPS" : "Velocidade indisponível");
        } else {
            render(kmh + " km/h", readings.isCurrent(now)
                    ? "Velocidade GPS" : "Última leitura GPS");
        }
    }

    @Override public void onProviderEnabled(String provider) {
        if (active && !phone.isEnabled() && LocationManager.GPS_PROVIDER.equals(provider)) {
            updateSubscription();
        }
    }

    @Override public void onProviderDisabled(String provider) {
        if (active && !phone.isEnabled() && LocationManager.GPS_PROVIDER.equals(provider)) {
            release();
            unavailable("GPS desativado");
        }
    }

    @Override public void onStatusChanged(String provider, int status, Bundle extras) {}

    private void unavailable(String status) {
        render("— km/h", status);
    }

    private void render(String value, String status) {
        if (!value.contentEquals(speedText.getText())) {
            speedText.setText(value);
        }
        if (!status.equals(lastStatus)) {
            lastStatus = status;
            statusListener.onStatusChanged(status);
        }
    }

    private void release() {
        if (listening && locations != null) {
            try {
                locations.removeUpdates(this);
            } catch (SecurityException ignored) {}
        }
        listening = false;
        lastProcessedNanos = -1L;
        readings.reset();
    }

    public void stop() {
        active = false;
        handler.removeCallbacks(tick);
        phone.stop();
        release();
        unavailable("Velocidade indisponível");
    }
}
