package com.ecarx.systemui.plugin;

import com.mmwtl.bars.LauncherTrace;
import com.mmwtl.bars.BarOptions;
import com.mmwtl.bars.BarOptions.Backdrop;

import android.Manifest;
import android.accessibilityservice.AccessibilityService;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.location.GnssStatus;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.util.Log;
import android.util.SparseBooleanArray;
import android.util.SparseIntArray;
import android.util.TypedValue;
import android.view.Display;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.Chronometer;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import com.mmwtl.bars.BarAppearance;
import com.mmwtl.bars.BarOrder;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Custom top status bar returned by {@link MainActivity#createSystemUIWidget(Context, android.os.Bundle)}.
 * Designed for the portrait 1440x1920 (160 dpi) OneOS head unit and adapts dynamically to
 * {@link WindowState} light/dark flags.
 */
final class StatusBarView extends FrameLayout {
    private static final String ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION";
    private static final String ACTION_STREAM_MUTE_CHANGED = "android.media.STREAM_MUTE_CHANGED_ACTION";
    private static final String EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE";
    private static final int[] OBSERVED_ANDROID_STREAMS = {
            AudioManager.STREAM_MUSIC,
            AudioManager.STREAM_VOICE_CALL,
            AudioManager.STREAM_RING,
            AudioManager.STREAM_ALARM,
            AudioManager.STREAM_NOTIFICATION,
            AudioManager.STREAM_ACCESSIBILITY
    };
    private static final long TICK_INTERVAL_MS = 15_000L;
    private static final long VOLUME_BAR_HOLD_MS = 2_600L;
    private static final long CAR_VOLUME_SETTLE_MS = 1_500L;
    /** Hidden platform constant {@code WindowManager.LayoutParams.TYPE_VOLUME_OVERLAY}. */
    private static final int TYPE_VOLUME_OVERLAY = 2020;

    private final Context safeContext;
    private final Context floatingHostContext;
    private final WindowManager floatingWindowManager;
    private final Runnable onDiagnosticsRequest;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final StatusPopupController popupController;
    private final MediaSessionTracker mediaTracker;
    private final ProjectionController projectionController;

    private final BarRow barRow;
    private final LinearLayout timeGroup;
    private final TextView clockView;
    private final TextView dateView;
    private final TextView appChipView;
    private final GradientDrawable appChipBg;

    private OneOsCalls calls;
    private final LinearLayout callPill;
    private final GradientDrawable callBackground = new GradientDrawable();
    private final BarIcons.IconDrawable handset = BarIcons.of(BarIcons.Kind.PHONE, Color.WHITE);
    private final ImageView callIcon;
    private final TextView caller;
    private final Chronometer callTimer;
    private final LinearLayout mediaPill;
    private final GradientDrawable mediaPillBg;
    private final ImageView mediaNoteView;
    private final BarIcons.IconDrawable mediaNoteIcon;
    private BarIcons.Kind mediaKind = BarIcons.Kind.MUSIC;
    private BarAppearance.Resolved mediaTheme;
    private final LinearLayout mediaCaptions;
    private final TextView mediaTitleView;
    private final TextView mediaArtistView;
    private final MediaCover mediaCover;
    private final BarIcons.IconDrawable carPlayIcon;
    private final ImageView carPlayView;
    private final BarIcons.IconDrawable androidAutoIcon;
    private final ImageView androidAutoView;
    private final LinearLayout volumePill;
    private final GradientDrawable volumePillBg;
    private final ImageView volumeIconView;
    private final BarIcons.IconDrawable volumeIcon;
    private final BarIcons.IconDrawable volumeMuteIcon;
    private final TextView volumeTextView;

    private final VolumePillLayout volumeOverlay;
    private final VolumePillLayout floatingVolumeOverlay;
    private final CarVolumeBridge carVolume;

    private final BarIcons.IconDrawable usbIcon;
    private final BarIcons.IconDrawable gpsIcon;
    private final ImageView wpcView;
    private final ImageView usbView;
    private final TextView satelliteCount;
    private final LinearLayout gpsGroup;
    private final ImageView gpsView;
    private final BarIcons.IconDrawable hotspotIcon;
    private final ImageView hotspotView;
    private HotspotClients hotspotClients;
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
    private boolean mediaAvailable;
    private final AccessoryStatus accessories;
    private final Map<String, View> topElements = new LinkedHashMap<>();

    private static final BarAppearance.Palette NEUTRAL_LIGHT =
            new BarAppearance.Palette(0xFFEEF2F7, 0xFF1A1F28, 0xFF566070);
    private static final BarAppearance.Palette NEUTRAL_DARK =
            new BarAppearance.Palette(0xFF0B0F17, 0xFFF5F8FC, 0xFFB8C6D8);

    private BarConfig config = BarConfig.DEFAULT;
    private final BarSampling sampling = new BarSampling(this::applyCurrentTheme);
    private boolean attachedToWindow;
    private boolean receiverRegistered;
    private boolean volumeObserverRegistered;
    private boolean wifiCallbackRegistered;
    private boolean locationTracking;
    private boolean gpsProviderTracking;
    private boolean gnssCallbackRegistered;
    private Network activeWifiNetwork;
    private long nextInternetProbeAt;
    private boolean internetProbeInFlight;
    private boolean launcherHomeVisible;
    private WindowState lastWindowState = new WindowState(0, 0, "", "", 0);
    private final SparseIntArray lastCarLevels = new SparseIntArray();
    private final SparseBooleanArray lastCarMutes = new SparseBooleanArray();
    private final SparseIntArray lastStreamLevels = new SparseIntArray();
    private final SparseBooleanArray lastStreamMutes = new SparseBooleanArray();
    private boolean overlayCarSource;
    private int overlaySourceId = AudioManager.STREAM_MUSIC;
    private boolean volumeBarExpanded;
    private boolean touchingVolume;
    private int volumeTarget;
    private int sentCarLevel;
    private long lastCarStep;
    private final Runnable carVolumeStep = this::stepCarVolume;
    private float currentBarScale = 1.0f;
    private ValueAnimator volumeBarAnimator;
    private ValueAnimator floatingVolumeAnimator;
    private boolean floatingVolumeAttached;
    private WindowManager.LayoutParams floatingVolumeLp;
    private Object hostStatusBar;
    private Field hostStatusBarWindowStateField;
    private boolean hostStatusBarLookupDone;

    private final Runnable collapseVolumeBarTask = this::hideVolumeOverlay;
    private final Runnable reconcileFloatingVolume = this::reconcileFloatingVolumeOverlay;

    private final Runnable gpsFixTimeout = this::refreshGps;

    private final ConnectivityManager.NetworkCallback wifiNetworkCallback = new ConnectivityManager.NetworkCallback() {
        @Override
        public void onAvailable(Network network) {
            handler.post(() -> {
                activeWifiNetwork = network;
                nextInternetProbeAt = 0L;
                ConnectivityHelper.setLastInternetState(ConnectivityHelper.InternetState.UNKNOWN);
                triggerInternetProbe(true);
                refreshWifi();
                refreshNetwork();
            });
        }

        @Override
        public void onLost(Network network) {
            handler.post(() -> {
                if (network != null && network.equals(activeWifiNetwork)) {
                    activeWifiNetwork = null;
                    nextInternetProbeAt = 0L;
                    ConnectivityHelper.setLastInternetState(ConnectivityHelper.InternetState.UNKNOWN);
                    refreshWifi();
                    refreshNetwork();
                }
            });
        }
    };

    private final LocationListener gpsLocationListener = new LocationListener() {
        @Override
        public void onLocationChanged(Location location) {
            boolean changed = ConnectivityHelper.recordLocation(location);
            scheduleGpsFixTimeout();
            if (changed) refreshGps();
        }

        @Override
        public void onStatusChanged(String provider, int status, Bundle extras) {
        }

        @Override
        public void onProviderEnabled(String provider) {
            refreshGps();
        }

        @Override
        public void onProviderDisabled(String provider) {
            if (LocationManager.GPS_PROVIDER.equals(provider)) {
                ConnectivityHelper.clearGpsFix();
                refreshGps();
            }
        }
    };

    private final GnssStatus.Callback gnssStatusCallback = new GnssStatus.Callback() {
        @Override
        public void onSatelliteStatusChanged(GnssStatus status) {
            ConnectivityHelper.recordGnssStatus(status);
            if (config.options.getBoolean(BarOptions.GPS_COUNT)) refreshGps();
        }
    };

    private final ContentObserver volumeObserver = new ContentObserver(handler) {
        @Override
        public void onChange(boolean selfChange) {
            onChange(selfChange, null);
        }

        @Override
        public void onChange(boolean selfChange, Uri uri) {
            int groupId = SystemActions.parseCarVolumeGroup(uri);
            onCarSettingChanged(groupId >= 0 ? groupId : SystemActions.CAR_GROUP_MEDIA);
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
                String action = intent != null ? intent.getAction() : null;
                if (Intent.ACTION_SCREEN_ON.equals(action)) {
                    if (calls != null) calls.onWake();
                    return;
                }
                if (BluetoothDevice.ACTION_PAIRING_REQUEST.equals(action)) {
                    if (isOrderedBroadcast() && popupController.showPairingRequest(intent)) abortBroadcast();
                    return;
                }
                if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(action)) {
                    popupController.onBondStateChanged(intent);
                }
                if (BarConfig.ACTION_HOME_VISIBILITY_CHANGED.equals(action)) {
                    launcherHomeVisible = intent.getBooleanExtra(BarConfig.EXTRA_ON_HOME, false);
                    applyHomeVisibility();
                    applyCurrentTheme();
                    return;
                }
                if (ACTION_VOLUME_CHANGED.equals(action) || ACTION_STREAM_MUTE_CHANGED.equals(action)) {
                    if (carVolume.isConnected() || SystemActions.hasCarVolumeSettings(safeContext)) {
                        refreshVolume();
                    } else {
                        int stream = intent != null
                                ? intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, AudioManager.STREAM_MUSIC)
                                : AudioManager.STREAM_MUSIC;
                        onAndroidStreamChanged(stream, ACTION_STREAM_MUTE_CHANGED.equals(action));
                    }
                    return;
                }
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
        if (context instanceof AccessibilityService) {
            this.floatingHostContext = context;
        } else {
            Context host = SystemActions.getHostContext(context);
            Context displayCtx = createDefaultDisplayContext(host);
            this.floatingHostContext = displayCtx != null ? displayCtx : host;
        }
        this.floatingWindowManager = this.floatingHostContext != null
                ? (WindowManager) this.floatingHostContext.getSystemService(Context.WINDOW_SERVICE)
                : null;
        this.onDiagnosticsRequest = onDiagnosticsRequest;
        this.projectionController = new ProjectionController(this.safeContext, this::onProjectionStateChanged);
        this.mediaTracker = new MediaSessionTracker(this.safeContext, this::applyMediaSnapshot);
        this.carVolume = new CarVolumeBridge(this.safeContext, handler, this::onCarVolumeEvent);
        this.popupController = new StatusPopupController(
                this.safeContext,
                this.projectionController, mediaTracker,
                () -> triggerInternetProbe(true),
                this::refreshAll);
        projectionController.setCarPlayConfirmation(popupController::showCarPlayConfirmation);

        setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        barRow = new BarRow(context);
        barRow.setOrientation(LinearLayout.HORIZONTAL);
        barRow.setGravity(Gravity.CENTER_VERTICAL);
        barRow.setPadding(dp(28), dp(6), dp(24), dp(6));
        addView(barRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Left: Clock + Date + Active App pill
        timeGroup = new LinearLayout(context);
        timeGroup.setOrientation(LinearLayout.VERTICAL);
        timeGroup.setGravity(Gravity.CENTER);
        timeGroup.setLayoutParams(wrapParams());
        clockView = new TextView(context);
        clockView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 32);
        clockView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        clockView.setIncludeFontPadding(false);
        clockView.setSingleLine(true);
        clockView.setOnLongClickListener(v -> {
            requestDiagnostics();
            return true;
        });
        barRow.addView(clockView, wrapParams());

        dateView = new TextView(context);
        dateView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        dateView.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        dateView.setIncludeFontPadding(false);
        dateView.setSingleLine(true);
        LinearLayout.LayoutParams dateLp = wrapParams();
        dateLp.leftMargin = dp(16);
        dateView.setOnLongClickListener(v -> {
            requestDiagnostics();
            return true;
        });
        barRow.addView(dateView, dateLp);

        appChipBg = new GradientDrawable();
        appChipBg.setCornerRadius(dp(18));
        appChipView = new TextView(context);
        appChipView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        appChipView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        appChipView.setIncludeFontPadding(false);
        appChipView.setSingleLine(true);
        appChipView.setEllipsize(TextUtils.TruncateAt.END);
        appChipView.setPadding(dp(14), dp(6), dp(14), dp(6));
        appChipView.setBackground(appChipBg);
        appChipView.setVisibility(View.GONE);
        appChipView.setOnLongClickListener(v -> {
            requestDiagnostics();
            return true;
        });
        LinearLayout.LayoutParams chipLp = wrapParams();
        chipLp.leftMargin = dp(20);
        barRow.addView(appChipView, chipLp);

        callPill = new LinearLayout(context);
        callPill.setGravity(Gravity.CENTER_VERTICAL);
        callPill.setBackground(callBackground);
        callPill.setOnClickListener(v -> {
            Intent intent = new Intent()
                    .setClassName("com.geely.oneosphone", "com.geely.oneosphone.activity.GlyCallIngActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                safeContext.startActivity(intent, SystemActions.defaultDisplayOptions());
            } catch (RuntimeException e) {
                Log.w(SystemActions.TAG, "Cannot open OneOS call screen", e);
            }
        });
        callPill.setVisibility(GONE);
        callPill.setLayoutParams(wrapParams());
        callIcon = new ImageView(context);
        callIcon.setImageDrawable(handset);
        callPill.addView(callIcon, new LinearLayout.LayoutParams(dp(36), dp(36)));
        caller = new TextView(context);
        caller.setSingleLine();
        caller.setIncludeFontPadding(false);
        caller.setEllipsize(TextUtils.TruncateAt.END);
        caller.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        callPill.addView(caller, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        callTimer = new Chronometer(context);
        callTimer.setIncludeFontPadding(false);
        callTimer.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        callTimer.setFontFeatureSettings("tnum");
        callPill.addView(callTimer, wrapParams());

        mediaPillBg = new GradientDrawable();
        mediaPillBg.setCornerRadius(dp(22));
        mediaPill = new LinearLayout(context);
        mediaPill.setOrientation(LinearLayout.HORIZONTAL);
        mediaPill.setGravity(Gravity.CENTER_VERTICAL);
        mediaPill.setPadding(dp(18), dp(6), dp(12), dp(6));
        mediaPill.setBackground(mediaPillBg);
        mediaPill.setVisibility(View.GONE);

        mediaNoteIcon = BarIcons.of(BarIcons.Kind.MUSIC, Color.WHITE);
        mediaNoteView = new ImageView(context);
        mediaCover = new MediaCover(mediaNoteView, mediaNoteIcon, 0);
        GradientDrawable coverShape = new GradientDrawable();
        coverShape.setCornerRadius(dp(9));
        mediaNoteView.setBackground(coverShape);
        mediaNoteView.setClipToOutline(true);
        mediaNoteView.setContentDescription("Открыть плеер");
        mediaNoteView.setOnClickListener(v -> mediaTracker.openPlayer());
        mediaPill.addView(mediaNoteView, new LinearLayout.LayoutParams(dp(40), dp(40)));

        mediaTitleView = new TextView(context);
        mediaTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 25);
        mediaTitleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        mediaTitleView.setIncludeFontPadding(false);
        mediaTitleView.setSingleLine(true);
        mediaTitleView.setEllipsize(TextUtils.TruncateAt.END);
        mediaPill.setOnClickListener(v -> popupController.toggle(StatusPopupController.Tab.MEDIA));
        LinearLayout.LayoutParams mediaTxtLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mediaTxtLp.leftMargin = dp(10);
        mediaTxtLp.rightMargin = dp(12);
        mediaCaptions = new LinearLayout(context);
        mediaCaptions.setOrientation(LinearLayout.VERTICAL);
        mediaCaptions.addView(mediaTitleView, wrapParams());
        mediaArtistView = new TextView(context);
        mediaArtistView.setIncludeFontPadding(false);
        mediaArtistView.setSingleLine(true);
        mediaArtistView.setEllipsize(TextUtils.TruncateAt.END);
        mediaCaptions.addView(mediaArtistView, wrapParams());
        mediaPill.addView(mediaCaptions, mediaTxtLp);

        barRow.addView(mediaPill, wrapParams());

        // Right: Volume pill + GPS + Hotspot + Wi-Fi + Bluetooth + Network + Settings
        volumePillBg = new GradientDrawable();
        volumePillBg.setCornerRadius(dp(20));
        volumePill = new LinearLayout(context);
        volumePill.setOrientation(LinearLayout.HORIZONTAL);
        volumePill.setGravity(Gravity.CENTER_VERTICAL);
        volumePill.setPadding(dp(16), dp(7), dp(18), dp(7));
        volumePill.setBackground(volumePillBg);
        volumePill.setOnClickListener(v -> openMediaVolumeOverlay());
        volumePill.setOnLongClickListener(v -> toggleMediaVolumeMute());

        volumeIcon = BarIcons.of(BarIcons.Kind.VOLUME, Color.WHITE);
        volumeMuteIcon = BarIcons.of(BarIcons.Kind.VOLUME_MUTE, Color.WHITE);
        volumeIconView = new ImageView(context);
        volumeIconView.setImageDrawable(volumeIcon);
        volumePill.addView(volumeIconView, new LinearLayout.LayoutParams(dp(38), dp(38)));

        volumeTextView = new TextView(context);
        volumeTextView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        volumeTextView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        volumeTextView.setIncludeFontPadding(false);
        volumeTextView.setSingleLine(true);
        LinearLayout.LayoutParams volTxtLp = wrapParams();
        volTxtLp.leftMargin = dp(8);
        volumePill.addView(volumeTextView, volTxtLp);

        LinearLayout.LayoutParams volPillLp = wrapParams();
        volPillLp.rightMargin = dp(16);
        barRow.addView(volumePill, volPillLp);

        wpcView = addStatusIcon(BarIcons.of(BarIcons.Kind.WPC, Color.WHITE), dp(48), dp(8), null, null);
        wpcView.setContentDescription("Беспроводная зарядка");
        wpcView.setVisibility(GONE);
        usbIcon = BarIcons.of(BarIcons.Kind.USB, Color.WHITE);
        usbView = addStatusIcon(usbIcon, dp(48), dp(8), null, null);
        usbView.setContentDescription("USB-флешка");
        usbView.setVisibility(GONE);
        accessories = new AccessoryStatus(safeContext, wpcView, usbView, topElements);
        gpsIcon = BarIcons.of(BarIcons.Kind.GPS, Color.WHITE);
        gpsView = addStatusIcon(gpsIcon, dp(48), dp(8),
                v -> popupController.toggle(StatusPopupController.Tab.GPS),
                null);

        gpsGroup = new LinearLayout(context);
        gpsGroup.setGravity(Gravity.CENTER_VERTICAL);
        gpsGroup.setLayoutParams(wrapParams());
        barRow.removeView(gpsView);
        gpsGroup.addView(gpsView);
        satelliteCount = new TextView(context);
        satelliteCount.setSingleLine();
        satelliteCount.setOnClickListener(v -> gpsView.performClick());
        gpsGroup.addView(satelliteCount, wrapParams());

        hotspotIcon = BarIcons.of(BarIcons.Kind.HOTSPOT, Color.WHITE);
        hotspotView = addStatusIcon(hotspotIcon, dp(48), dp(8),
                v -> popupController.toggle(StatusPopupController.Tab.WIFI),
                null);

        wifiIcon = BarIcons.of(BarIcons.Kind.WIFI, Color.WHITE);
        wifiView = addStatusIcon(wifiIcon, dp(48), dp(8),
                v -> popupController.toggle(StatusPopupController.Tab.WIFI),
                null);

        btIcon = BarIcons.of(BarIcons.Kind.BLUETOOTH, Color.WHITE);
        btView = addStatusIcon(btIcon, dp(48), dp(8),
                v -> popupController.toggle(StatusPopupController.Tab.BLUETOOTH),
                null);

        // Network indicator + compact label (shown for cellular/LAN/offline/whitelist/no-internet)
        netGroup = new LinearLayout(context);
        netGroup.setOrientation(LinearLayout.HORIZONTAL);
        netGroup.setGravity(Gravity.CENTER_VERTICAL);
        netGroup.setOnClickListener(v -> popupController.toggle(StatusPopupController.Tab.WIFI));
        netIcon = BarIcons.of(BarIcons.Kind.NETWORK, Color.WHITE);
        netImgView = new ImageView(context);
        netImgView.setImageDrawable(netIcon);
        netGroup.addView(netImgView, new LinearLayout.LayoutParams(dp(38), dp(38)));
        netLabelView = new TextView(context);
        netLabelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        netLabelView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        netLabelView.setIncludeFontPadding(false);
        netLabelView.setSingleLine(true);
        LinearLayout.LayoutParams netTxtLp = wrapParams();
        netTxtLp.leftMargin = dp(6);
        netGroup.addView(netLabelView, netTxtLp);
        LinearLayout.LayoutParams netLp = wrapParams();
        netLp.rightMargin = dp(12);
        barRow.addView(netGroup, netLp);

        carPlayIcon = BarIcons.of(BarIcons.Kind.CARPLAY, Color.WHITE);
        carPlayIcon.setSignalState(true, 1, false, 0);
        carPlayView = addStatusIcon(carPlayIcon, dp(48), dp(8),
                v -> {
                    if (projectionController.isCarPlayActive()) projectionController.openCarPlayUi();
                    else popupController.toggle(StatusPopupController.Tab.BLUETOOTH);
                },
                v -> {
                    popupController.toggle(StatusPopupController.Tab.BLUETOOTH);
                    return true;
                });
        carPlayView.setVisibility(View.GONE);

        androidAutoIcon = BarIcons.of(BarIcons.Kind.ANDROID_AUTO, Color.WHITE);
        androidAutoIcon.setSignalState(true, 1, false, 0);
        androidAutoView = addStatusIcon(androidAutoIcon, dp(48), dp(8),
                v -> projectionController.openAndroidAutoUi(),
                v -> {
                    projectionController.disconnectAndroidAuto();
                    return true;
                });
        androidAutoView.setVisibility(View.GONE);

        settingsIcon = BarIcons.of(BarIcons.Kind.SETTINGS, Color.WHITE);
        settingsView = addStatusIcon(settingsIcon, dp(48), 0,
                v -> SystemActions.openSettings(safeContext, Settings.ACTION_SETTINGS),
                v -> {
                    requestDiagnostics();
                    return true;
                });

        // Keep the player in the row so the controls do not move during the transition.
        volumeOverlay = new VolumePillLayout(context, false);
        volumeOverlay.setVisibility(View.GONE);
        volumeOverlay.setAlpha(0f);
        addView(volumeOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        Context floatCtx = this.floatingHostContext != null ? this.floatingHostContext : context;
        floatingVolumeOverlay = new VolumePillLayout(floatCtx, true);
        floatingVolumeOverlay.setAlpha(0f);

        barRow.call = callPill;
        barRow.app = appChipView;
        barRow.media = mediaPill;
        topElements.put("clock", clockView);
        topElements.put("date", dateView);
        topElements.put("app_chip", appChipView);
        topElements.put("media", mediaPill);
        topElements.put("carplay", carPlayView);
        topElements.put("android_auto", androidAutoView);
        topElements.put("volume", volumePill);
        topElements.put("wpc", wpcView);
        topElements.put("usb", usbView);
        topElements.put("gps", gpsGroup);
        topElements.put("hotspot", hotspotView);
        topElements.put("wifi", wifiView);
        topElements.put("bluetooth", btView);
        topElements.put("network", netGroup);
        topElements.put("settings", settingsView);

        applyElementVisibility();
        applyWindowState(lastWindowState);
        refreshAll();
    }

    private ImageView addStatusIcon(BarIcons.IconDrawable drawable, int iconDp, int rightMarginDp,
                                    OnClickListener onClick, OnLongClickListener onLongClick) {
        ImageView img = new ImageView(getContext());
        img.setImageDrawable(drawable);
        img.setPadding(dp(8), dp(8), dp(8), dp(8));
        if (onClick != null) img.setOnClickListener(onClick);
        if (onLongClick != null) img.setOnLongClickListener(onLongClick);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(iconDp + dp(16), iconDp + dp(16));
        lp.rightMargin = rightMarginDp;
        barRow.addView(img, lp);
        return img;
    }

    void dismissPopup() {
        popupController.dismiss();
        if (floatingVolumeAttached) {
            dismissFloatingVolumeOverlayImmediate();
            if (volumeOverlay.getVisibility() != View.VISIBLE) {
                volumeBarExpanded = false;
            }
        }
    }

    void applyConfig(BarConfig newConfig) {
        this.config = newConfig != null ? newConfig : BarConfig.DEFAULT;
        LauncherTrace.enabled = config.options.getBoolean(LauncherTrace.LOG);
        if (attachedToWindow && calls != null) calls.setDockEmulation(config.options.getBoolean(LauncherTrace.EMULATE));
        projectionController.setCarPlayUsbAuto(config.carPlayUsbAuto);
        projectionController.setAndroidAutoNoUi(config.options.getBoolean(BarOptions.AA_NO_UI));
        if (this.config.onHomeHint) {
            launcherHomeVisible = true;
        }
        applyHeightScale(this.config.topHeightDp, this.config.topScalePct);
        applyElementVisibility();
        applyWindowState(lastWindowState);
        syncLocationTracking();
        if (attachedToWindow) accessories.update(config);
        refreshAll();
    }

    private void applyHeightScale(int heightDp, int scalePct) {
        float heightScale = heightDp / (float) BarConfig.DEFAULT_TOP_HEIGHT_DP;
        float contentScale = Math.max(0.75f, Math.min(1.50f, scalePct / 100f));
        float scale = Math.max(0.78f, Math.min(1.25f, heightScale)) * contentScale;
        currentBarScale = scale;
        float textScale = scale * Math.max(75, Math.min(150, config.options.getInt(BarOptions.TEXT, 100))) / 100f;
        satelliteCount.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f * textScale);

        int padV = dp(Math.max(1, Math.round(4 * heightScale)));
        barRow.setPadding(dp(28), padV, dp(24), padV);
        int maxInnerPx = dp(Math.max(40, heightDp - 4));

        int barContentHeight = dp(heightDp) - 2 * padV;
        int pillPadV = dp(Math.max(2, Math.round(5 * heightScale)));
        // Preserve the 56/84 dp backgrounds of the 96 dp bar at every content scale.
        int single = Math.min(barContentHeight, dp(Math.round(56 * heightScale)));
        int doubled = Math.min(barContentHeight, dp(Math.round(84 * heightScale)));
        barRow.singleHeight = single;
        barRow.doubleHeight = doubled;
        barRow.rounding = config.options.getInt(BarOptions.ROUNDING, BarOptions.DEFAULT_ROUNDING);
        float radius = BarOptions.backdropRadius(single, barRow.rounding);
        accessories.resize(dp(Math.round(38 * scale)), 21f * textScale, barContentHeight,
                single, doubled, pillPadV, barRow.rounding, config.options);
        clockView.setTextSize(32f * textScale * config.options.getInt(BarOptions.CLOCK_TEXT, 100) / 100f);
        dateView.setTextSize(21f * textScale * config.options.getInt(BarOptions.DATE_TEXT, 100) / 100f);
        if (stackTime()) {
            int limit = hasBackdrop(Backdrop.TIME) ? doubled : barContentHeight;
            float fit = (limit - 2f) / (clockView.getLineHeight() + dateView.getLineHeight());
            if (fit < 1f) {
                clockView.setTextSize(TypedValue.COMPLEX_UNIT_PX, clockView.getTextSize() * fit);
                dateView.setTextSize(TypedValue.COMPLEX_UNIT_PX, dateView.getTextSize() * fit);
            }
        } else {
            if (hasBackdrop(Backdrop.TIME)) AccessoryStatus.fitRow(clockView, single - 2);
            if (hasBackdrop(Backdrop.DATE)) AccessoryStatus.fitRow(dateView, single - 2);
        }
        appChipView.getLayoutParams().height = single;
        appChipView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f * textScale);
        AccessoryStatus.fitRow(appChipView, single - 2 * pillPadV);
        appChipView.setWidth(dp(Math.round(180 * scale)));
        appChipView.setGravity(Gravity.CENTER);
        int chipPadH = dp(Math.max(10, Math.round(14 * scale)));
        appChipView.setPadding(chipPadH, pillPadV, chipPadH, pillPadV);
        appChipBg.setCornerRadius(radius);

        volumePill.getLayoutParams().height = single;
        volumePill.setPadding(dp(Math.max(12, Math.round(16 * scale))), pillPadV,
                dp(Math.max(14, Math.round(18 * scale))), pillPadV);
        volumePillBg.setCornerRadius(radius);
        int available = single - 2 * pillPadV;
        resizeSquare(volumeIconView, Math.min(available, dp(Math.round(38 * scale))));
        volumeTextView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f * textScale);

        AccessoryStatus.fitRow(volumeTextView, available);
        volumeTextView.setMinWidth((int) Math.ceil(volumeTextView.getPaint().measureText("100%")));

        int overlayIconPx = Math.min(dp(heightDp) - 2 * (padV + pillPadV),
                dp(Math.max(30, Math.round(40 * scale))));

        mediaPill.setPadding(dp(Math.max(14, Math.round(18 * scale))), pillPadV,
                dp(Math.max(10, Math.round(12 * scale))), pillPadV);
        volumeOverlay.applyMetrics(scale, overlayIconPx,
                mediaPill.getPaddingLeft(), pillPadV, mediaPill.getPaddingRight(), pillPadV);
        int floatPadH = dp(Math.max(18, Math.round(22 * scale)));
        int floatPadV = dp(Math.max(6, Math.round(8 * heightScale)));
        floatingVolumeOverlay.applyMetrics(scale, overlayIconPx, floatPadH, floatPadV, floatPadH, floatPadV);
        updateFloatingVolumeWindowLayout();
        callPill.getLayoutParams().height = single;
        callPill.setPadding(dp(12), pillPadV, dp(18), pillPadV);
        callBackground.setCornerRadius(radius);
        resizeSquare(callIcon, Math.min(available, dp(Math.round(38 * scale))));
        caller.setPadding(dp(8), 0, dp(18), 0);
        caller.setMaxWidth(dp(Math.round(320 * scale)));
        caller.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.min(available * .75f, dp(Math.round(24 * textScale))));
        callTimer.setTextSize(TypedValue.COMPLEX_UNIT_PX, caller.getTextSize());
        callPill.setMinimumWidth(dp(30) + callIcon.getLayoutParams().width
                + (int) Math.ceil(callTimer.getPaint().measureText("0:00:00")));
        mediaNoteView.setVisibility(config.mediaIcon == 3 ? GONE : VISIBLE);
        ((LinearLayout.LayoutParams) mediaCaptions.getLayoutParams()).leftMargin = config.mediaIcon == 3 ? 0 : dp(10);
        sizeMedia(config.mediaTwoLines && mediaArtistView.getVisibility() == VISIBLE);

        int iconPad = dp(Math.max(2, Math.round(6 * heightScale)));
        int maxStatusIcon = Math.max(dp(30), maxInnerPx - iconPad * 2);
        int iconSize = Math.min(maxStatusIcon, dp(Math.max(32, Math.round(48 * scale))));
        int projectionSize = hasBackdrop(Backdrop.PROJECTION) ? Math.min(single, iconSize) : iconSize;
        resizeStatusIcon(carPlayView, projectionSize, iconPad);
        resizeStatusIcon(androidAutoView, projectionSize, iconPad);
        resizeStatusIcon(wpcView, iconSize, iconPad);
        resizeStatusIcon(usbView, iconSize, iconPad);
        int connectionHeight = hasBackdrop(Backdrop.CONNECTIONS) ? single : maxInnerPx;
        int connectionSize = Math.min(connectionHeight, iconSize);
        resizeStatusIcon(gpsView, connectionSize, iconPad);
        resizeStatusIcon(hotspotView, connectionSize, iconPad);
        resizeStatusIcon(wifiView, connectionSize, iconPad);
        resizeStatusIcon(btView, connectionSize, iconPad);
        resizeStatusIcon(settingsView, iconSize, iconPad);

        resizeSquare(netImgView, Math.min(connectionHeight, dp(Math.max(26, Math.round(38 * scale)))));
        netLabelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * textScale);
        AccessoryStatus.fitRow(netLabelView, connectionHeight);
        AccessoryStatus.fitRow(satelliteCount, connectionHeight);
        netLabelView.setMinWidth((int) Math.ceil(netLabelView.getPaint().measureText("Без инета")));
    }

    private boolean hasBackdrop(Backdrop group) {
        return config.options.getBoolean(group.enabled) && config.options.getInt(group.transparency) < 100;
    }

    private void sizeMedia(boolean twoLines) {
        int height = twoLines ? barRow.doubleHeight : barRow.singleHeight;
        mediaPill.getLayoutParams().height = height;
        mediaPillBg.setCornerRadius(BarOptions.backdropRadius(height, barRow.rounding));
        int available = height - mediaPill.getPaddingTop() - mediaPill.getPaddingBottom();
        float textScale = currentBarScale * config.options.getInt(BarOptions.TEXT, 100) / 100f;
        int iconDp = config.mediaCover ? 60 : 40;
        resizeSquare(mediaNoteView, Math.min(available, dp(Math.max(30, Math.round(iconDp * currentBarScale)))));
        mediaCaptions.setHorizontalGravity(twoLines && config.mediaCenter
                ? Gravity.CENTER_HORIZONTAL : Gravity.START);
        float textSp = Math.max(20f, 25f * textScale) * config.mediaTextPct / 100f;
        mediaTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp);
        mediaArtistView.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp * 0.8f);
        int needed = mediaTitleView.getLineHeight() + (twoLines ? mediaArtistView.getLineHeight() : 0);
        if (needed > available) {
            float fit = (available - 2f) / needed;
            mediaTitleView.setTextSize(TypedValue.COMPLEX_UNIT_PX, mediaTitleView.getTextSize() * fit);
            mediaArtistView.setTextSize(TypedValue.COMPLEX_UNIT_PX, mediaArtistView.getTextSize() * fit);
        }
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
        applyElementOrder();
        applyHomeVisibility();
        volumePill.setVisibility(config.topVolume ? View.VISIBLE : View.GONE);
        applyMediaMarquee();
        applyMediaSnapshot(mediaTracker.snapshot());
        refreshProjectionIcons();
        gpsGroup.setVisibility(config.topGps ? View.VISIBLE : View.GONE);
        hotspotView.setVisibility(config.topHotspot ? View.VISIBLE : View.GONE);
        wifiView.setVisibility(config.topWifi ? View.VISIBLE : View.GONE);
        btView.setVisibility(config.topBluetooth ? View.VISIBLE : View.GONE);
        if (!config.topNetwork) {
            netGroup.setVisibility(View.GONE);
        }
        settingsView.setVisibility(config.topSettings ? View.VISIBLE : View.GONE);
    }

    private boolean stackTime() {
        return config.topClock && config.topDate && config.options.getBoolean(BarOptions.TIME_STACK);
    }

    private void applyElementOrder() {
        if (topElements.isEmpty()) return;
        barRow.removeAllViews();
        timeGroup.removeAllViews();
        boolean stacked = stackTime();
        if (stacked) {
            int align = config.options.getInt(BarOptions.TIME_ALIGN, 1);
            timeGroup.setHorizontalGravity(align == 0 ? Gravity.START : align == 2 ? Gravity.END : Gravity.CENTER_HORIZONTAL);
            timeGroup.addView(clockView, wrapParams());
            timeGroup.addView(dateView, wrapParams());
        }
        barRow.percent = config.topWidths;
        for (String id : config.topOrder) {
            if (BarOrder.CENTER.equals(id)) {
                barRow.centerStart = barRow.getChildCount();
            } else if (BarOrder.RIGHT.equals(id)) {
                barRow.rightStart = barRow.getChildCount();
            } else if (id.startsWith(BarOrder.DIVIDER)) {
                View line = new View(getContext());
                line.setTag(BarOrder.DIVIDER);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Math.max(1, dp(1)),
                        dp(config.topHeightDp / 2));
                lp.leftMargin = lp.rightMargin = dp(6);
                barRow.addView(line, lp);
            } else {
                if (stacked && "date".equals(id)) continue;
                View view = stacked && "clock".equals(id) ? timeGroup : topElements.get(id);
                Backdrop group = Backdrop.forItem(id);
                if (group != null && group != Backdrop.FUEL && group != Backdrop.HEATING) view.setTag(group);
                int gap = dp(topGapDp(id)) / 2;
                if ((group == Backdrop.TIME || group == Backdrop.DATE || group == Backdrop.TEMP)
                        && config.options.getBoolean(group.enabled) && config.options.getInt(group.transparency) < 100) {
                    gap = Math.max(gap, Math.round(barRow.singleHeight * .28f));
                }
                setHorizontalMargins(view, gap, gap);
                barRow.addView(view);
                if (view == mediaPill) {
                    setHorizontalMargins(callPill, gap, gap);
                    barRow.addView(callPill);
                }
            }
        }
    }

    private static int topGapDp(String id) {
        if ("volume".equals(id) || "app_chip".equals(id) || "date".equals(id) || "clock".equals(id)) {
            return 16;
        }
        if ("network".equals(id)) return 12;
        return 8;
    }

    private static void setHorizontalMargins(View view, int leftPx, int rightPx) {
        ViewGroup.LayoutParams raw = view.getLayoutParams();
        if (raw instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) raw;
            if (lp.leftMargin != leftPx || lp.rightMargin != rightPx) {
                lp.leftMargin = leftPx;
                lp.rightMargin = rightPx;
                view.setLayoutParams(lp);
            }
        }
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
        sampling.update(this, attachedToWindow && config.topTransparency > 0);
        applyCurrentTheme();
        projectionController.onWindowStateChanged(state);
        appChipView.setText(SystemActions.resolveAppLabel(safeContext, state.packageName));
        applyHomeVisibility();
        if (floatingVolumeAttached && !touchingVolume) {
            if (!isStatusBarHidden()) {
                reconcileFloatingVolume.run();
            } else if (!state.isStatusBarHidden()) {
                handler.removeCallbacks(reconcileFloatingVolume);
                handler.postDelayed(reconcileFloatingVolume, 150L);
            }
        }
    }

    private boolean isOnHome() {
        return launcherHomeVisible
                || (lastWindowState != null && lastWindowState.isHomeScreen());
    }

    private void applyCurrentTheme() {
        boolean windowLight = lastWindowState != null && lastWindowState.isLightStyle(safeContext);
        BarAppearance.Resolved r = BarAppearance.resolve(
                config.topTheme == BarConfig.THEME_ATLAS,
                config.topTransparency,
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
        int primary = r.primary;
        int muted = r.muted;
        int pillFill = light ? 0x1A000000 : 0x24FFFFFF;
        int surface = r.surface;
        for (Backdrop group : Backdrop.values()) {
            barRow.backdropColors[group.ordinal()] = config.options.getBoolean(group.enabled)
                    ? BarConfig.background(light ? 0xFFCAD2DB : 0xFF404854, config.options.getInt(group.transparency, 35)) : 0;
        }
        barRow.invalidate();
        setBackgroundColor(BarConfig.background(surface, r.transparency));
        for (int i = 0; i < barRow.getChildCount(); i++) {
            View child = barRow.getChildAt(i);
            if (BarOrder.DIVIDER.equals(child.getTag())) child.setBackgroundColor((primary & 0xFFFFFF) | 0x60000000);
        }
        clockView.setTextColor(primary);
        dateView.setTextColor(primary);
        appChipView.setTextColor(primary);
        appChipBg.setColor(pillFill);

        int callAccent = r.accent != 0 ? r.accent : light ? 0xFF006B63 : 0xFF82E2CF;
        callBackground.setColor((callAccent & 0xFFFFFF) | (light ? 0x24000000 : 0x38000000));
        handset.setIconColor(callAccent);
        caller.setTextColor(primary);
        callTimer.setTextColor(callAccent);
        mediaPillBg.setColor(config.options.containsKey(BarOptions.MEDIA_TRANSPARENCY)
                ? BarConfig.background(pillFill, config.options.getInt(BarOptions.MEDIA_TRANSPARENCY)) : pillFill);
        mediaTheme = r;
        applyMediaTint();
        mediaTitleView.setTextColor(primary);
        mediaArtistView.setTextColor(primary);

        volumePillBg.setColor(pillFill);
        volumeTextView.setTextColor(primary);
        volumeIcon.setIconColor(primary);
        volumeMuteIcon.setIconColor(primary);

        volumeOverlay.setThemeColors(light, pillFill, primary, surface);
        floatingVolumeOverlay.setThemeColors(light, pillFill, primary, surface);

        int mode = config.options.getInt(BarOptions.COLORS);
        int active = mode == 1 ? callAccent : primary;
        int green = green(light);
        int blue = blue(light);
        int orange = orange(light);
        int fuelColor = config.options.getInt(BarOptions.FUEL_COLOR);
        boolean accentFuel = fuelColor == 2 || (fuelColor == 0 && mode != 0);
        int heatChoice = config.options.getInt(BarOptions.HEAT_COLOR);
        int heatMode = heatChoice == 0 ? mode : heatChoice - 1;
        int heat = heatMode == 2 ? orange : heatMode == 1 ? callAccent : primary;
        accessories.tint(primary, heat, accentFuel ? callAccent : primary, pillFill, light, mode == 2 ? green : active);
        satelliteCount.setTextColor(mode == 2 ? green : active);
        usbIcon.setIconColor(mode == 2 ? blue : active);
        gpsIcon.setIconColor(mode == 2 ? green : active);
        hotspotIcon.setIconColor(mode == 2 ? orange : active);
        wifiIcon.setIconColor(mode == 2 ? green : active);
        btIcon.setIconColor(mode == 2 ? blue : active);
        netIcon.setIconColor(mode == 2 ? green : active);
        netLabelView.setTextColor(muted);
        settingsIcon.setIconColor(primary);
        popupController.setAppearance(light, config.topHeightDp, surface, primary, muted, pillFill, r.accent);
    }

    @Override
    protected void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        try {
            applyCurrentTheme();
            refreshTime();
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "StatusBar onConfigurationChanged failed", t);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attachedToWindow = true;
        sampling.update(this, config.topTransparency > 0);
        registerReceivers();
        carVolume.start();
        mediaTracker.start();
        calls = new OneOsCalls(safeContext, this::showCall, MainActivity::currentDockStatus);
        calls.start();
        calls.setDockEmulation(config.options.getBoolean(LauncherTrace.EMULATE));
        projectionController.start();
        syncLocationTracking();
        accessories.update(config);
        refreshAll();
        triggerInternetProbe(false);
        handler.removeCallbacks(periodicRefresh);
        handler.postDelayed(periodicRefresh, TICK_INTERVAL_MS);
    }

    @Override
    protected void onDetachedFromWindow() {
        sampling.stop();
        attachedToWindow = false;
        accessories.update(null);
        stopHotspotClients();
        handler.removeCallbacks(periodicRefresh);
        touchingVolume = false;
        cancelCarVolumeSteps();
        handler.removeCallbacks(collapseVolumeBarTask);
        if (volumeBarAnimator != null) {
            volumeBarAnimator.cancel();
            volumeBarAnimator = null;
        }
        dismissFloatingVolumeOverlayImmediate();
        volumeBarExpanded = false;
        hostStatusBar = null;
        hostStatusBarWindowStateField = null;
        hostStatusBarLookupDone = false;
        popupController.dismissDialogs();
        popupController.dismiss();
        carVolume.stop();
        calls.stop();
        showCall(null);
        mediaTracker.stop();
        mediaCover.update(null);
        carPlayIcon.setConnecting(false);
        androidAutoIcon.setConnecting(false);
        projectionController.stop();
        stopLocationTracking();
        unregisterReceivers();
        super.onDetachedFromWindow();
    }

    private void applyMediaMarquee() {
        applyMarquee(mediaTitleView, config.mediaMarquee);
        applyMarquee(mediaArtistView, config.mediaMarquee);
    }

    private void applyMarquee(TextView tv, boolean enabled) {
        TextUtils.TruncateAt target = enabled ? TextUtils.TruncateAt.MARQUEE : TextUtils.TruncateAt.END;
        if (tv.getEllipsize() != target) {
            tv.setEllipsize(target);
        }
        tv.setMarqueeRepeatLimit(enabled ? -1 : 0);
        tv.setHorizontalFadingEdgeEnabled(enabled);
        if (enabled) tv.setFadingEdgeLength(dp(12));
        tv.setSelected(enabled);
    }

    private static int green(boolean light) { return light ? 0xFF00785B : 0xFF65D7AE; }
    private static int blue(boolean light) { return light ? 0xFF1264BE : 0xFF76BAFF; }
    private static int orange(boolean light) { return light ? 0xFFB04605 : 0xFFFFAB69; }

    private int mediaColorMode() {
        return BarOptions.mediaColorMode(config.options.getInt(BarOptions.MEDIA_COLOR),
                config.options.getInt(BarOptions.COLORS));
    }

    private void applyMediaTint() {
        if (mediaTheme == null) return;
        boolean light = mediaTheme.light;
        int color = mediaTheme.primary;
        if (mediaKind != BarIcons.Kind.MUSIC) {
            int mode = mediaColorMode();
            if (mode == 1) {
                color = mediaTheme.accent != 0 ? mediaTheme.accent : light ? 0xFF006B63 : 0xFF82E2CF;
            } else if (mode == 2) {
                color = switch (mediaKind) {
                    case SOURCE_BT, SOURCE_USB -> blue(light);
                    case SOURCE_RADIO -> orange(light);
                    case SOURCE_PROJECTION, SOURCE_ONLINE -> green(light);
                    default -> color;
                };
            }
        }
        mediaNoteIcon.setIconColor(color);
        mediaCover.setIconTint(color);
    }

    private void applyMediaSnapshot(MediaSessionTracker.Snapshot snapshot) {
        try {
            popupController.updateMedia(config.topMedia ? snapshot : null);
            mediaAvailable = snapshot != null && snapshot.hasVisibleContent();
            if (mediaAvailable) {
                boolean twoLines = config.mediaTwoLines && !snapshot.title.isEmpty() && !snapshot.artist.isEmpty();
                String titleText = twoLines ? snapshot.title : snapshot.displayLabel();
                if (!TextUtils.equals(mediaTitleView.getText(), titleText)) {
                    mediaTitleView.setText(titleText);
                }
                if (twoLines != (mediaArtistView.getVisibility() == VISIBLE)) {
                    mediaArtistView.setVisibility(twoLines ? VISIBLE : GONE);
                    sizeMedia(twoLines);
                }
                if (twoLines && !TextUtils.equals(mediaArtistView.getText(), snapshot.artist)) {
                    mediaArtistView.setText(snapshot.artist);
                }
                if (config.mediaMarquee) {
                    mediaTitleView.setSelected(true);
                    mediaArtistView.setSelected(twoLines);
                }
            }
            mediaKind = config.topMedia && config.mediaIcon == 2 && mediaAvailable
                    ? snapshot.sourceIcon() : BarIcons.Kind.MUSIC;
            mediaNoteIcon.setKind(mediaKind);
            applyMediaTint();
            if (mediaKind == BarIcons.Kind.SOURCE_ONLINE && config.options.getBoolean(BarOptions.ONLINE_APP_ICON)
                    && !snapshot.packageName.isEmpty()) {
                mediaCover.showPlayerIcon(snapshot.packageName, mediaColorMode() == 2, snapshot.playerIconResId);
            } else {
                mediaCover.update(config.topMedia && config.mediaCover && mediaAvailable ? snapshot : null);
            }
            applyHomeVisibility();
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "applyMediaSnapshot failed", t);
        }
    }

    @SuppressLint({"MissingPermission", "UnspecifiedRegisterReceiverFlag"})
    @SuppressWarnings("deprecation")
    private void registerReceivers() {
        if (!receiverRegistered) {
            try {
                IntentFilter filter = new IntentFilter();
                filter.addAction(Intent.ACTION_SCREEN_ON);
                filter.addAction(Intent.ACTION_TIME_TICK);
                filter.addAction(Intent.ACTION_TIME_CHANGED);
                filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
                filter.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
                filter.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
                filter.addAction(WifiManager.RSSI_CHANGED_ACTION);
                filter.addAction(ConnectivityHelper.WIFI_AP_STATE_CHANGED);
                filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
                filter.addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED);
                filter.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
                filter.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
                filter.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
                filter.addAction(LocationManager.PROVIDERS_CHANGED_ACTION);
                filter.addAction(LocationManager.MODE_CHANGED_ACTION);
                filter.addAction(ConnectivityManager.CONNECTIVITY_ACTION);
                filter.addAction(ACTION_VOLUME_CHANGED);
                filter.addAction(ACTION_STREAM_MUTE_CHANGED);
                filter.addAction(BarConfig.ACTION_HOME_VISIBILITY_CHANGED);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    safeContext.registerReceiver(statusReceiver, filter, Context.RECEIVER_EXPORTED);
                } else {
                    safeContext.registerReceiver(statusReceiver, filter);
                }
                receiverRegistered = true;
                if (safeContext.checkSelfPermission("android.permission.BLUETOOTH_PRIVILEGED")
                        == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    IntentFilter pairing = new IntentFilter(BluetoothDevice.ACTION_PAIRING_REQUEST);
                    pairing.setPriority(IntentFilter.SYSTEM_HIGH_PRIORITY);
                    if (Build.VERSION.SDK_INT >= 33) {
                        safeContext.registerReceiver(statusReceiver, pairing, Context.RECEIVER_EXPORTED);
                    } else {
                        safeContext.registerReceiver(statusReceiver, pairing);
                    }
                }
            } catch (Throwable t) {
                Log.w(SystemActions.TAG, "Failed to register StatusBar receiver", t);
            }
        }
        if (!volumeObserverRegistered) {
            try {
                for (int groupId : SystemActions.OBSERVED_CAR_VOLUME_GROUPS) {
                    safeContext.getContentResolver().registerContentObserver(
                            Settings.System.getUriFor(SystemActions.CAR_VOLUME_GROUP_PREFIX + groupId),
                            false, volumeObserver);
                    safeContext.getContentResolver().registerContentObserver(
                            Settings.System.getUriFor(SystemActions.CAR_VOLUME_MUTE_PREFIX + groupId),
                            false, volumeObserver);
                }
                volumeObserverRegistered = true;
            } catch (Throwable t) {
                Log.w(SystemActions.TAG, "Failed to register StatusBar volume observer", t);
            }
        }
        seedVolumeBaselines();
        if (!wifiCallbackRegistered) {
            try {
                ConnectivityManager cm = (ConnectivityManager) safeContext.getSystemService(Context.CONNECTIVITY_SERVICE);
                if (cm != null) {
                    NetworkRequest req = new NetworkRequest.Builder()
                            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                            .build();
                    cm.registerNetworkCallback(req, wifiNetworkCallback);
                    wifiCallbackRegistered = true;
                }
            } catch (Throwable t) {
                Log.w(SystemActions.TAG, "Failed to register Wi-Fi NetworkCallback", t);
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
        if (wifiCallbackRegistered) {
            try {
                ConnectivityManager cm = (ConnectivityManager) safeContext.getSystemService(Context.CONNECTIVITY_SERVICE);
                if (cm != null) cm.unregisterNetworkCallback(wifiNetworkCallback);
            } catch (Throwable ignored) {
            }
            wifiCallbackRegistered = false;
        }
    }

    @SuppressLint("MissingPermission")
    private void syncLocationTracking() {
        boolean needed = attachedToWindow && config.topGps
                && safeContext.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        if (!needed) {
            stopLocationTracking();
            return;
        }
        LocationManager lm = (LocationManager) safeContext.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return;
        boolean gpsEnabled = ConnectivityHelper.isGpsEnabled(safeContext);
        if (gpsEnabled && !gpsProviderTracking) {
            try {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1_000L, 0f, gpsLocationListener);
                gpsProviderTracking = true;
            } catch (Throwable ignored) {
            }
        } else if (!gpsEnabled && gpsProviderTracking) {
            stopLocationTracking();
        }
        if (!locationTracking) {
            try {
                lm.requestLocationUpdates(LocationManager.PASSIVE_PROVIDER, 1_000L, 0f, gpsLocationListener);
                locationTracking = true;
            } catch (Throwable ignored) {
            }
        }
        if (gpsEnabled && !gnssCallbackRegistered) {
            try {
                lm.registerGnssStatusCallback(gnssStatusCallback, handler);
                gnssCallbackRegistered = true;
            } catch (Throwable ignored) {
            }
        }
        scheduleGpsFixTimeout();
    }

    private void scheduleGpsFixTimeout() {
        handler.removeCallbacks(gpsFixTimeout);
        long remaining = ConnectivityHelper.gpsFixRemainingMs();
        if (remaining > 0L) {
            handler.postDelayed(gpsFixTimeout, remaining + 120L);
        }
    }

    private void stopLocationTracking() {
        handler.removeCallbacks(gpsFixTimeout);
        LocationManager lm = (LocationManager) safeContext.getSystemService(Context.LOCATION_SERVICE);
        if (lm != null) {
            if (locationTracking || gpsProviderTracking) {
                try {
                    lm.removeUpdates(gpsLocationListener);
                } catch (Throwable ignored) {
                }
            }
            if (gnssCallbackRegistered) {
                try {
                    lm.unregisterGnssStatusCallback(gnssStatusCallback);
                } catch (Throwable ignored) {
                }
            }
        }
        locationTracking = false;
        gpsProviderTracking = false;
        gnssCallbackRegistered = false;
    }

    private void triggerInternetProbe(boolean force) {
        if (!ConnectivityHelper.isWifiConnected(safeContext)) {
            ConnectivityHelper.setLastInternetState(ConnectivityHelper.InternetState.UNKNOWN);
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (internetProbeInFlight || (!force && now < nextInternetProbeAt)) return;
        internetProbeInFlight = true;
        nextInternetProbeAt = now + TICK_INTERVAL_MS;
        Network target = activeWifiNetwork;
        ConnectivityHelper.probeInternetAsync(target, result -> {
            internetProbeInFlight = false;
            if (!Objects.equals(target, activeWifiNetwork)) {
                if (activeWifiNetwork != null) triggerInternetProbe(true);
                return;
            }
            if (!ConnectivityHelper.isWifiConnected(safeContext)) {
                ConnectivityHelper.setLastInternetState(ConnectivityHelper.InternetState.UNKNOWN);
            } else {
                ConnectivityHelper.setLastInternetState(result);
            }
            refreshWifi();
            refreshNetwork();
        });
    }

    void refreshAll() {
        refreshTime();
        refreshVolume();
        refreshGps();
        refreshHotspot();
        refreshWifi();
        refreshBluetooth();
        refreshNetwork();
        projectionController.refreshStates();
        projectionController.checkBluetoothAutoConnect(config.options.getBoolean(BarOptions.AA_BT_AUTO)
                ? config.options.getString(BarOptions.AA_BT_PHONE, "") : "");
        refreshProjectionIcons();
        syncLocationTracking();
        triggerInternetProbe(false);
    }

    private void onProjectionStateChanged() {
        refreshProjectionIcons();
        popupController.refreshIfShowing();
    }

    private void refreshProjectionIcons() {
        boolean connecting = projectionController.isCarPlayConnecting();
        boolean showCp = config.topCarPlay && (connecting || projectionController.isCarPlayActive());
        carPlayIcon.setConnecting(showCp && connecting);
        carPlayIcon.setSignalState(!connecting, 1, false, 0);
        carPlayView.setContentDescription(connecting ? "Подключение CarPlay" : "CarPlay");
        carPlayView.setVisibility(showCp ? View.VISIBLE : View.GONE);

        boolean aaConnecting = projectionController.isAndroidAutoConnecting();
        boolean showAa = config.topAndroidAuto && (aaConnecting || projectionController.isAndroidAutoActive());
        androidAutoIcon.setConnecting(showAa && aaConnecting);
        androidAutoIcon.setSignalState(!aaConnecting, 1, false, 0);
        androidAutoView.setContentDescription(aaConnecting ? "Подключение Android Auto" : "Android Auto");
        androidAutoView.setVisibility(showAa ? View.VISIBLE : View.GONE);
    }

    private void showCall(OneOsCalls.Call call) {
        if (call != null) {
            caller.setText(call.label);
            callTimer.setBase(SystemClock.elapsedRealtime() - Math.max(0, call.duration));
            callTimer.start();
        } else {
            callTimer.stop();
            caller.setText(null);
        }
        barRow.media = call == null ? mediaPill : callPill;
        callPill.setVisibility(call == null ? GONE : VISIBLE);
        applyHomeVisibility();
    }

    private void applyHomeVisibility() {
        boolean onHome = launcherHomeVisible
                || (lastWindowState != null && lastWindowState.isHomeScreen());
        int hidden = config.topKeepSpace ? View.INVISIBLE : View.GONE;
        int time = config.topHideClockOnHome && onHome ? hidden : View.VISIBLE;
        timeGroup.setVisibility(time);
        clockView.setVisibility(config.topClock ? time : View.GONE);
        dateView.setVisibility(config.topDate ? time : View.GONE);
        appChipView.setVisibility(!config.topAppChip ? View.GONE
                : config.topHideAppOnHome && (onHome || appChipView.length() == 0) ? hidden
                : appChipView.length() == 0 ? View.GONE : View.VISIBLE);
        mediaPill.setVisibility(callPill.getVisibility() == VISIBLE || !config.topMedia || !mediaAvailable ? View.GONE
                : config.topHideMediaOnHome && onHome ? hidden : View.VISIBLE);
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
            SystemActions.VolumeState vol = readMediaVolume();
            applyMediaPillVolume(vol);
            if (vol.carScale) {
                recordCarVolume(SystemActions.CAR_GROUP_MEDIA, vol);
            } else {
                recordStreamVolume(AudioManager.STREAM_MUSIC, vol);
            }
            if (volumeBarExpanded && !touchingVolume && isMediaOverlay()) {
                applyOverlayVolume(vol.carScale,
                        vol.carScale ? SystemActions.CAR_GROUP_MEDIA : AudioManager.STREAM_MUSIC, vol);
            }
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "refreshVolume failed", t);
        }
    }

    private void seedVolumeBaselines() {
        for (int groupId : SystemActions.OBSERVED_CAR_VOLUME_GROUPS) {
            SystemActions.VolumeState state = readCarGroupState(groupId);
            if (state != null) recordCarVolume(groupId, state);
        }
        for (int stream : OBSERVED_ANDROID_STREAMS) {
            recordStreamVolume(stream, SystemActions.readStreamVolume(safeContext, stream));
        }
    }

    private SystemActions.VolumeState readMediaVolume() {
        SystemActions.VolumeState car = carVolume.readGroup(SystemActions.CAR_GROUP_MEDIA);
        if (car != null) return car;
        return SystemActions.readVolume(safeContext);
    }

    private SystemActions.VolumeState readCarGroupState(int groupId) {
        SystemActions.VolumeState car = carVolume.readGroup(groupId);
        if (car != null) return car;
        return SystemActions.readCarGroupVolume(safeContext, groupId);
    }

    private boolean isMediaOverlay() {
        return overlayCarSource
                ? overlaySourceId == SystemActions.CAR_GROUP_MEDIA
                : overlaySourceId == AudioManager.STREAM_MUSIC;
    }

    private void recordCarVolume(int groupId, SystemActions.VolumeState vol) {
        lastCarLevels.put(groupId, vol.level);
        lastCarMutes.put(groupId, vol.muted);
    }

    private void recordStreamVolume(int streamType, SystemActions.VolumeState vol) {
        lastStreamLevels.put(streamType, vol.level);
        lastStreamMutes.put(streamType, vol.muted);
    }

    private void applyMediaPillVolume(SystemActions.VolumeState vol) {
        if (vol.muted) {
            volumeIconView.setImageDrawable(volumeMuteIcon);
        } else {
            volumeIcon.setSignalState(true, vol.isLoud() ? 2 : 1, false, 0);
            volumeIconView.setImageDrawable(volumeIcon);
        }
        volumeTextView.setText(vol.label());
    }

    private void applyOverlayVolume(boolean carSource, int sourceId, SystemActions.VolumeState vol) {
        // Keep the entire gesture on the source selected at ACTION_DOWN.
        if (touchingVolume && (overlayCarSource != carSource || overlaySourceId != sourceId)) return;
        overlayCarSource = carSource;
        overlaySourceId = sourceId;
        BarIcons.Kind baseKind = carSource
                ? SystemActions.carGroupIcon(sourceId)
                : SystemActions.streamIcon(sourceId);
        String label = vol.label();
        String description = carSource
                ? SystemActions.carGroupDescription(sourceId)
                : SystemActions.streamDescription(sourceId);
        float fraction = vol.muted ? 0f : Math.max(0f, Math.min(1f, vol.level / (float) Math.max(1, vol.max)));
        volumeOverlay.applyVolume(baseKind, vol.muted, vol.isLoud(), label, description, fraction);
        floatingVolumeOverlay.applyVolume(baseKind, vol.muted, vol.isLoud(), label, description, fraction);
    }

    private void onCarVolumeEvent(int groupId, int level, int max, boolean muted, boolean showUi) {
        try {
            SystemActions.VolumeState vol = new SystemActions.VolumeState(level, max, muted || level == 0, true);
            recordCarVolume(groupId, vol);
            if (groupId == SystemActions.CAR_GROUP_MEDIA) {
                applyMediaPillVolume(vol);
            }
            if (showUi || (volumeBarExpanded && overlayCarSource && overlaySourceId == groupId && !touchingVolume)) {
                applyOverlayVolume(true, groupId, vol);
                if (showUi) showVolumeOverlay();
            }
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "onCarVolumeEvent failed", t);
        }
    }

    private void onCarSettingChanged(int groupId) {
        try {
            SystemActions.VolumeState vol = readCarGroupState(groupId);
            if (vol == null) return;
            boolean hadBaseline = lastCarLevels.indexOfKey(groupId) >= 0;
            boolean changed = hadBaseline
                    && (vol.level != lastCarLevels.get(groupId) || vol.muted != lastCarMutes.get(groupId));
            recordCarVolume(groupId, vol);
            if (groupId == SystemActions.CAR_GROUP_MEDIA) {
                applyMediaPillVolume(vol);
            }
            if (!carVolume.isConnected()) {
                if (changed || (!hadBaseline && groupId != SystemActions.CAR_GROUP_MEDIA)) {
                    applyOverlayVolume(true, groupId, vol);
                    showVolumeOverlay();
                }
            } else if (volumeBarExpanded && overlayCarSource && overlaySourceId == groupId && !touchingVolume) {
                applyOverlayVolume(true, groupId, vol);
            }
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "onCarSettingChanged failed", t);
        }
    }

    private void onAndroidStreamChanged(int streamType, boolean muteEvent) {
        try {
            SystemActions.VolumeState vol = SystemActions.readStreamVolume(safeContext, streamType);
            boolean hadBaseline = lastStreamLevels.indexOfKey(streamType) >= 0;
            boolean changed = hadBaseline
                    && (vol.level != lastStreamLevels.get(streamType) || vol.muted != lastStreamMutes.get(streamType));
            recordStreamVolume(streamType, vol);
            if (streamType == AudioManager.STREAM_MUSIC) {
                applyMediaPillVolume(vol);
            }
            if (changed || muteEvent || !hadBaseline
                    || (volumeBarExpanded && !overlayCarSource && overlaySourceId == streamType)) {
                applyOverlayVolume(false, streamType, vol);
                showVolumeOverlay();
            }
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "onAndroidStreamChanged failed", t);
        }
    }

    private void openMediaVolumeOverlay() {
        SystemActions.VolumeState vol = readMediaVolume();
        applyMediaPillVolume(vol);
        applyOverlayVolume(vol.carScale,
                vol.carScale ? SystemActions.CAR_GROUP_MEDIA : AudioManager.STREAM_MUSIC, vol);
        showVolumeOverlay();
    }

    private boolean toggleMediaVolumeMute() {
        openMediaVolumeOverlay();
        return toggleOverlayVolumeMute();
    }

    private boolean toggleOverlayVolumeMute() {
        showVolumeOverlay();
        cancelCarVolumeSteps();
        if (overlayCarSource) {
            int groupId = overlaySourceId;
            if (carVolume.toggleGroupMute(groupId)) {
                handler.postDelayed(() -> {
                    SystemActions.VolumeState vol = readCarGroupState(groupId);
                    if (vol != null) {
                        recordCarVolume(groupId, vol);
                        if (groupId == SystemActions.CAR_GROUP_MEDIA) applyMediaPillVolume(vol);
                        if (overlayCarSource && overlaySourceId == groupId) {
                            applyOverlayVolume(true, groupId, vol);
                        }
                    }
                }, 120);
                return true;
            }
            if (groupId == SystemActions.CAR_GROUP_MEDIA) {
                SystemActions.adjustVolume(safeContext, AudioManager.ADJUST_TOGGLE_MUTE, 0);
                handler.postDelayed(() -> onCarSettingChanged(SystemActions.CAR_GROUP_MEDIA), 150);
            }
            return true;
        }
        int stream = overlaySourceId;
        try {
            AudioManager audio = safeContext.getSystemService(AudioManager.class);
            if (audio != null) {
                audio.adjustStreamVolume(stream, AudioManager.ADJUST_TOGGLE_MUTE, 0);
                handler.postDelayed(() -> onAndroidStreamChanged(stream, true), 150);
            }
        } catch (RuntimeException e) {
            Log.w(SystemActions.TAG, "Cannot toggle mute for stream " + stream, e);
        }
        return true;
    }

    private void setVolumeAt(VolumePillLayout pill, float x) {
        float span = pill.trackEnd() - pill.trackStart();
        if (span <= 0f) return;
        float fraction = Math.max(0f, Math.min(1f, (x - pill.trackStart()) / span));
        if (!overlayCarSource) {
            int stream = overlaySourceId;
            SystemActions.VolumeState state = SystemActions.readStreamVolume(safeContext, stream);
            int target = Math.round(fraction * state.max);
            if (state.level != target || (state.muted && target > 0)) {
                try {
                    AudioManager audio = safeContext.getSystemService(AudioManager.class);
                    if (audio != null) {
                        audio.setStreamVolume(stream, target, 0);
                        SystemActions.VolumeState updated = SystemActions.readStreamVolume(safeContext, stream);
                        recordStreamVolume(stream, updated);
                        if (stream == AudioManager.STREAM_MUSIC) applyMediaPillVolume(updated);
                        applyOverlayVolume(false, stream, updated);
                    }
                } catch (RuntimeException e) {
                    Log.w(SystemActions.TAG, "Cannot set volume for stream " + stream, e);
                }
            }
            return;
        }

        int groupId = overlaySourceId;
        SystemActions.VolumeState state = readCarGroupState(groupId);
        if (state == null) return;
        int target = Math.round(fraction * state.max);
        if (carVolume.setGroupVolume(groupId, target)) {
            SystemActions.VolumeState updated = new SystemActions.VolumeState(target, state.max, target == 0, true);
            recordCarVolume(groupId, updated);
            if (groupId == SystemActions.CAR_GROUP_MEDIA) applyMediaPillVolume(updated);
            applyOverlayVolume(true, groupId, updated);
            return;
        }
        if (groupId != SystemActions.CAR_GROUP_MEDIA) return;

        // OneOS routes relative adjustments to CarAudioService. Its settings lag behind the steps.
        handler.removeCallbacks(carVolumeStep);
        if (lastCarStep == 0 || SystemClock.uptimeMillis() - lastCarStep > CAR_VOLUME_SETTLE_MS) {
            sentCarLevel = state.level;
        }
        volumeTarget = target;
        if (state.muted && target > 0 && target == state.level && target == sentCarLevel) {
            SystemActions.adjustVolume(safeContext, AudioManager.ADJUST_UNMUTE, 0);
        }
        stepCarVolume();
    }

    private void stepCarVolume() {
        int step = Integer.compare(volumeTarget, sentCarLevel);
        if (step == 0) return;
        SystemActions.adjustVolume(safeContext, step > 0
                ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, 0);
        sentCarLevel += step;
        lastCarStep = SystemClock.uptimeMillis();
        if (sentCarLevel != volumeTarget) handler.postDelayed(carVolumeStep, 16);
    }

    private void cancelCarVolumeSteps() {
        handler.removeCallbacks(carVolumeStep);
        lastCarStep = 0;
    }

    private void showVolumeOverlay() {
        handler.removeCallbacks(collapseVolumeBarTask);
        if (!touchingVolume) handler.postDelayed(collapseVolumeBarTask, VOLUME_BAR_HOLD_MS);

        boolean useFloating = (floatingVolumeAttached && touchingVolume) || isStatusBarHidden();
        if (useFloating) {
            hideInlineVolumeOverlayImmediate();
            showFloatingVolumeOverlay();
        } else {
            dismissFloatingVolumeOverlayImmediate();
            showInlineVolumeOverlay();
        }
    }

    private void showInlineVolumeOverlay() {
        if (volumeBarExpanded && volumeOverlay.getVisibility() == View.VISIBLE) {
            return;
        }
        volumeBarExpanded = true;
        volumeOverlay.setVisibility(View.VISIBLE);
        animateVolumeOverlay(1f, 220L, false);
    }

    private void showFloatingVolumeOverlay() {
        if (floatingWindowManager == null) return;
        boolean alreadyShowing = volumeBarExpanded && floatingVolumeAttached;
        if (!floatingVolumeAttached) {
            if (!attachFloatingVolumeOverlay()) {
                volumeBarExpanded = false;
                return;
            }
            floatingVolumeOverlay.setAlpha(0f);
        }
        volumeBarExpanded = true;
        if (alreadyShowing && floatingVolumeAnimator == null && floatingVolumeOverlay.getAlpha() >= 0.99f) {
            return;
        }
        animateFloatingVolumeOverlay(1f, 180L, false);
    }

    private void hideVolumeOverlay() {
        handler.removeCallbacks(collapseVolumeBarTask);
        boolean hadInline = volumeOverlay.getVisibility() == View.VISIBLE;
        boolean hadFloating = floatingVolumeAttached;
        if (!volumeBarExpanded && !hadInline && !hadFloating) return;
        volumeBarExpanded = false;
        if (hadInline) {
            animateVolumeOverlay(0f, 200L, true);
        }
        if (hadFloating) {
            animateFloatingVolumeOverlay(0f, 200L, true);
        }
    }

    private void hideInlineVolumeOverlayImmediate() {
        if (volumeBarAnimator != null) {
            volumeBarAnimator.cancel();
            volumeBarAnimator = null;
        }
        if (volumeOverlay.getVisibility() != View.GONE) {
            volumeOverlay.setVisibility(View.GONE);
        }
        volumeOverlay.setAlpha(0f);
        applyVolumeOverlayFade(0f);
    }

    private void applyVolumeOverlayFade(float progress) {
        int pad = dp(4);
        int ovLeft = volumeOverlay.getLeft();
        int ovRight = volumeOverlay.getRight();
        boolean active = progress > 0f && volumeOverlay.getVisibility() == View.VISIBLE && ovRight > ovLeft;
        boolean needBarRowRedraw = false;
        for (int i = 0; i < barRow.getChildCount(); i++) {
            View item = barRow.getChildAt(i);
            boolean overlaps = active && (item == mediaPill
                    || (item.getVisibility() == View.VISIBLE
                        && overlapsHorizontally(item.getLeft(), item.getRight(), ovLeft, ovRight, pad)));
            float target = overlaps ? (1f - progress) : 1f;
            if (item.getAlpha() != target) {
                item.setAlpha(target);
                if (item.getTag() instanceof Backdrop) needBarRowRedraw = true;
            }
        }
        if (needBarRowRedraw) barRow.invalidate();
    }

    static boolean overlapsHorizontally(int itemLeft, int itemRight, int ovLeft, int ovRight, int pad) {
        return itemRight > ovLeft - pad && itemLeft < ovRight + pad;
    }

    private void animateVolumeOverlay(float endProgress, long durationMs, boolean hideOnEnd) {
        if (volumeBarAnimator != null) {
            volumeBarAnimator.cancel();
            volumeBarAnimator = null;
        }
        float startProgress = volumeOverlay.getAlpha();
        ValueAnimator anim = ValueAnimator.ofFloat(startProgress, endProgress);
        anim.setDuration(durationMs);
        anim.setInterpolator(new DecelerateInterpolator());
        anim.addUpdateListener(a -> {
            float p = (float) a.getAnimatedValue();
            volumeOverlay.setAlpha(p);
            volumeOverlay.updateTransition();
            applyVolumeOverlayFade(p);
        });
        anim.addListener(new AnimatorListenerAdapter() {
            private boolean cancelled;

            @Override
            public void onAnimationCancel(Animator animation) {
                cancelled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (volumeBarAnimator == animation) {
                    volumeBarAnimator = null;
                }
                if (cancelled) return;
                if (hideOnEnd) {
                    volumeOverlay.setVisibility(View.GONE);
                    applyVolumeOverlayFade(0f);
                }
            }
        });
        volumeBarAnimator = anim;
        anim.start();
    }

    private void animateFloatingVolumeOverlay(float endAlpha, long durationMs, boolean detachOnEnd) {
        if (floatingVolumeAnimator != null) {
            floatingVolumeAnimator.cancel();
            floatingVolumeAnimator = null;
        }
        float startAlpha = floatingVolumeOverlay.getAlpha();
        ValueAnimator anim = ValueAnimator.ofFloat(startAlpha, endAlpha);
        anim.setDuration(durationMs);
        anim.setInterpolator(new DecelerateInterpolator());
        anim.addUpdateListener(a -> floatingVolumeOverlay.setAlpha((float) a.getAnimatedValue()));
        anim.addListener(new AnimatorListenerAdapter() {
            private boolean cancelled;

            @Override
            public void onAnimationCancel(Animator animation) {
                cancelled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (floatingVolumeAnimator == animation) {
                    floatingVolumeAnimator = null;
                }
                if (cancelled) return;
                if (detachOnEnd) {
                    detachFloatingVolumeOverlay();
                }
            }
        });
        floatingVolumeAnimator = anim;
        anim.start();
    }

    private boolean attachFloatingVolumeOverlay() {
        if (floatingWindowManager == null) return false;
        detachFloatingVolumeOverlay();
        int[] types = floatingHostContext instanceof AccessibilityService
                ? new int[]{WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY}
                : new int[]{TYPE_VOLUME_OVERLAY, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY};
        for (int type : types) {
            WindowManager.LayoutParams lp = buildFloatingVolumeLayoutParams(type);
            try {
                floatingWindowManager.addView(floatingVolumeOverlay, lp);
                floatingVolumeLp = lp;
                floatingVolumeAttached = true;
                return true;
            } catch (Throwable t) {
                Log.w(SystemActions.TAG, "Floating volume overlay attach failed for type=" + type, t);
                try {
                    floatingWindowManager.removeViewImmediate(floatingVolumeOverlay);
                } catch (Throwable ignored) {
                }
            }
        }
        return false;
    }

    private WindowManager.LayoutParams buildFloatingVolumeLayoutParams(int type) {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                computeFloatingVolumeWidthPx(),
                computeFloatingVolumeHeightPx(),
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        if (Build.VERSION.SDK_INT >= 30) {
            lp.setFitInsetsTypes(0);
        }
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.x = 0;
        lp.y = dp(20);
        lp.windowAnimations = 0;
        lp.setTitle("AtlasVolumeOverlay");
        if (floatingHostContext != null) {
            lp.packageName = floatingHostContext.getPackageName();
        }
        return lp;
    }

    private int computeFloatingVolumeWidthPx() {
        Context ctx = floatingHostContext != null ? floatingHostContext : getContext();
        int screenW = ctx.getResources().getDisplayMetrics().widthPixels;
        int maxW = Math.max(dp(260), screenW - dp(48));
        return Math.min(maxW, dp(Math.round(460 * currentBarScale)));
    }

    private int computeFloatingVolumeHeightPx() {
        return dp(Math.max(64, Math.min(104, config.topHeightDp - 12)));
    }

    private void updateFloatingVolumeWindowLayout() {
        if (!floatingVolumeAttached || floatingVolumeLp == null || floatingWindowManager == null) return;
        int nextW = computeFloatingVolumeWidthPx();
        int nextH = computeFloatingVolumeHeightPx();
        if (floatingVolumeLp.width != nextW || floatingVolumeLp.height != nextH) {
            floatingVolumeLp.width = nextW;
            floatingVolumeLp.height = nextH;
            try {
                floatingWindowManager.updateViewLayout(floatingVolumeOverlay, floatingVolumeLp);
            } catch (Throwable ignored) {
            }
        }
    }

    private void reconcileFloatingVolumeOverlay() {
        if (floatingVolumeAttached && !touchingVolume && !isStatusBarHidden()) {
            dismissFloatingVolumeOverlayImmediate();
            if (volumeOverlay.getVisibility() != View.VISIBLE) {
                volumeBarExpanded = false;
            }
        }
    }

    private void dismissFloatingVolumeOverlayImmediate() {
        handler.removeCallbacks(reconcileFloatingVolume);
        if (floatingVolumeAnimator != null) {
            floatingVolumeAnimator.cancel();
            floatingVolumeAnimator = null;
        }
        detachFloatingVolumeOverlay();
    }

    private void detachFloatingVolumeOverlay() {
        boolean wasAttached = floatingVolumeAttached || floatingVolumeOverlay.getParent() != null;
        floatingVolumeAttached = false;
        floatingVolumeLp = null;
        floatingVolumeOverlay.setAlpha(0f);
        if (!wasAttached || floatingWindowManager == null) return;
        try {
            floatingWindowManager.removeViewImmediate(floatingVolumeOverlay);
        } catch (Throwable t) {
            try {
                floatingWindowManager.removeView(floatingVolumeOverlay);
            } catch (Throwable ignored) {
            }
        }
    }

    private boolean isStatusBarHidden() {
        if (!attachedToWindow || !isShown() || getWindowVisibility() != View.VISIBLE
                || getWidth() <= 0 || getHeight() <= 0) {
            return true;
        }
        Boolean hostHidden = readHostStatusBarWindowHidden();
        if (hostHidden != null) {
            return hostHidden;
        }
        return lastWindowState != null && lastWindowState.isStatusBarHidden();
    }

    /**
     * Reads OneOS SystemUI's {@code StatusBar.mStatusBarWindowState} from our ancestor
     * {@code PhoneStatusBarView.mBar}. On Android 11, fullscreen apps like CarPlay hide the
     * StatusBar surface via InsetsPolicy while leaving the view attached, so {@code isShown()}
     * stays true while {@code mStatusBarWindowState} transitions to HIDING/HIDDEN (1/2).
     */
    private Boolean readHostStatusBarWindowHidden() {
        if (!hostStatusBarLookupDone) {
            resolveHostStatusBar();
        }
        if (hostStatusBar == null || hostStatusBarWindowStateField == null) {
            return null;
        }
        try {
            return hostStatusBarWindowStateField.getInt(hostStatusBar) != 0;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void resolveHostStatusBar() {
        ViewParent parent = getParent();
        while (parent != null) {
            Class<?> cls = parent.getClass();
            if ("com.android.systemui.statusbar.phone.PhoneStatusBarView".equals(cls.getName())) {
                try {
                    Field barField = findDeclaredField(cls, "mBar");
                    if (barField != null) {
                        barField.setAccessible(true);
                        Object bar = barField.get(parent);
                        if (bar == null) {
                            return;
                        }
                        Field stateField = findDeclaredField(bar.getClass(), "mStatusBarWindowState");
                        if (stateField != null) {
                            stateField.setAccessible(true);
                            hostStatusBar = bar;
                            hostStatusBarWindowStateField = stateField;
                        }
                    }
                } catch (Throwable ignored) {
                }
                hostStatusBarLookupDone = true;
                return;
            }
            parent = parent.getParent();
        }
        if (attachedToWindow) {
            hostStatusBarLookupDone = true;
        }
    }

    private static Field findDeclaredField(Class<?> cls, String name) {
        Class<?> cur = cls;
        while (cur != null) {
            try {
                return cur.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                cur = cur.getSuperclass();
            }
        }
        return null;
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

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (volumeOverlay.getVisibility() == GONE) return;

        // Use the measured slot even when Home reserves it with INVISIBLE.
        boolean anchored = mediaPill.getVisibility() != GONE;
        int center = anchored ? (mediaPill.getLeft() + mediaPill.getRight()) / 2 : getWidth() / 2;
        int start = barRow.getPaddingLeft();
        int end = getWidth() - barRow.getPaddingRight();
        for (int i = 0; i < barRow.getChildCount(); i++) {
            View item = barRow.getChildAt(i);
            if (item == mediaPill || item.getVisibility() != VISIBLE) continue;
            if (item.getRight() <= center) start = Math.max(start, item.getRight() + dp(4));
            else end = Math.min(end, item.getLeft() - dp(4));
        }
        int min = dp(Math.round(230 * currentBarScale));
        int preferred = Math.max(dp(Math.round(420 * currentBarScale)), anchored ? mediaPill.getWidth() : 0);
        // A packed bar still needs a usable slider. Overlapping controls fade out beneath it.
        if (end - start < min) {
            start = barRow.getPaddingLeft();
            end = getWidth() - barRow.getPaddingRight();
            preferred = min;
        }
        int w = Math.min(preferred, end - start);
        int h = anchored ? mediaPill.getHeight() : volumeOverlay.getMeasuredHeight();
        int x = Math.max(start, Math.min(center - w / 2, end - w));
        int y = (getHeight() - h) / 2;
        volumeOverlay.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        volumeOverlay.layout(x, y, x + w, y + h);
        volumeOverlay.updateTransition();
        applyVolumeOverlayFade(volumeOverlay.getAlpha());
    }

    private final class VolumePillLayout extends LinearLayout {
        private final boolean floating;
        private final GestureDetector gestures;
        private final ImageView iconView;
        private final BarIcons.IconDrawable icon;
        private final TextView textView;
        private boolean dragging;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean lightSurface;
        private int pillColor;
        private int foreground;
        private int surfaceColor;
        private float fraction = 0f;

        VolumePillLayout(Context context, boolean floating) {
            super(context);
            this.floating = floating;
            setOrientation(LinearLayout.HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setContentDescription("Громкость мультимедиа");
            setOnLongClickListener(v -> toggleOverlayVolumeMute());

            icon = BarIcons.of(BarIcons.Kind.VOLUME, Color.WHITE);
            iconView = new ImageView(context);
            iconView.setImageDrawable(icon);
            addView(iconView, new LinearLayout.LayoutParams(dp(38), dp(38)));

            addView(new View(context), new LinearLayout.LayoutParams(0, 1, 1f));

            textView = new TextView(context);
            textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
            textView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            textView.setIncludeFontPadding(false);
            textView.setSingleLine(true);
            textView.setGravity(Gravity.END);
            addView(textView, wrapParams());

            if (floating) {
                setPadding(dp(22), dp(8), dp(22), dp(8));
            }

            gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onDown(MotionEvent e) {
                    return true;
                }

                @Override public boolean onSingleTapUp(MotionEvent e) {
                    setVolumeAt(VolumePillLayout.this, e.getX());
                    return true;
                }

                @Override public boolean onScroll(MotionEvent down, MotionEvent e, float dx, float dy) {
                    if (!dragging && Math.abs(dx) <= Math.abs(dy)) return false;
                    dragging = true;
                    setVolumeAt(VolumePillLayout.this, e.getX());
                    return true;
                }

                @Override public void onLongPress(MotionEvent e) {
                    performLongClick();
                }
            });
            gestures.setOnDoubleTapListener(null);
            setWillNotDraw(false);
        }

        void applyMetrics(float scale, int iconSizePx, int padLeft, int padTop, int padRight, int padBottom) {
            textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, Math.max(19f, 22f * scale));
            textView.setMinWidth((int) Math.ceil(textView.getPaint().measureText("100%")));
            resizeSquare(iconView, iconSizePx);
            setPadding(padLeft, padTop, padRight, padBottom);
        }

        void applyVolume(BarIcons.Kind baseKind, boolean muted, boolean loud,
                         String label, String description, float newFraction) {
            if (baseKind == BarIcons.Kind.VOLUME) {
                if (muted) {
                    icon.setKind(BarIcons.Kind.VOLUME_MUTE);
                    icon.setSlashed(false);
                } else {
                    icon.setKind(BarIcons.Kind.VOLUME);
                    icon.setSlashed(false);
                    icon.setSignalState(true, loud ? 2 : 1, false, 0);
                }
            } else {
                icon.setKind(baseKind);
                icon.setSlashed(muted);
                icon.setSignalState(true, 1, false, 0);
            }
            textView.setText(label);
            setContentDescription(description);
            setFraction(newFraction);
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                dragging = false;
                touchingVolume = true;
                showVolumeOverlay();
            }
            if (!touchingVolume) return true;
            gestures.onTouchEvent(event);
            // A second finger must not move the level to the midpoint of the two touches.
            if (action == MotionEvent.ACTION_POINTER_DOWN) action = MotionEvent.ACTION_CANCEL;
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                if (action == MotionEvent.ACTION_CANCEL) cancelCarVolumeSteps();
                else if (dragging) setVolumeAt(VolumePillLayout.this, event.getX());
                touchingVolume = false;
                showVolumeOverlay();
            }
            return true;
        }

        void setThemeColors(boolean light, int pill, int primary, int surface) {
            lightSurface = light;
            pillColor = pill;
            foreground = primary;
            surfaceColor = surface;
            textView.setTextColor(primary);
            icon.setIconColor(primary);
            invalidate();
        }

        void updateTransition() {
            if (floating) return;
            float remaining = mediaPill.getVisibility() == VISIBLE ? 1f - getAlpha() : 0f;
            iconView.setTranslationX((mediaPill.getLeft() - getLeft()) * remaining);
            textView.setTranslationX((mediaPill.getRight() - getRight()) * remaining);
            invalidate();
        }

        float trackStart() {
            return iconView.getRight() + iconView.getTranslationX() + dp(12);
        }

        float trackEnd() {
            return textView.getX() - dp(12);
        }

        void setFraction(float newFraction) {
            float clamped = Math.max(0f, Math.min(1f, newFraction));
            if (this.fraction != clamped) {
                this.fraction = clamped;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (floating) {
                float stroke = Math.max(1f, dp(1));
                float inset = stroke / 2f;
                float radius = Math.min(getHeight() / 2f, dp(Math.max(20, Math.round(24 * currentBarScale))));
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(BarConfig.background(surfaceColor, 3));
                canvas.drawRoundRect(inset, inset, getWidth() - inset, getHeight() - inset, radius, radius, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(stroke);
                paint.setColor(lightSurface ? 0x22000000 : 0x2EFFFFFF);
                canvas.drawRoundRect(inset, inset, getWidth() - inset, getHeight() - inset, radius, radius, paint);
                paint.setStyle(Paint.Style.FILL);
            } else {
                float left = iconView.getTranslationX();
                float right = getWidth() + textView.getTranslationX();
                float radius = mediaPillBg.getCornerRadius();
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.alpha(pillColor) >= 0x40 ? pillColor : surfaceColor);
                canvas.drawRoundRect(left, 0, right, getHeight(), radius, radius, paint);
            }

            float start = trackStart();
            float end = trackEnd();
            if (end <= start) return;
            float y = getHeight() / 2f;
            float r = dp(4);
            paint.setColor((foreground & 0xFFFFFF) | 0x40000000);
            canvas.drawRoundRect(start, y - r, end, y + r, r, r, paint);
            paint.setColor(foreground);
            float x = start + fraction * (end - start);
            canvas.drawRoundRect(start, y - r, x, y + r, r, r, paint);
            canvas.drawCircle(x, y, dp(7), paint);
        }
    }

    private void refreshGps() {
        try {
            ConnectivityHelper.GpsSnapshot gps = ConnectivityHelper.readGpsSnapshot(safeContext);
            gpsIcon.setConnectionState(gps.enabled, gps.hasFix);
            boolean count = config.options.getBoolean(BarOptions.GPS_COUNT) && gps.enabled && gps.hasSatelliteInfo;
            satelliteCount.setVisibility(count ? VISIBLE : GONE);
            if (count) satelliteCount.setText(String.format(Locale.ROOT, "%d/%d", gps.usedSatellites, gps.totalSatellites));
        } catch (Throwable t) {
            satelliteCount.setVisibility(GONE);
            gpsIcon.setConnectionState(false, false);
        }
    }

    private void refreshHotspot() {
        boolean on = ConnectivityHelper.readHotspotState(safeContext).isOn();
        if (!on || !attachedToWindow || !config.topHotspot) {
            stopHotspotClients();
            hotspotIcon.setHotspotState(on, HotspotClients.UNKNOWN);
        } else if (hotspotClients == null) {
            hotspotIcon.setHotspotState(true, HotspotClients.UNKNOWN);
            hotspotClients = new HotspotClients(handler, count -> hotspotIcon.setHotspotState(true, count));
            hotspotClients.start(safeContext);
        }
    }

    private void stopHotspotClients() {
        if (hotspotClients != null) {
            hotspotClients.stop();
            hotspotClients = null;
        }
    }

    private void refreshWifi() {
        try {
            boolean enabled = ConnectivityHelper.isWifiEnabled(safeContext);
            boolean connected = enabled && ConnectivityHelper.isWifiConnected(safeContext);
            wifiIcon.setConnectionState(enabled,
                    connected ? Math.max(1, ConnectivityHelper.getWifiSignalLevel(safeContext)) : 0,
                    connected ? ConnectivityHelper.getLastInternetState() : ConnectivityHelper.InternetState.UNKNOWN);
        } catch (Throwable t) {
            wifiIcon.setConnectionState(false, false);
        }
    }

    private void refreshBluetooth() {
        try {
            boolean enabled = ConnectivityHelper.isBluetoothEnabled();
            boolean connected = enabled && ConnectivityHelper.isPhoneConnected();
            btIcon.setConnectionState(enabled, connected);
        } catch (Throwable t) {
            btIcon.setConnectionState(false, false);
        }
    }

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
                ConnectivityHelper.InternetState net = ConnectivityHelper.getLastInternetState();
                if (config.topWifi) {
                    netGroup.setVisibility(View.GONE);
                } else if (net == ConnectivityHelper.InternetState.LIMITED) {
                    netGroup.setVisibility(View.VISIBLE);
                    netIcon.setSignalState(true, 2, false, 0);
                    netLabelView.setText("Бел. сп.");
                } else if (net == ConnectivityHelper.InternetState.OFFLINE || !hasInternet) {
                    netGroup.setVisibility(View.VISIBLE);
                    netIcon.setSignalState(false, 0, false, 0);
                    netLabelView.setText("Без инета");
                } else {
                    netGroup.setVisibility(View.GONE);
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

    private LinearLayout.LayoutParams wrapParams() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
