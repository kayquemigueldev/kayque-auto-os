package dev.kayquemiguel.autoos.infrastructure;

/**
 * Keeps the last valid GPS speed through short, explicitly labelled gaps.
 * Invalid samples never extend the lifetime of a valid reading.
 */
public final class GpsSpeedDisplayState {

    private static final long CURRENT_MAX_AGE_NANOS = 2_000_000_000L;
    private Integer lastSpeed;
    private long lastValidTimestamp = -1L;
    private boolean latestSampleValid;

    public void accept(Integer speedKmh, long timestamp, long nowNanos) {
        if (speedKmh == null || speedKmh < 0
                || !GpsSpeedPolicy.isFresh(timestamp, nowNanos)
                || timestamp <= lastValidTimestamp) {
            latestSampleValid = false;
            return;
        }
        lastSpeed = speedKmh;
        lastValidTimestamp = timestamp;
        latestSampleValid = true;
    }

    public Integer valueAt(long nowNanos) {
        return hasReading() && GpsSpeedPolicy.isFresh(lastValidTimestamp, nowNanos)
                ? lastSpeed : null;
    }

    public boolean isCurrent(long nowNanos) {
        return latestSampleValid && valueAt(nowNanos) != null
                && nowNanos - lastValidTimestamp < CURRENT_MAX_AGE_NANOS;
    }

    public boolean hasReading() {
        return lastSpeed != null;
    }

    public void reset() {
        lastSpeed = null;
        lastValidTimestamp = -1L;
        latestSampleValid = false;
    }
}
