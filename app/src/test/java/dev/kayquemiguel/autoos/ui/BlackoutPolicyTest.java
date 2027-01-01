package dev.kayquemiguel.autoos.ui;

import dev.kayquemiguel.autoos.infrastructure.BrightnessPolicy;
import dev.kayquemiguel.autoos.infrastructure.DashboardPreferences;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class BlackoutPolicyTest {
    @Test public void zeroSpeedIsValidButMissingAndStaleAreNot() {
        assertEquals("0", BlackoutReading.speedLabel(0, true));
        assertEquals("64", BlackoutReading.speedLabel(64, true));
        assertEquals("—", BlackoutReading.speedLabel(64, false));
        assertEquals("—", BlackoutReading.speedLabel(null, true));
        assertEquals("—", BlackoutReading.speedLabel(-1, true));
        assertEquals("Última leitura GPS · desatualizada",
                BlackoutReading.statusLabel(64, "Última leitura GPS", false));
        assertEquals("Sem sinal GPS",
                BlackoutReading.statusLabel(null, "Sem sinal GPS", false));
        assertEquals("GPS celular",
                BlackoutReading.statusLabel(25, "GPS celular", true));
        assertEquals("Autorize o GPS no dashboard",
                BlackoutReading.statusLabel(null, "Toque para autorizar GPS", false));
    }

    @Test public void manualBrightnessUsesOnlyTemporaryWindowOverride() {
        assertEquals(0.70f, BrightnessPolicy.windowBrightness(70, false, false), 0.001f);
        assertEquals(0.20f, BrightnessPolicy.windowBrightness(70, false, true), 0.001f);
        assertEquals(0.20f, BrightnessPolicy.windowBrightness(20, false, true), 0.001f);
        assertEquals(0, BrightnessPolicy.overlayAlpha(70, false, true));
    }

    @Test public void automaticAndVisualBrightnessNeverForceHardwareOrStackOverlays() {
        int system = DashboardPreferences.SYSTEM_BRIGHTNESS;
        assertEquals(BrightnessPolicy.FOLLOW_SYSTEM,
                BrightnessPolicy.windowBrightness(system, false, true), 0.001f);
        assertEquals(BrightnessPolicy.BLACKOUT_OVERLAY_ALPHA,
                BrightnessPolicy.overlayAlpha(system, false, true));
        assertEquals(0, BrightnessPolicy.overlayAlpha(system, false, false));
        assertEquals(BrightnessPolicy.FOLLOW_SYSTEM,
                BrightnessPolicy.windowBrightness(70, true, true), 0.001f);
        assertEquals(BrightnessPolicy.BLACKOUT_OVERLAY_ALPHA,
                BrightnessPolicy.overlayAlpha(70, true, true));
        int stronger = BrightnessPolicy.overlayAlpha(20, true);
        assertEquals(stronger, BrightnessPolicy.overlayAlpha(20, true, true));
        assertEquals(BrightnessPolicy.MAX_OVERLAY_ALPHA, stronger);
        assertEquals(BrightnessPolicy.overlayAlpha(70, true),
                BrightnessPolicy.overlayAlpha(70, true, false));
    }
}
