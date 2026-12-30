package dev.kayquemiguel.autoos.infrastructure;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import dev.kayquemiguel.autoos.domain.AppEntry;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class AndroidAppCatalog {

    private final PackageManager packageManager;
    private final String ownPackage;

    public AndroidAppCatalog(Context context) {
        this.packageManager = context.getPackageManager();
        this.ownPackage = context.getPackageName();
    }

    public List<AppEntry> findLaunchableApps() {

        Intent query = new Intent(Intent.ACTION_MAIN);
        query.addCategory(Intent.CATEGORY_LAUNCHER);

        List<ResolveInfo> results =
                packageManager.queryIntentActivities(query, 0);

        List<AppEntry> apps = new ArrayList<>();
        Set<ComponentName> seen = new HashSet<>();

        for (ResolveInfo result : results) {

            if (result.activityInfo == null) {
                continue;
            }

            String packageName = result.activityInfo.packageName;
            String activityName = result.activityInfo.name;

            if (ownPackage.equals(packageName)) {
                continue;
            }

            ComponentName component = new ComponentName(
                    packageName,
                    activityName
            );

            if (!seen.add(component)) {
                continue;
            }

            CharSequence label =
                    result.loadLabel(packageManager);

            apps.add(new AppEntry(
                    label != null
                            ? label.toString()
                            : packageName,
                    packageName,
                    activityName
            ));
        }

        Collator collator = Collator.getInstance();

        Collections.sort(apps, (left, right) ->
                collator.compare(
                        left.getName(),
                        right.getName()
                )
        );

        return Collections.unmodifiableList(apps);
    }

    public Intent createLaunchIntent(AppEntry app) {
        Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);

        intent.setComponent(new ComponentName(
                app.getPackageName(),
                app.getActivityName()
        ));


        intent.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        );

        return intent;
    }
}
