package com.ecarx.systemui.plugin;

import android.app.Activity;
import android.content.Context;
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

            if (navBarController != null) {
                navBarController.detachAll();
            }
            NavBarController controller = new NavBarController(hostCtx);
            navBarController = controller;

            StatusBarView bar = new StatusBarView(hostCtx, () -> runOnMain(() -> {
                NavBarController current = navBarController;
                if (current != null) current.showDiagnostics();
            }));
            statusBarView = bar;
            bar.applyWindowState(lastWindowState);

            runOnMain(() -> {
                try {
                    if (navBarController == controller) {
                        controller.attachOrRecreate();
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
