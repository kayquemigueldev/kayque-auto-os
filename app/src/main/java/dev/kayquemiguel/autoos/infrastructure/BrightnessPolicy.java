package dev.kayquemiguel.autoos.infrastructure;

/** Selects exactly one brightness mechanism and limits visual dimming for readability. */
public final class BrightnessPolicy {
    public static final int MAX_OVERLAY_ALPHA = 153; // At most 60% black.
    public static final float FOLLOW_SYSTEM = -1f;
    public static final float BLACKOUT_WINDOW_BRIGHTNESS = 0.20f;
    public static final int BLACKOUT_OVERLAY_ALPHA = 75;

    private BrightnessPolicy() {}

    public static float windowBrightness(int brightness, boolean visualMode) {
        int value = DashboardPreferences.clampBrightness(brightness);
        if (value == DashboardPreferences.SYSTEM_BRIGHTNESS || visualMode) {
            return FOLLOW_SYSTEM;
        }
        return value / 100f;
    }

    public static float windowBrightness(int brightness, boolean visualMode, boolean blackout) {
        float normal = windowBrightness(brightness, visualMode);
        if (!blackout || normal == FOLLOW_SYSTEM) return normal;
        // Never brighten a manually configured window; respect the existing hardware path.
        return Math.min(normal, BLACKOUT_WINDOW_BRIGHTNESS);
    }

    public static int overlayAlpha(int brightness, boolean visualMode, boolean blackout) {
        int normal = overlayAlpha(brightness, visualMode);
        // When following Android or using the compatibility overlay, dim visually instead.
        // Use the greater alpha, not a second layer, so existing dimming never becomes brighter.
        if (!blackout || windowBrightness(brightness, visualMode) != FOLLOW_SYSTEM) return normal;
        return Math.max(normal, BLACKOUT_OVERLAY_ALPHA);
    }

    public static int overlayAlpha(int brightness, boolean visualMode) {
        int value = DashboardPreferences.clampBrightness(brightness);
        if (!visualMode || value == DashboardPreferences.SYSTEM_BRIGHTNESS) return 0;
        return Math.round(MAX_OVERLAY_ALPHA * (100 - value)
                / (float) (100 - DashboardPreferences.MIN_BRIGHTNESS));
    }
}
