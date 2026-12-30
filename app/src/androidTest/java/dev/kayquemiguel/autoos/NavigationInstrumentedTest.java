package dev.kayquemiguel.autoos;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import dev.kayquemiguel.autoos.domain.AppEntry;
import dev.kayquemiguel.autoos.infrastructure.NavigationCatalog;
import dev.kayquemiguel.autoos.infrastructure.NavigationPreferences;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;

@RunWith(AndroidJUnit4.class)
public class NavigationInstrumentedTest {

    private SharedPreferences storage;
    private NavigationPreferences prefs;

    @Before public void setup() {
        storage = getContext().getSharedPreferences("navigation_instrumented", Context.MODE_PRIVATE);
        storage.edit().clear().commit();
        prefs = new NavigationPreferences(storage);
    }

    @After public void cleanup() {
        storage.edit().clear().commit();
    }

    @Test public void includesKnownMapsAndWazeWithoutGeoHandler() {
        List<AppEntry> result = NavigationCatalog.selectCandidates(Arrays.asList(
                app("Maps", "com.google.android.apps.maps"),
                app("Waze", "com.waze"),
                app("Browser", "example.browser")), Collections.emptySet());
        assertEquals(2, result.size());
        assertEquals("com.google.android.apps.maps", result.get(0).getPackageName());
        assertEquals("com.waze", result.get(1).getPackageName());
    }

    @Test public void includesOtherGeoHandlersAndDeduplicatesPackages() {
        AppEntry first = app("Map A", "example.maps");
        AppEntry second = new AppEntry("Map B", "example.maps", "example.maps.Other");
        List<AppEntry> result = NavigationCatalog.selectCandidates(Arrays.asList(
                first, second, app("Unrelated", "example.other")),
                new java.util.HashSet<>(Arrays.asList(component(first), component(second))));
        assertEquals(1, result.size());
        assertSame(first, result.get(0));
    }

    @Test public void prefersGeoLauncherOverBluetoothAndRadioInSamePackage() {
        AppEntry bt = new AppEntry("Bluetooth", "vendor.center", "vendor.BT");
        AppEntry radio = new AppEntry("Radio", "vendor.center", "vendor.Radio");
        AppEntry nav = new AppEntry("Navigation", "vendor.center", "vendor.Nav");
        assertEquals(Collections.singletonList(nav), NavigationCatalog.selectCandidates(
                Arrays.asList(bt, radio, nav), Collections.singleton(component(nav))));
    }

    @Test public void supportsDeepLinkActivitySeparateFromSingleLauncher() {
        AppEntry nav = app("Map", "vendor.maps");
        assertEquals(Collections.singletonList(nav), NavigationCatalog.selectCandidates(
                Collections.singletonList(nav),
                Collections.singleton(new ComponentName("vendor.maps", "vendor.GeoLink"))));
    }

    @Test public void doesNotGuessLauncherForUnknownAmbiguousGeoPackage() {
        AppEntry bt = new AppEntry("Bluetooth", "vendor.center", "vendor.BT");
        AppEntry nav = new AppEntry("Navigation", "vendor.center", "vendor.Nav");
        assertTrue(NavigationCatalog.selectCandidates(Arrays.asList(bt, nav),
                Collections.singleton(new ComponentName("vendor.center", "vendor.GeoLink"))).isEmpty());
    }

    @Test public void savesPreferenceAcrossInstancesAndAllowsReset() {
        prefs.save("com.waze");
        assertEquals("com.waze", new NavigationPreferences(storage).getPreferredPackage());
        prefs.clear();
        assertNull(new NavigationPreferences(storage).getPreferredPackage());
    }

    @Test public void selectsPreferredPackageEvenIfLauncherActivityChanged() {
        prefs.save("com.waze");
        AppEntry updated = new AppEntry("Waze", "com.waze", "com.waze.NewLauncher");
        assertSame(updated, prefs.findPreferred(Arrays.asList(
                app("Maps", "com.google.android.apps.maps"), updated)));
    }

    @Test public void doesNotUseUnrelatedAppWhenPreferredIsMissing() {
        prefs.save("com.waze");
        assertNull(prefs.findPreferred(Collections.singletonList(app("Maps", "com.google.android.apps.maps"))));
        assertNull(prefs.findPreferred(Collections.emptyList()));
    }

    @Test public void createsExplicitLauncherIntentWithoutInventedDestination() {
        AppEntry entry = app("Maps", "com.google.android.apps.maps");
        Intent intent = new NavigationCatalog(getContext()).createLaunchIntent(entry);
        assertEquals(new ComponentName(entry.getPackageName(), entry.getActivityName()), intent.getComponent());
        assertEquals(Intent.ACTION_MAIN, intent.getAction());
        assertTrue(intent.hasCategory(Intent.CATEGORY_LAUNCHER));
        assertNull(intent.getData());
        assertTrue((intent.getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK) != 0);
    }

    @Test public void discoversActualGeoHandlerFromTestApk() {
        String fixturePackage = InstrumentationRegistry.getInstrumentation().getContext().getPackageName();
        List<AppEntry> apps = new NavigationCatalog(getContext()).findInstalled();
        boolean found = false;
        for (AppEntry entry : apps) {
            if (fixturePackage.equals(entry.getPackageName())) {
                assertEquals("dev.kayquemiguel.autoos.fixture.NavigationFixtureActivity", entry.getActivityName());
                found = true;
            }
        }
        assertTrue("Test APK geo handler not discovered", found);
    }

    @Test public void navigationPreferenceAccessibleOnlyInSettings() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.systemButton)).perform(click());
            onView(withId(R.id.navigationSettingsButton))
                    .perform(scrollTo(), click());
            onView(withText("Escolher navegador")).check(matches(isDisplayed()));
            pressBack();
            onView(withId(R.id.settingsBackButton)).perform(click());
            onView(withId(R.id.homeButton)).check(matches(isSelected()));
        }
    }

    private Context getContext() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    private ComponentName component(AppEntry entry) {
        return new ComponentName(entry.getPackageName(), entry.getActivityName());
    }

    private AppEntry app(String label, String packageName) {
        return new AppEntry(label, packageName, packageName + ".Main");
    }
}
