package dev.kayquemiguel.autoos;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.ListView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import dev.kayquemiguel.autoos.domain.AppEntry;
import dev.kayquemiguel.autoos.infrastructure.AndroidAppCatalog;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.ViewMatchers.withId;

@RunWith(AndroidJUnit4.class)
public class AppCatalogInstrumentedTest {

    private Context getContext() {
        return InstrumentationRegistry
                .getInstrumentation()
                .getTargetContext();
    }

    @Test
    public void discoversAppsWithoutDuplicatesOrOwnPackage() {
        Context context = getContext();

        List<AppEntry> apps = new AndroidAppCatalog(context)
                .findLaunchableApps();

        assertFalse(apps.isEmpty());

        Set<String> components = new HashSet<>();

        for (AppEntry app : apps) {

            assertNotEquals(
                    context.getPackageName(),
                    app.getPackageName()
            );

            String key = app.getPackageName()
                    + "/" + app.getActivityName();

            assertTrue(components.add(key));
        }
    }

    @Test
    public void createsExplicitLaunchIntent() {

        AndroidAppCatalog catalog =
                new AndroidAppCatalog(getContext());

        AppEntry app = catalog.findLaunchableApps().get(0);

        Intent intent = catalog.createLaunchIntent(app);

        ComponentName expected = new ComponentName(
                app.getPackageName(),
                app.getActivityName()
        );

        assertEquals(expected, intent.getComponent());
        assertEquals(Intent.ACTION_MAIN, intent.getAction());

        assertTrue(intent.hasCategory(
                Intent.CATEGORY_LAUNCHER
        ));
    }

    @Test
    public void dashboardOpensPopulatedAppList() {

        try (ActivityScenario<MainActivity> scenario =
                     ActivityScenario.launch(MainActivity.class)) {

            onView(withId(R.id.appsButton)).perform(click());

            onView(withId(R.id.appsList)).check(
                    (view, exception) -> {

                        if (exception != null) {
                            throw exception;
                        }

                        assertTrue(
                                ((ListView) view).getCount() > 0
                        );
                    }
            );
        }
    }
}
