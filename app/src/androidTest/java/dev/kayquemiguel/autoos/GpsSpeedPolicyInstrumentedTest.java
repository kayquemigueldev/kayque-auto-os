package dev.kayquemiguel.autoos;

import android.location.Location;
import android.location.LocationManager;
import android.os.Build;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import dev.kayquemiguel.autoos.infrastructure.GpsSpeedPolicy;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

@RunWith(AndroidJUnit4.class)
public class GpsSpeedPolicyInstrumentedTest {

    private static final long REQUESTED = 100_000_000_000L;
    private static final long NOW = REQUESTED + 2_000_000_000L;

    @Test
    public void convertsReceiverMetersPerSecondToKilometersPerHour() {
        assertEquals(Integer.valueOf(36), read(fix(10f)));
        assertEquals(Integer.valueOf(90), read(fix(25f)));
        assertEquals(Integer.valueOf(50), read(fix(13.9f)));
    }

    @Test
    public void acceptsRealZeroButRejectsMissingSpeed() {
        assertEquals(Integer.valueOf(0), read(fix(0f)));
        Location noSpeed = fix(10f);
        noSpeed.removeSpeed();
        assertNull(read(noSpeed));
    }

    @Test
    public void rejectsInvalidAndImplausibleSpeed() {
        assertNull(read(fix(-1f)));
        assertNull(read(fix(Float.NaN)));
        assertNull(read(fix(Float.POSITIVE_INFINITY)));
        assertNull(read(fix(101f)));
    }

    @Test
    public void rejectsNonGpsAndInaccuratePosition() {
        Location network = fix(20f);
        network.setProvider(LocationManager.NETWORK_PROVIDER);
        assertNull(read(network));
        Location inaccurate = fix(20f);
        inaccurate.setAccuracy(51f);
        assertNull(read(inaccurate));
    }

    @Test
    public void rejectsOldAndFutureReadings() {
        Location location = fix(20f);
        location.setElapsedRealtimeNanos(REQUESTED - 1L);
        assertNull(read(location));
        location.setElapsedRealtimeNanos(REQUESTED);
        assertNull(GpsSpeedPolicy.toKilometersPerHour(
                location, REQUESTED, REQUESTED + 5_000_000_000L));
        location.setElapsedRealtimeNanos(NOW + 1L);
        assertNull(read(location));
    }

    @Test
    public void expiresSpeedAfterFiveSeconds() {
        assertTrue(GpsSpeedPolicy.isFresh(NOW, NOW + 4_999_999_999L));
        assertFalse(GpsSpeedPolicy.isFresh(NOW, NOW + 5_000_000_000L));
        assertFalse(GpsSpeedPolicy.isFresh(NOW + 1L, NOW));
    }

    @Test
    public void rejectsInaccurateSpeedWhenReceiverReportsAccuracy() {
        assumeTrue(Build.VERSION.SDK_INT >= 26);
        Location location = fix(20f);
        location.setSpeedAccuracyMetersPerSecond(4f);
        assertNull(read(location));
        location.setSpeedAccuracyMetersPerSecond(1f);
        assertEquals(Integer.valueOf(72), read(location));
    }

    private Integer read(Location location) {
        return GpsSpeedPolicy.toKilometersPerHour(location, REQUESTED, NOW);
    }

    private Location fix(float speed) {
        Location location = new Location(LocationManager.GPS_PROVIDER);
        location.setLatitude(-27.1);
        location.setLongitude(-48.92);
        location.setAccuracy(10f);
        location.setSpeed(speed);
        location.setElapsedRealtimeNanos(NOW - 1_000_000_000L);
        return location;
    }
}
