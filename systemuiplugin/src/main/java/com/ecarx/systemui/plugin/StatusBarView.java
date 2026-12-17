package com.ecarx.systemui.plugin;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Custom top status bar returned by {@link MainActivity#createSystemUIWidget(Context, android.os.Bundle)}.
 * Designed for the portrait 1440x1920 (160 dpi) OneOS head unit and adapts dynamically to
 * {@link WindowState} light/dark flags.
 */
final class StatusBarView extends LinearLayout {
    private static final String ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION";
    private static final String ACTION_STREAM_MUTE_CHANGED = "android.media.STREAM_MUTE_CHANGED_ACTION";
    private static final long TICK_INTERVAL_MS = 15_000L;

    private final Context safeContext;
    private final Runnable onDiagnosticsRequest;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final TextView clockView;
    private final TextView dateView;
    private final TextView appChipView;
    private final GradientDrawable appChipBg;

    private final LinearLayout volumePill;
    private final GradientDrawable volumePillBg;
    private final ImageView volumeIconView;
    private final BarIcons.IconDrawable volumeIcon;
    private final BarIcons.IconDrawable volumeMuteIcon;
    private final TextView volumeTextView;

    private final BarIcons.IconDrawable wifiIcon;
    private final ImageView wifiView;
    private final BarIcons.IconDrawable btIcon;
    private final ImageView btView;
    private final LinearLayout netGroup;
    private final ImageView netImgView;
    private final BarIcons.IconDrawable netIcon;
    private final TextView netLabelView;
    private final BarIcons.IconDrawable settingsIcon;
    private final ImageView settingsView;

    private BarConfig config = BarConfig.DEFAULT;
    private boolean lightStyle;
    private boolean receiverRegistered;
    private boolean volumeObserverRegistered;
    private WindowState lastWindowState = new WindowState(0, 0, "", "", 0);

    private final ContentObserver volumeObserver = new ContentObserver(handler) {
        @Override
        public void onChange(boolean selfChange) {
            refreshVolume();
        }
    };

    private final Runnable periodicRefresh = new Runnable() {
        @Override
        public void run() {
            try {
                refreshAll();
            } catch (Throwable t) {
                Log.w(SystemActions.TAG, "StatusBar periodic refresh failed", t);
            }
            handler.postDelayed(this, TICK_INTERVAL_MS);
        }
    };

    private final BroadcastReceiver statusReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            try {
                refreshAll();
            } catch (Throwable t) {
                Log.w(SystemActions.TAG, "StatusBar broadcast refresh failed", t);
            }
        }
    };

    StatusBarView(Context context, Runnable onDiagnosticsRequest) {
        super(context);
        Context app = context.getApplicationContext();
        this.safeContext = app != null ? app : context;
        this.onDiagnosticsRequest = onDiagnosticsRequest;

        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        setPadding(dp(28), dp(6), dp(24), dp(6));

        // Left: Clock + Date + Active App pill
        clockView = new TextView(context);
        clockView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        clockView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        clockView.setIncludeFontPadding(false);
        clockView.setSingleLine(true);
        clockView.setOnLongClickListener(v -> {
            requestDiagnostics();
            return true;
        });
        addView(clockView, wrapParams());

        dateView = new TextView(context);
        dateView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        dateView.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        dateView.setIncludeFontPadding(false);
        dateView.setSingleLine(true);
        LayoutParams dateLp = wrapParams();
        dateLp.leftMargin = dp(16);
        dateView.setOnLongClickListener(v -> {
            requestDiagnostics();
            return true;
        });
        addView(dateView, dateLp);

        appChipBg = new GradientDrawable();
        appChipBg.setCornerRadius(dp(16));
        appChipView = new TextView(context);
        appChipView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        appChipView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        appChipView.setIncludeFontPadding(false);
        appChipView.setSingleLine(true);
        appChipView.setEllipsize(TextUtils.TruncateAt.END);
        appChipView.setMaxWidth(dp(300));
        appChipView.setPadding(dp(14), dp(6), dp(14), dp(6));
        appChipView.setBackground(appChipBg);
        appChipView.setVisibility(View.GONE);
        appChipView.setOnLongClickListener(v -> {
            requestDiagnostics();
            return true;
        });
        LayoutParams chipLp = wrapParams();
        chipLp.leftMargin = dp(20);
        addView(appChipView, chipLp);

        // Flexible spacer
        View spacer = new View(context);
        addView(spacer, new LayoutParams(0, 1, 1f));

        // Right: Volume pill + Wi-Fi + Bluetooth + Network + Settings
        volumePillBg = new GradientDrawable();
        volumePillBg.setCornerRadius(dp(18));
        volumePill = new LinearLayout(context);
        volumePill.setOrientation(HORIZONTAL);
        volumePill.setGravity(Gravity.CENTER_VERTICAL);
        volumePill.setPadding(dp(12), dp(6), dp(14), dp(6));
        volumePill.setBackground(volumePillBg);
        volumePill.setOnClickListener(v -> {
            SystemActions.adjustVolume(safeContext, AudioManager.ADJUST_SAME);
            handler.postDelayed(this::refreshVolume, 150);
        });
        volumePill.setOnLongClickListener(v -> {
            SystemActions.adjustVolume(safeContext, AudioManager.ADJUST_TOGGLE_MUTE);
            handler.postDelayed(this::refreshVolume, 150);
            return true;
        });

        volumeIcon = BarIcons.of(BarIcons.Kind.VOLUME, Color.WHITE);
        volumeMuteIcon = BarIcons.of(BarIcons.Kind.VOLUME_MUTE, Color.WHITE);
        volumeIconView = new ImageView(context);
        volumeIconView.setImageDrawable(volumeIcon);
        volumePill.addView(volumeIconView, new LayoutParams(dp(24), dp(24)));

        volumeTextView = new TextView(context);
        volumeTextView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        volumeTextView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        volumeTextView.setIncludeFontPadding(false);
        volumeTextView.setSingleLine(true);
        LayoutParams volTxtLp = wrapParams();
        volTxtLp.leftMargin = dp(8);
        volumePill.addView(volumeTextView, volTxtLp);

        LayoutParams volPillLp = wrapParams();
        volPillLp.rightMargin = dp(18);
        addView(volumePill, volPillLp);

        wifiIcon = BarIcons.of(BarIcons.Kind.WIFI, Color.WHITE);
        wifiView = addStatusIcon(wifiIcon, dp(28), dp(16),
                v -> SystemActions.openSettings(safeContext, Settings.ACTION_WIFI_SETTINGS),
                null);

        btIcon = BarIcons.of(BarIcons.Kind.BLUETOOTH, Color.WHITE);
        btView = addStatusIcon(btIcon, dp(28), dp(16),
                v -> SystemActions.openSettings(safeContext, Settings.ACTION_BLUETOOTH_SETTINGS),
                null);

        // Network indicator + compact label (shown for cellular/LAN/offline/limited; hidden on normal Wi-Fi)
        netGroup = new LinearLayout(context);
        netGroup.setOrientation(HORIZONTAL);
        netGroup.setGravity(Gravity.CENTER_VERTICAL);
        netGroup.setOnClickListener(v -> SystemActions.openSettings(safeContext, Settings.ACTION_WIRELESS_SETTINGS));
        netIcon = BarIcons.of(BarIcons.Kind.NETWORK, Color.WHITE);
        netImgView = new ImageView(context);
        netImgView.setImageDrawable(netIcon);
        netGroup.addView(netImgView, new LayoutParams(dp(24), dp(24)));
        netLabelView = new TextView(context);
        netLabelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        netLabelView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        netLabelView.setIncludeFontPadding(false);
        netLabelView.setSingleLine(true);
        LayoutParams netTxtLp = wrapParams();
        netTxtLp.leftMargin = dp(6);
        netGroup.addView(netLabelView, netTxtLp);
        LayoutParams netLp = wrapParams();
        netLp.rightMargin = dp(16);
        addView(netGroup, netLp);

        settingsIcon = BarIcons.of(BarIcons.Kind.SETTINGS, Color.WHITE);
        settingsView = addStatusIcon(settingsIcon, dp(28), 0,
                v -> SystemActions.openSettings(safeContext, Settings.ACTION_SETTINGS),
                v -> {
                    requestDiagnostics();
                    return true;
                });

        applyElementVisibility();
        applyWindowState(lastWindowState);
        refreshAll();
    }

    private ImageView addStatusIcon(BarIcons.IconDrawable drawable, int iconDp, int rightMarginDp,
                                    OnClickListener onClick, OnLongClickListener onLongClick) {
        ImageView img = new ImageView(getContext());
        img.setImageDrawable(drawable);
        img.setPadding(dp(8), dp(8), dp(8), dp(8));
        img.setOnClickListener(onClick);
        if (onLongClick != null) img.setOnLongClickListener(onLongClick);
        LayoutParams lp = new LayoutParams(iconDp + dp(16), iconDp + dp(16));
        lp.rightMargin = rightMarginDp;
        addView(img, lp);
        return img;
    }

    void applyConfig(BarConfig newConfig) {
        this.config = newConfig != null ? newConfig : BarConfig.DEFAULT;
        applyHeightScale(this.config.topHeightDp);
        applyElementVisibility();
        applyWindowState(lastWindowState);
        refreshNetwork();
    }

    private void applyHeightScale(int heightDp) {
        float scale = Math.max(0.72f, Math.min(1.0f, heightDp / (float) BarConfig.DEFAULT_TOP_HEIGHT_DP));
        int padV = dp(Math.max(2, Math.round(6 * scale)));
        setPadding(dp(28), padV, dp(24), padV);

        clockView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f * scale);
        dateView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * scale);
        appChipView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * scale);
        int pillPadV = dp(Math.max(3, Math.round(6 * scale)));
        int chipPadH = dp(Math.max(10, Math.round(14 * scale)));
        appChipView.setPadding(chipPadH, pillPadV, chipPadH, pillPadV);
        appChipBg.setCornerRadius(dp(Math.max(11, Math.round(16 * scale))));

        volumePill.setPadding(dp(Math.max(8, Math.round(12 * scale))), pillPadV,
                dp(Math.max(10, Math.round(14 * scale))), pillPadV);
        volumePillBg.setCornerRadius(dp(Math.max(12, Math.round(18 * scale))));
        resizeSquare(volumeIconView, dp(Math.max(18, Math.round(24 * scale))));
        volumeTextView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * scale);

        int iconSize = dp(Math.max(20, Math.round(28 * scale)));
        int iconPad = dp(Math.max(4, Math.round(8 * scale)));
        resizeStatusIcon(wifiView, iconSize, iconPad);
        resizeStatusIcon(btView, iconSize, iconPad);
        resizeStatusIcon(settingsView, iconSize, iconPad);

        resizeSquare(netImgView, dp(Math.max(18, Math.round(24 * scale))));
        netLabelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * scale);
    }

    private static void resizeSquare(View view, int sizePx) {
        if (view == null) return;
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (lp != null && (lp.width != sizePx || lp.height != sizePx)) {
            lp.width = sizePx;
            lp.height = sizePx;
            view.setLayoutParams(lp);
        }
    }

    private static void resizeStatusIcon(ImageView view, int iconSizePx, int padPx) {
        if (view == null) return;
        view.setPadding(padPx, padPx, padPx, padPx);
        resizeSquare(view, iconSizePx + padPx * 2);
    }

    private void applyElementVisibility() {
        clockView.setVisibility(config.topClock ? View.VISIBLE : View.GONE);
        dateView.setVisibility(config.topDate ? View.VISIBLE : View.GONE);
        LayoutParams dateLp = (LayoutParams) dateView.getLayoutParams();
        if (dateLp != null) {
            dateLp.leftMargin = config.topClock ? dp(16) : 0;
            dateView.setLayoutParams(dateLp);
        }
        volumePill.setVisibility(config.topVolume ? View.VISIBLE : View.GONE);
        wifiView.setVisibility(config.topWifi ? View.VISIBLE : View.GONE);
        btView.setVisibility(config.topBluetooth ? View.VISIBLE : View.GONE);
        if (!config.topNetwork) {
            netGroup.setVisibility(View.GONE);
        }
        settingsView.setVisibility(config.topSettings ? View.VISIBLE : View.GONE);
    }

    private void requestDiagnostics() {
        if (onDiagnosticsRequest != null) {
            try {
                onDiagnosticsRequest.run();
            } catch (Throwable t) {
                Log.w(SystemActions.TAG, "Diagnostics callback failed", t);
            }
        }
    }

    void applyWindowState(WindowState state) {
        if (state == null) return;
        lastWindowState = state;
        boolean light = state.isLightStyle(safeContext);
        applyTheme(light);

        String appLabel = SystemActions.resolveAppLabel(safeContext, state.packageName);
        if (!config.topAppChip || appLabel.isEmpty()) {
            appChipView.setVisibility(View.GONE);
        } else {
            appChipView.setText(appLabel);
            appChipView.setVisibility(View.VISIBLE);
        }
    }

    private void applyTheme(boolean light) {
        this.lightStyle = light;
        int primary = light ? 0xFF1A1F28 : 0xFFF5F8FC;
        int muted = light ? 0xFF566070 : 0xFFB8C6D8;
        int pillFill = light ? 0x1A000000 : 0x24FFFFFF;
        // Solid light frosted fill in light mode overrides dark system statusBarColor behind the bar.
        int barScrim = light ? 0xE8EEF2F7 : 0x6E0B0F17;

        setBackgroundColor(barScrim);
        clockView.setTextColor(primary);
        dateView.setTextColor(muted);
        appChipView.setTextColor(primary);
        appChipBg.setColor(pillFill);

        volumePillBg.setColor(pillFill);
        volumeTextView.setTextColor(primary);
        volumeIcon.setIconColor(primary);
        volumeMuteIcon.setIconColor(primary);

        wifiIcon.setIconColor(primary);
        btIcon.setIconColor(primary);
        netIcon.setIconColor(primary);
        netLabelView.setTextColor(muted);
        settingsIcon.setIconColor(primary);
    }

    @Override
    protected void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        try {
            applyTheme(lastWindowState.isLightStyle(safeContext));
            refreshTime();
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "StatusBar onConfigurationChanged failed", t);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        registerReceivers();
        refreshAll();
        handler.removeCallbacks(periodicRefresh);
        handler.postDelayed(periodicRefresh, TICK_INTERVAL_MS);
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(periodicRefresh);
        unregisterReceivers();
        super.onDetachedFromWindow();
    }

    @SuppressWarnings("deprecation")
    private void registerReceivers() {
        if (!receiverRegistered) {
            try {
                IntentFilter filter = new IntentFilter();
                filter.addAction(Intent.ACTION_TIME_TICK);
                filter.addAction(Intent.ACTION_TIME_CHANGED);
                filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
                filter.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
                filter.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
                filter.addAction(WifiManager.RSSI_CHANGED_ACTION);
                filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
                filter.addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED);
                filter.addAction(ConnectivityManager.CONNECTIVITY_ACTION);
                filter.addAction(ACTION_VOLUME_CHANGED);
                filter.addAction(ACTION_STREAM_MUTE_CHANGED);
                safeContext.registerReceiver(statusReceiver, filter);
                receiverRegistered = true;
            } catch (Throwable t) {
                Log.w(SystemActions.TAG, "Failed to register StatusBar receiver", t);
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
                Log.w(SystemActions.TAG, "Failed to register StatusBar volume observer", t);
            }
        }
    }

    private void unregisterReceivers() {
        if (receiverRegistered) {
            try {
                safeContext.unregisterReceiver(statusReceiver);
            } catch (Throwable ignored) {
            }
            receiverRegistered = false;
        }
        if (volumeObserverRegistered) {
            try {
                safeContext.getContentResolver().unregisterContentObserver(volumeObserver);
            } catch (Throwable ignored) {
            }
            volumeObserverRegistered = false;
        }
    }

    void refreshAll() {
        refreshTime();
        refreshVolume();
        refreshWifi();
        refreshBluetooth();
        refreshNetwork();
    }

    private void refreshTime() {
        Date now = new Date();
        boolean is24h = true;
        try {
            is24h = DateFormat.is24HourFormat(safeContext);
        } catch (Throwable ignored) {
        }
        SimpleDateFormat timeFmt = new SimpleDateFormat(is24h ? "HH:mm" : "h:mm", Locale.getDefault());
        clockView.setText(timeFmt.format(now));

        SimpleDateFormat dateFmt = new SimpleDateFormat("EEE, d MMM", Locale.getDefault());
        String formattedDate = dateFmt.format(now);
        if (!formattedDate.isEmpty()) {
            formattedDate = Character.toUpperCase(formattedDate.charAt(0)) + formattedDate.substring(1);
        }
        dateView.setText(formattedDate);
    }

    void refreshVolume() {
        try {
            SystemActions.VolumeState vol = SystemActions.readVolume(safeContext);
            if (vol.muted) {
                volumeIconView.setImageDrawable(volumeMuteIcon);
            } else {
                volumeIcon.setSignalState(true, vol.isLoud() ? 2 : 1, false, 0);
                volumeIconView.setImageDrawable(volumeIcon);
            }
            volumeTextView.setText(vol.label());
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "refreshVolume failed", t);
        }
    }

    @SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    private void refreshWifi() {
        try {
            WifiManager wifi = (WifiManager) safeContext.getSystemService(Context.WIFI_SERVICE);
            if (wifi == null || !wifi.isWifiEnabled()) {
                wifiIcon.setSignalState(false, 0, false, 0);
                return;
            }
            WifiInfo info = wifi.getConnectionInfo();
            if (info != null && info.getNetworkId() != -1) {
                int level = WifiManager.calculateSignalLevel(info.getRssi(), 4); // 0..3
                wifiIcon.setSignalState(true, Math.max(1, level), false, 0);
            } else {
                wifiIcon.setSignalState(true, 0, false, 0);
            }
        } catch (Throwable t) {
            wifiIcon.setSignalState(false, 0, false, 0);
        }
    }

    @SuppressLint("MissingPermission")
    private void refreshBluetooth() {
        try {
            BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
            if (bt == null || !bt.isEnabled()) {
                btIcon.setSignalState(false, 0, false, 0);
                return;
            }
            boolean connected = false;
            try {
                connected = bt.getProfileConnectionState(BluetoothProfile.A2DP) == BluetoothAdapter.STATE_CONNECTED
                        || bt.getProfileConnectionState(BluetoothProfile.HEADSET) == BluetoothAdapter.STATE_CONNECTED;
            } catch (Throwable ignored) {
            }
            int badge = lightStyle ? 0xFF0284C7 : 0xFF38BDF8;
            btIcon.setSignalState(true, connected ? 1 : 0, connected, badge);
        } catch (Throwable t) {
            btIcon.setSignalState(false, 0, false, 0);
        }
    }

    @SuppressLint("MissingPermission")
    private void refreshNetwork() {
        if (!config.topNetwork) {
            netGroup.setVisibility(View.GONE);
            return;
        }
        try {
            ConnectivityManager cm = (ConnectivityManager) safeContext.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) {
                netIcon.setSignalState(false, 0, false, 0);
                netLabelView.setText("");
                return;
            }
            Network active = cm.getActiveNetwork();
            NetworkCapabilities caps = active == null ? null : cm.getNetworkCapabilities(active);
            if (caps == null) {
                netGroup.setVisibility(View.VISIBLE);
                netIcon.setSignalState(false, 0, false, 0);
                netLabelView.setText("Офлайн");
                return;
            }
            boolean hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                netGroup.setVisibility(View.VISIBLE);
                netIcon.setSignalState(true, hasInternet ? 4 : 2, false, 0);
                netLabelView.setText("4G");
            } else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                // Wi-Fi icon already shows signal strength; only show extra badge when Wi-Fi has no internet.
                if (hasInternet) {
                    netGroup.setVisibility(View.GONE);
                } else {
                    netGroup.setVisibility(View.VISIBLE);
                    netIcon.setSignalState(true, 2, false, 0);
                    netLabelView.setText("Лок.");
                }
            } else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
                netGroup.setVisibility(View.VISIBLE);
                netIcon.setSignalState(true, 4, false, 0);
                netLabelView.setText("LAN");
            } else {
                netGroup.setVisibility(View.VISIBLE);
                netIcon.setSignalState(true, 3, false, 0);
                netLabelView.setText("Сеть");
            }
        } catch (Throwable t) {
            netIcon.setSignalState(false, 0, false, 0);
            netLabelView.setText("");
        }
    }

    private LayoutParams wrapParams() {
        return new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
