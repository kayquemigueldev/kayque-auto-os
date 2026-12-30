package dev.kayquemiguel.autoos;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.WindowManager;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import dev.kayquemiguel.autoos.infrastructure.BrightnessPolicy;
import dev.kayquemiguel.autoos.infrastructure.DashboardPreferences;
import dev.kayquemiguel.autoos.ui.AppsActivity;
import dev.kayquemiguel.autoos.ui.DashboardWindow;
import dev.kayquemiguel.autoos.ui.SettingsActivity;

import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class BrightnessCompatibilityInstrumentedTest {
    private Context context() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    @Test public void policyKeepsModesExclusiveAndLimitsDarkness() {
        assertEquals(-1f, BrightnessPolicy.windowBrightness(20, true), 0.001f);
        assertEquals(0.2f, BrightnessPolicy.windowBrightness(20, false), 0.001f);
        assertEquals(-1f, BrightnessPolicy.windowBrightness(-1, false), 0.001f);
        assertEquals(153, BrightnessPolicy.overlayAlpha(20, true));
        assertEquals(153, BrightnessPolicy.overlayAlpha(0, true));
        assertTrue(BrightnessPolicy.overlayAlpha(60, true) < 153);
        assertTrue(BrightnessPolicy.overlayAlpha(60, true) > 0);
        assertEquals(0, BrightnessPolicy.overlayAlpha(100, true));
        assertEquals(0, BrightnessPolicy.overlayAlpha(20, false));
        assertEquals(0, BrightnessPolicy.overlayAlpha(-1, true));
    }

    @Test public void visualModeIsOptInAndPersists() {
        SharedPreferences storage = context().getSharedPreferences("visual_brightness_test", Context.MODE_PRIVATE);
        storage.edit().clear().commit();
        DashboardPreferences prefs = new DashboardPreferences(storage);
        assertFalse(prefs.isVisualBrightnessEnabled());
        prefs.setVisualBrightnessEnabled(true);
        assertTrue(new DashboardPreferences(storage).isVisualBrightnessEnabled());
        prefs.setVisualBrightnessEnabled(false);
        assertFalse(new DashboardPreferences(storage).isVisualBrightnessEnabled());
        storage.edit().clear().commit();
    }

    @Test public void settingsToggleRestoresNativeAndSystemBrightnessWithoutBlockingTouches() {
        DashboardPreferences prefs = new DashboardPreferences(context());
        int original = prefs.getBrightness();
        boolean originalVisual = prefs.isVisualBrightnessEnabled();
        try {
            prefs.setBrightness(60);
            prefs.setVisualBrightnessEnabled(false);
            try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
                onView(withId(R.id.visualBrightnessSwitch)).perform(scrollTo(), click());
                assertTrue(prefs.isVisualBrightnessEnabled());
                scenario.onActivity(activity -> {
                    assertEquals(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE,
                            activity.getWindow().getAttributes().screenBrightness, 0.001f);
                    assertLayer(activity.findViewById(android.R.id.content), BrightnessPolicy.overlayAlpha(60, true));
                });
                // Repeated application and recreation must not accumulate dim layers.
                scenario.recreate();
                scenario.onActivity(activity -> {
                    View host = activity.findViewById(android.R.id.content);
                    Object layer = host.getTag(R.id.visualBrightnessLayer);
                    DashboardWindow.applyBrightness(activity, prefs);
                    assertSame(layer, host.getTag(R.id.visualBrightnessLayer));
                    assertLayer(host, BrightnessPolicy.overlayAlpha(60, true));
                });
                onView(withId(R.id.visualBrightnessSwitch)).perform(scrollTo(), click());
                scenario.onActivity(activity -> {
                    assertEquals(0.6f, activity.getWindow().getAttributes().screenBrightness, 0.001f);
                    assertNull(activity.findViewById(android.R.id.content).getTag(R.id.visualBrightnessLayer));
                });
                onView(withId(R.id.visualBrightnessSwitch)).perform(scrollTo(), click());
                onView(withId(R.id.systemBrightnessSwitch)).perform(scrollTo(), click());
                onView(withId(R.id.visualBrightnessSwitch)).check(matches(not(isEnabled())));
                scenario.onActivity(activity -> {
                    assertEquals(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE,
                            activity.getWindow().getAttributes().screenBrightness, 0.001f);
                    assertNull(activity.findViewById(android.R.id.content).getTag(R.id.visualBrightnessLayer));
                });
            }
        } finally {
            prefs.setBrightness(original);
            prefs.setVisualBrightnessEnabled(originalVisual);
        }
    }

    @Test public void dashboardAndAppsRespectVisualBrightnessAndCanReturnToFullBrightness() {
        DashboardPreferences prefs = new DashboardPreferences(context());
        int original = prefs.getBrightness();
        boolean originalVisual = prefs.isVisualBrightnessEnabled();
        try {
            prefs.setBrightness(20);
            prefs.setVisualBrightnessEnabled(true);
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                scenario.onActivity(activity -> assertLayer(activity.findViewById(android.R.id.content), 153));
                onView(withId(R.id.homeButton)).perform(click());
                scenario.onActivity(activity -> {
                    prefs.setBrightness(100);
                    DashboardWindow.applyBrightness(activity, prefs);
                    assertNull(activity.findViewById(android.R.id.content).getTag(R.id.visualBrightnessLayer));
                });
            }
            prefs.setBrightness(20);
            try (ActivityScenario<AppsActivity> scenario = ActivityScenario.launch(AppsActivity.class)) {
                scenario.onActivity(activity -> assertLayer(activity.findViewById(android.R.id.content), 153));
            }
        } finally {
            prefs.setBrightness(original);
            prefs.setVisualBrightnessEnabled(originalVisual);
        }
    }

    private static void assertLayer(View host, int expectedAlpha) {
        Object tag = host.getTag(R.id.visualBrightnessLayer);
        assertTrue(tag instanceof Drawable);
        Drawable layer = (Drawable) tag;
        assertEquals(expectedAlpha, layer.getAlpha());
        assertEquals(host.getWidth(), layer.getBounds().width());
        assertEquals(host.getHeight(), layer.getBounds().height());
    }
}
