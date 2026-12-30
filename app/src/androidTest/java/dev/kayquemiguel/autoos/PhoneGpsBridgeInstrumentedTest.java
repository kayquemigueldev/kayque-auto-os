package dev.kayquemiguel.autoos;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import dev.kayquemiguel.autoos.infrastructure.PhoneGpsBridge;
import dev.kayquemiguel.autoos.ui.SettingsActivity;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.containsString;

@RunWith(AndroidJUnit4.class)
public class PhoneGpsBridgeInstrumentedTest {
    @Test public void pairingIsOptInAndDisableRotatesKey() {
        PhoneGpsBridge bridge = PhoneGpsBridge.get();
        bridge.disable();
        try {
            assertFalse(bridge.isEnabled());
            assertEquals("", bridge.pairingKey());
            bridge.enable();
            String key = bridge.pairingKey();
            assertTrue(key.matches("[0-9a-f]{32}"));
            bridge.enable();
            assertEquals(key, bridge.pairingKey());
            bridge.disable();
            assertEquals("", bridge.pairingKey());
            bridge.enable();
            assertNotEquals(key, bridge.pairingKey());
        } finally { bridge.disable(); }
    }

    @Test public void settingsRequireExplicitActivation() {
        PhoneGpsBridge bridge = PhoneGpsBridge.get();
        bridge.disable();
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            onView(withId(R.id.phoneGpsSettingsButton)).perform(scrollTo(), click());
            onView(withText("Ativar")).check(matches(isDisplayed()));
            assertFalse(bridge.isEnabled());
            pressBack();
            assertFalse(bridge.isEnabled());
        } finally { bridge.disable(); }
    }

    @Test public void selectedPhoneSourceDoesNotInventSpeedWhileWaiting() {
        PhoneGpsBridge bridge = PhoneGpsBridge.get();
        bridge.disable();
        bridge.enable();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.speedText)).check(matches(withText("— km/h")));
            onView(withId(R.id.moduleDescription)).check(matches(withText(
                    org.hamcrest.Matchers.anyOf(containsString("celular"), containsString("rede local")))));
        } finally { bridge.disable(); }
    }
}
