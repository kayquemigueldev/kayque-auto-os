package dev.kayquemiguel.autoos.ui;

import android.app.Activity;
import android.view.Window;
import android.view.WindowManager;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import dev.kayquemiguel.autoos.infrastructure.DashboardPreferences;
import dev.kayquemiguel.autoos.infrastructure.BrightnessPolicy;

/** Window-scoped appearance only; never modifies device brightness settings. */
public final class DashboardWindow {
    private DashboardWindow() {}

    public static void apply(Activity activity, DashboardPreferences preferences) {
        apply(activity, preferences, false);
    }

    public static void apply(Activity activity, DashboardPreferences preferences, boolean blackout) {
        applyBrightness(activity, preferences, blackout);
        Window window = activity.getWindow();
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(window, window.getDecorView());
        controller.setSystemBarsBehavior(
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        if (blackout || preferences.isFullscreen()) {
            controller.hide(WindowInsetsCompat.Type.systemBars());
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars());
        }
    }

    public static void applyBrightness(Activity activity, DashboardPreferences preferences) {
        applyBrightness(activity, preferences, false);
    }

    private static void applyBrightness(Activity activity, DashboardPreferences preferences,
                                        boolean blackout) {
        Window window = activity.getWindow();
        int brightness = preferences.getBrightness();
        boolean visualMode = preferences.isVisualBrightnessEnabled();
        WindowManager.LayoutParams attributes = window.getAttributes();
        float value = BrightnessPolicy.windowBrightness(brightness, visualMode, blackout);
        if (Float.compare(attributes.screenBrightness, value) != 0) {
            attributes.screenBrightness = value;
            window.setAttributes(attributes);
        }
        VisualBrightnessLayer.apply(activity.findViewById(android.R.id.content),
                BrightnessPolicy.overlayAlpha(brightness, visualMode, blackout));
    }
}
