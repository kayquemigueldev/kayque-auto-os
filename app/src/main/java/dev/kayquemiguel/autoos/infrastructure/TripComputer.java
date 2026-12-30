package dev.kayquemiguel.autoos.infrastructure;

/** In-memory trip estimates from consecutive, recent GPS speed observations. */
public final class TripComputer {
    public enum Source { CENTRAL, PHONE }
    private static final long MAX_AGE = 2_000_000_000L;
    private static final long MAX_GAP = 2_500_000_000L;
    private static final long MIN_INTERVAL = 300_000_000L;
    private static final double STOP_THRESHOLD = 1.0 / 3.6; // 1 km/h

    private static final class Totals {
        double meters;
        long movingNanos, stoppedNanos;
    }

    public static final class Snapshot {
        public final double distanceKm;
        public final long monitoredNanos, movingNanos, stoppedNanos;
        public final Double averageKmh;
        public final boolean simulated, monitoring;
        public final Source source;

        private Snapshot(Totals totals, boolean simulated, boolean monitoring, Source source) {
            distanceKm = totals.meters / 1000d;
            movingNanos = totals.movingNanos;
            stoppedNanos = totals.stoppedNanos;
            monitoredNanos = movingNanos + stoppedNanos;
            averageKmh = monitoredNanos == 0 ? null : totals.meters * 3.6e9 / monitoredNanos;
            this.simulated = simulated;
            this.monitoring = monitoring;
            this.source = source;
        }
    }

    private Totals real = new Totals(), synthetic = new Totals();
    private Source source;
    private boolean simulated;
    private long previous = -1L, resetAt = 0L;
    private double previousSpeed;

    /** All calls are on the dashboard UI thread. NaN means unavailable, not stopped. */
    public void accept(Source nextSource, boolean nextSimulated, double speedMps,
                       long observedNanos, long nowNanos) {
        if (observedNanos < resetAt) return;
        if (source != nextSource || simulated != nextSimulated) {
            interrupt();
            source = nextSource;
            simulated = nextSimulated;
        }
        if (Double.isNaN(speedMps) || Double.isInfinite(speedMps)
                || speedMps < 0 || speedMps > 100 || observedNanos < 0
                || observedNanos > nowNanos || nowNanos - observedNanos >= MAX_AGE) {
            interrupt();
            return;
        }

        double filtered = speedMps < STOP_THRESHOLD ? 0 : speedMps;
        if (previous >= 0) {
            long delta = observedNanos - previous;
            // Ignore repeated observations and tiny timestamp jitter (phone age is approximate).
            if (delta < MIN_INTERVAL) return;
            if (delta <= MAX_GAP) {
                Totals totals = simulated ? synthetic : real;
                totals.meters += (previousSpeed + filtered) * 0.5 * delta / 1e9;
                if (previousSpeed == 0 && filtered == 0) totals.stoppedNanos += delta;
                else totals.movingNanos += delta;
            }
        }
        previous = observedNanos;
        previousSpeed = filtered;
    }

    /** Never bridge a pause, invalid fix, source switch or disconnected phone. */
    public void interrupt() {
        previous = -1L;
        previousSpeed = 0;
    }

    public void reset(long nowNanos) {
        real = new Totals();
        synthetic = new Totals();
        resetAt = nowNanos;
        interrupt();
    }

    public Snapshot snapshot(long nowNanos) {
        boolean monitoring = previous >= 0 && nowNanos >= previous
                && nowNanos - previous < MAX_AGE;
        return new Snapshot(simulated ? synthetic : real, simulated, monitoring, source);
    }
}
