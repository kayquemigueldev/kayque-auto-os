package dev.kayquemiguel.autoos;

import android.location.Location;
import android.location.LocationManager;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import dev.kayquemiguel.autoos.infrastructure.GpsFixPolicy;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class GpsFixPolicyInstrumentedTest {

    private static final long REQUESTED = 100000000000L;
    private static final long NOW = REQUESTED + 5000000000L;

    @Test
    public void acceptsFreshGpsFix() {
        assertTrue(GpsFixPolicy.isUsable(
                fix(LocationManager.GPS_PROVIDER, NOW - 1000000000L), REQUESTED, NOW));
    }

    @Test
    public void rejectsNetworkFixEvenIfRecent() {
        assertFalse(GpsFixPolicy.isUsable(
                fix(LocationManager.NETWORK_PROVIDER, NOW), REQUESTED, NOW));
    }

    @Test
    public void rejectsFixBeforeRequestOrFromFuture() {
        assertFalse(GpsFixPolicy.isUsable(
                fix(LocationManager.GPS_PROVIDER, REQUESTED - 1L), REQUESTED, NOW));
        assertFalse(GpsFixPolicy.isUsable(
                fix(LocationManager.GPS_PROVIDER, NOW + 1L), REQUESTED, NOW));
    }

    @Test
    public void rejectsExpiredOrInaccurateFix() {
        assertFalse(GpsFixPolicy.isUsable(
                fix(LocationManager.GPS_PROVIDER, REQUESTED), REQUESTED, NOW + 15000000000L));
        Location inaccurate = fix(LocationManager.GPS_PROVIDER, NOW);
        inaccurate.setAccuracy(6000f);
        assertFalse(GpsFixPolicy.isUsable(inaccurate, REQUESTED, NOW));
        inaccurate.setAccuracy(Float.NaN);
        assertFalse(GpsFixPolicy.isUsable(inaccurate, REQUESTED, NOW));
    }

    private Location fix(String provider, long elapsedNanos) {
        Location location = new Location(provider);
        location.setLatitude(-27.09861);
        location.setLongitude(-48.91778);
        location.setAccuracy(10f);
        location.setElapsedRealtimeNanos(elapsedNanos);
        return location;
    }
}
