package dev.kayquemiguel.autoos;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import dev.kayquemiguel.autoos.domain.AppEntry;
import dev.kayquemiguel.autoos.infrastructure.RadioCatalog;
import dev.kayquemiguel.autoos.infrastructure.RadioPreferences;
import dev.kayquemiguel.autoos.fixture.RadioFixtureActivity;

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
public class RadioInstrumentedTest {
    private Context context() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    @Test public void recognizesRadioLabelsAndComponents() {
        AppEntry label = new AppEntry("Rádio", "vendor.entertainment", "vendor.Main");
        AppEntry activity = new AppEntry("Audio", "vendor.entertainment", "vendor.FMRadioActivity");
        AppEntry pkg = new AppEntry("Music", "vendor.fm", "vendor.Main");
        AppEntry unrelated = new AppEntry("Format", "vendor.tools", "vendor.FormatActivity");
        assertEquals(Arrays.asList(label, activity, pkg),
                RadioCatalog.suggestCandidates(Arrays.asList(label, activity, pkg, unrelated)));
    }

    @Test public void detectsExactRadioComponentWithinSharedPackage() {
        AppEntry nav = new AppEntry("Mapas", "vendor.center", "vendor.NavigationActivity");
        AppEntry radio = new AppEntry("FM", "vendor.center", "vendor.RadioActivity");
        assertEquals(Collections.singletonList(radio),
                RadioCatalog.suggestCandidates(Arrays.asList(nav, radio)));
    }

    @Test public void preferencePersistsExactManualComponent() {
        RadioPreferences preferences = new RadioPreferences(context());
        String original = preferences.getPreferredComponent();
        AppEntry nav = new AppEntry("Mapas", "vendor.center", "vendor.NavigationActivity");
        AppEntry manual = new AppEntry("Audio", "vendor.center", "vendor.AudioActivity");
        try {
            preferences.save(manual);
            RadioPreferences reopened = new RadioPreferences(context());
            assertSame(manual, reopened.findPreferred(Arrays.asList(nav, manual)));
            reopened.clear();
            assertNull(preferences.findPreferred(Arrays.asList(nav, manual)));
        } finally {
            if (original == null) preferences.clear();
            else preferences.saveComponent(original);
        }
    }

    @Test public void missingComponentDoesNotSelectAnotherActivityInSamePackage() {
        RadioPreferences preferences = new RadioPreferences(context());
        String original = preferences.getPreferredComponent();
        AppEntry removed = new AppEntry("FM", "vendor.center", "vendor.RadioActivity");
        AppEntry other = new AppEntry("Audio", "vendor.center", "vendor.AudioActivity");
        try {
            preferences.save(removed);
            assertNull(preferences.findPreferred(Collections.singletonList(other)));
        } finally {
            if (original == null) preferences.clear();
            else preferences.saveComponent(original);
        }
    }

    @Test public void discoversRadioFixtureFromTestApk() {
        RadioCatalog catalog = new RadioCatalog(context());
        List<AppEntry> suggested = RadioCatalog.suggestCandidates(catalog.findInstalled());
        String fixture = RadioFixtureActivity.class.getName();
        int count = 0;
        for (AppEntry entry : suggested) {
            if (fixture.equals(entry.getActivityName())) count++;
            assertFalse(entry.getActivityName().endsWith(".NavigationFixtureActivity"));
            assertNotEquals(context().getPackageName(), entry.getPackageName());
        }
        assertEquals(1, count);
    }

    @Test public void createsExplicitLauncherIntentForRadio() {
        AppEntry entry = new AppEntry("FM", "vendor.center", "vendor.RadioActivity");
        Intent intent = new RadioCatalog(context()).createLaunchIntent(entry);
        assertEquals(new ComponentName(entry.getPackageName(), entry.getActivityName()),
                intent.getComponent());
        assertEquals(Intent.ACTION_MAIN, intent.getAction());
        assertTrue(intent.hasCategory(Intent.CATEGORY_LAUNCHER));
        assertTrue((intent.getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK) != 0);
        assertNull(intent.getData());
    }

    @Test public void radioSettingsAllowClearingDefault() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.systemButton)).perform(click());
            onView(withId(R.id.radioSettingsButton)).perform(scrollTo(), click());
            onView(withText("Escolher rádio")).check(matches(isDisplayed()));
            onView(withText("Sem rádio padrão")).check(matches(isDisplayed()));
            pressBack();
            onView(withId(R.id.settingsBackButton)).perform(click());
            onView(withId(R.id.homeButton)).check(matches(isSelected()));
        }
    }
}
