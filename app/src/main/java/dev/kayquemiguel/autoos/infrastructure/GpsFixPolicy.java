package dev.kayquemiguel.autoos.infrastructure;

import android.location.Location;
import android.location.LocationManager;

public final class GpsFixPolicy {

    private static final long MAX_FIX_AGE_NANOS = 15000000000L;

    private GpsFixPolicy() {}

    public static boolean isUsable(Location fix, long requestedAtNanos, long nowNanos) {
        if (fix == null || !LocationManager.GPS_PROVIDER.equals(fix.getProvider())
                || !fix.hasAccuracy()) {
            return false;
        }

        float accuracy = fix.getAccuracy();
        double latitude = fix.getLatitude();
        double longitude = fix.getLongitude();
        if (Float.isNaN(accuracy) || accuracy < 0 || accuracy > 5000f
                || Double.isNaN(latitude) || latitude < -90 || latitude > 90
                || Double.isNaN(longitude) || longitude < -180 || longitude > 180) {
            return false;
        }

        long timestamp = fix.getElapsedRealtimeNanos();
        return timestamp >= requestedAtNanos && timestamp <= nowNanos
                && nowNanos - timestamp <= MAX_FIX_AGE_NANOS;
    }
}
