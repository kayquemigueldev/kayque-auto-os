package dev.kayquemiguel.autoos.infrastructure;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;

import dev.kayquemiguel.autoos.domain.AppEntry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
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
        Set<String> geoHandlers = new HashSet<>();
        for (ResolveInfo result : packages.queryIntentActivities(
                geoQuery, PackageManager.MATCH_DEFAULT_ONLY)) {
            if (result.activityInfo != null) {
                geoHandlers.add(result.activityInfo.packageName);
            }
        }
        return selectCandidates(apps.findLaunchableApps(), geoHandlers);
    }

    public static List<AppEntry> selectCandidates(List<AppEntry> launchable, Set<String> geoHandlers) {
        List<AppEntry> result = new ArrayList<>();
        Set<String> seenPackages = new HashSet<>();
        for (AppEntry app : launchable) {
            String name = app.getPackageName();
            boolean known = "com.google.android.apps.maps".equals(name)
                    || "com.waze".equals(name);
            if ((known || geoHandlers.contains(name)) && seenPackages.add(name)) {
                result.add(app);
            }
        }
        return Collections.unmodifiableList(result);
    }

    public Intent createLaunchIntent(AppEntry app) {
        // Resume/open the navigation app itself, not an invented destination.
        return apps.createLaunchIntent(app);
    }
}
