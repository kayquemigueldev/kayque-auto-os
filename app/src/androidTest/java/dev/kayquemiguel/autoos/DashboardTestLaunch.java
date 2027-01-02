package dev.kayquemiguel.autoos;

import android.content.Context;
import android.content.Intent;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;

/** Explicit app entry for dashboard regression tests, without the launcher/home cold intro. */
final class DashboardTestLaunch {
    private DashboardTestLaunch() {}

    static ActivityScenario<MainActivity> open() {
        Context context = ApplicationProvider.getApplicationContext();
        return ActivityScenario.launch(new Intent(context, MainActivity.class));
    }
}
