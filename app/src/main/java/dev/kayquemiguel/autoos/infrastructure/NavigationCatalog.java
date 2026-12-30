package dev.kayquemiguel.autoos.infrastructure;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;

import dev.kayquemiguel.autoos.domain.AppEntry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Set;

public final class NavigationCatalog {

    private final AndroidAppCatalog apps;
    private final PackageManager packages;

    public NavigationCatalog(Context context) {
        apps = new AndroidAppCatalog(context);
        packages = context.getPackageManager();
    }

    public List<AppEntry> findInstalled() {
        // Only discover compatible packages. Never launch this placeholder URI.
        Intent geoQuery = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0"));
        Set<ComponentName> geoHandlers = new HashSet<>();
        for (ResolveInfo result : packages.queryIntentActivities(
                geoQuery, PackageManager.MATCH_DEFAULT_ONLY)) {
            if (result.activityInfo != null) {
                geoHandlers.add(new ComponentName(result.activityInfo.packageName, result.activityInfo.name));
            }
        }
        return selectCandidates(apps.findLaunchableApps(), geoHandlers);
    }

    public static List<AppEntry> selectCandidates(List<AppEntry> launchable, Set<ComponentName> geoHandlers) {
        Set<String> geoPackages = new HashSet<>();
        for (ComponentName component : geoHandlers) geoPackages.add(component.getPackageName());
        Map<String, Integer> launcherCounts = new HashMap<>();
        Set<String> exactPackages = new HashSet<>();
        for (AppEntry app : launchable) {
            String pkg = app.getPackageName();
            Integer count = launcherCounts.get(pkg);
            launcherCounts.put(pkg, count == null ? 1 : count + 1);
            if (geoHandlers.contains(component(app))) exactPackages.add(pkg);
        }

        List<AppEntry> result = new ArrayList<>();
        Set<String> seenPackages = new HashSet<>();
        for (AppEntry app : launchable) {
            String pkg = app.getPackageName();
            boolean known = "com.google.android.apps.maps".equals(pkg) || "com.waze".equals(pkg);
            boolean eligible;
            if (exactPackages.contains(pkg)) {
                // A shared package may also expose Bluetooth, radio and settings launcher activities.
                eligible = geoHandlers.contains(component(app));
            } else {
                // Deep links often use a different activity from the front door. Only use the
                // package fallback if that front door is unambiguous, except known navigation apps.
                eligible = known || (geoPackages.contains(pkg) && launcherCounts.get(pkg) == 1);
            }
            if (eligible && seenPackages.add(pkg)) result.add(app);
        }
        return Collections.unmodifiableList(result);
    }

    private static ComponentName component(AppEntry app) {
        return new ComponentName(app.getPackageName(), app.getActivityName());
    }

    public Intent createLaunchIntent(AppEntry app) {
        // Resume/open the navigation app itself, not an invented destination.
        return apps.createLaunchIntent(app);
    }
}
