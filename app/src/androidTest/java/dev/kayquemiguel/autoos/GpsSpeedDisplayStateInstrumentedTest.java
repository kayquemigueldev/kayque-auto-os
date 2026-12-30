package dev.kayquemiguel.autoos;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import dev.kayquemiguel.autoos.infrastructure.GpsSpeedDisplayState;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class GpsSpeedDisplayStateInstrumentedTest {

    private static final long START = 100_000_000_000L;
    private static final long SECOND = 1_000_000_000L;

    @Test
    public void keepsLastValidSpeedDuringBriefInvalidSample() {
        GpsSpeedDisplayState state = new GpsSpeedDisplayState();
        state.accept(50, START, START);
        assertTrue(state.isCurrent(START));

        state.accept(null, START + SECOND, START + SECOND);
        assertEquals(Integer.valueOf(50), state.valueAt(START + SECOND));
        assertFalse(state.isCurrent(START + SECOND));
    }

    @Test
    public void invalidSamplesCannotExtendFiveSecondExpiry() {
        GpsSpeedDisplayState state = new GpsSpeedDisplayState();
        state.accept(50, START, START);
        state.accept(null, START + 4 * SECOND, START + 4 * SECOND);

        assertEquals(Integer.valueOf(50), state.valueAt(START + 5 * SECOND - 1));
        assertNull(state.valueAt(START + 5 * SECOND));
        assertFalse(state.isCurrent(START + 5 * SECOND));
    }

    @Test
    public void validZeroImmediatelyReplacesPreviousSpeed() {
        GpsSpeedDisplayState state = new GpsSpeedDisplayState();
        state.accept(50, START, START);
        state.accept(0, START + SECOND, START + SECOND);

        assertEquals(Integer.valueOf(0), state.valueAt(START + SECOND));
        assertTrue(state.isCurrent(START + SECOND));
    }

    @Test
    public void missingUpdatesMarkLastReadingBeforeExpiry() {
        GpsSpeedDisplayState state = new GpsSpeedDisplayState();
        state.accept(50, START, START);

        assertTrue(state.isCurrent(START + SECOND));
        assertFalse(state.isCurrent(START + 2 * SECOND));
        assertEquals(Integer.valueOf(50), state.valueAt(START + 2 * SECOND));
    }

    @Test
    public void noValidReadingOrResetNeverDisplaysFakeZero() {
        GpsSpeedDisplayState state = new GpsSpeedDisplayState();
        state.accept(null, START, START);
        assertNull(state.valueAt(START));

        state.accept(50, START + SECOND, START + SECOND);
        state.reset();
        assertNull(state.valueAt(START + SECOND));
        assertFalse(state.hasReading());
    }
}
