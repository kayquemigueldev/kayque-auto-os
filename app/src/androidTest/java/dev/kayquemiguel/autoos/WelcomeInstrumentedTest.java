package dev.kayquemiguel.autoos;

import android.os.SystemClock;
import android.view.View;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import dev.kayquemiguel.autoos.infrastructure.DashboardPreferences;
import dev.kayquemiguel.autoos.ui.BootIntroPanel;
import dev.kayquemiguel.autoos.ui.WelcomePolicy;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class WelcomeInstrumentedTest {
    @Test public void previewDoesNotBlockDashboardAndCanBeDismissedWhileDisabled() {
        DashboardPreferences preferences = preferences();
        boolean originalWelcome = preferences.isWelcomeEnabled();
        boolean originalCar = preferences.isCarVisible();
        preferences.setWelcomeEnabled(true);
        preferences.setCarVisible(true);
        try (ActivityScenario<MainActivity> scenario = DashboardTestLaunch.open()) {
            scenario.onActivity(activity -> assertEquals(View.GONE,
                    activity.findViewById(R.id.welcomeRoot).getVisibility()));
            onView(withId(R.id.systemButton)).perform(click());
            onView(withId(R.id.welcomeEnabledSwitch)).perform(scrollTo(), click());
            assertFalse(preferences.isWelcomeEnabled());
            onView(withId(R.id.welcomePreviewButton)).perform(scrollTo(), click());
            onView(withId(R.id.welcomeRoot)).check(matches(isDisplayed()));
            scenario.onActivity(activity -> {
                View reception = activity.findViewById(R.id.welcomeRoot);
                TextView greeting = activity.findViewById(R.id.welcomeGreeting);
                assertTrue(greeting.getText().toString().endsWith("Kayque."));
                assertTrue(activity.findViewById(R.id.speedText).isShown());
                assertTrue(activity.findViewById(R.id.cockpitButton).isShown());
                assertTrue(activity.findViewById(R.id.homeButton).isShown());
                assertEquals(View.GONE, activity.findViewById(R.id.carHero).getVisibility());
                assertTrue(reception.performClick());
                assertEquals(View.GONE, reception.getVisibility());
                assertEquals(View.VISIBLE, activity.findViewById(R.id.carHero).getVisibility());
            });
            scenario.recreate();
            scenario.onActivity(activity -> assertEquals(View.GONE,
                    activity.findViewById(R.id.welcomeRoot).getVisibility()));
            assertFalse(preferences.isWelcomeEnabled());
        } finally {
            preferences.setWelcomeEnabled(originalWelcome);
            preferences.setCarVisible(originalCar);
        }
    }

    @Test public void previewExpiresAndDoesNotOverrideHiddenGolf() {
        DashboardPreferences preferences = preferences();
        boolean originalCar = preferences.isCarVisible();
        preferences.setCarVisible(false);
        try (ActivityScenario<MainActivity> scenario = DashboardTestLaunch.open()) {
            onView(withId(R.id.systemButton)).perform(click());
            onView(withId(R.id.welcomePreviewButton)).perform(scrollTo(), click());
            onView(withId(R.id.welcomeRoot)).check(matches(isDisplayed()));
            SystemClock.sleep(WelcomePolicy.DURATION_MS + 500L);
            scenario.onActivity(activity -> {
                assertEquals(View.GONE, activity.findViewById(R.id.welcomeRoot).getVisibility());
                assertEquals(View.GONE, activity.findViewById(R.id.carHero).getVisibility());
            });
        } finally {
            preferences.setCarVisible(originalCar);
        }
    }

    @Test public void bootCompletionRunsOnceAndNeverAfterManualSkip() throws Exception {
        try (ActivityScenario<MainActivity> scenario = DashboardTestLaunch.open()) {
            AtomicInteger completed = new AtomicInteger();
            CountDownLatch finished = new CountDownLatch(1);
            scenario.onActivity(activity -> {
                BootIntroPanel intro = new BootIntroPanel(activity);
                assertTrue(intro.show(true, completed::incrementAndGet));
                assertTrue(activity.findViewById(R.id.bootIntroRoot).performClick());
                assertEquals(0, completed.get());
                assertTrue(intro.show(true, () -> {
                    completed.incrementAndGet();
                    finished.countDown();
                }));
            });
            assertTrue(finished.await(6, TimeUnit.SECONDS));
            scenario.onActivity(activity -> {
                assertNull(activity.findViewById(R.id.bootIntroRoot));
                assertEquals(1, completed.get());
            });
        }
    }

    private static DashboardPreferences preferences() {
        return new DashboardPreferences(
                ApplicationProvider.<android.content.Context>getApplicationContext());
    }
}
