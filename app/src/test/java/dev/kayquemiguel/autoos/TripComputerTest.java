package dev.kayquemiguel.autoos;

import dev.kayquemiguel.autoos.infrastructure.TripComputer;
import org.junit.Test;
import static org.junit.Assert.*;

public class TripComputerTest {
    private static final long SEC = 1_000_000_000L;
    private final TripComputer trip = new TripComputer();

    private void sample(TripComputer.Source source, boolean test, double speed, long seconds) {
        trip.accept(source, test, speed, seconds * SEC, seconds * SEC);
    }
    private void nativeSpeed(double speed, long seconds) {
        sample(TripComputer.Source.CENTRAL, false, speed, seconds);
    }

    @Test public void integratesRawSpeedAndClassifiesCoverage() {
        nativeSpeed(10, 1); nativeSpeed(10, 2); nativeSpeed(0, 3); nativeSpeed(0, 4);
        TripComputer.Snapshot s = trip.snapshot(4 * SEC);
        assertEquals(0.015, s.distanceKm, 1e-9);
        assertEquals(3 * SEC, s.monitoredNanos);
        assertEquals(2 * SEC, s.movingNanos);
        assertEquals(SEC, s.stoppedNanos);
        assertEquals(18.0, s.averageKmh, 1e-9);
    }

    @Test public void noSampleAndSingleSampleHaveNoAverage() {
        assertNull(trip.snapshot(SEC).averageKmh);
        nativeSpeed(12, 1);
        assertNull(trip.snapshot(SEC).averageKmh);
        assertTrue(trip.snapshot(SEC).monitoring);
        assertFalse(trip.snapshot(3 * SEC).monitoring);
    }

    @Test public void duplicateAndOutOfOrderSamplesCannotCreateDistance() {
        nativeSpeed(10, 1); nativeSpeed(50, 1); nativeSpeed(50, 0);
        nativeSpeed(10, 2);
        assertEquals(0.010, trip.snapshot(2 * SEC).distanceKm, 1e-9);
    }

    @Test public void unavailableStaleAndLongGapsAreNotCountedAsStopped() {
        nativeSpeed(10, 1); nativeSpeed(Double.NaN, 2); nativeSpeed(10, 3);
        trip.accept(TripComputer.Source.CENTRAL, false, 10, 4 * SEC, 7 * SEC);
        nativeSpeed(10, 8); nativeSpeed(10, 12); nativeSpeed(10, 13);
        TripComputer.Snapshot s = trip.snapshot(13 * SEC);
        assertEquals(0.010, s.distanceKm, 1e-9);
        assertEquals(SEC, s.monitoredNanos);
        assertEquals(0, s.stoppedNanos);
    }

    @Test public void interruptionsAndSourceChangesDoNotJoinSegments() {
        nativeSpeed(10, 1); nativeSpeed(10, 2);
        trip.interrupt();
        nativeSpeed(10, 3); nativeSpeed(10, 4);
        sample(TripComputer.Source.PHONE, false, 20, 5);
        sample(TripComputer.Source.PHONE, false, 20, 6);
        assertEquals(0.040, trip.snapshot(6 * SEC).distanceKm, 1e-9);
    }

    @Test public void simulationDoesNotContaminateRealDistance() {
        nativeSpeed(10, 1); nativeSpeed(10, 2);
        sample(TripComputer.Source.PHONE, true, 20, 3);
        sample(TripComputer.Source.PHONE, true, 20, 4);
        assertTrue(trip.snapshot(4 * SEC).simulated);
        assertEquals(0.020, trip.snapshot(4 * SEC).distanceKm, 1e-9);
        nativeSpeed(10, 5); nativeSpeed(10, 6);
        assertFalse(trip.snapshot(6 * SEC).simulated);
        assertEquals(0.020, trip.snapshot(6 * SEC).distanceKm, 1e-9);
    }

    @Test public void resetClearsBothTotalsAndRejectsPreResetObservations() {
        nativeSpeed(10, 1); nativeSpeed(10, 2);
        sample(TripComputer.Source.PHONE, true, 20, 3);
        sample(TripComputer.Source.PHONE, true, 20, 4);
        trip.reset(5 * SEC);
        nativeSpeed(10, 4); nativeSpeed(10, 6);
        assertEquals(0, trip.snapshot(6 * SEC).distanceKm, 0);
        assertNull(trip.snapshot(6 * SEC).averageKmh);
        sample(TripComputer.Source.PHONE, true, 20, 7);
        assertEquals(0, trip.snapshot(7 * SEC).distanceKm, 0);
    }

    @Test public void subThresholdNoiseAndJitterAreNotMovement() {
        nativeSpeed(0.1, 1);
        trip.accept(TripComputer.Source.CENTRAL, false, 20, SEC + 100_000_000L,
                SEC + 100_000_000L);
        nativeSpeed(0.2, 2);
        assertEquals(0, trip.snapshot(2 * SEC).distanceKm, 0);
        assertEquals(SEC, trip.snapshot(2 * SEC).stoppedNanos);
    }
}
