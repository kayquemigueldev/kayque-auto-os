package dev.kayquemiguel.autoos.infrastructure;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import dev.kayquemiguel.autoos.domain.AppEntry;
import java.util.List;

/** Launcher choice, session selection and transport compatibility are independent. */
public final class MediaSourcePreferences {
    private final SharedPreferences storage;

    public MediaSourcePreferences(Context context) {
        this(context.getSharedPreferences("media_source_preferences", Context.MODE_PRIVATE));
    }
    public MediaSourcePreferences(SharedPreferences storage) { this.storage = storage; }

    public String getPlayerComponent() { return storage.getString("player_component", null); }
    public void savePlayer(AppEntry app) {
        storage.edit().putString("player_component", componentKey(app)).apply();
    }
    public void clearPlayer() { storage.edit().remove("player_component").apply(); }

    public AppEntry findPlayer(List<AppEntry> apps) {
        String stored = getPlayerComponent();
        if (stored != null) for (AppEntry app : apps) {
            if (stored.equals(componentKey(app))) return app;
        }
        return null;
    }

    public static String componentKey(AppEntry app) {
        return new ComponentName(app.getPackageName(), app.getActivityName()).flattenToString();
    }

    /** Null means automatic. A missing preferred package must not silently redirect commands. */
    public String getSourcePackage() { return storage.getString("source_package", null); }
    public void setSourcePackage(String packageName) {
        storage.edit().putString("source_package", packageName).apply();
    }

    public boolean usesKeys(String packageName) {
        return packageName != null && storage.getBoolean("keys:" + packageName, false);
    }
    public void setUsesKeys(String packageName, boolean enabled) {
        if (packageName != null) storage.edit().putBoolean("keys:" + packageName, enabled).apply();
    }
}
