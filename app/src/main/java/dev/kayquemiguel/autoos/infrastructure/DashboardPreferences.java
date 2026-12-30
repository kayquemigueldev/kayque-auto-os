package dev.kayquemiguel.autoos.infrastructure;

import android.content.Context;
import android.content.SharedPreferences;

public final class DashboardPreferences {
    public static final int SYSTEM_BRIGHTNESS = -1;
    public static final int MIN_BRIGHTNESS = 20;
    public static final int DEFAULT_MANUAL_BRIGHTNESS = 70;
    private final SharedPreferences preferences;

    public DashboardPreferences(Context context) {
        this(context.getSharedPreferences("dashboard_preferences", Context.MODE_PRIVATE));
    }

    public DashboardPreferences(SharedPreferences preferences) {
        this.preferences = preferences;
    }

    public static int clampBrightness(int value) {
        if (value == SYSTEM_BRIGHTNESS) return SYSTEM_BRIGHTNESS;
        return Math.max(MIN_BRIGHTNESS, Math.min(100, value));
    }

    public int getBrightness() {
        return clampBrightness(preferences.getInt("brightness", SYSTEM_BRIGHTNESS));
    }

    public void setBrightness(int brightness) {
        preferences.edit().putInt("brightness", clampBrightness(brightness)).apply();
    }

    public boolean isVisualBrightnessEnabled() {
        return preferences.getBoolean("visual_brightness", false);
    }

    public void setVisualBrightnessEnabled(boolean enabled) {
        preferences.edit().putBoolean("visual_brightness", enabled).apply();
    }

    public boolean isFullscreen() {
        return preferences.getBoolean("fullscreen", true);
    }

    public void setFullscreen(boolean enabled) {
        preferences.edit().putBoolean("fullscreen", enabled).apply();
    }

    public boolean isCarVisible() {
        return preferences.getBoolean("car_visible", true);
    }

    public void setCarVisible(boolean visible) {
        preferences.edit().putBoolean("car_visible", visible).apply();
    }
}
