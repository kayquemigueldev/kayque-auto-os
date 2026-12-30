package dev.kayquemiguel.autoos.infrastructure;

import android.content.Context;
import android.content.Intent;

import dev.kayquemiguel.autoos.domain.AppEntry;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Discovers launchable radio apps, not hardware or FM capabilities. */
public final class RadioCatalog {
    private static final Pattern RADIO_HINT = Pattern.compile(
            "(^|[^a-z0-9])(radio|fm|fmradio|fmtuner|tuner)([^a-z0-9]|$)");

    private final AndroidAppCatalog apps;

    public RadioCatalog(Context context) {
        apps = new AndroidAppCatalog(context);
    }

    public List<AppEntry> findInstalled() {
        return apps.findLaunchableApps();
    }

    public Intent createLaunchIntent(AppEntry entry) {
        return apps.createLaunchIntent(entry);
    }

    public static List<AppEntry> suggestCandidates(List<AppEntry> entries) {
        List<AppEntry> result = new ArrayList<>();
        for (AppEntry entry : entries) {
            if (matches(entry.getName()) || matches(entry.getPackageName())
                    || matches(entry.getActivityName())) {
                result.add(entry);
            }
        }
        return Collections.unmodifiableList(result);
    }

    private static boolean matches(String text) {
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("([A-Z]+)([A-Z][a-z])", "$1 $2")
                .replaceAll("([a-z0-9])([A-Z])", "$1 $2")
                .toLowerCase(Locale.ROOT);
        return RADIO_HINT.matcher(normalized).find();
    }
}
