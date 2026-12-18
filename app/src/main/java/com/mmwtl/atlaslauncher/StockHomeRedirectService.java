package com.mmwtl.atlaslauncher;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.ActivityOptions;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.SystemClock;
import android.util.SparseArray;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.List;

/**
 * The OneOS climate panel opens com.android.launcher3/.Launcher explicitly instead of the current HOME, both for
 * Home and for All apps; only an intent extra tells them apart. This service opens AtlasLauncher right on the click
 * of the panel's Home or All apps button, so Launcher3 is not shown, and as a fallback returns to AtlasLauncher
 * when the Launcher3 window appears. All apps opens the catalog directly when Atlas is not the default HOME or
 * Launcher3 stays on the hidden display where HOME preloads it. Its config limits events
 * to Launcher3 and the SystemUI plugin, and it requests only the event types of the features enabled in
 * AtlasLauncher settings, so with both off the system sends it nothing.
 */
public final class StockHomeRedirectService extends AccessibilityService {
    static final String ENABLED = "stock_home_redirect";
    static final String ALL_APPS_ENABLED = "stock_all_apps_redirect";
    static final String WARNING_DISMISSED = "stock_redirect_warning_dismissed";
    static Runnable onConnected;
    static final String EXTRA_OPEN_ALL_APPS = "open_all_apps";
    static final String EXTRA_PANEL_HOME = "panel_home";
    private static final String STOCK_PACKAGE = "com.android.launcher3";
    private static final String STOCK_LAUNCHER = STOCK_PACKAGE + ".Launcher";
    // On 2026 OneOS firmware the bottom dock lives in com.geely.dockbar and launches Launcher3 with
    // setLaunchDisplayId(0), pulling it back onto the main screen even if preloaded on a hidden display.
    // When the dock is pulled up from hidden/transient mode, Android 11 may not deliver TYPE_VIEW_CLICKED
    // with a valid source node, so we also listen to the dock's DOCK_CLICK_EVENT broadcast.
    static final String DOCKBAR_PACKAGE = "com.geely.dockbar";
    private static final String ACTION_DOCK_CLICK = "com.geely.systemui.DOCK_CLICK_EVENT";
    private static final String EXTRA_DOCK_PACKAGE = "package";
    private static final String EXTRA_DOCK_DISPLAY_ID = "displayId";
    private static final String EXTRA_DOCK_SCREEN_ID = "screenId";
    private static final int SCREEN_ID_HOME = 0;
    private static final int SCREEN_ID_ALL_APPS = 2;
    private static final long PANEL_CLICK_DEDUP_MS = 300;
    // The plugin pins its All apps item first in this list and does not let the user move it.
    private static final String PANEL_SUB_LIST = ":id/rv_nav_sub";
    // Home is the first, fixed item of this list (dock_main, item_position 0).
    private static final String PANEL_MAIN_LIST = ":id/rv_nav_main";
    private static final long ALL_APPS_CLICK_TIMEOUT_MS = 2000;
    // Set before AtlasLauncher opens the stock launcher on purpose.
    static volatile long allowStockLauncherUntil;
    private long allAppsOpenedAt;
    private long lastPanelClickAt;
    private boolean lastPanelClickAllApps;
    private boolean dockClickRegistered;
    private boolean pausedForBars;
    private final SystemUiBarsController.Listener barsListener = snapshot -> {
        if (pausedForBars == snapshot.customActive) return;
        pausedForBars = snapshot.customActive;
        applyEnabled(getSharedPreferences(HomeActivity.PREFS, MODE_PRIVATE));
    };
    // Cached so panel Home clicks do not wait on a PackageManager IPC before racing Launcher3.
    private boolean isDefaultHome;

    private final BroadcastReceiver dockClickReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (pausedForBars || intent == null || !ACTION_DOCK_CLICK.equals(intent.getAction())) return;
            if (!STOCK_PACKAGE.equals(intent.getStringExtra(EXTRA_DOCK_PACKAGE))) return;
            if (intent.getIntExtra(EXTRA_DOCK_DISPLAY_ID, Display.DEFAULT_DISPLAY) != Display.DEFAULT_DISPLAY) return;
            int screenId = intent.getIntExtra(EXTRA_DOCK_SCREEN_ID, -1);
            boolean allApps = screenId == SCREEN_ID_ALL_APPS;
            if (!allApps && screenId != SCREEN_ID_HOME) return;
            long now = SystemClock.elapsedRealtime();
            if (now - lastPanelClickAt < PANEL_CLICK_DEDUP_MS && lastPanelClickAllApps == allApps) return;
            SharedPreferences prefs = getSharedPreferences(HomeActivity.PREFS, MODE_PRIVATE);
            if (allApps && prefs.getBoolean(ALL_APPS_ENABLED, false)) {
                lastPanelClickAt = now;
                lastPanelClickAllApps = true;
                allAppsOpenedAt = now;
                openPanelAction(true, false, false, false);
            } else if (!allApps && prefs.getBoolean(ENABLED, false)) {
                lastPanelClickAt = now;
                lastPanelClickAllApps = false;
                openPanelAction(false, true, false, false);
            }
        }
    };

    private final SharedPreferences.OnSharedPreferenceChangeListener prefsListener = (prefs, key) -> {
        if (ENABLED.equals(key) || ALL_APPS_ENABLED.equals(key)) applyEnabled(prefs);
    };

    static boolean isActive(Context context) {
        // Lists only connected services: after a force stop Android 11 keeps the service unbound until reboot.
        String id = new ComponentName(context, StockHomeRedirectService.class).flattenToShortString();
        for (AccessibilityServiceInfo info : context.getSystemService(AccessibilityManager.class)
                .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK))
            if (id.equals(info.getId())) return true;
        return false;
    }

    @Override protected void onServiceConnected() {
        SharedPreferences prefs = getSharedPreferences(HomeActivity.PREFS, MODE_PRIVATE);
        prefs.registerOnSharedPreferenceChangeListener(prefsListener);
        isDefaultHome = checkDefaultHome();
        SystemUiBarsController bars = SystemUiBarsController.get(this);
        pausedForBars = bars.snapshot().customActive;
        bars.addListener(barsListener);
        bars.checkRedirectOnStartup(prefs);
        applyEnabled(prefs);
        prefs.edit().remove(WARNING_DISMISSED).apply();
        if (onConnected != null) onConnected.run();
    }

    @Override public boolean onUnbind(Intent intent) {
        getSharedPreferences(HomeActivity.PREFS, MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(prefsListener);
        SystemUiBarsController.get(this).removeListener(barsListener);
        unregisterDockClickReceiver();
        return super.onUnbind(intent);
    }

    private void applyEnabled(SharedPreferences prefs) {
        boolean home = !pausedForBars && prefs.getBoolean(ENABLED, false);
        boolean allApps = !pausedForBars && prefs.getBoolean(ALL_APPS_ENABLED, false);
        boolean any = home || allApps;
        AccessibilityServiceInfo info = getServiceInfo();
        info.eventTypes = any
                ? AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED | AccessibilityEvent.TYPE_VIEW_CLICKED : 0;
        // Windows of other displays are listed only with this flag; All apps needs them to find Launcher3.
        if (allApps) info.flags |= AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
        else info.flags &= ~AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
        setServiceInfo(info);
        if (any && !dockClickRegistered) {
            registerReceiver(dockClickReceiver, new IntentFilter(ACTION_DOCK_CLICK));
            dockClickRegistered = true;
        } else if (!any && dockClickRegistered) {
            unregisterDockClickReceiver();
        }
    }

    private void unregisterDockClickReceiver() {
        if (!dockClickRegistered) return;
        dockClickRegistered = false;
        try {
            unregisterReceiver(dockClickReceiver);
        } catch (IllegalArgumentException ignored) { }
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (pausedForBars) return;
        SharedPreferences prefs = getSharedPreferences(HomeActivity.PREFS, MODE_PRIVATE);
        long now = SystemClock.elapsedRealtime();
        // The plugin has already asked to start Launcher3; starting AtlasLauncher right away puts it on top before
        // Launcher3 is drawn. The window check below stays as a fallback.
        if (event.getEventType() == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            AccessibilityNodeInfo item = event.getSource();
            boolean allowHiddenOverlay = !DOCKBAR_PACKAGE.equals(String.valueOf(event.getPackageName()));
            if (isFirstItemOf(item, PANEL_SUB_LIST) && prefs.getBoolean(ALL_APPS_ENABLED, false)) {
                if (now - lastPanelClickAt < PANEL_CLICK_DEDUP_MS && lastPanelClickAllApps) return;
                lastPanelClickAt = now;
                lastPanelClickAllApps = true;
                allAppsOpenedAt = now;
                openPanelAction(true, false, allowHiddenOverlay, false);
            } else if (isFirstItemOf(item, PANEL_MAIN_LIST) && prefs.getBoolean(ENABLED, false)) {
                if (now - lastPanelClickAt < PANEL_CLICK_DEDUP_MS && !lastPanelClickAllApps) return;
                lastPanelClickAt = now;
                lastPanelClickAllApps = false;
                openPanelAction(false, true, false, false);
            }
            return;
        }
        if (!STOCK_LAUNCHER.equals(String.valueOf(event.getClassName()))) return;
        if (now < allowStockLauncherUntil || !prefs.getBoolean(ENABLED, false)) return;
        // Opening AtlasLauncher again would close the All apps view just opened, or start the chosen activity twice.
        if (now - allAppsOpenedAt < ALL_APPS_CLICK_TIMEOUT_MS) return;
        openPanelAction(false, false, false, true);
    }

    private void openPanelAction(boolean allApps, boolean panelHome, boolean allowHiddenOverlay, boolean verifyHomeNow) {
        // All apps must use the current HOME even on the first click after a role change.
        if (allApps || verifyHomeNow || !isDefaultHome) isDefaultHome = checkDefaultHome();
        // Open the catalog over stock HOME, or over the current app when Launcher3 is on the hidden display.
        if (allApps && (!isDefaultHome || (allowHiddenOverlay && isStockLauncherHidden()))) {
            AllAppsActivity.open(this);
            return;
        }
        if (!isDefaultHome) return;
        // Launcher3 now covers an open catalog, which then closes itself; a second press only returns to HOME.
        ActivityOptions options = ActivityOptions.makeCustomAnimation(this, 0, 0);
        options.setLaunchDisplayId(Display.DEFAULT_DISPLAY);
        startActivity(new Intent(this, HomeActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION)
                .putExtra(EXTRA_OPEN_ALL_APPS, allApps && !AllAppsActivity.shown)
                .putExtra(EXTRA_PANEL_HOME, panelHome), options.toBundle());
        if (!allApps && !verifyHomeNow) isDefaultHome = checkDefaultHome();
    }

    private boolean checkDefaultHome() {
        ResolveInfo home = getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        return home != null && getPackageName().equals(home.activityInfo.packageName);
    }

    private boolean isStockLauncherHidden() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false;
        SparseArray<List<AccessibilityWindowInfo>> displays = getWindowsOnAllDisplays();
        for (int i = 0; i < displays.size(); i++) {
            if (displays.keyAt(i) == Display.DEFAULT_DISPLAY) continue;
            for (AccessibilityWindowInfo window : displays.valueAt(i)) {
                AccessibilityNodeInfo root = window.getRoot();
                if (root != null && STOCK_PACKAGE.equals(String.valueOf(root.getPackageName()))) return true;
            }
        }
        return false;
    }

    private static boolean isFirstItemOf(AccessibilityNodeInfo item, String listId) {
        if (item == null) return false;
        AccessibilityNodeInfo list = item.getParent();
        if (list == null) return false;
        String id = list.getViewIdResourceName();
        return id != null && id.endsWith(listId) && item.equals(list.getChild(0));
    }

    @Override public void onInterrupt() { }
}
