package com.ecarx.systemui.plugin;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.location.LocationManager;
import android.net.wifi.WifiManager;
import android.os.Binder;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

/**
 * Floating popup panel anchored below the custom top status bar for quick Wi-Fi, Hotspot,
 * Bluetooth, and GPS controls without leaving the current app.
 */
final class ConnectivityPopupController {
    enum Tab {
        WIFI,
        BLUETOOTH,
        GPS
    }

    private static final long LIVE_REFRESH_MS = 2_000L;

    private final Context safeContext;
    private final WindowManager windowManager;
    private final Runnable onRequestInternetProbe;
    private final Runnable onBarRefresh;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private View popupRoot;
    private LinearLayout contentContainer;
    private TextView tabWifiBtn;
    private TextView tabBtBtn;
    private TextView tabGpsBtn;

    private Tab activeTab = Tab.WIFI;
    private boolean lightStyle = false;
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

    ConnectivityPopupController(Context context, Runnable onRequestInternetProbe, Runnable onBarRefresh) {
        Context host = SystemActions.getHostContext(context);
        Context displayCtx = createDefaultDisplayContext(host);
        this.safeContext = displayCtx != null ? displayCtx : host;
        this.windowManager = this.safeContext != null
                ? (WindowManager) this.safeContext.getSystemService(Context.WINDOW_SERVICE)
                : null;
        this.onRequestInternetProbe = onRequestInternetProbe;
        this.onBarRefresh = onBarRefresh;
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

    void setAppearance(boolean lightStyle, int topBarHeightDp) {
        boolean changed = this.lightStyle != lightStyle || this.topBarHeightDp != topBarHeightDp;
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
                    lp.setTitle("AtlasConnectivityPopup");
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
                Log.e(SystemActions.TAG, "Failed to attach connectivity popup");
                return;
            }
            registerReceivers();
            updateTabButtons();
            renderActiveTab();
            triggerTabSideEffects(activeTab);
            handler.removeCallbacks(liveRefreshTask);
            handler.postDelayed(liveRefreshTask, LIVE_REFRESH_MS);
        } catch (Throwable t) {
            Log.e(SystemActions.TAG, "show connectivity popup failed", t);
        }
    }

    void dismiss() {
        handler.removeCallbacks(liveRefreshTask);
        unregisterReceivers();
        View old = popupRoot;
        popupRoot = null;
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

        LinearLayout card = new LinearLayout(safeContext);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(18), dp(20), dp(18));
        card.setClickable(true); // Prevent taps inside the card from dismissing via backdrop.
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(lightStyle ? 0xF7F2F5F9 : 0xF5141923);
        cardBg.setCornerRadius(dp(24));
        cardBg.setStroke(Math.max(1, dp(1)), lightStyle ? 0x26000000 : 0x33FFFFFF);
        card.setBackground(cardBg);

        // Header: 3 tab pills + close button
        LinearLayout header = new LinearLayout(safeContext);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        tabWifiBtn = makeTabButton("Wi-Fi", Tab.WIFI);
        tabBtBtn = makeTabButton("Bluetooth", Tab.BLUETOOTH);
        tabGpsBtn = makeTabButton("GPS", Tab.GPS);

        header.addView(tabWifiBtn, tabLp(0));
        header.addView(tabBtBtn, tabLp(dp(8)));
        header.addView(tabGpsBtn, tabLp(dp(8)));

        TextView closeBtn = new TextView(safeContext);
        closeBtn.setText("✕");
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        closeBtn.setTextColor(mutedTextColor());
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setOnClickListener(v -> dismiss());
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(dp(42), dp(42));
        closeLp.leftMargin = dp(8);
        header.addView(closeBtn, closeLp);

        card.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        contentContainer = new LinearLayout(safeContext);
        contentContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams contentLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        contentLp.topMargin = dp(14);
        card.addView(contentContainer, contentLp);

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                dp(490), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        cardLp.topMargin = dp(topBarHeightDp + 10);
        cardLp.rightMargin = dp(20);
        backdrop.addView(card, cardLp);
        return backdrop;
    }

    private TextView makeTabButton(String label, Tab tab) {
        TextView btn = new TextView(safeContext);
        btn.setText(label);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        btn.setGravity(Gravity.CENTER);
        btn.setSingleLine(true);
        btn.setPadding(dp(12), dp(10), dp(12), dp(10));
        btn.setOnClickListener(v -> {
            if (activeTab != tab) {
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
        bg.setCornerRadius(dp(14));
        if (selected) {
            bg.setColor(accentColor());
            btn.setTextColor(Color.WHITE);
        } else {
            bg.setColor(tileBgColor());
            btn.setTextColor(primaryTextColor());
        }
        btn.setBackground(bg);
    }

    private void renderActiveTab() {
        if (contentContainer == null) return;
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
            if (netState == ConnectivityHelper.InternetState.FULL) {
                wifiAccentStatus = okColor();
            } else if (netState == ConnectivityHelper.InternetState.LIMITED) {
                wifiAccentStatus = warnColor();
            } else if (netState == ConnectivityHelper.InternetState.OFFLINE) {
                wifiAccentStatus = errColor();
            }
        }

        parent.addView(makeToggleRow("Wi-Fi", wifiSubtitle, wifiAccentStatus, wifiOn, false, () -> {
            boolean ok = ConnectivityHelper.setWifiEnabled(safeContext, !wifiOn);
            if (!ok) {
                SystemActions.toast(safeContext, "Не удалось переключить Wi-Fi");
            }
            scheduleRefresh();
        }));

        // Hotspot row
        ConnectivityHelper.HotspotState hsState = ConnectivityHelper.readHotspotState(safeContext);
        String hsSsid = hsState.isOn() ? ConnectivityHelper.readHotspotSsid(safeContext) : "";
        String hsSub = hsState.isOn() && !hsSsid.isEmpty()
                ? ("Включена • " + hsSsid)
                : hsState.label();
        LinearLayout hsRow = makeToggleRow("Точка доступа", hsSub,
                hsState.isOn() ? okColor() : mutedTextColor(),
                hsState.isOn(), hsState.isBusy(), () -> {
                    ConnectivityHelper.setHotspotEnabled(safeContext, !hsState.isOn(),
                            () -> SystemActions.toast(safeContext, "Не удалось переключить точку доступа"));
                    scheduleRefresh();
                });
        addWithTopMargin(parent, hsRow, dp(10));

        // Networks section header + Refresh button
        LinearLayout secHeader = new LinearLayout(safeContext);
        secHeader.setOrientation(LinearLayout.HORIZONTAL);
        secHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView secTitle = new TextView(safeContext);
        secTitle.setText("Сети Wi-Fi");
        secTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        secTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        secTitle.setTextColor(mutedTextColor());
        secHeader.addView(secTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView refreshBtn = new TextView(safeContext);
        refreshBtn.setText("Обновить");
        refreshBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        refreshBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        refreshBtn.setTextColor(accentColor());
        refreshBtn.setPadding(dp(10), dp(6), dp(4), dp(6));
        refreshBtn.setOnClickListener(v -> {
            ConnectivityHelper.startWifiScan(safeContext);
            if (onRequestInternetProbe != null) onRequestInternetProbe.run();
            SystemActions.toast(safeContext, "Обновление списка сетей…");
            scheduleRefresh();
        });
        secHeader.addView(refreshBtn);
        addWithTopMargin(parent, secHeader, dp(14));

        if (!wifiOn) {
            addWithTopMargin(parent, makeEmptyHint("Включите Wi-Fi для просмотра доступных сетей"), dp(6));
        } else {
            List<ConnectivityHelper.WifiNetworkItem> networks = ConnectivityHelper.listWifiNetworks(safeContext);
            if (networks.isEmpty()) {
                addWithTopMargin(parent, makeEmptyHint("Сети не найдены (идёт сканирование…)"), dp(6));
            } else {
                ScrollView scroller = makeBoundedScrollView(dp(320));
                LinearLayout list = new LinearLayout(safeContext);
                list.setOrientation(LinearLayout.VERTICAL);
                for (int i = 0; i < networks.size(); i++) {
                    ConnectivityHelper.WifiNetworkItem item = networks.get(i);
                    View row = makeWifiItemRow(item);
                    if (i > 0) addWithTopMargin(list, row, dp(6));
                    else list.addView(row);
                }
                scroller.addView(list);
                addWithTopMargin(parent, scroller, dp(8));
            }
        }

        addWithTopMargin(parent, makeFooterButton("Все настройки Wi-Fi", () -> {
            dismiss();
            SystemActions.openSettings(safeContext, Settings.ACTION_WIFI_SETTINGS);
        }), dp(14));
    }

    private View makeWifiItemRow(ConnectivityHelper.WifiNetworkItem item) {
        LinearLayout row = new LinearLayout(safeContext);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        if (item.connected) {
            bg.setColor(selectedTileBgColor());
            bg.setStroke(Math.max(1, dp(1)), accentColor());
        } else {
            bg.setColor(tileBgColor());
        }
        row.setBackground(bg);

        BarIcons.IconDrawable icon = BarIcons.of(BarIcons.Kind.WIFI,
                item.connected ? accentColor() : primaryTextColor());
        icon.setSignalState(true, item.level, false, 0);
        ImageView img = new ImageView(safeContext);
        img.setImageDrawable(icon);
        row.addView(img, new LinearLayout.LayoutParams(dp(26), dp(26)));

        LinearLayout texts = new LinearLayout(safeContext);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(safeContext);
        name.setText(item.ssid);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        name.setTextColor(primaryTextColor());
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(name);

        TextView sub = new TextView(safeContext);
        String desc = item.connected ? "Подключено"
                : item.saved ? "Сохранённая • нажать для подключения"
                : !item.secured ? "Открытая сеть"
                : "Защищена • открыть настройки";
        sub.setText(desc);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sub.setTextColor(item.connected ? okColor() : mutedTextColor());
        sub.setSingleLine(true);
        texts.addView(sub);

        LinearLayout.LayoutParams txtLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        txtLp.leftMargin = dp(12);
        row.addView(texts, txtLp);

        row.setOnClickListener(v -> {
            if (item.connected) return;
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

    // ---- Bluetooth Tab ----

    private void renderBluetoothTab(LinearLayout parent) {
        boolean btOn = ConnectivityHelper.isBluetoothEnabled();
        String connectedName = btOn ? ConnectivityHelper.getConnectedBluetoothName() : "";
        String btSub = !btOn ? "Выкл"
                : !connectedName.isEmpty() ? ("Подключено: " + connectedName)
                : ConnectivityHelper.isAnyBluetoothConnected() ? "Подключено"
                : "Не подключено";

        parent.addView(makeToggleRow("Bluetooth", btSub,
                !connectedName.isEmpty() ? okColor() : mutedTextColor(),
                btOn, false, () -> {
                    boolean ok = ConnectivityHelper.setBluetoothEnabled(!btOn);
                    if (!ok) {
                        SystemActions.toast(safeContext, "Не удалось переключить Bluetooth");
                    }
                    scheduleRefresh();
                }));

        TextView secTitle = new TextView(safeContext);
        secTitle.setText("Сопряжённые устройства");
        secTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        secTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        secTitle.setTextColor(mutedTextColor());
        addWithTopMargin(parent, secTitle, dp(14));

        if (!btOn) {
            addWithTopMargin(parent, makeEmptyHint("Включите Bluetooth для просмотра устройств"), dp(6));
        } else {
            List<ConnectivityHelper.BtDeviceItem> devices = ConnectivityHelper.listBondedBluetoothDevices();
            if (devices.isEmpty()) {
                addWithTopMargin(parent, makeEmptyHint("Нет сопряжённых устройств"), dp(6));
            } else {
                ScrollView scroller = makeBoundedScrollView(dp(340));
                LinearLayout list = new LinearLayout(safeContext);
                list.setOrientation(LinearLayout.VERTICAL);
                for (int i = 0; i < devices.size(); i++) {
                    View row = makeBtDeviceRow(devices.get(i));
                    if (i > 0) addWithTopMargin(list, row, dp(6));
                    else list.addView(row);
                }
                scroller.addView(list);
                addWithTopMargin(parent, scroller, dp(8));
            }
        }

        addWithTopMargin(parent, makeFooterButton("Все настройки Bluetooth", () -> {
            dismiss();
            SystemActions.openSettings(safeContext, Settings.ACTION_BLUETOOTH_SETTINGS);
        }), dp(14));
    }

    private View makeBtDeviceRow(ConnectivityHelper.BtDeviceItem item) {
        LinearLayout row = new LinearLayout(safeContext);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        if (item.connected) {
            bg.setColor(selectedTileBgColor());
            bg.setStroke(Math.max(1, dp(1)), accentColor());
        } else {
            bg.setColor(tileBgColor());
        }
        row.setBackground(bg);

        BarIcons.IconDrawable icon = BarIcons.of(BarIcons.Kind.BLUETOOTH,
                item.connected ? accentColor() : primaryTextColor());
        icon.setSignalState(true, item.connected ? 1 : 0, item.connected, okColor());
        ImageView img = new ImageView(safeContext);
        img.setImageDrawable(icon);
        row.addView(img, new LinearLayout.LayoutParams(dp(26), dp(26)));

        LinearLayout texts = new LinearLayout(safeContext);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(safeContext);
        name.setText(item.name);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        name.setTextColor(primaryTextColor());
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(name);

        TextView sub = new TextView(safeContext);
        sub.setText(item.connected ? "Подключено • нажать для отключения" : "Сопряжено • нажать для подключения");
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sub.setTextColor(item.connected ? okColor() : mutedTextColor());
        sub.setSingleLine(true);
        texts.addView(sub);

        LinearLayout.LayoutParams txtLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        txtLp.leftMargin = dp(12);
        row.addView(texts, txtLp);

        row.setOnClickListener(v -> {
            boolean wantConnect = !item.connected;
            ConnectivityHelper.toggleBluetoothDevice(safeContext, item.device, wantConnect);
            SystemActions.toast(safeContext, (wantConnect ? "Подключение к " : "Отключение от ") + item.name + "…");
            scheduleRefresh();
        });
        return row;
    }

    // ---- GPS Tab ----

    private void renderGpsTab(LinearLayout parent) {
        ConnectivityHelper.GpsSnapshot gps = ConnectivityHelper.readGpsSnapshot(safeContext);
        int statusColor = !gps.enabled ? mutedTextColor() : gps.hasFix ? okColor() : warnColor();

        parent.addView(makeToggleRow("Геолокация (GPS)", gps.statusLabel(), statusColor,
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
        infoBox.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(tileBgColor());
        bg.setCornerRadius(dp(16));
        infoBox.setBackground(bg);

        infoBox.addView(makeInfoLine("Состояние", gps.statusLabel(), statusColor));
        String satText = !gps.enabled ? "—"
                : gps.hasSatelliteInfo
                ? (gps.usedSatellites + " в работе / " + gps.totalSatellites + " видно")
                : "ожидание данных…";
        addWithTopMargin(infoBox, makeInfoLine("Спутники", satText, primaryTextColor()), dp(8));

        String accText = !gps.enabled || !gps.hasFix ? "—"
                : gps.hasAccuracy ? String.format(Locale.getDefault(), "±%.0f м", gps.accuracyMeters)
                : "есть фикс";
        addWithTopMargin(infoBox, makeInfoLine("Точность", accText, primaryTextColor()), dp(8));

        addWithTopMargin(parent, infoBox, dp(12));

        addWithTopMargin(parent, makeFooterButton("Настройки геолокации", () -> {
            dismiss();
            SystemActions.openSettings(safeContext, Settings.ACTION_LOCATION_SOURCE_SETTINGS);
        }), dp(14));
    }

    // ---- Reusable UI pieces ----

    private LinearLayout makeToggleRow(String title, String subtitle, int subtitleColor,
                                       boolean isOn, boolean busy, Runnable onToggle) {
        LinearLayout row = new LinearLayout(safeContext);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(14), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(tileBgColor());
        bg.setCornerRadius(dp(16));
        row.setBackground(bg);

        LinearLayout texts = new LinearLayout(safeContext);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView titleView = new TextView(safeContext);
        titleView.setText(title);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        titleView.setTextColor(primaryTextColor());
        texts.addView(titleView);

        TextView subView = new TextView(safeContext);
        subView.setText(subtitle);
        subView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        subView.setTextColor(subtitleColor);
        subView.setSingleLine(true);
        subView.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(subView);

        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView pill = new TextView(safeContext);
        pill.setText(busy ? "…" : isOn ? "Вкл" : "Выкл");
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        pill.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(18), dp(10), dp(18), dp(10));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setCornerRadius(dp(14));
        if (isOn) {
            pillBg.setColor(accentColor());
            pill.setTextColor(Color.WHITE);
        } else {
            pillBg.setColor(lightStyle ? 0x22000000 : 0x28FFFFFF);
            pill.setTextColor(primaryTextColor());
        }
        pill.setBackground(pillBg);
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(dp(84), ViewGroup.LayoutParams.WRAP_CONTENT);
        pillLp.leftMargin = dp(12);
        row.addView(pill, pillLp);

        if (!busy && onToggle != null) {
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
        left.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        left.setTextColor(mutedTextColor());
        line.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView right = new TextView(safeContext);
        right.setText(value);
        right.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        right.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        right.setTextColor(valueColor);
        line.addView(right);
        return line;
    }

    private TextView makeEmptyHint(String text) {
        TextView tv = new TextView(safeContext);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setTextColor(mutedTextColor());
        tv.setPadding(dp(4), dp(10), dp(4), dp(10));
        return tv;
    }

    private TextView makeFooterButton(String label, Runnable onClick) {
        TextView btn = new TextView(safeContext);
        btn.setText(label);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        btn.setTextColor(accentColor());
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(16), dp(13), dp(16), dp(13));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(tileBgColor());
        bg.setCornerRadius(dp(14));
        btn.setBackground(bg);
        btn.setOnClickListener(v -> onClick.run());
        return btn;
    }

    private ScrollView makeBoundedScrollView(int maxHeightPx) {
        return new ScrollView(safeContext) {
            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                int capped = MeasureSpec.makeMeasureSpec(maxHeightPx, MeasureSpec.AT_MOST);
                super.onMeasure(widthSpec, capped);
            }
        };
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

    private int primaryTextColor() {
        return lightStyle ? 0xFF1A1F28 : 0xFFF5F8FC;
    }

    private int mutedTextColor() {
        return lightStyle ? 0xFF566070 : 0xFF94A3B8;
    }

    private int tileBgColor() {
        return lightStyle ? 0x12000000 : 0x16FFFFFF;
    }

    private int selectedTileBgColor() {
        return lightStyle ? 0x180284C7 : 0x262563EB;
    }

    private int accentColor() {
        return lightStyle ? 0xFF0284C7 : 0xFF38BDF8;
    }

    private int okColor() {
        return lightStyle ? 0xFF15803D : 0xFF4ADE80;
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
