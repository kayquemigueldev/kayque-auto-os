package dev.kayquemiguel.autoos.ui;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import java.util.Calendar;

import dev.kayquemiguel.autoos.R;
import dev.kayquemiguel.autoos.infrastructure.DashboardPreferences;
import dev.kayquemiguel.autoos.infrastructure.PhoneGpsBridge;

/** Brief inline welcome in the existing Golf slot: no overlay, new Activity or network work. */
public final class WelcomePanel {
    private static final int LIME = 0xffb2fa42;
    private static final int MUTED = 0xffaaa8b5;

    private final Activity screen;
    private final DashboardPreferences preferences;
    private final View root, car;
    private final TextView greeting, weather, companion;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String weatherText = WelcomePolicy.weather(null, null);
    private final Runnable deadline = this::dismiss;
    private final Runnable refreshConnection = new Runnable() {
        @Override public void run() {
            if (root.getVisibility() != View.VISIBLE) return;
            PhoneGpsBridge.ConnectionState state = PhoneGpsBridge.get().connectionState();
            companion.setText(WelcomePolicy.companion(state));
            companion.setTextColor(state == PhoneGpsBridge.ConnectionState.CONNECTED ? LIME : MUTED);
            handler.postDelayed(this, 500L);
        }
    };

    public WelcomePanel(Activity screen, DashboardPreferences preferences) {
        this.screen = screen;
        this.preferences = preferences;
        root = screen.findViewById(R.id.welcomeRoot);
        car = screen.findViewById(R.id.carHero);
        greeting = screen.findViewById(R.id.welcomeGreeting);
        weather = screen.findViewById(R.id.welcomeWeather);
        companion = screen.findViewById(R.id.welcomeCompanion);
        root.setOnClickListener(v -> dismiss());
    }

    public void show() {
        if (screen.isFinishing() || screen.isDestroyed()) return;
        handler.removeCallbacks(deadline);
        handler.removeCallbacks(refreshConnection);
        greeting.setText(WelcomePolicy.greeting(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)));
        weather.setText(weatherText);
        root.setVisibility(View.VISIBLE);
        applyCarVisibility();
        refreshConnection.run();
        handler.postDelayed(deadline, WelcomePolicy.DURATION_MS);
    }

    public void renderWeather(CharSequence temperature, String detail) {
        weatherText = WelcomePolicy.weather(temperature, detail);
        if (root.getVisibility() == View.VISIBLE) weather.setText(weatherText);
    }

    public void dismiss() {
        handler.removeCallbacks(deadline);
        handler.removeCallbacks(refreshConnection);
        root.setVisibility(View.GONE);
        applyCarVisibility();
    }

    public void applyCarVisibility() {
        car.setVisibility(root.getVisibility() != View.VISIBLE && preferences.isCarVisible()
                ? View.VISIBLE : View.GONE);
    }
}
