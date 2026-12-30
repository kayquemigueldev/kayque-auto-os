package dev.kayquemiguel.autoos.infrastructure;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;

import dev.kayquemiguel.autoos.domain.AppEntry;

import java.util.List;

public final class RadioPreferences {
    private static final String KEY = "preferred_component";
    private final SharedPreferences preferences;

    public RadioPreferences(Context context) {
        preferences = context.getSharedPreferences("radio_preferences", Context.MODE_PRIVATE);
    }

    public String getPreferredComponent() {
        return preferences.getString(KEY, null);
    }

    public void save(AppEntry app) {
        saveComponent(componentKey(app));
    }

    public void saveComponent(String component) {
        preferences.edit().putString(KEY, component).apply();
    }

    public void clear() {
        preferences.edit().remove(KEY).apply();
    }

    public AppEntry findPreferred(List<AppEntry> entries) {
        String stored = getPreferredComponent();
        if (stored == null) return null;
        for (AppEntry entry : entries) {
            if (stored.equals(componentKey(entry))) return entry;
        }
        return null;
    }

    public static String componentKey(AppEntry app) {
        return new ComponentName(app.getPackageName(), app.getActivityName()).flattenToString();
    }
}
