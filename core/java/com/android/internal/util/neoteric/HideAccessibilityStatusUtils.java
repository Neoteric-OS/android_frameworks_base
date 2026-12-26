package com.android.internal.util.neoteric;

import android.content.ContentResolver;
import android.content.Context;
import android.provider.Settings;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public class HideAccessibilityStatusUtils {
    private static final Set<String> settingsToHide =
        new HashSet<>(
            Arrays.asList(
                Settings.Secure.ACCESSIBILITY_ENABLED,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                Settings.Secure.TOUCH_EXPLORATION_ENABLED,
                Settings.Secure.TOUCH_EXPLORATION_GRANTED_ACCESSIBILITY_SERVICES,
                Settings.Secure.ENABLED_ACCESSIBILITY_AUDIO_DESCRIPTION_BY_DEFAULT,
                Settings.Secure.ACCESSIBILITY_SHORTCUT_ON_LOCK_SCREEN,
                Settings.Secure.ACCESSIBILITY_SHORTCUT_TARGET_SERVICE,
                Settings.Secure.ACCESSIBILITY_BUTTON_TARGET_COMPONENT,
                Settings.Secure.ACCESSIBILITY_BUTTON_TARGETS,
                Settings.Secure.ACCESSIBILITY_GESTURE_TARGETS,
                Settings.Secure.ACCESSIBILITY_QS_TARGETS,
                Settings.Secure.ACCESSIBILITY_KEY_GESTURE_TARGETS,
                Settings.Secure.ACCESSIBILITY_TOP_ROW_KEY_TARGETS,
                Settings.Secure.ACCESSIBILITY_QUICK_ACCESS_TARGETS,
                Settings.Secure.ACCESSIBILITY_SHORTCUT_TARGET_MAGNIFICATION_CONTROLLER,
                Settings.Secure.WEAR_TALKBACK_ENABLED,
                Settings.Secure.ACCESSIBILITY_SPEAK_PASSWORD,
                Settings.Secure.ACCESSIBILITY_HIGH_TEXT_CONTRAST_ENABLED,
                Settings.Secure.ACCESSIBILITY_MAGNIFICATION_MODE,
                Settings.Secure.ACCESSIBILITY_MAGNIFICATION_ALWAYS_ON_ENABLED,
                Settings.Secure.ACCESSIBILITY_DISPLAY_MAGNIFICATION_ENABLED,
                Settings.Secure.ACCESSIBILITY_DISPLAY_MAGNIFICATION_NAVBAR_ENABLED,
                Settings.Secure.ACCESSIBILITY_DISPLAY_INVERSION_ENABLED,
                Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER_ENABLED,
                Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER,
                Settings.Secure.ACCESSIBILITY_CAPTIONING_ENABLED,
                Settings.Secure.ACCESSIBILITY_AUTOCLICK_ENABLED,
                Settings.Secure.ACCESSIBILITY_LARGE_POINTER_ICON,
                Settings.Secure.ACCESSIBILITY_MOUSE_KEYS_ENABLED,
                Settings.Secure.ACCESSIBILITY_FORCE_INVERT_COLOR_ENABLED
            ));

    // Settings whose string value should appear absent instead of "0" when hidden.
    private static final Set<String> nullStringSettings =
        new HashSet<>(
            Arrays.asList(
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                Settings.Secure.TOUCH_EXPLORATION_GRANTED_ACCESSIBILITY_SERVICES,
                Settings.Secure.ACCESSIBILITY_SHORTCUT_TARGET_SERVICE,
                Settings.Secure.ACCESSIBILITY_BUTTON_TARGET_COMPONENT,
                Settings.Secure.ACCESSIBILITY_BUTTON_TARGETS,
                Settings.Secure.ACCESSIBILITY_GESTURE_TARGETS,
                Settings.Secure.ACCESSIBILITY_QS_TARGETS,
                Settings.Secure.ACCESSIBILITY_KEY_GESTURE_TARGETS,
                Settings.Secure.ACCESSIBILITY_TOP_ROW_KEY_TARGETS,
                Settings.Secure.ACCESSIBILITY_QUICK_ACCESS_TARGETS,
                Settings.Secure.ACCESSIBILITY_SHORTCUT_TARGET_MAGNIFICATION_CONTROLLER
            ));

    enum Action {
        ADD,
        REMOVE,
        SET
    }

    public static boolean isSettingToHide(String name) {
        return name != null && settingsToHide.contains(name);
    }

    public static String getHiddenValue(String name) {
        return nullStringSettings.contains(name) ? null : "0";
    }

    public static boolean shouldHideAccessibilityStatus(
            ContentResolver cr, String packageName, String name) {
        if (cr == null || packageName == null || !isSettingToHide(name)) {
            return false;
        }

        return shouldHideAccessibilityStatus(packageName, name, getAppsValue(cr));
    }

    public static boolean shouldHideAccessibilityStatus(
            String packageName, String name, String apps) {
        if (packageName == null || !isSettingToHide(name)) {
            return false;
        }

        return parseApps(apps).contains(packageName);
    }

    public static boolean shouldHideAccessibilityStatus(
            ContentResolver cr, String packageName) {
        if (cr == null || packageName == null) {
            return false;
        }

        return parseApps(getAppsValue(cr)).contains(packageName);
    }

    private static String getAppsValue(ContentResolver cr) {
        if (cr == null) {
            return null;
        }

        try {
            return Settings.Secure.getString(cr, Settings.Secure.HIDE_ACCESSIBILITY_STATUS);
        } catch (IllegalStateException | NullPointerException | SecurityException e) {
            return null;
        }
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
                Settings.Secure.HIDE_ACCESSIBILITY_STATUS, String.join(",", apps), userId);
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
