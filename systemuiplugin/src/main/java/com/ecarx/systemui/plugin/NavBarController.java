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

    private final Context safeContext;
    private final WindowManager windowManager;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private View navWindowRoot;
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

    // References to live-themed elements in the attached bar
    private View barBackgroundView;
    private View topDividerView;
    private final List<BarIcons.IconDrawable> themedIcons = new ArrayList<>();
    private final List<View> verticalDividers = new ArrayList<>();
    private final List<View> rippleButtons = new ArrayList<>();
    private TextView volLevelView;
    private ImageView muteIconView;
    private BarIcons.IconDrawable volSpeakerIcon;
    private BarIcons.IconDrawable volMuteIcon;
    private boolean volumeReceiverRegistered;
    private boolean volumeObserverRegistered;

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

    /** Creates or recreates the WindowManager-attached bottom navigation bar. */
    void attachOrRecreate() {
        detachNavBar();
        if (windowManager == null) {
            Log.e(SystemActions.TAG, "WindowManager is null; cannot attach NavBar");
            return;
        }

        navBarHeightResPx = SystemActions.getNavigationBarHeightPx();
        actualBarHeightPx = computeBarHeightPx(navBarHeightResPx);

        int[] candidates = preferTypeNavBar
                ? new int[]{TYPE_NAVIGATION_BAR, TYPE_OEM_DOCK, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY}
                : new int[]{TYPE_OEM_DOCK, TYPE_NAVIGATION_BAR, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY};
        fallbackReason = "none";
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
            Log.e(SystemActions.TAG, "Failed to attach NavBar (2019, 2059, 2038). Last: " + fallbackReason);
            return;
        }
        activeWindowType = attachedType;
        navWindowRoot = attachedView;

        registerVolumeReceiver();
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
        unregisterVolumeReceiver();
        View old = navWindowRoot;
        navWindowRoot = null;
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
        verticalDividers.clear();
        rippleButtons.clear();
        barBackgroundView = null;
        topDividerView = null;
        volLevelView = null;
        muteIconView = null;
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
        lp.token = new Binder();
        lp.packageName = "com.android.systemui";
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

    void applyWindowState(WindowState state) {
        if (state == null) return;
        lastWindowState = state;
        boolean light = state.isNavLightStyle(safeContext);
        applyTheme(light);

        if (navWindowRoot != null) {
            boolean shouldHide = !forceVisible && state.isNavBarHidden();
            int targetVis = shouldHide ? View.GONE : View.VISIBLE;
            if (navWindowRoot.getVisibility() != targetVis) {
                navWindowRoot.setVisibility(targetVis);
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
        row.setPadding(dp(24), dp(8), dp(24), dp(8));
        root.addView(row, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (bindLiveRefs) {
            themedIcons.clear();
            verticalDividers.clear();
            rippleButtons.clear();
            barBackgroundView = root;
            topDividerView = topDivider;
        }

        // Primary navigation buttons: Back, Home, Recents, All Apps
        addNavButton(context, row, BarIcons.Kind.BACK, "Назад", 1f, bindLiveRefs,
                v -> SystemActions.pressBack(), null);
        addNavButton(context, row, BarIcons.Kind.HOME, "Домой", 1f, bindLiveRefs,
                v -> SystemActions.goHome(safeContext),
                v -> {
                    showDiagnostics();
                    return true;
                });
        addNavButton(context, row, BarIcons.Kind.RECENTS, "Недавние", 1f, bindLiveRefs,
                v -> SystemActions.toggleRecents(), null);
        addNavButton(context, row, BarIcons.Kind.ALL_APPS, "Приложения", 1f, bindLiveRefs,
                v -> SystemActions.openAllApps(safeContext), null);

        addDivider(context, row, bindLiveRefs);

        // Quick Climate button
        addNavButton(context, row, BarIcons.Kind.CLIMATE, "Климат", 0.9f, bindLiveRefs,
                v -> SystemActions.openClimate(safeContext), null);

        addDivider(context, row, bindLiveRefs);

        // Volume group: [-] [Mute / %] [+]
        LinearLayout volGroup = new LinearLayout(context);
        volGroup.setOrientation(LinearLayout.HORIZONTAL);
        volGroup.setGravity(Gravity.CENTER);
        row.addView(volGroup, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.85f));

        addNavButton(context, volGroup, BarIcons.Kind.VOL_DOWN, "Тише", 1f, bindLiveRefs,
                v -> {
                    SystemActions.adjustVolume(safeContext, AudioManager.ADJUST_LOWER);
                    handler.postDelayed(this::refreshVolumeDisplay, 120);
                }, null);

        // Central mute + percentage button (long-press -> Diagnostics)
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
        muteBtn.addView(muteImg, new LinearLayout.LayoutParams(dp(30), dp(30)));

        TextView levelTxt = new TextView(context);
        levelTxt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        levelTxt.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        levelTxt.setIncludeFontPadding(false);
        levelTxt.setSingleLine(true);
        LinearLayout.LayoutParams lvlLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lvlLp.leftMargin = dp(8);
        muteBtn.addView(levelTxt, lvlLp);

        volGroup.addView(muteBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.35f));

        if (bindLiveRefs) {
            volSpeakerIcon = speaker;
            volMuteIcon = mute;
            themedIcons.add(speaker);
            themedIcons.add(mute);
            muteIconView = muteImg;
            volLevelView = levelTxt;
            rippleButtons.add(muteBtn);
        }

        addNavButton(context, volGroup, BarIcons.Kind.VOL_UP, "Громче", 1f, bindLiveRefs,
                v -> {
                    SystemActions.adjustVolume(safeContext, AudioManager.ADJUST_RAISE);
                    handler.postDelayed(this::refreshVolumeDisplay, 120);
                }, null);

        if (bindLiveRefs) {
            applyTheme(lightStyle);
            refreshVolumeDisplay();
        }
        return root;
    }

    private void addNavButton(Context context, LinearLayout parent, BarIcons.Kind iconKind,
                              String contentDesc, float weight, boolean bindLiveRefs,
                              View.OnClickListener onClick, View.OnLongClickListener onLongClick) {
        FrameLayout btn = new FrameLayout(context);
        btn.setContentDescription(contentDesc);
        btn.setOnClickListener(onClick);
        if (onLongClick != null) btn.setOnLongClickListener(onLongClick);

        BarIcons.IconDrawable icon = BarIcons.of(iconKind, Color.WHITE);
        ImageView img = new ImageView(context);
        img.setImageDrawable(icon);
        btn.addView(img, new FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
        lp.leftMargin = dp(4);
        lp.rightMargin = dp(4);
        parent.addView(btn, lp);

        if (bindLiveRefs) {
            themedIcons.add(icon);
            rippleButtons.add(btn);
        }
    }

    private void addDivider(Context context, LinearLayout parent, boolean bindLiveRefs) {
        View divider = new View(context);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Math.max(1, dp(1)), dp(44));
        lp.leftMargin = dp(10);
        lp.rightMargin = dp(10);
        parent.addView(divider, lp);
        if (bindLiveRefs) verticalDividers.add(divider);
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
        for (View d : verticalDividers) d.setBackgroundColor(dividerColor);
        if (volLevelView != null) volLevelView.setTextColor(fgColor);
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
                lp.token = new Binder();
                lp.packageName = "com.android.systemui";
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
