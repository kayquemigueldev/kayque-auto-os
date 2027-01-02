package dev.kayquemiguel.autoos.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.KeyEvent;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import dev.kayquemiguel.autoos.R;
import dev.kayquemiguel.autoos.infrastructure.DashboardPreferences;

public final class SettingsActivity extends AppCompatActivity {
    private DashboardPreferences preferences;
    private AudioManager audio;
    public static final int RESULT_PREVIEW_WELCOME = RESULT_FIRST_USER;
    private Switch systemBrightness, visualBrightness, fullscreen, carVisible, bootIntroEnabled, welcomeEnabled;
    private BootIntroPanel bootIntro;
    private SeekBar brightness, volume;
    private TextView brightnessValue, brightnessModeHint, volumeValue;
    private boolean rendering;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_settings);
        preferences = new DashboardPreferences(this);
        audio = getSystemService(AudioManager.class);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.settingsRoot), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            int padding = Math.round(16 * getResources().getDisplayMetrics().density);
            view.setPadding(bars.left + padding, bars.top + padding,
                    bars.right + padding, bars.bottom + padding);
            return insets;
        });

        findViewById(R.id.settingsBackButton).setOnClickListener(v -> finish());
        findViewById(R.id.wifiSettingsButton).setOnClickListener(v -> openSettings(Settings.ACTION_WIFI_SETTINGS));
        findViewById(R.id.bluetoothSettingsButton).setOnClickListener(v -> openSettings(Settings.ACTION_BLUETOOTH_SETTINGS));
        findViewById(R.id.locationSettingsButton).setOnClickListener(v -> openSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
        findViewById(R.id.phoneGpsSettingsButton).setOnClickListener(v -> new PhoneGpsSettingsPanel(this).show());
        findViewById(R.id.deviceDiagnosticsButton).setOnClickListener(v ->
                startActivity(new Intent(this, DiagnosticsActivity.class)));
        findViewById(R.id.homeSettingsButton).setOnClickListener(v -> openSettings(Settings.ACTION_HOME_SETTINGS));
        findViewById(R.id.mediaSettingsButton).setOnClickListener(v -> openSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        findViewById(R.id.bluetoothPlayerSettingsButton).setOnClickListener(v ->
                new BluetoothPlayerPanel(this).chooseDefault());
        findViewById(R.id.androidSettingsButton).setOnClickListener(v -> openSettings(Settings.ACTION_SETTINGS));

        NavigationPanel navigation = new NavigationPanel(this);
        RadioPanel radio = new RadioPanel(this);
        findViewById(R.id.navigationSettingsButton).setOnClickListener(v -> navigation.chooseDefault());
        findViewById(R.id.radioSettingsButton).setOnClickListener(v -> radio.chooseDefault());
        findViewById(R.id.radioOpenButton).setOnClickListener(v -> radio.openDefaultOrChoose());

        systemBrightness = findViewById(R.id.systemBrightnessSwitch);
        visualBrightness = findViewById(R.id.visualBrightnessSwitch);
        brightnessModeHint = findViewById(R.id.brightnessModeHint);
        fullscreen = findViewById(R.id.fullscreenSwitch);
        carVisible = findViewById(R.id.carVisibleSwitch);
        bootIntroEnabled = findViewById(R.id.bootIntroEnabledSwitch);
        welcomeEnabled = findViewById(R.id.welcomeEnabledSwitch);
        findViewById(R.id.welcomePreviewButton).setOnClickListener(v -> {
            setResult(RESULT_PREVIEW_WELCOME);
            finish();
        });
        bootIntro = new BootIntroPanel(this);
        findViewById(R.id.bootIntroPreviewButton).setOnClickListener(v -> bootIntro.show(true));
        brightness = findViewById(R.id.brightnessSlider);
        brightnessValue = findViewById(R.id.brightnessValue);
        volume = findViewById(R.id.volumeSlider);
        volumeValue = findViewById(R.id.volumeValue);
        brightness.setMax(100 - DashboardPreferences.MIN_BRIGHTNESS);

        systemBrightness.setOnCheckedChangeListener((button, checked) -> {
            if (rendering) return;
            preferences.setBrightness(checked ? DashboardPreferences.SYSTEM_BRIGHTNESS
                    : brightness.getProgress() + DashboardPreferences.MIN_BRIGHTNESS);
            renderAppearance();
        });
        visualBrightness.setOnCheckedChangeListener((button, checked) -> {
            if (rendering) return;
            preferences.setVisualBrightnessEnabled(checked);
            renderAppearance();
        });
        fullscreen.setOnCheckedChangeListener((button, checked) -> {
            if (rendering) return;
            preferences.setFullscreen(checked);
            DashboardWindow.apply(this, preferences);
        });
        carVisible.setOnCheckedChangeListener((button, checked) -> {
            if (!rendering) preferences.setCarVisible(checked);
        });
        bootIntroEnabled.setOnCheckedChangeListener((button, checked) -> {
            if (!rendering) preferences.setBootIntroEnabled(checked);
        });
        welcomeEnabled.setOnCheckedChangeListener((button, checked) -> {
            if (!rendering) preferences.setWelcomeEnabled(checked);
        });
        brightness.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (!fromUser || rendering || systemBrightness.isChecked()) return;
                preferences.setBrightness(value + DashboardPreferences.MIN_BRIGHTNESS);
                brightnessValue.setText(preferences.getBrightness() + "%");
                DashboardWindow.apply(SettingsActivity.this, preferences);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (!fromUser || rendering || audio == null || !bar.isEnabled()) return;
                try {
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0);
                } catch (SecurityException | IllegalArgumentException failure) {
                    Toast.makeText(SettingsActivity.this, "Volume bloqueado pelo sistema.",
                            Toast.LENGTH_SHORT).show();
                }
                renderVolume();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) { renderVolume(); }
        });
        showDeviceInfo();
    }

    @Override protected void onResume() {
        super.onResume();
        renderAppearance();
        renderVolume();
    }

    @Override protected void onPause() {
        if (bootIntro != null) bootIntro.dismiss();
        super.onPause();
    }

    @Override protected void onDestroy() {
        if (bootIntro != null) bootIntro.dismiss();
        super.onDestroy();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && preferences != null && volume != null) {
            DashboardWindow.apply(this, preferences);
            renderVolume();
        }
    }

    @Override public boolean onKeyUp(int keyCode, KeyEvent event) {
        boolean result = super.onKeyUp(keyCode, event);
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
                || keyCode == KeyEvent.KEYCODE_VOLUME_MUTE) {
            volume.post(this::renderVolume);
        }
        return result;
    }

    private void renderAppearance() {
        rendering = true;
        int value = preferences.getBrightness();
        boolean followSystem = value == DashboardPreferences.SYSTEM_BRIGHTNESS;
        systemBrightness.setChecked(followSystem);
        brightness.setEnabled(!followSystem);
        visualBrightness.setChecked(preferences.isVisualBrightnessEnabled());
        visualBrightness.setEnabled(!followSystem);
        brightnessModeHint.setText(followSystem ? "Desative o brilho do sistema para ajustar."
                : preferences.isVisualBrightnessEnabled()
                ? "Escurece apenas os aplicativos do Kayque Auto OS."
                : "Controla o brilho da janela pelo Android.");
        brightness.setProgress((followSystem ? DashboardPreferences.DEFAULT_MANUAL_BRIGHTNESS : value)
                - DashboardPreferences.MIN_BRIGHTNESS);
        brightnessValue.setText(followSystem ? "Sistema" : value + "%");
        fullscreen.setChecked(preferences.isFullscreen());
        carVisible.setChecked(preferences.isCarVisible());
        bootIntroEnabled.setChecked(preferences.isBootIntroEnabled());
        welcomeEnabled.setChecked(preferences.isWelcomeEnabled());
        rendering = false;
        DashboardWindow.apply(this, preferences);
    }

    private void renderVolume() {
        if (volume == null) return;
        rendering = true;
        try {
            if (audio == null) {
                volume.setEnabled(false);
                volumeValue.setText("Indisponível");
                return;
            }
            int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int current = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
            volume.setMax(Math.max(0, max));
            volume.setProgress(Math.max(0, Math.min(max, current)));
            boolean fixed = audio.isVolumeFixed() || max <= 0;
            volume.setEnabled(!fixed);
            volumeValue.setText(fixed ? "Controlado pelo sistema" : current + " / " + max);
        } catch (RuntimeException failure) {
            volume.setEnabled(false);
            volumeValue.setText("Indisponível");
        } finally {
            rendering = false;
        }
    }

    private void showDeviceInfo() {
        String version = "—";
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (info.versionName != null) version = info.versionName;
        } catch (PackageManager.NameNotFoundException ignored) {}
        TextView device = findViewById(R.id.deviceInfo);
        device.setText(Build.MANUFACTURER + " " + Build.MODEL + "\nAndroid "
                + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")"
                + "\nKayque Auto OS " + version);
    }

    private void openSettings(String action) {
        try {
            startActivity(new Intent(action));
        } catch (ActivityNotFoundException | SecurityException failure) {
            if (!Settings.ACTION_SETTINGS.equals(action)) {
                openSettings(Settings.ACTION_SETTINGS);
            } else {
                Toast.makeText(this, "Ajuste indisponível nesta central.", Toast.LENGTH_SHORT).show();
            }
        }
    }
}
