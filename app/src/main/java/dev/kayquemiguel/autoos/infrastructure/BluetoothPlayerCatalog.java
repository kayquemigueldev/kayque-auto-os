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

/** Suggestions based on launchable components. Names are not proof of Bluetooth support. */
public final class BluetoothPlayerCatalog {
    private static final Pattern HINT = Pattern.compile(
            "(^|[^a-z0-9])(bluetooth|blue tooth|bt|btmusic|btaudio|btplayer|a2dp|btav|btsink|bluetoothmusic)([^a-z0-9]|$)");
    private final AndroidAppCatalog apps;

    public BluetoothPlayerCatalog(Context context) { apps = new AndroidAppCatalog(context); }
    public List<AppEntry> findInstalled() { return apps.findLaunchableApps(); }
    public Intent createLaunchIntent(AppEntry app) { return apps.createLaunchIntent(app); }

    /** Exact launcher component observed on the FF-5000/ac8227l pilot. */
    public static AppEntry knownPilotPlayer(List<AppEntry> entries) {
        for (AppEntry entry : entries) {
            if ("com.ts.MainUI".equals(entry.getPackageName())
                    && "com.ts.bt.BtConnectActivity".equals(entry.getActivityName())) return entry;
        }
        return null;
    }

    public static List<AppEntry> suggestCandidates(List<AppEntry> entries) {
        List<AppEntry> result = new ArrayList<>();
        for (AppEntry entry : entries) {
            if (matches(entry.getName()) || matches(entry.getPackageName()) || matches(entry.getActivityName()))
                result.add(entry);
        }
        return Collections.unmodifiableList(result);
    }

    private static boolean matches(String value) {
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("([A-Z]+)([A-Z][a-z])", "$1 $2")
                .replaceAll("([a-z0-9])([A-Z])", "$1 $2").toLowerCase(Locale.ROOT);
        return HINT.matcher(normalized).find();
    }
}
