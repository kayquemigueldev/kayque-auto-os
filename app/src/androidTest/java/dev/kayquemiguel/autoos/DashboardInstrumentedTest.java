package dev.kayquemiguel.autoos;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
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
        verifyModule(R.id.navigationButton, "Navegação");
    }

    @Test
    public void mediaModuleOpens() {
        verifyModule(R.id.mediaButton, "Mídia");
    }

    @Test
    public void radioModuleOpens() {
        verifyModule(R.id.radioButton, "Rádio");
    }

    @Test
    public void systemModuleOpens() {
        verifyModule(R.id.systemButton, "Sistema");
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
