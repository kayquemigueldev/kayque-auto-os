package dev.kayquemiguel.autoos.ui;

import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import dev.kayquemiguel.autoos.R;
import dev.kayquemiguel.autoos.domain.AppEntry;
import dev.kayquemiguel.autoos.infrastructure.AndroidAppCatalog;
import dev.kayquemiguel.autoos.infrastructure.DashboardPreferences;

import java.util.ArrayList;

public class AppsActivity extends AppCompatActivity {

    private AndroidAppCatalog catalog;
    private DashboardPreferences preferences;
    private ArrayAdapter<AppEntry> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_apps);

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.appsRoot),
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

        catalog = new AndroidAppCatalog(this);
        preferences = new DashboardPreferences(this);

        ListView list = findViewById(R.id.appsList);

        adapter = new ArrayAdapter<AppEntry>(
                this,
                R.layout.item_app,
                new ArrayList<>()
        ) {
            @Override
            public View getView(
                    int position,
                    View convertView,
                    ViewGroup parent
            ) {
                View row = convertView != null
                        ? convertView
                        : getLayoutInflater().inflate(
                                R.layout.item_app,
                                parent,
                                false
                        );

                AppEntry app = getItem(position);

                TextView name = row.findViewById(R.id.appName);
                ImageView icon = row.findViewById(R.id.appIcon);

                name.setText(app.getName());

                try {
                    icon.setImageDrawable(
                            getPackageManager().getActivityIcon(
                                    new ComponentName(
                                            app.getPackageName(),
                                            app.getActivityName()
                                    )
                            )
                    );
                } catch (PackageManager.NameNotFoundException e) {
                    icon.setImageDrawable(
                            getPackageManager().getDefaultActivityIcon()
                    );
                }

                return row;
            }
        };

        list.setAdapter(adapter);
        list.setEmptyView(findViewById(R.id.appsEmpty));

        list.setOnItemClickListener(
                (parent, view, position, id) -> {
                    AppEntry app = adapter.getItem(position);

                    if (app != null) {
                        launchApp(app);
                    }
                }
        );

        findViewById(R.id.backButton)
                .setOnClickListener(v -> finish());
    }

    @Override
    protected void onResume() {
        super.onResume();

        DashboardWindow.applyBrightness(this, preferences);
        adapter.clear();
        adapter.addAll(catalog.findLaunchableApps());
        adapter.notifyDataSetChanged();
    }

    private void launchApp(AppEntry app) {
        try {
            startActivity(catalog.createLaunchIntent(app));
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(
                    this,
                    "Não foi possível abrir " + app.getName(),
                    Toast.LENGTH_SHORT
            ).show();
        }
    }
}
