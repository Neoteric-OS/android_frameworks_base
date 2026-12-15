package com.android.internal.util.neoteric;

import android.content.ContentResolver;
import android.content.Context;
import android.os.SystemProperties;
import android.provider.Settings;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public class HideAppListUtils {
    enum Action {
        ADD,
        REMOVE,
        SET
    }

    // Guards against re-entrant getApps() recursion via ContentResolver causing StackOverflowError on system_server restart.
    private static final ThreadLocal<Boolean> IN_GET_APPS = new ThreadLocal<>();

    private static boolean isBootCompleted() {
        return SystemProperties.getBoolean("sys.boot_completed", false);
    }

    public static boolean shouldHideAppList(Context context, String packageName) {
        return shouldHideAppList(context.getContentResolver(), packageName);
    }

    public static boolean shouldHideAppList(ContentResolver cr, String packageName) {
        if (cr == null || packageName == null || !isBootCompleted()) {
            return false;
        }

        Set<String> apps = getApps(cr);
        if (apps.isEmpty()) {
            return false;
        }

        return apps.contains(packageName);
    }

    public static Set<String> getApps(Context context) {
        if (context == null) {
            return new HashSet<>();
        }

        return getApps(context.getContentResolver());
    }

    public static Set<String> getApps(ContentResolver cr) {
        if (cr == null) {
            return new HashSet<>();
        }

        if (Boolean.TRUE.equals(IN_GET_APPS.get())) {
            return new HashSet<>();
        }

        IN_GET_APPS.set(Boolean.TRUE);
        try {
            String apps = "";
            try {
                apps = Settings.Secure.getString(cr, Settings.Secure.HIDE_APPLIST);
            } catch (IllegalStateException | NullPointerException | SecurityException e) {
                // Return empty to retry later when SettingsProvider or caller AMS state isn't ready yet.
                return new HashSet<>();
            }

            Set<String> result = new HashSet<>();
            if (apps != null && !apps.isEmpty() && !apps.equals(",")) {
                result.addAll(Arrays.asList(apps.split(",")));
            }
            return result;
        } finally {
            IN_GET_APPS.remove();
        }
    }

    private static void putAppsForUser(
            Context context, String packageName, int userId, Action action) {
        if (context == null || userId < 0) {
            return;
        }

        final Set<String> apps = getApps(context);
        switch (action) {
            case ADD:
                apps.add(packageName);
                break;
            case REMOVE:
                apps.remove(packageName);
                break;
            case SET:
                // Don't change
                break;
        }

        Settings.Secure.putStringForUser(
                context.getContentResolver(),
                Settings.Secure.HIDE_APPLIST,
                String.join(",", apps),
                userId);
    }

    public void addApp(Context mContext, String packageName, int userId) {
        if (mContext == null || packageName == null || userId < 0) {
            return;
        }

        putAppsForUser(mContext, packageName, userId, Action.ADD);
    }

    public void removeApp(Context mContext, String packageName, int userId) {
        if (mContext == null || packageName == null || userId < 0) {
            return;
        }

        putAppsForUser(mContext, packageName, userId, Action.REMOVE);
    }

    public void setApps(Context mContext, int userId) {
        if (mContext == null || userId < 0) {
            return;
        }

        putAppsForUser(mContext, null, userId, Action.SET);
    }
}
