package dev.kayquemiguel.autoos.infrastructure;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.core.location.GnssStatusCompat;
import androidx.core.location.LocationManagerCompat;

/** All calls and callbacks belong to the main thread. Only runs while the screen is open. */
public final class GpsDiagnosticProbe {
    private final Context context;
    private final LocationManager manager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private GpsDiagnosticState state = new GpsDiagnosticState();
    private GnssStatusCompat.Callback callback;
    private LocationListener listener;
    private long startedAt;
    private String subscription = "Não iniciada";

    public GpsDiagnosticProbe(Context context) {
        this.context = context;
        manager = context.getSystemService(LocationManager.class);
    }

    public boolean hasPermission() {
        return context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    public String providerStatus() {
        if (manager == null) return "Indisponível";
        try {
            if (!manager.getAllProviders().contains(LocationManager.GPS_PROVIDER)) return "Ausente";
            return manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ? "Ativado" : "Desativado";
        } catch (RuntimeException failure) { return "Não foi possível consultar"; }
    }

    public void start() {
        stop();
        state = new GpsDiagnosticState();
        startedAt = SystemClock.elapsedRealtime();
        if (!hasPermission()) { subscription = "Permissão de localização precisa necessária"; return; }
        if (!"Ativado".equals(providerStatus())) { subscription = "GPS indisponível ou desativado"; return; }

        callback = new GnssStatusCompat.Callback() {
            @Override public void onStarted() { if (callback == this) state.started(); }
            @Override public void onStopped() { if (callback == this) state.stopped(); }
            @Override public void onFirstFix(int ms) { if (callback == this) state.firstFix(ms); }
            @Override public void onSatelliteStatusChanged(GnssStatusCompat status) {
                if (callback != this) return;
                int count = status.getSatelliteCount(), used = 0;
                float strongest = Float.NaN;
                for (int i = 0; i < count; i++) {
                    if (status.usedInFix(i)) used++;
                    float signal = status.getCn0DbHz(i);
                    if (!Float.isNaN(signal) && !Float.isInfinite(signal)
                            && (Float.isNaN(strongest) || signal > strongest)) strongest = signal;
                }
                state.satellites(count, used, strongest, SystemClock.elapsedRealtime());
            }
        };
        try {
            subscription = LocationManagerCompat.registerGnssStatusCallback(manager, callback, handler)
                    ? "Telemetria solicitada" : "Telemetria não registrada";
        } catch (RuntimeException failure) { subscription = "Telemetria GNSS indisponível"; }

        listener = new LocationListener() {
            @Override public void onLocationChanged(Location location) {
                if (listener != this) return;
                // elapsedRealtimeNanos identifies old fixes delivered from cache.
                long now = SystemClock.elapsedRealtime();
                long time = location.getElapsedRealtimeNanos() / 1000000L;
                if (time < startedAt || time > now) return;
                state.fix(location.hasAccuracy() ? location.getAccuracy() : Float.NaN,
                        location.isFromMockProvider(), time);
            }
            @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
            @Override public void onProviderDisabled(String provider) {}
            @Override public void onProviderEnabled(String provider) {}
        };
        try {
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener,
                    Looper.getMainLooper());
            subscription += " | posição solicitada";
        } catch (RuntimeException failure) { subscription += " | posição indisponível"; }
    }

    public void stop() {
        GnssStatusCompat.Callback oldCallback = callback;
        LocationListener oldListener = listener;
        callback = null;
        listener = null;
        if (manager != null && oldCallback != null) {
            try { LocationManagerCompat.unregisterGnssStatusCallback(manager, oldCallback); }
            catch (RuntimeException ignored) {}
        }
        if (manager != null && oldListener != null) {
            try { manager.removeUpdates(oldListener); } catch (RuntimeException ignored) {}
        }
    }

    public String report() {
        long now = SystemClock.elapsedRealtime();
        return "GPS do Android: " + providerStatus()
                + "\nLocalização precisa: " + (hasPermission() ? "Permitida" : "Não permitida")
                + "\nTeste: " + Math.max(0, (now - startedAt) / 1000) + " s"
                + "\n" + subscription + "\n" + state.report(now);
    }
}
