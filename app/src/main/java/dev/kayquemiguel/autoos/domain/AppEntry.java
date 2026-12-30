package dev.kayquemiguel.autoos.domain;

public final class AppEntry {

    private final String name;
    private final String packageName;
    private final String activityName;

    public AppEntry(
            String name,
            String packageName,
            String activityName
    ) {
        this.name = name;
        this.packageName = packageName;
        this.activityName = activityName;
    }

    public String getName() {
        return name;
    }

    public String getPackageName() {
        return packageName;
    }

    public String getActivityName() {
        return activityName;
    }
}
