package dev.kayquemiguel.autoos;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import dev.kayquemiguel.autoos.infrastructure.PhoneGpsBridge;
import dev.kayquemiguel.autoos.ui.SettingsActivity;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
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
            onView(withText("Wi-Fi")).check(matches(isDisplayed()));
            onView(withText("Bluetooth LE")).check(matches(isDisplayed()));
            assertFalse(bridge.isEnabled());
            assertNull(bridge.bleService());
            onView(withText("Cancelar")).perform(click());
            assertFalse(bridge.isEnabled());
            assertNull(bridge.bleService());
        } finally { bridge.disable(); }
    }

    @Test public void bleInvitationIsExplicitAndRotatesAfterDisable() {
        PhoneGpsBridge bridge = PhoneGpsBridge.get();
        bridge.disable();
        try {
            bridge.enable();
            assertNull(bridge.bleService());
            bridge.disable();
            bridge.enableBle();
            java.util.UUID service = bridge.bleService();
            String key = bridge.pairingKey();
            assertTrue(bridge.isEnabled());
            assertNotNull(service);
            assertTrue(key.matches("[0-9a-f]{32}"));
            assertNull(bridge.latest());
            bridge.enableBle();
            assertEquals(service, bridge.bleService());
            assertEquals(key, bridge.pairingKey());
            bridge.disable();
            assertFalse(bridge.isEnabled());
            assertNull(bridge.bleService());
            assertEquals("", bridge.pairingKey());
            bridge.enableBle();
            assertNotEquals(service, bridge.bleService());
            assertNotEquals(key, bridge.pairingKey());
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
