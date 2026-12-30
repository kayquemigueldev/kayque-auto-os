package dev.kayquemiguel.autoos.infrastructure;

/** One transient phone reading; no Android location-provider injection. */
public final class PhoneGpsFix {
    public static final long MAX_AGE_MS = 5000L;
    public final double latitude, longitude, accuracyMeters, speedMps, speedAccuracyMps, courseDegrees;
    public final long ageMillis;
    public final boolean simulated;

    public PhoneGpsFix(double latitude, double longitude, double accuracyMeters, double speedMps,
                       double speedAccuracyMps, double courseDegrees, long ageMillis, boolean simulated) {
        if (!range(latitude, -90, 90) || !range(longitude, -180, 180)
                || !range(accuracyMeters, 0, 10000)
                || !(speedMps == -1 || range(speedMps, 0, 100))
                || !(speedAccuracyMps == -1 || range(speedAccuracyMps, 0, 100))
                || !(courseDegrees == -1 || (range(courseDegrees, 0, 360) && courseDegrees < 360))
                || ageMillis < 0 || ageMillis >= MAX_AGE_MS) {
            throw new IllegalArgumentException("Invalid phone GPS fix");
        }
        this.latitude = latitude;
        this.longitude = longitude;
        this.accuracyMeters = accuracyMeters;
        this.speedMps = speedMps;
        this.speedAccuracyMps = speedAccuracyMps;
        this.courseDegrees = courseDegrees;
        this.ageMillis = ageMillis;
        this.simulated = simulated;
    }

    private static boolean range(double value, double min, double max) {
        return !Double.isNaN(value) && !Double.isInfinite(value) && value >= min && value <= max;
    }

    public Integer speedKmh() {
        if (accuracyMeters > 50 || speedMps < 0 || speedAccuracyMps > 3) return null;
        return (int) Math.round(speedMps * 3.6);
    }
}
