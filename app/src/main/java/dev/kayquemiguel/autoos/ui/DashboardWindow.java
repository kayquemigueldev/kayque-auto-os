package dev.kayquemiguel.autoos.ui;

import android.app.Activity;
import android.view.Window;
import android.view.WindowManager;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import dev.kayquemiguel.autoos.infrastructure.DashboardPreferences;

/** Window-scoped appearance only; never modifies device brightness settings. */
public final class DashboardWindow {
    private DashboardWindow() {}

    public static void apply(Activity activity, DashboardPreferences preferences) {
        Window window = activity.getWindow();
        WindowManager.LayoutParams attributes = window.getAttributes();
        int brightness = preferences.getBrightness();
        float value = brightness == DashboardPreferences.SYSTEM_BRIGHTNESS
                ? WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                : brightness / 100f;
        if (Float.compare(attributes.screenBrightness, value) != 0) {
            attributes.screenBrightness = value;
            window.setAttributes(attributes);
        }
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(window, window.getDecorView());
        controller.setSystemBarsBehavior(
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        if (preferences.isFullscreen()) {
            controller.hide(WindowInsetsCompat.Type.systemBars());
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars());
        }
    }
}
