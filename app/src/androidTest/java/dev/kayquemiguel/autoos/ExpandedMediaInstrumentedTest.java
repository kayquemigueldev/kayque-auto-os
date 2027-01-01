package dev.kayquemiguel.autoos;

import android.graphics.Rect;
import android.view.View;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.concurrent.atomic.AtomicInteger;
import dev.kayquemiguel.autoos.ui.ExpandedMediaPanel;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ExpandedMediaInstrumentedTest {
    @Test public void tappingDashboardCoverOpensAndClosesPlayer() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.mediaArtwork)).perform(click());
            onView(withId(R.id.expandedMediaTitle)).check(matches(isDisplayed()));
            onView(withId(R.id.temperatureText)).check(matches(not(isDisplayed())));
            onView(withText("Kayque Auto OS")).check(matches(isDisplayed()));
            onView(withId(R.id.homeButton)).check(matches(isDisplayed()));
            scenario.onActivity(activity -> {
                Rect region = new Rect(), player = new Rect(), dock = new Rect();
                View host = activity.findViewById(R.id.dashboardMediaRegion);
                assertTrue(host.getGlobalVisibleRect(region));
                assertTrue(activity.findViewById(R.id.expandedMediaRoot).getGlobalVisibleRect(player));
                assertFalse(activity.findViewById(R.id.temperatureText).isShown());
                assertTrue(activity.findViewById(R.id.homeButton).getGlobalVisibleRect(dock));
                assertEquals("Overlay fills the middle dashboard region", region, player);
                assertFalse(Rect.intersects(player, dock));
            });
            onView(withId(R.id.expandedMediaClose)).perform(click());
            onView(withId(R.id.temperatureText)).check(matches(isDisplayed()));
            onView(withId(R.id.mediaArtwork)).check(matches(isDisplayed()));
            onView(withId(R.id.mediaArtwork)).perform(click());
            pressBack();
            onView(withId(R.id.mediaArtwork)).check(matches(isDisplayed()));
            onView(withId(R.id.mediaArtwork)).perform(click());
            onView(withId(R.id.homeButton)).perform(click());
            onView(withId(R.id.mediaArtwork)).check(matches(isDisplayed()));
        }
    }

    @Test public void controlsUpdateAndDispatchOnlyExplicitTaps() {
        AtomicInteger previous = new AtomicInteger(), play = new AtomicInteger(), next = new AtomicInteger();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            ExpandedMediaPanel[] panel = new ExpandedMediaPanel[1];
            scenario.onActivity(activity -> {
                panel[0] = new ExpandedMediaPanel(activity, previous::incrementAndGet,
                        play::incrementAndGet, next::incrementAndGet);
                panel[0].show();
                panel[0].render("Bluetooth", "Faixa de teste", "Artista", null,
                        "Pausar", true, true, true, true);
            });
            onView(withId(R.id.expandedMediaTitle)).check(matches(withText("Faixa de teste")));
            onView(withId(R.id.expandedMediaPlay)).check(matches(withContentDescription("Pausar")));
            int[] controls = {R.id.expandedMediaPrevious, R.id.expandedMediaPlay, R.id.expandedMediaNext};
            for (int id : controls) {
                onView(withId(id)).check((view, failure) -> {
                    if (failure != null) throw failure;
                    assertTrue(view.isShown());
                    float d = view.getResources().getDisplayMetrics().density;
                    assertTrue("Touch target width >= 48dp", view.getWidth() >= Math.round(48 * d));
                    assertTrue("Touch target height >= 48dp", view.getHeight() >= Math.round(48 * d));
                });
                onView(withId(id)).perform(click());
            }
            assertEquals(1, previous.get());
            assertEquals(1, play.get());
            assertEquals(1, next.get());

            scenario.onActivity(activity -> panel[0].render("Mídia", "Sem sessão", "", null,
                    "Reproduzir", false, false, false, false));
            onView(withId(R.id.expandedMediaTitle)).check(matches(withText("Sem sessão")));
            for (int id : controls) onView(withId(id)).check(matches(not(isEnabled())));
            assertEquals(1, play.get());
            scenario.onActivity(activity -> panel[0].close());
        }
    }
}
