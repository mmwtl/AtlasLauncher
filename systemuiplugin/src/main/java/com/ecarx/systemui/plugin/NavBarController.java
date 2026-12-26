package com.ecarx.systemui.plugin;

import com.mmwtl.bars.BarOptions;
import com.mmwtl.bars.BarAppearance;
import com.mmwtl.bars.BarOrder;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.hardware.display.DisplayManager;
import android.media.AudioManager;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Manages the custom bottom navigation bar window and compact diagnostics overlay.
 */
final class NavBarController {
    /** Hidden platform constant {@code WindowManager.LayoutParams.TYPE_SECURE_SYSTEM_OVERLAY}. */
    static final int TYPE_SECURE_SYSTEM_OVERLAY = 2015;
    /** Hidden platform constant {@code WindowManager.LayoutParams.TYPE_NAVIGATION_BAR}. */
    static final int TYPE_NAVIGATION_BAR = 2019;
    static final int TYPE_OEM_DOCK = 2059;
    private static final int OEM_DOCK_FLAGS = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH; // 0x40008
    private static final int NAV_BAR_FLAGS = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
            | WindowManager.LayoutParams.FLAG_SPLIT_TOUCH;
    private static final String ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION";
    private static final String ACTION_STREAM_MUTE_CHANGED = "android.media.STREAM_MUTE_CHANGED_ACTION";
    private static final long TEMP_REFRESH_INTERVAL_MS = 5_000L;

    private final Context safeContext;
    private final WindowManager windowManager;
    private final HvacControl hvacControl;
    private final CarVolumeBridge carVolume;
    private final DockVolumePopup volumePopup;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private volatile View navWindowRoot;
    private static final String RAISED_DOCK_HEIGHT = "atlas_raised_dock_height_px";
    private View imeObserver;
    private int raisedDockHeight;
    private ImageView backIcon;
    private View diagOverlayView;

    private static int extraNavigationType() {
        try {
            return Class.forName("android.view.InsetsState").getField("ITYPE_EXTRA_NAVIGATION_BAR").getInt(null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return 19; // Verified on G636 when hidden fields are inaccessible.
        }
    }

    private static final BarAppearance.Palette NEUTRAL_LIGHT =
            new BarAppearance.Palette(0xFFEEF2F7, 0xFF1A1F28, 0xFF566070);
    private static final BarAppearance.Palette NEUTRAL_DARK =
            new BarAppearance.Palette(0xFF10141C, 0xFFF3F6FA, 0xFFB8C6D8);

    private static final int ITYPE_EXTRA_NAVIGATION_BAR = extraNavigationType();
    private static final int ITYPE_NAVIGATION_BAR = 1;
    private static final int NO_INSET = -1;
    private int attachedInset = NO_INSET;
    private final BarSampling sampling = new BarSampling(this::applyCurrentTheme, true);
    private String sampledPackage = "";
    private boolean sampledNight;
    private boolean sampledVisible;
    private boolean preferTypeNavBar;
    private boolean preview;
    private int activeWindowType = 0;
    private int navBarHeightResPx = 0;
    private int actualBarHeightPx = 120;
    private int appliedScalePct = BarConfig.DEFAULT_SCALE_PCT;
    private String fallbackReason = "none";
    private String lastInsetsLog = "none";
    private View restoreHandle;
    private boolean hiddenBySwipe;
    private boolean revealedBySwipe;
    private boolean barTouchActive;
    private long revealKeepOpenUntilMs;
    private boolean forceVisible = false;
    private boolean lightStyle = false;
    private WindowState lastWindowState = new WindowState(0, 0, "", "", 0);
    private BarConfig config = BarConfig.DEFAULT;

    // References to live-themed and configurable elements in the attached bar
    private View barBackgroundView;
    private View topDividerView;
    private BarRow navRowView;
    private final Map<String, View> bottomElements = new LinkedHashMap<>();
    private final List<BarIcons.IconDrawable> themedIcons = new ArrayList<>();
    private final List<TextView> themedTexts = new ArrayList<>();
    private final List<View> verticalDividers = new ArrayList<>();
    private final List<View> rippleButtons = new ArrayList<>();
    private ImageView shortcutNavImg;
    private BarIcons.IconDrawable shortcutNavFallback;
    private ImageView shortcutMusicImg;
    private BarIcons.IconDrawable shortcutMusicFallback;
    private ImageView shortcutCustomImg;
    private BarIcons.IconDrawable shortcutCustomFallback;
    private ImageView shortcutCustom2Img;
    private BarIcons.IconDrawable shortcutCustom2Fallback;
    private ImageView shortcutCustom3Img;
    private BarIcons.IconDrawable shortcutCustom3Fallback;
    private TextView tempLeftView;
    private TextView tempRightView;
    private TempControls tempLeftControls;
    private TempControls tempRightControls;
    private BarIcons.IconDrawable climateIcon;
    private LinearLayout volGroupView;
    private View volDownBtnView;
    private View volUpBtnView;
    private TextView volLevelView;
    private ImageView muteIconView;
    private BarIcons.IconDrawable volSpeakerIcon;
    private BarIcons.IconDrawable volMuteIcon;
    private boolean volumeReceiverRegistered;
    private boolean volumeObserverRegistered;

    private final Runnable tempRefreshTask = new Runnable() {
        @Override
        public void run() {
            if (navWindowRoot != null && hasHvacControls()) {
                hvacControl.refreshAsync();
            }
            if (navWindowRoot != null) {
                handler.postDelayed(this, TEMP_REFRESH_INTERVAL_MS);
            }
        }
    };

    private final Runnable autoCollapseTask = this::runAutoCollapse;

    private void runAutoCollapse() {
        if (!revealedBySwipe || navWindowRoot == null || forceVisible || hideDelayMs() < 0L) {
            revealKeepOpenUntilMs = 0L;
            return;
        }
        if (barTouchActive || volumePopup.isShowing()) {
            extendRevealWindow();
            return;
        }
        revealKeepOpenUntilMs = 0L;
        revealedBySwipe = false;
        applyWindowState(lastWindowState);
    }

    private final ContentObserver volumeObserver = new ContentObserver(handler) {
        @Override
        public void onChange(boolean selfChange) {
            refreshVolumeDisplay();
        }
    };

    private final BroadcastReceiver volumeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refreshVolumeDisplay();
        }
    };

    NavBarController(Context context) {
        if (context instanceof AccessibilityService) {
            // Keep the service's window token for TYPE_ACCESSIBILITY_OVERLAY.
            this.safeContext = context;
        } else {
            Context host = SystemActions.getHostContext(context);
            Context displayCtx = createDefaultDisplayContext(host);
            this.safeContext = displayCtx != null ? displayCtx : host;
        }
        this.windowManager = this.safeContext != null
                ? (WindowManager) this.safeContext.getSystemService(Context.WINDOW_SERVICE)
                : null;
        this.hvacControl = new HvacControl(this.safeContext);
        this.hvacControl.setListener(this::updateHvacViews);
        this.carVolume = new CarVolumeBridge(this.safeContext, handler, (groupId, level, max, muted, showUi) -> {
            if (groupId == SystemActions.CAR_GROUP_MEDIA) {
                refreshVolumeDisplay();
            }
        });
        this.volumePopup = new DockVolumePopup(this.safeContext, this.windowManager,
                this.carVolume, this::refreshVolumeDisplay);
    }

    private static Context createDefaultDisplayContext(Context base) {
        if (base == null) return null;
        try {
            DisplayManager dm = (DisplayManager) base.getSystemService(Context.DISPLAY_SERVICE);
            if (dm != null) {
                Display csd = dm.getDisplay(Display.DEFAULT_DISPLAY);
                if (csd != null) {
                    return base.createDisplayContext(csd);
                }
            }
        } catch (Throwable t) {
            Log.e(SystemActions.TAG, "createDefaultDisplayContext failed", t);
        }
        return base;
    }

    void enableDemoHvac() {
        preview = true;
        hvacControl.enableDemoFallback();
    }

    /** Creates or recreates the WindowManager-attached bottom navigation bar. */
    void attachOrRecreate() {
        attachOrRecreate(attachedInset == ITYPE_NAVIGATION_BAR);
    }

    private void attachOrRecreate(boolean tryPrimary) {
        detachNavBar();
        if (windowManager == null) {
            Log.e(SystemActions.TAG, "WindowManager is null; cannot attach NavBar");
            return;
        }

        navBarHeightResPx = SystemActions.getNavigationBarHeightPx(safeContext);
        actualBarHeightPx = computeBarHeightPx(config != null ? config.bottomHeightDp : BarConfig.DEFAULT_BOTTOM_HEIGHT_DP);
        appliedScalePct = config != null ? config.bottomScalePct : BarConfig.DEFAULT_SCALE_PCT;
        fallbackReason = "none";
        lastInsetsLog = "none";

        // OneOS SystemUI keeps its own empty NavigationBar0 window (type=2019) hidden/off-screen.
        // Even when navigation_bar_height > 0 (e.g. 120px via @idmap, which shrinks all apps to
        // [0, 1800]), rendering our bar in OEM type=2059 (geely_dock) fills that exact reserved
        // strip reliably without fighting SystemUI's hidden NavigationBar0 surface.
        attachedInset = NO_INSET;
        int overlay = safeContext instanceof AccessibilityService
                ? WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
                : WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        int attachedType = TYPE_OEM_DOCK;
        View attachedView = null;
        if (!preview) {
            if (config.autoInset) {
                if (tryPrimary) attachedView = tryAddNavWindow(TYPE_OEM_DOCK, ITYPE_NAVIGATION_BAR);
                if (attachedView == null) {
                    attachedView = tryAddNavWindow(TYPE_OEM_DOCK, ITYPE_EXTRA_NAVIGATION_BAR);
                }
            } else if (preferTypeNavBar) {
                attachedView = tryAddNavWindow(TYPE_NAVIGATION_BAR, NO_INSET);
                if (attachedView != null) attachedType = TYPE_NAVIGATION_BAR;
            }
            if (attachedView == null) attachedView = tryAddNavWindow(TYPE_OEM_DOCK, NO_INSET);
        }
        if (attachedView == null) {
            attachedType = overlay;
            attachedView = tryAddNavWindow(overlay, NO_INSET);
        }
        if (attachedView == null) {
            activeWindowType = 0;
            Log.e(SystemActions.TAG, "Failed to attach NavBar. Last: " + fallbackReason);
            return;
        }
        activeWindowType = attachedType;
        navWindowRoot = attachedView;
        if (attachedInset != NO_INSET) observeKeyboard(attachedView);

        registerVolumeReceiver();
        startTempRefresh();
        applyWindowState(lastWindowState);
        logDiagnostics("NavBar attached");
    }

    /** Builds a standalone navigation bar View (for {@link MainActivity#createNavigationBarWidget}). */
    View createStandaloneView(Context context) {
        Context target = context != null ? context : safeContext;
        return buildNavBarView(target, false);
    }

    void detachAll() {
        dismissDiagnostics();
        detachNavBar();
    }

    boolean isDockVisible() {
        View root = navWindowRoot;
        return root != null && root.getVisibility() == View.VISIBLE;
    }

    private void publishDockHeight(int height) {
        if (preview || safeContext == null) return;
        try {
            Settings.Global.putInt(safeContext.getContentResolver(), RAISED_DOCK_HEIGHT, height);
        } catch (RuntimeException error) {
            Log.w(SystemActions.TAG, "Cannot report dock height to Atlas Keyboard", error);
        }
    }

    static int[] imeObserverWindowTypes(boolean preview) {
        return preview
                ? new int[]{WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY}
                : new int[]{TYPE_SECURE_SYSTEM_OVERLAY, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY};
    }

    static WindowManager.LayoutParams createImeObserverParams(int windowType, String packageName) {
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                1, WindowManager.LayoutParams.MATCH_PARENT,
                windowType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT);
        // Pin to the left edge (instead of default Gravity.CENTER) and prefer a trusted system overlay
        // type so Settings dialogs (accessibility consent, permissions) are never marked as obscured.
        params.gravity = Gravity.START | Gravity.TOP;
        params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        params.alpha = 0f;
        params.setTitle("AtlasImeObserver");
        if (windowType == TYPE_SECURE_SYSTEM_OVERLAY) {
            params.token = new Binder();
            params.packageName = "com.android.systemui";
        } else if (packageName != null) {
            params.packageName = packageName;
        }
        return params;
    }

    private void observeKeyboard(View dock) {
        // OneOS lays out geely_dock against the full display even when the IME is open.
        // A non-interactive, one-pixel-wide overlay receives the resized frame instead.
        View observer = new View(safeContext);
        Rect frame = new Rect();
        InputMethodManager ime = safeContext.getSystemService(InputMethodManager.class);
        observer.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (dock != navWindowRoot) return;
            v.getWindowVisibleDisplayFrame(frame);
            int bottom = safeContext.getResources().getDisplayMetrics().heightPixels - frame.bottom;
            // Atlas Keyboard reserves the dock in contentTopInsets only. OneOS reports
            // the actual key surface via mCurrent (visibleTopInsets), excluding that reserve.
            boolean canReserve = false;
            if (bottom > actualBarHeightPx && ime != null) {
                try {
                    int visible = (int) InputMethodManager.class
                            .getMethod("getInputMethodWindowVisibleHeight").invoke(ime);
                    if (visible == 0 || visible == bottom || visible + actualBarHeightPx == bottom) {
                        bottom = visible;
                        canReserve = true;
                    }
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    // Without separate visible bounds, retain the original resize behaviour.
                }
            }
            int offset = bottom > actualBarHeightPx ? bottom : 0;
            int reserve = canReserve && offset > 0 ? actualBarHeightPx : 0;
            WindowManager.LayoutParams lp = (WindowManager.LayoutParams) dock.getLayoutParams();
            if (lp.y != offset) {
                // DisplayPolicy treats exact BOTTOM gravity as a stable screen edge.
                // Keeping it while raised would mask the keyboard with a black inset.
                lp.y = offset;
                lp.gravity = offset == 0 ? Gravity.BOTTOM : Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
                try {
                    windowManager.updateViewLayout(dock, lp);
                    backIcon.setRotation(offset > 0 ? -90f : 0f);
                    bottomElements.get("back").setContentDescription(offset > 0 ? "Скрыть клавиатуру" : "Назад");
                } catch (RuntimeException e) {
                    Log.w(SystemActions.TAG, "Cannot reposition dock", e);
                    return;
                }
            }
            if (raisedDockHeight != reserve) {
                raisedDockHeight = reserve;
                publishDockHeight(dock.getVisibility() == View.VISIBLE ? reserve : 0);
            }
        });
        for (int windowType : imeObserverWindowTypes(preview)) {
            try {
                windowManager.addView(observer, createImeObserverParams(windowType, safeContext.getPackageName()));
                imeObserver = observer;
                return;
            } catch (RuntimeException e) {
                try {
                    windowManager.removeViewImmediate(observer);
                } catch (RuntimeException ignored) {
                }
                Log.w(SystemActions.TAG, "Cannot observe keyboard with type=" + windowType, e);
            }
        }
    }

    private void detachNavBar() {
        volumePopup.dismiss();
        removeRestoreHandle();
        clearRevealTimer();
        hiddenBySwipe = revealedBySwipe = barTouchActive = false;
        raisedDockHeight = 0;
        publishDockHeight(0);
        if (imeObserver != null) {
            windowManager.removeViewImmediate(imeObserver);
            imeObserver = null;
        }
        handler.removeCallbacks(tempRefreshTask);
        unregisterVolumeReceiver();
        sampling.stop();
        sampledPackage = "";
        sampledVisible = false;
        View old = navWindowRoot;
        navWindowRoot = null;
        backIcon = null;
        if (old != null && windowManager != null) {
            try {
                windowManager.removeViewImmediate(old);
            } catch (Throwable t) {
                try {
                    windowManager.removeView(old);
                } catch (Throwable ignored) {
                }
            }
        }
        themedIcons.clear();
        themedTexts.clear();
        verticalDividers.clear();
        rippleButtons.clear();
        bottomElements.clear();
        barBackgroundView = null;
        topDividerView = null;
        navRowView = null;
        shortcutNavImg = null;
        shortcutNavFallback = null;
        shortcutMusicImg = null;
        shortcutMusicFallback = null;
        shortcutCustomImg = null;
        shortcutCustomFallback = null;
        shortcutCustom2Img = null;
        shortcutCustom2Fallback = null;
        shortcutCustom3Img = null;
        shortcutCustom3Fallback = null;
        tempLeftView = null;
        tempRightView = null;
        tempLeftControls = null;
        tempRightControls = null;
        climateIcon = null;
        volGroupView = null;
        volDownBtnView = null;
        volUpBtnView = null;
        volLevelView = null;
        muteIconView = null;
    }

    private View tryAddNavWindow(int windowType, int insetType) {
        View view = buildNavBarView(safeContext, true);
        view.setOnApplyWindowInsetsListener((v, insets) -> {
            try {
                lastInsetsLog = describeInsets(insets);
                Log.i(SystemActions.TAG, "NavBar insets received: " + lastInsetsLog);
            } catch (Throwable ignored) {
            }
            return insets;
        });
        try {
            WindowManager.LayoutParams lp = createLayoutParams(windowType, actualBarHeightPx);
            if (insetType != NO_INSET) {
                WindowManager.LayoutParams.class.getField("providesInsetsTypes")
                        .set(lp, new int[]{insetType});
            }
            windowManager.addView(view, lp);
            attachedInset = insetType;
            return view;
        } catch (Throwable t) {
            // WindowManagerGlobal may leave the failed view registered in mViews before ViewRootImpl.setView throws.
            try {
                windowManager.removeViewImmediate(view);
            } catch (Throwable ignored) {
            }
            fallbackReason = "type=" + windowType + " inset=" + insetType + " failed: "
                    + t.getClass().getSimpleName() + ": " + t.getMessage();
            Log.e(SystemActions.TAG, fallbackReason, t);
            return null;
        }
    }

    private WindowManager.LayoutParams createLayoutParams(int windowType, int heightPx) {
        int flags = (windowType == TYPE_NAVIGATION_BAR) ? NAV_BAR_FLAGS : OEM_DOCK_FLAGS;
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                heightPx,
                windowType,
                flags,
                PixelFormat.TRANSLUCENT
        );
        lp.gravity = Gravity.BOTTOM;
        if (windowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) {
            if (Build.VERSION.SDK_INT >= 30) lp.setFitInsetsTypes(0);
            lp.flags |= WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        } else if (windowType == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY) {
            lp.packageName = safeContext.getPackageName();
        } else {
            lp.token = new Binder();
            lp.packageName = "com.android.systemui";
        }
        lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_UNSPECIFIED;
        lp.setTitle(windowType == TYPE_NAVIGATION_BAR ? "AtlasNavBar" : "geely_dock");
        return lp;
    }

    private int computeBarHeightPx(int configuredHeightDp) {
        int clamped = Math.max(72, Math.min(152, configuredHeightDp));
        return dp(clamped);
    }

    private float heightScale() {
        float ref = dp(BarConfig.DEFAULT_BOTTOM_HEIGHT_DP);
        if (ref <= 0f) return 1f;
        return Math.max(0.78f, Math.min(1.25f, actualBarHeightPx / ref));
    }

    private float valueTextSizeSp() {
        return Math.max(24f, 36f * contentScale());
    }

    private float contentScale() {
        int pct = config != null ? config.bottomScalePct : BarConfig.DEFAULT_SCALE_PCT;
        return heightScale() * (Math.max(75, Math.min(150, pct)) / 100f);
    }

    private int maxIconDp() {
        int barDp = config != null ? config.bottomHeightDp : BarConfig.DEFAULT_BOTTOM_HEIGHT_DP;
        return Math.max(36, barDp - 10);
    }

    private int scaledDp(int baseDp) {
        return Math.max(1, Math.min(maxIconDp(), Math.round(baseDp * contentScale())));
    }

    void applyConfig(BarConfig newConfig) {
        BarConfig previous = config;
        this.config = newConfig != null ? newConfig : BarConfig.DEFAULT;
        int desiredHeightPx = computeBarHeightPx(this.config.bottomHeightDp);
        if (navWindowRoot != null
                && (previous.autoInset != config.autoInset || desiredHeightPx != actualBarHeightPx
                        || config.bottomScalePct != appliedScalePct)) {
            attachOrRecreate();
            return;
        }
        if (previous.bottomTransparency != config.bottomTransparency
                || previous.bottomTheme != config.bottomTheme
                || previous.atlasThemeMode != config.atlasThemeMode
                || previous.onHomeHint != config.onHomeHint) {
            sampledPackage = "";
            sampledVisible = false;
        }
        if (previous.bottomHideMode != config.bottomHideMode
                || !previous.bottomHideApps.equals(config.bottomHideApps)) {
            clearRevealTimer();
            revealedBySwipe = false;
            hiddenBySwipe = false;
        }
        if (hideDelayMs() <= 0L) {
            clearRevealTimer();
        } else if (revealedBySwipe && revealKeepOpenUntilMs == 0L) {
            extendRevealWindow();
        }
        if (previous.bottomHandleStyle != config.bottomHandleStyle && restoreHandle != null) {
            removeRestoreHandle();
        }
        applyWindowState(lastWindowState);
        applyElementVisibility();
        applyVolumeStyle();
        applyTempStyle();
        refreshShortcutIcons();
        if (navWindowRoot != null && hasHvacControls()) {
            hvacControl.refreshAsync();
        }
    }

    private boolean shouldAutoHideFor(WindowState state) {
        if (state == null) return false;
        if (state.isNavBarHidden()) return true;
        if (state.isHomeScreen() || state.packageName.isEmpty()
                || "com.geely.atlaslauncher".equals(state.packageName)) {
            return false;
        }
        if (config == null) return false;
        if (config.bottomHideMode == BarConfig.HIDE_ALL_APPS) {
            return !config.bottomHideApps.contains(state.packageName);
        }
        return config.bottomHideApps.contains(state.packageName);
    }

    private long hideDelayMs() {
        if (config == null || config.options == null) return 0L;
        int seconds = BarOptions.clampHideDelay(config.options.getInt(BarOptions.HIDE_DELAY, 0));
        return seconds == BarOptions.HIDE_DELAY_NEVER ? BarOptions.HIDE_DELAY_NEVER : seconds * 1_000L;
    }

    private void clearRevealTimer() {
        revealKeepOpenUntilMs = 0L;
        handler.removeCallbacks(autoCollapseTask);
    }

    private void extendRevealWindow() {
        handler.removeCallbacks(autoCollapseTask);
        long delayMs = hideDelayMs();
        if (delayMs > 0L && revealedBySwipe && navWindowRoot != null && !forceVisible) {
            revealKeepOpenUntilMs = SystemClock.elapsedRealtime() + delayMs;
            handler.postDelayed(autoCollapseTask, delayMs);
        } else {
            revealKeepOpenUntilMs = 0L;
        }
    }

    static boolean shouldKeepRevealed(boolean revealedBySwipe, boolean shouldAutoHide,
                                      boolean isLauncherOrHome, boolean windowChanged,
                                      long delayMs, boolean withinDelayWindow) {
        if (!revealedBySwipe || (isLauncherOrHome && (!shouldAutoHide || windowChanged))) return false;
        if (delayMs < 0L) {
            return true;
        }
        if (delayMs > 0L) {
            return withinDelayWindow;
        }
        return shouldAutoHide && !windowChanged;
    }

    void applyWindowState(WindowState state) {
        if (state == null) return;
        boolean leftHvac = SystemActions.HVAC_PACKAGE.equals(lastWindowState.packageName)
                && !SystemActions.HVAC_PACKAGE.equals(state.packageName);
        boolean shouldAutoHide = shouldAutoHideFor(state);
        boolean isLauncherOrHome = state.isHomeScreen() || "com.geely.atlaslauncher".equals(state.packageName);
        // HOME refreshes its window title with a nonce even while the desktop stays visible.
        boolean windowChanged = !state.packageName.equals(lastWindowState.packageName)
                || (!state.title.equals(lastWindowState.title)
                    && !(state.isHomeScreen() && lastWindowState.isHomeScreen()));
        long delayMs = hideDelayMs();
        boolean withinDelayWindow = barTouchActive || volumePopup.isShowing()
                || (revealKeepOpenUntilMs > 0L && SystemClock.elapsedRealtime() < revealKeepOpenUntilMs);
        if (!shouldKeepRevealed(revealedBySwipe, shouldAutoHide, isLauncherOrHome,
                windowChanged, delayMs, withinDelayWindow)) {
            revealedBySwipe = false;
            clearRevealTimer();
        }
        lastWindowState = state;
        if (leftHvac && navWindowRoot != null && hasHvacControls()) {
            hvacControl.refreshAsync();
        }

        if (navWindowRoot != null) {
            if (config.bottomFixed || forceVisible) hiddenBySwipe = false;
            boolean autoHide = !forceVisible && shouldAutoHide && !revealedBySwipe;
            if (hiddenBySwipe || autoHide) showRestoreHandle();
            else removeRestoreHandle();
            // Keep navigation available if WindowManager rejected the restore handle.
            boolean shouldHide = restoreHandle != null;
            if (shouldHide) volumePopup.dismiss();
            boolean samplingEnabled = config.bottomTransparency > 0 && !shouldHide;
            if (!samplingEnabled) {
                sampling.stop();
                sampledVisible = false;
            } else {
                String pkg = state.packageName == null ? "" : state.packageName;
                boolean nightNow = BarConfig.isSystemNight(safeContext);
                boolean pkgChanged = !pkg.isEmpty() && !pkg.equals(sampledPackage);
                boolean nightChanged = nightNow != sampledNight;
                boolean becameVisible = !sampledVisible;
                if (pkgChanged || nightChanged || becameVisible) {
                    if (!pkg.isEmpty()) sampledPackage = pkg;
                    sampledNight = nightNow;
                    sampledVisible = true;
                    sampling.resample(navWindowRoot, true);
                } else {
                    sampling.update(navWindowRoot, true);
                }
            }
            int targetVis = shouldHide ? View.GONE : View.VISIBLE;
            if (navWindowRoot.getVisibility() != targetVis) {
                navWindowRoot.setVisibility(targetVis);
                if (raisedDockHeight > 0) publishDockHeight(shouldHide ? 0 : raisedDockHeight);
                Log.i(SystemActions.TAG, "NavBar visibility -> " + (shouldHide ? "GONE" : "VISIBLE")
                        + " (" + state.summary() + ")");
            }
        }
        applyCurrentTheme();
    }

    private void removeRestoreHandle() {
        if (restoreHandle == null) return;
        windowManager.removeView(restoreHandle);
        restoreHandle = null;
    }

    private void showRestoreHandle() {
        if (restoreHandle != null) return;
        FrameLayout handle = new SwipeFrame(safeContext, true);
        handle.setContentDescription("Свайп вверх, чтобы вернуть нижний бар");
        int style = config != null ? config.bottomHandleStyle : BarConfig.HANDLE_LINE;
        if (style != BarConfig.HANDLE_HIDDEN) {
            View pill = new View(safeContext);
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(Color.WHITE);
            int widthDp;
            int heightDp;
            if (style == BarConfig.HANDLE_THIN) {
                widthDp = 110;
                heightDp = 5;
                shape.setStroke(dp(1), 0xB314181F);
            } else if (style == BarConfig.HANDLE_DOT) {
                widthDp = 14;
                heightDp = 14;
                shape.setStroke(dp(2), 0xCC14181F);
            } else {
                widthDp = 120;
                heightDp = 10;
                shape.setStroke(dp(2), 0xCC14181F);
            }
            shape.setCornerRadius(dp(heightDp) / 2f);
            pill.setBackground(shape);
            handle.addView(pill, new FrameLayout.LayoutParams(dp(widthDp), dp(heightDp), Gravity.CENTER));
        }
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(dp(180), dp(36),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        lp.setTitle("AtlasDockHandle");
        try {
            windowManager.addView(handle, lp);
        } catch (RuntimeException error) {
            Log.w(SystemActions.TAG, "Cannot show dock handle", error);
            return;
        }
        restoreHandle = handle;
    }

    private class SwipeFrame extends FrameLayout {
        private final boolean handle;
        private float startX, startY;

        SwipeFrame(Context context, boolean handle) {
            super(context);
            this.handle = handle;
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            if ((this != navWindowRoot && this != restoreHandle)
                    || (!handle && config.bottomFixed && !revealedBySwipe)
                    || forceVisible) {
                return super.dispatchTouchEvent(event);
            }
            int action = event.getActionMasked();
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                    startX = event.getRawX();
                    startY = event.getRawY();
                    if (!handle && revealedBySwipe && hideDelayMs() > 0L) {
                        barTouchActive = true;
                        handler.removeCallbacks(autoCollapseTask);
                    }
                    break;
                case MotionEvent.ACTION_POINTER_DOWN:
                    startY = Float.NaN;
                    break;
                case MotionEvent.ACTION_MOVE:
                case MotionEvent.ACTION_UP:
                    float dy = (event.getRawY() - startY) * (handle ? -1 : 1);
                    if (dy >= dp(28) && dy > Math.abs(event.getRawX() - startX) * 1.5f) {
                        startY = Float.NaN;
                        barTouchActive = false;
                        // Cancel the pressed button before changing the window.
                        MotionEvent cancel = MotionEvent.obtain(event);
                        cancel.setAction(MotionEvent.ACTION_CANCEL);
                        super.dispatchTouchEvent(cancel);
                        cancel.recycle();
                        boolean autoTarget = shouldAutoHideFor(lastWindowState);
                        hiddenBySwipe = !handle && !autoTarget;
                        revealedBySwipe = handle && autoTarget;
                        if (revealedBySwipe) extendRevealWindow();
                        else clearRevealTimer();
                        applyWindowState(lastWindowState);
                        if (restoreHandle == null) hiddenBySwipe = false;
                        return true;
                    }
                    break;
            }
            super.dispatchTouchEvent(event);
            if (!handle && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)) {
                barTouchActive = false;
                if (revealedBySwipe && hideDelayMs() > 0L) {
                    extendRevealWindow();
                }
            }
            return true; // Keep tracking swipes starting between buttons.
        }
    }

    private View buildNavBarView(Context context, boolean bindLiveRefs) {
        FrameLayout root = new SwipeFrame(context, false) {
            @Override
            protected void onConfigurationChanged(Configuration newConfig) {
                super.onConfigurationChanged(newConfig);
                if (bindLiveRefs) {
                    applyCurrentTheme();
                }
            }
        };
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, actualBarHeightPx));

        View topDivider = new View(context);
        root.addView(topDivider, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)), Gravity.TOP));

        BarRow row = new BarRow(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int padV = dp(Math.max(2, Math.round(5 * heightScale())));
        row.setPadding(dp(16), padV, dp(16), padV);
        root.addView(row, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (bindLiveRefs) {
            themedIcons.clear();
            themedTexts.clear();
            verticalDividers.clear();
            rippleButtons.clear();
            bottomElements.clear();
            barBackgroundView = root;
            topDividerView = topDivider;
            navRowView = row;
        }

        int navIconDp = scaledDp(62);
        int climateIconDp = scaledDp(64);
        // Primary navigation buttons: Back, Home, Recents, All Apps, Car Settings
        View back = addNavButton(context, row, BarIcons.Kind.BACK, "Назад", 0.82f, navIconDp, bindLiveRefs,
                v -> performBack(), null);
        View home = addNavButton(context, row, BarIcons.Kind.HOME, "Домой", 0.82f, navIconDp, bindLiveRefs,
                v -> SystemActions.goHome(safeContext),
                v -> {
                    showDiagnostics();
                    return true;
                });
        View recents = addNavButton(context, row, BarIcons.Kind.RECENTS, "Недавние", 0.82f, navIconDp, bindLiveRefs,
                v -> {
                    if (safeContext instanceof AccessibilityService service) {
                        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS);
                    } else SystemActions.toggleRecents(safeContext, lastWindowState);
                }, null);
        View allApps = addNavButton(context, row, BarIcons.Kind.ALL_APPS, "Приложения", 0.82f, navIconDp, bindLiveRefs,
                v -> triggerAllAppsAction(), null);
        View carSettings = addNavButton(context, row, BarIcons.Kind.CAR_SETTINGS, "Настройки авто", 0.82f, navIconDp, bindLiveRefs,
                v -> {
                    if (SystemActions.isCarSettingsVisible(lastWindowState)) {
                        performBack();
                    } else {
                        SystemActions.openCarSettings(safeContext);
                    }
                }, null);

        // Customizable app shortcut slots: Navigator, Music, Custom App 1..3
        ImageView[] navImgOut = new ImageView[1];
        BarIcons.IconDrawable[] navFbOut = new BarIcons.IconDrawable[1];
        View scNav = addShortcutButton(context, row, BarIcons.Kind.NAV, "Навигатор",
                navImgOut, navFbOut, bindLiveRefs, () -> launchShortcutSlot(config.bottomShortcutNavTarget));

        ImageView[] musicImgOut = new ImageView[1];
        BarIcons.IconDrawable[] musicFbOut = new BarIcons.IconDrawable[1];
        View scMusic = addShortcutButton(context, row, BarIcons.Kind.MUSIC, "Музыка",
                musicImgOut, musicFbOut, bindLiveRefs, () -> launchShortcutSlot(config.bottomShortcutMusicTarget));

        ImageView[] customImgOut = new ImageView[1];
        BarIcons.IconDrawable[] customFbOut = new BarIcons.IconDrawable[1];
        View scCustom = addShortcutButton(context, row, BarIcons.Kind.SHORTCUT, "Своё приложение 1",
                customImgOut, customFbOut, bindLiveRefs, () -> launchShortcutSlot(config.bottomShortcutCustomTarget));

        ImageView[] custom2ImgOut = new ImageView[1];
        BarIcons.IconDrawable[] custom2FbOut = new BarIcons.IconDrawable[1];
        View scCustom2 = addShortcutButton(context, row, BarIcons.Kind.PHONE, "Своё приложение 2",
                custom2ImgOut, custom2FbOut, bindLiveRefs, () -> launchShortcutSlot(config.bottomShortcutCustom2Target));

        ImageView[] custom3ImgOut = new ImageView[1];
        BarIcons.IconDrawable[] custom3FbOut = new BarIcons.IconDrawable[1];
        View scCustom3 = addShortcutButton(context, row, BarIcons.Kind.CAMERA, "Своё приложение 3",
                custom3ImgOut, custom3FbOut, bindLiveRefs, () -> launchShortcutSlot(config.bottomShortcutCustom3Target));

        // Climate cluster: [Driver Temp] [Climate button] [Passenger Temp]
        TempControls leftTempCtl = buildTempGroup(context, HvacControl.AREA_DRIVER, "Температура водителя",
                bindLiveRefs);
        LinearLayout leftTemp = leftTempCtl.group;
        row.addView(leftTemp, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 2.65f));
        applyTempControlsStyle(leftTempCtl);

        View climate = addNavButton(context, row, BarIcons.Kind.CLIMATE, "Климат", 0.88f, climateIconDp, bindLiveRefs,
                v -> triggerClimateAction(),
                this::triggerClimatePowerToggle);

        TempControls rightTempCtl = buildTempGroup(context, HvacControl.AREA_PASSENGER, "Температура пассажира",
                bindLiveRefs);
        LinearLayout rightTemp = rightTempCtl.group;
        row.addView(rightTemp, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 2.65f));
        applyTempControlsStyle(rightTempCtl);

        // Volume group: [-] [Mute / Level] [+] or compact [Icon + Level] with vertical popup
        LinearLayout volGroup = new LinearLayout(context);
        volGroup.setOrientation(LinearLayout.HORIZONTAL);
        volGroup.setGravity(Gravity.CENTER);
        boolean compactVol = config != null && config.bottomVolumeCompact;
        row.addView(volGroup, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, compactVol ? 0.95f : 1.95f));

        int volStepIconDp = scaledDp(46);
        View volDown = addNavButton(context, volGroup, BarIcons.Kind.VOL_DOWN, "Тише", 0.50f, volStepIconDp, bindLiveRefs,
                v -> {
                    SystemActions.adjustVolume(safeContext, AudioManager.ADJUST_LOWER);
                    handler.postDelayed(this::refreshVolumeDisplay, 120);
                }, null);

        // Central mute + level button (compact mode: tap -> vertical popup, long-press -> mute)
        LinearLayout muteBtn = new LinearLayout(context);
        muteBtn.setOrientation(LinearLayout.HORIZONTAL);
        muteBtn.setGravity(Gravity.CENTER);
        muteBtn.setContentDescription("Звук");
        muteBtn.setOnClickListener(v -> {
            if (config != null && config.bottomVolumeCompact) {
                volumePopup.toggle(muteBtn, preview);
            } else {
                SystemActions.adjustVolume(safeContext, AudioManager.ADJUST_TOGGLE_MUTE);
                handler.postDelayed(this::refreshVolumeDisplay, 120);
            }
        });
        muteBtn.setOnLongClickListener(v -> {
            if (config != null && config.bottomVolumeCompact) {
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                if (!carVolume.toggleGroupMute(SystemActions.CAR_GROUP_MEDIA)) {
                    SystemActions.adjustVolume(safeContext, AudioManager.ADJUST_TOGGLE_MUTE, 0);
                }
                handler.postDelayed(this::refreshVolumeDisplay, 120);
                return true;
            }
            showDiagnostics();
            return true;
        });

        BarIcons.IconDrawable speaker = BarIcons.of(BarIcons.Kind.VOLUME, Color.WHITE);
        BarIcons.IconDrawable mute = BarIcons.of(BarIcons.Kind.VOLUME_MUTE, Color.WHITE);
        ImageView muteImg = new ImageView(context);
        muteImg.setImageDrawable(speaker);
        int speakerDp = scaledDp(42);
        muteBtn.addView(muteImg, new LinearLayout.LayoutParams(dp(speakerDp), dp(speakerDp)));

        TextView levelTxt = new TextView(context);
        levelTxt.setTextSize(TypedValue.COMPLEX_UNIT_SP, valueTextSizeSp());
        levelTxt.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        levelTxt.setIncludeFontPadding(false);
        levelTxt.setSingleLine(true);
        LinearLayout.LayoutParams lvlLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lvlLp.leftMargin = dp(Math.max(3, scaledDp(5)));
        muteBtn.addView(levelTxt, lvlLp);

        volGroup.addView(muteBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.95f));

        View volUp = addNavButton(context, volGroup, BarIcons.Kind.VOL_UP, "Громче", 0.50f, volStepIconDp, bindLiveRefs,
                v -> {
                    SystemActions.adjustVolume(safeContext, AudioManager.ADJUST_RAISE);
                    handler.postDelayed(this::refreshVolumeDisplay, 120);
                }, null);

        if (compactVol) {
            volDown.setVisibility(View.GONE);
            volUp.setVisibility(View.GONE);
        }

        if (bindLiveRefs) {
            bottomElements.put("back", back);
            bottomElements.put("home", home);
            bottomElements.put("recents", recents);
            bottomElements.put("all_apps", allApps);
            bottomElements.put("car_settings", carSettings);
            bottomElements.put("shortcut_nav", scNav);
            bottomElements.put("shortcut_music", scMusic);
            bottomElements.put("shortcut_custom", scCustom);
            bottomElements.put("shortcut_custom2", scCustom2);
            bottomElements.put("shortcut_custom3", scCustom3);
            bottomElements.put("temp_left", leftTemp);
            bottomElements.put("climate", climate);
            bottomElements.put("temp_right", rightTemp);
            bottomElements.put("volume", volGroup);

            shortcutNavImg = navImgOut[0];
            shortcutNavFallback = navFbOut[0];
            shortcutMusicImg = musicImgOut[0];
            shortcutMusicFallback = musicFbOut[0];
            shortcutCustomImg = customImgOut[0];
            shortcutCustomFallback = customFbOut[0];
            shortcutCustom2Img = custom2ImgOut[0];
            shortcutCustom2Fallback = custom2FbOut[0];
            shortcutCustom3Img = custom3ImgOut[0];
            shortcutCustom3Fallback = custom3FbOut[0];
            tempLeftView = leftTempCtl.value;
            tempRightView = rightTempCtl.value;
            tempLeftControls = leftTempCtl;
            tempRightControls = rightTempCtl;
            volGroupView = volGroup;
            volDownBtnView = volDown;
            volUpBtnView = volUp;
            volSpeakerIcon = speaker;
            volMuteIcon = mute;
            themedIcons.add(speaker);
            themedIcons.add(mute);
            themedTexts.add(levelTxt);
            muteIconView = muteImg;
            volLevelView = levelTxt;
            rippleButtons.add(muteBtn);

            applyElementVisibility();
            applyVolumeStyle();
            applyTempStyle();
            refreshShortcutIcons();
            applyCurrentTheme();
            refreshVolumeDisplay();
            updateHvacViews(hvacControl.getDriverTemp(), hvacControl.getPassengerTemp(), hvacControl.getPowerOn());
        }
        return root;
    }

    private void performBack() {
        if (safeContext instanceof AccessibilityService service) {
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
        } else {
            SystemActions.pressBack();
        }
    }

    private void triggerAllAppsAction() {
        if (config != null && !config.bottomAllAppsTarget.isEmpty()) {
            if (SystemActions.isTargetVisible(lastWindowState, config.bottomAllAppsTarget)) {
                performBack();
            } else {
                SystemActions.launchTarget(safeContext, config.bottomAllAppsTarget);
            }
        } else {
            SystemActions.openAllApps(safeContext);
        }
    }

    private void triggerClimateAction() {
        if (config != null && !config.bottomClimateTarget.isEmpty()) {
            if (SystemActions.isTargetVisible(lastWindowState, config.bottomClimateTarget)) {
                performBack();
            } else {
                SystemActions.launchTarget(safeContext, config.bottomClimateTarget);
            }
        } else {
            SystemActions.toggleClimate(safeContext, lastWindowState);
        }
    }

    private boolean triggerClimatePowerToggle(View v) {
        if (v != null) v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        hvacControl.togglePower();
        return true;
    }

    private boolean hasHvacControls() {
        return config != null && (config.bottomTempLeft || config.bottomTempRight || config.bottomClimate);
    }

    private void applyVolumeStyle() {
        boolean compact = config != null && config.bottomVolumeCompact;
        if (volDownBtnView != null) volDownBtnView.setVisibility(compact ? View.GONE : View.VISIBLE);
        if (volUpBtnView != null) volUpBtnView.setVisibility(compact ? View.GONE : View.VISIBLE);
        if (volGroupView != null) {
            ViewGroup.LayoutParams raw = volGroupView.getLayoutParams();
            if (raw instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) raw;
                float targetWeight = compact ? 0.95f : 1.95f;
                if (lp.weight != targetWeight) {
                    lp.weight = targetWeight;
                    volGroupView.setLayoutParams(lp);
                }
            }
        }
        if (!compact) volumePopup.dismiss();
    }

    private void launchShortcutSlot(String target) {
        if (target == null || target.isEmpty()) {
            SystemActions.toast(safeContext, "Назначьте приложение в настройках «Бары»");
            return;
        }
        SystemActions.launchTarget(safeContext, target);
    }

    private View addShortcutButton(Context context, LinearLayout parent, BarIcons.Kind fallbackKind,
                                   String contentDesc, ImageView[] imgOut, BarIcons.IconDrawable[] fbOut,
                                   boolean bindLiveRefs, Runnable onClick) {
        FrameLayout btn = new FrameLayout(context);
        btn.setContentDescription(contentDesc);
        btn.setOnClickListener(v -> onClick.run());

        BarIcons.IconDrawable fallback = BarIcons.of(fallbackKind, Color.WHITE);
        ImageView img = new ImageView(context);
        img.setScaleType(ImageView.ScaleType.FIT_CENTER);
        img.setImageDrawable(fallback);
        int fbSize = dp(scaledDp(60));
        btn.addView(img, new FrameLayout.LayoutParams(fbSize, fbSize, Gravity.CENTER));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.9f);
        lp.leftMargin = dp(2);
        lp.rightMargin = dp(2);
        parent.addView(btn, lp);

        imgOut[0] = img;
        fbOut[0] = fallback;
        if (bindLiveRefs) {
            themedIcons.add(fallback);
            rippleButtons.add(btn);
        }
        return btn;
    }

    private void refreshShortcutIcons() {
        updateShortcutIcon(shortcutNavImg, shortcutNavFallback, config.bottomShortcutNavTarget,
                config.bottomShortcutNavIcon, BarIcons.Kind.NAV);
        updateShortcutIcon(shortcutMusicImg, shortcutMusicFallback, config.bottomShortcutMusicTarget,
                config.bottomShortcutMusicIcon, BarIcons.Kind.MUSIC);
        updateShortcutIcon(shortcutCustomImg, shortcutCustomFallback, config.bottomShortcutCustomTarget,
                config.bottomShortcutCustomIcon, BarIcons.Kind.SHORTCUT);
        updateShortcutIcon(shortcutCustom2Img, shortcutCustom2Fallback, config.bottomShortcutCustom2Target,
                config.bottomShortcutCustom2Icon, BarIcons.Kind.PHONE);
        updateShortcutIcon(shortcutCustom3Img, shortcutCustom3Fallback, config.bottomShortcutCustom3Target,
                config.bottomShortcutCustom3Icon, BarIcons.Kind.CAMERA);
    }

    private void updateShortcutIcon(ImageView img, BarIcons.IconDrawable fallback, String target,
                                    String iconId, BarIcons.Kind defaultKind) {
        if (img == null) return;
        if (fallback != null) {
            fallback.setIcon(BarIcons.shortcutKind(iconId, defaultKind),
                    BarIcons.loadCustomIcon(safeContext, iconId));
        }
        Drawable appIcon = (config != null && config.bottomShortcutsMonochrome)
                ? null
                : SystemActions.loadTargetIcon(safeContext, target);
        int size = dp(scaledDp(appIcon != null ? 68 : 60));
        ViewGroup.LayoutParams lp = img.getLayoutParams();
        if (lp != null && (lp.width != size || lp.height != size)) {
            lp.width = size;
            lp.height = size;
            img.setLayoutParams(lp);
        }
        img.setImageDrawable(appIcon != null ? appIcon : fallback);
    }

    private static final class TempGroupLayout extends LinearLayout {
        int maxWidthPx;

        TempGroupLayout(Context context) {
            super(context);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER);
            setClipChildren(false);
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int mode = MeasureSpec.getMode(widthSpec);
            int size = MeasureSpec.getSize(widthSpec);
            int pad = (maxWidthPx > 0 && mode == MeasureSpec.EXACTLY && size > maxWidthPx)
                    ? (size - maxWidthPx) / 2 : 0;
            if (getPaddingLeft() != pad || getPaddingRight() != pad) {
                setPadding(pad, 0, pad, 0);
            }
            super.onMeasure(widthSpec, heightSpec);
        }
    }

    private static final class TempControls {
        final TempGroupLayout group;
        final FrameLayout downBtn;
        final FrameLayout valBtn;
        final FrameLayout upBtn;
        final ImageView downImg;
        final ImageView upImg;
        final BarIcons.IconDrawable downIcon;
        final BarIcons.IconDrawable upIcon;
        final TextView value;

        TempControls(TempGroupLayout group, FrameLayout downBtn, FrameLayout valBtn, FrameLayout upBtn,
                     ImageView downImg, ImageView upImg,
                     BarIcons.IconDrawable downIcon, BarIcons.IconDrawable upIcon, TextView value) {
            this.group = group;
            this.downBtn = downBtn;
            this.valBtn = valBtn;
            this.upBtn = upBtn;
            this.downImg = downImg;
            this.upImg = upImg;
            this.downIcon = downIcon;
            this.upIcon = upIcon;
            this.value = value;
        }
    }

    private void applyTempStyle() {
        applyTempControlsStyle(tempLeftControls);
        applyTempControlsStyle(tempRightControls);
    }

    private void applyTempControlsStyle(TempControls controls) {
        if (controls == null) return;
        int style = config != null && config.options != null
                ? config.options.getInt(BarOptions.BOTTOM_TEMP_STYLE, 0) : 0;
        if (style < 0 || style > 2) style = 0;
        int spacingPct = config != null && config.options != null
                ? Math.max(0, Math.min(100, config.options.getInt(BarOptions.BOTTOM_TEMP_SPACING, 100))) : 100;
        float t = spacingPct / 100f;

        BarIcons.Kind downKind = style == 1 ? BarIcons.Kind.TEMP_DOWN
                : style == 2 ? BarIcons.Kind.TEMP_CHEVRON_DOWN : BarIcons.Kind.VOL_DOWN;
        BarIcons.Kind upKind = style == 1 ? BarIcons.Kind.TEMP_UP
                : style == 2 ? BarIcons.Kind.TEMP_CHEVRON_UP : BarIcons.Kind.VOL_UP;
        controls.downIcon.setIcon(downKind, null);
        controls.upIcon.setIcon(upKind, null);

        float groupWeight = 1.95f + 0.70f * t;
        updateWeight(controls.group, groupWeight);
        float stepWeight = 0.56f + 0.06f * t;
        float valWeight = 1.05f + 0.25f * t;
        updateWeight(controls.downBtn, stepWeight);
        updateWeight(controls.valBtn, valWeight);
        updateWeight(controls.upBtn, stepWeight);

        int maxW = spacingPct >= 100 ? 0 : dp(Math.round((204f + 106f * t) * contentScale()));
        if (controls.group.maxWidthPx != maxW) {
            controls.group.maxWidthPx = maxW;
            controls.group.requestLayout();
        }

        float shift = dp(Math.round((1f - t) * scaledDp(style == 1 ? 16 : 10)));
        controls.downImg.setTranslationX(shift);
        controls.upImg.setTranslationX(-shift);
    }

    private static void updateWeight(View view, float targetWeight) {
        ViewGroup.LayoutParams raw = view.getLayoutParams();
        if (raw instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) raw;
            if (Math.abs(lp.weight - targetWeight) > 0.001f) {
                lp.weight = targetWeight;
                view.setLayoutParams(lp);
            }
        }
    }

    private TempControls buildTempGroup(Context context, int area, String labelDesc,
                                        boolean bindLiveRefs) {
        TempGroupLayout group = new TempGroupLayout(context);

        int tempIconDp = scaledDp(58);
        FrameLayout downBtn = (FrameLayout) addNavButton(context, group, BarIcons.Kind.VOL_DOWN,
                labelDesc + " меньше", 0.62f, tempIconDp, bindLiveRefs,
                v -> hvacControl.stepTemperature(area, -HvacControl.TEMP_STEP), null);
        downBtn.setClipChildren(false);
        ImageView downImg = (ImageView) downBtn.getChildAt(0);
        BarIcons.IconDrawable downIcon = (BarIcons.IconDrawable) downImg.getDrawable();

        FrameLayout valBtn = new FrameLayout(context);
        valBtn.setContentDescription(labelDesc);
        valBtn.setOnClickListener(v -> triggerClimateAction());
        valBtn.setOnLongClickListener(this::triggerClimatePowerToggle);

        TextView value = new TextView(context);
        value.setText("--°");
        value.setTextSize(TypedValue.COMPLEX_UNIT_SP, valueTextSizeSp());
        value.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        value.setIncludeFontPadding(false);
        value.setSingleLine(true);
        value.setGravity(Gravity.CENTER);
        valBtn.addView(value, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        group.addView(valBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.30f));

        FrameLayout upBtn = (FrameLayout) addNavButton(context, group, BarIcons.Kind.VOL_UP,
                labelDesc + " больше", 0.62f, tempIconDp, bindLiveRefs,
                v -> hvacControl.stepTemperature(area, HvacControl.TEMP_STEP), null);
        upBtn.setClipChildren(false);
        ImageView upImg = (ImageView) upBtn.getChildAt(0);
        BarIcons.IconDrawable upIcon = (BarIcons.IconDrawable) upImg.getDrawable();

        if (bindLiveRefs) {
            themedTexts.add(value);
            rippleButtons.add(valBtn);
        }
        return new TempControls(group, downBtn, valBtn, upBtn, downImg, upImg, downIcon, upIcon, value);
    }

    private void applyElementVisibility() {
        if (navRowView == null || bottomElements.isEmpty()) return;
        navRowView.removeAllViews();
        navRowView.percent = config.bottomWidths;
        navRowView.zoneTransparency = config.options.getInt(BarOptions.ZONES, 100);
        for (String id : BarOptions.ACTIONS) {
            FrameLayout button = (FrameLayout) bottomElements.get(id);
            ImageView image = (ImageView) button.getChildAt(0);
            BarIcons.IconDrawable icon = (BarIcons.IconDrawable) image.getDrawable();
            String iconId = config.options.getString(BarOptions.icon(id));
            icon.setIcon(BarIcons.shortcutKind(iconId, (BarIcons.Kind) image.getTag()),
                    BarIcons.loadCustomIcon(safeContext, iconId));
        }
        verticalDividers.clear();
        int dividerColor = lightStyle ? 0x22000000 : 0x26FFFFFF;

        String prevVisibleGroup = null;
        for (String id : config.bottomOrder) {
            if (BarOrder.CENTER.equals(id) || BarOrder.RIGHT.equals(id)) {
                if (BarOrder.CENTER.equals(id)) navRowView.centerStart = navRowView.getChildCount();
                else navRowView.rightStart = navRowView.getChildCount();
                prevVisibleGroup = null;
                continue;
            }
            if (id.startsWith(BarOrder.DIVIDER)) {
                addDivider(safeContext, navRowView, true).setBackgroundColor(dividerColor);
                prevVisibleGroup = null;
                continue;
            }
            View view = bottomElements.get(id);
            if (view == null) continue;
            boolean visible = isBottomElementVisible(id);
            view.setVisibility(visible ? View.VISIBLE : View.GONE);
            if (visible) {
                String group = bottomElementGroup(id);
                if (prevVisibleGroup != null && !prevVisibleGroup.equals(group)) {
                    View div = addDivider(safeContext, navRowView, true);
                    div.setBackgroundColor(dividerColor);
                }
                prevVisibleGroup = group;
            }
            navRowView.addView(view);
        }
    }

    private boolean isBottomElementVisible(String id) {
        switch (id) {
            case "back": return config.bottomBack;
            case "home": return config.bottomHome;
            case "recents": return config.bottomRecents;
            case "all_apps": return config.bottomAllApps;
            case "car_settings": return config.bottomCarSettings;
            case "shortcut_nav": return config.bottomShortcutNav;
            case "shortcut_music": return config.bottomShortcutMusic;
            case "shortcut_custom": return config.bottomShortcutCustom;
            case "shortcut_custom2": return config.bottomShortcutCustom2;
            case "shortcut_custom3": return config.bottomShortcutCustom3;
            case "temp_left": return config.bottomTempLeft;
            case "climate": return config.bottomClimate;
            case "temp_right": return config.bottomTempRight;
            case "volume": return config.bottomVolume;
            default: return false;
        }
    }

    private static String bottomElementGroup(String id) {
        switch (id) {
            case "shortcut_nav":
            case "shortcut_music":
            case "shortcut_custom":
            case "shortcut_custom2":
            case "shortcut_custom3":
                return "SHORTCUT";
            case "temp_left":
            case "climate":
            case "temp_right":
                return "CLIMATE";
            case "volume":
                return "VOLUME";
            default:
                return "NAV";
        }
    }

    private void startTempRefresh() {
        handler.removeCallbacks(tempRefreshTask);
        if (hasHvacControls()) {
            hvacControl.refreshAsync();
        }
        handler.postDelayed(tempRefreshTask, TEMP_REFRESH_INTERVAL_MS);
    }

    private void updateHvacViews(float driverTemp, float passengerTemp, Boolean powerOn) {
        boolean off = Boolean.FALSE.equals(powerOn);
        if (tempLeftView != null) {
            tempLeftView.setText(HvacControl.formatTemp(driverTemp, powerOn));
            tempLeftView.setAlpha(off ? 0.55f : 1f);
        }
        if (tempRightView != null) {
            tempRightView.setText(HvacControl.formatTemp(passengerTemp, powerOn));
            tempRightView.setAlpha(off ? 0.55f : 1f);
        }
        if (climateIcon != null) {
            climateIcon.setSignalState(!off, off ? 0 : 1, false, 0);
            climateIcon.setSlashed(off);
        }
    }

    private View addNavButton(Context context, LinearLayout parent, BarIcons.Kind iconKind,
                              String contentDesc, float weight, int iconDp, boolean bindLiveRefs,
                              View.OnClickListener onClick, View.OnLongClickListener onLongClick) {
        FrameLayout btn = new FrameLayout(context);
        btn.setContentDescription(contentDesc);
        btn.setOnClickListener(onClick);
        if (onLongClick != null) btn.setOnLongClickListener(onLongClick);

        BarIcons.IconDrawable icon = BarIcons.of(iconKind, Color.WHITE);
        ImageView img = new ImageView(context);
        img.setImageDrawable(icon);
        img.setTag(iconKind);
        btn.addView(img, new FrameLayout.LayoutParams(dp(iconDp), dp(iconDp), Gravity.CENTER));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
        lp.leftMargin = dp(2);
        lp.rightMargin = dp(2);
        parent.addView(btn, lp);

        if (bindLiveRefs) {
            if (iconKind == BarIcons.Kind.BACK) backIcon = img;
            if (iconKind == BarIcons.Kind.CLIMATE) climateIcon = icon;
            themedIcons.add(icon);
            rippleButtons.add(btn);
        }
        return btn;
    }

    private View addDivider(Context context, LinearLayout parent, boolean bindLiveRefs) {
        View divider = new View(context);
        if (config.options.getBoolean(BarOptions.SPACES)) divider.setVisibility(View.INVISIBLE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Math.max(1, dp(1)), dp(scaledDp(58)));
        lp.leftMargin = dp(6);
        lp.rightMargin = dp(6);
        parent.addView(divider, lp);
        if (bindLiveRefs) verticalDividers.add(divider);
        return divider;
    }

    private boolean isOnHome() {
        return lastWindowState.isHomeScreen()
                || (lastWindowState.packageName.isEmpty() && config.onHomeHint);
    }

    private void applyCurrentTheme() {
        boolean windowLight = lastWindowState.isNavLightStyle(safeContext);
        BarAppearance.Resolved r = BarAppearance.resolve(
                config.bottomTheme == BarConfig.THEME_ATLAS,
                config.bottomTransparency,
                isOnHome(),
                sampling.hasSample(),
                sampling.isLight(),
                sampling.isEmpty(),
                windowLight,
                BarConfig.isSystemNight(safeContext),
                config.atlasThemeMode,
                NEUTRAL_LIGHT, NEUTRAL_DARK,
                config.atlasDay, config.atlasNight);
        boolean light = r.light;
        this.lightStyle = light;
        if (navRowView != null) navRowView.lightZones = light;
        int bgColor = BarConfig.background(r.surface, r.transparency);
        int fgColor = r.primary;
        int dividerColor = light ? 0x22000000 : 0x26FFFFFF;
        int rippleColor = light ? 0x22000000 : 0x2EFFFFFF;

        if (barBackgroundView != null) barBackgroundView.setBackgroundColor(bgColor);
        if (topDividerView != null) topDividerView.setBackgroundColor(dividerColor);
        for (BarIcons.IconDrawable icon : themedIcons) icon.setIconColor(fgColor);
        for (TextView tv : themedTexts) tv.setTextColor(fgColor);
        for (View d : verticalDividers) d.setBackgroundColor(dividerColor);
        for (View btn : rippleButtons) btn.setBackground(createButtonRipple(rippleColor));
        volumePopup.setAppearance(light, r.surface, fgColor, r.accent, actualBarHeightPx);
    }

    private Drawable createButtonRipple(int rippleColor) {
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(22));
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), null, mask);
    }

    void refreshVolumeDisplay() {
        try {
            if (volLevelView == null || muteIconView == null) return;
            SystemActions.VolumeState car = carVolume.readGroup(SystemActions.CAR_GROUP_MEDIA);
            SystemActions.VolumeState vol = car != null ? car : SystemActions.readVolume(safeContext);
            if (vol.muted) {
                muteIconView.setImageDrawable(volMuteIcon);
            } else {
                if (volSpeakerIcon != null) volSpeakerIcon.setSignalState(true, vol.isLoud() ? 2 : 1, false, 0);
                muteIconView.setImageDrawable(volSpeakerIcon);
            }
            volLevelView.setText(vol.label());
            volumePopup.updateVolume(vol);
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "NavBar refreshVolumeDisplay failed", t);
        }
    }

    private void registerVolumeReceiver() {
        carVolume.start();
        if (!volumeReceiverRegistered) {
            try {
                IntentFilter filter = new IntentFilter();
                filter.addAction(ACTION_VOLUME_CHANGED);
                filter.addAction(ACTION_STREAM_MUTE_CHANGED);
                safeContext.registerReceiver(volumeReceiver, filter);
                volumeReceiverRegistered = true;
            } catch (Throwable t) {
                Log.w(SystemActions.TAG, "NavBar failed to register volume receiver", t);
            }
        }
        if (!volumeObserverRegistered) {
            try {
                safeContext.getContentResolver().registerContentObserver(
                        Settings.System.getUriFor(SystemActions.CAR_MEDIA_VOLUME_KEY), false, volumeObserver);
                safeContext.getContentResolver().registerContentObserver(
                        Settings.System.getUriFor(SystemActions.CAR_MEDIA_MUTE_KEY), false, volumeObserver);
                volumeObserverRegistered = true;
            } catch (Throwable t) {
                Log.w(SystemActions.TAG, "NavBar failed to register volume observer", t);
            }
        }
    }

    private void unregisterVolumeReceiver() {
        carVolume.stop();
        if (volumeReceiverRegistered) {
            try {
                safeContext.unregisterReceiver(volumeReceiver);
            } catch (Throwable ignored) {
            }
            volumeReceiverRegistered = false;
        }
        if (volumeObserverRegistered) {
            try {
                safeContext.getContentResolver().unregisterContentObserver(volumeObserver);
            } catch (Throwable ignored) {
            }
            volumeObserverRegistered = false;
        }
    }

    private String statusDiagnostics() {
        String policy;
        try {
            policy = Settings.Global.getString(safeContext.getContentResolver(), "policy_control");
        } catch (SecurityException e) {
            policy = "<access denied>";
        }
        String result = "policy_control=" + policy;
        StatusBarView bar = MainActivity.currentStatusBar();
        if (bar == null || !bar.isAttachedToWindow()) {
            return result + "\nStatusBar: " + (bar == null ? "missing" : "detached");
        }
        int[] xy = new int[2];
        bar.getLocationOnScreen(xy);
        Rect visible = new Rect();
        boolean intersects = bar.getGlobalVisibleRect(visible);
        result += "\nStatusBar: shown=" + bar.isShown() + " alpha=" + bar.getAlpha()
                + " xy=(" + xy[0] + "," + xy[1] + ") size=" + bar.getWidth() + "x" + bar.getHeight()
                + " clippedSize=" + (intersects ? visible.width() + "x" + visible.height() : "empty");
        WindowInsets insets = bar.getRootWindowInsets();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && insets != null) {
            int type = WindowInsets.Type.statusBars();
            return result + "\nstatusBars(): visible=" + insets.isVisible(type)
                    + " top=" + insets.getInsets(type).top
                    + " ignoredVisibilityTop=" + insets.getInsetsIgnoringVisibility(type).top;
        }
        return result + "\nstatusBars(): unavailable";
    }

    String buildDiagnosticsText() {
        DisplayMetrics dm = safeContext.getResources().getDisplayMetrics();
        String typeDesc = activeWindowType == TYPE_NAVIGATION_BAR ? "2019 (TYPE_NAVIGATION_BAR)"
                : activeWindowType == TYPE_OEM_DOCK ? "2059 (geely_dock OEM)"
                : activeWindowType == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY ? "2038 (overlay)"
                : activeWindowType + " (detached)";
        return statusDiagnostics() + "\nUID: " + Process.myUid() + " | PID: " + Process.myPid()
                + "\nNavWindow: " + typeDesc
                + (preview ? "\nExtra inset: unavailable in preview"
                        : attachedInset == ITYPE_NAVIGATION_BAR ? "\nОсновная навигация (1): attached"
                        : "\nДополнительная навигация (" + ITYPE_EXTRA_NAVIGATION_BAR + "): "
                        + (config.autoInset ? (attachedInset != NO_INSET ? "attached" : "fallback") : "off"))
                + "\nPreferred: " + (preview ? "2038" : !config.autoInset && preferTypeNavBar ? "2019" : "2059")
                + " | Fallback: " + fallbackReason
                + "\nnavigation_bar_height: " + navBarHeightResPx + "px | Bar: " + actualBarHeightPx + "px"
                + "\nDisplay: " + dm.widthPixels + "x" + dm.heightPixels + " @" + dm.densityDpi + "dpi"
                + "\nNavWindow insets: " + lastInsetsLog
                + "\nWindow: " + lastWindowState.summary()
                + "\nLight: " + lightStyle + " | HideNav: " + lastWindowState.isNavBarHidden()
                + " | LockVis: " + forceVisible
                + "\nSampling: " + sampling.summary();
    }

    void logDiagnostics(String reason) {
        // OneOS sets persist.log.tag=ERROR by default; emit one diagnostic summary at E on attach/request.
        Log.e(SystemActions.TAG, "[" + reason + "] " + buildDiagnosticsText().replace('\n', ' '));
    }

    void showDiagnostics() {
        String snapshot = buildDiagnosticsText();
        Log.e(SystemActions.TAG, "[User requested diagnostics] " + snapshot.replace('\n', ' '));
        dismissDiagnostics();
        if (windowManager == null) {
            SystemActions.toast(safeContext, snapshot);
            return;
        }

        LinearLayout card = new LinearLayout(safeContext);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(32), dp(26), dp(32), dp(26));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF0141923);
        bg.setCornerRadius(dp(28));
        bg.setStroke(Math.max(1, dp(1)), 0x44FFFFFF);
        card.setBackground(bg);

        TextView title = new TextView(safeContext);
        title.setText("Atlas SystemUI — Диагностика");
        title.setTextColor(0xFFF8FAFC);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        card.addView(title);

        TextView body = new TextView(safeContext);
        body.setText(snapshot + "\n\nЗапрос данных WindowManager…");
        body.setTextColor(0xFFCBD5E1);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        body.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bodyLp.topMargin = dp(16);
        bodyLp.weight = 1;
        ScrollView scroll = new ScrollView(safeContext);
        scroll.addView(body);
        card.addView(scroll, bodyLp);

        LinearLayout actions = new LinearLayout(safeContext);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionsLp.topMargin = dp(22);
        card.addView(actions, actionsLp);

        String switchLabel = preferTypeNavBar ? "Режим 2059 (OEM)" : "Режим 2019 (NavBar)";
        if (config.autoInset) {
            switchLabel = attachedInset == ITYPE_NAVIGATION_BAR
                    ? "На дополнительную (" + ITYPE_EXTRA_NAVIGATION_BAR + ")" : "На основную (1)";
        }
        if (!preview) actions.addView(makeDiagButton(switchLabel, 0xFF2563EB, v -> {
            dismissDiagnostics();
            if (config.autoInset) {
                attachOrRecreate(attachedInset != ITYPE_NAVIGATION_BAR);
            } else {
                preferTypeNavBar = !preferTypeNavBar;
                attachOrRecreate();
            }
            showDiagnostics();
        }));

        LinearLayout.LayoutParams lockLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lockLp.leftMargin = dp(14);
        actions.addView(makeDiagButton(forceVisible ? "Автоскрытие" : "Всегда виден", 0xFF334155, v -> {
            forceVisible = !forceVisible;
            applyWindowState(lastWindowState);
            dismissDiagnostics();
            showDiagnostics();
        }), lockLp);

        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        closeLp.leftMargin = dp(14);
        actions.addView(makeDiagButton("Закрыть", 0xFF475569, v -> dismissDiagnostics()), closeLp);

        int screenWidth = safeContext.getResources().getDisplayMetrics().widthPixels;
        int diagWidth = screenWidth > 0 ? Math.min(dp(960), Math.max(dp(560), screenWidth - dp(48))) : dp(960);
        int[] overlayTypes = preview
                ? new int[]{WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY}
                : new int[]{TYPE_OEM_DOCK, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY};
        for (int type : overlayTypes) {
            try {
                WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                        diagWidth,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        type,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                        PixelFormat.TRANSLUCENT
                );
                lp.gravity = Gravity.CENTER;
                if (type == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY) {
                    lp.packageName = safeContext.getPackageName();
                } else {
                    lp.token = new Binder();
                    lp.packageName = "com.android.systemui";
                }
                lp.setTitle("AtlasSystemUIDiag");
                windowManager.addView(card, lp);
                diagOverlayView = card;
                int displayId = windowManager.getDefaultDisplay().getDisplayId();
                new Thread(() -> {
                    String details = WindowDiagnostics.read(displayId);
                    card.post(() -> {
                        if (diagOverlayView == card) body.setText(snapshot + "\n\n" + details);
                    });
                }, "AtlasWindowDiagnostics").start();
                return;
            } catch (Throwable t) {
                Log.e(SystemActions.TAG, "Failed to show diagnostics overlay with type=" + type, t);
            }
        }
        SystemActions.toast(safeContext, "UID=" + Process.myUid() + " type=" + activeWindowType
                + " navH=" + navBarHeightResPx + "px");
    }

    private TextView makeDiagButton(String label, int color, View.OnClickListener onClick) {
        TextView btn = new TextView(safeContext);
        btn.setText(label);
        btn.setTextColor(Color.WHITE);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        btn.setPadding(dp(24), dp(16), dp(24), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(18));
        btn.setBackground(bg);
        btn.setOnClickListener(onClick);
        return btn;
    }

    void dismissDiagnostics() {
        View old = diagOverlayView;
        diagOverlayView = null;
        if (old != null && windowManager != null) {
            try {
                windowManager.removeViewImmediate(old);
            } catch (Throwable t) {
                try {
                    windowManager.removeView(old);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    @SuppressWarnings("deprecation")
    private static String describeInsets(WindowInsets insets) {
        if (insets == null) return "null";
        return "sys=[" + insets.getSystemWindowInsetLeft() + "," + insets.getSystemWindowInsetTop()
                + "," + insets.getSystemWindowInsetRight() + "," + insets.getSystemWindowInsetBottom()
                + "] stable=[" + insets.getStableInsetLeft() + "," + insets.getStableInsetTop()
                + "," + insets.getStableInsetRight() + "," + insets.getStableInsetBottom() + "]";
    }

    private int dp(int value) {
        return Math.round(value * safeContext.getResources().getDisplayMetrics().density);
    }
}
