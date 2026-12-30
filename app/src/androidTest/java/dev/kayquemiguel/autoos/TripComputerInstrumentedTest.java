package dev.kayquemiguel.autoos;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import dev.kayquemiguel.autoos.infrastructure.PhoneGpsBridge;
import org.junit.Test;
import org.junit.runner.RunWith;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;

@RunWith(AndroidJUnit4.class)
public class TripComputerInstrumentedTest {
    @Test public void opensResetsAndReturnsToDashboard() {
        PhoneGpsBridge bridge = PhoneGpsBridge.get();
        bridge.disable();
        bridge.enable(); // No real or mock native readings can race the reset assertions.
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.tripComputerButton)).perform(click());
            onView(withText("Computador de bordo")).check(matches(isDisplayed()));
            onView(withId(R.id.tripStatus)).check(matches(isDisplayed()));
            onView(withText("Zerar viagem")).perform(click());
            onView(withId(R.id.tripDistance)).check(matches(withText("0,00 km")));
            onView(withId(R.id.tripAverage)).check(matches(withText("— km/h")));
            onView(withText("Voltar")).perform(click());
            onView(withId(R.id.tripComputerButton)).check(matches(isDisplayed()));
        } finally {
            bridge.disable();
        }
    }
}
