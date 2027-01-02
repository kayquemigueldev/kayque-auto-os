package dev.kayquemiguel.autoos;

import android.view.View;
import android.widget.Switch;

import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import dev.kayquemiguel.autoos.infrastructure.DashboardPreferences;
import dev.kayquemiguel.autoos.ui.SettingsActivity;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class BootIntroInstrumentedTest {
    @Test public void preferencePersistsAndPreviewRemainsSkippableWhenDisabled() {
        DashboardPreferences preferences = preferences();
        boolean original = preferences.isBootIntroEnabled();
        preferences.setBootIntroEnabled(true);
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            scenario.onActivity(activity -> {
                Switch enabled = activity.findViewById(R.id.bootIntroEnabledSwitch);
                assertTrue(enabled.isChecked());
                enabled.setChecked(false);
            });
            assertFalse(preferences.isBootIntroEnabled());
            scenario.recreate();
            scenario.onActivity(activity -> {
                Switch enabled = activity.findViewById(R.id.bootIntroEnabledSwitch);
                assertFalse(enabled.isChecked());
                View settings = activity.findViewById(R.id.settingsRoot);
                int accessibility = settings.getImportantForAccessibility();
                activity.findViewById(R.id.bootIntroPreviewButton).performClick();
                View intro = activity.findViewById(R.id.bootIntroRoot);
                assertNotNull(intro);
                assertEquals(View.VISIBLE, intro.getVisibility());
                assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,
                        settings.getImportantForAccessibility());
                assertTrue(intro.performClick());
                assertNull(activity.findViewById(R.id.bootIntroRoot));
                assertEquals(accessibility, settings.getImportantForAccessibility());
                enabled.setChecked(true);
            });
            assertTrue(preferences.isBootIntroEnabled());
        } finally {
            preferences.setBootIntroEnabled(original);
        }
    }

    @Test public void previewFinishesAutomaticallyAndCannotSurvivePause() throws Exception {
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            CountDownLatch detached = new CountDownLatch(1);
            scenario.onActivity(activity -> {
                activity.findViewById(R.id.bootIntroPreviewButton).performClick();
                View intro = activity.findViewById(R.id.bootIntroRoot);
                assertNotNull(intro);
                // Repeated requests must not stack another overlay.
                activity.findViewById(R.id.bootIntroPreviewButton).performClick();
                assertSame(intro, activity.findViewById(R.id.bootIntroRoot));
                intro.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                    @Override public void onViewAttachedToWindow(View v) {}
                    @Override public void onViewDetachedFromWindow(View v) { detached.countDown(); }
                });
            });
            assertTrue("Intro exceeded its deadline", detached.await(6, TimeUnit.SECONDS));
            scenario.onActivity(activity -> {
                assertNull(activity.findViewById(R.id.bootIntroRoot));
                activity.findViewById(R.id.bootIntroPreviewButton).performClick();
                assertNotNull(activity.findViewById(R.id.bootIntroRoot));
            });
            scenario.moveToState(Lifecycle.State.STARTED);
            scenario.moveToState(Lifecycle.State.RESUMED);
            scenario.onActivity(activity -> assertNull(activity.findViewById(R.id.bootIntroRoot)));
        }
    }

    @Test public void directDashboardAndRecreationDoNotReplayBootIntro() {
        DashboardPreferences preferences = preferences();
        boolean original = preferences.isBootIntroEnabled();
        preferences.setBootIntroEnabled(true);
        try (ActivityScenario<MainActivity> scenario = DashboardTestLaunch.open()) {
            scenario.onActivity(a -> assertNull(a.findViewById(R.id.bootIntroRoot)));
            onView(withId(R.id.cockpitButton)).perform(click());
            onView(withId(R.id.cockpitGauge)).check(matches(isDisplayed()));
            onView(withId(R.id.cockpitExitButton)).perform(click());
            scenario.recreate();
            scenario.onActivity(a -> assertNull(a.findViewById(R.id.bootIntroRoot)));
            onView(withId(R.id.dashboardRoot)).check(matches(isDisplayed()));
        } finally {
            preferences.setBootIntroEnabled(original);
        }
    }

    private static DashboardPreferences preferences() {
        return new DashboardPreferences(
                ApplicationProvider.<android.content.Context>getApplicationContext());
    }
}
