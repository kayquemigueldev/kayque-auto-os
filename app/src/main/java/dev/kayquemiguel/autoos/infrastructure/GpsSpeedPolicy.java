package dev.kayquemiguel.autoos.infrastructure;

import android.location.Location;
import android.os.Build;

/** Accepts only recent receiver-reported GPS speed, never a calculated default. */
public final class GpsSpeedPolicy {

    private static final long MAX_AGE_NANOS = 5_000_000_000L;
    private static final float MAX_HORIZONTAL_ACCURACY_METERS = 50f;
    private static final float MAX_SPEED_ACCURACY_MPS = 3f;
    private static final float MAX_SPEED_MPS = 100f;

    private GpsSpeedPolicy() {}

    public static Integer toKilometersPerHour(
            Location fix, long requestedAtNanos, long nowNanos) {
        if (!GpsFixPolicy.isUsable(fix, requestedAtNanos, nowNanos)
                || !isFresh(fix.getElapsedRealtimeNanos(), nowNanos)
                || fix.getAccuracy() > MAX_HORIZONTAL_ACCURACY_METERS
                || !fix.hasSpeed()) {
            return null;
        }

        float speed = fix.getSpeed();
        if (Float.isNaN(speed) || speed < 0f || speed > MAX_SPEED_MPS) {
            return null;
        }

        if (Build.VERSION.SDK_INT >= 26 && fix.hasSpeedAccuracy()) {
            float accuracy = fix.getSpeedAccuracyMetersPerSecond();
            if (Float.isNaN(accuracy) || accuracy < 0f || accuracy > MAX_SPEED_ACCURACY_MPS) {
                return null;
            }
        }

        return (int) Math.round(speed * 3.6d);
    }

    public static boolean isFresh(long timestamp, long nowNanos) {
        return timestamp >= 0 && timestamp <= nowNanos
                && nowNanos - timestamp < MAX_AGE_NANOS;
    }
}
