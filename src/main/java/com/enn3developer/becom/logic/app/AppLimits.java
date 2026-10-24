package com.enn3developer.becom.logic.app;

import com.enn3developer.becom.logic.Tunables;

/**
 * How much apps may take, from the server's config: apps per phone, a package's size and files, the phone's disk the
 * installed apps share with their files, what a mod's app weighs on it, and the App Store's room in all and per
 * author. The hard ceilings ({@link #MAX_APPS_PER_PHONE}, {@link AppManifest#MAX_SOURCE}, {@link #MAX_FILES}) bound
 * what any config can ask for, and what's already saved is never cut down to a lower limit.
 */
public record AppLimits(int appsPerPhone, int sourceBytes, int files, long storageBytes, int javaAppBytes,
    int storeApps, int storeAppsPerAuthor) {

    /** What a phone's screen can list. */
    public static final int MAX_APPS_PER_PHONE = 64;
    public static final int MAX_FILES = 128;

    public static final AppLimits DEFAULTS = of(Tunables.defaults());

    public static AppLimits of(Tunables t) {
        return new AppLimits(
            Math.min(t.appsPerPhone(), MAX_APPS_PER_PHONE),
            Math.min(t.appSourceKB() * 1024, AppManifest.MAX_SOURCE),
            Math.min(t.appFiles(), MAX_FILES),
            (long) t.phoneStorageKB() * 1024,
            t.javaAppKB() * 1024,
            t.storeApps(),
            t.storeAppsPerAuthor());
    }

    /** Null when a package fits, else why not. */
    public String misfit(AppPackage pkg) {
        if (pkg.files()
            .size() > files)
            return "too many files: " + pkg.files()
                .size() + " of at most " + files;
        if (pkg.size() > sourceBytes) return "too big: " + pkg.size() + " bytes of at most " + sourceBytes;
        return null;
    }
}
