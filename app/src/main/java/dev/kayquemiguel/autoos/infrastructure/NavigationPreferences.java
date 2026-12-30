package dev.kayquemiguel.autoos.infrastructure;

import android.content.Context;
import android.content.SharedPreferences;

import dev.kayquemiguel.autoos.domain.AppEntry;

import java.util.List;

public final class NavigationPreferences {

    private static final String PREFERRED_PACKAGE = "preferred_package";
    private final SharedPreferences preferences;

    public NavigationPreferences(Context context) {
        this(context.getSharedPreferences("navigation_preferences", Context.MODE_PRIVATE));
    }

    public NavigationPreferences(SharedPreferences preferences) {
        this.preferences = preferences;
    }

    public String getPreferredPackage() {
        return preferences.getString(PREFERRED_PACKAGE, null);
    }

    public void save(String packageName) {
        if (packageName == null || packageName.trim().isEmpty()) {
            throw new IllegalArgumentException("Empty navigation package");
        }
        preferences.edit().putString(PREFERRED_PACKAGE, packageName).apply();
    }

    public void clear() {
        preferences.edit().remove(PREFERRED_PACKAGE).apply();
    }

    public AppEntry findPreferred(List<AppEntry> candidates) {
        String preferred = getPreferredPackage();
        if (preferred == null) return null;
        for (AppEntry candidate : candidates) {
            if (preferred.equals(candidate.getPackageName())) return candidate;
        }
        return null;
    }
}
