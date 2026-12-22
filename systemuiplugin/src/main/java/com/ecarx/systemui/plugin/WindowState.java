package com.ecarx.systemui.plugin;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;

/** Immutable snapshot of the focused window reported by SystemUI's {@code GeelySystemUiBar.onWindowChange}. */
final class WindowState {
    /** OneOS OEM flag for white status bar icons even in day mode. */
    static final int FLAG_ONEOS_DARK_STATUS_BAR = 0x4000;

    final int displayId;
    final int systemUiVisibility;
    final String packageName;
    final String title;
    final int type;

    WindowState(int displayId, int systemUiVisibility, String packageName, String title, int type) {
        this.displayId = displayId;
        this.systemUiVisibility = systemUiVisibility;
        this.packageName = packageName == null ? "" : packageName;
        this.title = title == null ? "" : title;
        this.type = type;
    }

    static WindowState fromBundle(Bundle bundle) {
        if (bundle == null) {
            return new WindowState(0, 0, "", "", 0);
        }
        return new WindowState(
                bundle.getInt("displayId", 0),
                bundle.getInt("systemUiVisibility", 0),
                bundle.getString("packageName", ""),
                bundle.getString("title", ""),
                bundle.getInt("type", 0)
        );
    }

    /**
     * Resolves whether bar foreground icons should be dark (light bar style).
     * Mirrors OneOS {@code StatusBarView.onWindowChange} flag semantics:
     * 0x2000 -> light bar (dark icons), 0x4000 -> dark bar (light icons), otherwise follow night mode.
     */
    boolean isLightStyle(Context context) {
        if ((systemUiVisibility & View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR) != 0) {
            return true;
        }
        if ((systemUiVisibility & FLAG_ONEOS_DARK_STATUS_BAR) != 0) {
            return false;
        }
        if (context == null) return false;
        int uiMode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return uiMode != Configuration.UI_MODE_NIGHT_YES;
    }

    /**
     * Resolves whether the bottom navigation bar should use light styling.
     * Ignores {@link #FLAG_ONEOS_DARK_STATUS_BAR} (0x4000), which launchers set solely for white
     * top status bar icons over wallpaper, and instead follows {@code LIGHT_NAVIGATION_BAR},
     * {@code LIGHT_STATUS_BAR}, or the system day/night {@code uiMode}.
     */
    boolean isNavLightStyle(Context context) {
        if ((systemUiVisibility & View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR) != 0) {
            return true;
        }
        if ((systemUiVisibility & View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR) != 0) {
            return true;
        }
        if (context == null) return false;
        int uiMode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return uiMode != Configuration.UI_MODE_NIGHT_YES;
    }

    /** Returns true when the focused window explicitly requests hiding the status bar. */
    boolean isStatusBarHidden() {
        return (systemUiVisibility & View.SYSTEM_UI_FLAG_FULLSCREEN) != 0;
    }

    /** Returns true when the focused window explicitly requests hiding the navigation bar. */
    boolean isNavBarHidden() {
        return (systemUiVisibility & View.SYSTEM_UI_FLAG_HIDE_NAVIGATION) != 0;
    }

    /**
     * Returns true when the focused window is the launcher home desktop (not Settings / All Apps).
     */
    boolean isHomeScreen() {
        if ("com.geely.atlaslauncher".equals(packageName)) {
            return title.isEmpty()
                    || title.contains("HomeActivity")
                    || (!title.contains("SettingsActivity") && !title.contains("AllAppsActivity"));
        }
        return "com.android.launcher3".equals(packageName)
                || "com.geely.launcher".equals(packageName);
    }

    /**
     * Returns true for transient system overlays (StatusBar, NotificationShade peek on tap,
     * VolumeDialog, Toast, IME, or our own popups) that must not flip the bar theme into dark mode.
     */
    boolean isTransientSystemOverlay() {
        if (type >= WindowManager.LayoutParams.FIRST_SYSTEM_WINDOW) {
            return true;
        }
        if ("com.android.systemui".equals(packageName) || "com.ecarx.systemui.plugin".equals(packageName)) {
            return true;
        }
        return packageName.isEmpty() && systemUiVisibility == 0;
    }

    String summary() {
        return "display=" + displayId
                + " pkg=" + (packageName.isEmpty() ? "-" : packageName)
                + " title=" + (title.isEmpty() ? "-" : title)
                + " type=" + type
                + " vis=0x" + Integer.toHexString(systemUiVisibility);
    }
}
