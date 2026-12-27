package com.mmwtl.atlaslauncher;

import com.mmwtl.bars.LauncherTrace;
import android.Manifest;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.ActivityOptions;
import android.app.AlertDialog;
import android.app.Dialog;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.util.DisplayMetrics;
import android.util.Log;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.TransitionDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.SystemClock;
import android.provider.Settings;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.text.TextUtils;
import android.hardware.display.DisplayManager;
import android.view.Display;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.VelocityTracker;
import android.view.Window;
import android.view.WindowManager;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.RemoteViews;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.IOException;

public final class HomeActivity extends Activity {
    private static final int SURFACE = Color.argb(220, 9, 26, 47);
    private static final int SURFACE_RAISED = Color.argb(224, 27, 47, 73);
    private static final int ACCENT = Color.rgb(46, 150, 246);
    private static final int EDIT_CORNER_DP = 22;
    private static final int EDIT_BUTTON_DP = 48;
    private static final int EDIT_BUTTON_MARGIN_DP = 6;
    private static final int EDIT_DELETE_COLOR = 0xFFE5534B;
    private static final int TEXT = Color.rgb(250, 252, 255);
    private static final int MUTED = Color.rgb(188, 204, 224);
    private static final int HOST_ID = 240925;
    private static final int CREATE_SHORTCUT = 6;
    private static final int BIND_WIDGET = 1;
    private static final int CONFIGURE_WIDGET = 2;
    private static final int RECONFIGURE_WIDGET = 4;
    private static final int BIND_SOURCE_LIST = 5;
    static final int FUEL_WIDGET_ID = -1;
    private static final int CLOCK_WIDGET_ID = -2;
    static final int DOCK_WIDGET_ID = -3;
    private static final int VOLUME_WIDGET_ID = -4;
    private static final int CONNECTIVITY_WIDGET_ID = -5;
    private static final int TEXT_WIDGET_ID = -6;
    static final int INFO_WIDGET_ID = -7;
    static final int ENGINE_HOURS_WIDGET_ID = -8;
    private static final int SHORTCUT_WIDGET_ID = -9;
    static final int SYSTEM_UI_BARS_WIDGET_ID = -10;
    static final String SHORTCUT_TARGET_PREFIX = "shortcut_target_";
    // Clocks, volume, Wi-Fi/Bluetooth and text may be added again: the n-th copy of a kind gets ID kind - 10 * n.
    static final int BUILT_IN_STEP = 10;
    static final int WIDGET_GRID_STEP_DP = 48;
    // Keep widget sizes and preferences based on the original 96 dp unit.
    static final int WIDGET_SIZE_UNIT_DP = 96;
    // The OneOS climate panel overlays the bottom of HOME; physical pixels, not dp.
    static final int CLIMATE_PANEL_PX = 150;
    // Width of the screen edges where a swipe becomes the OneOS Back gesture; physical pixels, not dp.
    private static final int BACK_SWIPE_EDGE_PX = 50;
    // OneOS flag for white status icons; with neither this nor LIGHT_STATUS_BAR they follow the system day/night mode.
    private static final int DARK_STATUS_BAR = 0x4000;
    static final int MIN_ICON_DP = 40;
    static final int MAX_ICON_DP = 160;
    private static final int DOCK_HINT_DP = 240;
    private static final int DOCK_SIDE_PADDING_DP = 12;
    private static final int WIDGET_PREVIEW_DP = 150;
    static final String PREFS = "home";
    static final String FAVORITES = "favorites";
    static final String WIDGETS = "widgets";
    static final String WIDGET_PADDING_MIGRATED = "widget_padding_migrated";
    static final String WAS_DEFAULT_HOME = "was_default_home";
    private static final long REDIRECT_WARNING_DELAY_MS = 10_000;
    // Passed via AppWidgetManager.updateAppWidgetOptions when a widget is rebound after pm disable-user/enable.
    static final String EXTRA_RESTORED_FROM_ID = "atlas_restored_from_id";
    static final String WIDGET_SIDE_MARGIN = "widget_side_margin";
    // Physical pixels, like CLIMATE_PANEL_PX.
    static final String WIDGET_BOTTOM_MARGIN = "widget_bottom_margin";
    // With this flag the night mode has its own wallpaper settings: the same keys with the NIGHT suffix.
    static final String WALLPAPER_BY_MODE = "wallpaper_by_mode";
    private static final String NIGHT = "_night";
    static final String WALLPAPER = "wallpaper";
    static final String VIDEO_WALLPAPER = "wallpaper_video";
    static final String SLIDESHOW = "wallpaper_slideshow";
    static final String SLIDESHOW_IMAGES = "wallpaper_slideshow_images";
    // Unit 0 changes the wallpaper once per boot; units 1 and 2 every SLIDESHOW_INTERVAL minutes or hours.
    static final String SLIDESHOW_UNIT = "wallpaper_slideshow_unit";
    static final String SLIDESHOW_INTERVAL = "wallpaper_slideshow_interval";
    static final int[] SLIDESHOW_MAX_INTERVAL = {0, 60, 24};
    // File name prefix of the cached wallpaper copy in getFilesDir().
    private static final String WALLPAPER_CACHE = "wallpaper-";
    static final String SLIDESHOW_CHANGED_AT = "wallpaper_slideshow_changed_at";
    static final String SLIDESHOW_BOOT = "wallpaper_slideshow_boot";
    // Index 0 changes the wallpaper once per boot.
    // Slow enough that a change on the visible HOME does not draw the driver's eye.
    private static final long SLIDESHOW_FADE_MS = 3000;
    static final int[] PRESET_WALLPAPERS = {
            R.drawable.wallpaper_car_suv, R.drawable.wallpaper_orange_trails,
            R.drawable.wallpaper_graphite, R.drawable.wallpaper_purple_sky,
            R.drawable.wallpaper_car_sedan, R.drawable.wallpaper_red_carbon,
            R.drawable.wallpaper_blue_trails, R.drawable.wallpaper_teal_glass,
            R.drawable.wallpaper_mountain_road, R.drawable.wallpaper_night_city,
            R.drawable.wallpaper_dark_marble, R.drawable.wallpaper_mountain_sunset,
            R.drawable.wallpaper_day_alpine_lake, R.drawable.wallpaper_day_coast,
            R.drawable.wallpaper_day_hills, R.drawable.wallpaper_day_dunes,
            R.drawable.wallpaper_day_forest_lake, R.drawable.wallpaper_day_lavender,
            R.drawable.wallpaper_day_sports_car, R.drawable.wallpaper_day_mountain_road,
            R.drawable.wallpaper_day_beach, R.drawable.wallpaper_day_glass,
            R.drawable.wallpaper_day_winter_chalet, R.drawable.wallpaper_night_winter_chalet,
            R.drawable.wallpaper_day_christmas_tree, R.drawable.wallpaper_night_christmas_tree
    };
    static final String[] PRESET_NAMES = {"Внедорожник", "Огни дороги", "Графит", "Звёздная ночь",
            "Седан", "Красный карбон", "Синий поток", "Бирюза", "Горная дорога",
            "Ночной город", "Тёмный мрамор", "Горный закат",
            "Альпийское озеро", "Морское побережье", "Зелёные холмы", "Светлые дюны",
            "Лесное озеро", "Лаванда", "Спорткар у моря", "Дорога в горах",
            "Морской берег", "Светлое стекло",
            "Зимнее шале (день)", "Зимнее шале (ночь)",
            "Новогодняя ёлка (день)", "Новогодняя ёлка (ночь)"};
    static final String CLIMATE_PANEL_HIDDEN = "climate_panel_hidden";
    static final String CLUSTER_BRIGHTNESS = "cluster_brightness_follows_screen";
    static final String GESTURES_ENABLED = "gestures_enabled";
    static final String GESTURES_PRIORITY = "gestures_priority";
    static final String GESTURES_TRIGGER = "gestures_trigger";
    // MultiFingerGestures.SCALE_ bits; "gestures_scale" was a boolean in test builds.
    static final String GESTURES_SCALE = "gestures_scale_kinds";
    static final String GESTURES_SCALE_OVERLAY = "gestures_scale_overlay";
    static final String GESTURES_MAP = "gestures_map";
    static final String GESTURES_DIRECT = "gestures_direct";
    private static final String DOCK_VISIBLE = "dock_visible";
    static final String DOCK_WIDGET_MIGRATED = "dock_widget_migrated";
    static final String DOCK_APPS = "dock_apps";
    static final String DOCK_OPACITY = "dock_opacity";
    static final String DRAWER_ICON_SIZE = "drawer_icon_size";
    static final String DOCK_LABELS = "drawer_labels";
    static final String DRAWER_ACTIVITY = "drawer_activity";
    static final String EDIT_DELAY = "edit_long_press_delay";
    // Hold time before editing starts; index 0 is the system long press timeout.
    private static final long[] EDIT_DELAYS_MS = {0, 1000, 2000, 3000};
    static final String HIDE_BY_DOUBLE_TAP = "hide_widgets_double_tap";
    static final String HIDE_BY_PANEL_HOME = "hide_widgets_panel_home";
    static final String SWIPE_UP_ALL_APPS = "swipe_up_all_apps";
    static final String MULTIPLE_PAGES = "multiple_desktop_pages";
    static final String STACK_INDICATORS = "stack_indicators";
    static final String WIDGETS_HIDDEN = "widgets_hidden";
    private static final long PAGE_SNAP_MS = 250;
    private static final float DRAWER_PULL_DIM = 0.44f;
    private static final long DRAWER_PULL_RESET_MS = 180;
    // A widget dragged this close to the side of the grid moves to the next page after a pause.
    private static final int PAGE_EDGE_DP = 56;
    private static final long PAGE_EDGE_DELAY_MS = 500;
    private static final long PAGE_EDGE_REPEAT_MS = 1000;
    // Hold time before a stacked widget starts dragging instead of swiping vertically in edit mode.
    private static final long STACK_DRAG_HOLD_MS = 200;
    private static final long SHORTCUT_MENU_HOLD_MS = 300;
    // Per desktop page: [tint, blur] levels, 0 off, 1 weak, 2 strong; pages past the end have neither.
    static final String PAGE_BACKDROPS = "page_backdrops";
    // The tint is milky in the day mode and dark at night, as the theme of the dock and the built-in widgets.
    private static final int[] DAY_TINT_ALPHAS = {0, 80, 140};
    private static final int[] NIGHT_TINT_ALPHAS = {0, 90, 160};
    // A blurred copy is the wallpaper drawn at 1/scale and blurred with this radius there.
    private static final int WEAK_BLUR_SCALE = 8, WEAK_BLUR_RADIUS = 3;
    private static final int STRONG_BLUR_SCALE = 16, STRONG_BLUR_RADIUS = 4;
    // The OneOS media widget asks Launcher3 to show its source list; Atlas hosts that list itself.
    private static final String MEDIA_WIDGET_PACKAGE = "com.geely.mediawidget";
    private static final ComponentName SOURCE_LIST_PROVIDER = new ComponentName(MEDIA_WIDGET_PACKAGE,
            MEDIA_WIDGET_PACKAGE + ".customwidget.SourceListWidgetProvider");
    static final String SOURCE_LIST_WIDGET = "source_list_widget";
    // QNX hides the boot logo when this service reports boot complete (IDIMKey.notifyBootComplete, code 3).
    private static final ComponentName DIM_KEY_SERVICE = new ComponentName("com.autolink.diminteraction",
            "com.autolink.diminteraction.DIMKeyService");
    // The QNX boot animation acknowledges the report and exits; asked after that, the service resends it every
    // second until it restarts. So HOME asks only while the logo can still be up after a boot.
    private static final long BOOT_LOGO_WINDOW_MS = 120_000;
    // The logo stays over HOME while widgets and the dock fill in; the OEM climate panel usually appears 4-10 s
    // after the first frame of HOME.
    private static final long BOOT_LOGO_HOLD_MS = 5_000;
    // Launcher3 takes about 4 s to start after boot; it starts under the logo, after HOME has drawn.
    private static final long LAUNCHER3_PRELOAD_DELAY_MS = 2_000;
    // Android display 2 is the passenger screen (PSD), which the target cars do not have; Launcher3 opened there
    // stays out of sight. Display 4 shows through transparent parts of the cluster, display 1 on cars with a HUD.
    private static final int HIDDEN_DISPLAY_ID = 2;
    // OneOS enables config_checkWallpaperAtBoot: WindowManagerService delays sys.boot_completed and
    // ACTION_BOOT_COMPLETED by 30 s (BOOT TIMEOUT) until TYPE_WALLPAPER draws on display 0.
    // Holding FLAG_SHOW_WALLPAPER on HOME until sys.boot_completed=1 lets boot finish immediately
    // without keeping the stock live wallpaper running afterwards.
    private static final long BOOT_WALLPAPER_POLL_MS = 500;
    private static final long BOOT_WALLPAPER_MAX_HOLD_MS = 40_000;
    private final List<AppEntry> apps = new ArrayList<>();
    // The catalog activity shows the list HOME last loaded instead of loading it again.
    static List<AppEntry> loadedApps;
    private final List<String> favorites = new ArrayList<>();
    private final List<WidgetPlacement> widgets = new ArrayList<>();
    private final Map<ComponentName, Point> fixedLayouts = new HashMap<>();
    private AppWidgetManager widgetManager;
    private AppWidgetHost widgetHost;
    // The view the host made last: createView registers it before it fetches the widget's views.
    private AppWidgetHostView createdWidgetView;
    private Dialog widgetPicker;
    private FrameLayout rootBackdrop;
    private FrameLayout desktopContent;
    private FrameLayout drawerPullOverlay;
    private View drawerPullScrim;
    private FrameLayout drawerPullSheet;
    private float drawerPullStartY;
    private boolean drawerPullLaunching;
    private int drawerPullToken;
    private final Runnable drawerPullCleanup = () -> {
        if (drawerPullLaunching && !AllAppsActivity.shown) resetDrawerPull(true);
    };
    private boolean standaloneClimateDock;
    private int desktopStatusBarInset;
    private int desktopDockInset;
    private FrameLayout widgetRow;
    private GradientDrawable shortcutDropOutline;
    private int shortcutDragEdge;
    private int renderedGridHeight;
    private int renderedBottomMargin;
    private View dropTarget;
    private LinearLayout widgetControls;
    private Button settingsButton;
    private Button addWidgetButton;
    private ImageView pageBackdropButton;
    private Button doneEditingButton;
    private TextView deleteDropZone;
    private ImageView wallpaperView;
    private ImageView previousWallpaperView;
    private ValueAnimator wallpaperFade;
    private VideoWallpaperView videoWallpaper;
    // Above the wallpaper: its weakly and strongly blurred copies, then the page tint with the scrim.
    private ImageView weakBlurView;
    private ImageView strongBlurView;
    private View scrimView;
    private final List<int[]> pageBackdrops = new ArrayList<>();
    // The page position the backdrop shows, fractional while the pages slide.
    private float backdropPosition;
    private ValueAnimator backdropSlide;
    private DockView favoritePanel;
    private boolean editingWidgets;
    private boolean startupPending;
    private boolean homeVisible;
    private float pressX;
    private float pressY;
    private boolean pressStartedEditing;
    // Desktop pages lie side by side in pageLayer with the current one in view; each holds its widgets at grid
    // coordinates. Hiding the widgets hides all but the pinned ones.
    private final List<FrameLayout> pages = new ArrayList<>();
    private FrameLayout pageLayer;
    private int currentPage;
    private LinearLayout pageIndicator;
    private boolean widgetsHidden;
    private long lastEmptyTap;
    // Home pressed while HOME is already in front returns to the first page, as in Launcher3. A translucent
    // activity above HOME (GLauncher of GInputBridge) only pauses it, so the desktop counts as covered from onPause.
    // The mark is posted: a new intent to the resumed HOME pauses it for a moment within the same message.
    private boolean pausedSinceResume;
    private final Runnable markPaused = () -> pausedSinceResume = true;
    private final Runnable hideIndicator = () -> { if (!editingWidgets) pageIndicator.setVisibility(View.GONE); };
    private PopupWindow sourceListPopup;
    private PopupWindow shortcutActionPopup;
    private int resizingShortcutId;
    // The saved wallpaper on screen, so a change made in settings loads only a new image.
    private String shownWallpaper;
    private String shownVideo;
    private int wallpaperGeneration;
    private int slideshowGeneration;
    private int climateTitleNonce;
    private Point pendingShortcutSlot;
    private int pendingShortcutPage;
    private int pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
    private int pendingStackTargetId = AppWidgetManager.INVALID_APPWIDGET_ID;
    // Icons and labels of every app take long to load right after boot; HOME draws without waiting for them.
    private final ExecutorService appLoader = Executors.newSingleThreadExecutor();
    private final ExecutorService wallpaperLoader = Executors.newSingleThreadExecutor();
    private boolean dimKeyBound;
    private long bootReportedAt;
    private boolean launcher3Preloaded;
    // The service reports boot complete by itself only when com.android.launcher3 starts, otherwise 10 s after
    // its own start; GIB force-stops it after boot, which restarts that wait. So HOME asks once it is drawn.
    private final ServiceConnection dimKeyConnection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder service) {
            if (bootReportedAt != 0 || SystemClock.elapsedRealtime() > BOOT_LOGO_WINDOW_MS) return;
            // A service started by this binding sees the preloaded Launcher3 and reports by itself; a report from
            // HOME as well would be repeated every second once QNX acknowledged the first one.
            if (launcher3Preloaded) return;
            Parcel data = Parcel.obtain();
            Parcel reply = Parcel.obtain();
            try {
                data.writeInterfaceToken("com.autolink.diminteraction.IDIMKey");
                service.transact(3, data, reply, 0);
                reply.readException();
                bootReportedAt = SystemClock.elapsedRealtime();
            } catch (RemoteException | RuntimeException e) {
                Log.w("AtlasLauncher", "Cannot report boot complete to the DIM key service", e);
            } finally {
                data.recycle();
                reply.recycle();
            }
        }

        @Override public void onServiceDisconnected(ComponentName name) {
            // The system reconnects when the service restarts.
        }

        @Override public void onBindingDied(ComponentName name) {
            // A force stop ends the binding for good. QNX acknowledges in a fraction of a second, so ask the
            // restarted service only if the stop came before or right after the report.
            unbindService(this);
            dimKeyBound = false;
            if (bootReportedAt == 0 || SystemClock.elapsedRealtime() - bootReportedAt < 3_000) {
                bootReportedAt = 0;
                bindDimKeyService();
            }
        }
    };
    // The OneOS power service (com.autolink.adapterbinder.IPower) reports every screen brightness level 0-15 to
    // registered callbacks and takes the cluster level on the same scale, like the two sliders in the shade.
    private static final String POWER_PACKAGE = "com.autolink.powerservice";
    private static final String POWER = "com.autolink.adapterbinder.IPower";
    private static final String POWER_CALLBACK = "com.autolink.adapterbinder.IPowerCallback";
    private static final int POWER_REGISTER = 1;
    private static final int POWER_UNREGISTER = 2;
    private static final int POWER_GET_SCREEN = 4;
    private static final int POWER_SET_CLUSTER = 5;
    private IBinder powerService;
    private boolean powerBound;
    private OneOsLauncherService oneOsLauncher;
    private boolean bootWallpaperHeld;
    private long bootWallpaperDeadline;
    private final Runnable bootWallpaperCheck = new Runnable() {
        @Override public void run() {
            if (!bootWallpaperHeld || isDestroyed()) return;
            boolean completed = isBootCompleted();
            if (completed || SystemClock.elapsedRealtime() >= bootWallpaperDeadline) {
                releaseBootWallpaperHold(completed);
                return;
            }
            wallpaperView.postDelayed(this, BOOT_WALLPAPER_POLL_MS);
        }
    };
    private final android.os.Handler traceHandler = new android.os.Handler(android.os.Looper.getMainLooper());

    private void scheduleBootTrace() {
        traceHandler.removeCallbacksAndMessages(null);
        if (!LauncherTrace.enabled) return;
        for (int seconds : new int[]{0, 15, 30, 60, 120}) {
            traceHandler.postDelayed(() -> appLoader.execute(() ->
                    BootDiagnostics.snapshot(getApplicationContext(), "HOME+" + seconds + "s")), seconds * 1000L);
        }
    }

    private final BroadcastReceiver wakeReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (!Intent.ACTION_SCREEN_ON.equals(intent.getAction())) return;
            LauncherTrace.event("screen on");
            if (LauncherTrace.enabled) appLoader.execute(() -> BootDiagnostics.snapshot(getApplicationContext(), "wake"));
            if (oneOsLauncher != null) oneOsLauncher.onWake();
            refreshPlacedWidgets();
        }
    };

    private void refreshPlacedWidgets() {
        int[] ids = WidgetPlacement.externalIds(widgets);
        if (ids.length == 0) return;
        appLoader.execute(() -> {
            for (int id : ids) {
                if (Thread.currentThread().isInterrupted()) return;
                try {
                    if (widgetManager.getAppWidgetInfo(id) == null) continue;
                    // G636 merges the options and notifies the provider even for an empty delta.
                    // Only the system can send APPWIDGET_UPDATE to another package.
                    widgetManager.updateAppWidgetOptions(id, Bundle.EMPTY);
                    LauncherTrace.event("widget options sent id=" + id);
                } catch (RuntimeException e) {
                    Log.w("AtlasLauncher", "Cannot refresh widget " + id, e);
                }
            }
        });
    }

    private final Binder powerCallback = new Binder() {
        { attachInterface(null, POWER_CALLBACK); }

        @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            // Call 1 reports the screen level; calls 2-6 report day/night, the cluster and the passenger display.
            if (code < FIRST_CALL_TRANSACTION || code > 6) return super.onTransact(code, data, reply, flags);
            data.enforceInterface(POWER_CALLBACK);
            if (code == 1) {
                int level = data.readInt();
                runOnUiThread(() -> setClusterBrightness(level));
            }
            reply.writeNoException();
            return true;
        }
    };
    private final ServiceConnection powerConnection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder service) {
            powerService = service;
            try {
                callPower(POWER_REGISTER, powerCallback);
                setClusterBrightness(callPower(POWER_GET_SCREEN, null));
            } catch (RemoteException | RuntimeException e) {
                Log.w("AtlasLauncher", "Cannot follow the screen brightness", e);
            }
        }

        @Override public void onServiceDisconnected(ComponentName name) {
            // The system reconnects when the service restarts; the new instance needs the callback again.
            powerService = null;
        }

        @Override public void onBindingDied(ComponentName name) {
            unbindService(this);
            powerBound = false;
            powerService = null;
            applyClusterBrightness();
        }
    };
    private LinearLayout recoveryBanner;
    private boolean homeWarningDismissed;
    private long redirectWarningAt;
    private final Runnable refreshRecoveryBanner = this::updateRecoveryBanner;
    private final Runnable renderWidgets = this::showWidgets;
    private final Runnable slideshowStep = () -> advanceSlideshow(true);
    private final Runnable editByPress = this::startEditingByPress;
    // Settings only write the prefs; HOME applies each change, also while it is hidden under them.
    private final SharedPreferences.OnSharedPreferenceChangeListener prefsListener = (prefs, key) -> {
        if (key == null) return;
        if (LauncherTrace.LOG.equals(key)) {
            LauncherTrace.enabled = prefs.getBoolean(key, false);
            scheduleBootTrace();
        }
        // Settings of the second and later built-in widgets of a kind end with the widget ID.
        switch (BuiltInWidgets.baseKey(key)) {
            case WALLPAPER_BY_MODE: switchWallpaperMode(); break;
            // The theme is set on the resources when the activity starts.
            case ThemeMode.KEY:
            case AtlasTheme.KEY_COLOR_THEME:
            case AtlasTheme.KEY_SEPARATE_DAY_NIGHT:
            case AtlasTheme.KEY_COLOR_THEME_DAY:
            case AtlasTheme.KEY_COLOR_THEME_NIGHT:
            case AtlasTheme.KEY_CUSTOM_THEMES:
            case AtlasTheme.KEY_WIDGET_OPACITY:
            case AtlasTheme.KEY_WIDGET_OPACITY_DAY:
            case AtlasTheme.KEY_WIDGET_OPACITY_NIGHT:
                recreate();
                break;
            // An import replaced the desktop too; HOME starts over from the prefs, as after a reboot.
            case SettingsBackup.IMPORTED: recreate(); break;
            case VIDEO_WALLPAPER: case WALLPAPER: case VIDEO_WALLPAPER + NIGHT: case WALLPAPER + NIGHT:
                showChangedWallpaper();
                scheduleSlideshow();
                break;
            case SLIDESHOW: case SLIDESHOW_IMAGES: case SLIDESHOW + NIGHT: case SLIDESHOW_IMAGES + NIGHT:
            case SLIDESHOW_UNIT: case SLIDESHOW_INTERVAL:
                scheduleSlideshow();
                break;
            case WIDGET_SIDE_MARGIN: case WIDGET_BOTTOM_MARGIN: applyWidgetMargins(); break;
            case PAGE_BACKDROPS:
                loadPageBackdrops();
                updateBlur();
                showBackdrop(backdropPosition);
                updateStatusBarIcons();
                break;
            case MULTIPLE_PAGES:
                currentPage = 0;
                scheduleShowWidgets();
                break;
            case STACK_INDICATORS:
                if (!editingWidgets) scheduleShowWidgets();
                break;
            case SystemUiBarsConfig.AUTO_INSET:
            case SystemUiBarsConfig.BOTTOM_HEIGHT_DP:
                desktopContent.requestApplyInsets();
                break;
            case CLIMATE_PANEL_HIDDEN:
                applyClimatePanel();
                applyDesktopContentHeight(prefs.getBoolean(CLIMATE_PANEL_HIDDEN, false));
                widgetRow.requestApplyInsets();
                break;
            case CLUSTER_BRIGHTNESS: applyClusterBrightness(); break;
            case StockHomeRedirectService.ENABLED: case StockHomeRedirectService.ALL_APPS_ENABLED:
                updateRecoveryBanner(); break;
            case HIDE_BY_DOUBLE_TAP: case HIDE_BY_PANEL_HOME:
                if (widgetsHidden && !prefs.getBoolean(HIDE_BY_DOUBLE_TAP, false)
                        && !prefs.getBoolean(HIDE_BY_PANEL_HOME, false)) setWidgetsHidden(false);
                // The pin buttons are shown only while hiding is enabled.
                if (editingWidgets) scheduleShowWidgets();
                break;
            case GESTURES_ENABLED: case GESTURES_PRIORITY: case GESTURES_TRIGGER: case GESTURES_SCALE:
            case GESTURES_SCALE_OVERLAY: case GESTURES_MAP: applyGestures(); break;
            case TelemetryHub.KEY_CAR_DIRECT: case GESTURES_DIRECT:
                TelemetryHub.get(this).onSettingsChanged();
                applyGestures();
                break;
            case FAVORITES: loadFavorites(prefs); showFavorites(); break;
            case DOCK_LABELS: case DOCK_APPS: case DRAWER_ICON_SIZE: scheduleShowWidgets(); break;
            case DOCK_OPACITY: updateDock(); break;
            case BuiltInWidgets.VOLUME_MUTE: case BuiltInWidgets.VOLUME_ICONS: case BuiltInWidgets.VOLUME_JOINED:
            case BuiltInWidgets.VOLUME_OPACITY:
                updateDesktopVolume(); break;
            case BuiltInWidgets.CONNECTIVITY_WIFI: case BuiltInWidgets.CONNECTIVITY_BLUETOOTH:
            case BuiltInWidgets.CONNECTIVITY_HOTSPOT: case BuiltInWidgets.CONNECTIVITY_GPS:
            case BuiltInWidgets.CONNECTIVITY_STYLE: case BuiltInWidgets.CONNECTIVITY_OPACITY:
                updateDesktopConnectivity(); break;
            case BuiltInWidgets.TEXT_CONTENT: case BuiltInWidgets.TEXT_FONT: case BuiltInWidgets.TEXT_WEIGHT:
            case BuiltInWidgets.TEXT_SIZE: case BuiltInWidgets.TEXT_COLOR_DAY: case BuiltInWidgets.TEXT_COLOR_NIGHT:
            case BuiltInWidgets.TEXT_OPACITY:
                updateDesktopBuiltIns(TEXT_WIDGET_ID); break;
            default:
                String base = BuiltInWidgets.baseKey(key);
                if (base.startsWith("clock_")) {
                    updateDesktopClock();
                } else if (InfoWidgets.isInfoPrefKey(base)) {
                    updateDesktopBuiltIns(INFO_WIDGET_ID);
                    syncTelemetryDemand();
                } else if (InfoWidgets.isEngineHoursPrefKey(base)) {
                    updateDesktopBuiltIns(ENGINE_HOURS_WIDGET_ID);
                } else if (FuelWidget.isFuelPrefKey(base)) {
                    updateDesktopBuiltIns(FUEL_WIDGET_ID);
                } else if (EngineHoursTracker.KEY_BG_ENABLED.equals(key)) {
                    EngineHoursService.sync(this);
                } else if (key.startsWith(SHORTCUT_TARGET_PREFIX)) {
                    applyShortcutTargetChange(prefs, key);
                } else if (DesktopShortcuts.isShortcutPrefKey(key)) {
                    updateDesktopBuiltIns(SHORTCUT_WIDGET_ID);
                } else if (key.startsWith("telemetry_")) {
                    TelemetryHub.get(this).onSettingsChanged();
                    if (TelemetryHub.KEY_ADB_ENABLED.equals(key)) {
                        EngineHoursService.sync(this);
                        updateDesktopBuiltIns(ENGINE_HOURS_WIDGET_ID);
                    }
                }
                break;
        }
    };
    private EngineHoursDialog engineHoursDialog;
    private FuelDetailsDialog fuelDetailsDialog;
    private TelemetryHub.Snapshot latestTelemetry;
    private SystemUiBarsController.Snapshot latestSystemUiBars;
    private final SystemUiBarsController.Listener systemUiBarsListener = snapshot -> {
        boolean activeChanged = latestSystemUiBars != null && latestSystemUiBars.customActive != snapshot.customActive;
        boolean offChanged = latestSystemUiBars != null
                && (latestSystemUiBars.state == SystemUiBarsController.State.OFF)
                != (snapshot.state == SystemUiBarsController.State.OFF);
        latestSystemUiBars = snapshot;
        if (activeChanged) updateRecoveryBanner();
        if (activeChanged || offChanged) desktopContent.requestApplyInsets();
        updateDesktopBuiltIns(SYSTEM_UI_BARS_WIDGET_ID);
    };
    private final TelemetryHub.Listener telemetryListener = snapshot -> {
        TelemetryHub.Snapshot previous = latestTelemetry;
        latestTelemetry = snapshot;
        if (engineHoursDialog != null) engineHoursDialog.update(snapshot);
        if (fuelDetailsDialog != null) fuelDetailsDialog.update(snapshot);
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        for (WidgetPlacement placement : widgets) {
            if (isBuiltIn(placement.id, INFO_WIDGET_ID)) {
                if (!InfoWidgets.infoChanged(prefs, placement.id, previous, snapshot)) continue;
            } else if (isBuiltIn(placement.id, ENGINE_HOURS_WIDGET_ID)) {
                if (!InfoWidgets.engineHoursChanged(previous, snapshot, placement.width)) continue;
            } else if (isBuiltIn(placement.id, FUEL_WIDGET_ID)) {
                if (!FuelWidget.changed(previous, snapshot)) continue;
            } else continue;
            View view = widgetRow.findViewWithTag(placement.id);
            if (view != null) updateBuiltIn(view, placement);
        }
    };
    private final BroadcastReceiver packageReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            fixedLayouts.clear();
            loadApps();
            String action = intent == null ? null : intent.getAction();
            String changedPkg = intent != null && intent.getData() != null
                    ? intent.getData().getSchemeSpecificPart() : null;
            // Rebuild widgets when an uninstalled/disabled/re-enabled package affects a placed widget.
            if ((Intent.ACTION_PACKAGE_REMOVED.equals(action)
                    && !intent.getBooleanExtra(Intent.EXTRA_REPLACING, false))
                    || ((Intent.ACTION_PACKAGE_CHANGED.equals(action)
                            || Intent.ACTION_PACKAGE_ADDED.equals(action))
                            && affectsExternalWidgets(changedPkg))) {
                scheduleShowWidgets();
            }
        }
    };

    // Keeps the mute button in sync when hardware keys or the system change the volume.
    private final BroadcastReceiver volumeReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            for (WidgetPlacement placement : widgets) {
                View view = isBuiltIn(placement.id, VOLUME_WIDGET_ID) ? widgetRow.findViewWithTag(placement.id) : null;
                if (view != null) BuiltInWidgets.updateVolumeMute(HomeActivity.this, view);
            }
        }
    };

    private boolean locationTracking;
    private boolean gpsProviderTracking;
    private boolean networkCallbackRegistered;
    private final Runnable gpsFixTimeout = this::updateDesktopConnectivity;
    private Network wifiNetwork;
    private CompletableFuture<WifiAccess> wifiProbe;
    private long nextWifiProbe;
    private final Runnable wifiRefresh = this::syncWifiProbe;
    private final ConnectivityManager.NetworkCallback wifiNetworkCallback = new ConnectivityManager.NetworkCallback() {
        @Override public void onAvailable(Network network) {
            setWifiNetwork(network);
        }

        @Override public void onLost(Network network) {
            if (network.equals(wifiNetwork)) setWifiNetwork(null);
        }
    };

    private void setWifiNetwork(Network network) {
        wifiNetwork = network;
        wifiProbe = null;
        nextWifiProbe = 0;
        BuiltInWidgets.wifiAccess = WifiAccess.UNKNOWN;
        updateDesktopConnectivity();
    }

    private final LocationListener gpsLocationListener = new LocationListener() {
        @Override public void onLocationChanged(Location location) {
            boolean changed = BuiltInWidgets.recordLocation(location);
            scheduleGpsFixTimeout();
            if (changed) updateDesktopConnectivity();
        }
        @Override public void onStatusChanged(String provider, int status, Bundle extras) { }
        @Override public void onProviderEnabled(String provider) { }
        @Override public void onProviderDisabled(String provider) {
            if (LocationManager.GPS_PROVIDER.equals(provider)) {
                BuiltInWidgets.clearGpsFix();
                updateDesktopConnectivity();
            }
        }
    };

    private final BroadcastReceiver connectivityReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            updateDesktopConnectivity();
        }
    };

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(ThemeMode.apply(base));
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        startDimService();
        applyGestures();
        applyClusterBrightness();
        startupPending = true;
        widgetManager = AppWidgetManager.getInstance(this);
        widgetHost = new AppWidgetHost(this, HOST_ID) {
            @Override protected AppWidgetHostView onCreateView(Context context, int id, AppWidgetProviderInfo info) {
                createdWidgetView = new FittedWidgetView(context);
                return createdWidgetView;
            }
        };
        if (state != null) {
            pendingShortcutSlot = state.getParcelable("shortcutSlot");
            pendingShortcutPage = state.getInt("shortcutPage");
            editingWidgets = state.getBoolean("editingWidgets");
            pendingWidgetId = state.getInt("pendingWidgetId", AppWidgetManager.INVALID_APPWIDGET_ID);
            pendingStackTargetId = state.getInt("pendingStackTargetId", AppWidgetManager.INVALID_APPWIDGET_ID);
            currentPage = state.getInt("page");
        }
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        boolean hadLayout = prefs.contains(WIDGETS);
        loadSavedState();
        multiplePagesEnabled(this);
        widgetsHidden = prefs.getBoolean(WIDGETS_HIDDEN, false)
                && (prefs.getBoolean(HIDE_BY_DOUBLE_TAP, false) || prefs.getBoolean(HIDE_BY_PANEL_HOME, false));
        SharedPreferences bootPrefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        LauncherTrace.enabled = bootPrefs.getBoolean(LauncherTrace.LOG, false);
        scheduleBootTrace();
        SystemUiBarsController.get(this).configureTraceTags();
        holdWallpaperUntilBootCompleted();
        boolean emulate = SystemUiBarsConfig.emulateBinder(bootPrefs, SystemUiBarsController.get(this).snapshot().pinned);
        LauncherTrace.event("HOME create emulate=" + emulate + " forceLauncher3="
                + bootPrefs.getBoolean(SystemUiBarsConfig.FORCE_LAUNCHER3, false));
        if (emulate) {
            oneOsLauncher = new OneOsLauncherService(this);
            oneOsLauncher.setState(false, !widgetsHidden, currentPage);
            oneOsLauncher.start();
        }
        int sourceListId = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getInt(SOURCE_LIST_WIDGET, AppWidgetManager.INVALID_APPWIDGET_ID);
        // Power loss during binding or configuration leaves bound IDs that no placement owns.
        if (hadLayout && !layoutUnreadable && !HomeSnapshots.recovered && !HomeSnapshots.paused()) {
            for (int id : widgetHost.getAppWidgetIds())
                if (id != pendingWidgetId && id != sourceListId && widgets.stream().noneMatch(placement -> placement.id == id))
                    widgetHost.deleteAppWidgetId(id);
        }
        loadApps();
        IntentFilter packages = new IntentFilter();
        packages.addAction(Intent.ACTION_PACKAGE_ADDED);
        packages.addAction(Intent.ACTION_PACKAGE_REMOVED);
        packages.addAction(Intent.ACTION_PACKAGE_CHANGED);
        packages.addDataScheme("package");
        registerReceiver(packageReceiver, packages);
        registerReceiver(wakeReceiver, new IntentFilter(Intent.ACTION_SCREEN_ON));
        IntentFilter volume = new IntentFilter("android.media.VOLUME_CHANGED_ACTION");
        volume.addAction("android.media.STREAM_MUTE_CHANGED_ACTION");
        registerReceiver(volumeReceiver, volume);
        IntentFilter connectivity = new IntentFilter(WifiManager.WIFI_STATE_CHANGED_ACTION);
        connectivity.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        connectivity.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        connectivity.addAction(BuiltInWidgets.WIFI_AP_STATE_CHANGED);
        connectivity.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
        connectivity.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        connectivity.addAction(LocationManager.PROVIDERS_CHANGED_ACTION);
        connectivity.addAction(LocationManager.MODE_CHANGED_ACTION);
        registerReceiver(connectivityReceiver, connectivity);
        registerWifiNetworkCallback();
        SystemUiBarsController barsController = SystemUiBarsController.get(this);
        latestSystemUiBars = barsController.snapshot();
        buildHome();
        if (bootWallpaperHeld) wallpaperView.postDelayed(bootWallpaperCheck, BOOT_WALLPAPER_POLL_MS);
        TelemetryHub telemetryHub = TelemetryHub.get(this);
        telemetryHub.addListener(telemetryListener);
        latestTelemetry = telemetryHub.snapshot();
        barsController.addListener(systemUiBarsListener);
        latestSystemUiBars = barsController.snapshot();
        barsController.checkRedirectOnStartup(prefs);
        barsController.maybeAutoEnableOnStartup();
        EngineHoursService.sync(this);
        getSharedPreferences(PREFS, MODE_PRIVATE).registerOnSharedPreferenceChangeListener(prefsListener);
        StockHomeRedirectService.onConnected = refreshRecoveryBanner;
        if (state == null && getIntent().getBooleanExtra(StockHomeRedirectService.EXTRA_OPEN_ALL_APPS, false))
            AllAppsActivity.open(this);
    }

    // Only stock Launcher3 starts the DIM service; without it the cluster gets no media/phone info after boot.
    private void startDimService() {
        try {
            startService(new Intent().setComponent(
                    new ComponentName("com.geely.dimservice", "com.geely.dimservice.service.DimService")));
        } catch (SecurityException | IllegalStateException e) {
            Log.w("AtlasLauncher", "Cannot start DIM service", e);
        }
    }

    private void holdWallpaperUntilBootCompleted() {
        if (isBootCompleted()) return;
        bootWallpaperHeld = true;
        bootWallpaperDeadline = SystemClock.elapsedRealtime() + BOOT_WALLPAPER_MAX_HOLD_MS;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
        LauncherTrace.event("boot wallpaper hold enabled");
    }

    private void releaseBootWallpaperHold(boolean completed) {
        if (!bootWallpaperHeld) return;
        bootWallpaperHeld = false;
        if (wallpaperView != null) wallpaperView.removeCallbacks(bootWallpaperCheck);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
        LauncherTrace.event("boot wallpaper hold released bootCompleted=" + completed);
    }

    @SuppressLint("PrivateApi")
    static String bootCompletedProperty() {
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            Object value = sp.getMethod("get", String.class, String.class)
                    .invoke(null, "sys.boot_completed", "");
            return String.valueOf(value);
        } catch (Throwable ignored) {
            return "unknown";
        }
    }

    static boolean isBootCompleted() {
        String value = bootCompletedProperty();
        return "unknown".equals(value) || "1".equals(value);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putParcelable("shortcutSlot", pendingShortcutSlot);
        state.putInt("shortcutPage", pendingShortcutPage);
        state.putBoolean("editingWidgets", editingWidgets);
        // Only a newly allocated widget belongs to the add/cancel lifecycle.
        state.putInt("pendingWidgetId", pendingWidgetId);
        state.putInt("pendingStackTargetId", pendingStackTargetId);
        state.putInt("page", currentPage);
    }

    @Override public void onStart() {
        super.onStart();
        homeVisible = true;
        setWallpaperPlaying(true);
        // HOME is not drawn yet, so a due slideshow change here is never seen.
        if (slideshowDelay() == 0) advanceSlideshow(false);
        else scheduleSlideshow();
        widgetHost.startListening();
    }

    @Override public void onResume() {
        super.onResume();
        HomeSnapshots.offerRecovery(this);
        wallpaperView.removeCallbacks(markPaused);
        pausedSinceResume = false;
        // The system 12/24-hour setting may have changed while HOME was in the background.
        updateDesktopClock();
        // Location access, which the network name needs, may have been granted or switched meanwhile.
        updateDesktopConnectivity();
        syncTelemetryDemand();
        syncSystemUiBarsStatus();
        SystemUiBarsConfig.notifyHomeVisible(this, true);
        if (oneOsLauncher != null) oneOsLauncher.setState(true, !widgetsHidden, currentPage);
        applyClimatePanel();
        updateRecoveryBanner();
        // Like Launcher3: OneOS LifeControlService starts its last boot stage (hvac, settings, gesture and
        // other OEM services, night mode) only on this broadcast from the first resume of HOME.
        if (startupPending) {
            refreshPlacedWidgets();
            LauncherTrace.event("HOME resume, sending launcher3.startup");
            sendBroadcast(new Intent("com.android.launcher3.startup"));
            // Posted before the window is attached, the delays count from the first frame.
            boolean forceLauncher3 = getSharedPreferences(PREFS, MODE_PRIVATE)
                    .getBoolean(SystemUiBarsConfig.FORCE_LAUNCHER3, false);
            getWindow().getDecorView().postDelayed(this::preloadLauncher3,
                    forceLauncher3 ? 0 : LAUNCHER3_PRELOAD_DELAY_MS);
            getWindow().getDecorView().postDelayed(this::bindDimKeyService, BOOT_LOGO_HOLD_MS);
        }
        startupPending = false;
    }

    private void preloadLauncher3() {
        if (isDestroyed() || SystemClock.elapsedRealtime() > BOOT_LOGO_WINDOW_MS) return;
        // The climate panel Home click starts Launcher3; a Launcher3 activity created for the first time shows on
        // screen before AtlasLauncher returns. So Launcher3 is opened once on a display nobody sees: later clicks
        // bring its task to front there, and the redirect service returns AtlasLauncher when its window appears.
        // The DIM key service does not see Launcher3 start there, only once the service itself starts; if GIB stopped
        // it, binding from HOME restarts it, otherwise its own fallback timer reports.
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (!prefs.getBoolean(SystemUiBarsConfig.FORCE_LAUNCHER3, false)) {
            if (latestSystemUiBars.customActive || prefs.getBoolean(SystemUiBarsConfig.AUTO_ENABLE, false)
                    || !prefs.getBoolean(StockHomeRedirectService.ENABLED, false)
                    || !StockHomeRedirectService.isActive(this)) return;
        }
        if (getSystemService(DisplayManager.class).getDisplay(HIDDEN_DISPLAY_ID) == null) {
            LauncherTrace.event("Launcher3 display missing");
            return;
        }
        try {
            startActivity(new Intent(Intent.ACTION_MAIN).setClassName("com.android.launcher3", "com.android.launcher3.Launcher")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    ActivityOptions.makeBasic().setLaunchDisplayId(HIDDEN_DISPLAY_ID).toBundle());
            LauncherTrace.event("Launcher3 start requested on display " + HIDDEN_DISPLAY_ID);
            launcher3Preloaded = true;
        } catch (ActivityNotFoundException | SecurityException e) {
            LauncherTrace.event("Launcher3 start failed " + e.getClass().getSimpleName());
            Log.w("AtlasLauncher", "Cannot open Launcher3 under the boot logo", e);
        }
    }

    private void bindDimKeyService() {
        if (isDestroyed() || SystemClock.elapsedRealtime() > BOOT_LOGO_WINDOW_MS) return;
        try {
            bindService(new Intent().setComponent(DIM_KEY_SERVICE), dimKeyConnection, BIND_AUTO_CREATE);
            dimKeyBound = true;
        } catch (SecurityException e) {
            Log.w("AtlasLauncher", "Cannot bind the DIM key service", e);
        }
    }

    // Night mode switches with the lights and once more after boot, when OneOS applies the mode deferred until
    // the HOME startup broadcast. The dock and the built-in widgets take their day or night colors on rebuild.
    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        int theme = ThemeMode.get(this);
        if (theme != ThemeMode.AUTO) {
            // Android rebases the resources on the new system mode and drops the fixed night qualifier, so the
            // next rebuild would take the system colors. Starting again puts the fixed theme back.
            boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
            if (night != (theme == ThemeMode.NIGHT)) recreate();
            return;
        }
        switchWallpaperMode();
        loadApps();
        showWidgets();
        updateRecoveryBanner();
        ThemeProvider.notifyChanged(this);
        // The page tint has changed between milky and dark.
        updateStatusBarIcons();
        // The open widget list is drawn in the old mode's colors; open it again in the new ones.
        if (widgetPicker != null) {
            widgetPicker.dismiss();
            chooseWidget();
        }
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        resetDrawerPull(false);
        applyClimatePanel();
        // Home returns to a clean desktop, like the stock launcher; the settings above HOME close with its task.
        boolean onMainPage = currentPage == 0;
        if (editingWidgets) setEditingWidgets(false);
        if (AllAppsActivity.draggedShortcut != null) return;
        boolean homePress = intent.getBooleanExtra(StockHomeRedirectService.EXTRA_PANEL_HOME, false)
                || Intent.ACTION_MAIN.equals(intent.getAction());
        if (intent.getBooleanExtra(StockHomeRedirectService.EXTRA_OPEN_ALL_APPS, false)) AllAppsActivity.open(this);
        else if (homePress && getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(HIDE_BY_PANEL_HOME, false)) {
            // As in Launcher3: first return to the main desktop with its widgets, then toggle them on another press.
            boolean popup = sourceListPopup != null && sourceListPopup.isShowing();
            boolean hidden = !pausedSinceResume && onMainPage && !AllAppsActivity.shown && !widgetsHidden;
            if (popup) sourceListPopup.dismiss();
            if (hidden != widgetsHidden) setWidgetsHidden(hidden);
            snapToPage(0);
        } else if (!pausedSinceResume) {
            // The widgets may have been hidden to look through the pages; Home brings back the whole main desktop.
            if (!onMainPage && widgetsHidden) setWidgetsHidden(false);
            snapToPage(0);
        }
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            applyClimatePanel();
            if (!drawerPullLaunching) restorePageLayer(true);
        } else if (drawerPullLaunching && drawerPullOverlay != null) {
            // The All Apps activity has taken focus over HOME; drop the preview overlay so its dim does not double.
            drawerPullOverlay.removeCallbacks(drawerPullCleanup);
            drawerPullOverlay.setVisibility(View.GONE);
            drawerPullLaunching = false;
        }
    }

    @Override public void onPause() {
        SystemUiBarsConfig.notifyHomeVisible(this, false);
        if (oneOsLauncher != null) oneOsLauncher.setHomeVisible(false);
        stopLocationTracking();
        wallpaperView.removeCallbacks(wifiRefresh);
        wallpaperView.post(markPaused);
        super.onPause();
    }

    @Override public void onStop() {
        resetDrawerPull(false);
        if (sourceListPopup != null) sourceListPopup.dismiss();
        dismissShortcutActionPopup();
        if (engineHoursDialog != null) engineHoursDialog.dismiss();
        if (fuelDetailsDialog != null) fuelDetailsDialog.dismiss();
        widgetHost.stopListening();
        homeVisible = false;
        TelemetryHub.get(this).setDesktopVisible(false, 0);
        setWallpaperPlaying(false);
        super.onStop();
    }

    @Override protected void onDestroy() {
        TelemetryHub.get(this).removeListener(telemetryListener);
        SystemUiBarsController.get(this).removeListener(systemUiBarsListener);
        StockHomeRedirectService.onConnected = null;
        recoveryBanner.removeCallbacks(refreshRecoveryBanner);
        wallpaperGeneration++;
        setWallpaperPlaying(false);
        wallpaperView.removeCallbacks(slideshowStep);
        wallpaperView.removeCallbacks(bootWallpaperCheck);
        traceHandler.removeCallbacksAndMessages(null);
        appLoader.shutdownNow();
        wallpaperLoader.shutdownNow();
        if (oneOsLauncher != null) oneOsLauncher.stop();
        if (dimKeyBound) unbindService(dimKeyConnection);
        if (powerBound) releasePowerService();
        stopLocationTracking();
        unregisterWifiNetworkCallback();
        unregisterReceiver(wakeReceiver);
        unregisterReceiver(packageReceiver);
        unregisterReceiver(volumeReceiver);
        unregisterReceiver(connectivityReceiver);
        getSharedPreferences(PREFS, MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(prefsListener);
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        // Keep the HOME surface open; dialogs handle Back in their own windows.
        // Back also stays in edit mode: the OneOS edge swipe injects Back on every
        // non-Launcher3 app, so a swipe from the screen edge would end editing.
    }

    private boolean hasStandaloneClimateDock() {
        try {
            getPackageManager().getApplicationInfo(StockHomeRedirectService.DOCKBAR_PACKAGE,
                    PackageManager.MATCH_SYSTEM_ONLY);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private void buildHome() {
        standaloneClimateDock = Build.VERSION.SDK_INT == Build.VERSION_CODES.R && hasStandaloneClimateDock();
        // The standalone dock on FX11 2026 needs an explicit height to draw wallpaper behind it.
        // Keep MATCH_PARENT by default so OneOS recognizes Home as fullscreen on focus changes.
        if (standaloneClimateDock) {
            Point display = new Point();
            getWindowManager().getDefaultDisplay().getRealSize(display);
            WindowManager.LayoutParams window = getWindow().getAttributes();
            window.flags |= WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
            window.height = display.y;
            window.gravity = Gravity.TOP | Gravity.START;
            getWindow().setAttributes(window);
        }
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) getWindow().setNavigationBarContrastEnforced(false);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        FrameLayout backdrop = rootBackdrop = new FrameLayout(this);
        wallpaperView = new ImageView(this);
        wallpaperView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        videoWallpaper = new VideoWallpaperView(this, wallpaperLoader, () -> {
            wallpaperView.setImageDrawable(null);
        }, () -> {
            wallpaperView.setImageResource(R.drawable.coastal_twilight);
            Toast.makeText(this, "Не удалось воспроизвести видео. Выберите другой файл.", Toast.LENGTH_LONG).show();
        });
        backdrop.addView(videoWallpaper, new FrameLayout.LayoutParams(-1, -1));
        previousWallpaperView = new ImageView(this);
        previousWallpaperView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        backdrop.addView(previousWallpaperView, new FrameLayout.LayoutParams(-1, -1));
        wallpaperView.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
                updateBlur();
                updateStatusBarIcons();
            }
        });
        // At boot HOME may be laid out before the status bar window exists: its height arrives later as an inset.
        wallpaperView.setOnApplyWindowInsetsListener((v, insets) -> {
            updateStatusBarIcons();
            return insets;
        });
        backdrop.addView(wallpaperView, new FrameLayout.LayoutParams(-1, -1));
        weakBlurView = new ImageView(this);
        weakBlurView.setScaleType(ImageView.ScaleType.FIT_XY);
        backdrop.addView(weakBlurView, new FrameLayout.LayoutParams(-1, -1));
        strongBlurView = new ImageView(this);
        strongBlurView.setScaleType(ImageView.ScaleType.FIT_XY);
        backdrop.addView(strongBlurView, new FrameLayout.LayoutParams(-1, -1));
        scrimView = new View(this);
        backdrop.addView(scrimView, new FrameLayout.LayoutParams(-1, -1));
        loadPageBackdrops();
        backdropPosition = currentPage;
        showBackdrop(backdropPosition);
        showWallpaper();
        setContentView(backdrop);
        FrameLayout content = desktopContent = new FrameLayout(this);
        content.setFitsSystemWindows(true);
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        content.setOnApplyWindowInsetsListener((view, insets) -> {
            int top = insets.getSystemWindowInsetTop();
            if (Build.VERSION.SDK_INT == Build.VERSION_CODES.R && !standaloneClimateDock) {
                int stableTop = insets.getStableInsetTop();
                if (stableTop > 0) desktopStatusBarInset = stableTop;
                else if (desktopStatusBarInset == 0) {
                    desktopStatusBarInset = top > 0 ? top : SystemUiBarsController.getSystemStatusBarHeightPx(this);
                }
                // At boot HOME can lay out before SystemUI attaches the status bar window; keep its space steady.
                if (top == 0 && desktopStatusBarInset > 0) {
                    top = desktopStatusBarInset;
                }
            }
            int bottom = insets.getSystemWindowInsetBottom();
            int widgetBottomMargin = prefs.getInt(WIDGET_BOTTOM_MARGIN, CLIMATE_PANEL_PX);
            boolean climateHidden = prefs.getBoolean(CLIMATE_PANEL_HIDDEN, false);
            boolean trackAtlasDock = !climateHidden
                    && Build.VERSION.SDK_INT == Build.VERSION_CODES.R && !standaloneClimateDock
                    && SystemUiBarsConfig.isEnabled(prefs, SystemUiBarsConfig.AUTO_INSET)
                    // With a fixed dock OneOS already ends the HOME window above the bar.
                    && SystemUiBarsController.fixedBottomDp(this) == 0
                    && latestSystemUiBars.state != SystemUiBarsController.State.OFF;
            int atlasDockPx = 0;
            boolean expectingCustomBars = false;
            if (trackAtlasDock) {
                // OneOS clears even the stable inset on swipe. Keep only the dock's space on HOME,
                // and reserve it upfront during boot while pinned or auto-enabled bars are starting.
                int height = SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.BOTTOM_HEIGHT_DP);
                atlasDockPx = Math.round(height * getApplicationContext().getResources().getDisplayMetrics().density);
                if (bottom == atlasDockPx) desktopDockInset = atlasDockPx;
                expectingCustomBars = latestSystemUiBars.customActive
                        || prefs.getBoolean(SystemUiBarsConfig.AUTO_ENABLE, false);
            } else {
                desktopDockInset = 0;
            }
            if (climateHidden) {
                // Keep transient space above the grid even when OneOS drops both top insets.
                top = Math.max(top, desktopStatusBarInset);
            }
            bottom = SystemUiBarsController.resolveDesktopBottomInset(bottom, climateHidden, trackAtlasDock,
                    atlasDockPx, desktopDockInset, expectingCustomBars, widgetBottomMargin);
            if (top != insets.getSystemWindowInsetTop() || bottom != insets.getSystemWindowInsetBottom()) {
                insets = insets.replaceSystemWindowInsets(insets.getSystemWindowInsetLeft(),
                        top, insets.getSystemWindowInsetRight(), bottom);
            }
            return view.onApplyWindowInsets(insets);
        });
        backdrop.addView(content, new FrameLayout.LayoutParams(-1, -1));
        applyDesktopContentHeight(prefs.getBoolean(CLIMATE_PANEL_HIDDEN, false));
        widgetRow = new PagedRow(this);
        content.addView(widgetRow, new FrameLayout.LayoutParams(-1, -1));
        applyClimatePanel();
        applyWidgetMargins();
        widgetRow.setClickable(true);
        widgetRow.setOnClickListener(v -> onEmptyTap());
        content.setOnDragListener(this::handleShortcutDrop);
        widgetRow.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop)
                scheduleShowWidgets();
        });

        settingsButton = button("⚙");
        settingsButton.setContentDescription("Настройки и возврат к штатному HOME");
        settingsButton.setTextSize(28);
        settingsButton.setElevation(dp(6));
        settingsButton.setVisibility(editingWidgets ? View.VISIBLE : View.GONE);
        settingsButton.setOnClickListener(v -> SettingsActivity.open(this, SettingsActivity.PAGE_MAIN));
        FrameLayout.LayoutParams settingsParams = new FrameLayout.LayoutParams(dp(76), dp(76), Gravity.TOP | Gravity.RIGHT);
        settingsParams.setMargins(0, dp(16), dp(20), 0);
        content.addView(settingsButton, settingsParams);

        // Between the edit controls at the top, so it covers no widget controls.
        pageIndicator = new LinearLayout(this);
        pageIndicator.setGravity(Gravity.CENTER);
        pageIndicator.setPadding(dp(10), 0, dp(10), 0);
        pageIndicator.setVisibility(View.GONE);
        FrameLayout.LayoutParams indicatorParams = new FrameLayout.LayoutParams(-2, dp(36), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        indicatorParams.topMargin = dp(36);
        content.addView(pageIndicator, indicatorParams);

        widgetControls = new LinearLayout(this);
        widgetControls.setGravity(Gravity.CENTER_VERTICAL);
        widgetControls.setVisibility(editingWidgets ? View.VISIBLE : View.GONE);
        FrameLayout.LayoutParams controlsParams = new FrameLayout.LayoutParams(-2, dp(76), Gravity.TOP | Gravity.LEFT);
        controlsParams.setMargins(dp(20), dp(16), 0, 0);
        content.addView(widgetControls, controlsParams);
        addWidgetButton = button("＋");
        addWidgetButton.setContentDescription("Добавить виджет");
        addWidgetButton.setTextSize(30);
        addWidgetButton.setElevation(dp(6));
        addWidgetButton.setOnClickListener(v -> chooseWidget());
        widgetControls.addView(addWidgetButton, new LinearLayout.LayoutParams(dp(76), dp(76)));
        pageBackdropButton = new ImageView(this);
        pageBackdropButton.setImageResource(R.drawable.ic_page_backdrop);
        pageBackdropButton.setScaleType(ImageView.ScaleType.CENTER);
        pageBackdropButton.setContentDescription("Фон этого стола");
        pageBackdropButton.setElevation(dp(6));
        pageBackdropButton.setOnClickListener(v -> choosePageBackdrop());
        LinearLayout.LayoutParams backdropParams = new LinearLayout.LayoutParams(dp(76), dp(76));
        backdropParams.setMargins(dp(8), 0, 0, 0);
        widgetControls.addView(pageBackdropButton, backdropParams);
        doneEditingButton = button("✓");
        doneEditingButton.setContentDescription("Завершить редактирование");
        doneEditingButton.setTextSize(28);
        doneEditingButton.setElevation(dp(6));
        doneEditingButton.setOnClickListener(v -> setEditingWidgets(false));
        LinearLayout.LayoutParams editParams = new LinearLayout.LayoutParams(dp(76), dp(76));
        editParams.setMargins(dp(8), 0, 0, 0);
        widgetControls.addView(doneEditingButton, editParams);
        applyEditChromeTheme();

        deleteDropZone = label("×  Удалить", 18, EDIT_DELETE_COLOR, true);
        deleteDropZone.setGravity(Gravity.CENTER);
        deleteDropZone.setPadding(dp(28), 0, dp(28), 0);
        deleteDropZone.setElevation(dp(8));
        deleteDropZone.setVisibility(View.GONE);
        FrameLayout.LayoutParams deleteParams = new FrameLayout.LayoutParams(-2, dp(76), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        deleteParams.topMargin = dp(16);
        content.addView(deleteDropZone, deleteParams);

        recoveryBanner = new LinearLayout(this);
        recoveryBanner.setOrientation(LinearLayout.HORIZONTAL);
        recoveryBanner.setGravity(Gravity.CENTER_VERTICAL);
        recoveryBanner.setPadding(dp(18), dp(10), dp(10), dp(10));
        recoveryBanner.setElevation(dp(8));
        recoveryBanner.setVisibility(View.GONE);
        FrameLayout.LayoutParams bannerParams = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        bannerParams.setMargins(dp(20), dp(18), dp(20), 0);
        content.addView(recoveryBanner, bannerParams);

    }

    private View createDockWidget() {
        favoritePanel = new DockView(getSharedPreferences(PREFS, MODE_PRIVATE));
        favoritePanel.setElevation(editingWidgets ? 0 : dp(8));
        updateDock();
        showFavorites();
        return favoritePanel;
    }

    private Button button(String title) {
        Button button = new Button(this);
        button.setText(title);
        button.setTextColor(TEXT);
        button.setBackground(round(SURFACE_RAISED, Color.TRANSPARENT, 16));
        button.setAllCaps(false);
        button.setTextSize(16);
        button.setTypeface(null, Typeface.BOLD);
        button.setMinimumHeight(dp(76));
        return button;
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(size);
        if (bold) view.setTypeface(null, Typeface.BOLD);
        return view;
    }

    private GradientDrawable round(int fill, int stroke, int radius) {
        return roundStroke(fill, stroke, dp(1), radius);
    }

    private GradientDrawable roundStroke(int fill, int stroke, int strokeWidthPx, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(radius));
        if (stroke != Color.TRANSPARENT && strokeWidthPx > 0) drawable.setStroke(strokeWidthPx, stroke);
        return drawable;
    }

    private static int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    private void applyEditChromeTheme() {
        AtlasTheme.Palette palette = AtlasTheme.palette(this);
        int fill = withAlpha(palette.surface, 224);
        int stroke = withAlpha(palette.text, 44);
        settingsButton.setBackground(round(fill, stroke, 38));
        settingsButton.setTextColor(palette.text);
        addWidgetButton.setBackground(round(fill, stroke, 38));
        addWidgetButton.setTextColor(palette.text);
        pageBackdropButton.setBackground(round(fill, stroke, 38));
        pageBackdropButton.setImageTintList(ColorStateList.valueOf(palette.text));
        doneEditingButton.setBackground(round(palette.accent, Color.TRANSPARENT, 38));
        doneEditingButton.setTextColor(palette.onAccent);
        pageIndicator.setBackground(round(withAlpha(palette.surface, 204), withAlpha(palette.text, 34), 18));
    }

    private GradientDrawable editWidgetFrame(AtlasTheme.Palette palette) {
        return roundStroke(withAlpha(palette.surface, 22), withAlpha(palette.text, 108), dp(2), EDIT_CORNER_DP);
    }

    private GradientDrawable editStackTargetFrame(AtlasTheme.Palette palette) {
        return roundStroke(withAlpha(palette.accent, 68), palette.accent, dp(3), EDIT_CORNER_DP);
    }

    private Button editBadgeButton(String title, AtlasTheme.Palette palette, int textColor, int strokeColor) {
        Button b = new Button(this);
        b.setText(title);
        b.setTextColor(textColor);
        b.setBackground(round(withAlpha(palette.raised, 232), strokeColor, EDIT_BUTTON_DP / 2));
        b.setAllCaps(false);
        b.setTextSize(21);
        b.setTypeface(null, Typeface.BOLD);
        b.setIncludeFontPadding(false);
        b.setPadding(0, 0, 0, 0);
        b.setMinimumWidth(0);
        b.setMinWidth(0);
        b.setMinimumHeight(0);
        b.setMinHeight(0);
        b.setElevation(dp(4));
        return b;
    }

    private void loadApps() {
        appLoader.execute(() -> {
            List<AppEntry> loaded = queryApps(this);
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                apps.clear();
                apps.addAll(loaded);
                loadedApps = loaded;
                showFavorites();
                updateDesktopBuiltIns(SHORTCUT_WIDGET_ID);
            });
        });
    }

    static List<AppEntry> queryApps(Context context) {
        PackageManager pm = context.getPackageManager();
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<AppEntry> loaded = new ArrayList<>();
        for (ResolveInfo info : pm.queryIntentActivities(intent, 0)) {
            if (info.activityInfo == null || !info.activityInfo.exported) continue;
            ComponentName component = new ComponentName(info.activityInfo.packageName, info.activityInfo.name);
            if (component.getPackageName().equals(context.getPackageName())) continue;
            loaded.add(new AppEntry(component, info.loadLabel(pm).toString(),
                    loadHighResIcon(context, pm, info.activityInfo)));
        }
        loaded.add(new AppEntry(new ComponentName(context, CarPlayLaunchActivity.class),
                context.getString(R.string.carplay_shortcut_name), context.getDrawable(R.drawable.ic_carplay)));
        Collator collator = Collator.getInstance(Locale.getDefault());
        Collections.sort(loaded, (a, b) -> collator.compare(a.label, b.label));
        return Collections.unmodifiableList(loaded);
    }

    /**
     * Loads the launcher icon at xxxhdpi density so enlarged desktop shortcuts do not stretch
     * 48×48 mdpi bitmaps on the 160 dpi head unit.
     */
    static Drawable loadHighResIcon(Context context, PackageManager pm, ActivityInfo info) {
        int iconRes = info.getIconResource();
        if (iconRes != 0) {
            try {
                Context pkgContext = context.createPackageContext(info.packageName, 0);
                Configuration config = new Configuration(pkgContext.getResources().getConfiguration());
                config.densityDpi = Math.max(config.densityDpi, DisplayMetrics.DENSITY_XXXHIGH);
                Resources hiRes = pkgContext.createConfigurationContext(config).getResources();
                Drawable drawable = hiRes.getDrawable(iconRes, null);
                if (drawable != null) return drawable;
            } catch (PackageManager.NameNotFoundException | Resources.NotFoundException | SecurityException ignored) {
            }
        }
        return info.loadIcon(pm);
    }

    private AppEntry findApp(String flattened) {
        for (AppEntry app : apps) if (app.component.flattenToString().equals(flattened)) return app;
        return null;
    }

    private void showFavorites() {
        if (favoritePanel != null) favoritePanel.showFavorites();
    }

    private final class DockView extends HorizontalScrollView {
        private final LinearLayout row;
        private final LinearLayout appsTile;
        private final boolean showLabels;
        private final int iconLimit;
        private final int tileSidePadding = dp(6);
        private final int verticalPadding;
        private TextView emptyHint;

        DockView(SharedPreferences prefs) {
            super(HomeActivity.this);
            showLabels = prefs.getBoolean(DOCK_LABELS, true);
            iconLimit = prefs.contains(DRAWER_ICON_SIZE)
                    ? dp(Math.max(MIN_ICON_DP, Math.min(MAX_ICON_DP, prefs.getInt(DRAWER_ICON_SIZE, MIN_ICON_DP))))
                    : Integer.MAX_VALUE;
            verticalPadding = dp(showLabels ? 8 : 4);
            int sidePadding = dp(DOCK_SIDE_PADDING_DP);
            setPadding(sidePadding, verticalPadding, sidePadding, verticalPadding);
            setFillViewport(true);
            setHorizontalScrollBarEnabled(false);
            row = new LinearLayout(HomeActivity.this);
            row.setGravity(Gravity.CENTER);
            addView(row, new FrameLayout.LayoutParams(-2, -1));
            appsTile = tile(getDrawable(R.drawable.ic_apps), "Все приложения");
            GradientDrawable appsBackground = new GradientDrawable();
            appsBackground.setShape(GradientDrawable.OVAL);
            appsBackground.setColor(AtlasTheme.palette(HomeActivity.this).raised);
            appsTile.getChildAt(0).setBackground(appsBackground);
            appsTile.setOnClickListener(v -> AllAppsActivity.open(HomeActivity.this));
            appsTile.setVisibility(prefs.getBoolean(DOCK_APPS, true) ? View.VISIBLE : View.GONE);
        }

        void showFavorites() {
            row.removeAllViews();
            emptyHint = null;
            // Unavailable apps stay pinned: they may be disabled or updating, not uninstalled.
            for (String name : favorites) {
                AppEntry app = findApp(name);
                if (app == null) continue;
                LinearLayout item = tile(app.icon, app.label);
                item.setOnClickListener(v -> launch(app));
                row.addView(item, new LinearLayout.LayoutParams(0, -1));
            }
            // Skip the hint until the list of installed apps has loaded.
            if (row.getChildCount() == 0 && !apps.isEmpty()) {
                int padding = dp(14);
                emptyHint = label("Добавьте приложения кнопкой ⚙ дока в режиме редактирования", 14,
                        AtlasTheme.palette(HomeActivity.this).textMuted, false);
                emptyHint.setGravity(Gravity.CENTER);
                emptyHint.setPadding(padding, padding, padding, padding);
                row.addView(emptyHint, new LinearLayout.LayoutParams(dp(DOCK_HINT_DP), -2));
            }
            row.addView(appsTile, new LinearLayout.LayoutParams(0, -1));
        }

        private LinearLayout tile(Drawable drawable, String title) {
            AtlasTheme.Palette palette = AtlasTheme.palette(HomeActivity.this);
            LinearLayout tile = new LinearLayout(HomeActivity.this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER);
            tile.setBackground(new RippleDrawable(ColorStateList.valueOf(palette.ripple),
                    null, round(Color.WHITE, Color.TRANSPARENT, 24)));
            tile.setFocusable(true);
            tile.setContentDescription(title);
            ImageView icon = new ImageView(HomeActivity.this);
            icon.setImageDrawable(drawable);
            tile.addView(icon, new LinearLayout.LayoutParams(0, 0));
            TextView titleView = label(title, 14, palette.text, false);
            titleView.setGravity(Gravity.CENTER);
            titleView.setIncludeFontPadding(false);
            titleView.setEllipsize(TextUtils.TruncateAt.END);
            titleView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            tile.addView(titleView, new LinearLayout.LayoutParams(-1, 0));
            return tile;
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
            int height = MeasureSpec.getSize(heightSpec) - getPaddingTop() - getPaddingBottom();
            int lineHeight = ((TextView) appsTile.getChildAt(1)).getLineHeight();
            int lines = 0;
            if (showLabels && height > lineHeight + dp(4)) {
                lines = height >= dp(MIN_ICON_DP) + 2 * (verticalPadding + lineHeight) + dp(8) ? 2 : 1;
            }
            // In a compact labeled dock the panel padding already insets the tile contents.
            int tilePadding = showLabels && lines < 2 ? 0 : verticalPadding;
            int labelGap = dp(4 * lines);
            int labelHeight = lines * lineHeight;
            int iconSize = Math.max(0, Math.min(iconLimit,
                    Math.min(height - 2 * tilePadding - labelHeight - labelGap, width - 2 * tileSidePadding)));
            int count = row.getChildCount() - (emptyHint == null ? 0 : 1)
                    - (appsTile.getVisibility() == View.GONE ? 1 : 0);
            int minTileWidth = iconSize + 2 * tileSidePadding;
            int hintWidth = 0;
            if (emptyHint != null) {
                int maxHintWidth = count > 0 ? Math.max(Math.min(width, dp(120)), width - minTileWidth) : width;
                hintWidth = Math.max(0, Math.min(dp(DOCK_HINT_DP), maxHintWidth));
                ViewGroup.LayoutParams hintParams = emptyHint.getLayoutParams();
                if (hintParams.width != hintWidth) {
                    hintParams.width = hintWidth;
                    emptyHint.setLayoutParams(hintParams);
                }
            }
            int availableWidth = width - hintWidth;
            // Fill the viewport when the tiles fit, or keep their minimum width for scrolling.
            int tileWidth = count > 0 ? Math.max(minTileWidth, availableWidth / count) : minTileWidth;
            int extraPixels = Math.max(0, availableWidth - count * tileWidth);
            for (int i = 0; i < row.getChildCount(); i++) {
                View child = row.getChildAt(i);
                if (child == emptyHint || child.getVisibility() == View.GONE) continue;
                LinearLayout tile = (LinearLayout) child;
                if (tile.getPaddingTop() != tilePadding || tile.getPaddingLeft() != tileSidePadding) {
                    tile.setPadding(tileSidePadding, tilePadding, tileSidePadding, tilePadding);
                }
                ViewGroup.LayoutParams tileParams = tile.getLayoutParams();
                int childWidth = tileWidth;
                if (extraPixels > 0) {
                    childWidth++;
                    extraPixels--;
                }
                if (tileParams.width != childWidth) {
                    tileParams.width = childWidth;
                    tile.setLayoutParams(tileParams);
                }
                View icon = tile.getChildAt(0);
                ViewGroup.LayoutParams iconParams = icon.getLayoutParams();
                if (iconParams.width != iconSize) {
                    iconParams.width = iconSize;
                    iconParams.height = iconSize;
                    icon.setLayoutParams(iconParams);
                    if (tile == appsTile) {
                        int padding = Math.min(dp(18), iconSize / 5);
                        icon.setPadding(padding, padding, padding, padding);
                    }
                }
                TextView title = (TextView) tile.getChildAt(1);
                title.setVisibility(lines > 0 ? View.VISIBLE : View.GONE);
                LinearLayout.LayoutParams textParams = (LinearLayout.LayoutParams) title.getLayoutParams();
                if (textParams.height != labelHeight || textParams.topMargin != labelGap) {
                    title.setMaxLines(lines);
                    textParams.height = labelHeight;
                    textParams.topMargin = labelGap;
                    title.setLayoutParams(textParams);
                }
            }
            super.onMeasure(widthSpec, heightSpec);
        }
    }

    private Button neutralButton(String title) {
        AtlasTheme.Palette palette = AtlasTheme.palette(this);
        Button button = button(title);
        button.setTextColor(palette.text);
        button.setMinimumHeight(0);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(palette.ripple),
                round(palette.raised, Color.TRANSPARENT, 20), null));
        return button;
    }

    private void launch(AppEntry app) {
        try {
            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_LAUNCHER);
            intent.setComponent(app.component);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "Не удалось открыть " + app.label, Toast.LENGTH_SHORT).show();
            loadApps();
        }
    }

    static String presetUri(Context context, int resource) {
        return "android.resource://" + context.getPackageName() + "/drawable/" + context.getResources().getResourceEntryName(resource);
    }

    static boolean isPresetUri(String uri) {
        return ContentResolver.SCHEME_ANDROID_RESOURCE.equals(Uri.parse(uri).getScheme());
    }

    /** Whether the night wallpaper settings apply now. */
    static boolean nightWallpaper(Context context) {
        return context.getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(WALLPAPER_BY_MODE, false)
                && ThemeMode.isNight(context);
    }

    static String modeKey(String key, boolean night) {
        return night ? key + NIGHT : key;
    }

    private String modeKey(String key) {
        return modeKey(key, nightWallpaper(this));
    }

    static List<String> slideshowImages(Context context, boolean night) {
        List<String> images = new ArrayList<>();
        try {
            JSONArray saved = new JSONArray(context.getSharedPreferences(PREFS, MODE_PRIVATE)
                    .getString(modeKey(SLIDESHOW_IMAGES, night), "[]"));
            for (int i = 0; i < saved.length(); i++) images.add(saved.getString(i));
        } catch (JSONException e) {
            Log.w("AtlasLauncher", "Cannot read slideshow images", e);
        }
        return images;
    }

    static void saveSlideshowImages(Context context, boolean night, List<String> images) {
        context.getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(modeKey(SLIDESHOW_IMAGES, night), new JSONArray(images).toString()).apply();
    }

    /** Replaces the timer and invalidates any image still loading with the previous settings. */
    private void scheduleSlideshow() {
        slideshowGeneration++;
        wallpaperView.removeCallbacks(slideshowStep);
        long delay = slideshowDelay();
        if (delay >= 0) wallpaperView.postDelayed(slideshowStep, delay);
    }

    /** Returns the time until the slideshow is due to change the wallpaper, or -1 if it is not. */
    private long slideshowDelay() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        boolean night = nightWallpaper(this);
        if (prefs.getString(modeKey(VIDEO_WALLPAPER, night), null) != null
                || !prefs.getBoolean(modeKey(SLIDESHOW, night), false) || slideshowImages(this, night).isEmpty()) return -1;
        int unit = prefs.getInt(SLIDESHOW_UNIT, 0);
        if (unit == 0) return prefs.getInt(modeKey(SLIDESHOW_BOOT, night), -1) != bootCount() ? 0 : -1;
        long elapsed = System.currentTimeMillis() - prefs.getLong(modeKey(SLIDESHOW_CHANGED_AT, night), 0);
        // A clock set back after the last change makes the change due.
        return elapsed < 0 ? 0 : Math.max(0, slideshowInterval(prefs, unit) * (unit == 1 ? 60_000L : 3_600_000L) - elapsed);
    }

    /** The interval stays within the slider range when the unit changes. */
    static int slideshowInterval(SharedPreferences prefs, int unit) {
        return Math.max(1, Math.min(SLIDESHOW_MAX_INTERVAL[unit], prefs.getInt(SLIDESHOW_INTERVAL, 15)));
    }

    private int bootCount() {
        return Settings.Global.getInt(getContentResolver(), Settings.Global.BOOT_COUNT, 0);
    }

    /** Returns the slideshow images in showing order, starting after the current wallpaper. */
    private List<String> nextSlides() {
        boolean night = nightWallpaper(this);
        List<String> slides = slideshowImages(this, night);
        Collections.rotate(slides, -(slides.indexOf(getSharedPreferences(PREFS, MODE_PRIVATE)
                .getString(modeKey(WALLPAPER, night), null)) + 1));
        return slides;
    }

    private void saveSlide(String uri) {
        boolean night = nightWallpaper(this);
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(modeKey(WALLPAPER, night), uri)
                .putLong(modeKey(SLIDESHOW_CHANGED_AT, night), System.currentTimeMillis())
                .putInt(modeKey(SLIDESHOW_BOOT, night), bootCount()).apply();
    }

    /** Shows the next readable slideshow image, fading it in if asked; with none the current wallpaper stays. */
    private void advanceSlideshow(boolean crossfade) {
        if (isDestroyed() || slideshowDelay() != 0) return;
        // Replaces the timer and any image still loading for the previous mode or settings.
        wallpaperView.removeCallbacks(slideshowStep);
        int generation = ++slideshowGeneration;
        List<String> slides = nextSlides();
        wallpaperLoader.execute(() -> {
            for (String slide : slides) {
                Drawable image = decodeWallpaperDrawable(this, Uri.parse(slide), 2048);
                if (image == null) continue;
                runOnUiThread(() -> {
                    // HOME or the settings may have changed while the image loaded.
                    if (isDestroyed() || generation != slideshowGeneration) return;
                    // The wallpaper still loading, say since HOME started, is older than the slide.
                    wallpaperGeneration++;
                    // The mode just left may have shown a video; the one entered has none while its slideshow runs.
                    if (shownVideo != null) {
                        shownVideo = null;
                        videoWallpaper.setVideo(null);
                    }
                    if (crossfade) crossfadeWallpaper(image);
                    else applyWallpaper(image);
                    // Set first, so saving the slide does not load it again.
                    shownWallpaper = slide;
                    saveSlide(slide);
                    wallpaperLoader.execute(() -> cacheWallpaper(isPresetUri(slide) ? null : slide, false));
                });
                return;
            }
            runOnUiThread(() -> {
                if (!isDestroyed() && generation == slideshowGeneration) showChangedWallpaper();
            });
        });
    }

    private void applyDesktopContentHeight(boolean climateHidden) {
        if (Build.VERSION.SDK_INT != Build.VERSION_CODES.R || standaloneClimateDock) return;
        // Keep the widget area at display height when Recents temporarily shortens the Home window.
        // The window itself uses MATCH_PARENT so OneOS continues to treat it as fullscreen.
        int height = FrameLayout.LayoutParams.MATCH_PARENT;
        if (climateHidden) {
            Point display = new Point();
            getWindowManager().getDefaultDisplay().getRealSize(display);
            height = display.y;
        }
        ViewGroup.LayoutParams params = desktopContent.getLayoutParams();
        if (params.height == height) return;
        params.height = height;
        desktopContent.setLayoutParams(params);
    }

    private void applyWidgetMargins() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        // Each saved step is 48 dp, including for preferences saved before the finer grid.
        int margin = dp(prefs.getInt(WIDGET_SIDE_MARGIN, 0) * WIDGET_SIZE_UNIT_DP / 2);
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) widgetRow.getLayoutParams();
        params.leftMargin = margin;
        params.rightMargin = margin;
        params.bottomMargin = prefs.getInt(WIDGET_BOTTOM_MARGIN, CLIMATE_PANEL_PX);
        widgetRow.setLayoutParams(params);
        desktopContent.requestApplyInsets();
    }

    private void applyGestures() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        Intent service = new Intent(this, GestureFilterService.class)
                .putExtra(GestureFilterService.EXTRA_PRIORITY, prefs.getBoolean(GESTURES_PRIORITY, false))
                .putExtra(GestureFilterService.EXTRA_TRIGGER, prefs.getInt(GESTURES_TRIGGER, MultiFingerGestures.TRIGGER_NORMAL))
                .putExtra(GestureFilterService.EXTRA_SCALE, prefs.getInt(GESTURES_SCALE, 0))
                .putExtra(GestureFilterService.EXTRA_SCALE_OVERLAY, prefs.getBoolean(GESTURES_SCALE_OVERLAY, true))
                .putExtra(GestureFilterService.EXTRA_MAP, prefs.getString(GESTURES_MAP, null))
                .putExtra(GestureFilterService.EXTRA_DIRECT,
                        TelemetryHub.directPreferred(prefs));
        try {
            if (prefs.getBoolean(GESTURES_ENABLED, false)) startForegroundService(service);
            else stopService(service);
        } catch (IllegalStateException | SecurityException e) {
            Log.w("AtlasLauncher", "Cannot change the gesture service", e);
        }
    }

    private void applyClusterBrightness() {
        boolean enabled = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(CLUSTER_BRIGHTNESS, false);
        if (enabled && !powerBound) {
            try {
                powerBound = bindService(new Intent(POWER_PACKAGE + ".PowerService").setPackage(POWER_PACKAGE),
                        powerConnection, BIND_AUTO_CREATE);
            } catch (SecurityException e) {
                Log.w("AtlasLauncher", "Cannot bind the power service", e);
            }
        } else if (!enabled && powerBound) {
            releasePowerService();
        }
    }

    private void releasePowerService() {
        if (powerService != null) {
            try { callPower(POWER_UNREGISTER, powerCallback); }
            catch (RemoteException | RuntimeException e) { Log.w("AtlasLauncher", "Cannot stop following the screen brightness", e); }
        }
        unbindService(powerConnection);
        powerBound = false;
        powerService = null;
    }

    private void setClusterBrightness(int level) {
        // The service indexes its level table without a bounds check; an unknown screen level comes as -1.
        if (powerService == null || level < 0 || level > 15) return;
        try { callPower(POWER_SET_CLUSTER, level); }
        catch (RemoteException | RuntimeException e) { Log.w("AtlasLauncher", "Cannot set the cluster brightness", e); }
    }

    // IPower calls take a callback, a level or nothing and return a level or nothing.
    private int callPower(int code, Object arg) throws RemoteException {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(POWER);
            if (arg instanceof IBinder) data.writeStrongBinder((IBinder) arg);
            else if (arg instanceof Integer) data.writeInt((Integer) arg);
            powerService.transact(code, data, reply, 0);
            reply.readException();
            return reply.dataAvail() >= 4 ? reply.readInt() : 0;
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    @SuppressLint("WrongConstant") // API 30 accepts SHOW_BARS_BY_TOUCH, removed from the API 31+ IntDef.
    private void applyClimatePanel() {
        // The OneOS SystemUI plugin hides the climate panel for com.geely.* windows that hide navigation.
        // DynamicControlManager skips windowChange when {pkgName, title, displayId, dockState} matches its last
        // saved csdWindowState — which happens after apps with systemUiVisibility == 0 (ignored as "same app reset")
        // or manual bottom swipes (DynamicDockBar.show(1) bypassing DynamicControlManager). Updating the window title
        // invalidates that cache so the plugin re-applies DOCK_HIDE (a no-op in DynamicDockBar if already hidden).
        int hide = View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
        View decor = getWindow().getDecorView();
        int flags = decor.getSystemUiVisibility() & ~hide;
        boolean hidden = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(CLIMATE_PANEL_HIDDEN, false);
        decor.setSystemUiVisibility(hidden ? flags | hide : flags);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                if (hidden) {
                    controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    controller.hide(WindowInsets.Type.navigationBars());
                } else {
                    // show() restores visibility but keeps the transient swipe behavior.
                    controller.setSystemBarsBehavior(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                            ? WindowInsetsController.BEHAVIOR_DEFAULT
                            : WindowInsetsController.BEHAVIOR_SHOW_BARS_BY_TOUCH);
                    controller.show(WindowInsets.Type.navigationBars());
                }
            }
        }
        if (hidden) {
            WindowManager.LayoutParams window = getWindow().getAttributes();
            window.setTitle(getComponentName().flattenToShortString() + "#" + (++climateTitleNonce));
            getWindow().setAttributes(window);
        }
    }

    // Holding a finger anywhere on HOME starts editing after the delay chosen in settings; a view long press
    // would always wait the system timeout. Multi-finger gestures are not editing: a second finger cancels it.
    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            pressStartedEditing = false;
            if (!editingWidgets) {
                pressX = event.getRawX();
                pressY = event.getRawY();
                // The OneOS edge swipe swallows the rest of this press, so its release could not cancel the timer.
                if (pressX >= BACK_SWIPE_EDGE_PX && pressX <= getResources().getDisplayMetrics().widthPixels - BACK_SWIPE_EDGE_PX)
                    widgetRow.postDelayed(editByPress, editDelay());
            }
        } else if (action != MotionEvent.ACTION_MOVE || Math.hypot(event.getRawX() - pressX,
                event.getRawY() - pressY) > ViewConfiguration.get(this).getScaledTouchSlop()) {
            widgetRow.removeCallbacks(editByPress);
        }
        // The rest of the press that started editing must not click what is under the finger.
        return pressStartedEditing || super.dispatchTouchEvent(event);
    }

    private long editDelay() {
        int index = getSharedPreferences(PREFS, MODE_PRIVATE).getInt(EDIT_DELAY, 0);
        return index > 0 && index < EDIT_DELAYS_MS.length ? EDIT_DELAYS_MS[index] : ViewConfiguration.getLongPressTimeout();
    }

    private void startEditingByPress() {
        int pressedShortcutId = shortcutIdAt(pressX, pressY);
        pressStartedEditing = true;
        long now = SystemClock.uptimeMillis();
        MotionEvent cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, pressX, pressY, 0);
        super.dispatchTouchEvent(cancel);
        cancel.recycle();
        widgetRow.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        setEditingWidgets(true);
        if (pressedShortcutId != 0) openShortcutMenuAfterLayout(pressedShortcutId);
    }

    private int shortcutIdAt(float rawX, float rawY) {
        if (currentPage < 0 || currentPage >= pages.size()) return 0;
        FrameLayout page = pages.get(currentPage);
        Rect bounds = new Rect();
        for (int i = page.getChildCount() - 1; i >= 0; i--) {
            View child = page.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE || child instanceof WidgetStackView) continue;
            Object tag = child.getTag();
            if (!(tag instanceof WidgetPlacement)) continue;
            WidgetPlacement placement = (WidgetPlacement) tag;
            if (!isBuiltIn(placement.id, SHORTCUT_WIDGET_ID)) continue;
            if (child.getGlobalVisibleRect(bounds)
                    && bounds.contains(Math.round(rawX), Math.round(rawY))) {
                return placement.id;
            }
        }
        return 0;
    }

    private void openShortcutMenuAfterLayout(int shortcutId) {
        if (currentPage < 0 || currentPage >= pages.size()) return;
        FrameLayout page = pages.get(currentPage);
        for (int i = 0; i < page.getChildCount(); i++) {
            View child = page.getChildAt(i);
            if (!(child instanceof FrameLayout) || child instanceof WidgetStackView) continue;
            Object tag = child.getTag();
            if (tag instanceof WidgetPlacement && ((WidgetPlacement) tag).id == shortcutId) {
                FrameLayout container = (FrameLayout) child;
                WidgetPlacement placement = (WidgetPlacement) tag;
                container.post(() -> {
                    if (editingWidgets && container.isAttachedToWindow()) {
                        showShortcutEditMenu(container, placement);
                    }
                });
                return;
            }
        }
    }

    private void setEditingWidgets(boolean editing) {
        if (editing) resetDrawerPull(false);
        editingWidgets = editing;
        if (!editing) {
            resizingShortcutId = 0;
            dismissShortcutActionPopup();
            if (deleteDropZone != null) deleteDropZone.setVisibility(View.GONE);
        }
        if (editing && widgetsHidden) setWidgetsHidden(false);
        if (editing) applyEditChromeTheme();
        widgetControls.setVisibility(editing ? View.VISIBLE : View.GONE);
        settingsButton.setVisibility(editing ? View.VISIBLE : View.GONE);
        updateRecoveryBanner();
        showWidgets();
    }

    /** Shows the wallpaper of the mode just entered; a slide due in it comes at once, not after the old one. */
    private void switchWallpaperMode() {
        if (slideshowDelay() == 0) {
            advanceSlideshow(false);
            return;
        }
        showChangedWallpaper();
        scheduleSlideshow();
    }

    private void showChangedWallpaper() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (!Objects.equals(shownWallpaper, prefs.getString(modeKey(WALLPAPER), null))
                || !Objects.equals(shownVideo, prefs.getString(modeKey(VIDEO_WALLPAPER), null))) showWallpaper();
    }

    private void showWallpaper() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        int generation = ++wallpaperGeneration;
        if (wallpaperView.getDrawable() instanceof Animatable) ((Animatable) wallpaperView.getDrawable()).stop();
        shownWallpaper = prefs.getString(modeKey(WALLPAPER), null);
        shownVideo = prefs.getString(modeKey(VIDEO_WALLPAPER), null);
        videoWallpaper.setVideo(shownVideo);
        if (shownVideo != null) {
            // The cached first frame stays until the video renders its own.
            String video = shownVideo;
            Drawable frame = cachedWallpaper(video);
            if (frame != null) wallpaperView.setImageDrawable(frame);
            else wallpaperView.setImageResource(R.drawable.coastal_twilight);
            updateWallpaperStyle();
            wallpaperLoader.execute(() -> cacheWallpaper(video, true));
            return;
        }
        String saved = shownWallpaper;
        Uri uri = saved == null ? null : Uri.parse(saved);
        if (uri != null && !ContentResolver.SCHEME_ANDROID_RESOURCE.equals(uri.getScheme())) {
            Drawable cached = cachedWallpaper(saved);
            if (cached != null) wallpaperView.setImageDrawable(cached);
            else if (wallpaperView.getDrawable() == null) wallpaperView.setImageResource(R.drawable.coastal_twilight);
            updateWallpaperStyle();
            // A picked image comes from its document provider, which may take seconds to start right after boot.
            // The original still loads: the cache holds only the first frame of an animation.
            wallpaperLoader.execute(() -> {
                Drawable image = decodeWallpaperDrawable(this, uri, 2048);
                runOnUiThread(() -> {
                    // A newer choice may have replaced this one while it loaded.
                    if (!isDestroyed() && generation == wallpaperGeneration) {
                        applyWallpaper(image);
                        if (image == null) Toast.makeText(this, "Не удалось загрузить фон", Toast.LENGTH_SHORT).show();
                        else wallpaperLoader.execute(() -> cacheWallpaper(saved, false));
                    }
                });
            });
            return;
        }
        wallpaperLoader.execute(() -> cacheWallpaper(null, false));
        applyWallpaper(uri == null ? null : decodeWallpaperDrawable(this, uri, 2048));
    }

    /** A screen-sized copy of a picked wallpaper: unlike its document provider, app files are readable right after boot. */
    private File wallpaperCache(String uri) {
        return new File(getFilesDir(), WALLPAPER_CACHE + Integer.toHexString(uri.hashCode()) + ".jpg");
    }

    private Drawable cachedWallpaper(String uri) {
        Bitmap bitmap = BitmapFactory.decodeFile(wallpaperCache(uri).getPath());
        return bitmap == null ? null : new BitmapDrawable(getResources(), bitmap);
    }

    /** The copy of the other mode's wallpaper: the next boot may start in that mode. */
    private File otherModeCache() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (!prefs.getBoolean(WALLPAPER_BY_MODE, false)) return null;
        boolean night = !nightWallpaper(this);
        String video = prefs.getString(modeKey(VIDEO_WALLPAPER, night), null);
        String uri = video != null ? video : prefs.getString(modeKey(WALLPAPER, night), null);
        return uri == null ? null : wallpaperCache(uri);
    }

    /** Runs on the wallpaper loader. Keeps only the caches of the given wallpaper, for a video its first frame, and of the other mode's. */
    private void cacheWallpaper(String uri, boolean video) {
        File cache = uri == null ? null : wallpaperCache(uri);
        File other = otherModeCache();
        File[] files = getFilesDir().listFiles((dir, name) -> name.startsWith(WALLPAPER_CACHE));
        if (files != null) for (File file : files) if (!file.equals(cache) && !file.equals(other)) file.delete();
        if (cache == null || cache.exists()) return;
        Bitmap frame = video ? VideoWallpaperView.preview(this, Uri.parse(uri), 2048) : decodeWallpaper(this, Uri.parse(uri), 2048);
        if (frame == null) return;
        // Only as large as the screen it covers.
        float scale = Math.min(1, Math.max((float) getResources().getDisplayMetrics().widthPixels / frame.getWidth(),
                (float) getResources().getDisplayMetrics().heightPixels / frame.getHeight()));
        if (scale < 1) frame = Bitmap.createScaledBitmap(frame, Math.max(1, Math.round(frame.getWidth() * scale)),
                Math.max(1, Math.round(frame.getHeight() * scale)), true);
        // A half-written file must never be shown, so the copy appears under its name only when complete.
        File temp = new File(getFilesDir(), "wallpaper.tmp");
        try (FileOutputStream out = new FileOutputStream(temp)) {
            frame.compress(Bitmap.CompressFormat.JPEG, 90, out);
        } catch (IOException e) {
            Log.w("AtlasLauncher", "Cannot cache wallpaper", e);
            return;
        }
        if (!temp.renameTo(cache)) temp.delete();
    }

    /** Android 9+ decodes GIF and animated WebP without a separate animation library. */
    private static Drawable decodeWallpaperDrawable(Context context, Uri uri, int maxSize) {
        if (Build.VERSION.SDK_INT >= 28 && !isPresetUri(uri.toString())) {
            try {
                return ImageDecoder.decodeDrawable(ImageDecoder.createSource(context.getContentResolver(), uri),
                        (decoder, info, source) -> {
                            int longest = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                            if (longest > maxSize) decoder.setTargetSize(
                                    Math.max(1, info.getSize().getWidth() * maxSize / longest),
                                    Math.max(1, info.getSize().getHeight() * maxSize / longest));
                            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        });
            } catch (IOException | SecurityException e) {
                return null;
            }
        }
        Bitmap bitmap = decodeWallpaper(context, uri, maxSize);
        return bitmap == null ? null : new BitmapDrawable(context.getResources(), bitmap);
    }

    /** Returns null if the image cannot be read. */
    static Bitmap decodeWallpaper(Context context, Uri uri, int maxSize) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream stream = context.getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(stream, null, bounds);
            }
            int sample = 1;
            while (bounds.outWidth / sample > maxSize || bounds.outHeight / sample > maxSize) sample *= 2;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            try (InputStream stream = context.getContentResolver().openInputStream(uri)) {
                return BitmapFactory.decodeStream(stream, null, options);
            }
        } catch (IOException | SecurityException e) {
            return null;
        }
    }

    /** Keeps the previous image under the new one; the scrim stays still because only the image fades. */
    private void crossfadeWallpaper(Drawable image) {
        Drawable previous = wallpaperView.getDrawable();
        Drawable weakBlur = weakBlurView.getDrawable(), strongBlur = strongBlurView.getDrawable();
        applyWallpaper(image);
        fadeBlur(weakBlurView, weakBlur);
        fadeBlur(strongBlurView, strongBlur);
        previousWallpaperView.setImageDrawable(previous);
        wallpaperView.setImageAlpha(0);
        wallpaperFade = ValueAnimator.ofInt(0, 255).setDuration(SLIDESHOW_FADE_MS);
        wallpaperFade.addUpdateListener(fade -> wallpaperView.setImageAlpha((int) fade.getAnimatedValue()));
        wallpaperFade.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                previousWallpaperView.setImageDrawable(null);
                wallpaperView.setImageAlpha(255);
            }
        });
        wallpaperFade.start();
    }

    private void applyWallpaper(Drawable image) {
        // Ending a running fade shows its image fully before it is replaced.
        if (wallpaperFade != null) wallpaperFade.cancel();
        if (wallpaperView.getDrawable() instanceof Animatable) ((Animatable) wallpaperView.getDrawable()).stop();
        if (image != null) wallpaperView.setImageDrawable(image);
        else wallpaperView.setImageResource(R.drawable.coastal_twilight);
        if (Build.VERSION.SDK_INT >= 28 && image instanceof AnimatedImageDrawable)
            ((AnimatedImageDrawable) image).setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE);
        setWallpaperPlaying(homeVisible);
        updateWallpaperStyle();
    }

    private void setWallpaperPlaying(boolean playing) {
        videoWallpaper.setActive(playing);
        Drawable image = wallpaperView.getDrawable();
        if (image instanceof Animatable) {
            if (playing) ((Animatable) image).start();
            else ((Animatable) image).stop();
        }
    }

    private boolean animatedWallpaper() {
        return shownVideo != null || wallpaperView.getDrawable() instanceof Animatable;
    }

    private void updateWallpaperStyle() {
        // Animation frames can change brightness: keep white status icons against a stronger top scrim.
        scrimView.setForeground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.argb(animatedWallpaper() ? 160 : 45, 2, 10, 24), Color.argb(8, 2, 10, 24), Color.argb(175, 2, 9, 21)}));
        showBackdrop(backdropPosition);
        updateBlur();
        updateStatusBarIcons();
    }

    private void loadPageBackdrops() {
        pageBackdrops.clear();
        try {
            JSONArray saved = new JSONArray(getSharedPreferences(PREFS, MODE_PRIVATE).getString(PAGE_BACKDROPS, "[]"));
            for (int i = 0; i < saved.length(); i++) {
                JSONArray levels = saved.getJSONArray(i);
                pageBackdrops.add(new int[]{Math.max(0, Math.min(2, levels.getInt(0))), Math.max(0, Math.min(2, levels.getInt(1)))});
            }
        } catch (JSONException e) {
            Log.w("AtlasLauncher", "Cannot read desktop backgrounds", e);
        }
    }

    private void savePageBackdrops() {
        // Pages past the last one with a setting need no entries.
        int count = pageBackdrops.size();
        while (count > 0 && pageBackdrops.get(count - 1)[0] == 0 && pageBackdrops.get(count - 1)[1] == 0) count--;
        JSONArray saved = new JSONArray();
        for (int i = 0; i < count; i++) saved.put(new JSONArray().put(pageBackdrops.get(i)[0]).put(pageBackdrops.get(i)[1]));
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(PAGE_BACKDROPS, saved.toString()).apply();
    }

    /** The [dim, blur] levels of a page. */
    private int[] pageBackdrop(int page) {
        return page < pageBackdrops.size() ? pageBackdrops.get(page) : new int[2];
    }

    /** Draws the levels between the pages in view: at 1.5 half of page 1's and half of page 2's. */
    private void showBackdrop(float position) {
        backdropPosition = position;
        position = Math.max(0, Math.min(Math.max(0, pages.size() - 1), position));
        int page = (int) position;
        float fraction = position - page;
        int[] from = pageBackdrop(page), to = pageBackdrop(page + 1);
        boolean night = ThemeMode.isNight(this);
        int[] alphas = night ? NIGHT_TINT_ALPHAS : DAY_TINT_ALPHAS;
        float tint = alphas[from[0]] + (alphas[to[0]] - alphas[from[0]]) * fraction;
        float blur = from[1] + (to[1] - from[1]) * fraction;
        int shade = night ? 0 : 255;
        scrimView.setBackgroundColor(Color.argb(Math.round(tint), shade, shade, shade));
        // The dark scrim would turn a milky tint grey: it fades out as the tint grows.
        Drawable scrim = scrimView.getForeground();
        if (scrim != null) scrim.setAlpha(night ? 255 : Math.round(255 * (1 - tint / alphas[alphas.length - 1])));
        // The strong copy fades in over the weak one, so between the levels the blur grows evenly.
        // TransitionDrawable changes its children's alpha while fading. Keep page opacity on the view.
        weakBlurView.setAlpha(Math.min(1f, blur));
        strongBlurView.setAlpha(Math.max(0f, Math.min(1f, blur - 1)));
    }

    /** Slides the backdrop to the page in view, as the pages slide to it. */
    private void slideBackdrop() {
        if (backdropSlide != null) backdropSlide.cancel();
        backdropSlide = ValueAnimator.ofFloat(backdropPosition, currentPage).setDuration(PAGE_SNAP_MS);
        backdropSlide.addUpdateListener(slide -> showBackdrop((float) slide.getAnimatedValue()));
        backdropSlide.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                updateStatusBarIcons();
            }
        });
        backdropSlide.start();
    }

    /** Video and animations are not blurred: their copies would have to follow every frame. */
    private void updateBlur() {
        boolean blurred = !animatedWallpaper() && wallpaperView.getWidth() > 0
                && pageBackdrops.stream().anyMatch(levels -> levels[1] > 0);
        weakBlurView.setImageBitmap(blurred ? blurredWallpaper(WEAK_BLUR_SCALE, WEAK_BLUR_RADIUS) : null);
        strongBlurView.setImageBitmap(blurred ? blurredWallpaper(STRONG_BLUR_SCALE, STRONG_BLUR_RADIUS) : null);
    }

    /** The wallpaper on screen drawn small and blurred there; it is only a few thousand pixels, so this takes milliseconds. */
    private Bitmap blurredWallpaper(int scale, int radius) {
        Bitmap bitmap = Bitmap.createBitmap((wallpaperView.getWidth() + scale - 1) / scale,
                (wallpaperView.getHeight() + scale - 1) / scale, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.scale(1f / scale, 1f / scale);
        wallpaperView.draw(canvas);
        int[] pixels = new int[bitmap.getWidth() * bitmap.getHeight()];
        bitmap.getPixels(pixels, 0, bitmap.getWidth(), 0, 0, bitmap.getWidth(), bitmap.getHeight());
        BoxBlur.blur(pixels, bitmap.getWidth(), bitmap.getHeight(), radius);
        bitmap.setPixels(pixels, 0, bitmap.getWidth(), 0, 0, bitmap.getWidth(), bitmap.getHeight());
        return bitmap;
    }

    /** Fades from the previous blurred copy to the new one together with the wallpaper. */
    private void fadeBlur(ImageView view, Drawable previous) {
        Drawable next = view.getDrawable();
        if (previous == null || next == null) return;
        if (previous instanceof TransitionDrawable) previous = ((TransitionDrawable) previous).getDrawable(1);
        TransitionDrawable fade = new TransitionDrawable(new Drawable[]{previous, next});
        fade.setCrossFadeEnabled(true);
        view.setImageDrawable(fade);
        fade.startTransition((int) SLIDESHOW_FADE_MS);
    }

    private void updateStatusBarIcons() {
        if (animatedWallpaper()) {
            setStatusBarIcons(false);
            return;
        }
        WindowInsets insets = wallpaperView.getRootWindowInsets();
        int width = wallpaperView.getWidth();
        if (insets == null || width == 0 || insets.getStableInsetTop() == 0) return;
        // Sample the blurred, dimmed and scrimmed wallpaper under the status bar at 1/8 scale.
        Bitmap sample = Bitmap.createBitmap((width + 7) / 8, (insets.getStableInsetTop() + 7) / 8, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(sample);
        canvas.scale(1 / 8f, 1 / 8f);
        wallpaperView.draw(canvas);
        // Direct draw() skips the view alpha normally applied by the parent.
        drawBlurSample(canvas, weakBlurView);
        drawBlurSample(canvas, strongBlurView);
        scrimView.draw(canvas);
        int[] pixels = new int[sample.getWidth() * sample.getHeight()];
        sample.getPixels(pixels, 0, sample.getWidth(), 0, 0, sample.getWidth(), sample.getHeight());
        sample.recycle();
        // Launcher3 picks dark icons by WallpaperColors.HINT_SUPPORTS_DARK_TEXT; this is the Android 11 rule.
        float lightness = 0;
        int darkPixels = 0;
        for (int pixel : pixels) {
            int r = Color.red(pixel), g = Color.green(pixel), b = Color.blue(pixel);
            lightness += (Math.max(r, Math.max(g, b)) + Math.min(r, Math.min(g, b))) / 510f;
            if ((Color.luminance(pixel) + 0.05f) / 0.05f <= 6) darkPixels++;
        }
        boolean darkIcons = lightness / pixels.length > 0.75f && darkPixels < (int) (pixels.length * 0.025f);
        setStatusBarIcons(darkIcons);
    }

    private static void drawBlurSample(Canvas canvas, ImageView view) {
        float alpha = view.getAlpha();
        if (alpha == 0f) return;
        if (alpha < 1f) canvas.saveLayerAlpha(null, Math.round(255 * alpha));
        view.draw(canvas);
        if (alpha < 1f) canvas.restore();
    }

    private void setStatusBarIcons(boolean dark) {
        View decor = getWindow().getDecorView();
        int flags = decor.getSystemUiVisibility() & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR & ~DARK_STATUS_BAR;
        decor.setSystemUiVisibility(flags | (dark ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : DARK_STATUS_BAR));
    }

    private void updateDock() {
        if (favoritePanel == null) return;
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        AtlasTheme.Palette palette = AtlasTheme.palette(this);
        int surface = BuiltInWidgets.surface(this, palette.surface, prefs, DOCK_OPACITY, DOCK_WIDGET_ID);
        favoritePanel.setBackground(AtlasTheme.cardDrawable(this, surface, 32, palette));
    }

    private Rect dockInset() {
        return AppWidgetHostView.getDefaultPaddingForWidget(this, getComponentName(), null);
    }

    private void chooseWidget() {
        chooseWidget(null);
    }

    private void chooseWidget(WidgetPlacement stackTarget) {
        PackageManager pm = getPackageManager();
        List<AppWidgetProviderInfo> providers = widgetManager.getInstalledProviders();
        providers.forEach(this::fitFixedWidget);
        if (stackTarget != null) providers.removeIf(provider -> !fitsStack(stackTarget, provider));
        int[] builtIns = stackTarget == null
                ? new int[]{CLOCK_WIDGET_ID, DOCK_WIDGET_ID, VOLUME_WIDGET_ID, CONNECTIVITY_WIDGET_ID, TEXT_WIDGET_ID, INFO_WIDGET_ID, ENGINE_HOURS_WIDGET_ID, FUEL_WIDGET_ID, SYSTEM_UI_BARS_WIDGET_ID}
                : new int[]{CLOCK_WIDGET_ID, VOLUME_WIDGET_ID, CONNECTIVITY_WIDGET_ID, TEXT_WIDGET_ID, INFO_WIDGET_ID, ENGINE_HOURS_WIDGET_ID, FUEL_WIDGET_ID, SYSTEM_UI_BARS_WIDGET_ID};
        Collator collator = Collator.getInstance(Locale.getDefault());
        Collections.sort(providers, (a, b) -> collator.compare(String.valueOf(a.loadLabel(pm)), String.valueOf(b.loadLabel(pm))));

        AtlasTheme.Palette palette = AtlasTheme.palette(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22), dp(18), dp(22), dp(12));
        content.setBackground(AtlasTheme.panelDrawable(this, 30, palette));

        Dialog dialog = new Dialog(this);
        widgetPicker = dialog;
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        String title = stackTarget == null ? "Добавить на стол" : "Добавить в стак";
        titleRow.addView(label(title, 22, palette.text, true), new LinearLayout.LayoutParams(0, -2, 1));
        Button close = AllAppsActivity.createCloseButton(this, palette, "Закрыть список виджетов", dialog::dismiss);
        titleRow.addView(close, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-1, dp(56));
        titleParams.bottomMargin = dp(10);
        content.addView(titleRow, titleParams);

        WidgetGrid cells = widgetGrid();
        String[] builtInTitles = new String[builtIns.length];
        for (int i = 0; i < builtIns.length; i++) builtInTitles[i] = builtInPickerTitle(builtIns[i]);
        String[] providerTitles = new String[providers.size()];
        String[] providerDetails = new String[providers.size()];
        for (int i = 0; i < providers.size(); i++) {
            AppWidgetProviderInfo provider = providers.get(i);
            providerTitles[i] = String.valueOf(provider.loadLabel(pm));
            String details = provider.provider.getPackageName();
            try {
                CharSequence appLabel = pm.getApplicationLabel(pm.getApplicationInfo(details, 0));
                // The OneOS media widget app has an empty label.
                if (!TextUtils.isEmpty(appLabel)) details = String.valueOf(appLabel);
            } catch (PackageManager.NameNotFoundException ignored) { }
            if (cells != null && stackTarget == null) {
                Point padding = widgetPaddingDp(provider);
                int width = pxToDp(Math.max(provider.minWidth, provider.minResizeWidth)) + padding.x;
                int height = pxToDp(Math.max(provider.minHeight, provider.minResizeHeight)) + padding.y;
                details += " · " + cells.initialSpan(width, cells.cellWidth, cells.columns) + "×" +
                        cells.initialSpan(height, cells.cellHeight, cells.rows);
            }
            providerDetails[i] = details;
        }

        List<int[]> visibleWidgets = new ArrayList<>();
        Bitmap[] previews = new Bitmap[providers.size()];
        BaseAdapter adapter = new BaseAdapter() {
            @Override public int getCount() { return visibleWidgets.size(); }
            @Override public Object getItem(int position) { return visibleWidgets.get(position); }
            @Override public long getItemId(int position) { return position; }
            @Override public View getView(int position, View old, ViewGroup parent) {
                int[] item = visibleWidgets.get(position);
                if (item[0] == 0) {
                    int idx = item[1];
                    return widgetPreviewTile(builtInPickerPreview(builtIns[idx]), builtInTitles[idx], "AtlasLauncher");
                }
                int providerIndex = item[1];
                ImageView image = new ImageView(HomeActivity.this);
                image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                image.setImageBitmap(previews[providerIndex]);
                return widgetPreviewTile(image, providerTitles[providerIndex], providerDetails[providerIndex]);
            }
        };

        LinearLayout widgetsTab = new LinearLayout(this);
        widgetsTab.setOrientation(LinearLayout.VERTICAL);
        String[] widgetQuery = {""};
        int[] widgetFilter = {0}; // 0 = all, 1 = AtlasLauncher, 2 = third-party
        TextView emptyWidgets = AllAppsActivity.createEmptyLabel(this, palette, "Ничего не найдено");
        Runnable refreshWidgets = () -> {
            String q = widgetQuery[0].trim().toLowerCase(Locale.getDefault());
            visibleWidgets.clear();
            if (widgetFilter[0] != 2) {
                for (int i = 0; i < builtIns.length; i++) {
                    if (q.isEmpty() || builtInTitles[i].toLowerCase(Locale.getDefault()).contains(q)
                            || "atlaslauncher".contains(q)) {
                        visibleWidgets.add(new int[]{0, i});
                    }
                }
            }
            if (widgetFilter[0] != 1) {
                for (int i = 0; i < providers.size(); i++) {
                    if (q.isEmpty() || providerTitles[i].toLowerCase(Locale.getDefault()).contains(q)
                            || providerDetails[i].toLowerCase(Locale.getDefault()).contains(q)) {
                        visibleWidgets.add(new int[]{1, i});
                    }
                }
            }
            adapter.notifyDataSetChanged();
            emptyWidgets.setVisibility(visibleWidgets.isEmpty() ? View.VISIBLE : View.GONE);
        };

        AllAppsActivity.SearchBar widgetSearch = AllAppsActivity.createSearchBar(this, palette,
                "Поиск виджетов", View.NO_ID, q -> {
                    widgetQuery[0] = q;
                    refreshWidgets.run();
                });
        LinearLayout.LayoutParams widgetSearchParams = new LinearLayout.LayoutParams(-1, dp(54));
        widgetSearchParams.bottomMargin = dp(10);
        widgetsTab.addView(widgetSearch.container, widgetSearchParams);

        LinearLayout filterRow = new LinearLayout(this);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] filterLabels = {"Все", "AtlasLauncher", "Сторонние"};
        Button[] filterButtons = new Button[filterLabels.length];
        for (int i = 0; i < filterLabels.length; i++) {
            int mode = i;
            Button chip = new Button(this);
            chip.setText(filterLabels[i]);
            chip.setAllCaps(false);
            chip.setTextSize(14);
            chip.setIncludeFontPadding(false);
            chip.setMinimumWidth(0);
            chip.setMinWidth(0);
            chip.setMinimumHeight(0);
            chip.setMinHeight(0);
            chip.setPadding(dp(16), 0, dp(16), 0);
            styleFilterChip(chip, mode == 0, palette);
            chip.setOnClickListener(v -> {
                widgetFilter[0] = mode;
                for (int j = 0; j < filterButtons.length; j++) styleFilterChip(filterButtons[j], j == mode, palette);
                refreshWidgets.run();
            });
            filterButtons[i] = chip;
            LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(-2, dp(38));
            if (i > 0) chipParams.leftMargin = dp(8);
            filterRow.addView(chip, chipParams);
        }
        LinearLayout.LayoutParams filterParams = new LinearLayout.LayoutParams(-1, -2);
        filterParams.bottomMargin = dp(10);
        widgetsTab.addView(filterRow, filterParams);

        FrameLayout widgetListHost = new FrameLayout(this);
        GridView grid = new GridView(this);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(dp(WIDGET_PREVIEW_DP + 40));
        grid.setHorizontalSpacing(dp(10));
        grid.setVerticalSpacing(dp(10));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalScrollBarEnabled(false);
        grid.setClipToPadding(false);
        grid.setPadding(0, dp(4), 0, dp(16));
        grid.setVerticalFadingEdgeEnabled(true);
        grid.setFadingEdgeLength(dp(20));
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((parent, view, position, id) -> {
            int[] item = visibleWidgets.get(position);
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(content.getWindowToken(), 0);
            dialog.dismiss();
            if (item[0] == 1) {
                addProviderWidget(providers.get(item[1]), stackTarget);
                return;
            }
            switch (builtIns[item[1]]) {
                case CLOCK_WIDGET_ID: addClockWidget(stackTarget); break;
                case DOCK_WIDGET_ID: addDockWidget(); break;
                case VOLUME_WIDGET_ID:
                    addButtonsWidget(VOLUME_WIDGET_ID, 3 * WIDGET_SIZE_UNIT_DP, "Недостаточно места для громкости", stackTarget);
                    break;
                case CONNECTIVITY_WIDGET_ID:
                    addButtonsWidget(CONNECTIVITY_WIDGET_ID, 4 * WIDGET_SIZE_UNIT_DP, "Недостаточно места для Wi-Fi и Bluetooth", stackTarget);
                    break;
                case TEXT_WIDGET_ID:
                    addButtonsWidget(TEXT_WIDGET_ID, 3 * WIDGET_SIZE_UNIT_DP, "Недостаточно места для текста", stackTarget);
                    break;
                case INFO_WIDGET_ID:
                    addButtonsWidget(INFO_WIDGET_ID, 4 * WIDGET_SIZE_UNIT_DP, 2 * WIDGET_SIZE_UNIT_DP,
                            "Недостаточно места для инфопанели", stackTarget);
                    break;
                case ENGINE_HOURS_WIDGET_ID:
                    addButtonsWidget(ENGINE_HOURS_WIDGET_ID, 3 * WIDGET_SIZE_UNIT_DP,
                            Math.round(1.5f * WIDGET_SIZE_UNIT_DP),
                            "Недостаточно места для моточасов", stackTarget);
                    break;
                case FUEL_WIDGET_ID:
                    addButtonsWidget(FUEL_WIDGET_ID, 2 * WIDGET_SIZE_UNIT_DP, 2 * WIDGET_SIZE_UNIT_DP,
                            "Недостаточно места для топлива", stackTarget);
                    break;
                case SYSTEM_UI_BARS_WIDGET_ID:
                    addButtonsWidget(SYSTEM_UI_BARS_WIDGET_ID, 2 * WIDGET_SIZE_UNIT_DP,
                            "Недостаточно места для баров OneOS", stackTarget);
                    break;
            }
        });
        widgetListHost.addView(grid, new FrameLayout.LayoutParams(-1, -1));
        widgetListHost.addView(emptyWidgets, new FrameLayout.LayoutParams(-1, -1));
        widgetsTab.addView(widgetListHost, new LinearLayout.LayoutParams(-1, 0, 1));
        refreshWidgets.run();

        FrameLayout tabBody = new FrameLayout(this);
        tabBody.addView(widgetsTab, new FrameLayout.LayoutParams(-1, -1));

        boolean[] draggingFromPicker = {false};
        if (stackTarget == null) {
            LinearLayout tabsTrack = new LinearLayout(this);
            tabsTrack.setOrientation(LinearLayout.HORIZONTAL);
            tabsTrack.setPadding(dp(4), dp(4), dp(4), dp(4));
            tabsTrack.setBackground(AtlasTheme.inputDrawable(this, 18, palette));
            String[] titles = {"Виджеты", "Приложения", "Ярлыки"};
            for (int i = 0; i < titles.length; i++) {
                int index = i;
                if (i > 0) {
                    LinearLayout tab = buildPickerAppsTab(dialog, content, palette, draggingFromPicker, i == 2);
                    tab.setVisibility(View.GONE);
                    tabBody.addView(tab, new FrameLayout.LayoutParams(-1, -1));
                }
                Button button = createTabButton(titles[i]);
                styleSoftPill(button, i == 0, palette, 14);
                button.setOnClickListener(v -> {
                    for (int j = 0; j < titles.length; j++) {
                        styleSoftPill((Button) tabsTrack.getChildAt(j), j == index, palette, 14);
                        tabBody.getChildAt(j).setVisibility(j == index ? View.VISIBLE : View.GONE);
                    }
                    getSystemService(InputMethodManager.class).hideSoftInputFromWindow(content.getWindowToken(), 0);
                });
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(44), 1);
                if (i > 0) params.leftMargin = dp(4);
                tabsTrack.addView(button, params);
            }
            LinearLayout.LayoutParams tabsParams = new LinearLayout.LayoutParams(-1, -2);
            tabsParams.bottomMargin = dp(12);
            content.addView(tabsTrack, tabsParams);

            content.setOnDragListener((view, event) -> {
                if (!draggingFromPicker[0]) return false;
                if (event.getAction() == DragEvent.ACTION_DRAG_ENDED) {
                    draggingFromPicker[0] = false;
                    AllAppsActivity.draggedShortcut = null;
                    dialog.dismiss();
                }
                return event.getAction() != DragEvent.ACTION_DROP;
            });
        }
        content.addView(tabBody, new LinearLayout.LayoutParams(-1, 0, 1));

        // Preview images can be large bitmaps, so decode and downscale them off the UI thread.
        ExecutorService loader = Executors.newSingleThreadExecutor();
        dialog.setOnDismissListener(d -> {
            loader.shutdownNow();
            if (draggingFromPicker[0]) {
                draggingFromPicker[0] = false;
                AllAppsActivity.draggedShortcut = null;
            }
            if (widgetPicker == dialog) widgetPicker = null;
        });
        int density = getResources().getDisplayMetrics().densityDpi;
        for (int i = 0; i < providers.size(); i++) {
            int index = i;
            loader.execute(() -> {
                AppWidgetProviderInfo provider = providers.get(index);
                Drawable drawable = provider.loadPreviewImage(this, density);
                if (drawable == null) drawable = provider.loadIcon(this, density);
                Bitmap bitmap = drawable == null ? null : previewBitmap(drawable);
                runOnUiThread(() -> {
                    previews[index] = bitmap;
                    adapter.notifyDataSetChanged();
                });
            });
        }
        dialog.setContentView(content);
        dialog.show();
        AllAppsActivity.styleOverlayWindow(dialog.getWindow(), this);
    }

    private Button createTabButton(String title) {
        Button b = new Button(this);
        b.setText(title);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setIncludeFontPadding(false);
        b.setMinimumWidth(0);
        b.setMinWidth(0);
        b.setMinimumHeight(0);
        b.setMinHeight(0);
        b.setPadding(dp(12), 0, dp(12), 0);
        return b;
    }

    private void styleSoftPill(Button button, boolean selected, AtlasTheme.Palette palette, int radiusDp) {
        button.setSelected(selected);
        button.setTextColor(selected ? palette.softContent : palette.textMuted);
        button.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        Drawable bg = selected
                ? roundStroke(palette.softTile, withAlpha(palette.accent, 110), dp(1), radiusDp)
                : null;
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(palette.ripple),
                bg, round(Color.WHITE, Color.TRANSPARENT, radiusDp)));
    }

    private void styleFilterChip(Button chip, boolean selected, AtlasTheme.Palette palette) {
        chip.setSelected(selected);
        chip.setTextColor(selected ? palette.softContent : palette.textMuted);
        chip.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        Drawable bg = selected
                ? roundStroke(palette.softTile, withAlpha(palette.accent, 110), dp(1), 19)
                : AtlasTheme.inputDrawable(this, 19, palette);
        chip.setBackground(new RippleDrawable(ColorStateList.valueOf(palette.ripple), bg, null));
    }

    private String builtInPickerTitle(int id) {
        switch (id) {
            case CLOCK_WIDGET_ID: return "Часы";
            case DOCK_WIDGET_ID: return "Док приложений";
            case VOLUME_WIDGET_ID: return "Громкость";
            case CONNECTIVITY_WIDGET_ID: return "Wi-Fi и Bluetooth";
            case TEXT_WIDGET_ID: return "Текст";
            case INFO_WIDGET_ID: return "Инфопанель";
            case ENGINE_HOURS_WIDGET_ID: return "Моточасы";
            case FUEL_WIDGET_ID: return "Топливо";
            case SYSTEM_UI_BARS_WIDGET_ID: return "Бары OneOS";
            default: return "Виджет";
        }
    }

    private View builtInPickerPreview(int id) {
        switch (id) {
            case CLOCK_WIDGET_ID: return clockPreview();
            case DOCK_WIDGET_ID: return dockPreview();
            case VOLUME_WIDGET_ID: return volumePreview();
            case CONNECTIVITY_WIDGET_ID: return connectivityPreview();
            case TEXT_WIDGET_ID: return textPreview();
            case INFO_WIDGET_ID: return infoPreview();
            case ENGINE_HOURS_WIDGET_ID: return engineHoursPreview();
            case FUEL_WIDGET_ID: return fuelPreview();
            case SYSTEM_UI_BARS_WIDGET_ID: return systemUiBarsPreview();
            default: return new View(this);
        }
    }

    /** Tint and blur of the wallpaper behind the page in view; each choice shows at once. */
    private void choosePageBackdrop() {
        int page = currentPage;
        AtlasTheme.Palette palette = AtlasTheme.palette(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22), dp(20), dp(22), dp(24));
        content.setBackground(AtlasTheme.cardDrawable(this, palette.surface, 32, palette));
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(label("Фон этого стола", 24, palette.text, true), new LinearLayout.LayoutParams(0, -2, 1));
        Button close = neutralButton("×");
        close.setContentDescription("Закрыть");
        close.setTextSize(22);
        close.setOnClickListener(v -> dialog.dismiss());
        titleRow.addView(close, new LinearLayout.LayoutParams(dp(64), dp(64)));
        content.addView(titleRow, new LinearLayout.LayoutParams(-1, dp(76)));
        addBackdropLevels(content, "Тонирование", page, 0);
        TextView tintNote = label("Днём — молочное, ночью — тёмное", 15, palette.textMuted, false);
        LinearLayout.LayoutParams tintNoteParams = new LinearLayout.LayoutParams(-1, -2);
        tintNoteParams.topMargin = dp(6);
        content.addView(tintNote, tintNoteParams);
        addBackdropLevels(content, "Размытие", page, 1);
        if (animatedWallpaper()) {
            TextView note = label("Видео и анимированный фон не размываются", 15, palette.textMuted, false);
            LinearLayout.LayoutParams noteParams = new LinearLayout.LayoutParams(-1, -2);
            noteParams.topMargin = dp(10);
            content.addView(note, noteParams);
        }
        dialog.setContentView(content);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            // The desktop behind shows each choice as it is made.
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - dp(32), dp(720)), -2);
        }
    }

    /** A titled row of off, weak and strong for one of a page's levels. */
    private void addBackdropLevels(LinearLayout content, String title, int page, int kind) {
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-1, -2);
        titleParams.topMargin = dp(12);
        titleParams.bottomMargin = dp(8);
        content.addView(label(title, 17, AtlasTheme.palette(this).text, true), titleParams);
        LinearLayout row = new LinearLayout(this);
        String[] names = {"Выкл", "Слабое", "Сильное"};
        Button[] segments = new Button[names.length];
        for (int level = 0; level < names.length; level++) {
            int chosen = level;
            Button segment = neutralButton(names[level]);
            segment.setOnClickListener(v -> {
                while (pageBackdrops.size() <= page) pageBackdrops.add(new int[2]);
                pageBackdrops.get(page)[kind] = chosen;
                savePageBackdrops();
                for (int i = 0; i < segments.length; i++) selectSegment(segments[i], i == chosen);
            });
            segments[level] = segment;
            selectSegment(segment, level == pageBackdrop(page)[kind]);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(64), 1);
            if (level > 0) params.leftMargin = dp(8);
            row.addView(segment, params);
        }
        content.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private void selectSegment(Button segment, boolean selected) {
        AtlasTheme.Palette palette = AtlasTheme.palette(this);
        segment.setSelected(selected);
        segment.setTextColor(selected ? palette.onAccent : palette.text);
        segment.setBackground(new RippleDrawable(ColorStateList.valueOf(palette.ripple),
                round(selected ? palette.accent : palette.raised, Color.TRANSPARENT, 20), null));
    }

    private View widgetPreviewTile(View preview, String title, String details) {
        AtlasTheme.Palette palette = AtlasTheme.palette(this);
        boolean night = AtlasTheme.isConfigurationNight(this);
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(10), dp(10), dp(10), dp(12));
        tile.setBackground(new RippleDrawable(ColorStateList.valueOf(palette.ripple),
                AtlasTheme.inputDrawable(this, 20, palette), null));
        tile.setContentDescription(title);
        FrameLayout frame = new FrameLayout(this);
        frame.setPadding(dp(8), dp(8), dp(8), dp(8));
        frame.setBackground(round(withAlpha(palette.tileOff, night ? 150 : 120), Color.TRANSPARENT, 14));
        frame.addView(preview, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        tile.addView(frame, new LinearLayout.LayoutParams(-1, dp(WIDGET_PREVIEW_DP)));
        TextView titleView = label(title, 15, palette.text, true);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-1, -2);
        titleParams.topMargin = dp(10);
        tile.addView(titleView, titleParams);
        TextView detailsView = label(details, 13, palette.textMuted, false);
        detailsView.setSingleLine(true);
        detailsView.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams detailsParams = new LinearLayout.LayoutParams(-1, -2);
        detailsParams.topMargin = dp(2);
        tile.addView(detailsView, detailsParams);
        tile.setLayoutParams(new android.widget.AbsListView.LayoutParams(-1, -2));
        return tile;
    }

    private Bitmap previewBitmap(Drawable drawable) {
        int limit = dp(WIDGET_PREVIEW_DP) * 2;
        int width = drawable.getIntrinsicWidth() > 0 ? drawable.getIntrinsicWidth() : limit;
        int height = drawable.getIntrinsicHeight() > 0 ? drawable.getIntrinsicHeight() : limit;
        float scale = Math.min(1f, (float) limit / Math.max(width, height));
        Bitmap bitmap = Bitmap.createBitmap(Math.max(1, Math.round(width * scale)),
                Math.max(1, Math.round(height * scale)), Bitmap.Config.ARGB_8888);
        drawable.setBounds(0, 0, bitmap.getWidth(), bitmap.getHeight());
        drawable.draw(new Canvas(bitmap));
        return bitmap;
    }

    private View clockPreview() {
        AtlasTheme.Palette palette = AtlasTheme.palette(this);
        LinearLayout group = new LinearLayout(this);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setGravity(Gravity.CENTER);
        TextClock time = new TextClock(this);
        time.setFormat24Hour("HH:mm");
        time.setFormat12Hour("h:mm");
        time.setTextSize(44);
        time.setTextColor(palette.text);
        group.addView(time);
        TextClock date = new TextClock(this);
        date.setFormat24Hour("EEE, d MMM");
        date.setFormat12Hour("EEE, d MMM");
        date.setTextSize(14);
        date.setTextColor(palette.textMuted);
        group.addView(date);
        return group;
    }

    private View dockPreview() {
        AtlasTheme.Palette palette = AtlasTheme.palette(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setGravity(Gravity.CENTER);
        panel.setPadding(dp(8), dp(8), dp(8), dp(8));
        panel.setBackground(round(palette.raised, Color.TRANSPARENT, 20));
        List<AppEntry> shown = new ArrayList<>();
        for (String favorite : favorites) {
            AppEntry app = findApp(favorite);
            if (app != null && shown.size() < 2) shown.add(app);
        }
        for (AppEntry app : apps) if (shown.size() < 2 && !shown.contains(app)) shown.add(app);
        List<Drawable> icons = new ArrayList<>();
        for (AppEntry app : shown) icons.add(app.icon);
        icons.add(getDrawable(R.drawable.ic_apps));
        for (Drawable icon : icons) {
            ImageView image = new ImageView(this);
            image.setImageDrawable(icon);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(40), dp(40));
            params.setMargins(dp(4), 0, dp(4), 0);
            panel.addView(image, params);
        }
        FrameLayout frame = new FrameLayout(this);
        frame.addView(panel, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        return frame;
    }

    private View volumePreview() {
        return buttonsPreview(BuiltInWidgets.createVolume(this, new WidgetPlacement(newBuiltInId(VOLUME_WIDGET_ID), 0, 0, 240, 80)));
    }

    private View connectivityPreview() {
        return buttonsPreview(BuiltInWidgets.createConnectivity(this, new WidgetPlacement(newBuiltInId(CONNECTIVITY_WIDGET_ID), 0, 0, 240, 80)));
    }

    private View textPreview() {
        View text = BuiltInWidgets.createText(this, new WidgetPlacement(newBuiltInId(TEXT_WIDGET_ID), 0, 0, 240, 80));
        FrameLayout frame = new FrameLayout(this);
        frame.addView(text, new FrameLayout.LayoutParams(-1, dp(80), Gravity.CENTER));
        return frame;
    }

    private View infoPreview() {
        View view = InfoWidgets.createInfoPreview(this,
                new WidgetPlacement(newBuiltInId(INFO_WIDGET_ID), 0, 0, 200, 128));
        FrameLayout frame = new FrameLayout(this);
        frame.addView(view, new FrameLayout.LayoutParams(-1, dp(128), Gravity.CENTER));
        return frame;
    }

    private View engineHoursPreview() {
        View view = InfoWidgets.createEngineHours(this,
                new WidgetPlacement(newBuiltInId(ENGINE_HOURS_WIDGET_ID), 0, 0, 200, 110),
                InfoWidgets.demoSnapshot());
        FrameLayout frame = new FrameLayout(this);
        frame.addView(view, new FrameLayout.LayoutParams(-1, dp(110), Gravity.CENTER));
        return frame;
    }

    private View fuelPreview() {
        View view = FuelWidget.create(this,
                new WidgetPlacement(newBuiltInId(FUEL_WIDGET_ID), 0, 0, 128, 128),
                InfoWidgets.demoSnapshot());
        FrameLayout frame = new FrameLayout(this);
        frame.addView(view, new FrameLayout.LayoutParams(dp(128), dp(128), Gravity.CENTER));
        return frame;
    }

    private View systemUiBarsPreview() {
        View view = SystemUiBarsWidget.createPreview(this,
                new WidgetPlacement(newBuiltInId(SYSTEM_UI_BARS_WIDGET_ID), 0, 0, 200, 80));
        FrameLayout frame = new FrameLayout(this);
        frame.addView(view, new FrameLayout.LayoutParams(-1, dp(80), Gravity.CENTER));
        return frame;
    }

    private View buttonsPreview(View view) {
        LinearLayout panel = (LinearLayout) view;
        // The tile itself picks the widget.
        for (int i = 0; i < panel.getChildCount(); i++) {
            panel.getChildAt(i).setClickable(false);
            panel.getChildAt(i).setLongClickable(false);
        }
        FrameLayout frame = new FrameLayout(this);
        frame.addView(panel, new FrameLayout.LayoutParams(-1, dp(80), Gravity.CENTER));
        return frame;
    }

    private void addProviderWidget(AppWidgetProviderInfo provider, WidgetPlacement stackTarget) {
        pendingStackTargetId = stackTarget == null ? AppWidgetManager.INVALID_APPWIDGET_ID : stackTarget.id;
        pendingWidgetId = widgetHost.allocateAppWidgetId();
        boolean allowed = widgetManager.bindAppWidgetIdIfAllowed(pendingWidgetId, provider.provider);
        LauncherPermissions.recordWidgetGrant(this, allowed);
        if (allowed) {
            configureWidget(provider);
        } else {
            Intent bind = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND);
            bind.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendingWidgetId);
            bind.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider.provider);
            try { startActivityForResult(bind, BIND_WIDGET); }
            catch (ActivityNotFoundException | SecurityException e) { cancelPendingWidget(); showBindUnavailable(); }
        }
    }

    // Some OneOS firmware has no system dialog that allows binding; only ADB can grant it.
    private void showBindUnavailable() {
        Toast.makeText(this, "Привязка виджетов не разрешена. Нажмите «Выдать всё автоматически» в разделе «Система» или выполните:\n"
                + "adb shell appwidget grantbind --package "
                + getPackageName() + " --user 0", Toast.LENGTH_LONG).show();
    }

    private void configureWidget(AppWidgetProviderInfo provider) {
        if (provider.configure == null) {
            finishAddingWidget();
            return;
        }
        WidgetPlacement target = pendingStackTarget();
        if (target != null) {
            Rect padding = AppWidgetHostView.getDefaultPaddingForWidget(this, provider.provider, null);
            int width = Math.max(0, target.width - pxToDp(padding.left + padding.right));
            int height = Math.max(0, target.height - pxToDp(padding.top + padding.bottom));
            Bundle size = new Bundle();
            size.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width);
            size.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, width);
            size.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height);
            size.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height);
            widgetManager.updateAppWidgetOptions(pendingWidgetId, size);
        }
        try { startConfigureActivity(pendingWidgetId, provider.configure, CONFIGURE_WIDGET); }
        catch (ActivityNotFoundException | SecurityException e) { cancelPendingWidget(); Toast.makeText(this, "Настройка виджета недоступна", Toast.LENGTH_SHORT).show(); }
    }

    private void reconfigureWidget(WidgetPlacement placement) {
        AppWidgetProviderInfo info = widgetManager.getAppWidgetInfo(placement.id);
        try { startConfigureActivity(placement.id, info == null ? null : info.configure, RECONFIGURE_WIDGET); }
        catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "Настройка виджета недоступна", Toast.LENGTH_SHORT).show();
        }
    }

    private void startConfigureActivity(int id, ComponentName configure, int request) {
        boolean exported = false;
        if (configure != null) {
            try { exported = getPackageManager().getActivityInfo(configure, 0).exported; }
            catch (PackageManager.NameNotFoundException ignored) { }
        }
        if (exported) {
            // OneOS silently drops the system PendingIntent the host API starts it with; the setup screen never shows.
            startActivityForResult(new Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
                    .setComponent(configure).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id), request);
        } else {
            // The host API also opens configuration activities that are not exported.
            widgetHost.startAppWidgetConfigureActivityForResult(this, id, 0, request, null);
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == CREATE_SHORTCUT) {
            Point slot = pendingShortcutSlot;
            int page = pendingShortcutPage;
            pendingShortcutSlot = null;
            if (result == RESULT_OK && slot != null) widgetRow.post(() -> finishShortcut(data, slot, page));
            return;
        }
        if (request == RECONFIGURE_WIDGET) {
            // Both Done and Back keep the existing ID and placement, even after recreation.
            setEditingWidgets(true);
            return;
        }
        if (request == BIND_WIDGET) {
            if (result != RESULT_OK) { cancelPendingWidget(); return; }
            int id = data == null ? pendingWidgetId : data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendingWidgetId);
            pendingWidgetId = id;
            AppWidgetProviderInfo provider = widgetManager.getAppWidgetInfo(id);
            if (provider != null) configureWidget(provider);
            else cancelPendingWidget();
        } else if (request == CONFIGURE_WIDGET) {
            if (result == RESULT_OK) finishAddingWidget();
            else cancelPendingWidget();
        }
    }

    private void addClockWidget(WidgetPlacement stackTarget) {
        WidgetGrid grid = widgetGrid();
        if (grid == null) return;
        int columns = grid.span(4 * WIDGET_SIZE_UNIT_DP, grid.cellWidth, grid.columns);
        int rows = grid.span(2 * WIDGET_SIZE_UNIT_DP, grid.cellHeight, grid.rows);
        WidgetPlacement placement = new WidgetPlacement(newBuiltInId(CLOCK_WIDGET_ID), 0, 0,
                columns * grid.cellWidth, rows * grid.cellHeight);
        if (stackTarget != null) {
            if (addToStack(stackTarget, placement)) {
                saveWidgets();
                showWidgets();
            }
            return;
        }
        compactClockWidget(placement, grid);
        columns = grid.span(placement.width, grid.cellWidth, grid.columns);
        Point slot = findGridSlot(grid, 0, 0, columns, rows, onPage(widgets, currentPage));
        if (slot == null) {
            Toast.makeText(this, "Недостаточно места для часов", Toast.LENGTH_SHORT).show();
            return;
        }
        setGridPlacement(placement, grid, slot, columns, rows);
        placement.page = currentPage;
        widgets.add(placement);
        saveWidgets();
        showWidgets();
    }

    private WidgetPlacement newDockPlacement(WidgetGrid grid) {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        // Approximate the preferred tile width in a one-row dock, including space between icons.
        int tileWidth = prefs.getBoolean(DOCK_LABELS, true) ? 64 : 88;
        int tiles = favorites.size() + (prefs.getBoolean(DOCK_APPS, true) ? 1 : 0);
        Rect inset = dockInset();
        int width = tiles * tileWidth + (favorites.isEmpty() ? DOCK_HINT_DP : 0)
                + 2 * DOCK_SIDE_PADDING_DP + pxToDp(inset.left + inset.right);
        int columns = grid.initialSpan(Math.max(2 * WIDGET_SIZE_UNIT_DP, width), grid.cellWidth, grid.columns);
        int rows = grid.span(WIDGET_SIZE_UNIT_DP, grid.cellHeight, grid.rows);
        int x = (grid.columns - columns) * grid.cellWidth / 2;
        int y = Math.max(0, grid.height - 2 * WIDGET_SIZE_UNIT_DP);
        Point slot = findGridSlot(grid, x, y, columns, rows, onPage(widgets, currentPage));
        if (slot == null) return null;
        WidgetPlacement placement = new WidgetPlacement(DOCK_WIDGET_ID, 0, 0, 0, 0);
        setGridPlacement(placement, grid, slot, columns, rows);
        placement.page = currentPage;
        return placement;
    }

    private void addDockWidget() {
        for (WidgetPlacement placement : widgets) {
            if (placement.id == DOCK_WIDGET_ID) {
                Toast.makeText(this, "Док уже добавлен", Toast.LENGTH_SHORT).show();
                return;
            }
        }
        WidgetGrid grid = widgetGrid();
        if (grid == null) return;
        WidgetPlacement placement = newDockPlacement(grid);
        if (placement == null) {
            Toast.makeText(this, "Недостаточно места для дока", Toast.LENGTH_SHORT).show();
            return;
        }
        widgets.add(placement);
        saveWidgets();
        showWidgets();
    }

    private void addButtonsWidget(int kind, int widthDp, String noRoom, WidgetPlacement stackTarget) {
        addButtonsWidget(kind, widthDp, WIDGET_SIZE_UNIT_DP, noRoom, stackTarget);
    }

    private void addButtonsWidget(int kind, int widthDp, int heightDp, String noRoom, WidgetPlacement stackTarget) {
        WidgetGrid grid = widgetGrid();
        if (grid == null) return;
        WidgetPlacement placement = new WidgetPlacement(newBuiltInId(kind), 0, 0, 0, 0);
        if (stackTarget != null) {
            if (addToStack(stackTarget, placement)) {
                saveWidgets();
                showWidgets();
            }
            return;
        }
        int columns = grid.span(widthDp, grid.cellWidth, grid.columns);
        int rows = grid.span(heightDp, grid.cellHeight, grid.rows);
        Point slot = findGridSlot(grid, 0, 0, columns, rows, onPage(widgets, currentPage));
        if (slot == null) {
            Toast.makeText(this, noRoom, Toast.LENGTH_SHORT).show();
            return;
        }
        setGridPlacement(placement, grid, slot, columns, rows);
        placement.page = currentPage;
        widgets.add(placement);
        saveWidgets();
        showWidgets();
    }

    private LinearLayout buildPickerAppsTab(Dialog dialog, View dialogContent, AtlasTheme.Palette palette,
                                            boolean[] draggingFromPicker, boolean shortcuts) {
        LinearLayout tab = new LinearLayout(this);
        tab.setOrientation(LinearLayout.VERTICAL);
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        int iconShape = DesktopShortcuts.resolveStyle(prefs, 0).shape;

        List<AppEntry> allEntries;
        if (shortcuts) {
            allEntries = new ArrayList<>();
            PackageManager pm = getPackageManager();
            for (ResolveInfo info : GestureShortcut.providers(this)) {
                ActivityInfo activity = info.activityInfo;
                allEntries.add(new AppEntry(new ComponentName(activity.packageName, activity.name),
                        info.loadLabel(pm).toString(), info.loadIcon(pm), true));
            }
        } else {
            allEntries = apps.isEmpty() ? queryApps(this) : new ArrayList<>(apps);
        }
        List<AppEntry> filtered = new ArrayList<>(allEntries);
        TextView emptyView = AllAppsActivity.createEmptyLabel(this, palette,
                allEntries.isEmpty() ? "Нет доступных ярлыков" : "Ничего не найдено");
        if (allEntries.isEmpty()) emptyView.setVisibility(View.VISIBLE);
        BaseAdapter appsAdapter = new BaseAdapter() {
            @Override public int getCount() { return filtered.size(); }
            @Override public Object getItem(int position) { return filtered.get(position); }
            @Override public long getItemId(int position) { return position; }
            @Override public View getView(int position, View old, ViewGroup parent) {
                View tile = AllAppsActivity.createAppTile(HomeActivity.this, palette,
                        filtered.get(position), iconShape, AllAppsActivity.ICON_DP);
                tile.setLayoutParams(new android.widget.AbsListView.LayoutParams(-1, dp(AllAppsActivity.ICON_DP + 62)));
                return tile;
            }
        };

        AllAppsActivity.SearchBar searchBar = AllAppsActivity.createSearchBar(this, palette,
                shortcuts ? "Поиск ярлыков" : "Поиск приложений", View.NO_ID, raw -> {
                    String query = raw.trim().toLowerCase(Locale.getDefault());
                    filtered.clear();
                    for (AppEntry entry : allEntries) {
                        if (entry.label.toLowerCase(Locale.getDefault()).contains(query)) filtered.add(entry);
                    }
                    appsAdapter.notifyDataSetChanged();
                    emptyView.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
                });
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(-1, dp(54));
        searchParams.bottomMargin = dp(8);
        tab.addView(searchBar.container, searchParams);

        TextView hint = label("Нажмите для добавления или перетащите на стол", 13, palette.textMuted, false);
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(-1, -2);
        hintParams.bottomMargin = dp(8);
        tab.addView(hint, hintParams);

        FrameLayout listHost = new FrameLayout(this);
        GridView appsGrid = AllAppsActivity.createAppsGrid(this);
        appsGrid.setAdapter(appsAdapter);
        appsGrid.setOnItemClickListener((parent, view, position, id) -> {
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(searchBar.input.getWindowToken(), 0);
            dialog.dismiss();
            addShortcutWidget(filtered.get(position));
        });
        appsGrid.setOnItemLongClickListener((parent, view, position, id) -> {
            AppEntry app = filtered.get(position);
            View icon = ((ViewGroup) view).getChildAt(0);
            ClipData clip = new ClipData("AtlasLauncher", new String[]{AllAppsActivity.SHORTCUT_DRAG_MIME}, new ClipData.Item(""));
            draggingFromPicker[0] = true;
            AllAppsActivity.draggedShortcut = app;
            if (!icon.startDragAndDrop(clip, new View.DragShadowBuilder(icon), null, View.DRAG_FLAG_GLOBAL)) {
                draggingFromPicker[0] = false;
                AllAppsActivity.draggedShortcut = null;
                return false;
            }
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(searchBar.input.getWindowToken(), 0);
            Window win = dialog.getWindow();
            if (win != null) {
                win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                win.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
            }
            dialogContent.setAlpha(0f);
            return true;
        });
        listHost.addView(appsGrid, new FrameLayout.LayoutParams(-1, -1));
        listHost.addView(emptyView, new FrameLayout.LayoutParams(-1, -1));
        tab.addView(listHost, new LinearLayout.LayoutParams(-1, 0, 1));
        return tab;
    }

    private Point shortcutDefaultSpan(WidgetGrid grid) {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        return new Point(
                grid.span(DesktopShortcuts.defaultWidthDp(prefs), grid.cellWidth, grid.columns),
                grid.span(DesktopShortcuts.defaultHeightDp(prefs), grid.cellHeight, grid.rows));
    }

    private void addShortcutWidget(AppEntry app) {
        WidgetGrid grid = widgetGrid();
        if (grid == null) return;
        Point size = shortcutDefaultSpan(grid);
        int columns = size.x;
        int rows = size.y;
        // Prefer placing below the top edit bar so a newly added shortcut is immediately visible.
        int wantedY = editingWidgets && grid.height > WIDGET_SIZE_UNIT_DP * 2 ? WIDGET_SIZE_UNIT_DP : 0;
        Point slot = findGridSlot(grid, 0, wantedY, columns, rows, onPage(widgets, currentPage));
        if (slot == null) {
            Toast.makeText(this, "Недостаточно места для ярлыка", Toast.LENGTH_SHORT).show();
            return;
        }
        beginShortcut(app, grid, slot, columns, rows);
    }

    private void beginShortcut(AppEntry app, WidgetGrid grid, Point slot, int columns, int rows) {
        if (!app.shortcutProvider) {
            placeShortcut(app.component.flattenToString(), grid, slot, columns, rows, currentPage, null);
            return;
        }
        pendingShortcutSlot = slot;
        pendingShortcutPage = currentPage;
        try {
            startActivityForResult(new Intent(Intent.ACTION_CREATE_SHORTCUT).setComponent(app.component), CREATE_SHORTCUT);
        } catch (ActivityNotFoundException | SecurityException error) {
            pendingShortcutSlot = null;
            Toast.makeText(this, "Ярлык недоступен", Toast.LENGTH_SHORT).show();
        }
    }

    private void finishShortcut(Intent data, Point slot, int page) {
        WidgetGrid grid = widgetGrid();
        if (grid == null) return;
        Point size = shortcutDefaultSpan(grid);
        int columns = size.x;
        int rows = size.y;
        if (page >= pages.size() || slot.x + columns > grid.columns || slot.y + rows > grid.rows
                || !gridSlotFree(grid, slot.x, slot.y, columns, rows, onPage(widgets, page))) {
            Toast.makeText(this, "Нет места для ярлыка", Toast.LENGTH_SHORT).show();
            return;
        }
        String action = DesktopShortcuts.readAction(this, data);
        if (action == null) {
            Toast.makeText(this, "Приложение не вернуло доступный ярлык", Toast.LENGTH_SHORT).show();
            return;
        }
        placeShortcut(action, grid, slot, columns, rows, page, data);
    }

    private void placeShortcut(String component, WidgetGrid grid, Point slot, int columns, int rows,
                               int page, Intent result) {
        WidgetPlacement placement = new WidgetPlacement(newBuiltInId(SHORTCUT_WIDGET_ID), 0, 0, 0, 0);
        placement.component = component;
        if (result != null) DesktopShortcuts.saveProviderIcon(this, placement.id, result);
        setGridPlacement(placement, grid, slot, columns, rows);
        placement.page = page;
        widgets.add(placement);
        saveWidgets();
        showWidgets();
        Toast.makeText(this, "Ярлык добавлен на рабочий стол", Toast.LENGTH_SHORT).show();
    }

    private boolean handleShortcutDrop(View desktop, DragEvent event) {
        int action = event.getAction();
        if (action == DragEvent.ACTION_DRAG_STARTED) {
            return AllAppsActivity.draggedShortcut != null
                    && event.getClipDescription().hasMimeType(AllAppsActivity.SHORTCUT_DRAG_MIME);
        }
        if (action != DragEvent.ACTION_DRAG_LOCATION) {
            clearShortcutDropOutline();
            shortcutDragEdge = 0;
        }
        if (action != DragEvent.ACTION_DRAG_LOCATION && action != DragEvent.ACTION_DROP) return true;
        AppEntry app = AllAppsActivity.draggedShortcut;
        WidgetGrid grid = widgetGrid();
        int gridTop = widgetRow.getPaddingTop();
        float x = event.getX() - widgetRow.getLeft();
        float y = event.getY() - widgetRow.getTop() - gridTop;
        if (app == null || grid == null || y < 0 || y >= dp(grid.height)) {
            clearShortcutDropOutline();
            return false;
        }
        Point size = shortcutDefaultSpan(grid);
        int columns = size.x;
        int rows = size.y;
        if (action == DragEvent.ACTION_DRAG_LOCATION) {
            int edge = event.getX() < dp(PAGE_EDGE_DP) ? -1
                    : event.getX() > desktop.getWidth() - dp(PAGE_EDGE_DP) ? 1 : 0;
            if (edge != shortcutDragEdge) {
                shortcutDragEdge = edge;
                int page = currentPage + edge;
                // One page per approach to the edge, so it is possible to drop there.
                if (edge != 0 && page >= 0 && page < pages.size()) snapToPage(page);
            }
        }
        // The finger holds the center of the shortcut. Snap its top-left to the nearest grid line.
        int column = Math.max(0, Math.min(grid.columns - columns,
                Math.round(x / dp(grid.cellWidth) - columns / 2f)));
        int row = Math.max(0, Math.min(grid.rows - rows,
                Math.round(y / dp(grid.cellHeight) - rows / 2f)));
        boolean fits = gridSlotFree(grid, column, row, columns, rows, onPage(widgets, currentPage));
        if (action == DragEvent.ACTION_DROP) {
            if (!fits) return false;
            if (widgetsHidden) setWidgetsHidden(false);
            beginShortcut(app, grid, new Point(column, row), columns, rows);
            return true;
        }
        int color = fits ? AtlasTheme.palette(this).accent : EDIT_DELETE_COLOR;
        if (shortcutDropOutline == null) {
            shortcutDropOutline = roundStroke(Color.TRANSPARENT, Color.TRANSPARENT, dp(2), EDIT_CORNER_DP);
            widgetRow.getOverlay().add(shortcutDropOutline);
        }
        shortcutDropOutline.setColor(withAlpha(color, 44));
        shortcutDropOutline.setStroke(dp(2), withAlpha(color, 210));
        shortcutDropOutline.setBounds(dp(column * grid.cellWidth), gridTop + dp(row * grid.cellHeight),
                dp((column + columns) * grid.cellWidth), gridTop + dp((row + rows) * grid.cellHeight));
        return true;
    }

    private void clearShortcutDropOutline() {
        if (shortcutDropOutline == null) return;
        widgetRow.getOverlay().remove(shortcutDropOutline);
        shortcutDropOutline = null;
    }

    private void launchShortcutComponent(String flattened) {
        if (flattened == null || flattened.isEmpty()) return;
        if (GestureShortcut.isShortcut(flattened)) {
            DesktopShortcuts.launch(this, flattened);
            return;
        }
        AppEntry found = findApp(flattened);
        if (found != null) {
            launch(found);
            return;
        }
        ComponentName component = ComponentName.unflattenFromString(flattened);
        if (component == null) return;
        try {
            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_LAUNCHER);
            intent.setComponent(component);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "Приложение недоступно", Toast.LENGTH_SHORT).show();
        }
    }

    private void finishAddingWidget() {
        if (pendingWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return;
        AppWidgetProviderInfo info = fitFixedWidget(widgetManager.getAppWidgetInfo(pendingWidgetId));
        if (info == null) { cancelPendingWidget(); return; }
        WidgetGrid grid = widgetGrid();
        if (grid == null) { widgetRow.post(this::finishAddingWidget); return; }
        if (pendingStackTargetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            WidgetPlacement target = pendingStackTarget();
            if (target == null || !fitsStack(target, info)) {
                cancelPendingWidget();
                Toast.makeText(this, "Виджет не помещается в стак", Toast.LENGTH_SHORT).show();
                return;
            }
            WidgetPlacement placement = new WidgetPlacement(pendingWidgetId, 0, 0, 0, 0);
            placement.provider = info.provider.flattenToString();
            if (!addToStack(target, placement)) {
                cancelPendingWidget();
                return;
            }
            pendingStackTargetId = AppWidgetManager.INVALID_APPWIDGET_ID;
            pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
            saveWidgets();
            showWidgets();
            return;
        }
        Point padding = widgetPaddingDp(info);
        int widgetWidth = pxToDp(Math.max(info.minWidth, info.minResizeWidth)) + padding.x;
        int widgetHeight = pxToDp(Math.max(info.minHeight, info.minResizeHeight)) + padding.y;
        WidgetPlacement placement = new WidgetPlacement(pendingWidgetId, 0, 0, widgetWidth, widgetHeight);
        int columns = grid.initialSpan(widgetWidth, grid.cellWidth, grid.columns);
        int rows = grid.initialSpan(widgetHeight, grid.cellHeight, grid.rows);
        Point slot = findGridSlot(grid, 0, 0, columns, rows, onPage(widgets, currentPage));
        if (slot == null) {
            cancelPendingWidget();
            Toast.makeText(this, "Недостаточно места для виджета", Toast.LENGTH_SHORT).show();
            return;
        }
        setGridPlacement(placement, grid, slot, columns, rows);
        placement.page = currentPage;
        placement.provider = info.provider.flattenToString();
        widgets.add(placement);
        pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
        saveWidgets();
        showWidgets();
    }

    private void cancelPendingWidget() {
        if (pendingWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) widgetHost.deleteAppWidgetId(pendingWidgetId);
        pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
        pendingStackTargetId = AppWidgetManager.INVALID_APPWIDGET_ID;
    }

    private WidgetPlacement pendingStackTarget() {
        if (pendingStackTargetId == AppWidgetManager.INVALID_APPWIDGET_ID) return null;
        return widgets.stream().filter(widget -> widget.id == pendingStackTargetId).findFirst().orElse(null);
    }

    private boolean fitsStack(WidgetPlacement target, AppWidgetProviderInfo info) {
        Point minimum = minWidgetSizeDp(info);
        return minimum.x <= target.width && minimum.y <= target.height;
    }

    private boolean addToStack(WidgetPlacement target, WidgetPlacement widget) {
        if (!widgets.contains(target)) return false;
        if (target.stack == null) target.stack = UUID.randomUUID().toString();
        widget.stack = target.stack;
        widget.copyPositionFrom(target);
        List<WidgetPlacement> members = stackMembers(target);
        widgets.add(widgets.indexOf(members.get(members.size() - 1)) + 1, widget);
        for (WidgetPlacement member : members) member.stackActive = false;
        widget.stackActive = true;
        return true;
    }

    private boolean mergeIntoStack(WidgetPlacement target, List<WidgetPlacement> draggedMembers,
                                   WidgetPlacement draggedActive) {
        if (!widgets.contains(target) || draggedMembers.isEmpty()) return false;
        if (target.stack == null) target.stack = UUID.randomUUID().toString();
        List<WidgetPlacement> targetMembers = stackMembers(target);
        for (WidgetPlacement member : targetMembers) member.stackActive = false;
        for (WidgetPlacement member : draggedMembers) {
            if (isBuiltIn(member.id, CLOCK_WIDGET_ID) && member.clockSize > 0
                    && member.width > 0 && member.width != target.width) {
                member.clockSize = Math.max(28, Math.round((float) member.clockSize * target.width / member.width));
            }
            member.stack = target.stack;
            member.copyPositionFrom(target);
            member.stackActive = member == draggedActive;
        }
        widgets.removeAll(draggedMembers);
        int insertAt = widgets.indexOf(targetMembers.get(targetMembers.size() - 1)) + 1;
        widgets.addAll(insertAt, draggedMembers);
        return true;
    }

    private List<WidgetPlacement> stackMembers(WidgetPlacement placement) {
        if (placement.stack == null) return Collections.singletonList(placement);
        return widgets.stream().filter(widget -> placement.stack.equals(widget.stack)).collect(Collectors.toList());
    }

    private void showWidgets() {
        WidgetGrid grid = widgetGrid();
        if (grid == null) return;
        int bottomMargin = ((FrameLayout.LayoutParams) widgetRow.getLayoutParams()).bottomMargin;
        boolean bottomMarginChanged = renderedGridHeight > 0 && bottomMargin != renderedBottomMargin;
        if (bottomMarginChanged && widgetRow.isLayoutRequested()) {
            scheduleShowWidgets();
            return;
        }
        // In a bottom-aligned grid, a new row goes above the existing widgets.
        int yShift = bottomMarginChanged ? grid.height - renderedGridHeight : 0;
        renderedGridHeight = grid.height;
        renderedBottomMargin = bottomMargin;
        if (sourceListPopup != null) sourceListPopup.dismiss();
        dismissShortcutActionPopup();
        widgetRow.removeAllViews();
        // Whole rows end at the climate panel; the leftover goes above them.
        widgetRow.setPadding(0, widgetRow.getHeight() - dp(grid.height), 0, 0);
        // Shows where a dragged or resized widget will land; stays below the widgets.
        dropTarget = new View(this);
        dropTarget.setVisibility(View.GONE);
        widgetRow.addView(dropTarget);
        boolean multiplePages = multiplePagesEnabled(this);
        // Disabled pages keep their placements and numbers until the user enables them again.
        boolean changed = multiplePages && !editingWidgets && compactPages();
        pages.clear();
        pageLayer = new FrameLayout(this);
        // A dragged widget stays in view while its page slides away.
        pageLayer.setClipChildren(false);
        widgetRow.addView(pageLayer, new FrameLayout.LayoutParams(-1, -1));
        int pageCount = pageCount();
        currentPage = Math.min(currentPage, pageCount - 1);
        for (int i = 0; i < pageCount; i++) addPage();
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (!layoutUnreadable && !prefs.getBoolean(DOCK_WIDGET_MIGRATED, false)) {
            if (prefs.getBoolean(DOCK_VISIBLE, true)) {
                WidgetPlacement dock = newDockPlacement(grid);
                if (dock != null) {
                    widgets.add(dock);
                    changed = true;
                }
            }
            prefs.edit().putBoolean(DOCK_WIDGET_MIGRATED, true).apply();
        }
        favoritePanel = null;
        Map<WidgetPlacement, AppWidgetProviderInfo> available = new HashMap<>();
        Iterator<WidgetPlacement> iterator = widgets.iterator();
        while (iterator.hasNext()) {
            WidgetPlacement placement = iterator.next();
            if (yShift != 0) {
                int shiftedY = Math.max(0, placement.y + yShift);
                changed |= placement.y != shiftedY;
                placement.y = shiftedY;
            }
            if (!multiplePages && placement.page != 0) continue;
            if (placement.id == DOCK_WIDGET_ID || isBuiltIn(placement.id, CLOCK_WIDGET_ID)
                    || isBuiltIn(placement.id, VOLUME_WIDGET_ID) || isBuiltIn(placement.id, CONNECTIVITY_WIDGET_ID)
                    || isBuiltIn(placement.id, TEXT_WIDGET_ID)
                    || isBuiltIn(placement.id, INFO_WIDGET_ID)
                    || isBuiltIn(placement.id, ENGINE_HOURS_WIDGET_ID)
                    || isBuiltIn(placement.id, FUEL_WIDGET_ID)
                    || isBuiltIn(placement.id, SHORTCUT_WIDGET_ID)
                    || isBuiltIn(placement.id, SYSTEM_UI_BARS_WIDGET_ID)) {
                available.put(placement, null);
                continue;
            }
            AppWidgetProviderInfo info = fitFixedWidget(widgetManager.getAppWidgetInfo(placement.id));
            if (info == null) {
                int outcome = restoreOrKeepWidget(placement);
                if (outcome < 0) {
                    widgetHost.deleteAppWidgetId(placement.id);
                    iterator.remove();
                    changed = true;
                    continue;
                }
                if (outcome == 0) continue;
                changed = true;
                info = fitFixedWidget(widgetManager.getAppWidgetInfo(placement.id));
                if (info == null) continue;
            }
            if (placement.provider == null) {
                placement.provider = info.provider.flattenToString();
                changed = true;
            }
            available.put(placement, info);
        }

        Map<String, List<WidgetPlacement>> stacks = new HashMap<>();
        for (WidgetPlacement placement : widgets) {
            if (placement.stack != null)
                stacks.computeIfAbsent(placement.stack, key -> new ArrayList<>()).add(placement);
        }
        for (List<WidgetPlacement> members : stacks.values()) changed |= normalizeStack(members);

        Set<String> renderedStacks = new HashSet<>();
        List<WidgetPlacement> occupied = new ArrayList<>();
        for (WidgetPlacement entry : widgets) {
            if (!available.containsKey(entry)) continue;
            if (entry.stack != null && !renderedStacks.add(entry.stack)) continue;
            List<WidgetPlacement> members = entry.stack == null ? Collections.singletonList(entry) : stacks.get(entry.stack);
            List<WidgetPlacement> visible = members.stream().filter(available::containsKey).collect(Collectors.toList());
            WidgetPlacement placement = visible.stream().filter(member -> member.stackActive).findFirst().orElse(entry);
            AppWidgetProviderInfo info = available.get(placement);
            boolean clockWidget = isBuiltIn(placement.id, CLOCK_WIDGET_ID);
            boolean connectivityWidget = isBuiltIn(placement.id, CONNECTIVITY_WIDGET_ID);
            boolean infoWidget = isBuiltIn(placement.id, INFO_WIDGET_ID);
            boolean fuelWidget = isBuiltIn(placement.id, FUEL_WIDGET_ID);
            int availableWidth = grid.width;
            int availableHeight = grid.height;
            Point padding = info == null ? new Point(0, 0) : widgetPaddingDp(info);
            int oldX = placement.x, oldY = placement.y;
            int oldWidth = placement.width, oldHeight = placement.height;
            if (placement.width == 0 || placement.height == 0) {
                placement.width = Math.min(availableWidth, clockWidget ? 4 * WIDGET_SIZE_UNIT_DP
                        : (connectivityWidget || infoWidget) ? 4 * WIDGET_SIZE_UNIT_DP
                        : (fuelWidget || isBuiltIn(placement.id, SYSTEM_UI_BARS_WIDGET_ID)) ? 2 * WIDGET_SIZE_UNIT_DP
                        : isBuiltIn(placement.id, SHORTCUT_WIDGET_ID) ? WIDGET_SIZE_UNIT_DP
                        : info == null ? 3 * WIDGET_SIZE_UNIT_DP
                        : pxToDp(Math.max(info.minWidth, info.minResizeWidth)) + padding.x);
                placement.height = Math.min(availableHeight, (clockWidget || infoWidget || fuelWidget) ? 2 * WIDGET_SIZE_UNIT_DP
                        : info == null ? WIDGET_SIZE_UNIT_DP
                        : pxToDp(Math.max(info.minHeight, info.minResizeHeight)) + padding.y);
                placement.width = grid.initialSpan(placement.width, grid.cellWidth, grid.columns) * grid.cellWidth;
                placement.height = grid.initialSpan(placement.height, grid.cellHeight, grid.rows) * grid.cellHeight;
                changed = true;
            }
            if (clockWidget && placement.clockSize == 0 && placement.stack == null) {
                compactClockWidget(placement, grid);
                changed = true;
            }
            placement.width = Math.min(placement.width, availableWidth);
            placement.height = Math.min(placement.height, availableHeight);
            placement.x = Math.max(0, Math.min(placement.x, availableWidth - placement.width));
            placement.y = Math.max(0, Math.min(placement.y, availableHeight - placement.height));
            int fallbackX = placement.x, fallbackY = placement.y;
            int fallbackWidth = placement.width, fallbackHeight = placement.height;
            Point minSize = new Point();
            for (WidgetPlacement member : visible) {
                AppWidgetProviderInfo provider = available.get(member);
                Point minimum = widgetMinimum(member, provider);
                minSize.x = Math.max(minimum.x, minSize.x);
                minSize.y = Math.max(minimum.y, minSize.y);
            }
            int minColumns = grid.span(minSize.x, grid.cellWidth, grid.columns);
            int minRows = grid.span(minSize.y, grid.cellHeight, grid.rows);
            int columns = Math.max(minColumns, grid.span(placement.width, grid.cellWidth, grid.columns));
            int rows = Math.max(minRows, grid.span(placement.height, grid.cellHeight, grid.rows));
            Point slot = null;
            for (int rowSpan = rows; rowSpan >= minRows && slot == null; rowSpan--) {
                for (int columnSpan = columns; columnSpan >= minColumns && slot == null; columnSpan--) {
                    slot = findGridSlot(grid, placement.x, placement.y, columnSpan, rowSpan, onPage(occupied, placement.page));
                    if (slot != null) setGridPlacement(placement, grid, slot, columnSpan, rowSpan);
                }
            }
            if (slot == null) {
                // Keep a saved widget visible if an older layout cannot fit the current screen.
                placement.x = fallbackX;
                placement.y = fallbackY;
                placement.width = fallbackWidth;
                placement.height = fallbackHeight;
            }
            occupied.add(placement);
            if (placement.x != oldX || placement.y != oldY || placement.width != oldWidth || placement.height != oldHeight)
                changed = true;
            for (WidgetPlacement member : members) changed |= member.copyPositionFrom(placement);
            boolean stacked = visible.size() > 1;
            WidgetPlacement[] activeRef = {placement};
            Runnable[] syncEditControls = {null};
            FrameLayout container;
            if (stacked) {
                WidgetStackView stack = createStackView(members, visible, placement, available, next -> {
                    activeRef[0] = next;
                    if (syncEditControls[0] != null) syncEditControls[0].run();
                });
                if (editingWidgets) stack.setSwipeEnabled(false);
                container = stack;
            } else {
                container = createWidgetContainer(placement, info);
            }
            container.setTag(placement);
            if (widgetsHidden && !placement.pinned) {
                container.setAlpha(0);
                container.setVisibility(View.INVISIBLE);
            }
            if (editingWidgets) {
                Supplier<View> activeHost = stacked
                        ? () -> {
                            int idx = visible.indexOf(activeRef[0]);
                            View card = idx >= 0 ? container.getChildAt(idx) : null;
                            return card instanceof ViewGroup ? ((ViewGroup) card).getChildAt(0) : null;
                        }
                        : () -> container.getChildAt(0);
                Runnable sync = addWidgetEditControls(container, activeHost, () -> activeRef[0],
                        available, members, visible, minSize);
                syncEditControls[0] = () -> {
                    container.setTag(activeRef[0]);
                    sync.run();
                };
            }
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(dp(placement.width), dp(placement.height));
            params.leftMargin = dp(placement.x);
            params.topMargin = dp(placement.y);
            pages.get(placement.page).addView(container, params);
        }
        if (changed) saveWidgets();
        if (editingWidgets) {
            AtlasTheme.Palette palette = AtlasTheme.palette(this);
            for (int i = 0; i < pages.size(); i++) {
                int page = i;
                if (widgets.stream().anyMatch(placement -> placement.page == page)) continue;
                TextView empty = label("＋  Добавить виджет", 16, palette.text, false);
                empty.setGravity(Gravity.CENTER);
                empty.setBackground(round(withAlpha(palette.surface, 216), withAlpha(palette.text, 44), EDIT_CORNER_DP));
                empty.setElevation(dp(4));
                empty.setOnClickListener(v -> chooseWidget());
                pages.get(i).addView(empty, new FrameLayout.LayoutParams(dp(220), dp(64), Gravity.CENTER));
            }
        }
        updateIndicator(false);
        if (backdropSlide == null || !backdropSlide.isRunning()) showBackdrop(currentPage);
        syncTelemetryDemand();
        syncWifiProbe();
        syncSystemUiBarsStatus();
    }

    private Point widgetMinimum(WidgetPlacement placement, AppWidgetProviderInfo info) {
        return info == null ? new Point(placement.id == DOCK_WIDGET_ID ? 2 * WIDGET_SIZE_UNIT_DP : WIDGET_SIZE_UNIT_DP,
                WIDGET_SIZE_UNIT_DP) : minWidgetSizeDp(info);
    }

    private static boolean normalizeStack(List<WidgetPlacement> members) {
        if (members.isEmpty()) return false;
        if (members.size() == 1) {
            WidgetPlacement widget = members.get(0);
            widget.stack = null;
            widget.stackActive = false;
            return true;
        }
        WidgetPlacement selected = members.stream().filter(widget -> widget.stackActive)
                .findFirst().orElse(members.get(0));
        boolean changed = false;
        for (WidgetPlacement widget : members) {
            changed |= widget.stackActive != (widget == selected);
            widget.stackActive = widget == selected;
        }
        return changed;
    }

    private FrameLayout createWidgetContainer(WidgetPlacement placement, AppWidgetProviderInfo info) {
        View hostView;
        boolean inset = info == null && !isBuiltIn(placement.id, CLOCK_WIDGET_ID)
                && !isBuiltIn(placement.id, SHORTCUT_WIDGET_ID);
        if (isBuiltIn(placement.id, CLOCK_WIDGET_ID)) {
            hostView = new ClockWidget(this, placement);
        } else if (placement.id == DOCK_WIDGET_ID) {
            hostView = createDockWidget();
        } else if (isBuiltIn(placement.id, VOLUME_WIDGET_ID)) {
            hostView = BuiltInWidgets.createVolume(this, placement);
        } else if (isBuiltIn(placement.id, CONNECTIVITY_WIDGET_ID)) {
            hostView = BuiltInWidgets.createConnectivity(this, placement);
        } else if (isBuiltIn(placement.id, TEXT_WIDGET_ID)) {
            hostView = BuiltInWidgets.createText(this, placement);
        } else if (isBuiltIn(placement.id, INFO_WIDGET_ID)) {
            hostView = InfoWidgets.createInfo(this, placement, latestTelemetry);
        } else if (isBuiltIn(placement.id, ENGINE_HOURS_WIDGET_ID)) {
            hostView = InfoWidgets.createEngineHours(this, placement, latestTelemetry);
            hostView.setOnClickListener(v -> {
                if (editingWidgets || engineHoursDialog != null) return;
                engineHoursDialog = new EngineHoursDialog(this, placement.id);
                engineHoursDialog.setOnDismissListener(dialog -> engineHoursDialog = null);
                engineHoursDialog.show();
            });
        } else if (isBuiltIn(placement.id, FUEL_WIDGET_ID)) {
            hostView = FuelWidget.create(this, placement, latestTelemetry);
            hostView.setOnClickListener(v -> {
                if (editingWidgets || fuelDetailsDialog != null) return;
                fuelDetailsDialog = new FuelDetailsDialog(this, placement.id);
                fuelDetailsDialog.setOnDismissListener(dialog -> fuelDetailsDialog = null);
                fuelDetailsDialog.show();
            });
        } else if (isBuiltIn(placement.id, SHORTCUT_WIDGET_ID)) {
            hostView = DesktopShortcuts.createView(this, placement, apps,
                    () -> launchShortcutComponent(placement.component));
        } else if (isBuiltIn(placement.id, SYSTEM_UI_BARS_WIDGET_ID)) {
            hostView = SystemUiBarsWidget.create(this, placement, latestSystemUiBars, () -> {
                if (editingWidgets) return;
                SystemUiBarsController.get(this).toggle(this);
            });
        } else {
            AppWidgetHostView widgetView;
            try {
                widgetView = widgetHost.createView(this, placement.id, info);
            } catch (RuntimeException e) {
                // The host has already registered the empty view; the next full update fills it.
                Log.w("AtlasLauncher", "Cannot load widget " + placement.id, e);
                widgetView = createdWidgetView;
            }
            widgetView.setAppWidget(placement.id, info);
            hostView = widgetView;
        }
        if (info == null && placement.id != DOCK_WIDGET_ID) hostView.setTag(placement.id);
        FrameLayout container = isMediaWidget(info)
                ? new TapFrame(this, event -> {
                    if (!editingWidgets && touchesSourceSwitch(hostView, event)) showSourceList(hostView);
                })
                : new FrameLayout(this);
        FrameLayout.LayoutParams hostParams = new FrameLayout.LayoutParams(-1, -1);
        if (inset) {
            Rect padding = dockInset();
            hostParams.setMargins(padding.left, padding.top, padding.right, padding.bottom);
        }
        container.addView(hostView, hostParams);
        if (hostView instanceof AppWidgetHostView) updateWidgetSize((AppWidgetHostView) hostView, placement);
        return container;
    }

    private WidgetStackView createStackView(List<WidgetPlacement> members, List<WidgetPlacement> visible,
                                            WidgetPlacement active,
                                            Map<WidgetPlacement, AppWidgetProviderInfo> available,
                                            Consumer<WidgetPlacement> onActiveChanged) {
        List<View> cards = new ArrayList<>();
        List<View> dots = new ArrayList<>();
        int[] selected = {visible.indexOf(active)};
        DecelerateInterpolator interpolator = new DecelerateInterpolator(1.6f);
        WidgetStackView[] stackRef = {null};
        WidgetStackView stack = new WidgetStackView(this, direction -> {
            int previous = selected[0];
            int next = Math.floorMod(previous + direction, cards.size());
            if (next == previous) return;
            selected[0] = next;
            for (int i = 0; i < cards.size(); i++) {
                if (i == previous || i == next) continue;
                View other = cards.get(i);
                other.animate().cancel();
                other.setVisibility(View.GONE);
                other.setTranslationY(0f);
                other.setAlpha(1f);
                other.setScaleX(1f);
                other.setScaleY(1f);
            }
            float travel = Math.max(dp(48), stackRef[0].getHeight() * 0.38f);
            View outgoing = cards.get(previous);
            outgoing.animate().cancel();
            outgoing.animate()
                    .translationY(-direction * travel)
                    .alpha(0f)
                    .scaleX(0.94f)
                    .scaleY(0.94f)
                    .setDuration(220)
                    .setInterpolator(interpolator)
                    .withEndAction(() -> {
                        if (cards.get(selected[0]) != outgoing) {
                            outgoing.setVisibility(View.GONE);
                            outgoing.setTranslationY(0f);
                            outgoing.setAlpha(1f);
                            outgoing.setScaleX(1f);
                            outgoing.setScaleY(1f);
                        }
                    })
                    .start();
            View incoming = cards.get(next);
            incoming.animate().cancel();
            incoming.setVisibility(View.VISIBLE);
            incoming.setTranslationY(direction * travel);
            incoming.setAlpha(0f);
            incoming.setScaleX(0.94f);
            incoming.setScaleY(0.94f);
            incoming.animate()
                    .translationY(0f)
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(220)
                    .setInterpolator(interpolator)
                    .withEndAction(null)
                    .start();
            if (!dots.isEmpty()) {
                dots.get(previous).animate().alpha(0.45f).scaleX(1f).scaleY(1f).setDuration(180).start();
                dots.get(next).animate().alpha(1f).scaleX(1.35f).scaleY(1.35f).setDuration(180).start();
            }
            WidgetPlacement nextWidget = visible.get(next);
            selectStackWidget(members, nextWidget);
            if (onActiveChanged != null) onActiveChanged.accept(nextWidget);
        });
        stackRef[0] = stack;
        stack.setClipChildren(true);
        boolean showIndicator = editingWidgets
                || getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(STACK_INDICATORS, true);
        LinearLayout indicator = showIndicator ? new LinearLayout(this) : null;
        if (indicator != null) {
            indicator.setOrientation(LinearLayout.VERTICAL);
            indicator.setPadding(dp(3), dp(3), dp(3), dp(3));
            indicator.setBackground(round(0x77000000, Color.TRANSPARENT, 6));
            indicator.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        for (int i = 0; i < visible.size(); i++) {
            WidgetPlacement widget = visible.get(i);
            View card = createWidgetContainer(widget, available.get(widget));
            card.setVisibility(i == selected[0] ? View.VISIBLE : View.GONE);
            stack.addView(card, new FrameLayout.LayoutParams(-1, -1));
            cards.add(card);
            if (indicator != null) {
                View dot = new View(this);
                dot.setBackground(round(Color.WHITE, Color.TRANSPARENT, 2));
                boolean isActive = i == selected[0];
                dot.setAlpha(isActive ? 1f : 0.45f);
                if (isActive) {
                    dot.setScaleX(1.35f);
                    dot.setScaleY(1.35f);
                }
                LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(4), dp(4));
                dotParams.setMargins(0, dp(2), 0, dp(2));
                indicator.addView(dot, dotParams);
                dots.add(dot);
            }
        }
        if (indicator != null) {
            FrameLayout.LayoutParams indicatorParams = new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL);
            indicatorParams.setMarginEnd(dp(6));
            stack.addView(indicator, indicatorParams);
        }
        return stack;
    }

    private void selectStackWidget(List<WidgetPlacement> members, WidgetPlacement selected) {
        for (WidgetPlacement member : members) member.stackActive = member == selected;
        saveWidgets();
    }

    private int pageCount() {
        if (!multiplePagesEnabled(this)) return 1;
        int count = 1;
        for (WidgetPlacement placement : widgets) count = Math.max(count, placement.page + 1);
        // Editing offers an empty page after the last one, to add or move widgets there.
        return editingWidgets ? Math.max(count + 1, currentPage + 1) : count;
    }

    /** Keep desktops created before the switch was introduced; new installations start with one desktop. */
    static boolean multiplePagesEnabled(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, MODE_PRIVATE);
        if (prefs.contains(MULTIPLE_PAGES)) return prefs.getBoolean(MULTIPLE_PAGES, false);
        boolean enabled = false;
        try {
            JSONArray saved = new JSONArray(prefs.getString(WIDGETS, "[]"));
            for (int i = 0; i < saved.length(); i++) {
                if (saved.getJSONObject(i).optInt("page", 0) > 0) {
                    enabled = true;
                    break;
                }
            }
        } catch (JSONException | ClassCastException e) {
            Log.w("AtlasLauncher", "Cannot read saved desktop pages", e);
        }
        prefs.edit().putBoolean(MULTIPLE_PAGES, enabled).apply();
        return enabled;
    }

    private void addPage() {
        FrameLayout page = new FrameLayout(this);
        page.setTranslationX((pages.size() - currentPage) * widgetRow.getWidth());
        pages.add(page);
        pageLayer.addView(page, new FrameLayout.LayoutParams(-1, -1));
    }

    /** Numbers the pages that hold widgets without gaps; returns whether a widget changed its page. */
    private boolean compactPages() {
        List<Integer> used = new ArrayList<>(new TreeSet<>(widgets.stream().map(placement -> placement.page)
                .collect(Collectors.toList())));
        boolean changed = false;
        for (WidgetPlacement placement : widgets) {
            int page = used.indexOf(placement.page);
            changed |= page != placement.page;
            placement.page = page;
        }
        // Page backgrounds move with their widgets; those of the pages left without widgets go.
        List<int[]> backdrops = new ArrayList<>();
        for (int page : used) backdrops.add(pageBackdrop(page));
        if (used.isEmpty()) backdrops.add(pageBackdrop(0));
        boolean moved = backdrops.size() != pageBackdrops.size();
        for (int i = 0; i < backdrops.size() && !moved; i++) moved = backdrops.get(i) != pageBackdrops.get(i);
        if (moved) {
            pageBackdrops.clear();
            pageBackdrops.addAll(backdrops);
            savePageBackdrops();
        }
        // An empty page in view gives way to the page before it.
        int kept = 0;
        for (int i = 0; i < used.size(); i++) if (used.get(i) <= currentPage) kept = i;
        currentPage = kept;
        return changed;
    }

    private static List<WidgetPlacement> onPage(List<WidgetPlacement> placements, int page) {
        List<WidgetPlacement> result = new ArrayList<>();
        for (WidgetPlacement placement : placements) if (placement.page == page) result.add(placement);
        return result;
    }

    private void layoutPages(float offset) {
        for (int i = 0; i < pages.size(); i++) pages.get(i).setTranslationX((i - currentPage) * widgetRow.getWidth() + offset);
        if (backdropSlide != null) backdropSlide.cancel();
        showBackdrop(currentPage - offset / widgetRow.getWidth());
    }

    private void snapToPage(int page) {
        currentPage = Math.max(0, Math.min(pages.size() - 1, page));
        if (oneOsLauncher != null) oneOsLauncher.setCurrentPage(currentPage);
        for (int i = 0; i < pages.size(); i++)
            pages.get(i).animate().translationX((i - currentPage) * widgetRow.getWidth()).setDuration(PAGE_SNAP_MS).start();
        slideBackdrop();
        updateIndicator(true);
    }

    /** Moves a dragged widget to another page: the pages slide, the widget stays under the finger. */
    private void moveWhileDragging(View container, WidgetPlacement placement, List<WidgetPlacement> members, int page) {
        if (page < 0 || page >= pages.size()) return;
        // One empty page is enough to move to: going from one to another would keep adding pages.
        if (onPage(widgets, currentPage).stream().allMatch(members::contains)
                && onPage(widgets, page).stream().allMatch(members::contains)) return;
        // The page the widget leaves slides away with it inside; the widget slides back by as much.
        container.animate().translationX(container.getTranslationX() + (page - currentPage) * widgetRow.getWidth())
                .setDuration(PAGE_SNAP_MS).start();
        placement.page = page;
        if (page == pages.size() - 1) addPage();
        snapToPage(page);
    }

    /** Page dots: shown while editing and for a moment after the page changes. */
    private void updateIndicator(boolean flash) {
        pageIndicator.removeCallbacks(hideIndicator);
        pageIndicator.removeAllViews();
        AtlasTheme.Palette palette = AtlasTheme.palette(this);
        pageIndicator.setBackground(round(withAlpha(palette.surface, 204), withAlpha(palette.text, 34), 18));
        for (int i = 0; i < pages.size(); i++) {
            View dot = new View(this);
            dot.setBackground(round(i == currentPage ? palette.text : withAlpha(palette.text, 92), Color.TRANSPARENT, 4));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(8), dp(8));
            params.setMargins(dp(5), 0, dp(5), 0);
            pageIndicator.addView(dot, params);
        }
        boolean show = pages.size() > 1 && (editingWidgets || flash);
        pageIndicator.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show && !editingWidgets) pageIndicator.postDelayed(hideIndicator, 1500);
    }

    private void onEmptyTap() {
        if (editingWidgets) {
            if (resizingShortcutId != 0) {
                resizingShortcutId = 0;
                showWidgets();
                return;
            }
            setEditingWidgets(false);
            return;
        }
        if (!getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(HIDE_BY_DOUBLE_TAP, false)) return;
        long now = SystemClock.uptimeMillis();
        // Clicks come on release, so the press of the second tap counts too.
        if (now - lastEmptyTap > ViewConfiguration.getDoubleTapTimeout() + ViewConfiguration.getTapTimeout()) {
            lastEmptyTap = now;
            return;
        }
        lastEmptyTap = 0;
        setWidgetsHidden(!widgetsHidden);
    }

    private void setWidgetsHidden(boolean hidden) {
        widgetsHidden = hidden;
        if (oneOsLauncher != null) oneOsLauncher.setWidgetsVisible(!hidden);
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(WIDGETS_HIDDEN, hidden).apply();
        for (FrameLayout page : pages) {
            for (int i = 0; i < page.getChildCount(); i++) {
                View container = page.getChildAt(i);
                if (!(container.getTag() instanceof WidgetPlacement) || ((WidgetPlacement) container.getTag()).pinned)
                    continue;
                container.animate().cancel();
                container.setVisibility(View.VISIBLE);
                container.animate().alpha(hidden ? 0 : 1).setDuration(200)
                        .withEndAction(() -> container.setVisibility(hidden ? View.INVISIBLE : View.VISIBLE)).start();
            }
        }
        updateIndicator(false);
    }

    private static boolean isMediaWidget(AppWidgetProviderInfo info) {
        return info != null && MEDIA_WIDGET_PACKAGE.equals(info.provider.getPackageName());
    }

    /**
     * OneOS widgets (media, phone, gallery) are drawn for Launcher3 as fixed-pixel cards, larger than their
     * declared minimum. Returns that size, or null for an ordinary resizable layout.
     */
    private Point fixedLayoutPx(AppWidgetProviderInfo info) {
        Point size = fixedLayouts.computeIfAbsent(info.provider, provider -> {
            try {
                Context context = createPackageContext(provider.getPackageName(), 0);
                ViewGroup.LayoutParams params = LayoutInflater.from(context)
                        .inflate(info.initialLayout, new FrameLayout(context), false).getLayoutParams();
                if (params.width > 0 && params.height > 0) return new Point(params.width, params.height);
            } catch (PackageManager.NameNotFoundException | RuntimeException ignored) { }
            return new Point();
        });
        return size.x > 0 ? size : null;
    }

    /** New fixed-size widgets get cells for the whole card; they may still be resized down to the declared minimum. */
    private AppWidgetProviderInfo fitFixedWidget(AppWidgetProviderInfo info) {
        Point size = info == null ? null : fixedLayoutPx(info);
        if (size != null) {
            info.minWidth = size.x;
            info.minHeight = size.y;
        }
        return info;
    }

    private boolean touchesSourceSwitch(View widget, MotionEvent event) {
        Resources resources;
        try { resources = getPackageManager().getResourcesForApplication(MEDIA_WIDGET_PACKAGE); }
        catch (PackageManager.NameNotFoundException e) {
            Log.d("AtlasLauncher", "Source switch: " + MEDIA_WIDGET_PACKAGE + " not found");
            return false;
        }
        Rect bounds = new Rect();
        StringBuilder log = new StringBuilder("Source switch tap ")
                .append((int) event.getRawX()).append(',').append((int) event.getRawY()).append(':');
        // The media widget sends its source-switch broadcast from these views.
        for (String name : new String[] {"rl_swicth_area", "iv_mediaWidget_switch", "iv_marker"}) {
            int id = resources.getIdentifier(name, "id", MEDIA_WIDGET_PACKAGE);
            View view = id == 0 ? null : widget.findViewById(id);
            log.append(' ').append(name).append(" id=0x").append(Integer.toHexString(id))
                    .append(view == null ? " missing" : view.isShown() ? " shown" : " hidden");
            // Visible bounds include the scale applied by FittedWidgetView; HOME fills the screen.
            if (view != null && view.isShown() && view.getGlobalVisibleRect(bounds)) {
                log.append(' ').append(bounds.toShortString());
                if (bounds.contains((int) event.getRawX(), (int) event.getRawY())) {
                    Log.d("AtlasLauncher", log.append(" hit").toString());
                    return true;
                }
            }
        }
        Log.d("AtlasLauncher", log.append(" miss").toString());
        return false;
    }

    private void showSourceList(View widget) {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        int id = prefs.getInt(SOURCE_LIST_WIDGET, AppWidgetManager.INVALID_APPWIDGET_ID);
        AppWidgetProviderInfo info = id == AppWidgetManager.INVALID_APPWIDGET_ID ? null : widgetManager.getAppWidgetInfo(id);
        if (info == null) {
            if (id != AppWidgetManager.INVALID_APPWIDGET_ID) widgetHost.deleteAppWidgetId(id);
            id = widgetHost.allocateAppWidgetId();
            prefs.edit().putInt(SOURCE_LIST_WIDGET, id).apply();
            if (!widgetManager.bindAppWidgetIdIfAllowed(id, SOURCE_LIST_PROVIDER)) {
                // Once binding is allowed, the next tap opens the list.
                Intent bind = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND);
                bind.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
                bind.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, SOURCE_LIST_PROVIDER);
                try { startActivityForResult(bind, BIND_SOURCE_LIST); }
                catch (ActivityNotFoundException | SecurityException e) { showBindUnavailable(); }
                return;
            }
            info = widgetManager.getAppWidgetInfo(id);
            if (info == null) return;
        }
        if (sourceListPopup != null) sourceListPopup.dismiss();
        AppWidgetHostView list = widgetHost.createView(this, id, info);
        list.setPadding(0, 0, 0, 0);
        PopupWindow popup = new PopupWindow(this);
        // Choosing a source does not close the list: the widget reports that to Launcher3 only.
        TapFrame content = new TapFrame(this, event -> widgetRow.postDelayed(popup::dismiss, 300));
        content.addView(list, new FrameLayout.LayoutParams(-2, -2));
        popup.setWidth(ViewGroup.LayoutParams.WRAP_CONTENT);
        popup.setHeight(ViewGroup.LayoutParams.WRAP_CONTENT);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setOutsideTouchable(true);
        popup.setFocusable(true);
        // Like Launcher3, anchor the list to the card itself; scale it to the card's (possibly scaled) width.
        View card = widget instanceof ViewGroup && ((ViewGroup) widget).getChildCount() > 0
                ? ((ViewGroup) widget).getChildAt(0) : widget;
        content.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        Rect bounds = new Rect();
        card.getGlobalVisibleRect(bounds);
        // Until its rows arrive, the host shows a default or error view much narrower than the list, so scale by
        // the fixed width of the list layout. Failing that, never scale the list more than the card itself.
        int listWidth = 0;
        try {
            Context context = createPackageContext(info.provider.getPackageName(), 0);
            listWidth = LayoutInflater.from(context)
                    .inflate(info.initialLayout, new FrameLayout(context), false).getLayoutParams().width;
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            Log.w("AtlasLauncher", "Cannot read the source list width", e);
        }
        if (listWidth <= 0) listWidth = Math.max(content.getMeasuredWidth(), card.getWidth());
        float scale = (float) bounds.width() / listWidth;
        Log.d("AtlasLauncher", "Source list: layout width " + listWidth + ", measured " + content.getMeasuredWidth()
                + ", card " + card.getWidth() + " shown " + bounds.toShortString() + ", scale " + scale);
        popup.setContentView(new ScaledFrame(this, content, scale));
        // Bottom gravity keeps the list on the card while its rows load and it grows upwards.
        popup.showAtLocation(widgetRow, Gravity.BOTTOM | Gravity.START, bounds.left,
                getWindow().getDecorView().getHeight() - bounds.top);
        sourceListPopup = popup;
    }

    private void compactClockWidget(WidgetPlacement placement, WidgetGrid grid) {
        float contentWidth = new ClockWidget(this, placement).contentWidth();
        int columns = grid.initialSpan((int) Math.ceil(contentWidth / getResources().getDisplayMetrics().density) + 16,
                grid.cellWidth, grid.columns);
        placement.width = Math.min(placement.width, columns * grid.cellWidth);
    }

    private void updateDesktopClock() {
        updateDesktopBuiltIns(CLOCK_WIDGET_ID);
    }

    private void updateDesktopVolume() {
        updateDesktopBuiltIns(VOLUME_WIDGET_ID);
    }

    private void updateDesktopConnectivity() {
        updateDesktopBuiltIns(CONNECTIVITY_WIDGET_ID);
        syncLocationTracking();
        syncWifiProbe();
    }

    private void syncWifiProbe() {
        wallpaperView.removeCallbacks(wifiRefresh);
        if (!homeVisible || pausedSinceResume || wifiNetwork == null || !hasWifiTile()) return;
        long now = SystemClock.elapsedRealtime();
        if (now >= nextWifiProbe && wifiProbe == null) {
            Network target = wifiNetwork;
            nextWifiProbe = now + 15_000L;
            CompletableFuture<WifiAccess> probe = WifiAccess.check(url -> WifiAccess.response(target, url));
            wifiProbe = probe;
            probe.thenAccept(result -> runOnUiThread(() -> {
                // A late response from a previous Wi-Fi connection must not overwrite the new status.
                if (wifiProbe != probe || isDestroyed()) return;
                wifiProbe = null;
                if (BuiltInWidgets.wifiAccess != result) {
                    BuiltInWidgets.wifiAccess = result;
                    updateDesktopBuiltIns(CONNECTIVITY_WIDGET_ID);
                }
            }));
        }
        wallpaperView.postDelayed(wifiRefresh, nextWifiProbe > now ? nextWifiProbe - now : 15_000L);
    }

    private boolean hasWifiTile() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        for (WidgetPlacement placement : widgets) {
            if (!isBuiltIn(placement.id, CONNECTIVITY_WIDGET_ID)) continue;
            if (prefs.getBoolean(BuiltInWidgets.key(BuiltInWidgets.CONNECTIVITY_WIFI, placement.id), true)) {
                return true;
            }
        }
        return false;
    }

    @SuppressLint("MissingPermission")
    private void registerWifiNetworkCallback() {
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        if (cm == null || networkCallbackRegistered) return;
        try {
            NetworkRequest request = new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .build();
            cm.registerNetworkCallback(request, wifiNetworkCallback, new android.os.Handler(getMainLooper()));
            networkCallbackRegistered = true;
        } catch (RuntimeException ignored) {
        }
    }

    private void unregisterWifiNetworkCallback() {
        if (!networkCallbackRegistered) return;
        networkCallbackRegistered = false;
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        if (cm != null) {
            try {
                cm.unregisterNetworkCallback(wifiNetworkCallback);
            } catch (RuntimeException ignored) {
            }
        }
    }

    /** Tracks hardware GPS and mock fixes while HOME is resumed and a GPS tile is on the desktop. */
    @SuppressLint("MissingPermission")
    private void syncLocationTracking() {
        boolean needed = homeVisible && !pausedSinceResume
                && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                && hasGpsTile();
        if (!needed) {
            stopLocationTracking();
            return;
        }
        LocationManager location = getSystemService(LocationManager.class);
        if (location == null) return;
        boolean gpsEnabled = location.isProviderEnabled(LocationManager.GPS_PROVIDER);
        if (gpsEnabled && !gpsProviderTracking) {
            try {
                location.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, gpsLocationListener);
                gpsProviderTracking = true;
            } catch (SecurityException | IllegalArgumentException ignored) {
            }
        } else if (!gpsEnabled && gpsProviderTracking) {
            // Re-register cleanly if the provider was turned off while HOME stayed open.
            stopLocationTracking();
        }
        if (!locationTracking) {
            try {
                location.requestLocationUpdates(LocationManager.PASSIVE_PROVIDER, 1000L, 0f, gpsLocationListener);
                locationTracking = true;
            } catch (SecurityException | IllegalArgumentException ignored) {
            }
        }
        scheduleGpsFixTimeout();
    }

    private void scheduleGpsFixTimeout() {
        if (wallpaperView == null) return;
        wallpaperView.removeCallbacks(gpsFixTimeout);
        long remaining = BuiltInWidgets.gpsFixRemainingMs();
        if (remaining > 0) wallpaperView.postDelayed(gpsFixTimeout, remaining + 100L);
    }

    private void stopLocationTracking() {
        if (wallpaperView != null) wallpaperView.removeCallbacks(gpsFixTimeout);
        if (!locationTracking && !gpsProviderTracking) return;
        locationTracking = false;
        gpsProviderTracking = false;
        LocationManager location = getSystemService(LocationManager.class);
        if (location != null) location.removeUpdates(gpsLocationListener);
    }

    private boolean hasGpsTile() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        for (WidgetPlacement placement : widgets) {
            if (!isBuiltIn(placement.id, CONNECTIVITY_WIDGET_ID)) continue;
            if (prefs.getBoolean(BuiltInWidgets.key(BuiltInWidgets.CONNECTIVITY_GPS, placement.id), false)) {
                return true;
            }
        }
        return false;
    }

    private void syncTelemetryDemand() {
        if (!homeVisible) {
            TelemetryHub.get(this).setDesktopVisible(false, 0);
            return;
        }
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        int demand = 0;
        for (WidgetPlacement placement : widgets) {
            if (isBuiltIn(placement.id, INFO_WIDGET_ID)) {
                demand |= InfoWidgets.demandForInfoWidget(prefs, placement.id);
            } else if (isBuiltIn(placement.id, ENGINE_HOURS_WIDGET_ID)) {
                demand |= TelemetryHub.NEED_ENGINE_HOURS;
            } else if (isBuiltIn(placement.id, FUEL_WIDGET_ID)) {
                demand |= TelemetryHub.NEED_CAR_SENSORS;
            }
        }
        TelemetryHub.get(this).setDesktopVisible(true, demand);
    }

    private void syncSystemUiBarsStatus() {
        if (!homeVisible) return;
        for (WidgetPlacement placement : widgets) {
            if (isBuiltIn(placement.id, SYSTEM_UI_BARS_WIDGET_ID)) {
                SystemUiBarsController.get(this).refreshStatus();
                return;
            }
        }
    }

    private void updateDesktopBuiltIns(int kind) {
        for (WidgetPlacement placement : widgets) {
            View view = isBuiltIn(placement.id, kind) ? widgetRow.findViewWithTag(placement.id) : null;
            if (view != null) updateBuiltIn(view, placement);
        }
    }

    /** Rebuilds a clock, volume, Wi-Fi/Bluetooth, text, info or engine-hours widget for its settings and size. */
    private void applyShortcutTargetChange(SharedPreferences prefs, String key) {
        String rawId = key.substring(SHORTCUT_TARGET_PREFIX.length());
        int id;
        try {
            id = Integer.parseInt(rawId);
        } catch (NumberFormatException ignored) {
            return;
        }
        String newComponent = prefs.getString(key, null);
        if (newComponent == null || newComponent.isEmpty()) return;
        for (WidgetPlacement placement : widgets) {
            if (placement.id == id && isBuiltIn(placement.id, SHORTCUT_WIDGET_ID)) {
                placement.component = newComponent;
                saveWidgets();
                updateDesktopBuiltIns(SHORTCUT_WIDGET_ID);
                break;
            }
        }
        prefs.edit().remove(key).apply();
    }

    private void updateBuiltIn(View view, WidgetPlacement placement) {
        if (isBuiltIn(placement.id, CLOCK_WIDGET_ID)) ((ClockWidget) view).update();
        else if (isBuiltIn(placement.id, VOLUME_WIDGET_ID)) BuiltInWidgets.updateVolume(this, view, placement);
        else if (isBuiltIn(placement.id, CONNECTIVITY_WIDGET_ID)) BuiltInWidgets.updateConnectivity(this, view, placement);
        else if (isBuiltIn(placement.id, TEXT_WIDGET_ID)) BuiltInWidgets.updateText(this, view, placement);
        else if (isBuiltIn(placement.id, INFO_WIDGET_ID)) InfoWidgets.updateInfo(this, view, placement, latestTelemetry);
        else if (isBuiltIn(placement.id, ENGINE_HOURS_WIDGET_ID)) InfoWidgets.updateEngineHours(this, view, placement, latestTelemetry);
        else if (isBuiltIn(placement.id, FUEL_WIDGET_ID)) FuelWidget.update(this, view, placement, latestTelemetry);
        else if (isBuiltIn(placement.id, SHORTCUT_WIDGET_ID))
            DesktopShortcuts.updateView(this, view, placement, apps, () -> launchShortcutComponent(placement.component));
        else if (isBuiltIn(placement.id, SYSTEM_UI_BARS_WIDGET_ID))
            SystemUiBarsWidget.update(this, view, placement, latestSystemUiBars, () -> {
                if (editingWidgets) return;
                SystemUiBarsController.get(this).toggle(this);
            });
    }

    private static boolean isBuiltIn(int id, int kind) {
        return BuiltInWidgets.isKind(id, kind, BUILT_IN_STEP);
    }

    /** The first free ID of a kind: the kind itself for the first widget, which keeps the historical ID and keys. */
    private int newBuiltInId(int kind) {
        for (int id = kind; ; id -= BUILT_IN_STEP) {
            int candidate = id;
            if (widgets.stream().noneMatch(placement -> placement.id == candidate)) return candidate;
        }
    }

    private void scheduleShowWidgets() {
        widgetRow.removeCallbacks(renderWidgets);
        widgetRow.postDelayed(renderWidgets, 150);
    }

    private WidgetGrid widgetGrid() {
        int width = pxToDp(widgetRow.getWidth());
        int height = pxToDp(widgetRow.getHeight());
        return width > 0 && height > 0 ? new WidgetGrid(width, height) : null;
    }

    private Point findGridSlot(WidgetGrid grid, int wantedX, int wantedY, int columns, int rows,
                               List<WidgetPlacement> occupied) {
        if (columns > grid.columns || rows > grid.rows) return null;
        int wantedColumn = Math.max(0, Math.min(grid.columns - columns, Math.round((float) wantedX / grid.cellWidth)));
        int wantedRow = Math.max(0, Math.min(grid.rows - rows, Math.round((float) wantedY / grid.cellHeight)));
        Point best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (int row = 0; row <= grid.rows - rows; row++) {
            for (int column = 0; column <= grid.columns - columns; column++) {
                if (!gridSlotFree(grid, column, row, columns, rows, occupied)) continue;
                int distance = Math.abs(column - wantedColumn) + Math.abs(row - wantedRow);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = new Point(column, row);
                }
            }
        }
        return best;
    }

    private boolean gridSlotFree(WidgetGrid grid, int column, int row, int columns, int rows,
                                 List<WidgetPlacement> occupied) {
        int left = column * grid.cellWidth;
        int top = row * grid.cellHeight;
        int right = left + columns * grid.cellWidth;
        int bottom = top + rows * grid.cellHeight;
        for (WidgetPlacement other : occupied) {
            if (left < other.x + other.width && right > other.x &&
                    top < other.y + other.height && bottom > other.y) return false;
        }
        return true;
    }

    private void setGridPlacement(WidgetPlacement placement, WidgetGrid grid, Point slot, int columns, int rows) {
        placement.x = slot.x * grid.cellWidth;
        placement.y = slot.y * grid.cellHeight;
        placement.width = columns * grid.cellWidth;
        placement.height = rows * grid.cellHeight;
    }

    private Point widgetPaddingDp(AppWidgetProviderInfo info) {
        // A fixed-size layout is scaled into the padded area, so its own size alone picks the cells.
        if (fixedLayoutPx(info) != null) return new Point(0, 0);
        Rect padding = AppWidgetHostView.getDefaultPaddingForWidget(this, info.provider, null);
        return new Point(pxToDp(padding.left + padding.right), pxToDp(padding.top + padding.bottom));
    }

    /**
     * Any widget may be enlarged. A fixed-size layout is scaled, so it also shrinks down to one cell; other widgets
     * keep their declared minimum along an axis they resize and their initial size along an axis they do not.
     */
    private Point minWidgetSizeDp(AppWidgetProviderInfo info) {
        if (fixedLayoutPx(info) != null) return new Point(WIDGET_SIZE_UNIT_DP, WIDGET_SIZE_UNIT_DP);
        Point padding = widgetPaddingDp(info);
        int width = (info.resizeMode & AppWidgetProviderInfo.RESIZE_HORIZONTAL) != 0
                ? Math.max(56, pxToDp(info.minResizeWidth)) : pxToDp(info.minWidth);
        int height = (info.resizeMode & AppWidgetProviderInfo.RESIZE_VERTICAL) != 0
                ? pxToDp(info.minResizeHeight) : pxToDp(info.minHeight);
        return new Point(width + padding.x, height + padding.y);
    }

    @SuppressWarnings("deprecation")
    private void updateWidgetSize(AppWidgetHostView hostView, WidgetPlacement placement) {
        hostView.updateAppWidgetSize(null, placement.width, placement.height, placement.width, placement.height);
        Bundle options = new Bundle(ThemeProvider.widgetOptions(this));
        if (placement.restoredFromId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            options.putInt(EXTRA_RESTORED_FROM_ID, placement.restoredFromId);
            placement.restoredFromId = AppWidgetManager.INVALID_APPWIDGET_ID;
            hostView.updateAppWidgetOptions(options);
        } else if (!ThemeProvider.hasSameOptions(widgetManager.getAppWidgetOptions(placement.id), options)) {
            hostView.updateAppWidgetOptions(options);
        }
    }

    /**
     * Handles an unbound external widget placement (e.g. after pm disable-user / pm enable):
     * returns -1 to delete (package uninstalled or unknown provider), 0 to keep hidden while disabled
     * or waiting for bind permission, or 1 when rebound to a new appWidgetId.
     */
    private int restoreOrKeepWidget(WidgetPlacement placement) {
        if (placement.provider == null || placement.provider.isEmpty()) return -1;
        ComponentName component = ComponentName.unflattenFromString(placement.provider);
        if (component == null) return -1;
        ApplicationInfo appInfo;
        try {
            appInfo = getPackageManager().getApplicationInfo(
                    component.getPackageName(), PackageManager.MATCH_DISABLED_COMPONENTS);
        } catch (PackageManager.NameNotFoundException e) {
            return -1;
        }
        if (!appInfo.enabled) return 0;
        if (!hasInstalledProvider(component)) return 0;
        int newId = widgetHost.allocateAppWidgetId();
        if (!widgetManager.bindAppWidgetIdIfAllowed(newId, component)) {
            widgetHost.deleteAppWidgetId(newId);
            return 0;
        }
        int oldId = placement.id;
        widgetHost.deleteAppWidgetId(oldId);
        placement.id = newId;
        placement.restoredFromId = oldId;
        return 1;
    }

    private boolean hasInstalledProvider(ComponentName component) {
        for (AppWidgetProviderInfo provider : widgetManager.getInstalledProviders()) {
            if (component.equals(provider.provider)) return true;
        }
        return false;
    }

    private boolean affectsExternalWidgets(String changedPkg) {
        for (WidgetPlacement w : widgets) {
            if (w.id < 0) continue;
            if (widgetManager.getAppWidgetInfo(w.id) == null) return true;
            if (changedPkg != null && w.provider != null) {
                ComponentName cn = ComponentName.unflattenFromString(w.provider);
                if (cn != null && changedPkg.equals(cn.getPackageName())) return true;
            }
        }
        return false;
    }

    private boolean isDefaultHome() {
        ResolveInfo home = getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        return home != null && home.activityInfo != null && getPackageName().equals(home.activityInfo.packageName);
    }

    private void updateRecoveryBanner() {
        if (recoveryBanner == null) return;
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        boolean defaultHome = isDefaultHome();
        if (defaultHome && !prefs.getBoolean(WAS_DEFAULT_HOME, false)) {
            prefs.edit().putBoolean(WAS_DEFAULT_HOME, true).apply();
        }
        boolean lostHome = prefs.getBoolean(WAS_DEFAULT_HOME, false) && !defaultHome && !homeWarningDismissed;
        boolean redirectWanted = prefs.getBoolean(StockHomeRedirectService.ENABLED, false)
                || prefs.getBoolean(StockHomeRedirectService.ALL_APPS_ENABLED, false);
        if (!redirectWanted && prefs.contains(StockHomeRedirectService.WARNING_DISMISSED)) {
            prefs.edit().remove(StockHomeRedirectService.WARNING_DISMISSED).apply();
        }
        boolean redirectMissing = redirectWanted && !SystemUiBarsController.get(this).snapshot().customActive
                && !prefs.getBoolean(StockHomeRedirectService.WARNING_DISMISSED, false)
                && !StockHomeRedirectService.isActive(this);
        // Give Android time to bind the service before showing a new warning.
        long now = SystemClock.uptimeMillis();
        if (!redirectMissing) redirectWarningAt = 0;
        else if (redirectWarningAt == 0) redirectWarningAt = now + REDIRECT_WARNING_DELAY_MS;
        long redirectWait = redirectWarningAt - now;
        recoveryBanner.removeCallbacks(refreshRecoveryBanner);
        if (redirectMissing && redirectWait > 0) recoveryBanner.postDelayed(refreshRecoveryBanner, redirectWait);
        boolean lostRedirect = redirectMissing && redirectWait <= 0;
        if ((!lostHome && !lostRedirect) || editingWidgets) {
            recoveryBanner.setVisibility(View.GONE);
            return;
        }
        recoveryBanner.removeAllViews();
        AtlasTheme.Palette palette = AtlasTheme.palette(this);
        recoveryBanner.setBackground(round(palette.surface, palette.accent, 20));
        String bannerText = lostHome && lostRedirect ? "Выберите или перевключите:"
                : lostHome ? "Выберите или перевыберите:"
                : "Включите или перевключите:";
        TextView msg = label(bannerText, 14, palette.text, true);
        LinearLayout.LayoutParams msgParams = new LinearLayout.LayoutParams(-2, -2);
        msgParams.rightMargin = dp(12);
        recoveryBanner.addView(msg, msgParams);
        if (lostHome) {
            recoveryBanner.addView(recoveryActionButton("Домашний экран ↗", palette, () -> {
                try { startActivity(new Intent(Settings.ACTION_HOME_SETTINGS)); }
                catch (ActivityNotFoundException e) { Toast.makeText(this, "Настройки HOME недоступны", Toast.LENGTH_SHORT).show(); }
            }));
        }
        if (lostRedirect) {
            recoveryBanner.addView(recoveryActionButton("Спецвозможности ↗", palette, () -> {
                try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
                catch (ActivityNotFoundException e) { Toast.makeText(this, "Спецвозможности недоступны", Toast.LENGTH_SHORT).show(); }
            }));
        }
        Button close = new Button(this);
        close.setText("×");
        close.setTextColor(palette.textMuted);
        close.setBackground(null);
        close.setTextSize(18);
        close.setPadding(dp(8), 0, dp(6), 0);
        close.setMinimumWidth(0);
        close.setMinWidth(0);
        close.setMinimumHeight(dp(40));
        close.setOnClickListener(v -> {
            if (lostHome) homeWarningDismissed = true;
            if (lostRedirect) prefs.edit().putBoolean(StockHomeRedirectService.WARNING_DISMISSED, true).apply();
            updateRecoveryBanner();
        });
        recoveryBanner.addView(close, new LinearLayout.LayoutParams(-2, -2));
        recoveryBanner.setVisibility(View.VISIBLE);
    }

    private Button recoveryActionButton(String title, AtlasTheme.Palette palette, Runnable action) {
        Button b = new Button(this);
        b.setText(title);
        b.setTextColor(palette.softContent);
        b.setBackground(round(palette.softTile, Color.TRANSPARENT, 14));
        b.setAllCaps(false);
        b.setTextSize(13);
        b.setTypeface(null, Typeface.BOLD);
        b.setPadding(dp(14), dp(6), dp(14), dp(6));
        b.setMinimumHeight(dp(40));
        b.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = dp(8);
        b.setLayoutParams(lp);
        return b;
    }

    private String widgetTitle(WidgetPlacement placement, AppWidgetProviderInfo info) {
        return isBuiltIn(placement.id, CLOCK_WIDGET_ID) ? "часы" : placement.id == DOCK_WIDGET_ID
                ? "док приложений" : isBuiltIn(placement.id, VOLUME_WIDGET_ID) ? "громкость"
                : isBuiltIn(placement.id, CONNECTIVITY_WIDGET_ID) ? "Wi-Fi и Bluetooth"
                : isBuiltIn(placement.id, TEXT_WIDGET_ID) ? "текст"
                : isBuiltIn(placement.id, INFO_WIDGET_ID) ? "инфопанель"
                : isBuiltIn(placement.id, ENGINE_HOURS_WIDGET_ID) ? "моточасы"
                : isBuiltIn(placement.id, FUEL_WIDGET_ID) ? "топливо"
                : isBuiltIn(placement.id, SHORTCUT_WIDGET_ID) ? "ярлык"
                : isBuiltIn(placement.id, SYSTEM_UI_BARS_WIDGET_ID) ? "бары OneOS"
                : info == null ? "виджет" : String.valueOf(info.loadLabel(getPackageManager()));
    }

    private void openWidgetSettings(WidgetPlacement placement) {
        if (isBuiltIn(placement.id, CLOCK_WIDGET_ID))
            SettingsActivity.open(this, SettingsActivity.PAGE_CLOCK, placement.id);
        else if (isBuiltIn(placement.id, VOLUME_WIDGET_ID))
            SettingsActivity.open(this, SettingsActivity.PAGE_VOLUME, placement.id);
        else if (isBuiltIn(placement.id, CONNECTIVITY_WIDGET_ID))
            SettingsActivity.open(this, SettingsActivity.PAGE_CONNECTIVITY, placement.id);
        else if (isBuiltIn(placement.id, TEXT_WIDGET_ID))
            SettingsActivity.open(this, SettingsActivity.PAGE_TEXT, placement.id);
        else if (isBuiltIn(placement.id, INFO_WIDGET_ID))
            SettingsActivity.open(this, SettingsActivity.PAGE_INFO, placement.id);
        else if (isBuiltIn(placement.id, ENGINE_HOURS_WIDGET_ID))
            SettingsActivity.open(this, SettingsActivity.PAGE_ENGINE_HOURS, placement.id);
        else if (isBuiltIn(placement.id, FUEL_WIDGET_ID))
            SettingsActivity.open(this, SettingsActivity.PAGE_FUEL, placement.id);
        else if (isBuiltIn(placement.id, SYSTEM_UI_BARS_WIDGET_ID))
            SettingsActivity.open(this, SettingsActivity.PAGE_SYSTEM_UI_BARS, placement.id);
        else if (isBuiltIn(placement.id, SHORTCUT_WIDGET_ID))
            SettingsActivity.openShortcut(this, placement.id, placement.component);
        else reconfigureWidget(placement);
    }

    private void unstackWidget(WidgetPlacement current, AppWidgetProviderInfo info) {
        if (current.stack == null) return;
        List<WidgetPlacement> members = stackMembers(current);
        if (members.size() <= 1) return;
        WidgetGrid grid = widgetGrid();
        if (grid == null) return;
        Point minSize = widgetMinimum(current, info);
        int minColumns = grid.span(minSize.x, grid.cellWidth, grid.columns);
        int minRows = grid.span(minSize.y, grid.cellHeight, grid.rows);
        int startColumns = Math.max(minColumns, grid.span(current.width, grid.cellWidth, grid.columns));
        int startRows = Math.max(minRows, grid.span(current.height, grid.cellHeight, grid.rows));
        int maxPage = multiplePagesEnabled(this) ? pageCount() - 1 : current.page;
        int foundPage = -1;
        Point foundSlot = null;
        int foundColumns = startColumns;
        int foundRows = startRows;
        for (int offset = 0; offset <= maxPage && foundSlot == null; offset++) {
            int page = offset == 0 ? current.page : offset - 1;
            if (offset > 0 && page == current.page) continue;
            List<WidgetPlacement> occupied = onPage(widgets, page);
            for (int rowSpan = startRows; rowSpan >= minRows && foundSlot == null; rowSpan--) {
                for (int columnSpan = startColumns; columnSpan >= minColumns && foundSlot == null; columnSpan--) {
                    Point slot = findGridSlot(grid, current.x, current.y, columnSpan, rowSpan, occupied);
                    if (slot != null) {
                        foundPage = page;
                        foundSlot = slot;
                        foundColumns = columnSpan;
                        foundRows = rowSpan;
                    }
                }
            }
        }
        if (foundSlot == null) {
            Toast.makeText(this, "Недостаточно места на рабочем столе", Toast.LENGTH_SHORT).show();
            return;
        }
        String oldStack = current.stack;
        current.stack = null;
        current.stackActive = false;
        List<WidgetPlacement> remaining = widgets.stream()
                .filter(widget -> oldStack.equals(widget.stack))
                .collect(Collectors.toList());
        normalizeStack(remaining);
        setGridPlacement(current, grid, foundSlot, foundColumns, foundRows);
        current.page = foundPage;
        currentPage = foundPage;
        saveWidgets();
        showWidgets();
    }

    private FrameLayout.LayoutParams editBadgeParams(int gravity, int leftDp, int topDp, int rightDp, int bottomDp) {
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(dp(EDIT_BUTTON_DP), dp(EDIT_BUTTON_DP), gravity);
        params.setMargins(dp(leftDp), dp(topDp), dp(rightDp), dp(bottomDp));
        return params;
    }

    private void dismissShortcutActionPopup() {
        if (shortcutActionPopup != null) {
            shortcutActionPopup.dismiss();
            shortcutActionPopup = null;
        }
    }

    private void deleteWidget(WidgetPlacement current, AppWidgetProviderInfo currentInfo) {
        if (resizingShortcutId == current.id) resizingShortcutId = 0;
        widgets.remove(current);
        if (currentInfo != null) widgetHost.deleteAppWidgetId(current.id);
        else if (isBuiltIn(current.id, SHORTCUT_WIDGET_ID)) DesktopShortcuts.deleteShortcutData(this, current.id);
        if (current.stack != null) normalizeStack(stackMembers(current));
        saveWidgets();
        showWidgets();
    }

    private void setShortcutDragDeleteVisible(boolean visible, boolean active) {
        if (deleteDropZone == null) return;
        if (visible) {
            AtlasTheme.Palette palette = AtlasTheme.palette(this);
            widgetControls.setVisibility(View.GONE);
            settingsButton.setVisibility(View.GONE);
            pageIndicator.setVisibility(View.GONE);
            deleteDropZone.setVisibility(View.VISIBLE);
            deleteDropZone.setTextColor(active ? Color.WHITE : EDIT_DELETE_COLOR);
            deleteDropZone.setBackground(active
                    ? roundStroke(EDIT_DELETE_COLOR, Color.TRANSPARENT, 0, 38)
                    : roundStroke(withAlpha(palette.surface, 232), withAlpha(EDIT_DELETE_COLOR, 180), dp(2), 38));
            deleteDropZone.setScaleX(active ? 1.06f : 1f);
            deleteDropZone.setScaleY(active ? 1.06f : 1f);
        } else {
            deleteDropZone.setVisibility(View.GONE);
            deleteDropZone.setScaleX(1f);
            deleteDropZone.setScaleY(1f);
            widgetControls.setVisibility(editingWidgets ? View.VISIBLE : View.GONE);
            settingsButton.setVisibility(editingWidgets ? View.VISIBLE : View.GONE);
            updateIndicator(false);
        }
    }

    private boolean isOverDeleteZone(float rawX, float rawY) {
        if (deleteDropZone == null || deleteDropZone.getVisibility() != View.VISIBLE || deleteDropZone.getWidth() == 0)
            return false;
        int[] loc = new int[2];
        deleteDropZone.getLocationOnScreen(loc);
        int pad = dp(16);
        return rawX >= loc[0] - pad && rawX <= loc[0] + deleteDropZone.getWidth() + pad
                && rawY >= 0 && rawY <= loc[1] + deleteDropZone.getHeight() + pad;
    }

    private void addShortcutEditControls(FrameLayout container, Supplier<View> activeHost,
                                         Supplier<WidgetPlacement> activePlacement,
                                         List<WidgetPlacement> members, Point minSize) {
        AtlasTheme.Palette palette = AtlasTheme.palette(this);
        WidgetPlacement initial = activePlacement.get();
        boolean resizingThis = resizingShortcutId == initial.id;
        container.setForeground(resizingThis ? editStackTargetFrame(palette) : editWidgetFrame(palette));
        String title = DesktopShortcuts.resolveTitle(this, initial, apps);

        View dragSurface = new View(this);
        dragSurface.setContentDescription("Ярлык " + title);
        dragSurface.setOnTouchListener(widgetTouch(container, activeHost, activePlacement, members, minSize,
                false, true, () -> showShortcutEditMenu(container, activePlacement.get())));
        container.addView(dragSurface, new FrameLayout.LayoutParams(-1, -1));

        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        boolean hideEnabled = prefs.getBoolean(HIDE_BY_DOUBLE_TAP, false) || prefs.getBoolean(HIDE_BY_PANEL_HOME, false);
        if (hideEnabled && initial.pinned) {
            ImageView pinBadge = new ImageView(this);
            pinBadge.setImageResource(R.drawable.ic_pin);
            pinBadge.setScaleType(ImageView.ScaleType.FIT_CENTER);
            pinBadge.setPadding(dp(4), dp(4), dp(4), dp(4));
            pinBadge.setBackground(round(palette.accent, Color.TRANSPARENT, 11));
            pinBadge.setImageTintList(ColorStateList.valueOf(palette.onAccent));
            pinBadge.setElevation(dp(4));
            pinBadge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            FrameLayout.LayoutParams pinParams = new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.BOTTOM | Gravity.START);
            pinParams.setMargins(dp(4), 0, 0, dp(4));
            container.addView(pinBadge, pinParams);
        }

        if (resizingThis) {
            int badgeStroke = withAlpha(palette.text, 44);
            Button resize = editBadgeButton("↘", palette, palette.text, badgeStroke);
            resize.setTextSize(18);
            resize.setBackground(round(withAlpha(palette.raised, 232), badgeStroke, 20));
            resize.setContentDescription("Изменить размер: " + title);
            resize.setOnTouchListener(widgetTouch(container, activeHost, activePlacement, members, minSize, true, false, null));
            FrameLayout.LayoutParams resizeParams = new FrameLayout.LayoutParams(dp(40), dp(40), Gravity.BOTTOM | Gravity.END);
            resizeParams.setMargins(0, 0, dp(4), dp(4));
            container.addView(resize, resizeParams);
        }
    }

    private void showShortcutEditMenu(FrameLayout container, WidgetPlacement placement) {
        dismissShortcutActionPopup();
        AtlasTheme.Palette palette = AtlasTheme.palette(this);
        String title = DesktopShortcuts.resolveTitle(this, placement, apps);
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        boolean hideEnabled = prefs.getBoolean(HIDE_BY_DOUBLE_TAP, false) || prefs.getBoolean(HIDE_BY_PANEL_HOME, false);

        LinearLayout menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setPadding(dp(10), dp(10), dp(10), dp(10));
        menu.setBackground(AtlasTheme.cardDrawable(this, palette.surface, 24, palette));

        TextView header = label(title, 14, palette.textMuted, true);
        header.setSingleLine(true);
        header.setEllipsize(TextUtils.TruncateAt.END);
        header.setPadding(dp(12), dp(4), dp(12), dp(8));
        menu.addView(header, new LinearLayout.LayoutParams(-1, -2));

        PopupWindow popup = new PopupWindow(this);
        menu.addView(shortcutMenuButton("⚙   Настроить", null, palette.text, palette.raised, palette.ripple, () -> {
            popup.dismiss();
            openWidgetSettings(placement);
        }), shortcutMenuRowParams(false));

        boolean resizingThis = resizingShortcutId == placement.id;
        menu.addView(shortcutMenuButton(resizingThis ? "✓   Завершить размер" : "↘   Изменить размер",
                null, palette.text, palette.raised, palette.ripple, () -> {
                    popup.dismiss();
                    resizingShortcutId = resizingThis ? 0 : placement.id;
                    showWidgets();
                }), shortcutMenuRowParams(true));

        if (hideEnabled) {
            Drawable pinIcon = getDrawable(R.drawable.ic_pin);
            if (pinIcon != null) {
                pinIcon = pinIcon.mutate();
                pinIcon.setTint(placement.pinned ? palette.accent : palette.text);
                pinIcon.setBounds(0, 0, dp(20), dp(20));
            }
            menu.addView(shortcutMenuButton(placement.pinned ? "Открепить" : "Закрепить",
                    pinIcon, palette.text, palette.raised, palette.ripple, () -> {
                        popup.dismiss();
                        placement.pinned = !placement.pinned;
                        saveWidgets();
                        showWidgets();
                    }), shortcutMenuRowParams(true));
        }

        menu.addView(shortcutMenuButton("×   Удалить", null, EDIT_DELETE_COLOR,
                withAlpha(EDIT_DELETE_COLOR, 28), palette.ripple, () -> {
                    popup.dismiss();
                    deleteWidget(placement, null);
                }), shortcutMenuRowParams(true));

        int screenW = getWindow().getDecorView().getWidth();
        int screenH = getWindow().getDecorView().getHeight();
        if (screenW <= 0) screenW = getResources().getDisplayMetrics().widthPixels;
        if (screenH <= 0) screenH = getResources().getDisplayMetrics().heightPixels;
        int menuWidth = Math.min(dp(256), screenW - dp(32));
        menu.measure(View.MeasureSpec.makeMeasureSpec(menuWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int menuHeight = menu.getMeasuredHeight();

        popup.setContentView(menu);
        popup.setWidth(menuWidth);
        popup.setHeight(ViewGroup.LayoutParams.WRAP_CONTENT);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setElevation(dp(12));
        popup.setOutsideTouchable(true);
        popup.setFocusable(true);
        container.setForeground(editStackTargetFrame(palette));
        popup.setOnDismissListener(() -> {
            if (shortcutActionPopup == popup) shortcutActionPopup = null;
            container.setForeground(resizingShortcutId == placement.id
                    ? editStackTargetFrame(AtlasTheme.palette(HomeActivity.this))
                    : editWidgetFrame(AtlasTheme.palette(HomeActivity.this)));
        });

        Rect bounds = new Rect();
        container.getGlobalVisibleRect(bounds);
        int x = Math.max(dp(16), Math.min(screenW - menuWidth - dp(16), bounds.centerX() - menuWidth / 2));
        int bottomLimit = screenH - ((FrameLayout.LayoutParams) widgetRow.getLayoutParams()).bottomMargin - dp(12);
        int y = bounds.bottom + dp(8);
        if (y + menuHeight > bottomLimit) y = bounds.top - menuHeight - dp(8);
        y = Math.max(dp(16), Math.min(screenH - menuHeight - dp(16), y));
        popup.showAtLocation(widgetRow, Gravity.TOP | Gravity.START, x, y);
        shortcutActionPopup = popup;
    }

    private Button shortcutMenuButton(String title, Drawable startIcon, int textColor, int fillColor,
                                      int rippleColor, Runnable action) {
        Button b = new Button(this);
        b.setText(title);
        b.setTextColor(textColor);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(rippleColor),
                round(fillColor, Color.TRANSPARENT, 16), null));
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTypeface(null, Typeface.BOLD);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setPadding(dp(16), 0, dp(16), 0);
        b.setMinimumHeight(dp(54));
        b.setMinHeight(dp(54));
        if (startIcon != null) {
            b.setCompoundDrawables(startIcon, null, null, null);
            b.setCompoundDrawablePadding(dp(12));
        }
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private LinearLayout.LayoutParams shortcutMenuRowParams(boolean withTopMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(54));
        if (withTopMargin) lp.topMargin = dp(6);
        return lp;
    }

    private Runnable addWidgetEditControls(FrameLayout container, Supplier<View> activeHost,
                                           Supplier<WidgetPlacement> activePlacement,
                                           Map<WidgetPlacement, AppWidgetProviderInfo> available,
                                           List<WidgetPlacement> members,
                                           List<WidgetPlacement> visible, Point minSize) {
        WidgetPlacement initial = activePlacement.get();
        if (members.size() == 1 && isBuiltIn(initial.id, SHORTCUT_WIDGET_ID)) {
            addShortcutEditControls(container, activeHost, activePlacement, members, minSize);
            return () -> { };
        }
        AtlasTheme.Palette palette = AtlasTheme.palette(this);
        int badgeStroke = withAlpha(palette.text, 44);
        container.setForeground(editWidgetFrame(palette));
        AppWidgetProviderInfo initialInfo = available.get(initial);
        String initialTitle = widgetTitle(initial, initialInfo);
        String layoutTitle = initial.stack == null ? initialTitle : "стак";
        View dragSurface = new View(this);
        dragSurface.setContentDescription("Перетащить " + layoutTitle);
        dragSurface.setOnTouchListener(widgetTouch(container, activeHost, activePlacement, members, minSize, false));
        container.addView(dragSurface, new FrameLayout.LayoutParams(-1, -1));

        Button settings = editBadgeButton("⚙", palette, palette.text, badgeStroke);
        settings.setContentDescription("Настроить " + initialTitle);
        settings.setVisibility(hasWidgetSettings(initial, initialInfo) ? View.VISIBLE : View.GONE);
        settings.setOnClickListener(v -> {
            WidgetPlacement current = activePlacement.get();
            if (current.id == DOCK_WIDGET_ID) SettingsActivity.open(this, SettingsActivity.PAGE_DOCK);
            else openWidgetSettings(current);
        });
        container.addView(settings, editBadgeParams(Gravity.TOP | Gravity.LEFT,
                EDIT_BUTTON_MARGIN_DP, EDIT_BUTTON_MARGIN_DP, 0, 0));

        Button delete = editBadgeButton("×", palette, EDIT_DELETE_COLOR, withAlpha(EDIT_DELETE_COLOR, 110));
        delete.setTextSize(24);
        delete.setContentDescription("Удалить " + initialTitle);
        delete.setOnClickListener(v -> {
            WidgetPlacement current = activePlacement.get();
            deleteWidget(current, available.get(current));
        });
        container.addView(delete, editBadgeParams(Gravity.TOP | Gravity.RIGHT,
                0, EDIT_BUTTON_MARGIN_DP, EDIT_BUTTON_MARGIN_DP, 0));

        Button unstack = null;
        if (members.size() > 1) {
            unstack = editBadgeButton("↗", palette, palette.text, badgeStroke);
            unstack.setContentDescription("Вынуть из стака: " + initialTitle);
            unstack.setOnClickListener(v -> {
                WidgetPlacement current = activePlacement.get();
                unstackWidget(current, available.get(current));
            });
            boolean tallEnough = initial.height >= 3 * EDIT_BUTTON_DP + 2 * EDIT_BUTTON_MARGIN_DP + 20;
            FrameLayout.LayoutParams unstackParams = tallEnough
                    ? editBadgeParams(Gravity.TOP | Gravity.END,
                        0, EDIT_BUTTON_MARGIN_DP + EDIT_BUTTON_DP + 10, EDIT_BUTTON_MARGIN_DP, 0)
                    : editBadgeParams(Gravity.TOP | Gravity.END,
                        0, EDIT_BUTTON_MARGIN_DP, EDIT_BUTTON_MARGIN_DP + EDIT_BUTTON_DP + 10, 0);
            container.addView(unstack, unstackParams);
        }

        Button resize = editBadgeButton("↘", palette, palette.text, badgeStroke);
        resize.setContentDescription("Изменить размер: " + layoutTitle);
        resize.setOnTouchListener(widgetTouch(container, activeHost, activePlacement, members, minSize, true));
        container.addView(resize, editBadgeParams(Gravity.BOTTOM | Gravity.RIGHT,
                0, 0, EDIT_BUTTON_MARGIN_DP, EDIT_BUTTON_MARGIN_DP));

        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (prefs.getBoolean(HIDE_BY_DOUBLE_TAP, false) || prefs.getBoolean(HIDE_BY_PANEL_HOME, false)) {
            ImageView pin = new ImageView(this);
            pin.setImageResource(R.drawable.ic_pin);
            pin.setScaleType(ImageView.ScaleType.CENTER);
            pin.setContentDescription((initial.pinned ? "Открепить " : "Закрепить ") + layoutTitle);
            pin.setBackground(round(
                    initial.pinned ? palette.accent : withAlpha(palette.raised, 232),
                    initial.pinned ? Color.TRANSPARENT : badgeStroke,
                    EDIT_BUTTON_DP / 2));
            pin.setImageTintList(ColorStateList.valueOf(initial.pinned ? palette.onAccent : palette.text));
            pin.setElevation(dp(4));
            pin.setOnClickListener(v -> {
                boolean pinned = !activePlacement.get().pinned;
                for (WidgetPlacement member : members) member.pinned = pinned;
                saveWidgets();
                showWidgets();
            });
            container.addView(pin, editBadgeParams(Gravity.BOTTOM | Gravity.LEFT,
                    EDIT_BUTTON_MARGIN_DP, 0, 0, EDIT_BUTTON_MARGIN_DP));
        }

        Button unstackButton = unstack;
        return () -> {
            WidgetPlacement current = activePlacement.get();
            AppWidgetProviderInfo currentInfo = available.get(current);
            String title = widgetTitle(current, currentInfo);
            settings.setContentDescription("Настроить " + title);
            settings.setVisibility(hasWidgetSettings(current, currentInfo) ? View.VISIBLE : View.GONE);
            delete.setContentDescription("Удалить " + title);
            if (unstackButton != null) unstackButton.setContentDescription("Вынуть из стака: " + title);
        };
    }

    private static boolean hasWidgetSettings(WidgetPlacement placement, AppWidgetProviderInfo info) {
        return info == null || info.configure != null;
    }

    private FrameLayout findStackMergeTarget(WidgetPlacement dragged, FrameLayout draggedContainer,
                                             List<WidgetPlacement> draggedMembers, Point minSize) {
        if (dragged.page < 0 || dragged.page >= pages.size()) return null;
        float centerX = dragged.x + dragged.width / 2f;
        float centerY = dragged.y + dragged.height / 2f;
        FrameLayout page = pages.get(dragged.page);
        for (int i = page.getChildCount() - 1; i >= 0; i--) {
            View child = page.getChildAt(i);
            if (child == draggedContainer || !(child instanceof FrameLayout)
                    || !(child.getTag() instanceof WidgetPlacement)) continue;
            WidgetPlacement candidate = (WidgetPlacement) child.getTag();
            if (draggedMembers.contains(candidate)) continue;
            float insetX = Math.min(candidate.width * 0.15f, WIDGET_SIZE_UNIT_DP / 4f);
            float insetY = Math.min(candidate.height * 0.15f, WIDGET_SIZE_UNIT_DP / 4f);
            if (centerX >= candidate.x + insetX && centerX <= candidate.x + candidate.width - insetX
                    && centerY >= candidate.y + insetY && centerY <= candidate.y + candidate.height - insetY
                    && minSize.x <= candidate.width && minSize.y <= candidate.height) {
                return (FrameLayout) child;
            }
        }
        return null;
    }

    private View.OnTouchListener widgetTouch(FrameLayout container, Supplier<View> activeHost,
                                             Supplier<WidgetPlacement> activePlacement, List<WidgetPlacement> members,
                                             Point minSize, boolean resizing) {
        return widgetTouch(container, activeHost, activePlacement, members, minSize, resizing, false, null);
    }

    private View.OnTouchListener widgetTouch(FrameLayout container, Supplier<View> activeHost,
                                             Supplier<WidgetPlacement> activePlacement, List<WidgetPlacement> members,
                                             Point minSize, boolean resizing, boolean allowDeleteZone,
                                             Runnable onTap) {
        boolean canSwipeStack = !resizing && container instanceof WidgetStackView;
        int touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        return new View.OnTouchListener() {
            WidgetPlacement placement;
            View hostView;
            float startX;
            float startY;
            int originalX;
            int originalY;
            int originalWidth;
            int originalHeight;
            int originalClockSize;
            int originalPage;
            int edgeDirection;
            boolean movedPage;
            boolean dragging;
            boolean swipingStack;
            boolean overDeleteZone;
            boolean menuOpenedByHold;
            int stackSwipeDirection;
            FrameLayout highlightedTarget;
            final Runnable edgeMove = new Runnable() {
                @Override public void run() {
                    movedPage |= currentPage + edgeDirection >= 0;
                    moveWhileDragging(container, placement, members, currentPage + edgeDirection);
                    widgetRow.postDelayed(this, PAGE_EDGE_REPEAT_MS);
                }
            };
            final Runnable startStackDrag = new Runnable() {
                @Override public void run() {
                    if (dragging || swipingStack || placement == null) return;
                    dragging = true;
                    container.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    beginDragVisuals();
                    updateDropPreview();
                }
            };
            final Runnable openMenuByHold = new Runnable() {
                @Override public void run() {
                    if (dragging || onTap == null || placement == null) return;
                    menuOpenedByHold = true;
                    container.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    onTap.run();
                }
            };

            private void beginDragVisuals() {
                ((View) container.getParent()).setTranslationZ(1);
                container.setTranslationZ(2);
            }

            private void clearHighlightedTarget() {
                if (highlightedTarget == null) return;
                highlightedTarget.setForeground(editWidgetFrame(AtlasTheme.palette(HomeActivity.this)));
                highlightedTarget.setScaleX(1f);
                highlightedTarget.setScaleY(1f);
                highlightedTarget = null;
            }

            private void setHighlightedTarget(FrameLayout target) {
                if (highlightedTarget == target) return;
                clearHighlightedTarget();
                if (target != null) {
                    highlightedTarget = target;
                    highlightedTarget.setForeground(editStackTargetFrame(AtlasTheme.palette(HomeActivity.this)));
                    highlightedTarget.setScaleX(1.03f);
                    highlightedTarget.setScaleY(1.03f);
                }
            }

            private void updateDropPreview() {
                if (overDeleteZone) {
                    clearHighlightedTarget();
                    container.setScaleX(0.85f);
                    container.setScaleY(0.85f);
                    container.setAlpha(0.65f);
                    dropTarget.setVisibility(View.GONE);
                    return;
                }
                FrameLayout mergeTarget = resizing ? null : findStackMergeTarget(placement, container, members, minSize);
                if (mergeTarget != null) {
                    setHighlightedTarget(mergeTarget);
                    container.setScaleX(0.92f);
                    container.setScaleY(0.92f);
                    container.setAlpha(0.85f);
                    dropTarget.setVisibility(View.GONE);
                    return;
                }
                clearHighlightedTarget();
                container.setScaleX(1f);
                container.setScaleY(1f);
                container.setAlpha(1f);
                WidgetGrid grid = widgetGrid();
                WidgetPlacement target = grid == null ? null : snappedPlacement(grid);
                boolean fits = target != null;
                AtlasTheme.Palette palette = AtlasTheme.palette(HomeActivity.this);
                int color = fits ? palette.accent : EDIT_DELETE_COLOR;
                FrameLayout.LayoutParams targetParams = new FrameLayout.LayoutParams(
                        dp(fits ? target.width : originalWidth), dp(fits ? target.height : originalHeight));
                targetParams.leftMargin = dp(fits ? target.x : originalX);
                targetParams.topMargin = dp(fits ? target.y : originalY);
                dropTarget.setLayoutParams(targetParams);
                dropTarget.setBackground(roundStroke(withAlpha(color, 44), withAlpha(color, 210), dp(2), EDIT_CORNER_DP));
                dropTarget.setVisibility(View.VISIBLE);
            }

            @Override public boolean onTouch(View view, MotionEvent event) {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    placement = activePlacement.get();
                    hostView = activeHost.get();
                    startX = event.getRawX();
                    startY = event.getRawY();
                    originalX = placement.x;
                    originalY = placement.y;
                    originalWidth = placement.width;
                    originalHeight = placement.height;
                    originalClockSize = placement.clockSize;
                    originalPage = placement.page;
                    edgeDirection = 0;
                    movedPage = false;
                    swipingStack = false;
                    overDeleteZone = false;
                    menuOpenedByHold = false;
                    stackSwipeDirection = 0;
                    clearHighlightedTarget();
                    // Page swipes must not take the drag; the widget is drawn above the page it may move to.
                    view.getParent().requestDisallowInterceptTouchEvent(true);
                    if (canSwipeStack) {
                        dragging = false;
                        widgetRow.postDelayed(startStackDrag, STACK_DRAG_HOLD_MS);
                    } else if (onTap != null) {
                        dragging = false;
                        widgetRow.postDelayed(openMenuByHold, SHORTCUT_MENU_HOLD_MS);
                    } else {
                        dragging = true;
                        beginDragVisuals();
                        if (allowDeleteZone) setShortcutDragDeleteVisible(true, false);
                    }
                    return true;
                }
                if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
                    if (canSwipeStack && !dragging) {
                        if (swipingStack) return true;
                        float rawDx = event.getRawX() - startX;
                        float rawDy = event.getRawY() - startY;
                        if (Math.max(Math.abs(rawDx), Math.abs(rawDy)) <= touchSlop) return true;
                        widgetRow.removeCallbacks(startStackDrag);
                        if (Math.abs(rawDy) > Math.abs(rawDx)) {
                            swipingStack = true;
                            stackSwipeDirection = rawDy < 0 ? 1 : -1;
                            return true;
                        }
                        dragging = true;
                        beginDragVisuals();
                    } else if (!dragging) {
                        if (Math.hypot(event.getRawX() - startX, event.getRawY() - startY) <= touchSlop) return true;
                        widgetRow.removeCallbacks(openMenuByHold);
                        if (menuOpenedByHold) dismissShortcutActionPopup();
                        dragging = true;
                        beginDragVisuals();
                        if (allowDeleteZone) setShortcutDragDeleteVisible(true, false);
                    }
                    int dx = pxToDp(event.getRawX() - startX);
                    int dy = pxToDp(event.getRawY() - startY);
                    int areaWidth = pxToDp(widgetRow.getWidth());
                    int areaHeight = pxToDp(widgetRow.getHeight() - widgetRow.getPaddingTop());
                    if (resizing) {
                        placement.width = Math.min(areaWidth - placement.x, Math.max(minSize.x, originalWidth + dx));
                        placement.height = Math.min(areaHeight - placement.y, Math.max(minSize.y, originalHeight + dy));
                    } else {
                        placement.x = Math.max(0, Math.min(areaWidth - placement.width, originalX + dx));
                        placement.y = Math.max(0, Math.min(areaHeight - placement.height, originalY + dy));
                    }
                    FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) container.getLayoutParams();
                    params.width = dp(placement.width);
                    params.height = dp(placement.height);
                    params.leftMargin = dp(placement.x);
                    params.topMargin = dp(placement.y);
                    container.setLayoutParams(params);
                    if (resizing && isBuiltIn(placement.id, CLOCK_WIDGET_ID))
                        placement.clockSize = Math.max(28, Math.round((float) originalClockSize * placement.width / originalWidth));
                    if (resizing && hostView != null && !(hostView instanceof AppWidgetHostView))
                        updateBuiltIn(hostView, placement);
                    if (!resizing && allowDeleteZone) {
                        boolean over = isOverDeleteZone(event.getRawX(), event.getRawY());
                        if (over != overDeleteZone) {
                            overDeleteZone = over;
                            setShortcutDragDeleteVisible(true, over);
                            if (over) deleteDropZone.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        }
                    }
                    if (!resizing && multiplePagesEnabled(HomeActivity.this)) {
                        if (overDeleteZone) {
                            edgeDirection = 0;
                            widgetRow.removeCallbacks(edgeMove);
                        } else {
                            int[] row = new int[2];
                            widgetRow.getLocationOnScreen(row);
                            float x = event.getRawX() - row[0];
                            int direction = x < dp(PAGE_EDGE_DP) ? -1 : x > widgetRow.getWidth() - dp(PAGE_EDGE_DP) ? 1 : 0;
                            if (direction != edgeDirection) {
                                edgeDirection = direction;
                                widgetRow.removeCallbacks(edgeMove);
                                if (direction != 0) widgetRow.postDelayed(edgeMove, PAGE_EDGE_DELAY_MS);
                            }
                        }
                    }
                    updateDropPreview();
                    return true;
                }
                if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    widgetRow.removeCallbacks(startStackDrag);
                    widgetRow.removeCallbacks(openMenuByHold);
                    widgetRow.removeCallbacks(edgeMove);
                    clearHighlightedTarget();
                    boolean wasOverDelete = overDeleteZone;
                    overDeleteZone = false;
                    if (allowDeleteZone && dragging) setShortcutDragDeleteVisible(false, false);
                    container.setScaleX(1f);
                    container.setScaleY(1f);
                    container.setAlpha(1f);
                    if (canSwipeStack && !dragging) {
                        if (event.getActionMasked() == MotionEvent.ACTION_UP && swipingStack
                                && (startY - event.getRawY()) * stackSwipeDirection > touchSlop) {
                            ((WidgetStackView) container).step(stackSwipeDirection);
                        }
                        return true;
                    }
                    if (!dragging) {
                        if (event.getActionMasked() == MotionEvent.ACTION_UP && onTap != null && !menuOpenedByHold)
                            onTap.run();
                        return true;
                    }
                    dropTarget.setVisibility(View.GONE);
                    if (allowDeleteZone && wasOverDelete && event.getActionMasked() == MotionEvent.ACTION_UP) {
                        container.setTranslationZ(0);
                        ((View) container.getParent()).setTranslationZ(0);
                        deleteWidget(placement, null);
                        return true;
                    }
                    FrameLayout mergeTarget = !resizing && event.getActionMasked() == MotionEvent.ACTION_UP
                            ? findStackMergeTarget(placement, container, members, minSize) : null;
                    if (mergeTarget != null) {
                        WidgetPlacement targetPlacement = (WidgetPlacement) mergeTarget.getTag();
                        if (mergeIntoStack(targetPlacement, members, placement)) {
                            saveWidgets();
                            container.setTranslationZ(0);
                            ((View) container.getParent()).setTranslationZ(0);
                            widgetRow.post(HomeActivity.this::showWidgets);
                            return true;
                        }
                    }
                    WidgetGrid grid = widgetGrid();
                    WidgetPlacement target = event.getActionMasked() == MotionEvent.ACTION_CANCEL || grid == null
                            ? null : snappedPlacement(grid);
                    if (target == null) {
                        placement.x = originalX;
                        placement.y = originalY;
                        placement.width = originalWidth;
                        placement.height = originalHeight;
                        placement.page = originalPage;
                        currentPage = originalPage;
                    } else {
                        placement.x = target.x;
                        placement.y = target.y;
                        placement.width = target.width;
                        placement.height = target.height;
                        if (isBuiltIn(placement.id, CLOCK_WIDGET_ID) && resizing)
                            placement.clockSize = Math.max(28, Math.round((float) originalClockSize * placement.width / originalWidth));
                        for (WidgetPlacement member : members) {
                            if (member == placement) continue;
                            if (resizing && isBuiltIn(member.id, CLOCK_WIDGET_ID))
                                member.clockSize = Math.max(28, Math.round((float) member.clockSize * placement.width / originalWidth));
                            member.copyPositionFrom(placement);
                        }
                        saveWidgets();
                    }
                    if (isBuiltIn(placement.id, CLOCK_WIDGET_ID) && resizing) {
                        placement.clockSize = Math.max(28, Math.round((float) originalClockSize * placement.width / originalWidth));
                    }
                    FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) container.getLayoutParams();
                    params.width = dp(placement.width);
                    params.height = dp(placement.height);
                    params.leftMargin = dp(placement.x);
                    params.topMargin = dp(placement.y);
                    container.setLayoutParams(params);
                    if (resizing && hostView != null) {
                        if (hostView instanceof AppWidgetHostView) updateWidgetSize((AppWidgetHostView) hostView, placement);
                        else updateBuiltIn(hostView, placement);
                    }
                    container.setTranslationZ(0);
                    ((View) container.getParent()).setTranslationZ(0);
                    // The widget belongs to the page it was dropped on; views are rebuilt once this touch is over.
                    if (movedPage || resizing && members.size() > 1) widgetRow.post(HomeActivity.this::showWidgets);
                    return true;
                }
                return true;
            }

            // The grid position the widget takes on release, or null when it returns to its original place.
            private WidgetPlacement snappedPlacement(WidgetGrid grid) {
                List<WidgetPlacement> occupied = onPage(widgets, placement.page);
                occupied.removeAll(members);
                int columns = resizing ? grid.nearestSpan(placement.width, grid.cellWidth, grid.columns)
                        : grid.span(placement.width, grid.cellWidth, grid.columns);
                int rows = resizing ? grid.nearestSpan(placement.height, grid.cellHeight, grid.rows)
                        : grid.span(placement.height, grid.cellHeight, grid.rows);
                Point slot;
                if (resizing) {
                    columns = Math.max(columns, grid.span(minSize.x, grid.cellWidth, grid.columns));
                    rows = Math.max(rows, grid.span(minSize.y, grid.cellHeight, grid.rows));
                    int column = originalX / grid.cellWidth;
                    int row = originalY / grid.cellHeight;
                    slot = column + columns <= grid.columns && row + rows <= grid.rows &&
                            gridSlotFree(grid, column, row, columns, rows, occupied)
                            ? new Point(column, row) : null;
                } else {
                    slot = findGridSlot(grid, placement.x, placement.y, columns, rows, occupied);
                }
                if (slot == null) return null;
                WidgetPlacement target = new WidgetPlacement(placement.id, 0, 0, 0, 0);
                setGridPlacement(target, grid, slot, columns, rows);
                return target;
            }
        };
    }

    private boolean layoutUnreadable;

    private void loadSavedState() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        loadFavorites(prefs);
        try {
            JSONArray savedWidgets = new JSONArray(prefs.getString(WIDGETS, "[]"));
            for (int i = 0; i < savedWidgets.length(); i++) {
                Object saved = savedWidgets.get(i);
                if (saved instanceof JSONObject) {
                    JSONObject item = (JSONObject) saved;
                    WidgetPlacement placement = new WidgetPlacement(item.getInt("id"), item.getInt("x"), item.getInt("y"),
                            item.getInt("width"), item.getInt("height"));
                    placement.clockSize = item.optInt("clockSize", 0);
                    placement.page = item.optInt("page", 0);
                    if (isBuiltIn(placement.id, SHORTCUT_WIDGET_ID))
                        placement.component = item.optString("component", null);
                    placement.pinned = item.optBoolean("pinned", false);
                    Object stack = item.opt("stack");
                    if (stack instanceof String && !((String) stack).isEmpty()) {
                        placement.stack = (String) stack;
                        placement.stackActive = item.optBoolean("stackActive", false);
                    }
                    String provider = item.optString("provider", "");
                    if (!provider.isEmpty()) placement.provider = provider;
                    widgets.add(placement);
                } else {
                    int id = savedWidgets.getInt(i);
                    widgets.add(new WidgetPlacement(id, 0, i * 210, 0, 0));
                }
            }
            if (!prefs.getBoolean(WIDGET_PADDING_MIGRATED, false)) {
                for (WidgetPlacement widget : widgets) {
                    if (widget.width == 0 || widget.height == 0) continue;
                    AppWidgetProviderInfo info = widgetManager.getAppWidgetInfo(widget.id);
                    if (info == null) continue;
                    Point padding = widgetPaddingDp(info);
                    widget.width += padding.x;
                    widget.height += padding.y;
                }
                saveWidgets();
            }
        } catch (JSONException | ClassCastException e) {
            Log.e("AtlasLauncher", "Cannot read widget layout", e);
            widgets.clear();
            layoutUnreadable = true;
            Toast.makeText(this, "Не удалось прочитать рабочий стол. Сохранение виджетов отключено "
                    + "до восстановления настроек.", Toast.LENGTH_LONG).show();
        }
    }

    private void loadFavorites(SharedPreferences prefs) {
        favorites.clear();
        try {
            JSONArray saved = new JSONArray(prefs.getString(FAVORITES, "[]"));
            for (int i = 0; i < saved.length(); i++) favorites.add(saved.getString(i));
        } catch (JSONException e) {
            favorites.clear();
        }
    }

    private void saveWidgets() {
        if (layoutUnreadable) return;
        JSONArray saved = new JSONArray();
        for (WidgetPlacement widget : widgets) {
            JSONObject item = new JSONObject();
            try {
                item.put("id", widget.id);
                item.put("x", widget.x);
                item.put("y", widget.y);
                item.put("width", widget.width);
                item.put("height", widget.height);
                item.put("page", widget.page);
                if (widget.pinned) item.put("pinned", true);
                if (widget.stack != null) {
                    item.put("stack", widget.stack);
                    if (widget.stackActive) item.put("stackActive", true);
                }
                if (isBuiltIn(widget.id, CLOCK_WIDGET_ID)) item.put("clockSize", widget.clockSize);
                if (isBuiltIn(widget.id, SHORTCUT_WIDGET_ID)) item.put("component", widget.component);
                if (widget.id >= 0) {
                    if (widget.provider == null) {
                        AppWidgetProviderInfo info = widgetManager.getAppWidgetInfo(widget.id);
                        if (info != null) widget.provider = info.provider.flattenToString();
                    }
                    if (widget.provider != null) item.put("provider", widget.provider);
                }
                saved.put(item);
            } catch (JSONException e) { throw new IllegalStateException(e); }
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(WIDGETS, saved.toString())
                .putBoolean(WIDGET_PADDING_MIGRATED, true)
                .apply();
    }

    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }
    private int pxToDp(float value) { return Math.round(value / getResources().getDisplayMetrics().density); }

    private boolean swipeUpAllAppsEnabled() {
        return getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(SWIPE_UP_ALL_APPS, true);
    }

    private void beginDrawerPull() {
        drawerPullToken++;
        drawerPullLaunching = false;
        if (drawerPullOverlay == null) {
            drawerPullOverlay = new FrameLayout(this);
            drawerPullOverlay.setVisibility(View.GONE);
            drawerPullScrim = new View(this);
            drawerPullScrim.setBackgroundColor(Color.BLACK);
            drawerPullOverlay.addView(drawerPullScrim, new FrameLayout.LayoutParams(-1, -1));
            drawerPullSheet = new FrameLayout(this);
            drawerPullOverlay.addView(drawerPullSheet,
                    new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL | Gravity.TOP));
            rootBackdrop.addView(drawerPullOverlay, new FrameLayout.LayoutParams(-1, -1));
        }
        drawerPullOverlay.removeCallbacks(drawerPullCleanup);
        drawerPullScrim.animate().cancel();
        drawerPullSheet.animate().cancel();
        if (pageLayer != null) pageLayer.animate().cancel();

        int statusTop = desktopContent.getPaddingTop();
        int navBottom = desktopContent.getPaddingBottom();
        int rootHeight = rootBackdrop.getHeight();
        int availableHeight = Math.max(dp(200), rootHeight - statusTop - navBottom);
        int sheetWidth = AllAppsActivity.overlayWidth(this);
        int sheetHeight = Math.min(availableHeight, AllAppsActivity.overlayHeight(this));
        int sheetTop = statusTop + (availableHeight - sheetHeight) / 2;
        FrameLayout.LayoutParams sheetParams = (FrameLayout.LayoutParams) drawerPullSheet.getLayoutParams();
        sheetParams.width = sheetWidth;
        sheetParams.height = sheetHeight;
        sheetParams.topMargin = sheetTop;
        drawerPullSheet.setLayoutParams(sheetParams);

        AtlasTheme.Palette palette = AtlasTheme.palette(this);
        drawerPullSheet.setBackground(AtlasTheme.panelDrawable(this, 30, palette));
        drawerPullSheet.removeAllViews();

        View handle = new View(this);
        handle.setBackground(Ui.rounded(withAlpha(palette.textMuted, 110), dp(2)));
        FrameLayout.LayoutParams handleParams = new FrameLayout.LayoutParams(dp(42), dp(4),
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        handleParams.topMargin = dp(7);
        drawerPullSheet.addView(handle, handleParams);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(22), dp(18), dp(22), dp(12));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(label("Все приложения", 22, palette.text, true), new LinearLayout.LayoutParams(0, -2, 1));
        Button close = AllAppsActivity.createCloseButton(this, palette, "", () -> { });
        close.setClickable(false);
        close.setFocusable(false);
        titleRow.addView(close, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-1, dp(56));
        titleParams.bottomMargin = dp(10);
        header.addView(titleRow, titleParams);

        LinearLayout searchStub = new LinearLayout(this);
        searchStub.setOrientation(LinearLayout.HORIZONTAL);
        searchStub.setGravity(Gravity.CENTER_VERTICAL);
        searchStub.setBackground(AtlasTheme.inputDrawable(this, 18, palette));
        searchStub.setPadding(dp(16), 0, dp(16), 0);
        ImageView searchIcon = new ImageView(this);
        searchIcon.setImageResource(R.drawable.ic_search);
        searchIcon.setImageTintList(ColorStateList.valueOf(palette.textMuted));
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(20), dp(20));
        iconParams.rightMargin = dp(12);
        searchStub.addView(searchIcon, iconParams);
        searchStub.addView(label("Поиск приложений", 16, palette.textMuted, false));
        header.addView(searchStub, new LinearLayout.LayoutParams(-1, dp(54)));

        drawerPullSheet.addView(header, new FrameLayout.LayoutParams(-1, -1));

        // Start emerging from the bottom edge of the visible desktop (right above the climate panel).
        int visibleBottom = desktopContent.getTop() + widgetRow.getBottom();
        drawerPullStartY = Math.max(dp(120), visibleBottom - sheetTop);
        drawerPullOverlay.setVisibility(View.VISIBLE);
        drawerPullScrim.setAlpha(0f);
        drawerPullSheet.setTranslationY(drawerPullStartY);
        drawerPullSheet.setAlpha(0f);
        if (pageLayer != null) {
            pageLayer.setPivotX(pageLayer.getWidth() / 2f);
            pageLayer.setPivotY(pageLayer.getHeight() / 2f);
        }
    }

    private void updateDrawerPull(float drag) {
        if (drawerPullOverlay == null) return;
        float clamped = Math.max(0f, drag);
        float travel = Math.max(dp(220), drawerPullStartY * 0.55f);
        float progress = Math.min(1f, clamped / travel);
        float sheetY = clamped <= drawerPullStartY
                ? drawerPullStartY - clamped
                : -Math.min(dp(18), (clamped - drawerPullStartY) * 0.15f);
        drawerPullSheet.setTranslationY(sheetY);
        drawerPullSheet.setAlpha(Math.min(1f, clamped / dp(28)));
        drawerPullScrim.setAlpha(DRAWER_PULL_DIM * progress);
        if (pageLayer != null) {
            float scale = 1f - 0.04f * progress;
            pageLayer.setScaleX(scale);
            pageLayer.setScaleY(scale);
            pageLayer.setTranslationY(-dp(28) * progress);
            pageLayer.setAlpha(1f - 0.25f * progress);
        }
    }

    private void cancelDrawerPull() {
        if (drawerPullOverlay == null || drawerPullOverlay.getVisibility() != View.VISIBLE) return;
        int token = ++drawerPullToken;
        drawerPullLaunching = false;
        drawerPullOverlay.removeCallbacks(drawerPullCleanup);
        DecelerateInterpolator ease = new DecelerateInterpolator(1.8f);
        drawerPullScrim.animate().cancel();
        drawerPullScrim.animate().alpha(0f).setDuration(DRAWER_PULL_RESET_MS).setInterpolator(ease).start();
        drawerPullSheet.animate().cancel();
        drawerPullSheet.animate()
                .translationY(drawerPullStartY)
                .alpha(0f)
                .setDuration(DRAWER_PULL_RESET_MS)
                .setInterpolator(ease)
                .withEndAction(() -> {
                    if (token != drawerPullToken) return;
                    drawerPullOverlay.setVisibility(View.GONE);
                })
                .start();
        restorePageLayer(true);
    }

    private void completeDrawerPull(float velocityY) {
        if (drawerPullOverlay == null) {
            AllAppsActivity.open(this, true);
            return;
        }
        int token = ++drawerPullToken;
        drawerPullLaunching = true;
        drawerPullOverlay.removeCallbacks(drawerPullCleanup);
        float remaining = Math.max(0f, drawerPullSheet.getTranslationY());
        float fraction = drawerPullStartY > 0f ? Math.min(1f, remaining / drawerPullStartY) : 0f;
        float speedBoost = Math.min(0.45f, Math.max(0f, -velocityY) / dp(4000));
        long duration = Math.max(90L, Math.round((80 + 140 * fraction) * (1f - speedBoost)));
        DecelerateInterpolator ease = new DecelerateInterpolator(2f);
        drawerPullScrim.animate().cancel();
        drawerPullScrim.animate().alpha(DRAWER_PULL_DIM).setDuration(duration).setInterpolator(ease).start();
        if (pageLayer != null) {
            pageLayer.animate().cancel();
            pageLayer.animate()
                    .scaleX(0.96f)
                    .scaleY(0.96f)
                    .translationY(-dp(28))
                    .alpha(0.75f)
                    .setDuration(duration)
                    .setInterpolator(ease)
                    .start();
        }
        drawerPullSheet.animate().cancel();
        drawerPullSheet.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(duration)
                .setInterpolator(ease)
                .withEndAction(() -> {
                    if (token != drawerPullToken) return;
                    AllAppsActivity.open(HomeActivity.this, true);
                    drawerPullOverlay.postDelayed(drawerPullCleanup, 600);
                })
                .start();
    }

    private void restorePageLayer(boolean animate) {
        if (pageLayer == null) return;
        pageLayer.animate().cancel();
        if (animate && (pageLayer.getScaleX() != 1f || pageLayer.getTranslationY() != 0f || pageLayer.getAlpha() != 1f)) {
            pageLayer.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationY(0f)
                    .alpha(1f)
                    .setDuration(DRAWER_PULL_RESET_MS)
                    .setInterpolator(new DecelerateInterpolator(1.8f))
                    .start();
        } else {
            pageLayer.setScaleX(1f);
            pageLayer.setScaleY(1f);
            pageLayer.setTranslationY(0f);
            pageLayer.setAlpha(1f);
        }
    }

    private void resetDrawerPull(boolean animatePageLayer) {
        drawerPullToken++;
        drawerPullLaunching = false;
        if (drawerPullOverlay != null) {
            drawerPullOverlay.removeCallbacks(drawerPullCleanup);
            drawerPullScrim.animate().cancel();
            drawerPullSheet.animate().cancel();
            drawerPullOverlay.setVisibility(View.GONE);
        }
        restorePageLayer(animatePageLayer);
    }

    /** The widget area: horizontal swipes switch pages, and a single-finger swipe up opens All Apps. */
    private final class PagedRow extends FrameLayout {
        private final int touchSlop = ViewConfiguration.get(HomeActivity.this).getScaledTouchSlop();
        private final int minFling = ViewConfiguration.get(HomeActivity.this).getScaledMinimumFlingVelocity() * 4;
        private final VelocityTracker velocity = VelocityTracker.obtain();
        private float downX;
        private float downY;
        private boolean paging;
        private boolean swipingUp;
        private boolean pullBuiltInDrawer;
        private boolean blocked;

        PagedRow(Context context) {
            super(context);
        }

        @Override public boolean shouldDelayChildPressedState() {
            return pages.size() > 1 || (!editingWidgets && swipeUpAllAppsEnabled());
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent event) {
            return trackPaging(event);
        }

        @Override public boolean performClick() {
            return super.performClick();
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            boolean wasHandling = paging || swipingUp;
            if (!trackPaging(event)) return super.onTouchEvent(event);
            if (!wasHandling) {
                // A swipe that started on empty space does not click it.
                MotionEvent cancel = MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.onTouchEvent(cancel);
                cancel.recycle();
            }
            return true;
        }

        /** Returns true once the gesture is a page swipe or an upward swipe for All Apps. */
        private boolean trackPaging(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                velocity.clear();
                downX = event.getX();
                downY = event.getY();
                paging = false;
                swipingUp = false;
                blocked = drawerPullLaunching;
            }
            velocity.addMovement(event);
            if (action == MotionEvent.ACTION_POINTER_DOWN) {
                // Multi-finger gestures are neither page swipes nor All Apps swipes.
                if (paging && !blocked) snapToPage(currentPage);
                if (swipingUp && pullBuiltInDrawer && !blocked) cancelDrawerPull();
                swipingUp = false;
                blocked = true;
            } else if (action == MotionEvent.ACTION_MOVE && !blocked) {
                float dx = event.getX() - downX;
                float dy = event.getY() - downY;
                if (!paging && !swipingUp) {
                    if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy)) {
                        if (pages.size() < 2 || canScroll(this, downX, downY, dx)) {
                            blocked = true;
                            return false;
                        }
                        paging = true;
                        downX += Math.signum(dx) * touchSlop;
                        dx = event.getX() - downX;
                    } else if (Math.abs(dy) > touchSlop && Math.abs(dy) > Math.abs(dx)) {
                        // Swipe up opens All Apps unless disabled, editing, or a stack/scrollable widget under the finger takes it.
                        if (dy > 0 || editingWidgets || !swipeUpAllAppsEnabled() || canScrollVertical(this, downX, downY, 1)) {
                            blocked = true;
                            return false;
                        }
                        swipingUp = true;
                        downY -= touchSlop;
                        pullBuiltInDrawer = getSharedPreferences(PREFS, MODE_PRIVATE)
                                .getString(DRAWER_ACTIVITY, "").isEmpty();
                        if (pullBuiltInDrawer) beginDrawerPull();
                    } else {
                        return false;
                    }
                }
                if (paging) {
                    // Past the first and the last page the pages follow the finger only a little.
                    if (dx > 0 && currentPage == 0 || dx < 0 && currentPage == pages.size() - 1) dx /= 3;
                    layoutPages(dx);
                } else if (swipingUp && pullBuiltInDrawer) {
                    updateDrawerPull(downY - event.getY());
                }
            } else if ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) && !blocked) {
                if (paging) {
                    velocity.computeCurrentVelocity(1000);
                    float dx = event.getX() - downX;
                    int page = currentPage;
                    if (action == MotionEvent.ACTION_UP && (dx < -getWidth() / 4f || velocity.getXVelocity() < -minFling)) page++;
                    else if (action == MotionEvent.ACTION_UP && (dx > getWidth() / 4f || velocity.getXVelocity() > minFling)) page--;
                    snapToPage(page);
                } else if (swipingUp) {
                    velocity.computeCurrentVelocity(1000);
                    float upDistance = downY - event.getY();
                    float yVelocity = velocity.getYVelocity();
                    if (action == MotionEvent.ACTION_UP && upDistance > 0
                            && (upDistance > dp(72) || yVelocity < -minFling)) {
                        if (pullBuiltInDrawer) completeDrawerPull(yVelocity);
                        else AllAppsActivity.open(HomeActivity.this);
                    } else if (pullBuiltInDrawer) {
                        cancelDrawerPull();
                    }
                    swipingUp = false;
                    return true;
                }
            }
            return paging || swipingUp;
        }
    }

    private static boolean canScrollVertical(View view, float x, float y, int direction) {
        if (view instanceof WidgetStackView) return true;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View child = group.getChildAt(i);
                float childX = x + group.getScrollX() - child.getLeft() - child.getTranslationX();
                float childY = y + group.getScrollY() - child.getTop() - child.getTranslationY();
                if (child.getVisibility() == View.VISIBLE && childX >= 0 && childY >= 0 && childX < child.getWidth()
                        && childY < child.getHeight() && canScrollVertical(child, childX, childY, direction))
                    return true;
            }
        }
        return view.canScrollVertically(direction);
    }

    private static boolean canScroll(View view, float x, float y, float dx) {
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View child = group.getChildAt(i);
                float childX = x + group.getScrollX() - child.getLeft() - child.getTranslationX();
                float childY = y + group.getScrollY() - child.getTop() - child.getTranslationY();
                if (child.getVisibility() == View.VISIBLE && childX >= 0 && childY >= 0 && childX < child.getWidth()
                        && childY < child.getHeight() && canScroll(child, childX, childY, dx)) return true;
            }
        }
        return view.canScrollHorizontally(dx > 0 ? -1 : 1);
    }

    private static final class WidgetGrid {
        final int width;
        final int height;
        final int columns;
        final int rows;
        final int cellWidth;
        final int cellHeight;

        WidgetGrid(int width, int height) {
            this.width = width;
            columns = Math.max(1, width / WIDGET_GRID_STEP_DP);
            rows = Math.max(1, height / WIDGET_GRID_STEP_DP);
            cellWidth = Math.min(width, WIDGET_GRID_STEP_DP);
            cellHeight = Math.min(height, WIDGET_GRID_STEP_DP);
            this.height = rows * cellHeight;
        }

        int span(int size, int cell, int count) {
            return Math.max(1, Math.min(count, (int) Math.ceil((double) size / cell)));
        }

        int initialSpan(int size, int cell, int count) {
            int rounded = (int) Math.ceil((double) size / WIDGET_SIZE_UNIT_DP) * WIDGET_SIZE_UNIT_DP;
            return span(rounded, cell, count);
        }

        int nearestSpan(int size, int cell, int count) {
            return Math.max(1, Math.min(count, Math.round((float) size / cell)));
        }
    }

    /** Scales a fixed-size widget layout into the padded area instead of cropping it, keeping its proportions. */
    private static final class FittedWidgetView extends AppWidgetHostView {
        // Reapplying RemoteViews may recreate the touched views and cancel the press, so updates wait for the
        // finger to lift; only the latest one is kept.
        private boolean touched;
        private boolean updateDeferred;
        private RemoteViews deferredViews;

        FittedWidgetView(Context context) {
            super(context);
        }

        @Override public void updateAppWidget(RemoteViews views) {
            if (touched) {
                updateDeferred = true;
                deferredViews = views;
                return;
            }
            // An update still waiting for the release is older than this one.
            updateDeferred = false;
            deferredViews = null;
            super.updateAppWidget(views);
        }

        @Override public boolean dispatchTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) touched = true;
            boolean handled = super.dispatchTouchEvent(event);
            // A press nothing in the widget took never brings its release here.
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
                    || action == MotionEvent.ACTION_DOWN && !handled) {
                touched = false;
                // Posted after the click the release has just posted, so the click reaches the views it pressed.
                if (updateDeferred) post(this::applyDeferredUpdate);
            }
            return handled;
        }

        private void applyDeferredUpdate() {
            if (touched || !updateDeferred) return;
            updateDeferred = false;
            RemoteViews views = deferredViews;
            deferredViews = null;
            super.updateAppWidget(views);
        }

        @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            super.onLayout(changed, left, top, right, bottom);
            View content = getChildCount() > 0 ? getChildAt(0) : null;
            ViewGroup.LayoutParams params = content == null ? null : content.getLayoutParams();
            if (params == null || params.width <= 0 || params.height <= 0) return;
            int width = getWidth() - getPaddingLeft() - getPaddingRight();
            int height = getHeight() - getPaddingTop() - getPaddingBottom();
            float scale = Math.min((float) width / params.width, (float) height / params.height);
            content.setPivotX(0);
            content.setPivotY(0);
            content.setScaleX(scale);
            content.setScaleY(scale);
            // The host lays the card out centred; move it into the padded area. The top edge stays in line
            // with neighbouring widgets, any spare height goes below.
            content.setTranslationX(getPaddingLeft() - content.getLeft() + (width - params.width * scale) / 2);
            content.setTranslationY(getPaddingTop() - content.getTop());
        }
    }

    /** Draws its only child scaled and takes the scaled size, so a wrap-content window fits it exactly. */
    private static final class ScaledFrame extends FrameLayout {
        private final float scale;

        ScaledFrame(Context context, View child, float scale) {
            super(context);
            this.scale = scale;
            child.setPivotX(0);
            child.setPivotY(0);
            child.setScaleX(scale);
            child.setScaleY(scale);
            addView(child, new LayoutParams(-2, -2));
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            View child = getChildAt(0);
            // A list measured with an unspecified height shows one row, so bound it by the available height.
            child.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
                    MeasureSpec.makeMeasureSpec((int) (MeasureSpec.getSize(heightSpec) / scale), MeasureSpec.AT_MOST));
            setMeasuredDimension(Math.round(child.getMeasuredWidth() * scale), Math.round(child.getMeasuredHeight() * scale));
        }
    }

    /** Reports taps without taking touches from its children. */
    private static final class TapFrame extends FrameLayout {
        private final Consumer<MotionEvent> onTap;
        private final int touchSlop;
        private float downX;
        private float downY;

        TapFrame(Context context, Consumer<MotionEvent> onTap) {
            super(context);
            this.onTap = onTap;
            touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                downX = event.getX();
                downY = event.getY();
            } else if (event.getActionMasked() == MotionEvent.ACTION_UP
                    && Math.hypot(event.getX() - downX, event.getY() - downY) < touchSlop) {
                onTap.accept(event);
            }
            return false;
        }
    }

    static final class WidgetPlacement {
        static int[] externalIds(List<WidgetPlacement> placements) {
            return placements.stream().mapToInt(widget -> widget.id)
                    .filter(id -> id > 0).distinct().toArray();
        }

        int id;
        int x;
        int y;
        int width;
        int height;
        int clockSize;
        int page;
        // Stays in view while the other widgets are hidden.
        boolean pinned;
        // A stack's position belongs to the whole group. Its active marker follows the widget across a rebind.
        String stack;
        boolean stackActive;
        // Flattened AppWidgetProvider ComponentName so disabled/re-enabled widgets can be rebound.
        String provider;
        String component;
        // Transient: previous appWidgetId after automatic rebind, forwarded once via widget options.
        int restoredFromId = AppWidgetManager.INVALID_APPWIDGET_ID;

        WidgetPlacement(int id, int x, int y, int width, int height) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        boolean copyPositionFrom(WidgetPlacement source) {
            boolean changed = x != source.x || y != source.y || width != source.width || height != source.height
                    || page != source.page || pinned != source.pinned;
            x = source.x;
            y = source.y;
            width = source.width;
            height = source.height;
            page = source.page;
            pinned = source.pinned;
            return changed;
        }
    }

    static final class AppEntry {
        final ComponentName component;
        final String label;
        final Drawable icon;
        final boolean shortcutProvider;

        AppEntry(ComponentName component, String label, Drawable icon) {
            this(component, label, icon, false);
        }

        AppEntry(ComponentName component, String label, Drawable icon, boolean shortcutProvider) {
            this.shortcutProvider = shortcutProvider;
            this.component = component;
            this.label = label;
            this.icon = icon;
        }
    }
}
