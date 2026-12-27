package com.ecarx.systemui.plugin;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.graphics.PixelFormat;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

import com.mmwtl.atlaslauncher.PinnedBarsRecovery;

/**
 * Entry point loaded by OneOS {@code com.geely.GeelySystemUiBar} inside {@code com.android.systemui}
 * via {@code PathClassLoader}. All public static entry points catch {@link Throwable} so no failure
 * can push {@code com.android.systemui} into a crash loop.
 */
public class MainActivity extends Activity {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static StatusBarView statusBarView;
    private static View previewStatusOverlay;
    private static WindowManager.LayoutParams previewStatusLp;
    private static Context previewAppCtx;
    private static NavBarController navBarController;
    private static WindowState lastWindowState = new WindowState(0, 0, "", "", 0);
    private static BarConfig lastConfig = BarConfig.DEFAULT;
    private static Context observedHostCtx;
    private static ContentObserver configObserver;
    private static BroadcastReceiver configReceiver;

    static StatusBarView currentStatusBar() {
        return statusBarView;
    }

    static int currentDockStatus() {
        NavBarController nav = navBarController;
        return nav != null && nav.isDockVisible() ? 1 : 3;
    }

    /**
     * Standalone emulator preview entry point (declared only in debug manifest). Attaches the real
     * {@link StatusBarView} and {@link NavBarController} via {@code TYPE_APPLICATION_OVERLAY} so
     * bar layout and AtlasLauncher settings can be tested live off the head unit.
     * Pass {@code --ez stop true} to remove the preview overlays.
     */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Context appCtx = getApplicationContext();
        if (previewAppCtx instanceof AccessibilityService) {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            finish();
            return;
        }
        Intent intent = getIntent();
        boolean launchedFromIcon = intent != null
                && Intent.ACTION_MAIN.equals(intent.getAction())
                && intent.hasCategory(Intent.CATEGORY_LAUNCHER);
        if ((intent != null && intent.getBooleanExtra("stop", false))
                || (launchedFromIcon && (previewStatusOverlay != null || navBarController != null))) {
            detachPreviewOverlays(appCtx);
            SystemActions.toast(appCtx, "Предпросмотр баров остановлен");
            finish();
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            SystemActions.toast(appCtx, "Выдайте разрешение «Поверх других окон»");
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            } catch (Throwable ignored) {
            }
            finish();
            return;
        }
        startPreviewOverlays(appCtx);
        if (launchedFromIcon) {
            SystemActions.toast(appCtx, "Предпросмотр баров включён");
        }
        finish();
    }

    static void startPreviewOverlays(Context appCtx) {
        detachPreviewOverlays(appCtx);
        lastConfig = BarConfig.load(appCtx);
        registerConfigListeners(appCtx);

        NavBarController controller = new NavBarController(appCtx);
        controller.enableDemoHvac();
        controller.applyConfig(lastConfig);
        navBarController = controller;
        controller.attachOrRecreate();
        controller.applyWindowState(lastWindowState);

        StatusBarView bar = new StatusBarView(appCtx, () -> runOnMain(() -> {
            NavBarController current = navBarController;
            if (current != null) current.showDiagnostics();
        }));
        bar.applyConfig(lastConfig);
        bar.applyWindowState(lastWindowState);
        statusBarView = bar;

        WindowManager wm = (WindowManager) appCtx.getSystemService(Context.WINDOW_SERVICE);
        if (wm != null) {
            int heightPx = Math.round(lastConfig.topHeightDp * appCtx.getResources().getDisplayMetrics().density);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    heightPx,
                    appCtx instanceof AccessibilityService
                            ? WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
                            : WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT
            );
            if (appCtx instanceof AccessibilityService && Build.VERSION.SDK_INT >= 30) {
                lp.setFitInsetsTypes(0);
            }
            lp.gravity = Gravity.TOP;
            lp.setTitle("AtlasStatusBarPreview");
            try {
                wm.addView(bar, lp);
                previewStatusOverlay = bar;
                previewStatusLp = lp;
                previewAppCtx = appCtx;
            } catch (Throwable t) {
                Log.e(SystemActions.TAG, "Preview status bar attach failed", t);
            }
        }
    }

    static void detachPreviewOverlays(Context appCtx) {
        if (navBarController != null) {
            navBarController.detachAll();
            navBarController = null;
        }
        unregisterConfigListeners();
        StatusBarView oldBar = statusBarView;
        if (oldBar != null) oldBar.dismissPopup();
        View oldTop = previewStatusOverlay;
        previewStatusOverlay = null;
        previewStatusLp = null;
        previewAppCtx = null;
        statusBarView = null;
        if (oldTop != null) {
            try {
                WindowManager wm = (WindowManager) appCtx.getSystemService(Context.WINDOW_SERVICE);
                if (wm != null) wm.removeViewImmediate(oldTop);
            } catch (Throwable ignored) {
            }
        }
    }

    public static View createSystemUIWidget(Context context, Bundle bundle) {
        try {
            if (context == null) {
                Log.e(SystemActions.TAG, "createSystemUIWidget received null context");
                return null;
            }
            Context hostCtx = SystemActions.getHostContext(context);
            Log.i(SystemActions.TAG, "createSystemUIWidget called: uid=" + Process.myUid()
                    + " pid=" + Process.myPid()
                    + " navBarHeightRes=" + SystemActions.getNavigationBarHeightPx(hostCtx) + "px");
            lastConfig = BarConfig.load(hostCtx);
            registerConfigListeners(hostCtx);
            PinnedBarsRecovery.watch(hostCtx);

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

    private static void unregisterConfigListeners() {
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
        observedHostCtx = null;
        configObserver = null;
        configReceiver = null;
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private static void registerConfigListeners(Context hostCtx) {
        if (hostCtx == null) return;
        unregisterConfigListeners();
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
                View topOverlay = previewStatusOverlay;
                WindowManager.LayoutParams topLp = previewStatusLp;
                Context pCtx = previewAppCtx;
                if (topOverlay != null && topLp != null && pCtx != null) {
                    int nextHeight = Math.round(lastConfig.topHeightDp * pCtx.getResources().getDisplayMetrics().density);
                    if (topLp.height != nextHeight) {
                        topLp.height = nextHeight;
                        WindowManager wm = (WindowManager) pCtx.getSystemService(Context.WINDOW_SERVICE);
                        if (wm != null) wm.updateViewLayout(topOverlay, topLp);
                    }
                }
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
            if (state.isTransientSystemOverlay()) return;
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
                    StatusBarView bar = statusBarView;
                    if (bar != null) bar.dismissPopup();
                    NavBarController nav = navBarController;
                    if (nav != null) nav.dismissDiagnostics();
                } catch (Throwable t) {
                    Log.w(SystemActions.TAG, "closeAllWindow dismiss failed", t);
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
