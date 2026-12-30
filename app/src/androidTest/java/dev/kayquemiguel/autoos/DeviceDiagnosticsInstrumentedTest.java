package dev.kayquemiguel.autoos;

import android.content.Context;
import android.os.Build;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import dev.kayquemiguel.autoos.infrastructure.DeviceDiagnostics;
import dev.kayquemiguel.autoos.ui.SettingsActivity;

import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class DeviceDiagnosticsInstrumentedTest {
    @Test public void reportsCapabilitiesWithoutRequiringPermission() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        DeviceDiagnostics diagnostics = new DeviceDiagnostics(context);
        assertTrue(diagnostics.device().contains("API " + Build.VERSION.SDK_INT));
        assertTrue(diagnostics.device().contains("Densidade lógica:"));
        assertTrue(diagnostics.bluetooth().contains("Bluetooth LE declarado:"));
        assertFalse(diagnostics.network().isEmpty());
        assertFalse(diagnostics.media().isEmpty());
    }

    @Test public void settingsOpensDiagnosticAndAllowsRestartAndReturn() {
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            onView(withId(R.id.deviceDiagnosticsButton)).perform(scrollTo(), click());
            onView(withId(R.id.diagnosticGpsText)).check(matches(withText(containsString("Satélites:"))));
            scrollToDiagnostic(R.id.diagnosticNetworkText);
            scrollToDiagnostic(R.id.diagnosticMediaText);
            onView(withId(R.id.diagnosticRestartButton)).perform(scrollTo(), click());
            onView(withId(R.id.diagnosticGpsText)).check(matches(withText(containsString("Teste:"))));
            onView(withId(R.id.diagnosticCopyButton)).check(matches(isEnabled()));
            onView(withId(R.id.diagnosticBackButton)).perform(click());
            onView(withId(R.id.settingsTitle)).check(matches(isDisplayed()));
        }
    }

    private static void scrollToDiagnostic(int viewId) {
        // The GPS report above these cards can gain lines on its one-second refresh,
        // moving the target after Espresso has scrolled to its previous position.
        for (int attempt = 0; attempt < 3; attempt++) {
            onView(withId(viewId)).perform(scrollTo());
            try {
                onView(withId(viewId)).check(matches(isDisplayed()));
                return;
            } catch (AssertionError notDisplayedYet) {
                if (attempt == 2) throw notDisplayedYet;
            }
        }
    }
}
