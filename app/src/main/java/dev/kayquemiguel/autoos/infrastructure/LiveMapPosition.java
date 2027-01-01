package dev.kayquemiguel.autoos.infrastructure;

/** Transient position. Map eligibility is independent of GPS speed availability. */
public final class LiveMapPosition {
    public static final long MAX_AGE_NANOS = 5_000_000_000L;
    public final double latitude, longitude, accuracyMeters;
    public final long observationNanos;
    public final boolean phone, simulated;

    private LiveMapPosition(double latitude, double longitude, double accuracyMeters,
                            long observationNanos, boolean phone, boolean simulated) {
        this.latitude = latitude;
        this.longitude = longitude;
        this.accuracyMeters = accuracyMeters;
        this.observationNanos = observationNanos;
        this.phone = phone;
        this.simulated = simulated;
    }

    public static LiveMapPosition create(double lat, double lon, double accuracy, long observation,
                                         long now, boolean phone, boolean simulated) {
        if (!within(lat, -90, 90) || !within(lon, -180, 180) || !within(accuracy, 0, 500)
                || observation < 0 || observation > now || now - observation >= MAX_AGE_NANOS) return null;
        return new LiveMapPosition(lat, lon, accuracy, observation, phone, simulated);
    }

    public boolean isFresh(long now) {
        return now >= observationNanos && now - observationNanos < MAX_AGE_NANOS;
    }

    private static boolean within(double value, double min, double max) {
        return value >= min && value <= max;
    }
}
