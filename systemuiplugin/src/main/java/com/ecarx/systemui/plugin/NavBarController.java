package com.ecarx.systemui.plugin;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.hardware.display.DisplayManager;
import android.media.AudioManager;
import android.os.Binder;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Manages the custom bottom navigation bar window and compact diagnostics overlay.
 * Attempts {@code TYPE_NAVIGATION_BAR (2019)} first for true system insets, with automatic fallback
 * to OneOS OEM overlay type {@code 2059} ({@code geely_dock}) when {@code 2019} fails or conflicts.
 */
final class NavBarController {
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
    private final Handler handler = new Handler(Looper.getMainLooper());

    private View navWindowRoot;
    private ViewGroup embeddedNavHost;
    private View diagOverlayView;

    private boolean preferTypeNavBar = true;
    private int activeWindowType = 0;
    private int navBarHeightResPx = 0;
    private int actualBarHeightPx = 120;
    private String fallbackReason = "none";
    private String lastInsetsLog = "none";
    private boolean forceVisible = false;
    private boolean lightStyle = false;
    private WindowState lastWindowState = new WindowState(0, 0, "", "", 0);
    private BarConfig config = BarConfig.DEFAULT;

    // References to live-themed and configurable elements in the attached bar
    private View barBackgroundView;
    private View topDividerView;
    private final List<BarIcons.IconDrawable> themedIcons = new ArrayList<>();
    private final List<TextView> themedTexts = new ArrayList<>();
    private final List<View> verticalDividers = new ArrayList<>();
    private final List<View> rippleButtons = new ArrayList<>();
    private View btnBack;
    private View btnHome;
    private View btnRecents;
    private View btnAllApps;
    private View btnCarSettings;
    private View dividerAfterNav;
    private View btnShortcutNav;
    private ImageView shortcutNavImg;
    private BarIcons.IconDrawable shortcutNavFallback;
    private View btnShortcutMusic;
    private ImageView shortcutMusicImg;
    private BarIcons.IconDrawable shortcutMusicFallback;
    private View btnShortcutCustom;
    private ImageView shortcutCustomImg;
    private BarIcons.IconDrawable shortcutCustomFallback;
    private View dividerAfterShortcuts;
    private View tempLeftGroup;
    private View btnClimate;
    private View tempRightGroup;
    private View dividerAfterClimate;
    private View volGroupView;
    private TextView tempLeftView;
    private TextView tempRightView;
    private TextView volLevelView;
    private ImageView muteIconView;
    private BarIcons.IconDrawable volSpeakerIcon;
    private BarIcons.IconDrawable volMuteIcon;
    private boolean volumeReceiverRegistered;
    private boolean volumeObserverRegistered;

    private final Runnable tempRefreshTask = new Runnable() {
        @Override
        public void run() {
            if (navWindowRoot != null && (config.bottomTempLeft || config.bottomTempRight)) {
                hvacControl.refreshAsync();
            }
            if (navWindowRoot != null) {
                handler.postDelayed(this, TEMP_REFRESH_INTERVAL_MS);
            }
        }
    };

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
        Context host = SystemActions.getHostContext(context);
        Context displayCtx = createDefaultDisplayContext(host);
        this.safeContext = displayCtx != null ? displayCtx : host;
        this.windowManager = this.safeContext != null
                ? (WindowManager) this.safeContext.getSystemService(Context.WINDOW_SERVICE)
                : null;
        this.hvacControl = new HvacControl(this.safeContext);
        this.hvacControl.setListener(this::updateTemperatureViews);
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
        preferTypeNavBar = false;
        hvacControl.enableDemoFallback();
    }

    /** Creates or recreates the WindowManager-attached bottom navigation bar. */
    void attachOrRecreate() {
        detachNavBar();
        if (windowManager == null) {
            Log.e(SystemActions.TAG, "WindowManager is null; cannot attach NavBar");
            return;
        }

        navBarHeightResPx = SystemActions.getNavigationBarHeightPx();
        actualBarHeightPx = computeBarHeightPx(navBarHeightResPx);
        fallbackReason = "none";

        // When the system has a non-zero navigation_bar_height (e.g. via bind-mounted @idmap),
        // embed our bar into SystemUI's existing NavigationBar0 (type=2019) so DisplayPolicy
        // provides true ITYPE_NAVIGATION_BAR insets without crashing NavigationBarController.
        if (preferTypeNavBar && navBarHeightResPx > 0) {
            View embedded = tryAttachIntoSystemNavBar();
            if (embedded != null) {
                activeWindowType = TYPE_NAVIGATION_BAR;
                navWindowRoot = embedded;
                registerVolumeReceiver();
                startTempRefresh();
                applyWindowState(lastWindowState);
                logDiagnostics("NavBar embedded in NavigationBar0");
                return;
            }
        }

        int[] candidates = (preferTypeNavBar && navBarHeightResPx > 0)
                ? new int[]{TYPE_NAVIGATION_BAR, TYPE_OEM_DOCK, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY}
                : new int[]{TYPE_OEM_DOCK, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY};
        if (preferTypeNavBar && navBarHeightResPx <= 0) {
            fallbackReason = "navigation_bar_height=0px -> OEM 2059";
        }
        View attachedView = null;
        int attachedType = 0;
        for (int candidateType : candidates) {
            View candidateView = buildNavBarView(safeContext, true);
            candidateView.setOnApplyWindowInsetsListener((v, insets) -> {
                try {
                    lastInsetsLog = describeInsets(insets);
                    Log.i(SystemActions.TAG, "NavBar insets received: " + lastInsetsLog);
                } catch (Throwable ignored) {
                }
                return insets;
            });
            if (tryAddNavWindow(candidateView, candidateType)) {
                attachedView = candidateView;
                attachedType = candidateType;
                break;
            }
        }
        if (attachedView == null) {
            activeWindowType = 0;
            Log.e(SystemActions.TAG, "Failed to attach NavBar. Last: " + fallbackReason);
            return;
        }
        activeWindowType = attachedType;
        navWindowRoot = attachedView;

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

    private void detachNavBar() {
        handler.removeCallbacks(tempRefreshTask);
        unregisterVolumeReceiver();
        View old = navWindowRoot;
        ViewGroup host = embeddedNavHost;
        navWindowRoot = null;
        embeddedNavHost = null;
        if (host != null && old != null) {
            try {
                host.removeView(old);
            } catch (Throwable ignored) {
            }
        } else if (old != null && windowManager != null) {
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
        barBackgroundView = null;
        topDividerView = null;
        btnBack = null;
        btnHome = null;
        btnRecents = null;
        btnAllApps = null;
        btnCarSettings = null;
        dividerAfterNav = null;
        btnShortcutNav = null;
        shortcutNavImg = null;
        shortcutNavFallback = null;
        btnShortcutMusic = null;
        shortcutMusicImg = null;
        shortcutMusicFallback = null;
        btnShortcutCustom = null;
        shortcutCustomImg = null;
        shortcutCustomFallback = null;
        dividerAfterShortcuts = null;
        tempLeftGroup = null;
        btnClimate = null;
        tempRightGroup = null;
        dividerAfterClimate = null;
        volGroupView = null;
        tempLeftView = null;
        tempRightView = null;
        volLevelView = null;
        muteIconView = null;
    }

    /**
     * Locates SystemUI's existing {@code NavigationBar0} ({@code TYPE_NAVIGATION_BAR}) in
     * {@code WindowManagerGlobal} and embeds our bar inside it so {@code DisplayPolicy} emits real
     * {@code ITYPE_NAVIGATION_BAR} insets for apps.
     */
    @SuppressWarnings("unchecked")
    private View tryAttachIntoSystemNavBar() {
        try {
            Class<?> wmgClass = Class.forName("android.view.WindowManagerGlobal");
            Object wmg = wmgClass.getMethod("getInstance").invoke(null);
            java.lang.reflect.Field viewsField = wmgClass.getDeclaredField("mViews");
            java.lang.reflect.Field paramsField = wmgClass.getDeclaredField("mParams");
            viewsField.setAccessible(true);
            paramsField.setAccessible(true);
            List<View> views = (List<View>) viewsField.get(wmg);
            List<WindowManager.LayoutParams> params = (List<WindowManager.LayoutParams>) paramsField.get(wmg);
            if (views == null || params == null) return null;

            int count = Math.min(views.size(), params.size());
            for (int i = 0; i < count; i++) {
                View candidate = views.get(i);
                WindowManager.LayoutParams lp = params.get(i);
                if (candidate == null || lp == null || lp.type != TYPE_NAVIGATION_BAR) continue;
                CharSequence title = lp.getTitle();
                String titleStr = title == null ? "" : title.toString();
                Display disp = candidate.getDisplay();
                int displayId = disp != null ? disp.getDisplayId() : -1;
                if (displayId != Display.DEFAULT_DISPLAY && !"NavigationBar0".equals(titleStr)) {
                    continue;
                }
                if (!(candidate instanceof ViewGroup)) continue;
                ViewGroup host = (ViewGroup) candidate;
                // Remove any prior Atlas bar and hide stock children.
                for (int c = host.getChildCount() - 1; c >= 0; c--) {
                    View child = host.getChildAt(c);
                    if ("atlas_custom_navbar".equals(child.getTag())) {
                        host.removeViewAt(c);
                    } else {
                        child.setVisibility(View.GONE);
                    }
                }
                View bar = buildNavBarView(safeContext, true);
                bar.setTag("atlas_custom_navbar");
                host.addView(bar, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                host.setVisibility(View.VISIBLE);
                host.setAlpha(1f);
                if (lp.height != actualBarHeightPx) {
                    lp.height = actualBarHeightPx;
                    try {
                        windowManager.updateViewLayout(host, lp);
                    } catch (Throwable updateErr) {
                        Log.e(SystemActions.TAG, "updateViewLayout on NavigationBar0 failed", updateErr);
                    }
                }
                embeddedNavHost = host;
                fallbackReason = "embedded in " + titleStr + " (display=" + displayId + ")";
                return bar;
            }
            fallbackReason = "NavigationBar0 not found in WindowManagerGlobal (views=" + count + ")";
        } catch (Throwable t) {
            fallbackReason = "embed NavigationBar0 failed: " + t.getClass().getSimpleName() + ": " + t.getMessage();
            Log.e(SystemActions.TAG, "tryAttachIntoSystemNavBar failed", t);
        }
        return null;
    }

    private boolean tryAddNavWindow(View view, int windowType) {
        try {
            WindowManager.LayoutParams lp = createLayoutParams(windowType, actualBarHeightPx);
            windowManager.addView(view, lp);
            return true;
        } catch (Throwable t) {
            // WindowManagerGlobal may leave the failed view registered in mViews before ViewRootImpl.setView throws.
            try {
                windowManager.removeViewImmediate(view);
            } catch (Throwable ignored) {
            }
            fallbackReason = "type=" + windowType + " failed: "
                    + t.getClass().getSimpleName() + ": " + t.getMessage();
            Log.e(SystemActions.TAG, "addView failed for type=" + windowType, t);
            return false;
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
        if (windowType == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY) {
            lp.packageName = safeContext.getPackageName();
        } else {
            lp.token = new Binder();
            lp.packageName = "com.android.systemui";
        }
        lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_UNSPECIFIED;
        lp.setTitle(windowType == TYPE_NAVIGATION_BAR ? "AtlasNavBar" : "geely_dock");
        return lp;
    }

    private int computeBarHeightPx(int resHeightPx) {
        int minPx = dp(108);
        int maxPx = dp(152);
        if (resHeightPx >= minPx && resHeightPx <= maxPx) {
            return resHeightPx;
        }
        return dp(120);
    }

    void applyConfig(BarConfig newConfig) {
        this.config = newConfig != null ? newConfig : BarConfig.DEFAULT;
        applyElementVisibility();
        refreshShortcutIcons();
        if (navWindowRoot != null && (config.bottomTempLeft || config.bottomTempRight)) {
            hvacControl.refreshAsync();
        }
    }

    void applyWindowState(WindowState state) {
        if (state == null) return;
        boolean leftHvac = SystemActions.HVAC_PACKAGE.equals(lastWindowState.packageName)
                && !SystemActions.HVAC_PACKAGE.equals(state.packageName);
        lastWindowState = state;
        boolean light = state.isNavLightStyle(safeContext);
        applyTheme(light);

        if (leftHvac && navWindowRoot != null && (config.bottomTempLeft || config.bottomTempRight)) {
            hvacControl.refreshAsync();
        }

        if (navWindowRoot != null) {
            boolean shouldHide = !forceVisible && state.isNavBarHidden();
            int targetVis = shouldHide ? View.GONE : View.VISIBLE;
            View targetView = embeddedNavHost != null ? embeddedNavHost : navWindowRoot;
            if (targetView.getVisibility() != targetVis) {
                targetView.setVisibility(targetVis);
                Log.i(SystemActions.TAG, "NavBar visibility -> " + (shouldHide ? "GONE" : "VISIBLE")
                        + " (" + state.summary() + ")");
            }
        }
    }

    private View buildNavBarView(Context context, boolean bindLiveRefs) {
        FrameLayout root = new FrameLayout(context) {
            @Override
            protected void onConfigurationChanged(Configuration newConfig) {
                super.onConfigurationChanged(newConfig);
                if (bindLiveRefs) {
                    applyTheme(lastWindowState.isNavLightStyle(safeContext));
                }
            }
        };
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, actualBarHeightPx));

        View topDivider = new View(context);
        root.addView(topDivider, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)), Gravity.TOP));

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(6), dp(16), dp(6));
        root.addView(row, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (bindLiveRefs) {
            themedIcons.clear();
            themedTexts.clear();
            verticalDividers.clear();
            rippleButtons.clear();
            barBackgroundView = root;
            topDividerView = topDivider;
        }

        // Primary navigation buttons: Back, Home, Recents, All Apps, Car Settings (48dp icons)
        View back = addNavButton(context, row, BarIcons.Kind.BACK, "Назад", 0.85f, 48, bindLiveRefs,
                v -> SystemActions.pressBack(), null);
        View home = addNavButton(context, row, BarIcons.Kind.HOME, "Домой", 0.85f, 48, bindLiveRefs,
                v -> SystemActions.goHome(safeContext),
                v -> {
                    showDiagnostics();
                    return true;
                });
        View recents = addNavButton(context, row, BarIcons.Kind.RECENTS, "Недавние", 0.85f, 48, bindLiveRefs,
                v -> SystemActions.toggleRecents(), null);
        View allApps = addNavButton(context, row, BarIcons.Kind.ALL_APPS, "Приложения", 0.85f, 48, bindLiveRefs,
                v -> SystemActions.openAllApps(safeContext), null);
        View carSettings = addNavButton(context, row, BarIcons.Kind.CAR_SETTINGS, "Настройки авто", 0.85f, 48, bindLiveRefs,
                v -> SystemActions.openCarSettings(safeContext), null);

        View divNav = addDivider(context, row, bindLiveRefs);

        // Customizable app shortcut slots: Navigator, Music, Custom App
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
        View scCustom = addShortcutButton(context, row, BarIcons.Kind.SHORTCUT, "Своё приложение",
                customImgOut, customFbOut, bindLiveRefs, () -> launchShortcutSlot(config.bottomShortcutCustomTarget));

        View divShortcuts = addDivider(context, row, bindLiveRefs);

        // Climate cluster: [Driver Temp] [Climate button] [Passenger Temp]
        TextView[] leftTempHolder = new TextView[1];
        LinearLayout leftTemp = buildTempGroup(context, HvacControl.AREA_DRIVER, "Температура водителя",
                leftTempHolder, bindLiveRefs);
        row.addView(leftTemp, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 2.2f));

        View climate = addNavButton(context, row, BarIcons.Kind.CLIMATE, "Климат", 0.85f, 48, bindLiveRefs,
                v -> triggerClimateAction(),
                v -> {
                    showDiagnostics();
                    return true;
                });

        TextView[] rightTempHolder = new TextView[1];
        LinearLayout rightTemp = buildTempGroup(context, HvacControl.AREA_PASSENGER, "Температура пассажира",
                rightTempHolder, bindLiveRefs);
        row.addView(rightTemp, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 2.2f));

        View divClimate = addDivider(context, row, bindLiveRefs);

        // Volume group: [-] [Mute / Level] [+]
        LinearLayout volGroup = new LinearLayout(context);
        volGroup.setOrientation(LinearLayout.HORIZONTAL);
        volGroup.setGravity(Gravity.CENTER);
        row.addView(volGroup, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 2.4f));

        addNavButton(context, volGroup, BarIcons.Kind.VOL_DOWN, "Тише", 0.65f, 40, bindLiveRefs,
                v -> {
                    SystemActions.adjustVolume(safeContext, AudioManager.ADJUST_LOWER);
                    handler.postDelayed(this::refreshVolumeDisplay, 120);
                }, null);

        // Central mute + level button (long-press -> Diagnostics)
        LinearLayout muteBtn = new LinearLayout(context);
        muteBtn.setOrientation(LinearLayout.HORIZONTAL);
        muteBtn.setGravity(Gravity.CENTER);
        muteBtn.setContentDescription("Звук");
        muteBtn.setOnClickListener(v -> {
            SystemActions.adjustVolume(safeContext, AudioManager.ADJUST_TOGGLE_MUTE);
            handler.postDelayed(this::refreshVolumeDisplay, 120);
        });
        muteBtn.setOnLongClickListener(v -> {
            showDiagnostics();
            return true;
        });

        BarIcons.IconDrawable speaker = BarIcons.of(BarIcons.Kind.VOLUME, Color.WHITE);
        BarIcons.IconDrawable mute = BarIcons.of(BarIcons.Kind.VOLUME_MUTE, Color.WHITE);
        ImageView muteImg = new ImageView(context);
        muteImg.setImageDrawable(speaker);
        muteBtn.addView(muteImg, new LinearLayout.LayoutParams(dp(36), dp(36)));

        TextView levelTxt = new TextView(context);
        levelTxt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        levelTxt.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        levelTxt.setIncludeFontPadding(false);
        levelTxt.setSingleLine(true);
        LinearLayout.LayoutParams lvlLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lvlLp.leftMargin = dp(8);
        muteBtn.addView(levelTxt, lvlLp);

        volGroup.addView(muteBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.15f));

        addNavButton(context, volGroup, BarIcons.Kind.VOL_UP, "Громче", 0.65f, 40, bindLiveRefs,
                v -> {
                    SystemActions.adjustVolume(safeContext, AudioManager.ADJUST_RAISE);
                    handler.postDelayed(this::refreshVolumeDisplay, 120);
                }, null);

        if (bindLiveRefs) {
            btnBack = back;
            btnHome = home;
            btnRecents = recents;
            btnAllApps = allApps;
            btnCarSettings = carSettings;
            dividerAfterNav = divNav;
            btnShortcutNav = scNav;
            shortcutNavImg = navImgOut[0];
            shortcutNavFallback = navFbOut[0];
            btnShortcutMusic = scMusic;
            shortcutMusicImg = musicImgOut[0];
            shortcutMusicFallback = musicFbOut[0];
            btnShortcutCustom = scCustom;
            shortcutCustomImg = customImgOut[0];
            shortcutCustomFallback = customFbOut[0];
            dividerAfterShortcuts = divShortcuts;
            tempLeftGroup = leftTemp;
            btnClimate = climate;
            tempRightGroup = rightTemp;
            dividerAfterClimate = divClimate;
            volGroupView = volGroup;
            tempLeftView = leftTempHolder[0];
            tempRightView = rightTempHolder[0];
            volSpeakerIcon = speaker;
            volMuteIcon = mute;
            themedIcons.add(speaker);
            themedIcons.add(mute);
            themedTexts.add(levelTxt);
            muteIconView = muteImg;
            volLevelView = levelTxt;
            rippleButtons.add(muteBtn);

            applyElementVisibility();
            refreshShortcutIcons();
            applyTheme(lightStyle);
            refreshVolumeDisplay();
            updateTemperatureViews(hvacControl.getDriverTemp(), hvacControl.getPassengerTemp());
        }
        return root;
    }

    private void triggerClimateAction() {
        if (config != null && !config.bottomClimateTarget.isEmpty()) {
            SystemActions.launchTarget(safeContext, config.bottomClimateTarget);
        } else {
            SystemActions.toggleClimate(safeContext, lastWindowState);
        }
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
        btn.addView(img, new FrameLayout.LayoutParams(dp(46), dp(46), Gravity.CENTER));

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
        updateShortcutIcon(shortcutNavImg, shortcutNavFallback, config.bottomShortcutNavTarget);
        updateShortcutIcon(shortcutMusicImg, shortcutMusicFallback, config.bottomShortcutMusicTarget);
        updateShortcutIcon(shortcutCustomImg, shortcutCustomFallback, config.bottomShortcutCustomTarget);
    }

    private void updateShortcutIcon(ImageView img, BarIcons.IconDrawable fallback, String target) {
        if (img == null) return;
        Drawable appIcon = SystemActions.loadTargetIcon(safeContext, target);
        int size = dp(appIcon != null ? 54 : 46);
        ViewGroup.LayoutParams lp = img.getLayoutParams();
        if (lp != null && (lp.width != size || lp.height != size)) {
            lp.width = size;
            lp.height = size;
            img.setLayoutParams(lp);
        }
        img.setImageDrawable(appIcon != null ? appIcon : fallback);
    }

    private LinearLayout buildTempGroup(Context context, int area, String labelDesc,
                                        TextView[] valueOut, boolean bindLiveRefs) {
        LinearLayout group = new LinearLayout(context);
        group.setOrientation(LinearLayout.HORIZONTAL);
        group.setGravity(Gravity.CENTER);

        addNavButton(context, group, BarIcons.Kind.VOL_DOWN, labelDesc + " меньше", 0.65f, 38, bindLiveRefs,
                v -> hvacControl.stepTemperature(area, -HvacControl.TEMP_STEP), null);

        FrameLayout valBtn = new FrameLayout(context);
        valBtn.setContentDescription(labelDesc);
        valBtn.setOnClickListener(v -> triggerClimateAction());

        TextView value = new TextView(context);
        value.setText("--°");
        value.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        value.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        value.setIncludeFontPadding(false);
        value.setSingleLine(true);
        value.setGravity(Gravity.CENTER);
        valBtn.addView(value, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        group.addView(valBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.95f));

        addNavButton(context, group, BarIcons.Kind.VOL_UP, labelDesc + " больше", 0.65f, 38, bindLiveRefs,
                v -> hvacControl.stepTemperature(area, HvacControl.TEMP_STEP), null);

        valueOut[0] = value;
        if (bindLiveRefs) {
            themedTexts.add(value);
            rippleButtons.add(valBtn);
        }
        return group;
    }

    private void applyElementVisibility() {
        setVisible(btnBack, config.bottomBack);
        setVisible(btnHome, config.bottomHome);
        setVisible(btnRecents, config.bottomRecents);
        setVisible(btnAllApps, config.bottomAllApps);
        setVisible(btnCarSettings, config.bottomCarSettings);
        setVisible(btnShortcutNav, config.bottomShortcutNav);
        setVisible(btnShortcutMusic, config.bottomShortcutMusic);
        setVisible(btnShortcutCustom, config.bottomShortcutCustom);
        setVisible(tempLeftGroup, config.bottomTempLeft);
        setVisible(btnClimate, config.bottomClimate);
        setVisible(tempRightGroup, config.bottomTempRight);
        setVisible(volGroupView, config.bottomVolume);

        boolean hasNav = config.bottomBack || config.bottomHome || config.bottomRecents
                || config.bottomAllApps || config.bottomCarSettings;
        boolean hasShortcuts = config.bottomShortcutNav || config.bottomShortcutMusic || config.bottomShortcutCustom;
        boolean hasClimate = config.bottomTempLeft || config.bottomClimate || config.bottomTempRight;
        boolean hasVol = config.bottomVolume;

        setVisible(dividerAfterNav, hasNav && (hasShortcuts || hasClimate || hasVol));
        setVisible(dividerAfterShortcuts, hasShortcuts && (hasClimate || hasVol));
        setVisible(dividerAfterClimate, hasClimate && hasVol);
    }

    private static void setVisible(View view, boolean visible) {
        if (view != null) {
            view.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
    }

    private void startTempRefresh() {
        handler.removeCallbacks(tempRefreshTask);
        if (config.bottomTempLeft || config.bottomTempRight) {
            hvacControl.refreshAsync();
        }
        handler.postDelayed(tempRefreshTask, TEMP_REFRESH_INTERVAL_MS);
    }

    private void updateTemperatureViews(float driverTemp, float passengerTemp) {
        if (tempLeftView != null) {
            tempLeftView.setText(HvacControl.formatTemp(driverTemp));
        }
        if (tempRightView != null) {
            tempRightView.setText(HvacControl.formatTemp(passengerTemp));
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
        btn.addView(img, new FrameLayout.LayoutParams(dp(iconDp), dp(iconDp), Gravity.CENTER));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
        lp.leftMargin = dp(2);
        lp.rightMargin = dp(2);
        parent.addView(btn, lp);

        if (bindLiveRefs) {
            themedIcons.add(icon);
            rippleButtons.add(btn);
        }
        return btn;
    }

    private View addDivider(Context context, LinearLayout parent, boolean bindLiveRefs) {
        View divider = new View(context);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Math.max(1, dp(1)), dp(50));
        lp.leftMargin = dp(6);
        lp.rightMargin = dp(6);
        parent.addView(divider, lp);
        if (bindLiveRefs) verticalDividers.add(divider);
        return divider;
    }

    private void applyTheme(boolean light) {
        this.lightStyle = light;
        int bgColor = light ? 0xE8EEF2F7 : 0xEB10141C;
        int fgColor = light ? 0xFF1A1F28 : 0xFFF3F6FA;
        int dividerColor = light ? 0x22000000 : 0x26FFFFFF;
        int rippleColor = light ? 0x22000000 : 0x2EFFFFFF;

        if (barBackgroundView != null) barBackgroundView.setBackgroundColor(bgColor);
        if (topDividerView != null) topDividerView.setBackgroundColor(dividerColor);
        for (BarIcons.IconDrawable icon : themedIcons) icon.setIconColor(fgColor);
        for (TextView tv : themedTexts) tv.setTextColor(fgColor);
        for (View d : verticalDividers) d.setBackgroundColor(dividerColor);
        for (View btn : rippleButtons) btn.setBackground(createButtonRipple(rippleColor));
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
            SystemActions.VolumeState vol = SystemActions.readVolume(safeContext);
            if (vol.muted) {
                muteIconView.setImageDrawable(volMuteIcon);
            } else {
                if (volSpeakerIcon != null) volSpeakerIcon.setSignalState(true, vol.isLoud() ? 2 : 1, false, 0);
                muteIconView.setImageDrawable(volSpeakerIcon);
            }
            volLevelView.setText(vol.label());
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "NavBar refreshVolumeDisplay failed", t);
        }
    }

    private void registerVolumeReceiver() {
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

    String buildDiagnosticsText() {
        DisplayMetrics dm = safeContext.getResources().getDisplayMetrics();
        String typeDesc = activeWindowType == TYPE_NAVIGATION_BAR ? "2019 (TYPE_NAVIGATION_BAR)"
                : activeWindowType == TYPE_OEM_DOCK ? "2059 (geely_dock OEM)"
                : activeWindowType + " (detached)";
        return "UID: " + Process.myUid() + " | PID: " + Process.myPid()
                + "\nNavWindow: " + typeDesc
                + "\nPreferred: " + (preferTypeNavBar ? "2019" : "2059")
                + " | Fallback: " + fallbackReason
                + "\nnavigation_bar_height: " + navBarHeightResPx + "px | Bar: " + actualBarHeightPx + "px"
                + "\nDisplay: " + dm.widthPixels + "x" + dm.heightPixels + " @" + dm.densityDpi + "dpi"
                + "\nInsets: " + lastInsetsLog
                + "\nWindow: " + lastWindowState.summary()
                + "\nLight: " + lightStyle + " | HideNav: " + lastWindowState.isNavBarHidden()
                + " | LockVis: " + forceVisible;
    }

    void logDiagnostics(String reason) {
        // OneOS sets persist.log.tag=ERROR by default; emit one diagnostic summary at E on attach/request.
        Log.e(SystemActions.TAG, "[" + reason + "] " + buildDiagnosticsText().replace('\n', ' '));
    }

    void showDiagnostics() {
        logDiagnostics("User requested diagnostics");
        dismissDiagnostics();
        if (windowManager == null) {
            SystemActions.toast(safeContext, buildDiagnosticsText());
            return;
        }

        LinearLayout card = new LinearLayout(safeContext);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(24), dp(20), dp(24), dp(20));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF0141923);
        bg.setCornerRadius(dp(22));
        bg.setStroke(Math.max(1, dp(1)), 0x44FFFFFF);
        card.setBackground(bg);

        TextView title = new TextView(safeContext);
        title.setText("Atlas SystemUI — Диагностика");
        title.setTextColor(0xFFF8FAFC);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        card.addView(title);

        TextView body = new TextView(safeContext);
        body.setText(buildDiagnosticsText());
        body.setTextColor(0xFFCBD5E1);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        body.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bodyLp.topMargin = dp(12);
        card.addView(body, bodyLp);

        LinearLayout actions = new LinearLayout(safeContext);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionsLp.topMargin = dp(16);
        card.addView(actions, actionsLp);

        String switchLabel = preferTypeNavBar ? "Режим 2059 (OEM)" : "Режим 2019 (NavBar)";
        actions.addView(makeDiagButton(switchLabel, 0xFF2563EB, v -> {
            preferTypeNavBar = !preferTypeNavBar;
            dismissDiagnostics();
            attachOrRecreate();
            showDiagnostics();
        }));

        LinearLayout.LayoutParams lockLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lockLp.leftMargin = dp(10);
        actions.addView(makeDiagButton(forceVisible ? "Автоскрытие" : "Всегда виден", 0xFF334155, v -> {
            forceVisible = !forceVisible;
            applyWindowState(lastWindowState);
            dismissDiagnostics();
            showDiagnostics();
        }), lockLp);

        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        closeLp.leftMargin = dp(10);
        actions.addView(makeDiagButton("Закрыть", 0xFF475569, v -> dismissDiagnostics()), closeLp);

        int[] overlayTypes = {TYPE_OEM_DOCK, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY};
        for (int type : overlayTypes) {
            try {
                WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                        dp(760),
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
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        btn.setPadding(dp(18), dp(12), dp(18), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(14));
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
