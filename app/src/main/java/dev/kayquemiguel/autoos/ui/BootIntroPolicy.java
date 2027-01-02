package dev.kayquemiguel.autoos.ui;

/** Process-local startup gate and a bounded 3.2-second visual timeline. */
public final class BootIntroPolicy {
    public static final long DURATION_MS = 3200L;
    static final float REVEAL_END_MS = 2100f;

    private BootIntroPolicy() {}

    public static final class StartupGate {
        private boolean consumed;

        /** A restored or non-launcher entry is not a fresh visual boot. */
        public synchronized boolean claim(boolean restored, boolean launcherEntry, boolean enabled) {
            if (consumed) return false;
            consumed = true;
            return !restored && launcherEntry && enabled;
        }
    }

    static float ramp(float elapsed, float start, float end) {
        float t = Math.max(0f, Math.min(1f, (elapsed - start) / (end - start)));
        return t * t * (3f - 2f * t);
    }

    static float monogramAlpha(float elapsed) {
        return ramp(elapsed, 0f, 380f) * (1f - ramp(elapsed, 720f, 1020f));
    }

    static float carAlpha(float elapsed) {
        return ramp(elapsed, 900f, 1450f);
    }

    static float wordmarkAlpha(float elapsed) {
        return ramp(elapsed, 1100f, 1550f);
    }

    static float contentAlpha(float elapsed) {
        return 1f - ramp(elapsed, 2600f, 2900f);
    }

    static float surfaceAlpha(float elapsed) {
        // Reveal the dashboard only after the car and wordmark have faded to black.
        return 1f - ramp(elapsed, 2900f, DURATION_MS);
    }
}
