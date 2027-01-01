package dev.kayquemiguel.autoos;

import android.view.View;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import dev.kayquemiguel.autoos.ui.LiveMapView;
import dev.kayquemiguel.autoos.infrastructure.MapTileProjection;
import dev.kayquemiguel.autoos.infrastructure.MapTileClient;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;

@RunWith(AndroidJUnit4.class)
public class LiveMapInstrumentedTest {
    @Test public void tileClientCanInitializeAndCreateRequestWithoutNetwork() {
        // Merely opening Navigation does not initialize OkHttp without a fresh fix.
        // This exercises that missing code path without issuing a network request.
        android.content.Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        okhttp3.Call call = MapTileClient.get(context).newCall(16, 0, 0);
        assertNotNull(call);
        assertFalse(call.isExecuted());
        call.cancel();
    }

    @Test public void mapUsesWeatherAndCarAreaAndKeepsMediaDockAccessible() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.navigationButton)).perform(click());
            onView(withId(R.id.navigationButton)).check(matches(isSelected()));
            onView(withId(R.id.liveMapPanel)).check(matches(isDisplayed()));
            onView(withId(R.id.liveMapCanvas)).check(matches(isDisplayed()));
            onView(withId(R.id.liveMapZoomIn)).check(matches(isDisplayed()));
            onView(withId(R.id.liveMapZoomOut)).check(matches(isDisplayed()));
            onView(withId(R.id.mediaArtwork)).check(matches(isDisplayed()));
            scenario.onActivity(activity -> {
                assertEquals(View.GONE, activity.findViewById(R.id.dashboardWeatherColumn).getVisibility());
                assertEquals(View.GONE, activity.findViewById(R.id.dashboardCarColumn).getVisibility());
                assertTrue(activity.findViewById(R.id.liveMapCanvas).getWidth() > 0);
            });
            onView(withId(R.id.liveMapZoomIn)).perform(click());
            scenario.onActivity(activity -> {
                LiveMapView map = activity.findViewById(R.id.liveMapCanvas);
                assertEquals(MapTileProjection.DEFAULT_ZOOM + 1, map.getZoom());
            });
            onView(withId(R.id.homeButton)).perform(click());
            onView(withId(R.id.homeButton)).check(matches(isSelected()));
            scenario.onActivity(activity -> assertEquals(View.GONE, activity.findViewById(R.id.liveMapPanel).getVisibility()));
        }
    }
}
