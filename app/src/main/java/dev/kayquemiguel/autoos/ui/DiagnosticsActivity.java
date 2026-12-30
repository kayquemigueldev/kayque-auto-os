package dev.kayquemiguel.autoos.ui;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import dev.kayquemiguel.autoos.R;
import dev.kayquemiguel.autoos.infrastructure.DashboardPreferences;
import dev.kayquemiguel.autoos.infrastructure.DeviceDiagnostics;
import dev.kayquemiguel.autoos.infrastructure.GpsDiagnosticProbe;

public final class DiagnosticsActivity extends AppCompatActivity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private GpsDiagnosticProbe gps;
    private DeviceDiagnostics device;
    private DashboardPreferences preferences;
    private boolean active;
    private TextView gpsText, deviceText, bluetoothText, networkText, mediaText;

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            if (!active) return;
            render();
            handler.postDelayed(this, 1000L);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_diagnostics);
        preferences = new DashboardPreferences(this);
        gps = new GpsDiagnosticProbe(this);
        device = new DeviceDiagnostics(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.diagnosticRoot), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            int padding = Math.round(12 * getResources().getDisplayMetrics().density);
            view.setPadding(bars.left + padding, bars.top + padding,
                    bars.right + padding, bars.bottom + padding);
            return insets;
        });

        gpsText = findViewById(R.id.diagnosticGpsText);
        deviceText = findViewById(R.id.diagnosticDeviceText);
        bluetoothText = findViewById(R.id.diagnosticBluetoothText);
        networkText = findViewById(R.id.diagnosticNetworkText);
        mediaText = findViewById(R.id.diagnosticMediaText);
        findViewById(R.id.diagnosticBackButton).setOnClickListener(v -> finish());
        findViewById(R.id.diagnosticRestartButton).setOnClickListener(v -> {
            gps.start();
            render();
        });
        findViewById(R.id.diagnosticGpsPermissionButton).setOnClickListener(v ->
                requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,
                        Manifest.permission.ACCESS_FINE_LOCATION}, 1));
        findViewById(R.id.diagnosticBluetoothPermissionButton).setOnClickListener(v -> {
            if (android.os.Build.VERSION.SDK_INT >= 31)
                requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 2);
        });
        findViewById(R.id.diagnosticGpsSettingsButton).setOnClickListener(v -> {
            try { startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)); }
            catch (RuntimeException failure) {
                Toast.makeText(this, "Ajustes de GPS indisponíveis.", Toast.LENGTH_SHORT).show();
            }
        });
        findViewById(R.id.diagnosticCopyButton).setOnClickListener(v -> copyReport());
    }

    @Override protected void onResume() {
        super.onResume();
        active = true;
        DashboardWindow.apply(this, preferences);
        gps.start();
        handler.removeCallbacks(refresh);
        refresh.run();
    }

    @Override protected void onPause() {
        active = false;
        handler.removeCallbacks(refresh);
        gps.stop();
        super.onPause();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && preferences != null) DashboardWindow.apply(this, preferences);
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (active) {
            if (code == 1) gps.start();
            render();
        }
    }

    private void render() {
        gpsText.setText(gps.report());
        deviceText.setText(device.device());
        bluetoothText.setText(device.bluetooth());
        networkText.setText(device.network());
        mediaText.setText(device.media());
        findViewById(R.id.diagnosticGpsPermissionButton).setVisibility(
                gps.hasPermission() ? View.GONE : View.VISIBLE);
        findViewById(R.id.diagnosticBluetoothPermissionButton).setVisibility(
                device.needsBluetoothPermission() ? View.VISIBLE : View.GONE);
    }

    private void copyReport() {
        render();
        ClipboardManager clipboard = getSystemService(ClipboardManager.class);
        if (clipboard == null) return;
        String report = "Kayque Auto OS - Diagnóstico\n\nGPS\n" + gpsText.getText()
                + "\n\nCentral\n" + deviceText.getText()
                + "\n\nBluetooth\n" + bluetoothText.getText()
                + "\n\nRede\n" + networkText.getText()
                + "\n\nMídia\n" + mediaText.getText();
        clipboard.setPrimaryClip(ClipData.newPlainText("Diagnóstico Kayque Auto OS", report));
        Toast.makeText(this, "Relatório copiado.", Toast.LENGTH_SHORT).show();
    }
}
