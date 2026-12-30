package dev.kayquemiguel.autoos.infrastructure;

import android.content.SharedPreferences;

import dev.kayquemiguel.autoos.domain.WeatherCondition;
import dev.kayquemiguel.autoos.domain.WeatherSnapshot;

public final class WeatherCache {
    public static final long FRESH_AGE_MS = 15 * 60_000L;
    public static final long MAX_AGE_MS = 6 * 60 * 60_000L;

    private final SharedPreferences preferences;

    public WeatherCache(SharedPreferences preferences) {
        this.preferences = preferences;
    }

    public void save(boolean local, String key, WeatherSnapshot snapshot, long fetchedAt) {
        String prefix = local ? "local." : "brusque.";
        preferences.edit()
                .putString(prefix + "key", key)
                .putLong(prefix + "temperature", Double.doubleToLongBits(snapshot.getTemperature()))
                .putString(prefix + "condition", snapshot.getCondition().name())
                .putString(prefix + "observation", snapshot.getObservationTime())
                .putLong(prefix + "fetchedAt", fetchedAt)
                .apply();
    }

    public Entry read(boolean local, String key, long now) {
        String prefix = local ? "local." : "brusque.";
        try {
            if (!key.equals(preferences.getString(prefix + "key", ""))) return null;
            if (!preferences.contains(prefix + "temperature") || !preferences.contains(prefix + "condition")) return null;
            long fetchedAt = preferences.getLong(prefix + "fetchedAt", 0);
            if (fetchedAt <= 0 || now < fetchedAt || now - fetchedAt >= MAX_AGE_MS) return null;
            WeatherSnapshot snapshot = new WeatherSnapshot(
                    Double.longBitsToDouble(preferences.getLong(prefix + "temperature", 0)),
                    WeatherCondition.valueOf(preferences.getString(prefix + "condition", "UNKNOWN")),
                    preferences.getString(prefix + "observation", ""));
            return new Entry(snapshot, fetchedAt);
        } catch (IllegalArgumentException | ClassCastException ignored) {
            return null;
        }
    }

    public static final class Entry {
        private final WeatherSnapshot snapshot;
        private final long fetchedAt;

        private Entry(WeatherSnapshot snapshot, long fetchedAt) {
            this.snapshot = snapshot;
            this.fetchedAt = fetchedAt;
        }

        public WeatherSnapshot getSnapshot() {
            return snapshot;
        }

        public long age(long now) {
            return Math.max(0, now - fetchedAt);
        }

        public boolean isFresh(long now) {
            return age(now) < FRESH_AGE_MS;
        }
    }
}
