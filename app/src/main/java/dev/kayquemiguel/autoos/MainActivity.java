package dev.kayquemiguel.autoos;

import android.os.Bundle;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import dev.kayquemiguel.autoos.ui.MediaPanel;
import dev.kayquemiguel.autoos.ui.NavigationPanel;
import dev.kayquemiguel.autoos.ui.RadioPanel;
import dev.kayquemiguel.autoos.ui.SpeedometerPanel;
import dev.kayquemiguel.autoos.ui.WeatherPanel;

public class MainActivity extends AppCompatActivity {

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

    private WeatherPanel weather;
    private SpeedometerPanel speedometer;
    private MediaPanel media;
    private NavigationPanel navigation;
    private RadioPanel radio;
    private String speedStatus = "Velocidade indisponível";
    private TextView moduleTitle;
    private TextView moduleDescription;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_main);
        weather = new WeatherPanel(this);
        media = new MediaPanel(this);
        navigation = new NavigationPanel(this);
        radio = new RadioPanel(this);

        moduleTitle = findViewById(R.id.moduleTitle);
        moduleDescription = findViewById(R.id.moduleDescription);

        speedometer = new SpeedometerPanel(this, status -> {
            speedStatus = status;
            if ("Dashboard".contentEquals(moduleTitle.getText())) {
                moduleDescription.setText(status);
            }
        });

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.dashboardRoot),
                (view, insets) -> {
                    Insets bars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars()
                    );

                    int padding = Math.round(
                            16 * getResources()
                                    .getDisplayMetrics().density
                    );

                    view.setPadding(
                            bars.left + padding,
                            bars.top + padding,
                            bars.right + padding,
                            bars.bottom + padding
                    );

                    return insets;
                }
        );

        findViewById(R.id.homeSettingsButton)
                .setOnClickListener(v -> {
                    try {
                        startActivity(new android.content.Intent(
                                android.provider.Settings.ACTION_HOME_SETTINGS
                        ));
                    } catch (android.content.ActivityNotFoundException e) {
                        startActivity(new android.content.Intent(
                                android.provider.Settings.ACTION_SETTINGS
                        ));
                    }
                });

        findViewById(R.id.navigationSettingsButton)
                .setOnClickListener(v -> navigation.chooseDefault());

        findViewById(R.id.radioSettingsButton)
                .setOnClickListener(v -> radio.chooseDefault());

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
                .setOnClickListener(v -> {
                    showModule("Navegação", "Aplicativo de navegação");
                    navigation.openDefaultOrChoose();
                });

        findViewById(R.id.mediaButton)
                .setOnClickListener(v -> showModule(
                        "Mídia",
                        "Controle de reprodução pelo painel."
                ));

        findViewById(R.id.radioButton)
                .setOnClickListener(v -> {
                    showModule("Rádio", "Aplicativo de rádio");
                    radio.openDefaultOrChoose();
                });

        findViewById(R.id.systemButton)
                .setOnClickListener(v -> showModule(
                        "Sistema",
                        "Kayque Auto OS v0.1"
                ));
    }

    @Override
    protected void onResume() {
        super.onResume();
        weather.start();
        speedometer.start();
        media.start();

        dateHandler.removeCallbacks(dateUpdater);
        dateHandler.post(dateUpdater);
    }

    @Override
    protected void onPause() {
        dateHandler.removeCallbacks(dateUpdater);
        media.stop();
        speedometer.stop();
        weather.stop();
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {

        super.onWindowFocusChanged(hasFocus);

        if (hasFocus) {
            androidx.core.view.WindowInsetsControllerCompat controller =
                    WindowCompat.getInsetsController(
                            getWindow(),
                            findViewById(R.id.dashboardRoot)
                    );

            controller.setSystemBarsBehavior(
                    androidx.core.view.WindowInsetsControllerCompat
                            .BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            );

            controller.hide(
                    WindowInsetsCompat.Type.systemBars()
            );
        }
    }

    @Override
    protected void onDestroy() {
        media.stop();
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

    private void showModule(String title, String description) {
        moduleTitle.setText(title);
        moduleDescription.setText(description);

        findViewById(R.id.homeSettingsButton).setVisibility(
                "Sistema".equals(title)
                        ? android.view.View.VISIBLE
                        : android.view.View.INVISIBLE
        );

        findViewById(R.id.navigationSettingsButton).setVisibility(
                "Sistema".equals(title)
                        ? android.view.View.VISIBLE
                        : android.view.View.INVISIBLE
        );

        findViewById(R.id.radioSettingsButton).setVisibility(
                "Sistema".equals(title)
                        ? android.view.View.VISIBLE
                        : android.view.View.GONE
        );

        switch (title) {
            case "Navegação":
                selectDock(R.id.navigationButton);
                break;
            case "Mídia":
                selectDock(R.id.mediaButton);
                break;
            case "Rádio":
                selectDock(R.id.radioButton);
                break;
            case "Sistema":
                selectDock(R.id.systemButton);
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
                R.id.radioButton,
                R.id.systemButton
        };

        for (int id : ids) {
            findViewById(id).setSelected(id == selectedId);
        }
    }
}
