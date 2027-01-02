package dev.kayquemiguel.autoos.ui;

import org.junit.Test;

import static org.junit.Assert.*;

public class BootIntroPolicyTest {
    @Test public void onlyColdLauncherEntryCanClaimIntro() {
        BootIntroPolicy.StartupGate gate = new BootIntroPolicy.StartupGate();
        assertTrue(gate.claim(false, true, true));
        assertFalse(gate.claim(false, true, true));
        assertFalse(gate.claim(true, true, true));
    }

    @Test public void restoredDisabledAndNonLauncherEntriesConsumeTheGate() {
        BootIntroPolicy.StartupGate restored = new BootIntroPolicy.StartupGate();
        assertFalse(restored.claim(true, true, true));
        assertFalse(restored.claim(false, true, true));
        BootIntroPolicy.StartupGate disabled = new BootIntroPolicy.StartupGate();
        assertFalse(disabled.claim(false, true, false));
        assertFalse(disabled.claim(false, true, true));
        BootIntroPolicy.StartupGate direct = new BootIntroPolicy.StartupGate();
        assertFalse(direct.claim(false, false, true));
        assertFalse(direct.claim(false, true, true));
    }

    @Test public void timelineRevealsMarkCarAndBrandBeforeFadingToDashboard() {
        assertEquals(3200L, BootIntroPolicy.DURATION_MS);
        assertEquals(0f, BootIntroPolicy.monogramAlpha(0f), 0.001f);
        assertEquals(1f, BootIntroPolicy.monogramAlpha(500f), 0.001f);
        assertEquals(0f, BootIntroPolicy.monogramAlpha(1020f), 0.001f);
        assertEquals(0f, BootIntroPolicy.carAlpha(900f), 0.001f);
        assertEquals(1f, BootIntroPolicy.carAlpha(1450f), 0.001f);
        assertEquals(0f, BootIntroPolicy.wordmarkAlpha(1100f), 0.001f);
        assertEquals(1f, BootIntroPolicy.wordmarkAlpha(1550f), 0.001f);
        assertEquals(1f, BootIntroPolicy.contentAlpha(2600f), 0.001f);
        assertEquals(1f, BootIntroPolicy.surfaceAlpha(2900f), 0.001f);
        assertTrue(BootIntroPolicy.surfaceAlpha(3050f) < 1f);
        assertEquals(0f, BootIntroPolicy.surfaceAlpha(3200f), 0.001f);
        assertEquals(0f, BootIntroPolicy.surfaceAlpha(5000f), 0.001f);
    }

    @Test public void heroFadesToBlackBeforeTheDashboardAppears() {
        float preview = BootIntroPolicy.REVEAL_END_MS;
        assertEquals(1f, BootIntroPolicy.carAlpha(preview), 0.001f);
        assertEquals(1f, BootIntroPolicy.wordmarkAlpha(preview), 0.001f);
        assertEquals(1f, BootIntroPolicy.contentAlpha(preview), 0.001f);
        assertEquals(1f, BootIntroPolicy.surfaceAlpha(preview), 0.001f);
        assertTrue(BootIntroPolicy.contentAlpha(2750f) < 1f);
        assertTrue(BootIntroPolicy.contentAlpha(2750f) > 0f);
        assertEquals(0f, BootIntroPolicy.contentAlpha(2900f), 0.001f);
        for (int t = 0; t <= BootIntroPolicy.DURATION_MS; t++) {
            if (BootIntroPolicy.surfaceAlpha(t) < 1f) {
                assertEquals(0f, BootIntroPolicy.contentAlpha(t), 0.001f);
                assertEquals(0f, BootIntroPolicy.monogramAlpha(t), 0.001f);
            }
        }
    }
}
