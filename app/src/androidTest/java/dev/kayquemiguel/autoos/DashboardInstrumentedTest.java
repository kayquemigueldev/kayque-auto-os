package dev.kayquemiguel.autoos;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import dev.kayquemiguel.autoos.infrastructure.NavigationPreferences;
import dev.kayquemiguel.autoos.infrastructure.RadioPreferences;

import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withText;

@RunWith(AndroidJUnit4.class)
public class DashboardInstrumentedTest {

    @Test
    public void dashboardStartsCorrectly() {
        try (ActivityScenario<MainActivity> scenario =
                     ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.moduleTitle))
                    .check(matches(withText("Dashboard")));
        }
    }

    @Test
    public void navigationModuleOpens() {
        NavigationPreferences preferences = new NavigationPreferences(
                InstrumentationRegistry.getInstrumentation().getTargetContext());
        String original = preferences.getPreferredPackage();
        preferences.clear();

        try (ActivityScenario<MainActivity> scenario =
                     ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.navigationButton)).perform(click());
            onView(withText("Escolher navegador")).check(matches(isDisplayed()));
            pressBack();
            onView(withId(R.id.moduleTitle)).check(matches(withText("Navegação")));
        } finally {
            if (original == null) preferences.clear();
            else preferences.save(original);
        }
    }

    @Test
    public void mediaModuleOpens() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.mediaButton)).perform(click());
            onView(withText("Mídia e Bluetooth")).check(matches(isDisplayed()));
            pressBack();
            onView(withId(R.id.moduleTitle)).check(matches(withText("Mídia")));
        }
    }

    @Test
    public void radioModuleOpens() {
        RadioPreferences preferences = new RadioPreferences(
                InstrumentationRegistry.getInstrumentation().getTargetContext());
        String original = preferences.getPreferredComponent();
        preferences.clear();

        try (ActivityScenario<MainActivity> scenario =
                     ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.systemButton)).perform(click());
            onView(withId(R.id.radioOpenButton)).perform(scrollTo(), click());
            onView(withText("Escolher rádio")).check(matches(isDisplayed()));
            pressBack();
            onView(withId(R.id.settingsBackButton)).perform(click());
            onView(withId(R.id.moduleTitle)).check(matches(withText("Dashboard")));
        } finally {
            if (original == null) preferences.clear();
            else preferences.saveComponent(original);
        }
    }

    @Test
    public void systemModuleOpens() {
        try (ActivityScenario<MainActivity> scenario =
                     ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.systemButton)).perform(click());
            onView(withId(R.id.settingsTitle)).check(matches(withText("Ajustes")));
            onView(withId(R.id.settingsBackButton)).perform(click());
            onView(withId(R.id.moduleTitle)).check(matches(withText("Dashboard")));
        }
    }

    private void verifyModule(int buttonId, String title) {
        try (ActivityScenario<MainActivity> scenario =
                     ActivityScenario.launch(MainActivity.class)) {

            onView(withId(buttonId)).perform(click());

            onView(withId(R.id.moduleTitle))
                    .check(matches(withText(title)));
        }
    }
}
