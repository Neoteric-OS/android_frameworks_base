package com.android.internal.util.neoteric;

import android.content.ContentResolver;
import android.content.Context;
import android.provider.Settings;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public class HideDeveloperStatusUtils {
    private static final Set<String> settingsToHide =
        new HashSet<>(
            Arrays.asList(
                Settings.Global.ADB_ENABLED,
                Settings.Global.ADB_WIFI_ENABLED,
                Settings.Global.DEVELOPMENT_SETTINGS_ENABLED
            ));

    enum Action {
        ADD,
        REMOVE,
        SET
    }

    public static boolean isSettingToHide(String name) {
        return name != null && settingsToHide.contains(name);
    }

    public static boolean shouldHideDevStatus(
            ContentResolver cr, String packageName, String name) {
        if (cr == null || packageName == null || !isSettingToHide(name)) {
            return false;
        }

        return shouldHideDevStatus(packageName, name, getAppsValue(cr));
    }

    public static boolean shouldHideDevStatus(
            String packageName, String name, String apps) {
        if (packageName == null || !isSettingToHide(name)) {
            return false;
        }

        return parseApps(apps).contains(packageName);
    }

    private static String getAppsValue(ContentResolver cr) {
        if (cr == null) {
            return null;
        }

        return Settings.Secure.getString(cr, Settings.Secure.HIDE_DEVELOPER_STATUS);
    }

    private static Set<String> parseApps(String apps) {
        if (apps != null && !apps.isEmpty() && !apps.equals(",")) {
            return new HashSet<>(Arrays.asList(apps.split(",")));
        }

        return new HashSet<>();
    }

    private static Set<String> getApps(Context context) {
        if (context == null) {
            return new HashSet<>();
        }

        return getApps(context.getContentResolver());
    }

    private static Set<String> getApps(ContentResolver cr) {
        return parseApps(getAppsValue(cr));
    }

    private static void putAppsForUser(
            Context context, String packageName,
            int userId, Action action) {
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

        Settings.Secure.putStringForUser(context.getContentResolver(),
                Settings.Secure.HIDE_DEVELOPER_STATUS, String.join(",", apps), userId);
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
