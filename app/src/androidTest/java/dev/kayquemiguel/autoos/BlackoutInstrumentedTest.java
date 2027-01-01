package dev.kayquemiguel.autoos;

import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.widget.ImageButton;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import dev.kayquemiguel.autoos.infrastructure.BrightnessPolicy;
import dev.kayquemiguel.autoos.infrastructure.DashboardPreferences;

import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class BlackoutInstrumentedTest {
    @Test public void opensFromCockpitAndRestoresWindowWithoutReplacingActivity() {
        DashboardPreferences preferences = preferences();
        int oldBrightness = preferences.getBrightness();
        boolean oldVisual = preferences.isVisualBrightnessEnabled();
        boolean oldFullscreen = preferences.isFullscreen();
        boolean oldWeather = preferences.isCockpitWeatherVisible();
        boolean oldTrip = preferences.isCockpitTripVisible();
        boolean oldMedia = preferences.isCockpitMediaVisible();
        boolean oldGolf = preferences.isCockpitGolfVisible();
        preferences.setBrightness(70);
        preferences.setVisualBrightnessEnabled(false);
        preferences.setFullscreen(false);
        preferences.setCockpitModules(true, true, true, true);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            MainActivity[] original = new MainActivity[1];
            scenario.onActivity(a -> original[0] = a);
            onView(withId(R.id.cockpitButton)).perform(click());
            onView(withId(R.id.cockpitBlackoutButton)).perform(click());

            onView(withId(R.id.blackoutSpeed)).check(matches(isDisplayed()));
            onView(withId(R.id.blackoutClock)).check(matches(isDisplayed()));
            onView(withId(R.id.blackoutGpsStatus)).check(matches(isDisplayed()));
            onView(withId(R.id.blackoutPlay)).check(matches(isDisplayed()));
            onView(withId(R.id.dashboardRoot)).check(matches(not(isDisplayed())));
            onView(withId(R.id.cockpitRoot)).check(matches(not(isDisplayed())));
            scenario.onActivity(a -> {
                assertSame(original[0], a);
                assertEquals(0.20f, a.getWindow().getAttributes().screenBrightness, 0.001f);
                assertNull(a.findViewById(android.R.id.content).getTag(R.id.visualBrightnessLayer));
                assertMediaButton(a, R.id.mediaPreviousButton, R.id.blackoutPrevious);
                assertMediaButton(a, R.id.mediaPlayButton, R.id.blackoutPlay);
                assertMediaButton(a, R.id.mediaNextButton, R.id.blackoutNext);
            });
            assertEquals(70, preferences.getBrightness());
            assertFalse(preferences.isVisualBrightnessEnabled());
            assertFalse(preferences.isFullscreen());

            onView(withId(R.id.blackoutExitButton)).perform(click());
            onView(withId(R.id.cockpitGauge)).check(matches(isDisplayed()));
            onView(withId(R.id.cockpitGolf)).check(matches(isDisplayed()));
            onView(withId(R.id.blackoutRoot)).check(matches(not(isDisplayed())));
            scenario.onActivity(a -> {
                assertSame(original[0], a);
                assertEquals(0.70f, a.getWindow().getAttributes().screenBrightness, 0.001f);
            });
            assertTrue(preferences.isCockpitWeatherVisible());
            assertTrue(preferences.isCockpitTripVisible());
            assertTrue(preferences.isCockpitMediaVisible());
            assertTrue(preferences.isCockpitGolfVisible());
            onView(withId(R.id.cockpitBlackoutButton)).perform(click());
            pressBack();
            onView(withId(R.id.cockpitGauge)).check(matches(isDisplayed()));
            onView(withId(R.id.cockpitExitButton)).perform(click());
            onView(withId(R.id.dashboardRoot)).check(matches(isDisplayed()));
        } finally {
            preferences.setBrightness(oldBrightness);
            preferences.setVisualBrightnessEnabled(oldVisual);
            preferences.setFullscreen(oldFullscreen);
            preferences.setCockpitModules(oldWeather, oldTrip, oldMedia, oldGolf);
        }
    }

    @Test public void visualBrightnessRestoresAfterLeavingAndRecreation() {
        DashboardPreferences preferences = preferences();
        int oldBrightness = preferences.getBrightness();
        boolean oldVisual = preferences.isVisualBrightnessEnabled();
        preferences.setBrightness(70);
        preferences.setVisualBrightnessEnabled(true);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.cockpitButton)).perform(click());
            onView(withId(R.id.cockpitBlackoutButton)).perform(click());
            scenario.onActivity(a -> {
                assertEquals(BrightnessPolicy.FOLLOW_SYSTEM,
                        a.getWindow().getAttributes().screenBrightness, 0.001f);
                assertOverlay(a, BrightnessPolicy.BLACKOUT_OVERLAY_ALPHA);
            });
            assertEquals(70, preferences.getBrightness());
            assertTrue(preferences.isVisualBrightnessEnabled());

            onView(withId(R.id.blackoutExitButton)).perform(click());
            scenario.onActivity(a -> assertOverlay(a, BrightnessPolicy.overlayAlpha(70, true)));
            onView(withId(R.id.cockpitBlackoutButton)).perform(click());
            scenario.recreate();
            onView(withId(R.id.dashboardRoot)).check(matches(isDisplayed()));
            onView(withId(R.id.blackoutRoot)).check(matches(not(isDisplayed())));
            scenario.onActivity(a -> assertOverlay(a, BrightnessPolicy.overlayAlpha(70, true)));
        } finally {
            preferences.setBrightness(oldBrightness);
            preferences.setVisualBrightnessEnabled(oldVisual);
        }
    }

    private static DashboardPreferences preferences() {
        return new DashboardPreferences(
                ApplicationProvider.<android.content.Context>getApplicationContext());
    }

    private static void assertOverlay(MainActivity a, int alpha) {
        Object layer = a.findViewById(android.R.id.content).getTag(R.id.visualBrightnessLayer);
        assertTrue(layer instanceof ColorDrawable);
        assertEquals(alpha, Color.alpha(((ColorDrawable) layer).getColor()));
    }

    private static void assertMediaButton(MainActivity a, int dashboardId, int blackoutId) {
        ImageButton dashboard = a.findViewById(dashboardId);
        View mirror = a.findViewById(blackoutId);
        assertEquals(dashboard.isEnabled(), mirror.isEnabled());
        assertEquals(dashboard.getContentDescription(), mirror.getContentDescription());
        int minimum = Math.round(48 * a.getResources().getDisplayMetrics().density);
        assertTrue(mirror.getWidth() >= minimum);
        assertTrue(mirror.getHeight() >= minimum);
    }
}
