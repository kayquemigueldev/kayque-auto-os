package dev.kayquemiguel.autoos;

import android.os.Bundle;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

public class MainActivity extends AppCompatActivity {

    private TextView moduleTitle;
    private TextView moduleDescription;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_main);

        moduleTitle = findViewById(R.id.moduleTitle);
        moduleDescription = findViewById(R.id.moduleDescription);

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

        findViewById(R.id.appsButton)
                .setOnClickListener(v -> startActivity(
                        new android.content.Intent(
                                this,
                                dev.kayquemiguel.autoos.ui.AppsActivity.class
                        )
                ));

        findViewById(R.id.navigationButton)
                .setOnClickListener(v -> showModule(
                        "Navegação",
                        "Integração GPS pendente."
                ));

        findViewById(R.id.mediaButton)
                .setOnClickListener(v -> showModule(
                        "Mídia",
                        "Controle de mídia pendente."
                ));

        findViewById(R.id.radioButton)
                .setOnClickListener(v -> showModule(
                        "Rádio",
                        "Integração com rádio pendente."
                ));

        findViewById(R.id.systemButton)
                .setOnClickListener(v -> showModule(
                        "Sistema",
                        "Kayque Auto OS v0.1"
                ));
    }

    private void showModule(String title, String description) {
        moduleTitle.setText(title);
        moduleDescription.setText(description);
    }
}
