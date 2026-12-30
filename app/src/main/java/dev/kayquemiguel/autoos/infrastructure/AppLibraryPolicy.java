package dev.kayquemiguel.autoos.infrastructure;

import dev.kayquemiguel.autoos.domain.AppEntry;
import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Pure selection and sorting; only the launchable catalog supplies entries. */
public final class AppLibraryPolicy {
    public enum Order { FAVORITES_FIRST, NAME_ASC, NAME_DESC }

    private AppLibraryPolicy() {}

    public static String key(AppEntry app) {
        return app.getPackageName() + "/" + app.getActivityName();
    }

    private static String searchable(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT).trim();
    }

    public static List<AppEntry> select(List<AppEntry> installed, Set<String> favorites,
                                        String query, boolean favoritesOnly, Order order) {
        String term = searchable(query);
        List<AppEntry> result = new ArrayList<>();
        for (AppEntry app : installed) {
            if ((!favoritesOnly || favorites.contains(key(app)))
                    && searchable(app.getName()).contains(term)) result.add(app);
        }
        Collator collator = Collator.getInstance();
        collator.setStrength(Collator.PRIMARY);
        Collections.sort(result, (a, b) -> {
            if (order == Order.FAVORITES_FIRST) {
                int group = Boolean.compare(favorites.contains(key(b)), favorites.contains(key(a)));
                if (group != 0) return group;
            }
            int name = order == Order.NAME_DESC
                    ? collator.compare(b.getName(), a.getName())
                    : collator.compare(a.getName(), b.getName());
            return name != 0 ? name : key(a).compareTo(key(b));
        });
        return result;
    }
}
