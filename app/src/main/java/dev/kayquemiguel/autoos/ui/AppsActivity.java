package dev.kayquemiguel.autoos.ui;

import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.PopupMenu;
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
import dev.kayquemiguel.autoos.infrastructure.AppFavoritesPreferences;
import dev.kayquemiguel.autoos.infrastructure.AppLibraryPolicy;
import dev.kayquemiguel.autoos.infrastructure.DashboardPreferences;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

public class AppsActivity extends AppCompatActivity {
    private static final String STATE_FAVORITES_ONLY = "favorites_only";
    private static final String STATE_SEARCH = "search";
    private AndroidAppCatalog catalog;
    private DashboardPreferences preferences;
    private AppFavoritesPreferences library;
    private ArrayAdapter<AppEntry> adapter;
    private List<AppEntry> installed = Collections.emptyList();
    private Set<String> favorites = Collections.emptySet();
    private GridView grid;
    private EditText search;
    private TextView allButton, favoritesButton, orderButton, empty;
    private View clearSearch;
    private boolean favoritesOnly;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_apps);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.appsRoot), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            int padding = getResources().getDimensionPixelSize(R.dimen.dashboard_padding);
            view.setPadding(bars.left + padding, bars.top + padding,
                    bars.right + padding, Math.max(bars.bottom, ime.bottom) + padding);
            return insets;
        });

        catalog = new AndroidAppCatalog(this);
        preferences = new DashboardPreferences(this);
        library = new AppFavoritesPreferences(this);
        grid = findViewById(R.id.appsGrid);
        search = findViewById(R.id.appsSearch);
        allButton = findViewById(R.id.appsAll);
        favoritesButton = findViewById(R.id.appsFavorites);
        orderButton = findViewById(R.id.appsOrder);
        empty = findViewById(R.id.appsEmpty);
        clearSearch = findViewById(R.id.appsClearSearch);
        if (savedInstanceState != null) {
            favoritesOnly = savedInstanceState.getBoolean(STATE_FAVORITES_ONLY);
            search.setText(savedInstanceState.getString(STATE_SEARCH, ""));
        }

        adapter = new ArrayAdapter<AppEntry>(this, R.layout.item_app, new ArrayList<>()) {
            @Override public View getView(int position, View recycled, ViewGroup parent) {
                View card = recycled != null ? recycled
                        : getLayoutInflater().inflate(R.layout.item_app, parent, false);
                AppEntry app = getItem(position);
                if (app == null) return card;
                TextView name = card.findViewById(R.id.appName);
                ImageView icon = card.findViewById(R.id.appIcon);
                ImageButton star = card.findViewById(R.id.appFavoriteButton);
                View launch = card.findViewById(R.id.appLaunchButton);
                name.setText(app.getName());
                try {
                    icon.setImageDrawable(getPackageManager().getActivityIcon(
                            new ComponentName(app.getPackageName(), app.getActivityName())));
                } catch (PackageManager.NameNotFoundException | SecurityException e) {
                    icon.setImageDrawable(getPackageManager().getDefaultActivityIcon());
                }
                launch.setContentDescription("Abrir " + app.getName());
                launch.setOnClickListener(v -> launchApp(app));
                boolean pinned = favorites.contains(AppLibraryPolicy.key(app));
                star.setImageResource(pinned ? R.drawable.ic_app_favorite_on : R.drawable.ic_app_favorite_off);
                star.setSelected(pinned);
                star.setContentDescription((pinned ? "Remover dos favoritos: " : "Adicionar aos favoritos: ")
                        + app.getName());
                star.setOnClickListener(v -> {
                    library.setFavorite(app, !library.isFavorite(app));
                    refresh(false);
                });
                return card;
            }
        };
        grid.setAdapter(adapter);
        grid.setEmptyView(empty);
        grid.setOnItemClickListener((parent, view, position, id) -> {
            AppEntry app = adapter.getItem(position);
            if (app != null) launchApp(app);
        });

        allButton.setOnClickListener(v -> { favoritesOnly = false; refresh(true); });
        favoritesButton.setOnClickListener(v -> { favoritesOnly = true; refresh(true); });
        orderButton.setOnClickListener(this::showOrder);
        clearSearch.setOnClickListener(v -> search.setText(""));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { refresh(true); }
            @Override public void afterTextChanged(Editable s) {}
        });
        search.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH && action != EditorInfo.IME_ACTION_DONE) return false;
            InputMethodManager keyboard = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (keyboard != null) keyboard.hideSoftInputFromWindow(search.getWindowToken(), 0);
            search.clearFocus();
            return true;
        });
        findViewById(R.id.backButton).setOnClickListener(v -> finish());
    }

    @Override protected void onResume() {
        super.onResume();
        DashboardWindow.applyBrightness(this, preferences);
        installed = catalog.findLaunchableApps();
        refresh(false);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putBoolean(STATE_FAVORITES_ONLY, favoritesOnly);
        state.putString(STATE_SEARCH, search.getText().toString());
        super.onSaveInstanceState(state);
    }

    private void refresh(boolean firstPage) {
        favorites = library.getFavorites();
        String query = search.getText().toString();
        AppLibraryPolicy.Order order = library.getOrder();
        List<AppEntry> visible = AppLibraryPolicy.select(installed, favorites, query, favoritesOnly, order);
        adapter.setNotifyOnChange(false);
        adapter.clear();
        adapter.addAll(visible);
        adapter.notifyDataSetChanged();
        if (firstPage) grid.setSelection(0);

        allButton.setSelected(!favoritesOnly);
        favoritesButton.setSelected(favoritesOnly);
        clearSearch.setEnabled(!query.isEmpty());
        clearSearch.setAlpha(query.isEmpty() ? 0.4f : 1f);
        String orderLabel = order == AppLibraryPolicy.Order.NAME_ASC ? "A–Z"
                : order == AppLibraryPolicy.Order.NAME_DESC ? "Z–A" : "Favoritos";
        orderButton.setText(order == AppLibraryPolicy.Order.FAVORITES_FIRST ? "Ordem ▾" : orderLabel + " ▾");
        orderButton.setContentDescription("Ordenar: " + orderLabel);
        empty.setText(!query.trim().isEmpty() ? "Nenhum aplicativo encontrado."
                : favoritesOnly ? "Nenhum favorito. Toque na estrela de um aplicativo em Todos."
                : "Nenhum aplicativo disponível.");
    }

    private void showOrder(View anchor) {
        PopupMenu menu = new PopupMenu(new ContextThemeWrapper(this, R.style.Theme_KayqueAutoOS_Settings), anchor);
        String[] labels = {"Favoritos primeiro", "Nome: A–Z", "Nome: Z–A"};
        AppLibraryPolicy.Order[] orders = AppLibraryPolicy.Order.values();
        for (int i = 0; i < orders.length; i++) {
            menu.getMenu().add(1, i + 1, i, labels[i]).setCheckable(true)
                    .setChecked(library.getOrder() == orders[i]);
        }
        menu.getMenu().setGroupCheckable(1, true, true);
        menu.setOnMenuItemClickListener(item -> {
            int index = item.getItemId() - 1;
            if (index < 0 || index >= orders.length) return false;
            library.setOrder(orders[index]);
            refresh(true);
            return true;
        });
        menu.show();
    }

    private void launchApp(AppEntry app) {
        try {
            startActivity(catalog.createLaunchIntent(app));
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "Não foi possível abrir " + app.getName(), Toast.LENGTH_SHORT).show();
            installed = catalog.findLaunchableApps();
            refresh(false);
        }
    }
}
