package dev.kayquemiguel.autoos;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import dev.kayquemiguel.autoos.infrastructure.DashboardPreferences;
import dev.kayquemiguel.autoos.ui.DashboardWindow;
import dev.kayquemiguel.autoos.ui.CockpitPanel;
import dev.kayquemiguel.autoos.ui.BlackoutPanel;
import dev.kayquemiguel.autoos.ui.BootIntroPanel;
import dev.kayquemiguel.autoos.ui.BootIntroPolicy;
import dev.kayquemiguel.autoos.ui.MediaPanel;
import dev.kayquemiguel.autoos.ui.SettingsActivity;
import dev.kayquemiguel.autoos.ui.NavigationPanel;
import dev.kayquemiguel.autoos.ui.LiveMapPanel;
import dev.kayquemiguel.autoos.ui.SpeedometerPanel;
import dev.kayquemiguel.autoos.ui.TripComputerPanel;
import dev.kayquemiguel.autoos.infrastructure.TripComputer;
import dev.kayquemiguel.autoos.ui.WeatherPanel;
import dev.kayquemiguel.autoos.ui.WelcomePanel;

public class MainActivity extends AppCompatActivity {

    private static final BootIntroPolicy.StartupGate INTRO_GATE = new BootIntroPolicy.StartupGate();
    private BootIntroPanel bootIntro;
    private WelcomePanel welcome;

    private final android.os.Handler dateHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());

    private final Runnable dateUpdater = new Runnable() {
        @Override
        public void run() {

            java.util.Locale locale =
                    new java.util.Locale("pt", "BR");

            java.text.SimpleDateFormat formatter =
                    new java.text.SimpleDateFormat(
                            "EEE, dd MMM",
                            locale
                    );

            String date = formatter.format(new java.util.Date());

            date = date.substring(0, 1).toUpperCase(locale)
                    + date.substring(1);

            TextView dateText = findViewById(R.id.dateText);
            dateText.setText(date);

            dateHandler.postDelayed(
                    this,
                    60000L - System.currentTimeMillis() % 60000L
            );
        }
    };

    private DashboardPreferences preferences;
    private WeatherPanel weather;
    private SpeedometerPanel speedometer;
    private final TripComputer trip = new TripComputer();
    private TripComputerPanel tripPanel;
    private MediaPanel media;
    private NavigationPanel navigation;
    private LiveMapPanel liveMap;
    private OnBackPressedCallback mapBack;
    private OnBackPressedCallback cockpitBack;
    private CockpitPanel cockpit;
    private BlackoutPanel blackout;
    private boolean blackoutActive;
    private String speedStatus = "Velocidade indisponível";
    private TextView moduleTitle;
    private TextView moduleDescription;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_main);
        preferences = new DashboardPreferences(this);
        welcome = new WelcomePanel(this, preferences);
        ActivityResultLauncher<Intent> settings = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (result.getResultCode() == SettingsActivity.RESULT_PREVIEW_WELCOME) {
                        welcome.show();
                    }
                });
        weather = new WeatherPanel(this);
        media = new MediaPanel(this);
        navigation = new NavigationPanel(this);

        moduleTitle = findViewById(R.id.moduleTitle);
        moduleDescription = findViewById(R.id.moduleDescription);

        speedometer = new SpeedometerPanel(this, status -> {
            speedStatus = status;
            if ("Dashboard".contentEquals(moduleTitle.getText())) {
                moduleDescription.setText(status);
            }
        }, trip);
        tripPanel = new TripComputerPanel(this, trip);
        liveMap = new LiveMapPanel(this, speedometer);
        mapBack = new OnBackPressedCallback(false) {
            @Override public void handleOnBackPressed() { showModule("Dashboard", speedStatus); }
        };
        getOnBackPressedDispatcher().addCallback(this, mapBack);
        cockpit = new CockpitPanel(this, this::closeCockpit, this::openBlackout,
                trip, media, preferences);
        blackout = new BlackoutPanel(this, this::closeBlackout, media);
        weather.setReadingListener((temperature, detail, icon) -> {
            cockpit.renderWeather(temperature, detail, icon);
            welcome.renderWeather(temperature, detail);
        });
        speedometer.setReadingListener((speed, status, current) -> {
            cockpit.render(speed, status, current);
            blackout.renderSpeed(speed, status, current);
        });
        media.setReadingListener((source, title, artist, description, canPrevious,
                                  canPlay, canNext, playing) -> {
            cockpit.renderMedia(source, title, artist, description, canPrevious,
                    canPlay, canNext, playing);
            blackout.renderMedia(description, canPrevious, canPlay, canNext, playing);
        });
        cockpitBack = new OnBackPressedCallback(false) {
            @Override public void handleOnBackPressed() {
                if (blackoutActive) closeBlackout();
                else closeCockpit();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, cockpitBack);
        findViewById(R.id.cockpitButton).setOnClickListener(v -> openCockpit());
        findViewById(R.id.tripComputerButton).setOnClickListener(v -> {
            showModule("Dashboard", speedStatus);
            tripPanel.show();
        });

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.dashboardRoot),
                (view, insets) -> {
                    Insets bars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars()
                    );

                    int padding = getResources().getDimensionPixelSize(
                            R.dimen.dashboard_padding);

                    view.setPadding(
                            bars.left + padding,
                            bars.top + padding,
                            bars.right + padding,
                            bars.bottom + padding
                    );

                    return insets;
                }
        );

        findViewById(R.id.appsButton)
                .setOnClickListener(v -> startActivity(
                        new android.content.Intent(
                                this,
                                dev.kayquemiguel.autoos.ui.AppsActivity.class
                        )
                ));

        findViewById(R.id.homeButton)
                .setOnClickListener(v -> showModule(
                        "Dashboard",
                        speedStatus
                ));

        selectDock(R.id.homeButton);

        findViewById(R.id.navigationButton)
                .setOnClickListener(v -> showModule("Navegação", "Mapa integrado"));
        // Keep the optional external navigator accessible without making it the primary map.
        findViewById(R.id.navigationButton).setOnLongClickListener(v -> {
            navigation.openDefaultOrChoose();
            return true;
        });

        findViewById(R.id.mediaButton)
                .setOnClickListener(v -> {
                    showModule("Mídia", "Controle de reprodução pelo painel.");
                    media.showOptions();
                });

        findViewById(R.id.systemButton)
                .setOnClickListener(v -> {
                    showModule("Dashboard", speedStatus);
                    settings.launch(new Intent(this, SettingsActivity.class));
                });

        // The intro is a view in this Activity, not a new Activity or a delay in startup.
        bootIntro = new BootIntroPanel(this);
        Intent entry = getIntent();
        boolean launcherEntry = entry != null && Intent.ACTION_MAIN.equals(entry.getAction())
                && (entry.hasCategory(Intent.CATEGORY_LAUNCHER) || entry.hasCategory(Intent.CATEGORY_HOME));
        if (INTRO_GATE.claim(savedInstanceState != null, launcherEntry, true)) {
            Runnable reception = preferences.isWelcomeEnabled() ? welcome::show : null;
            if (!preferences.isBootIntroEnabled() || !bootIntro.show(false, reception)) {
                if (reception != null) reception.run();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyAppearance();
        weather.start();
        speedometer.start();
        liveMap.resume();
        media.start();

        dateHandler.removeCallbacks(dateUpdater);
        dateHandler.post(dateUpdater);
    }

    @Override
    protected void onPause() {
        if (bootIntro != null) bootIntro.dismiss();
        welcome.dismiss();
        dateHandler.removeCallbacks(dateUpdater);
        media.stop();
        cockpit.closeConfiguration();
        tripPanel.close();
        liveMap.pause();
        speedometer.stop();
        weather.stop();
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {

        super.onWindowFocusChanged(hasFocus);

        if (hasFocus && preferences != null) {
            applyAppearance();
        }
    }

    private void applyAppearance() {
        DashboardWindow.apply(this, preferences, blackoutActive);
        welcome.applyCarVisibility();
    }

    @Override
    protected void onDestroy() {
        if (bootIntro != null) bootIntro.dismiss();
        if (welcome != null) welcome.dismiss();
        media.close();
        speedometer.stop();
        weather.close();
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == WeatherPanel.LOCATION_REQUEST
                || requestCode == SpeedometerPanel.LOCATION_REQUEST) {
            weather.onLocationPermissionResult();
            speedometer.onLocationPermissionResult();
        }
    }

    private void openCockpit() {
        // Keep the foreground Activity, GPS bridge, trip accumulator and media session alive.
        showModule("Dashboard", speedStatus);
        findViewById(R.id.dashboardRoot).setVisibility(android.view.View.GONE);
        cockpit.show();
        cockpitBack.setEnabled(true);
    }

    private void openBlackout() {
        if (blackoutActive) return;
        blackoutActive = true;
        cockpit.hide();
        blackout.show();
        applyAppearance();
    }

    private void closeBlackout() {
        if (!blackoutActive) return;
        blackoutActive = false;
        blackout.hide();
        cockpit.show();
        applyAppearance();
    }

    private void closeCockpit() {
        cockpit.hide();
        findViewById(R.id.dashboardRoot).setVisibility(android.view.View.VISIBLE);
        cockpitBack.setEnabled(false);
        showModule("Dashboard", speedStatus);
    }

    private void showModule(String title, String description) {
        welcome.dismiss();
        media.closeExpanded();
        boolean mapVisible = "Navegação".equals(title);
        liveMap.setVisible(mapVisible);
        mapBack.setEnabled(mapVisible);
        moduleTitle.setText(title);
        moduleDescription.setText(description);

        switch (title) {
            case "Navegação":
                selectDock(R.id.navigationButton);
                break;
            case "Mídia":
                selectDock(R.id.mediaButton);
                break;
            default:
                selectDock(R.id.homeButton);
        }
    }

    private void selectDock(int selectedId) {

        int[] ids = {
                R.id.homeButton,
                R.id.navigationButton,
                R.id.mediaButton,
                R.id.appsButton,
                R.id.tripComputerButton,
                R.id.systemButton
        };

        for (int id : ids) {
            findViewById(id).setSelected(id == selectedId);
        }
    }
}
