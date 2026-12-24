package com.ecarx.systemui.plugin;

import android.annotation.SuppressLint;
import android.app.Dialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.hardware.display.DisplayManager;
import android.location.LocationManager;
import android.net.wifi.WifiManager;
import android.os.Binder;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.text.method.PasswordTransformationMethod;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.Log;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Floating popup panel anchored below the custom top status bar for quick Wi-Fi, Hotspot,
 * Bluetooth, GPS and media controls without leaving the current app.
 */
final class StatusPopupController {
    enum Tab {
        WIFI,
        BLUETOOTH,
        GPS,
        MEDIA
    }

    private static final long LIVE_REFRESH_MS = 2_000L;

    private final Context safeContext;
    private final WindowManager windowManager;
    private final ProjectionController projectionController;
    private final Runnable onRequestInternetProbe;
    private final Runnable onBarRefresh;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final MediaSessionTracker mediaTracker;
    private MediaCard mediaCard;
    private ScrollView scroll;
    private boolean touching;
    private View popupRoot;
    private Dialog passwordDialog;
    private Dialog pairingDialog;
    private Dialog phoneDialog;
    private BluetoothDevice pairingDevice;
    private final Runnable pairingTimeout = this::dismissPairing;
    private LinearLayout contentContainer;
    private TextView tabWifiBtn;
    private TextView tabBtBtn;
    private TextView tabGpsBtn;

    private Tab activeTab = Tab.WIFI;
    private boolean lightStyle = false;
    private int surface;
    private int primary;
    private int accent;
    private int muted;
    private int pillFill;
    private int topBarHeightDp = BarConfig.DEFAULT_TOP_HEIGHT_DP;
    private boolean receiverRegistered = false;

    private final Runnable liveRefreshTask = new Runnable() {
        @Override
        public void run() {
            if (popupRoot != null) {
                renderActiveTab();
                handler.postDelayed(this, LIVE_REFRESH_MS);
            }
        }
    };

    private final BroadcastReceiver popupReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (popupRoot != null) {
                renderActiveTab();
            }
        }
    };

    StatusPopupController(Context context, ProjectionController projectionController,
                                MediaSessionTracker mediaTracker, Runnable onRequestInternetProbe, Runnable onBarRefresh) {
        this.mediaTracker = mediaTracker;
        Context host = SystemActions.getHostContext(context);
        Context displayCtx = createDefaultDisplayContext(host);
        this.safeContext = displayCtx != null ? displayCtx : host;
        this.windowManager = this.safeContext != null
                ? (WindowManager) this.safeContext.getSystemService(Context.WINDOW_SERVICE)
                : null;
        this.projectionController = projectionController;
        this.onRequestInternetProbe = onRequestInternetProbe;
        this.onBarRefresh = onBarRefresh;
    }

    void updateMedia(MediaSessionTracker.Snapshot snapshot) {
        if (mediaCard == null) return;
        if (snapshot == null || !snapshot.hasVisibleContent()) dismiss();
        else mediaCard.update(snapshot);
    }

    void refreshIfShowing() {
        if (popupRoot != null) {
            renderActiveTab();
        }
    }

    private static Context createDefaultDisplayContext(Context base) {
        if (base == null) return null;
        try {
            DisplayManager dm = (DisplayManager) base.getSystemService(Context.DISPLAY_SERVICE);
            if (dm != null) {
                Display csd = dm.getDisplay(Display.DEFAULT_DISPLAY);
                if (csd != null) return base.createDisplayContext(csd);
            }
        } catch (Throwable ignored) {
        }
        return base;
    }

    void setAppearance(boolean lightStyle, int topBarHeightDp, int surface, int primary, int muted, int pillFill, int accent) {
        boolean changed = this.lightStyle != lightStyle || this.topBarHeightDp != topBarHeightDp
                || this.accent != accent || this.surface != surface || this.primary != primary || this.muted != muted || this.pillFill != pillFill;
        this.surface = surface;
        this.primary = primary;
        this.accent = accent;
        this.muted = muted;
        this.pillFill = pillFill;
        this.lightStyle = lightStyle;
        this.topBarHeightDp = Math.max(56, Math.min(120, topBarHeightDp));
        if (changed && popupRoot != null) {
            Tab current = activeTab;
            dismiss();
            show(current);
        }
    }

    void toggle(Tab tab) {
        if (popupRoot != null && activeTab == tab) {
            dismiss();
        } else {
            show(tab);
        }
    }

    void show(Tab tab) {
        try {
            if (windowManager == null) return;
            if (popupRoot != null && (tab == Tab.MEDIA || activeTab == Tab.MEDIA)) dismiss();
            activeTab = tab != null ? tab : Tab.WIFI;
            if (popupRoot != null) {
                updateTabButtons();
                renderActiveTab();
                triggerTabSideEffects(activeTab);
                return;
            }

            View root = buildPopupView();
            int[] types = {NavBarController.TYPE_OEM_DOCK, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY};
            boolean attached = false;
            for (int type : types) {
                try {
                    WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                            WindowManager.LayoutParams.MATCH_PARENT,
                            WindowManager.LayoutParams.MATCH_PARENT,
                            type,
                            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                            PixelFormat.TRANSLUCENT
                    );
                    lp.gravity = Gravity.TOP | Gravity.START;
                    if (type == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY) {
                        lp.packageName = safeContext.getPackageName();
                    } else {
                        lp.token = new Binder();
                        lp.packageName = "com.android.systemui";
                    }
                    lp.setTitle(activeTab == Tab.MEDIA ? "AtlasMediaPopup" : "AtlasConnectivityPopup");
                    windowManager.addView(root, lp);
                    popupRoot = root;
                    attached = true;
                    break;
                } catch (Throwable t) {
                    try {
                        windowManager.removeViewImmediate(root);
                    } catch (Throwable ignored) {
                    }
                    root = buildPopupView();
                }
            }
            if (!attached) {
                dismiss();
                Log.e(SystemActions.TAG, "Failed to attach status popup");
                return;
            }
            if (activeTab == Tab.MEDIA) {
                updateMedia(mediaTracker.snapshot());
                return;
            }
            registerReceivers();
            updateTabButtons();
            renderActiveTab();
            triggerTabSideEffects(activeTab);
            handler.removeCallbacks(liveRefreshTask);
            handler.postDelayed(liveRefreshTask, LIVE_REFRESH_MS);
        } catch (Throwable t) {
            dismiss();
            Log.e(SystemActions.TAG, "show status popup failed", t);
        }
    }

    void dismiss() {
        handler.removeCallbacks(liveRefreshTask);
        unregisterReceivers();
        View old = popupRoot;
        popupRoot = null;
        if (mediaCard != null) mediaCard.stop();
        mediaCard = null;
        scroll = null;
        touching = false;
        contentContainer = null;
        tabWifiBtn = null;
        tabBtBtn = null;
        tabGpsBtn = null;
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

    private void triggerTabSideEffects(Tab tab) {
        if (tab == Tab.WIFI) {
            ConnectivityHelper.startWifiScan(safeContext);
            if (onRequestInternetProbe != null) onRequestInternetProbe.run();
        }
    }

    private View buildPopupView() {
        // Fullscreen transparent backdrop; dim only the area below the top status bar so the bar
        // itself never darkens/flickers when the popup opens.
        FrameLayout backdrop = new FrameLayout(safeContext);
        backdrop.setBackgroundColor(Color.TRANSPARENT);
        backdrop.setOnClickListener(v -> dismiss());

        View belowBarScrim = new View(safeContext);
        belowBarScrim.setBackgroundColor(lightStyle ? 0x24000000 : 0x4A000000);
        FrameLayout.LayoutParams scrimLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        scrimLp.topMargin = dp(topBarHeightDp);
        backdrop.addView(belowBarScrim, scrimLp);

        LinearLayout card = new LinearLayout(safeContext) {
            @Override
            public boolean dispatchTouchEvent(MotionEvent event) {
                int action = event.getActionMasked();
                touching = action != MotionEvent.ACTION_UP
                        && action != MotionEvent.ACTION_CANCEL;
                return super.dispatchTouchEvent(event);
            }
        };
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(28), dp(24), dp(28), dp(24));
        card.setClickable(true); // Prevent taps inside the card from dismissing via backdrop.
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(BarConfig.background(surface, 3));
        cardBg.setCornerRadius(dp(30));
        cardBg.setStroke(Math.max(1, dp(1)), lightStyle ? 0x15000000 : 0x1CFFFFFF);
        card.setBackground(cardBg);

        contentContainer = new LinearLayout(safeContext);
        contentContainer.setOrientation(LinearLayout.VERTICAL);
        boolean media = activeTab == Tab.MEDIA;
        LinearLayout header = new LinearLayout(safeContext);
        header.setGravity(Gravity.CENTER_VERTICAL);
        if (media) {
            mediaCard = new MediaCard(contentContainer, mediaTracker, this);
            header.addView(mediaCard.source, new LinearLayout.LayoutParams(0, -2, 1f));
        } else {
            LinearLayout tabs = new LinearLayout(safeContext);
            tabs.setPadding(dp(6), dp(6), dp(6), dp(6));
            GradientDrawable track = new GradientDrawable();
            track.setColor(tileBgColor());
            track.setCornerRadius(dp(40));
            tabs.setBackground(track);
            tabWifiBtn = makeTabButton("Wi-Fi", Tab.WIFI);
            tabBtBtn = makeTabButton("Bluetooth", Tab.BLUETOOTH);
            tabGpsBtn = makeTabButton("GPS", Tab.GPS);
            tabs.addView(tabWifiBtn, tabLp(0));
            tabs.addView(tabBtBtn, tabLp(dp(4)));
            tabs.addView(tabGpsBtn, tabLp(dp(4)));
            header.addView(tabs, new LinearLayout.LayoutParams(0, -2, 1f));
        }

        TextView closeBtn = new TextView(safeContext);
        closeBtn.setText("✕");
        closeBtn.setContentDescription("Закрыть");
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        closeBtn.setTextColor(mutedTextColor());
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setOnClickListener(v -> dismiss());
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(dp(56), dp(56));
        closeLp.leftMargin = dp(10);
        header.addView(closeBtn, closeLp);

        card.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams contentLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        contentLp.topMargin = dp(18);
        scroll = new ScrollView(safeContext);
        scroll.addView(contentContainer);
        card.addView(scroll, contentLp);

        int screenWidth = safeContext.getResources().getDisplayMetrics().widthPixels;
        int cardWidth = Math.min(dp(800), screenWidth - dp(48));
        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                cardWidth, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | (media ? Gravity.CENTER_HORIZONTAL : Gravity.END));
        cardLp.topMargin = dp(topBarHeightDp + 12);
        cardLp.bottomMargin = dp(24);
        if (!media) cardLp.rightMargin = dp(24);
        backdrop.addView(card, cardLp);
        card.setPivotY(0);
        card.setPivotX(media ? cardWidth / 2f : cardWidth);
        card.setScaleX(.95f);
        card.setScaleY(.95f);
        card.setAlpha(0f);
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(160).start();
        return backdrop;
    }

    private TextView makeTabButton(String label, Tab tab) {
        TextView btn = new TextView(safeContext);
        btn.setText(label);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        btn.setGravity(Gravity.CENTER);
        btn.setSingleLine(true);
        btn.setPadding(dp(16), dp(18), dp(16), dp(18));
        btn.setOnClickListener(v -> {
            if (activeTab != tab) {
                scroll.scrollTo(0, 0);
                activeTab = tab;
                updateTabButtons();
                renderActiveTab();
                triggerTabSideEffects(tab);
            }
        });
        return btn;
    }

    private LinearLayout.LayoutParams tabLp(int leftMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = leftMargin;
        return lp;
    }

    private void updateTabButtons() {
        styleTabButton(tabWifiBtn, activeTab == Tab.WIFI);
        styleTabButton(tabBtBtn, activeTab == Tab.BLUETOOTH);
        styleTabButton(tabGpsBtn, activeTab == Tab.GPS);
    }

    private void styleTabButton(TextView btn, boolean selected) {
        if (btn == null) return;
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(36));
        bg.setColor(selected ? primaryTextColor() : Color.TRANSPARENT);
        btn.setTextColor(selected ? inverseColor() : mutedTextColor());
        btn.setBackground(bg);
    }

    private void renderActiveTab() {
        if (contentContainer == null || activeTab == Tab.MEDIA || touching) return;
        contentContainer.removeAllViews();
        switch (activeTab) {
            case WIFI:
                renderWifiTab(contentContainer);
                break;
            case BLUETOOTH:
                renderBluetoothTab(contentContainer);
                break;
            case GPS:
                renderGpsTab(contentContainer);
                break;
        }
    }

    // ---- Wi-Fi + Hotspot Tab ----

    private void renderWifiTab(LinearLayout parent) {
        boolean wifiOn = ConnectivityHelper.isWifiEnabled(safeContext);
        boolean wifiConnected = wifiOn && ConnectivityHelper.isWifiConnected(safeContext);
        String ssid = wifiConnected ? ConnectivityHelper.getConnectedSsid(safeContext) : "";
        ConnectivityHelper.InternetState netState = ConnectivityHelper.getLastInternetState();
        String wifiSubtitle;
        int wifiAccentStatus = mutedTextColor();
        if (!wifiOn) {
            wifiSubtitle = "Выкл";
        } else if (!wifiConnected) {
            wifiSubtitle = "Нет подключения";
        } else {
            String netLabel = netState.label();
            wifiSubtitle = ssid.isEmpty() ? netLabel : (ssid + " • " + netLabel);
            if (netState == ConnectivityHelper.InternetState.LIMITED) {
                wifiAccentStatus = warnColor();
            } else if (netState == ConnectivityHelper.InternetState.OFFLINE) {
                wifiAccentStatus = errColor();
            } else {
                wifiAccentStatus = connectedColor();
            }
        }

        parent.addView(makeToggleRow(BarIcons.Kind.WIFI, "Wi-Fi", wifiSubtitle, wifiAccentStatus, wifiOn, false, () -> {
            boolean ok = ConnectivityHelper.setWifiEnabled(safeContext, !wifiOn);
            if (!ok) {
                SystemActions.toast(safeContext, "Не удалось переключить Wi-Fi");
            }
            scheduleRefresh();
        }));

        // Hotspot row
        ConnectivityHelper.HotspotState hsState = ConnectivityHelper.readHotspotState(safeContext);
        String hsSsid = hsState.isOn() ? ConnectivityHelper.readHotspotSsid(safeContext) : "";
        boolean hs5Ghz = ConnectivityHelper.isHotspotBand5Ghz(safeContext);
        String bandLabel = hs5Ghz ? "5 ГГц" : "2.4 ГГц";
        String hsSub = hsState.isOn() && !hsSsid.isEmpty()
                ? ("Включена • " + hsSsid + " • " + bandLabel)
                : (hsState.label() + " • " + bandLabel);
        LinearLayout hsRow = makeToggleRow(BarIcons.Kind.HOTSPOT, "Точка доступа", hsSub,
                hsState.isOn() ? connectedColor() : mutedTextColor(),
                hsState.isOn(), hsState.isBusy(), () -> {
                    ConnectivityHelper.setHotspotEnabled(safeContext, !hsState.isOn(),
                            () -> SystemActions.toast(safeContext, "Не удалось переключить точку доступа"));
                    scheduleRefresh();
                });
        addWithTopMargin(parent, hsRow, dp(14));
        addWithTopMargin(parent, makeHotspotBandRow(hs5Ghz, hsState.isOn(), hsState.isBusy()), dp(10));

        // Networks section header + Refresh button
        LinearLayout secHeader = new LinearLayout(safeContext);
        secHeader.setOrientation(LinearLayout.HORIZONTAL);
        secHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView secTitle = new TextView(safeContext);
        secTitle.setText("Сети Wi-Fi");
        secTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        secTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        secTitle.setTextColor(mutedTextColor());
        secHeader.addView(secTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView refreshBtn = new TextView(safeContext);
        refreshBtn.setText("Обновить");
        refreshBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        refreshBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        refreshBtn.setTextColor(primaryTextColor());
        refreshBtn.setPadding(dp(20), dp(16), dp(12), dp(16));
        refreshBtn.setOnClickListener(v -> {
            ConnectivityHelper.startWifiScan(safeContext);
            if (onRequestInternetProbe != null) onRequestInternetProbe.run();
            SystemActions.toast(safeContext, "Обновление списка сетей…");
            scheduleRefresh();
        });
        secHeader.addView(refreshBtn);
        addWithTopMargin(parent, secHeader, dp(20));

        if (!wifiOn) {
            addWithTopMargin(parent, makeEmptyHint("Включите Wi-Fi для просмотра доступных сетей"), dp(8));
        } else {
            List<ConnectivityHelper.WifiNetworkItem> networks = ConnectivityHelper.listWifiNetworks(safeContext);
            if (networks.isEmpty()) {
                addWithTopMargin(parent, makeEmptyHint("Сети не найдены (идёт сканирование…)"), dp(8));
            } else {
                LinearLayout list = new LinearLayout(safeContext);
                list.setOrientation(LinearLayout.VERTICAL);
                for (int i = 0; i < networks.size(); i++) {
                    ConnectivityHelper.WifiNetworkItem item = networks.get(i);
                    View row = makeWifiItemRow(item);
                    if (i > 0) addWithTopMargin(list, row, dp(10));
                    else list.addView(row);
                }
                addWithTopMargin(parent, list, dp(10));
            }
        }

        addWithTopMargin(parent, makeFooterButton("Все настройки Wi-Fi", () -> {
            dismiss();
            SystemActions.openSettings(safeContext, Settings.ACTION_WIFI_SETTINGS);
        }), dp(18));
    }

    private View makeWifiItemRow(ConnectivityHelper.WifiNetworkItem item) {
        LinearLayout row = new LinearLayout(safeContext);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(16), dp(18), dp(16));
        row.setBackground(makeTileBackground(item.connected));

        BarIcons.IconDrawable icon = BarIcons.of(BarIcons.Kind.WIFI,
                item.connected ? connectedColor() : primaryTextColor());
        icon.setSignalState(true, item.level, false, 0);
        ImageView img = new ImageView(safeContext);
        img.setImageDrawable(icon);
        row.addView(img, new LinearLayout.LayoutParams(dp(38), dp(38)));

        LinearLayout texts = new LinearLayout(safeContext);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(safeContext);
        name.setText(item.ssid);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23);
        name.setTypeface(Typeface.create("sans-serif-medium", item.connected ? Typeface.BOLD : Typeface.NORMAL));
        name.setTextColor(primaryTextColor());
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(name);

        TextView sub = new TextView(safeContext);
        String desc = item.connected ? "Нажать для отключения"
                : item.saved ? "Сохранённая • нажать для подключения"
                : !item.secured ? "Открытая сеть"
                : "Защищена • открыть настройки";
        sub.setText(desc);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        sub.setTextColor(mutedTextColor());
        sub.setSingleLine(true);
        texts.addView(sub);

        LinearLayout.LayoutParams txtLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        txtLp.leftMargin = dp(16);
        row.addView(texts, txtLp);

        if (item.connected) {
            TextView pill = makeStatusPill("● Подключено", connectedColor(), connectedBadgeBgColor());
            LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pillLp.leftMargin = dp(12);
            row.addView(pill, pillLp);
        }

        row.setOnClickListener(v -> {
            if (item.connected) {
                boolean ok = ConnectivityHelper.disconnectWifiNetwork(safeContext, item.networkId);
                SystemActions.toast(safeContext, ok ? ("Отключение от " + item.ssid + "…")
                        : "Не удалось отключиться от " + item.ssid);
                scheduleRefresh();
                return;
            }
            if (item.saved && item.networkId >= 0) {
                boolean ok = ConnectivityHelper.connectSavedNetwork(safeContext, item.networkId);
                SystemActions.toast(safeContext, ok ? ("Подключение к " + item.ssid + "…")
                        : "Не удалось подключиться к " + item.ssid);
                scheduleRefresh();
            } else if (!item.secured) {
                boolean ok = ConnectivityHelper.connectOpenNetwork(safeContext, item.ssid);
                SystemActions.toast(safeContext, ok ? ("Подключение к " + item.ssid + "…")
                        : "Не удалось подключиться к " + item.ssid);
                scheduleRefresh();
            } else {
                dismiss();
                SystemActions.openSettings(safeContext, Settings.ACTION_WIFI_SETTINGS);
            }
        });
        return row;
    }

    private View makeHotspotBandRow(boolean is5Ghz, boolean hotspotOn, boolean busy) {
        LinearLayout row = new LinearLayout(safeContext);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(20), dp(12), dp(14), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(tileBgColor());
        bg.setCornerRadius(dp(18));
        row.setBackground(bg);

        TextView label = new TextView(safeContext);
        label.setText("Частота ТД");
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        label.setTextColor(mutedTextColor());
        row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView b24 = makeBandChip("2.4 ГГц", !is5Ghz, !busy, () -> {
            if (!is5Ghz) return;
            boolean ok = ConnectivityHelper.setHotspotBand5Ghz(safeContext, false, hotspotOn,
                    () -> SystemActions.toast(safeContext, "Не удалось перезапустить ТД"));
            if (!ok) SystemActions.toast(safeContext, "Не удалось сменить частоту ТД");
            scheduleRefresh();
        });
        TextView b5 = makeBandChip("5 ГГц", is5Ghz, !busy, () -> {
            if (is5Ghz) return;
            boolean ok = ConnectivityHelper.setHotspotBand5Ghz(safeContext, true, hotspotOn,
                    () -> SystemActions.toast(safeContext, "Не удалось перезапустить ТД"));
            if (!ok) SystemActions.toast(safeContext, "Не удалось сменить частоту ТД");
            scheduleRefresh();
        });

        row.addView(b24, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams b5Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        b5Lp.leftMargin = dp(8);
        row.addView(b5, b5Lp);
        row.addView(makeBandChip("Пароль", false, !busy, this::showHotspotPassword),
                new LinearLayout.LayoutParams(b5Lp));
        return row;
    }

    private TextView makeBandChip(String text, boolean selected, boolean enabled, Runnable onClick) {
        TextView chip = new TextView(safeContext);
        chip.setText(text);
        chip.setMinimumHeight(dp(58));
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(20), dp(10), dp(20), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        if (selected) {
            bg.setColor(primaryTextColor());
            chip.setTextColor(inverseColor());
        } else {
            bg.setColor(lightStyle ? 0x22000000 : 0x26FFFFFF);
            chip.setTextColor(primaryTextColor());
        }
        chip.setBackground(bg);
        if (enabled && onClick != null) {
            chip.setOnClickListener(v -> onClick.run());
        }
        return chip;
    }

    private LinearLayout dialogPanel(BarIcons.Kind kind, String title) {
        LinearLayout panel = new LinearLayout(safeContext);
        panel.setOrientation(LinearLayout.VERTICAL);
        boolean carPlay = kind == BarIcons.Kind.CARPLAY;
        if (carPlay) panel.setPadding(dp(36), dp(32), dp(36), dp(34));
        else panel.setPadding(dp(28), dp(24), dp(28), dp(26));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(surface);
        bg.setCornerRadius(dp(30));
        bg.setStroke(dp(1), lightStyle ? 0x15000000 : 0x1CFFFFFF);
        panel.setBackground(bg);

        TextView heading = new TextView(safeContext);
        heading.setText(title);
        heading.setTextSize(carPlay ? 32 : 25);
        heading.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        heading.setTextColor(primaryTextColor());
        heading.setGravity(Gravity.CENTER_VERTICAL);
        BarIcons.IconDrawable icon = BarIcons.of(kind, primaryTextColor());
        icon.setSignalState(true, 4, false, 0);
        int size = dp(carPlay ? 56 : 42);
        icon.setBounds(0, 0, size, size);
        heading.setCompoundDrawables(icon, null, null, null);
        heading.setCompoundDrawablePadding(dp(12));
        panel.addView(heading);
        return panel;
    }

    private boolean showSystemDialog(Dialog dialog, LinearLayout panel, String action,
                                     Runnable cancel, Runnable confirm) {
        LinearLayout buttons = new LinearLayout(safeContext);
        buttons.addView(makeFooterButton("Отмена", cancel), new LinearLayout.LayoutParams(0, -2, 1));
        TextView ok = makeBandChip(action, true, true, confirm);
        ok.setTextSize(22);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
        lp.leftMargin = dp(14);
        buttons.addView(ok, lp);
        addWithTopMargin(panel, buttons, dp(22));

        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        return showSystemDialog(dialog, panel, 660);
    }

    private boolean showSystemDialog(Dialog dialog, LinearLayout panel, int widthDp) {
        // Keep dialogs independent of periodic popup refreshes.
        android.view.Window window = dialog.getWindow();
        window.requestFeature(android.view.Window.FEATURE_NO_TITLE);
        window.setBackgroundDrawableResource(android.R.color.transparent);
        window.setDimAmount(.5f);
        boolean systemUi = "com.android.systemui".equals(safeContext.getPackageName());
        window.setType(systemUi ? NavBarController.TYPE_OEM_DOCK : WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
        ScrollView scroll = new ScrollView(safeContext);
        scroll.addView(panel);
        dialog.setContentView(scroll);
        int width = Math.min(dp(widthDp), safeContext.getResources().getDisplayMetrics().widthPixels - dp(48));
        window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        try {
            dialog.show();
            return true;
        } catch (RuntimeException e) {
            Log.w(SystemActions.TAG, "Unable to show connectivity dialog", e);
            return false;
        }
    }

    static boolean validHotspotPassword(String password) {
        return password.matches("[ -~]{8,63}");
    }

    private void showHotspotPassword() {
        if (passwordDialog != null) return;
        String password = ConnectivityHelper.hotspotPassword(safeContext);
        if (password == null || "*".equals(password)) {
            SystemActions.toast(safeContext, "ГУ не предоставило пароль точки доступа");
            return;
        }
        Dialog dialog = new Dialog(safeContext);
        LinearLayout panel = dialogPanel(BarIcons.Kind.HOTSPOT, "Пароль точки доступа");
        LinearLayout field = new LinearLayout(safeContext);
        field.setBackground(makeTileBackground(false));
        field.setGravity(Gravity.CENTER_VERTICAL);
        field.setPadding(dp(18), dp(10), dp(10), dp(10));
        EditText input = new EditText(safeContext);
        input.setSingleLine();
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        input.setSaveEnabled(false);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setTextColor(primaryTextColor());
        input.setHintTextColor(mutedTextColor());
        input.setBackground(null);
        input.setTextSize(23);
        input.setHint("Сейчас без пароля");
        input.setContentDescription("Пароль точки доступа");
        input.setText(password);
        input.setSelectAllOnFocus(true);
        field.addView(input, new LinearLayout.LayoutParams(0, dp(58), 1));
        TextView reveal = makeBandChip("Показать", false, true, null);
        reveal.setOnClickListener(v -> {
            boolean hidden = input.getTransformationMethod() instanceof PasswordTransformationMethod;
            input.setTransformationMethod(hidden ? null : PasswordTransformationMethod.getInstance());
            reveal.setText(hidden ? "Скрыть" : "Показать");
            input.setSelection(input.length());
        });
        field.addView(reveal);
        addWithTopMargin(panel, field, dp(20));
        String requirements = "8–63 символа: латинские буквы, цифры, пробелы и знаки.";
        TextView info = makeEmptyHint(requirements
                + " После смены пароля активная точка перезапустится. Подключите устройства заново.");
        info.setPadding(dp(4), dp(14), dp(4), 0);
        panel.addView(info);
        dialog.setOnDismissListener(d -> passwordDialog = null);
        boolean shown = showSystemDialog(dialog, panel, "Сохранить", dialog::dismiss, () -> {
            String next = input.getText().toString();
            if (next.equals(password)) {
                dialog.dismiss();
                return;
            }
            if (!validHotspotPassword(next)) {
                info.setTextColor(errColor());
                info.setText(requirements);
                return;
            }
            if (!ConnectivityHelper.changeHotspotPassword(safeContext, next,
                    () -> SystemActions.toast(safeContext, "Не удалось перезапустить точку доступа"))) {
                info.setTextColor(errColor());
                info.setText("ГУ не подтвердило смену пароля");
                return;
            }
            dialog.dismiss();
            SystemActions.toast(safeContext, "Пароль точки доступа изменён");
            scheduleRefresh();
        });
        if (shown) passwordDialog = dialog;
        else SystemActions.toast(safeContext, "Не удалось открыть настройки пароля");
    }

    static String pairingCode(int variant, int key) {
        if (variant != BluetoothDevice.PAIRING_VARIANT_PASSKEY_CONFIRMATION || key < 0 || key > 999999) return null;
        return String.format(Locale.ROOT, "%06d", key);
    }

    @SuppressLint("MissingPermission")
    boolean showPairingRequest(Intent intent) {
        BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
        String code = pairingCode(intent.getIntExtra(BluetoothDevice.EXTRA_PAIRING_VARIANT, -1),
                intent.getIntExtra(BluetoothDevice.EXTRA_PAIRING_KEY, -1));
        if (device == null || code == null || pairingDialog != null) return false;
        String name = device.getName();
        Dialog dialog = new Dialog(safeContext);
        dialog.setCancelable(false);
        LinearLayout panel = dialogPanel(BarIcons.Kind.BLUETOOTH, "Сопряжение Bluetooth");
        TextView prompt = makeEmptyHint("Сверьте код на устройстве «"
                + (TextUtils.isEmpty(name) ? device.getAddress() : name) + "»");
        prompt.setMaxLines(2);
        prompt.setEllipsize(TextUtils.TruncateAt.END);
        panel.addView(prompt);
        TextView digits = new TextView(safeContext);
        digits.setText(code);
        digits.setTextColor(primaryTextColor());
        digits.setTextSize(48);
        digits.setTypeface(Typeface.MONOSPACE);
        digits.setLetterSpacing(.15f);
        digits.setGravity(Gravity.CENTER);
        digits.setBackground(makeTileBackground(false));
        digits.setPadding(0, dp(14), 0, dp(14));
        panel.addView(digits);
        if (!showSystemDialog(dialog, panel, "Подтвердить",
                () -> confirmPairing(device, false), () -> confirmPairing(device, true))) return false;
        pairingDevice = device;
        pairingDialog = dialog;
        handler.postDelayed(pairingTimeout, 30000);
        return true;
    }

    @SuppressLint("MissingPermission")
    private void confirmPairing(BluetoothDevice device, boolean accept) {
        if (!device.equals(pairingDevice)) return;
        dismissPairing();
        try {
            if (device.setPairingConfirmation(accept)) return;
        } catch (RuntimeException ignored) {
        }
        SystemActions.toast(safeContext, "Не удалось ответить на запрос сопряжения");
    }

    void onBondStateChanged(Intent intent) {
        BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
        int state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR);
        if (device != null && device.equals(pairingDevice) && state != BluetoothDevice.BOND_BONDING) dismissPairing();
    }

    private void dismissPairing() {
        handler.removeCallbacks(pairingTimeout);
        if (pairingDialog != null) pairingDialog.dismiss();
        pairingDialog = null;
        pairingDevice = null;
    }

    void dismissDialogs() {
        dismissPairing();
        if (passwordDialog != null) passwordDialog.dismiss();
        if (phoneDialog != null) phoneDialog.dismiss();
    }

    // ---- Bluetooth Tab ----

    private void renderBluetoothTab(LinearLayout parent) {
        boolean btOn = ConnectivityHelper.isBluetoothEnabled();
        String connectedName = btOn ? ConnectivityHelper.getConnectedBluetoothName() : "";
        boolean btConnected = btOn && (!connectedName.isEmpty() || ConnectivityHelper.isAnyBluetoothConnected());
        String btSub = !btOn ? "Выкл"
                : !connectedName.isEmpty() ? ("Подключено: " + connectedName)
                : btConnected ? "Подключено"
                : "Не подключено";

        parent.addView(makeToggleRow(BarIcons.Kind.BLUETOOTH, "Bluetooth", btSub,
                btConnected ? connectedColor() : mutedTextColor(),
                btOn, false, () -> {
                    boolean ok = ConnectivityHelper.setBluetoothEnabled(!btOn);
                    if (!ok) {
                        SystemActions.toast(safeContext, "Не удалось переключить Bluetooth");
                    }
                    scheduleRefresh();
                }));

        // Quick CarPlay & Android Auto (OpenHeadUnit) projection tiles (gray when idle, colored when active)
        if (projectionController != null) {
            projectionController.refreshStates();
            addWithTopMargin(parent, makeProjectionQuickRow(), dp(14));
            String usb = projectionController.usbLabel();
            if (!usb.isEmpty()) {
                boolean active = projectionController.usbActive();
                addWithTopMargin(parent, makeProjectionTile(BarIcons.Kind.CARPLAY, usb,
                        active ? "CarPlay подключён • открыть" : projectionController.usbConnecting()
                                ? "Подключение…" : "Подключить CarPlay", active, projectionController.usbConnecting(),
                        () -> {
                            projectionController.selectUsb();
                            if (active) dismiss();
                        }, () -> {
                            if (projectionController.usbActive()) projectionController.disconnectCarPlay();
                        }), dp(10));
            }
        }

        TextView secTitle = new TextView(safeContext);
        secTitle.setText("Сопряжённые устройства");
        secTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        secTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        secTitle.setTextColor(mutedTextColor());
        addWithTopMargin(parent, secTitle, dp(20));

        if (!btOn) {
            addWithTopMargin(parent, makeEmptyHint("Включите Bluetooth для просмотра устройств"), dp(8));
        } else {
            List<ConnectivityHelper.BtDeviceItem> devices = ConnectivityHelper.listBondedBluetoothDevices();
            if (devices.isEmpty()) {
                addWithTopMargin(parent, makeEmptyHint("Нет сопряжённых устройств"), dp(8));
            } else {
                LinearLayout list = new LinearLayout(safeContext);
                list.setOrientation(LinearLayout.VERTICAL);
                ConnectivityHelper.BtDeviceItem aaPhone = activeAndroidPhone(devices);
                if (projectionController != null) {
                    devices.sort(java.util.Comparator.comparingInt(item ->
                            projectionController.isCarPlayActiveForDevice(item) ? 0 : item == aaPhone ? 1 : 2));
                }
                for (ConnectivityHelper.BtDeviceItem device : devices) {
                    View row = makeBtDeviceRow(device, device == aaPhone);
                    if (list.getChildCount() > 0) addWithTopMargin(list, row, dp(10));
                    else list.addView(row);
                }
                addWithTopMargin(parent, list, dp(10));
            }
        }

        addWithTopMargin(parent, makeFooterButton("Все настройки Bluetooth", () -> {
            dismiss();
            SystemActions.openSettings(safeContext, Settings.ACTION_BLUETOOTH_SETTINGS);
        }), dp(18));
    }

    private ConnectivityHelper.BtDeviceItem activeAndroidPhone(List<ConnectivityHelper.BtDeviceItem> devices) {
        if (projectionController == null || !projectionController.isAndroidAutoActive()) return null;
        // OHU reports the session without a MAC. Do not mark multiple phones as active.
        ConnectivityHelper.BtDeviceItem phone = null;
        for (ConnectivityHelper.BtDeviceItem item : devices) {
            if (!item.connected || projectionController.getBluetoothCapability(item.device)
                    != ProjectionController.BT_CAP_ANDROID) continue;
            if (phone != null) return null;
            phone = item;
        }
        return phone;
    }

    private View makeBtDeviceRow(ConnectivityHelper.BtDeviceItem item, boolean aaActiveHere) {
        int cap = projectionController != null
                ? projectionController.getBluetoothCapability(item.device)
                : ProjectionController.BT_CAP_UNKNOWN;
        boolean cpActiveHere = projectionController != null && projectionController.isCarPlayActiveForDevice(item);
        boolean showCp = projectionController != null && (cap != ProjectionController.BT_CAP_ANDROID)
                && (projectionController.isCarPlayServiceAvailable() || cap == ProjectionController.BT_CAP_IPHONE || cap == ProjectionController.BT_CAP_UNKNOWN);
        boolean showAa = projectionController != null && (cap != ProjectionController.BT_CAP_IPHONE)
                && (projectionController.isOpenHeadUnitInstalled() || cap == ProjectionController.BT_CAP_ANDROID || cap == ProjectionController.BT_CAP_UNKNOWN);
        boolean rowConnected = item.connected || cpActiveHere;

        LinearLayout row = new LinearLayout(safeContext);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(16), dp(18), dp(16));
        row.setBackground(makeTileBackground(rowConnected));

        BarIcons.IconDrawable icon = BarIcons.of(BarIcons.Kind.BLUETOOTH,
                rowConnected ? connectedColor() : primaryTextColor());
        icon.setSignalState(true, rowConnected ? 1 : 0, rowConnected, connectedColor());
        ImageView img = new ImageView(safeContext);
        img.setImageDrawable(icon);
        row.addView(img, new LinearLayout.LayoutParams(dp(38), dp(38)));

        LinearLayout texts = new LinearLayout(safeContext);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(safeContext);
        name.setText(item.name);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23);
        name.setTypeface(Typeface.create("sans-serif-medium", rowConnected ? Typeface.BOLD : Typeface.NORMAL));
        name.setTextColor(primaryTextColor());
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(name);

        TextView sub = new TextView(safeContext);
        if (cpActiveHere) {
            sub.setText(makeConnectedSubtitle("● CarPlay", "открыть", connectedColor()));
        } else if (aaActiveHere) {
            sub.setText(makeConnectedSubtitle("● Android Auto", "открыть", connectedColor()));
        } else if (item.connected) {
            sub.setText(makeConnectedSubtitle("● Подключено", "нажать для отключения", connectedColor()));
        } else {
            sub.setText("Сопряжено • нажать для подключения");
        }
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        sub.setTextColor(mutedTextColor());
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(sub);

        LinearLayout.LayoutParams txtLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        txtLp.leftMargin = dp(16);
        row.addView(texts, txtLp);

        if (projectionController != null) {
            if (showCp) {
                View cpBtn = makeBadgeIconButton(BarIcons.Kind.CARPLAY, cpActiveHere,
                        v -> {
                            boolean wasActive = projectionController.isCarPlayActiveForDevice(item);
                            projectionController.handleCarPlayTap(item);
                            if (wasActive) dismiss();
                            else scheduleRefresh();
                        },
                        v -> {
                            if (projectionController.isCarPlayActiveForDevice(item)) {
                                projectionController.disconnectCarPlay();
                                scheduleRefresh();
                            }
                            return true;
                        });
                LinearLayout.LayoutParams cpLp = new LinearLayout.LayoutParams(dp(56), dp(56));
                cpLp.leftMargin = dp(10);
                row.addView(cpBtn, cpLp);
            }
            if (showAa) {
                View aaBtn = makeBadgeIconButton(BarIcons.Kind.ANDROID_AUTO, aaActiveHere,
                        v -> {
                            if (projectionController.handleAndroidAutoTap(item)) dismiss();
                            else scheduleRefresh();
                        },
                        v -> {
                            if (projectionController.isAndroidAutoActive()
                                    || projectionController.isAndroidAutoConnecting()) {
                                projectionController.disconnectAndroidAuto();
                                scheduleRefresh();
                            }
                            return true;
                        });
                LinearLayout.LayoutParams aaLp = new LinearLayout.LayoutParams(dp(56), dp(56));
                aaLp.leftMargin = dp(8);
                row.addView(aaBtn, aaLp);
            }
        }
        if (rowConnected && !showCp && !showAa) {
            TextView pill = makeStatusPill("● Подключено", connectedColor(), connectedBadgeBgColor());
            LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pillLp.leftMargin = dp(12);
            row.addView(pill, pillLp);
        }

        if (cpActiveHere || aaActiveHere) {
            row.setOnClickListener(v -> {
                if (cpActiveHere) projectionController.openCarPlayUi();
                else projectionController.openAndroidAutoUi();
                dismiss();
            });
            row.setOnLongClickListener(v -> {
                if (cpActiveHere) projectionController.disconnectCarPlay();
                else projectionController.disconnectAndroidAuto();
                scheduleRefresh();
                return true;
            });
            return row;
        }
        row.setOnClickListener(v -> {
            boolean wantConnect = !item.connected;
            ConnectivityHelper.toggleBluetoothDevice(safeContext, item.device, wantConnect);
            SystemActions.toast(safeContext, (wantConnect ? "Подключение к " : "Отключение от ") + item.name + "…");
            scheduleRefresh();
        });
        return row;
    }

    private TextView carPlayButton(String label, boolean primary, Runnable action) {
        TextView button = makeFooterButton(label, action);
        button.setTextSize(28);
        button.setPadding(dp(26), dp(24), dp(26), dp(24));
        if (primary) {
            ((GradientDrawable) button.getBackground()).setColor(primaryTextColor());
            button.setTextColor(inverseColor());
        }
        return button;
    }

    Dialog showCarPlayConfirmation(String message, String yes, String no, Runnable action) {
        if (phoneDialog != null) phoneDialog.dismiss();
        Dialog dialog = new Dialog(safeContext);
        LinearLayout panel = dialogPanel(BarIcons.Kind.CARPLAY, "Apple CarPlay");
        TextView question = new TextView(safeContext);
        question.setText(message);
        question.setTextSize(28);
        question.setTextColor(primaryTextColor());
        addWithTopMargin(panel, question, dp(28));

        LinearLayout buttons = new LinearLayout(safeContext);
        buttons.addView(carPlayButton(no, false, dialog::dismiss), new LinearLayout.LayoutParams(0, -1, 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
        lp.leftMargin = dp(16);
        buttons.addView(carPlayButton(yes, true, () -> {
            dialog.dismiss();
            action.run();
        }), lp);
        addWithTopMargin(panel, buttons, dp(32));
        return showSystemDialog(dialog, panel, 880) ? dialog : null;
    }

    private void handleCarPlayTile() {
        if (projectionController.isCarPlayConnecting() || phoneDialog != null) return;
        if (projectionController.isCarPlayActive() || !projectionController.usbLabel().isEmpty()) {
            projectionController.handleCarPlayTap(null);
            return;
        }
        List<ConnectivityHelper.BtDeviceItem> phones = new ArrayList<>();
        for (ConnectivityHelper.BtDeviceItem item : ConnectivityHelper.listBondedBluetoothDevices()) {
            if (projectionController.getBluetoothCapability(item.device) == ProjectionController.BT_CAP_IPHONE) {
                phones.add(item);
            }
        }
        if (phones.isEmpty()) {
            SystemActions.toast(safeContext, "Нет сопряжённых iPhone с поддержкой CarPlay");
            return;
        }
        if (phones.size() == 1) {
            projectionController.handleCarPlayTap(phones.get(0));
            return;
        }

        Dialog dialog = new Dialog(safeContext);
        LinearLayout panel = dialogPanel(BarIcons.Kind.CARPLAY, "Выберите iPhone для CarPlay");
        for (ConnectivityHelper.BtDeviceItem phone : phones) {
            LinearLayout row = new LinearLayout(safeContext);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(26), dp(25), dp(26), dp(25));
            row.setBackground(makeTileBackground(false));
            TextView name = new TextView(safeContext);
            name.setText(phone.name);
            name.setTextColor(primaryTextColor());
            name.setTextSize(30);
            name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
            TextView suffix = new TextView(safeContext);
            suffix.setText(phone.address.substring(12));
            suffix.setTextColor(mutedTextColor());
            suffix.setTextSize(24);
            suffix.setPadding(dp(12), 0, 0, 0);
            row.addView(suffix);
            row.setOnClickListener(v -> {
                dialog.dismiss();
                projectionController.handleCarPlayTap(phone);
                scheduleRefresh();
            });
            addWithTopMargin(panel, row, dp(panel.getChildCount() == 1 ? 28 : 14));
        }
        addWithTopMargin(panel, carPlayButton("Отмена", false, dialog::dismiss), dp(28));
        dialog.setOnDismissListener(d -> phoneDialog = null);
        if (showSystemDialog(dialog, panel, 880)) phoneDialog = dialog;
        else SystemActions.toast(safeContext, "Выберите iPhone в панели Bluetooth");
    }

    private View makeProjectionQuickRow() {
        LinearLayout row = new LinearLayout(safeContext);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        boolean cpActive = projectionController.isCarPlayActive();
        String cpSub = projectionController.carPlaySubtitle();
        View cpTile = makeProjectionTile(BarIcons.Kind.CARPLAY, "CarPlay", cpSub, cpActive, projectionController.isCarPlayConnecting(),
                () -> {
                    boolean wasActive = projectionController.isCarPlayActive();
                    handleCarPlayTile();
                    if (wasActive) dismiss();
                    else scheduleRefresh();
                },
                () -> {
                    if (projectionController.isCarPlayActive()) {
                        projectionController.disconnectCarPlay();
                        scheduleRefresh();
                    }
                });
        row.addView(cpTile, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        boolean aaActive = projectionController.isAndroidAutoActive();
        boolean aaConnecting = projectionController.isAndroidAutoConnecting();
        String aaSub = projectionController.androidAutoSubtitle();
        View aaTile = makeProjectionTile(BarIcons.Kind.ANDROID_AUTO, "Android Auto", aaSub,
                aaActive, aaConnecting,
                () -> {
                    if (projectionController.handleAndroidAutoTap(findPreferredAndroidDevice())) dismiss();
                    else scheduleRefresh();
                },
                () -> {
                    if (projectionController.isAndroidAutoActive()
                            || projectionController.isAndroidAutoConnecting()) {
                        projectionController.disconnectAndroidAuto();
                        scheduleRefresh();
                    }
                });
        LinearLayout.LayoutParams aaLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        aaLp.leftMargin = dp(12);
        row.addView(aaTile, aaLp);
        return row;
    }

    private View makeProjectionTile(BarIcons.Kind kind, String title, String subtitle, boolean active,
                                    boolean connecting, Runnable onTap, Runnable onLongTap) {

        LinearLayout tile = new LinearLayout(safeContext);
        tile.setOrientation(LinearLayout.HORIZONTAL);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(dp(16), dp(18), dp(16), dp(18));
        tile.setBackground(makeTileBackground(active));

        BarIcons.IconDrawable badge = BarIcons.of(kind, Color.WHITE);
        badge.setSignalState(active, active ? 1 : 0, false, 0);
        badge.setConnecting(connecting);
        ImageView img = new ImageView(safeContext);
        img.setImageDrawable(badge);
        tile.addView(img, new LinearLayout.LayoutParams(dp(48), dp(48)));

        LinearLayout texts = new LinearLayout(safeContext);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView titleView = new TextView(safeContext);
        titleView.setText(title);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        titleView.setTypeface(Typeface.create("sans-serif-medium", active ? Typeface.BOLD : Typeface.NORMAL));
        titleView.setTextColor(primaryTextColor());
        titleView.setSingleLine(true);
        texts.addView(titleView);

        TextView subView = new TextView(safeContext);
        subView.setText(subtitle);
        subView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        subView.setTypeface(Typeface.create("sans-serif-medium", active ? Typeface.BOLD : Typeface.NORMAL));
        subView.setTextColor(active ? connectedColor() : mutedTextColor());
        subView.setMaxLines(active && kind == BarIcons.Kind.CARPLAY ? 4 : 2);
        subView.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(subView);

        LinearLayout.LayoutParams txtLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        txtLp.leftMargin = dp(14);
        tile.addView(texts, txtLp);

        tile.setOnClickListener(v -> onTap.run());
        tile.setOnLongClickListener(v -> {
            onLongTap.run();
            return true;
        });
        return tile;
    }

    private View makeBadgeIconButton(BarIcons.Kind kind, boolean active,
                                     View.OnClickListener onClick, View.OnLongClickListener onLongClick) {
        BarIcons.IconDrawable drawable = BarIcons.of(kind, Color.WHITE);
        drawable.setSignalState(active, active ? 1 : 0, false, 0);
        ImageView img = new ImageView(safeContext);
        img.setImageDrawable(drawable);
        img.setPadding(dp(2), dp(2), dp(2), dp(2));
        img.setOnClickListener(onClick);
        img.setOnLongClickListener(onLongClick);
        return img;
    }

    private ConnectivityHelper.BtDeviceItem findPreferredAndroidDevice() {
        List<ConnectivityHelper.BtDeviceItem> devices = ConnectivityHelper.listBondedBluetoothDevices();
        for (ConnectivityHelper.BtDeviceItem item : devices) {
            if (projectionController.getBluetoothCapability(item.device) == ProjectionController.BT_CAP_ANDROID) return item;
        }
        return null;
    }

    // ---- GPS Tab ----

    private void renderGpsTab(LinearLayout parent) {
        ConnectivityHelper.GpsSnapshot gps = ConnectivityHelper.readGpsSnapshot(safeContext);
        int statusColor = !gps.enabled ? mutedTextColor() : gps.hasFix ? connectedColor() : warnColor();

        parent.addView(makeToggleRow(BarIcons.Kind.GPS, "Геолокация (GPS)", gps.statusLabel(), statusColor,
                gps.enabled, false, () -> {
                    boolean direct = ConnectivityHelper.toggleGps(safeContext, !gps.enabled);
                    if (!direct) {
                        dismiss();
                    } else {
                        scheduleRefresh();
                    }
                }));

        // Details card
        LinearLayout infoBox = new LinearLayout(safeContext);
        infoBox.setOrientation(LinearLayout.VERTICAL);
        infoBox.setPadding(dp(22), dp(18), dp(22), dp(18));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(tileBgColor());
        bg.setCornerRadius(dp(20));
        infoBox.setBackground(bg);

        infoBox.addView(makeInfoLine("Состояние", gps.statusLabel(), statusColor));
        String satText = !gps.enabled ? "—"
                : gps.hasSatelliteInfo
                ? (gps.usedSatellites + " в работе / " + gps.totalSatellites + " видно")
                : "ожидание данных…";
        addWithTopMargin(infoBox, makeInfoLine("Спутники", satText, primaryTextColor()), dp(12));

        String accText = !gps.enabled || !gps.hasFix ? "—"
                : gps.hasAccuracy ? String.format(Locale.getDefault(), "±%.0f м", gps.accuracyMeters)
                : "есть фикс";
        addWithTopMargin(infoBox, makeInfoLine("Точность", accText, primaryTextColor()), dp(12));

        addWithTopMargin(parent, infoBox, dp(16));

        addWithTopMargin(parent, makeFooterButton("Настройки геолокации", () -> {
            dismiss();
            SystemActions.openSettings(safeContext, Settings.ACTION_LOCATION_SOURCE_SETTINGS);
        }), dp(18));
    }

    // ---- Reusable UI pieces ----

    private LinearLayout makeToggleRow(BarIcons.Kind kind, String title, String subtitle, int subtitleColor,
                                       boolean isOn, boolean busy, Runnable onToggle) {
        LinearLayout row = new LinearLayout(safeContext);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(22), dp(18), dp(18), dp(18));
        ImageView icon = new ImageView(safeContext);
        BarIcons.IconDrawable drawable = BarIcons.of(kind, primaryTextColor());
        drawable.setSignalState(isOn, isOn ? 4 : 0, false, 0);
        icon.setImageDrawable(drawable);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(42), dp(42));
        iconLp.rightMargin = dp(20);
        row.addView(icon, iconLp);

        LinearLayout texts = new LinearLayout(safeContext);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView titleView = new TextView(safeContext);
        titleView.setText(title);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 25);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        titleView.setTextColor(primaryTextColor());
        texts.addView(titleView);

        TextView subView = new TextView(safeContext);
        subView.setText(subtitle);
        subView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        subView.setTextColor(subtitleColor);
        subView.setSingleLine(true);
        subView.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(subView);

        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout track = new FrameLayout(safeContext);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(24));
        bg.setColor(isOn ? primaryTextColor() : (lightStyle ? 0x30000000 : 0x38FFFFFF));
        track.setBackground(bg);
        View thumb = new View(safeContext);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(isOn ? inverseColor() : primaryTextColor());
        thumb.setBackground(dot);
        track.setPadding(dp(5), 0, dp(5), 0);
        track.addView(thumb, new FrameLayout.LayoutParams(dp(36), dp(36),
                Gravity.CENTER_VERTICAL | (isOn ? Gravity.END : Gravity.START)));
        track.setContentDescription(busy ? "Переключение" : isOn ? "Включено" : "Выключено");
        track.setAlpha(busy ? .5f : 1f);
        row.addView(track, new LinearLayout.LayoutParams(dp(82), dp(46)));

        if (!busy && onToggle != null) {
            GradientDrawable mask = new GradientDrawable();
            mask.setColor(Color.WHITE);
            mask.setCornerRadius(dp(20));
            row.setBackground(new RippleDrawable(
                    ColorStateList.valueOf(primaryTextColor()), null, mask));
            row.setOnClickListener(v -> onToggle.run());
        }
        return row;
    }

    private LinearLayout makeInfoLine(String label, String value, int valueColor) {
        LinearLayout line = new LinearLayout(safeContext);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        TextView left = new TextView(safeContext);
        left.setText(label);
        left.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        left.setTextColor(mutedTextColor());
        line.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView right = new TextView(safeContext);
        right.setText(value);
        right.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        right.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        right.setTextColor(valueColor);
        line.addView(right);
        return line;
    }

    private TextView makeEmptyHint(String text) {
        TextView tv = new TextView(safeContext);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        tv.setTextColor(mutedTextColor());
        tv.setPadding(dp(6), dp(14), dp(6), dp(14));
        return tv;
    }

    private TextView makeFooterButton(String label, Runnable onClick) {
        TextView btn = new TextView(safeContext);
        btn.setText(label);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        btn.setTextColor(primaryTextColor());
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(20), dp(18), dp(20), dp(18));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(tileBgColor());
        bg.setCornerRadius(dp(18));
        btn.setBackground(bg);
        btn.setOnClickListener(v -> onClick.run());
        return btn;
    }

    private void addWithTopMargin(LinearLayout parent, View child, int topMarginPx) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = topMarginPx;
        parent.addView(child, lp);
    }

    private void scheduleRefresh() {
        handler.postDelayed(() -> {
            if (popupRoot != null) renderActiveTab();
            if (onBarRefresh != null) onBarRefresh.run();
        }, 450L);
        handler.postDelayed(() -> {
            if (popupRoot != null) renderActiveTab();
            if (onBarRefresh != null) onBarRefresh.run();
        }, 1_400L);
    }

    @SuppressWarnings("deprecation")
    private void registerReceivers() {
        if (receiverRegistered || safeContext == null) return;
        try {
            IntentFilter filter = new IntentFilter();
            filter.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
            filter.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
            filter.addAction(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION);
            filter.addAction(ConnectivityHelper.WIFI_AP_STATE_CHANGED);
            filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
            filter.addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED);
            filter.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
            filter.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
            filter.addAction(LocationManager.PROVIDERS_CHANGED_ACTION);
            filter.addAction(LocationManager.MODE_CHANGED_ACTION);
            safeContext.registerReceiver(popupReceiver, filter);
            receiverRegistered = true;
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "Failed to register popup receiver", t);
        }
    }

    private void unregisterReceivers() {
        if (!receiverRegistered || safeContext == null) return;
        try {
            safeContext.unregisterReceiver(popupReceiver);
        } catch (Throwable ignored) {
        }
        receiverRegistered = false;
    }

    int primaryTextColor() {
        return primary;
    }

    int mutedTextColor() {
        return muted;
    }

    int tileBgColor() {
        return pillFill;
    }

    private GradientDrawable makeTileBackground(boolean highlighted) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(18));
        bg.setColor(highlighted ? BarIcons.withAlpha(connectedColor(), 38) : tileBgColor());
        if (highlighted) {
            bg.setStroke(dp(1), BarIcons.withAlpha(connectedColor(), 125));
        }
        return bg;
    }

    private TextView makeStatusPill(String label, int accentColor, int bgColor) {
        TextView pill = new TextView(safeContext);
        pill.setText(label);
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        pill.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        pill.setTextColor(accentColor);
        pill.setSingleLine(true);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(14), dp(6), dp(14), dp(6));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(20));
        bg.setColor(bgColor);
        pill.setBackground(bg);
        return pill;
    }

    private static CharSequence makeConnectedSubtitle(String status, String action, int accentColor) {
        SpannableString ss = new SpannableString(status + " • " + action);
        ss.setSpan(new ForegroundColorSpan(accentColor), 0, status.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        ss.setSpan(new StyleSpan(Typeface.BOLD), 0, status.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return ss;
    }

    private int connectedColor() {
        if (accent != 0) return accent;
        return lightStyle ? 0xFF363636 : 0xFFE6E6E6;
    }

    private int connectedBadgeBgColor() {
        return BarIcons.withAlpha(connectedColor(), 28);
    }

    int progressColor() {
        return primary;
    }

    int inverseColor() {
        return surface;
    }

    private int warnColor() {
        return lightStyle ? 0xFFB45309 : 0xFFFBBF24;
    }

    private int errColor() {
        return lightStyle ? 0xFFB91C1C : 0xFFF87171;
    }

    private int dp(int value) {
        return Math.round(value * safeContext.getResources().getDisplayMetrics().density);
    }
}
