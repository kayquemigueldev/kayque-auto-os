package dev.kayquemiguel.autoos;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.view.WindowManager;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import dev.kayquemiguel.autoos.infrastructure.DashboardPreferences;
import dev.kayquemiguel.autoos.ui.SettingsActivity;
import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class SettingsCenterInstrumentedTest {
    private Context context() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    private SharedPreferences testStorage() {
        SharedPreferences storage = context().getSharedPreferences(
                "dashboard_settings_test", Context.MODE_PRIVATE);
        storage.edit().clear().commit();
        return storage;
    }

    @Test public void appearanceDefaultsPreserveDashboard() {
        DashboardPreferences prefs = new DashboardPreferences(testStorage());
        assertEquals(-1, prefs.getBrightness());
        assertTrue(prefs.isFullscreen());
        assertTrue(prefs.isCarVisible());
    }

    @Test public void brightnessBoundsAvoidBlackScreen() {
        assertEquals(-1, DashboardPreferences.clampBrightness(-1));
        assertEquals(20, DashboardPreferences.clampBrightness(0));
        assertEquals(20, DashboardPreferences.clampBrightness(-30));
        assertEquals(55, DashboardPreferences.clampBrightness(55));
        assertEquals(100, DashboardPreferences.clampBrightness(200));
    }

    @Test public void appearancePersistsAcrossInstances() {
        SharedPreferences storage = testStorage();
        DashboardPreferences prefs = new DashboardPreferences(storage);
        prefs.setBrightness(45);
        prefs.setFullscreen(false);
        prefs.setCarVisible(false);
        DashboardPreferences reopened = new DashboardPreferences(storage);
        assertEquals(45, reopened.getBrightness());
        assertFalse(reopened.isFullscreen());
        assertFalse(reopened.isCarVisible());
        reopened.setBrightness(-1);
        assertEquals(-1, prefs.getBrightness());
    }

    @Test public void brightnessUsesWindowOverrideAndCanFollowSystem() {
        DashboardPreferences prefs = new DashboardPreferences(context());
        int original = prefs.getBrightness();
        boolean originalVisual = prefs.isVisualBrightnessEnabled();
        try {
            prefs.setVisualBrightnessEnabled(false);
            prefs.setBrightness(-1);
            try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
                onView(withId(R.id.brightnessSlider)).check(matches(not(isEnabled())));
                onView(withId(R.id.systemBrightnessSwitch)).perform(scrollTo(), click());
                onView(withId(R.id.brightnessSlider)).check(matches(isEnabled()));
                scenario.onActivity(activity -> assertEquals(0.70f,
                        activity.getWindow().getAttributes().screenBrightness, 0.001f));
                onView(withId(R.id.systemBrightnessSwitch)).perform(scrollTo(), click());
                scenario.onActivity(activity -> assertEquals(
                        WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE,
                        activity.getWindow().getAttributes().screenBrightness, 0.001f));
            }
        } finally {
            prefs.setBrightness(original);
            prefs.setVisualBrightnessEnabled(originalVisual);
        }
    }

    @Test public void carVisibilityUpdatesAfterReturningToDashboard() {
        DashboardPreferences prefs = new DashboardPreferences(context());
        boolean original = prefs.isCarVisible();
        try {
            prefs.setCarVisible(true);
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                onView(withId(R.id.carHero)).check(matches(isDisplayed()));
                onView(withId(R.id.systemButton)).perform(click());
                onView(withId(R.id.carVisibleSwitch)).perform(scrollTo(), click());
                onView(withId(R.id.settingsBackButton)).perform(click());
                onView(withId(R.id.carHero)).check(matches(withEffectiveVisibility(Visibility.GONE)));
                onView(withId(R.id.systemButton)).perform(click());
                onView(withId(R.id.carVisibleSwitch)).perform(scrollTo(), click());
                onView(withId(R.id.settingsBackButton)).perform(click());
                onView(withId(R.id.carHero)).check(matches(isDisplayed()));
            }
        } finally {
            prefs.setCarVisible(original);
        }
    }

    @Test public void fullscreenChoicePersistsAfterRecreation() {
        DashboardPreferences prefs = new DashboardPreferences(context());
        boolean original = prefs.isFullscreen();
        try {
            prefs.setFullscreen(true);
            try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
                onView(withId(R.id.fullscreenSwitch)).perform(scrollTo(), click());
                assertFalse(prefs.isFullscreen());
                scenario.recreate();
                onView(withId(R.id.fullscreenSwitch)).check(matches(not(isChecked())));
            }
        } finally {
            prefs.setFullscreen(original);
        }
    }

    @Test public void showsNativeSettingsShortcutsAndDeviceInfo() {
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            onView(withId(R.id.wifiSettingsButton)).perform(scrollTo()).check(matches(isDisplayed()));
            onView(withId(R.id.bluetoothSettingsButton)).perform(scrollTo()).check(matches(isDisplayed()));
            onView(withId(R.id.locationSettingsButton)).perform(scrollTo()).check(matches(isDisplayed()));
            onView(withId(R.id.mediaSettingsButton)).perform(scrollTo()).check(matches(isDisplayed()));
            onView(withId(R.id.deviceInfo)).perform(scrollTo())
                    .check(matches(withText(containsString("API " + Build.VERSION.SDK_INT))));
        }
    }
}
