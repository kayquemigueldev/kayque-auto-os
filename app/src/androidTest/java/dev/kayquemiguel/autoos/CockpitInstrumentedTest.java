package dev.kayquemiguel.autoos;

import android.graphics.Typeface;
import android.view.View;
import androidx.core.content.res.ResourcesCompat;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import dev.kayquemiguel.autoos.infrastructure.DashboardPreferences;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import dev.kayquemiguel.autoos.ui.CockpitGaugeView;
import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class CockpitInstrumentedTest {
    @Test public void opensAndReturnsWithoutReplacingActivity() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            final MainActivity[] original = new MainActivity[1];
            scenario.onActivity(activity -> original[0] = activity);
            onView(withId(R.id.cockpitButton)).perform(click());
            onView(withId(R.id.cockpitGauge)).check(matches(isDisplayed()));
            onView(withId(R.id.cockpitClock)).check(matches(isDisplayed()));
            onView(withId(R.id.cockpitGpsStatus)).check(matches(isDisplayed()));
            onView(withId(R.id.dashboardRoot)).check(matches(not(isDisplayed())));
            scenario.onActivity(activity -> assertEquals(original[0], activity));
            onView(withId(R.id.cockpitExitButton)).perform(click());
            onView(withId(R.id.dashboardRoot)).check(matches(isDisplayed()));
            onView(withId(R.id.cockpitRoot)).check(matches(not(isDisplayed())));
            onView(withId(R.id.cockpitButton)).perform(click());
            pressBack();
            onView(withId(R.id.dashboardRoot)).check(matches(isDisplayed()));
            scenario.onActivity(activity -> assertEquals(original[0], activity));
        }
    }

    @Test public void sideModulesReuseDashboardReadingsAndControls() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.cockpitButton)).perform(click());
            scenario.onActivity(activity -> {
                assertSameText(activity, R.id.temperatureText, R.id.cockpitTemperature);
                assertSameText(activity, R.id.mediaSource, R.id.cockpitMediaSource);
                assertSameText(activity, R.id.mediaTitle, R.id.cockpitMediaTitle);
                assertSameText(activity, R.id.mediaArtist, R.id.cockpitMediaArtist);
                assertSameButtonState(activity, R.id.mediaPreviousButton, R.id.cockpitPrevious);
                assertSameButtonState(activity, R.id.mediaPlayButton, R.id.cockpitPlay);
                assertSameButtonState(activity, R.id.mediaNextButton, R.id.cockpitNext);
                Typeface font = ResourcesCompat.getFont(activity, R.font.chakra_petch_medium);
                org.junit.Assert.assertNotNull(font);
                int[] labels = {R.id.cockpitClock, R.id.cockpitTemperature,
                        R.id.cockpitDistance, R.id.cockpitMediaTitle, R.id.cockpitGpsStatus};
                for (int id : labels) {
                    TextView label = activity.findViewById(id);
                    assertEquals(font, label.getTypeface());
                }
                TextView dashboardTemperature = activity.findViewById(R.id.temperatureText);
                assertFalse(font.equals(dashboardTemperature.getTypeface()));
            });
        }
    }

    @Test public void personalizesModulesAndPersistsSelectionWithoutChangingActivity() {
        DashboardPreferences preferences = new DashboardPreferences(
                ApplicationProvider.<android.content.Context>getApplicationContext());
        boolean previousWeather = preferences.isCockpitWeatherVisible();
        boolean previousTrip = preferences.isCockpitTripVisible();
        boolean previousMedia = preferences.isCockpitMediaVisible();
        boolean previousGolf = preferences.isCockpitGolfVisible();
        preferences.setCockpitModules(true, true, true, true);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            MainActivity[] original = new MainActivity[1];
            scenario.onActivity(a -> original[0] = a);
            onView(withId(R.id.cockpitButton)).perform(click());
            onView(withId(R.id.cockpitSettingsButton)).perform(click());
            onView(withText("Clima")).perform(click());
            onView(withText("Música")).perform(click());
            onView(withId(android.R.id.button1)).perform(click());
            assertFalse(preferences.isCockpitWeatherVisible());
            assertTrue(preferences.isCockpitTripVisible());
            assertFalse(preferences.isCockpitMediaVisible());
            scenario.onActivity(a -> {
                assertEquals(original[0], a);
                assertEquals(View.GONE, a.findViewById(R.id.cockpitWeatherModule).getVisibility());
                assertEquals(View.VISIBLE, a.findViewById(R.id.cockpitTripModule).getVisibility());
                assertEquals(View.GONE, a.findViewById(R.id.cockpitModuleSeparator).getVisibility());
                assertEquals(View.VISIBLE, a.findViewById(R.id.cockpitRight).getVisibility());
                assertEquals(View.VISIBLE, a.findViewById(R.id.cockpitGolf).getVisibility());
                assertEquals(View.GONE, a.findViewById(R.id.cockpitMediaModule).getVisibility());
            });

            onView(withId(R.id.cockpitSettingsButton)).perform(click());
            onView(withText("Viagem")).perform(click());
            onView(withId(android.R.id.button2)).perform(click());
            assertTrue(preferences.isCockpitTripVisible());

            onView(withId(R.id.cockpitSettingsButton)).perform(click());
            onView(withId(android.R.id.button3)).perform(click());
            assertFalse(preferences.isCockpitWeatherVisible());
            assertFalse(preferences.isCockpitTripVisible());
            assertFalse(preferences.isCockpitMediaVisible());
            assertFalse(preferences.isCockpitGolfVisible());
            scenario.onActivity(a -> {
                assertEquals(View.GONE, a.findViewById(R.id.cockpitLeft).getVisibility());
                assertEquals(View.GONE, a.findViewById(R.id.cockpitRight).getVisibility());
            });
            onView(withId(R.id.cockpitGauge)).check(matches(isDisplayed()));

            scenario.recreate();
            onView(withId(R.id.cockpitButton)).perform(click());
            scenario.onActivity(a -> {
                assertEquals(View.GONE, a.findViewById(R.id.cockpitLeft).getVisibility());
                assertEquals(View.GONE, a.findViewById(R.id.cockpitRight).getVisibility());
            });

            onView(withId(R.id.cockpitSettingsButton)).perform(click());
            onView(withText("Clima")).perform(click());
            onView(withText("Viagem")).perform(click());
            onView(withText("Música")).perform(click());
            onView(withId(android.R.id.button1)).perform(click());
            assertTrue(preferences.isCockpitWeatherVisible());
            assertTrue(preferences.isCockpitTripVisible());
            assertTrue(preferences.isCockpitMediaVisible());
            assertFalse(preferences.isCockpitGolfVisible());
        } finally {
            preferences.setCockpitModules(previousWeather, previousTrip, previousMedia, previousGolf);
        }
    }

    @Test public void golfAndMediaCanBeConfiguredIndependently() {
        DashboardPreferences preferences = new DashboardPreferences(
                ApplicationProvider.<android.content.Context>getApplicationContext());
        boolean weather = preferences.isCockpitWeatherVisible();
        boolean trip = preferences.isCockpitTripVisible();
        boolean media = preferences.isCockpitMediaVisible();
        boolean golf = preferences.isCockpitGolfVisible();
        preferences.setCockpitModules(true, true, true, true);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.cockpitButton)).perform(click());
            onView(withId(R.id.cockpitGolf)).check(matches(isDisplayed()));
            onView(withId(R.id.cockpitMediaModule)).check(matches(isDisplayed()));
            onView(withId(R.id.cockpitSettingsButton)).perform(click());
            onView(withText("Golf Sportline")).perform(click());
            onView(withId(android.R.id.button1)).perform(click());
            assertFalse(preferences.isCockpitGolfVisible());
            assertTrue(preferences.isCockpitMediaVisible());
            onView(withId(R.id.cockpitGolf)).check(matches(not(isDisplayed())));
            onView(withId(R.id.cockpitMediaModule)).check(matches(isDisplayed()));
            onView(withId(R.id.cockpitSettingsButton)).perform(click());
            onView(withText("Golf Sportline")).perform(click());
            onView(withText("Música")).perform(click());
            onView(withId(android.R.id.button1)).perform(click());
            scenario.recreate();
            onView(withId(R.id.cockpitButton)).perform(click());
            assertTrue(preferences.isCockpitGolfVisible());
            assertFalse(preferences.isCockpitMediaVisible());
            onView(withId(R.id.cockpitGolf)).check(matches(isDisplayed()));
            onView(withId(R.id.cockpitMediaModule)).check(matches(not(isDisplayed())));
            onView(withId(R.id.cockpitGauge)).check(matches(isDisplayed()));
        } finally {
            preferences.setCockpitModules(weather, trip, media, golf);
        }
    }

    private static void assertSameText(MainActivity a, int dashboard, int cockpit) {
        TextView original = a.findViewById(dashboard);
        TextView mirror = a.findViewById(cockpit);
        assertEquals(original.getText().toString(), mirror.getText().toString());
    }

    private static void assertSameButtonState(MainActivity a, int dashboard, int cockpit) {
        View original = a.findViewById(dashboard);
        View mirror = a.findViewById(cockpit);
        assertEquals(original.isEnabled(), mirror.isEnabled());
        if (a.findViewById(R.id.cockpitRight).getVisibility() == View.VISIBLE) {
            float minimum = 48 * a.getResources().getDisplayMetrics().density;
            org.junit.Assert.assertTrue(mirror.getLayoutParams().width >= Math.round(minimum));
            org.junit.Assert.assertTrue(mirror.getLayoutParams().height >= Math.round(minimum));
        }
    }

    @Test public void unavailableIsNotZeroAndStaleIsLabelled() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                CockpitGaugeView gauge = new CockpitGaugeView(activity, null);
                gauge.setReading(0, true);
                assertEquals("0 km/h", gauge.getContentDescription());
                gauge.setReading(64, false);
                assertEquals("64 km/h, última leitura", gauge.getContentDescription());
                gauge.setReading(null, false);
                assertEquals("Velocidade indisponível", gauge.getContentDescription());
            });
        }
    }
}
