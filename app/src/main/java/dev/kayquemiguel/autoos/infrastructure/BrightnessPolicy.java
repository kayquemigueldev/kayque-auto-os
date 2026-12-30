package dev.kayquemiguel.autoos.infrastructure;

/** Selects exactly one brightness mechanism and limits visual dimming for readability. */
public final class BrightnessPolicy {
    public static final int MAX_OVERLAY_ALPHA = 153; // At most 60% black.
    public static final float FOLLOW_SYSTEM = -1f;

    private BrightnessPolicy() {}

    public static float windowBrightness(int brightness, boolean visualMode) {
        int value = DashboardPreferences.clampBrightness(brightness);
        if (value == DashboardPreferences.SYSTEM_BRIGHTNESS || visualMode) {
            return FOLLOW_SYSTEM;
        }
        return value / 100f;
    }

    public static int overlayAlpha(int brightness, boolean visualMode) {
        int value = DashboardPreferences.clampBrightness(brightness);
        if (!visualMode || value == DashboardPreferences.SYSTEM_BRIGHTNESS) return 0;
        return Math.round(MAX_OVERLAY_ALPHA * (100 - value)
                / (float) (100 - DashboardPreferences.MIN_BRIGHTNESS));
    }
}
