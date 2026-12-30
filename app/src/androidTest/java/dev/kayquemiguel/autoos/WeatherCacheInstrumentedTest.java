package dev.kayquemiguel.autoos;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import dev.kayquemiguel.autoos.domain.WeatherCondition;
import dev.kayquemiguel.autoos.domain.WeatherSnapshot;
import dev.kayquemiguel.autoos.infrastructure.WeatherCache;

import org.junit.Before;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class WeatherCacheInstrumentedTest {
    private static final long NOW = 1_800_000_000_000L;
    private SharedPreferences preferences;
    private WeatherCache cache;

    @Before
    public void setup() {
        preferences = InstrumentationRegistry.getInstrumentation().getTargetContext()
                .getSharedPreferences("weather_cache_instrumented", Context.MODE_PRIVATE);
        preferences.edit().clear().commit();
        cache = new WeatherCache(preferences);
    }

    @After
    public void cleanup() {
        preferences.edit().clear().commit();
    }

    @Test
    public void persistsWeatherSnapshotAndAge() {
        cache.save(false, "brusque", snapshot(), NOW);
        WeatherCache.Entry entry = new WeatherCache(preferences)
                .read(false, "brusque", NOW + 60_000L);
        assertNotNull(entry);
        assertEquals(26.4, entry.getSnapshot().getTemperature(), 0.001);
        assertEquals(WeatherCondition.DRIZZLE, entry.getSnapshot().getCondition());
        assertEquals("2026-12-29T23:00", entry.getSnapshot().getObservationTime());
        assertEquals(60_000L, entry.age(NOW + 60_000L));
        assertTrue(entry.isFresh(NOW + 60_000L));
    }

    @Test
    public void distinguishesStaleAndExpiredEntries() {
        cache.save(false, "brusque", snapshot(), NOW);
        WeatherCache.Entry stale = cache.read(false, "brusque", NOW + WeatherCache.FRESH_AGE_MS);
        assertNotNull(stale);
        assertFalse(stale.isFresh(NOW + WeatherCache.FRESH_AGE_MS));
        assertNull(cache.read(false, "brusque", NOW + WeatherCache.MAX_AGE_MS));
        assertNull(cache.read(false, "brusque", NOW - 1));
    }

    @Test
    public void doesNotMixFallbackAndDifferentLocalRegions() {
        cache.save(false, "city", snapshot(), NOW);
        cache.save(true, "region-a", new WeatherSnapshot(18, WeatherCondition.CLOUDY, "time"), NOW);
        assertNull(cache.read(true, "region-b", NOW));
        assertEquals(26.4, cache.read(false, "city", NOW).getSnapshot().getTemperature(), 0.001);
        assertEquals(18, cache.read(true, "region-a", NOW).getSnapshot().getTemperature(), 0.001);
    }

    private WeatherSnapshot snapshot() {
        return new WeatherSnapshot(26.4, WeatherCondition.fromCode(51), "2026-12-29T23:00");
    }
}
