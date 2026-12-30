package dev.kayquemiguel.autoos.infrastructure;

import android.content.Context;
import android.content.SharedPreferences;
import dev.kayquemiguel.autoos.domain.AppEntry;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Local preferences: component identities and chosen ordering. */
public final class AppFavoritesPreferences {
    public static final String FILE_NAME = "app_library_preferences";
    private static final String FAVORITES = "favorites";
    private static final String ORDER = "order";
    private final SharedPreferences preferences;

    public AppFavoritesPreferences(Context context) {
        this(context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE));
    }
    public AppFavoritesPreferences(SharedPreferences preferences) {
        this.preferences = preferences;
    }
    public Set<String> getFavorites() {
        return new HashSet<>(preferences.getStringSet(FAVORITES, Collections.emptySet()));
    }
    public boolean isFavorite(AppEntry app) {
        return getFavorites().contains(AppLibraryPolicy.key(app));
    }
    public void setFavorite(AppEntry app, boolean favorite) {
        Set<String> entries = getFavorites();
        if (favorite) entries.add(AppLibraryPolicy.key(app));
        else entries.remove(AppLibraryPolicy.key(app));
        preferences.edit().putStringSet(FAVORITES, entries).apply();
    }
    public AppLibraryPolicy.Order getOrder() {
        String value = preferences.getString(ORDER, AppLibraryPolicy.Order.FAVORITES_FIRST.name());
        try {
            return AppLibraryPolicy.Order.valueOf(value);
        } catch (IllegalArgumentException | NullPointerException ignored) {
            return AppLibraryPolicy.Order.FAVORITES_FIRST;
        }
    }
    public void setOrder(AppLibraryPolicy.Order order) {
        preferences.edit().putString(ORDER, order.name()).apply();
    }
}
