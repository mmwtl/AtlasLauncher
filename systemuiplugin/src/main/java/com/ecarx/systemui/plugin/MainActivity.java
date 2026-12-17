package com.ecarx.systemui.plugin;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.util.Log;
import android.view.View;

/**
 * Entry point loaded by OneOS {@code com.geely.GeelySystemUiBar} inside {@code com.android.systemui}
 * via {@code PathClassLoader}. All public static entry points catch {@link Throwable} so no failure
 * can push {@code com.android.systemui} into a crash loop.
 */
public class MainActivity extends Activity {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static StatusBarView statusBarView;
    private static NavBarController navBarController;
    private static WindowState lastWindowState = new WindowState(0, 0, "", "", 0);
    private static BarConfig lastConfig = BarConfig.DEFAULT;
    private static Context observedHostCtx;
    private static ContentObserver configObserver;
    private static BroadcastReceiver configReceiver;

    public static View createSystemUIWidget(Context context, Bundle bundle) {
        try {
            Log.i(SystemActions.TAG, "createSystemUIWidget called: uid=" + Process.myUid()
                    + " pid=" + Process.myPid()
                    + " navBarHeightRes=" + SystemActions.getNavigationBarHeightPx() + "px");
            if (context == null) {
                Log.e(SystemActions.TAG, "createSystemUIWidget received null context");
                return null;
            }
            Context hostCtx = SystemActions.getHostContext(context);
            lastConfig = BarConfig.load(hostCtx);
            registerConfigListeners(hostCtx);

            if (navBarController != null) {
                navBarController.detachAll();
            }
            NavBarController controller = new NavBarController(hostCtx);
            controller.applyConfig(lastConfig);
            navBarController = controller;

            StatusBarView bar = new StatusBarView(hostCtx, () -> runOnMain(() -> {
                NavBarController current = navBarController;
                if (current != null) current.showDiagnostics();
            }));
            statusBarView = bar;
            bar.applyConfig(lastConfig);
            bar.applyWindowState(lastWindowState);

            runOnMain(() -> {
                try {
                    if (navBarController == controller) {
                        controller.attachOrRecreate();
                        controller.applyConfig(lastConfig);
                        controller.applyWindowState(lastWindowState);
                    }
                } catch (Throwable t) {
                    Log.e(SystemActions.TAG, "Deferred NavBar attach failed", t);
                }
            });
            return bar;
        } catch (Throwable t) {
            Log.e(SystemActions.TAG, "createSystemUIWidget failed", t);
            return context != null ? new View(context) : null;
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private static void registerConfigListeners(Context hostCtx) {
        if (hostCtx == null) return;
        if (observedHostCtx != null) {
            try {
                if (configObserver != null) {
                    observedHostCtx.getContentResolver().unregisterContentObserver(configObserver);
                }
            } catch (Throwable ignored) {
            }
            try {
                if (configReceiver != null) {
                    observedHostCtx.unregisterReceiver(configReceiver);
                }
            } catch (Throwable ignored) {
            }
        }
        observedHostCtx = hostCtx;
        configObserver = new ContentObserver(MAIN) {
            @Override
            public void onChange(boolean selfChange) {
                applyBarConfig(BarConfig.load(hostCtx));
            }
        };
        try {
            hostCtx.getContentResolver().registerContentObserver(BarConfig.BARS_URI, false, configObserver);
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "Failed to register BarConfig observer", t);
        }
        configReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent != null && intent.getExtras() != null) {
                    applyBarConfig(BarConfig.fromBundle(intent.getExtras()));
                } else {
                    applyBarConfig(BarConfig.load(hostCtx));
                }
            }
        };
        try {
            IntentFilter filter = new IntentFilter(BarConfig.ACTION_CONFIG_CHANGED);
            if (Build.VERSION.SDK_INT >= 33) {
                hostCtx.registerReceiver(configReceiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                hostCtx.registerReceiver(configReceiver, filter);
            }
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "Failed to register BarConfig receiver", t);
        }
    }

    private static void applyBarConfig(BarConfig next) {
        lastConfig = next != null ? next : BarConfig.DEFAULT;
        runOnMain(() -> {
            try {
                StatusBarView bar = statusBarView;
                if (bar != null) bar.applyConfig(lastConfig);
                NavBarController nav = navBarController;
                if (nav != null) nav.applyConfig(lastConfig);
            } catch (Throwable t) {
                Log.w(SystemActions.TAG, "applyBarConfig failed", t);
            }
        });
    }

    public static View createNavigationBarWidget(Context context, Bundle bundle) {
        try {
            Log.i(SystemActions.TAG, "createNavigationBarWidget called: uid=" + Process.myUid());
            if (context == null) return null;
            NavBarController controller = navBarController != null ? navBarController : new NavBarController(context);
            return controller.createStandaloneView(context);
        } catch (Throwable t) {
            Log.e(SystemActions.TAG, "createNavigationBarWidget failed", t);
            return context != null ? new View(context) : null;
        }
    }

    public static void onWindowChange(Bundle bundle) {
        try {
            WindowState state = WindowState.fromBundle(bundle);
            if (state.displayId != 0) return;
            lastWindowState = state;
            runOnMain(() -> {
                try {
                    StatusBarView bar = statusBarView;
                    if (bar != null) bar.applyWindowState(state);
                    NavBarController nav = navBarController;
                    if (nav != null) nav.applyWindowState(state);
                } catch (Throwable t) {
                    Log.w(SystemActions.TAG, "onWindowChange UI update failed", t);
                }
            });
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "onWindowChange failed", t);
        }
    }

    /**
     * Called by OneOS SystemUI / XCHiBoard when opening the top shade to dismiss transient status bar
     * popups (Wi-Fi/BT/User popups in the stock plugin). Must NOT detach the bottom navigation bar.
     */
    public static void closeAllWindow() {
        try {
            Log.i(SystemActions.TAG, "closeAllWindow called -> dismissing popups only");
            runOnMain(() -> {
                try {
                    NavBarController nav = navBarController;
                    if (nav != null) nav.dismissDiagnostics();
                } catch (Throwable t) {
                    Log.w(SystemActions.TAG, "closeAllWindow dismissDiagnostics failed", t);
                }
            });
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "closeAllWindow failed", t);
        }
    }

    public static void setPsdStatusGone() {
        Log.d(SystemActions.TAG, "setPsdStatusGone (no-op)");
    }

    public static void setPsdStatusVisible() {
        Log.d(SystemActions.TAG, "setPsdStatusVisible (no-op)");
    }

    private static void runOnMain(Runnable action) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action.run();
        } else {
            MAIN.post(action);
        }
    }
}
