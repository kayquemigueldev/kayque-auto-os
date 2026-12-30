package dev.kayquemiguel.autoos;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import dev.kayquemiguel.autoos.infrastructure.DashboardPreferences;

import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;

@RunWith(AndroidJUnit4.class)
public class PremiumDashboardTest {

    @Test
    public void displaysCarSpeedAndWeather() {
        DashboardPreferences preferences = new DashboardPreferences(
                InstrumentationRegistry.getInstrumentation().getTargetContext());
        boolean original = preferences.isCarVisible();
        preferences.setCarVisible(true);
        try (ActivityScenario<MainActivity> scenario =
                     ActivityScenario.launch(MainActivity.class)) {

            onView(withId(R.id.carHero))
                    .check(matches(isDisplayed()));

            onView(withId(R.id.speedText))
                    .check(matches(isDisplayed()))
                    .check((view, error) -> {
                        if (error != null) throw error;
                        String text = ((android.widget.TextView) view).getText().toString();
                        org.junit.Assert.assertTrue(text, text.matches("(—|[0-9]{1,3}) km/h"));
                    });

            onView(withId(R.id.temperatureText))
                    .check((view, error) -> {
                        if (error != null) throw error;
                        String text = ((android.widget.TextView) view).getText().toString();
                        org.junit.Assert.assertTrue(text, text.matches("(—|-?[0-9]+)°"));
                    });
        } finally {
            preferences.setCarVisible(original);
        }
    }

    @Test
    public void returnsToDashboardFromAnotherModule() {
        try (ActivityScenario<MainActivity> scenario =
                     ActivityScenario.launch(MainActivity.class)) {

            onView(withId(R.id.mediaButton)).perform(click());
            androidx.test.espresso.Espresso.pressBack();

            onView(withId(R.id.homeButton)).perform(click());

            onView(withId(R.id.moduleTitle))
                    .check(matches(withText("Dashboard")));

            onView(withId(R.id.homeButton))
                    .check(matches(isSelected()));
        }
    }

    @Test
    public void launcherSettingsRemainAccessible() {
        try (ActivityScenario<MainActivity> scenario =
                     ActivityScenario.launch(MainActivity.class)) {

            onView(withId(R.id.systemButton)).perform(click());
            onView(withId(R.id.homeSettingsButton))
                    .perform(scrollTo())
                    .check(matches(isDisplayed()))
                    .check(matches(isClickable()))
                    .check(matches(isEnabled()));

            onView(withId(R.id.settingsBackButton)).perform(click());
            onView(withId(R.id.homeButton)).check(matches(isSelected()));
        }
    }
}
