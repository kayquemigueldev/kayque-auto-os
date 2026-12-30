package dev.kayquemiguel.autoos.ui;

import android.app.Activity;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.view.Window;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;

import java.util.Locale;
import dev.kayquemiguel.autoos.R;
import dev.kayquemiguel.autoos.infrastructure.BrightnessPolicy;
import dev.kayquemiguel.autoos.infrastructure.DashboardPreferences;
import dev.kayquemiguel.autoos.infrastructure.TripComputer;

/** A same-activity dialog: the existing foreground GPS subscription stays alive. */
public final class TripComputerPanel {
    private static final Locale PT = Locale.forLanguageTag("pt-BR");
    private final Activity screen;
    private final TripComputer trip;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private AlertDialog dialog;
    private TextView distance, average, duration, moving, stopped, status;
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            if (dialog == null || !dialog.isShowing()) return;
            render();
            handler.postDelayed(this, 500L);
        }
    };

    public TripComputerPanel(Activity screen, TripComputer trip) {
        this.screen = screen;
        this.trip = trip;
    }

    public void show() {
        if (dialog != null && dialog.isShowing()) return;
        ContextThemeWrapper theme = new ContextThemeWrapper(screen, R.style.Theme_KayqueAutoOS_Settings);
        View contents = screen.getLayoutInflater().inflate(R.layout.dialog_trip_computer, null);
        distance = contents.findViewById(R.id.tripDistance);
        average = contents.findViewById(R.id.tripAverage);
        duration = contents.findViewById(R.id.tripDuration);
        moving = contents.findViewById(R.id.tripMoving);
        stopped = contents.findViewById(R.id.tripStopped);
        status = contents.findViewById(R.id.tripStatus);

        dialog = new AlertDialog.Builder(theme)
                .setTitle("Computador de bordo")
                .setView(contents)
                .setNeutralButton("Zerar viagem", null)
                .setPositiveButton("Voltar", null)
                .create();
        dialog.setOnDismissListener(d -> {
            if (dialog == d) {
                handler.removeCallbacks(refresh);
                dialog = null;
            }
        });
        dialog.show();
        Window dialogWindow = dialog.getWindow();
        if (dialogWindow != null) {
            dialogWindow.setBackgroundDrawableResource(R.drawable.auto_trip_dialog);
        }
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            trip.reset(SystemClock.elapsedRealtimeNanos());
            render();
        });
        applyBrightness(dialog);
        refresh.run();
    }

    private void applyBrightness(AlertDialog current) {
        Window window = current.getWindow();
        if (window == null) return;
        DashboardPreferences preferences = new DashboardPreferences(screen);
        android.view.WindowManager.LayoutParams attributes = window.getAttributes();
        attributes.screenBrightness = BrightnessPolicy.windowBrightness(
                preferences.getBrightness(), preferences.isVisualBrightnessEnabled());
        window.setAttributes(attributes);
        VisualBrightnessLayer.apply(window.findViewById(android.R.id.content),
                BrightnessPolicy.overlayAlpha(preferences.getBrightness(),
                        preferences.isVisualBrightnessEnabled()));
    }

    private void render() {
        TripComputer.Snapshot s = trip.snapshot(SystemClock.elapsedRealtimeNanos());
        distance.setText(String.format(PT, "%.2f km", s.distanceKm));
        average.setText(s.averageKmh == null ? "— km/h"
                : String.format(PT, "%.1f km/h", s.averageKmh));
        duration.setText(clock(s.monitoredNanos));
        moving.setText(clock(s.movingNanos));
        stopped.setText(clock(s.stoppedNanos));
        String source = s.source == null ? "GPS"
                : s.source == TripComputer.Source.PHONE ? "GPS celular" : "GPS da central";
        status.setText((s.monitoring ? "" : "Última fonte: ") + source + (s.simulated ? " • TESTE (simulado)" : "")
                + (s.monitoring ? " • Recebendo velocidade" : " • Contagem pausada"));
        status.setTextColor(Color.parseColor(s.simulated ? "#AE75F0"
                : s.monitoring ? "#B2FA42" : "#AAA8B5"));
    }

    private static String clock(long nanos) {
        long seconds = nanos / 1_000_000_000L;
        return String.format(PT, "%02d:%02d:%02d",
                seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    public void close() {
        if (dialog != null) dialog.dismiss();
        handler.removeCallbacks(refresh);
    }
}
