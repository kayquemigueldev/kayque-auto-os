package dev.kayquemiguel.autoos.ui;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import dev.kayquemiguel.autoos.R;
import dev.kayquemiguel.autoos.infrastructure.LiveMapPosition;
import dev.kayquemiguel.autoos.infrastructure.MapTileProjection;

import java.util.Locale;

public final class LiveMapPanel {
    private final View weatherColumn, carColumn, panel;
    private final LiveMapView map;
    private final TextView status, speed, originalSpeed;
    private final View zoomIn, zoomOut;
    private final SpeedometerPanel speedometer;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean visible, resumed;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!visible || !resumed) return;
            LiveMapPosition fix = speedometer.currentMapPosition();
            map.setPosition(fix);
            speed.setText(originalSpeed.getText());
            status.setText(fix == null ? "Sem posição GPS"
                    : (fix.phone ? "GPS celular" : "GPS central")
                    + (fix.simulated ? " (teste)" : "")
                    + " | " + String.format(Locale.getDefault(), "±%.0f m", fix.accuracyMeters));
            handler.postDelayed(this, 1000L);
        }
    };

    public LiveMapPanel(Activity screen, SpeedometerPanel speedometer) {
        this.speedometer = speedometer;
        weatherColumn = screen.findViewById(R.id.dashboardWeatherColumn);
        carColumn = screen.findViewById(R.id.dashboardCarColumn);
        panel = screen.findViewById(R.id.liveMapPanel);
        map = screen.findViewById(R.id.liveMapCanvas);
        status = screen.findViewById(R.id.liveMapStatus);
        speed = screen.findViewById(R.id.liveMapSpeed);
        originalSpeed = screen.findViewById(R.id.speedText);
        zoomIn = screen.findViewById(R.id.liveMapZoomIn);
        zoomOut = screen.findViewById(R.id.liveMapZoomOut);
        status.setOnClickListener(v -> originalSpeed.performClick());
        speed.setOnClickListener(v -> originalSpeed.performClick());
        zoomIn.setOnClickListener(v -> { map.adjustZoom(1); updateZoom(); });
        zoomOut.setOnClickListener(v -> { map.adjustZoom(-1); updateZoom(); });
        screen.findViewById(R.id.liveMapAttribution).setOnClickListener(v -> {
            try {
                screen.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.openstreetmap.org/copyright")));
            } catch (android.content.ActivityNotFoundException unavailable) {
                Toast.makeText(screen, "openstreetmap.org/copyright", Toast.LENGTH_LONG).show();
            }
        });
        updateZoom();
    }

    public void setVisible(boolean visible) {
        if (this.visible == visible) return;
        this.visible = visible;
        weatherColumn.setVisibility(visible ? View.GONE : View.VISIBLE);
        carColumn.setVisibility(visible ? View.GONE : View.VISIBLE);
        panel.setVisibility(visible ? View.VISIBLE : View.GONE);
        updateLoop();
    }

    public void resume() { resumed = true; updateLoop(); }
    public void pause() { resumed = false; updateLoop(); }

    private void updateLoop() {
        handler.removeCallbacks(tick);
        map.setActive(visible && resumed);
        if (visible && resumed) tick.run();
    }

    private void updateZoom() {
        zoomOut.setEnabled(map.getZoom() > MapTileProjection.MIN_ZOOM);
        zoomIn.setEnabled(map.getZoom() < MapTileProjection.MAX_ZOOM);
    }
}
