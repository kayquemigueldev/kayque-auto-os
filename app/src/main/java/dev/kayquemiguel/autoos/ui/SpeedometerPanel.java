package dev.kayquemiguel.autoos.ui;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.TextView;

import dev.kayquemiguel.autoos.R;
import dev.kayquemiguel.autoos.infrastructure.GpsSpeedDisplayState;
import dev.kayquemiguel.autoos.infrastructure.GpsSpeedPolicy;
import dev.kayquemiguel.autoos.infrastructure.GpsFixPolicy;
import dev.kayquemiguel.autoos.infrastructure.LiveMapPosition;
import dev.kayquemiguel.autoos.infrastructure.PhoneGpsBridge;
import dev.kayquemiguel.autoos.infrastructure.PhoneGpsReceiver;
import dev.kayquemiguel.autoos.infrastructure.TripComputer;

/** Foreground-only GPS subscription. Does not require an Internet connection. */
public final class SpeedometerPanel implements LocationListener {

    public static final int LOCATION_REQUEST = 341;
    private static final long UPDATE_INTERVAL_MS = 1000L;

    public interface StatusListener {
        void onStatusChanged(String status);
    }

    /** A second presentation of the same selected GPS source, not another subscription. */
    public interface ReadingListener {
        void onReading(Integer speedKmh, String status, boolean current);
    }

    private ReadingListener readingListener;

    public void setReadingListener(ReadingListener listener) {
        readingListener = listener;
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
    private final TripComputer trip;
    private Object phoneConnection;
    private long phoneSequence;
    private boolean usingPhone;
    private LiveMapPosition nativePosition;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!active) return;

            if (phone.isEnabled()) {
                if (listening) release();
                if (!usingPhone) {
                    trip.interrupt();
                    usingPhone = true;
                }
                displayPhoneReading();
                // Poll faster than the Companion's approximately one-second frames.
                handler.postDelayed(this, 250L);
                return;
            }
            if (usingPhone) {
                trip.interrupt();
                usingPhone = false;
                phoneConnection = null;
                phoneSequence = 0L;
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

    public SpeedometerPanel(Activity screen, StatusListener statusListener, TripComputer trip) {
        this.screen = screen;
        this.trip = trip;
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
        boolean simulated = fix.isFromMockProvider() || "ranchu".equals(Build.HARDWARE)
                || "goldfish".equals(Build.HARDWARE);
        nativePosition = GpsFixPolicy.isUsable(fix, requestedAtNanos, now)
                ? LiveMapPosition.create(fix.getLatitude(), fix.getLongitude(), fix.getAccuracy(), timestamp, now, false, simulated)
                : null;
        trip.accept(TripComputer.Source.CENTRAL, simulated,
                kmh == null ? Double.NaN : fix.getSpeed(), timestamp, now);
        displayReading(now);
    }

    /** Read the selected, fresh source; never substitute another source or require speed. */
    public LiveMapPosition currentMapPosition() {
        if (!active) return null;
        long now = SystemClock.elapsedRealtimeNanos();
        if (phone.isEnabled()) {
            PhoneGpsReceiver.Received reading = phone.latest();
            now = SystemClock.elapsedRealtimeNanos();
            if (reading == null || reading.ageMillis(now) >= dev.kayquemiguel.autoos.infrastructure.PhoneGpsFix.MAX_AGE_MS) return null;
            return LiveMapPosition.create(reading.fix.latitude, reading.fix.longitude,
                    reading.fix.accuracyMeters, reading.observationNanos(), now, true, reading.fix.simulated);
        }
        return allowed() && listening && nativePosition != null && nativePosition.isFresh(now)
                ? nativePosition : null;
    }

    private void displayPhoneReading() {
        PhoneGpsReceiver.Received received = phone.latest();
        if (received == null) {
            trip.interrupt();
            unavailable(phone.waitingStatus(screen));
            return;
        }
        Integer kmh = received.fix.speedKmh();
        long now = SystemClock.elapsedRealtimeNanos();
        if (received.connectionId != phoneConnection || received.sequence != phoneSequence) {
            if (received.connectionId != phoneConnection || received.sequence != phoneSequence + 1) {
                trip.interrupt();
            }
            phoneConnection = received.connectionId;
            phoneSequence = received.sequence;
            trip.accept(TripComputer.Source.PHONE, received.fix.simulated,
                    kmh == null ? Double.NaN : received.fix.speedMps,
                    received.observationNanos(), now);
        }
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
        boolean current = age < 2000;
        render(kmh, (current ? "GPS celular" : "Celular: última leitura") + suffix, current);
    }

    private void displayReading(long now) {
        Integer kmh = readings.valueAt(now);
        if (kmh == null) {
            unavailable(readings.hasReading() ? "Sem sinal GPS" : "Velocidade indisponível");
        } else {
            boolean current = readings.isCurrent(now);
            render(kmh, current ? "Velocidade GPS" : "Última leitura GPS", current);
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
        render(null, status, false);
    }

    private void render(Integer kmh, String status, boolean current) {
        String value = kmh == null ? "— km/h" : kmh + " km/h";
        if (!value.contentEquals(speedText.getText())) {
            speedText.setText(value);
        }
        if (!status.equals(lastStatus)) {
            lastStatus = status;
            statusListener.onStatusChanged(status);
        }
        if (readingListener != null) readingListener.onReading(kmh, status, current);
    }

    private void release() {
        if (!usingPhone) trip.interrupt();
        if (listening && locations != null) {
            try {
                locations.removeUpdates(this);
            } catch (SecurityException ignored) {}
        }
        listening = false;
        lastProcessedNanos = -1L;
        readings.reset();
        nativePosition = null;
    }

    public void stop() {
        active = false;
        handler.removeCallbacks(tick);
        phone.stop();
        trip.interrupt();
        phoneConnection = null;
        phoneSequence = 0;
        usingPhone = false;
        release();
        unavailable("Velocidade indisponível");
    }
}
