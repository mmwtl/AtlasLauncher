package com.ecarx.systemui.plugin;

import android.app.ActivityOptions;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.database.Cursor;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.IBinder;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.Display;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.widget.Toast;

import org.json.JSONArray;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

/**
 * Privileged and standard actions invoked from the custom status bar and navigation bar.
 * Every call is guarded against {@link Throwable} so {@code com.android.systemui} never crashes.
 */
final class SystemActions {
    static final String TAG = "AtlasSystemUI";
    static final String ATLAS_PACKAGE = "com.geely.atlaslauncher";
    static final String ATLAS_HOME_ACTIVITY = "com.mmwtl.atlaslauncher.HomeActivity";
    static final String ATLAS_ALL_APPS_ACTIVITY = "com.mmwtl.atlaslauncher.AllAppsActivity";
    static final String HVAC_PACKAGE = "com.geely.hvac";
    static final String HVAC_MAIN_ACTIVITY = "com.geely.hvac.activity.GlyMainActivity";
    static final String CAR_SETTINGS_PACKAGE = "com.geely.settings";
    static final String CAR_SETTINGS_ACTIVITY = "com.geely.settings.GlySettingsActivity";
    static final String RECENTS_PACKAGE = "com.geely.recents";
    static final String RECENTS_ACTIVITY = "com.geely.recents.RecentsCsdActivity";
    static final String APP_PREFIX = "app:";
    static final String ACTIVITY_PREFIX = "activity:";
    static final String SHORTCUT_PREFIX = "shortcut:";
    private static final String HVAC_QUERY_URI = "content://com.geely.hvac/hvac/query";
    private static final String ACTION_GESTURE_HVAC = "com.geely.screengestureservice.GESTURE_HVAC";
    static final String CAR_VOLUME_GROUP_PREFIX = "android.car.VOLUME_GROUP/";
    static final String CAR_VOLUME_MUTE_PREFIX = "android.car.VOLUME_GROUP_MUTE/";
    static final String CAR_MEDIA_VOLUME_KEY = CAR_VOLUME_GROUP_PREFIX + "0";
    static final String CAR_MEDIA_MUTE_KEY = CAR_VOLUME_MUTE_PREFIX + "0";
    static final int CAR_GROUP_MEDIA = 0;
    static final int CAR_GROUP_NAVI = 1;
    static final int CAR_GROUP_VOICE = 2;
    static final int CAR_GROUP_CALL = 3;
    static final int CAR_GROUP_NOTIFICATION = 4;
    static final int CAR_GROUP_PSD_HEADSET = 8;
    static final int CAR_GROUP_RING = 10;
    static final int[] OBSERVED_CAR_VOLUME_GROUPS = {
            CAR_GROUP_MEDIA,
            CAR_GROUP_NAVI,
            CAR_GROUP_VOICE,
            CAR_GROUP_CALL,
            CAR_GROUP_NOTIFICATION,
            CAR_GROUP_RING
    };
    static final int CAR_VOLUME_MAX = 39;
    private static final String EXTRA_OPEN_ALL_APPS = "open_all_apps";
    private static final String EXTRA_PANEL_HOME = "panel_home";

    static final class VolumeState {
        final int level;
        final int max;
        final boolean muted;
        final boolean carScale;

        VolumeState(int level, int max, boolean muted, boolean carScale) {
            this.level = level;
            this.max = Math.max(1, max);
            this.muted = muted;
            this.carScale = carScale;
        }

        boolean isLoud() {
            return !muted && level * 2 >= max;
        }

        String label() {
            if (carScale) {
                return muted ? "0" : String.valueOf(level);
            }
            if (muted) return "0%";
            return Math.round(level * 100f / max) + "%";
        }
    }

    private static final Map<String, String> LABEL_CACHE = new HashMap<>();

    private SystemActions() {
    }

    /**
     * Resolves {@code com.android.systemui}'s own {@link android.app.Application} context, matching
     * stock {@code PluginContext.getHostContext()}. Required on Android 11+ when obtaining a
     * display-bound {@link android.view.WindowManager} and adding system overlay windows.
     */
    static Context getHostContext(Context fallback) {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object app = at.getMethod("currentApplication").invoke(null);
            if (app instanceof Context) {
                Context appCtx = ((Context) app).getApplicationContext();
                if (appCtx != null) return appCtx;
                return (Context) app;
            }
        } catch (Throwable t) {
            Log.e(TAG, "ActivityThread.currentApplication() failed", t);
        }
        if (fallback != null) {
            Context app = fallback.getApplicationContext();
            return app != null ? app : fallback;
        }
        return null;
    }

    static void pressBack() {
        injectKey(KeyEvent.KEYCODE_BACK);
    }

    static void goHome(Context context) {
        if (context == null) return;
        Bundle options = defaultDisplayOptions();
        try {
            Intent atlas = new Intent(Intent.ACTION_MAIN)
                    .setComponent(new ComponentName(ATLAS_PACKAGE, ATLAS_HOME_ACTIVITY))
                    .putExtra(EXTRA_PANEL_HOME, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            if (isPackageInstalled(context, ATLAS_PACKAGE)) {
                context.startActivity(atlas, options);
                return;
            }
        } catch (Throwable t) {
            Log.w(TAG, "Direct Atlas HOME launch failed, falling back to CATEGORY_HOME", t);
        }
        try {
            Intent home = new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            context.startActivity(home, options);
        } catch (Throwable t) {
            Log.w(TAG, "CATEGORY_HOME launch failed", t);
        }
    }

    static void toggleRecents(Context context, WindowState currentWindow) {
        if (currentWindow != null && RECENTS_PACKAGE.equals(currentWindow.packageName)) {
            pressBack();
            return;
        }
        if (context != null) {
            try {
                Intent recents = new Intent(Intent.ACTION_MAIN)
                        .setComponent(new ComponentName(RECENTS_PACKAGE, RECENTS_ACTIVITY))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(recents, defaultDisplayOptions());
                return;
            } catch (Throwable t) {
                Log.d(TAG, "OEM RecentsCsdActivity unavailable, falling back to system recents: " + t.getMessage());
            }
        }
        if (invokeStatusBarToggleRecents()) return;
        injectKey(KeyEvent.KEYCODE_APP_SWITCH);
    }

    static void openAllApps(Context context) {
        if (context == null) return;
        Bundle options = defaultDisplayOptions();
        try {
            Intent allApps = new Intent()
                    .setComponent(new ComponentName(ATLAS_PACKAGE, ATLAS_ALL_APPS_ACTIVITY))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(allApps, options);
            return;
        } catch (Throwable t) {
            Log.w(TAG, "Direct AllAppsActivity launch failed, trying HomeActivity extra", t);
        }
        try {
            Intent fallback = new Intent(Intent.ACTION_MAIN)
                    .setComponent(new ComponentName(ATLAS_PACKAGE, ATLAS_HOME_ACTIVITY))
                    .putExtra(EXTRA_OPEN_ALL_APPS, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            context.startActivity(fallback, options);
        } catch (Throwable t) {
            Log.w(TAG, "Fallback AllApps launch failed", t);
            toast(context, "Не удалось открыть список приложений");
        }
    }

    /**
     * Toggles the OneOS climate panel: closes it if already open on display 0, otherwise opens it.
     * Mirrors stock {@code HvacUtils.toggleHvac} using {@code content://com.geely.hvac/hvac/query}.
     */
    static void toggleClimate(Context context, WindowState lastWindowState) {
        if (context == null) return;
        if (!isPackageInstalled(context, HVAC_PACKAGE)) {
            toast(context, "Климат не установлен");
            return;
        }
        if (isHvacVisible(lastWindowState)) {
            closeClimate(context);
        } else {
            openClimate(context);
        }
    }

    static boolean isHvacVisible(WindowState lastWindowState) {
        if (lastWindowState != null && HVAC_PACKAGE.equals(lastWindowState.packageName)) {
            return true;
        }
        try {
            Class<?> glySystem = Class.forName("com.geely.os.system.GlySystem");
            Object top = glySystem.getMethod("getTopActivityByDisplayId", int.class).invoke(null, Display.DEFAULT_DISPLAY);
            if (top instanceof ComponentName) {
                ComponentName cn = (ComponentName) top;
                return HVAC_PACKAGE.equals(cn.getPackageName()) || HVAC_MAIN_ACTIVITY.equals(cn.getClassName());
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    static void closeClimate(Context context) {
        if (context == null) return;
        try (Cursor ignored = context.getContentResolver().query(
                Uri.parse(HVAC_QUERY_URI), new String[]{"close", "0"}, null, null, null)) {
            return;
        } catch (Throwable t) {
            Log.w(TAG, "HVAC close query failed, falling back to BACK", t);
        }
        pressBack();
    }

    static void openClimate(Context context) {
        if (context == null) return;
        if (!isPackageInstalled(context, HVAC_PACKAGE)) {
            toast(context, "Климат не установлен");
            return;
        }
        Bundle options = defaultDisplayOptions();
        try {
            Intent main = new Intent()
                    .setComponent(new ComponentName(HVAC_PACKAGE, HVAC_MAIN_ACTIVITY))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (main.resolveActivity(context.getPackageManager()) != null) {
                try {
                    context.sendBroadcast(new Intent(ACTION_GESTURE_HVAC));
                } catch (Throwable ignored) {
                }
                context.startActivity(main, options);
                return;
            }
        } catch (Throwable t) {
            Log.w(TAG, "Direct GlyMainActivity launch failed", t);
        }
        try {
            Intent launch = context.getPackageManager().getLaunchIntentForPackage(HVAC_PACKAGE);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(launch, options);
                return;
            }
        } catch (Throwable t) {
            Log.w(TAG, "getLaunchIntentForPackage(com.geely.hvac) failed", t);
        }
        // Some OneOS HVAC builds expose a non-LAUNCHER main activity; try explicit common names or broadcast.
        String[] candidates = {
                "com.geely.hvac.MainActivity",
                "com.geely.hvac.activity.MainActivity",
                "com.geely.hvac.HvacActivity"
        };
        for (String cls : candidates) {
            try {
                Intent intent = new Intent()
                        .setComponent(new ComponentName(HVAC_PACKAGE, cls))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(intent, options);
                return;
            } catch (Throwable ignored) {
            }
        }
        try {
            Intent broadcast = new Intent("com.geely.hvac.action.SHOW_HVAC").setPackage(HVAC_PACKAGE);
            context.sendBroadcast(broadcast);
        } catch (Throwable t) {
            Log.w(TAG, "Failed to open HVAC", t);
            toast(context, "Не удалось открыть климат");
        }
    }

    static boolean isCarSettingsVisible(WindowState lastWindowState) {
        if (lastWindowState != null && isCarSettingsPackage(lastWindowState.packageName)) {
            return true;
        }
        try {
            Class<?> glySystem = Class.forName("com.geely.os.system.GlySystem");
            Object top = glySystem.getMethod("getTopActivityByDisplayId", int.class).invoke(null, Display.DEFAULT_DISPLAY);
            if (top instanceof ComponentName) {
                ComponentName cn = (ComponentName) top;
                return isCarSettingsPackage(cn.getPackageName())
                        || CAR_SETTINGS_ACTIVITY.equals(cn.getClassName());
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean isCarSettingsPackage(String pkg) {
        return CAR_SETTINGS_PACKAGE.equals(pkg) || "com.android.car.settings".equals(pkg);
    }

    static void openCarSettings(Context context) {
        if (context == null) return;
        Bundle options = defaultDisplayOptions();
        try {
            Intent car = new Intent("com.geely.setting.ACTION_SETTING_SEARCH")
                    .setComponent(new ComponentName(CAR_SETTINGS_PACKAGE, CAR_SETTINGS_ACTIVITY))
                    .putExtra("ext1", 0)
                    .putExtra("ext2", "")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (car.resolveActivity(context.getPackageManager()) != null) {
                context.startActivity(car, options);
                return;
            }
        } catch (Throwable t) {
            Log.w(TAG, "Direct GlySettingsActivity launch failed", t);
        }
        for (String pkg : new String[]{CAR_SETTINGS_PACKAGE, "com.android.car.settings"}) {
            try {
                Intent launch = context.getPackageManager().getLaunchIntentForPackage(pkg);
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(launch, options);
                    return;
                }
            } catch (Throwable ignored) {
            }
        }
        openSettings(context, Settings.ACTION_SETTINGS);
    }

    static boolean isTargetVisible(WindowState lastWindowState, String target) {
        if (target == null || target.isEmpty()) return false;
        String component = stripPrefixIgnoreCase(target, APP_PREFIX);
        boolean wholeApp = component != null;
        if (!wholeApp) component = stripPrefixIgnoreCase(target, ACTIVITY_PREFIX);
        if (component == null) {
            Intent intent = parseTargetIntent(target);
            // A deep link can open different content in the same activity.
            if (intent == null || intent.getComponent() == null || intent.getData() != null
                    || intent.getExtras() != null
                    || (intent.getAction() != null && !Intent.ACTION_MAIN.equals(intent.getAction()))) return false;
            component = intent.getComponent().flattenToString();
        }
        int slash = component.indexOf('/');
        if (slash <= 0 || slash == component.length() - 1) return false;
        String pkg = component.substring(0, slash);
        String cls = component.substring(slash + 1);
        if (cls.startsWith(".")) cls = pkg + cls;
        if (lastWindowState != null && pkg.equals(lastWindowState.packageName)) {
            String title = lastWindowState.title;
            if (wholeApp || cls.equals(title) || (pkg + "/" + cls).equals(title)
                    || (cls.startsWith(pkg + ".") && (pkg + "/" + cls.substring(pkg.length())).equals(title))) {
                return true;
            }
        }
        try {
            Class<?> glySystem = Class.forName("com.geely.os.system.GlySystem");
            Object top = glySystem.getMethod("getTopActivityByDisplayId", int.class).invoke(null, Display.DEFAULT_DISPLAY);
            if (top instanceof ComponentName cn) {
                return pkg.equals(cn.getPackageName()) && (wholeApp || cls.equals(cn.getClassName()));
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    static boolean launchTarget(Context context, String target) {
        if (context == null || target == null || target.isEmpty()) return false;
        Bundle options = defaultDisplayOptions();
        try {
            Intent intent = parseTargetIntent(target);
            if (intent == null) {
                Log.e(TAG, "Failed to parse target: " + target);
                toast(context, "Ярлык недоступен");
                return false;
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent, options);
            return true;
        } catch (Throwable t) {
            Log.e(TAG, "Failed to launch target: " + target, t);
            toast(context, "Не удалось открыть приложение");
            return false;
        }
    }

    static Drawable loadTargetIcon(Context context, String target) {
        if (context == null || target == null || target.isEmpty()) return null;
        try {
            PackageManager pm = context.getPackageManager();
            Intent intent = parseTargetIntent(target);
            if (intent == null) return null;
            ComponentName cn = intent.getComponent();
            if (cn != null) {
                try {
                    return pm.getActivityIcon(cn);
                } catch (Throwable ignored) {
                }
                try {
                    return pm.getApplicationIcon(cn.getPackageName());
                } catch (Throwable ignored) {
                }
            }
            try {
                return pm.getActivityIcon(intent);
            } catch (Throwable ignored) {
            }
            String pkg = intent.getPackage();
            if (pkg != null && !pkg.isEmpty()) {
                return pm.getApplicationIcon(pkg);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    static Intent parseTargetIntent(String target) {
        if (target == null || target.isEmpty()) return null;
        try {
            String appPayload = stripPrefixIgnoreCase(target, APP_PREFIX);
            if (appPayload != null) {
                ComponentName cn = ComponentName.unflattenFromString(appPayload);
                if (cn == null) return null;
                return new Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_LAUNCHER)
                        .setComponent(cn)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            }
            String activityPayload = stripPrefixIgnoreCase(target, ACTIVITY_PREFIX);
            if (activityPayload != null) {
                ComponentName cn = ComponentName.unflattenFromString(activityPayload);
                if (cn == null) return null;
                return new Intent(Intent.ACTION_MAIN)
                        .setComponent(cn)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            }
            String shortcutPayload = stripPrefixIgnoreCase(target, SHORTCUT_PREFIX);
            if (shortcutPayload != null) {
                JSONArray arr = new JSONArray(shortcutPayload);
                String uri = arr.optString(1, "");
                if (uri.isEmpty()) return null;
                return Intent.parseUri(uri, Intent.URI_INTENT_SCHEME);
            }
        } catch (Throwable t) {
            Log.e(TAG, "Failed to parse target intent: " + target, t);
        }
        return null;
    }

    private static String stripPrefixIgnoreCase(String value, String prefix) {
        if (value.length() >= prefix.length()
                && value.regionMatches(true, 0, prefix, 0, prefix.length())) {
            return value.substring(prefix.length());
        }
        return null;
    }

    static void openSettings(Context context, String action) {
        if (context == null) return;
        try {
            Intent intent = new Intent(action == null ? Settings.ACTION_SETTINGS : action)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent, defaultDisplayOptions());
        } catch (Throwable t) {
            Log.w(TAG, "Failed to open settings: " + action, t);
        }
    }

    static void adjustVolume(Context context, int direction) {
        adjustVolume(context, direction, AudioManager.FLAG_SHOW_UI);
    }

    static void adjustVolume(Context context, int direction, int flags) {
        if (context == null) return;
        try {
            AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (audio != null) {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, flags);
            }
        } catch (Throwable t) {
            Log.w(TAG, "adjustVolume failed", t);
        }
    }

    /**
     * Reads media volume from OneOS {@code CarAudioService} ({@code android.car.VOLUME_GROUP/0}, 0..39)
     * when present, falling back to Android {@link AudioManager#STREAM_MUSIC} off the car.
     */
    static VolumeState readVolume(Context context) {
        VolumeState car = readCarGroupVolume(context, CAR_GROUP_MEDIA);
        if (car != null) return car;
        return readStreamVolume(context, AudioManager.STREAM_MUSIC);
    }

    static boolean hasCarVolumeSettings(Context context) {
        if (context == null) return false;
        try {
            return Settings.System.getInt(context.getContentResolver(), CAR_MEDIA_VOLUME_KEY, -1) >= 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static VolumeState readCarGroupVolume(Context context, int groupId) {
        if (context == null || groupId < 0) return null;
        try {
            int carVol = Settings.System.getInt(
                    context.getContentResolver(), CAR_VOLUME_GROUP_PREFIX + groupId, -1);
            if (carVol >= 0) {
                int carMute = Settings.System.getInt(
                        context.getContentResolver(), CAR_VOLUME_MUTE_PREFIX + groupId, 0);
                boolean muted = carMute != 0 || carVol == 0;
                return new VolumeState(Math.min(carVol, CAR_VOLUME_MAX), CAR_VOLUME_MAX, muted, true);
            }
        } catch (Throwable t) {
            Log.w(TAG, "Reading CarAudio volume setting failed for group " + groupId, t);
        }
        return null;
    }

    static VolumeState readStreamVolume(Context context, int streamType) {
        if (context == null) return new VolumeState(0, 100, true, false);
        try {
            AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (audio != null) {
                int max = Math.max(1, audio.getStreamMaxVolume(streamType));
                int cur = Math.max(0, audio.getStreamVolume(streamType));
                boolean muted = cur == 0 || audio.isStreamMute(streamType);
                return new VolumeState(cur, max, muted, false);
            }
        } catch (Throwable t) {
            Log.w(TAG, "Reading AudioManager volume failed for stream " + streamType, t);
        }
        return new VolumeState(0, 100, true, false);
    }

    static int parseCarVolumeGroup(Uri uri) {
        if (uri == null) return -1;
        String path = uri.getPath();
        if (path == null) return -1;
        int groupIdx = path.indexOf(CAR_VOLUME_GROUP_PREFIX);
        String tail = null;
        if (groupIdx >= 0) {
            tail = path.substring(groupIdx + CAR_VOLUME_GROUP_PREFIX.length());
        } else {
            int muteIdx = path.indexOf(CAR_VOLUME_MUTE_PREFIX);
            if (muteIdx >= 0) {
                tail = path.substring(muteIdx + CAR_VOLUME_MUTE_PREFIX.length());
            }
        }
        if (tail == null || tail.isEmpty()) return -1;
        try {
            return Integer.parseInt(tail);
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    static BarIcons.Kind carGroupIcon(int groupId) {
        switch (groupId) {
            case CAR_GROUP_NAVI: return BarIcons.Kind.NAV;
            case CAR_GROUP_VOICE: return BarIcons.Kind.MIC;
            case CAR_GROUP_CALL: return BarIcons.Kind.PHONE;
            case CAR_GROUP_NOTIFICATION:
            case CAR_GROUP_RING: return BarIcons.Kind.BELL;
            default: return BarIcons.Kind.VOLUME;
        }
    }

    static String carGroupDescription(int groupId) {
        switch (groupId) {
            case CAR_GROUP_NAVI: return "Громкость навигации";
            case CAR_GROUP_VOICE: return "Громкость голосового помощника";
            case CAR_GROUP_CALL: return "Громкость вызова";
            case CAR_GROUP_NOTIFICATION: return "Громкость уведомлений";
            case CAR_GROUP_RING: return "Громкость звонка";
            default: return "Громкость мультимедиа";
        }
    }

    static BarIcons.Kind streamIcon(int streamType) {
        switch (streamType) {
            case AudioManager.STREAM_VOICE_CALL: return BarIcons.Kind.PHONE;
            case AudioManager.STREAM_RING:
            case AudioManager.STREAM_NOTIFICATION:
            case AudioManager.STREAM_ALARM:
            case AudioManager.STREAM_SYSTEM: return BarIcons.Kind.BELL;
            case AudioManager.STREAM_ACCESSIBILITY: return BarIcons.Kind.MIC;
            default: return BarIcons.Kind.VOLUME;
        }
    }

    static String streamDescription(int streamType) {
        switch (streamType) {
            case AudioManager.STREAM_VOICE_CALL: return "Громкость вызова";
            case AudioManager.STREAM_RING: return "Громкость звонка";
            case AudioManager.STREAM_NOTIFICATION: return "Громкость уведомлений";
            case AudioManager.STREAM_ALARM: return "Громкость будильника";
            case AudioManager.STREAM_ACCESSIBILITY: return "Громкость голосового помощника";
            default: return "Громкость мультимедиа";
        }
    }

    static int getNavigationBarHeightPx(Context context) {
        try {
            Resources sys = context.getResources();
            int id = sys.getIdentifier("navigation_bar_height", "dimen", "android");
            return id > 0 ? sys.getDimensionPixelSize(id) : 0;
        } catch (Throwable t) {
            Log.w(TAG, "Failed to read navigation_bar_height", t);
            return 0;
        }
    }

    static String resolveAppLabel(Context context, String packageName) {
        if (packageName == null || packageName.isEmpty()) return "";
        if (ATLAS_PACKAGE.equals(packageName)) return "Atlas";
        if ("com.android.systemui".equals(packageName) || "android".equals(packageName)) return "";
        synchronized (LABEL_CACHE) {
            String cached = LABEL_CACHE.get(packageName);
            if (cached != null) return cached;
        }
        String label = packageName;
        if (context != null) {
            try {
                PackageManager pm = context.getPackageManager();
                ApplicationInfo info = pm.getApplicationInfo(packageName, 0);
                CharSequence cs = pm.getApplicationLabel(info);
                if (cs != null && cs.length() > 0) label = cs.toString();
            } catch (Throwable ignored) {
                int dot = packageName.lastIndexOf('.');
                if (dot >= 0 && dot + 1 < packageName.length()) {
                    label = packageName.substring(dot + 1);
                }
            }
        }
        synchronized (LABEL_CACHE) {
            if (LABEL_CACHE.size() > 64) LABEL_CACHE.clear();
            LABEL_CACHE.put(packageName, label);
        }
        return label;
    }

    static boolean isPackageInstalled(Context context, String packageName) {
        if (context == null || packageName == null) return false;
        try {
            context.getPackageManager().getPackageInfo(packageName, 0);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static void toast(Context context, String text) {
        if (context == null || text == null) return;
        try {
            Toast.makeText(context.getApplicationContext(), text, Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }

    static Bundle defaultDisplayOptions() {
        try {
            return ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean invokeStatusBarToggleRecents() {
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            IBinder binder = (IBinder) sm.getMethod("getService", String.class).invoke(null, "statusbar");
            if (binder == null) return false;
            Class<?> stub = Class.forName("com.android.internal.statusbar.IStatusBarService$Stub");
            Object service = stub.getMethod("asInterface", IBinder.class).invoke(null, binder);
            if (service == null) return false;
            service.getClass().getMethod("toggleRecentApps").invoke(service);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "IStatusBarService.toggleRecentApps failed, falling back to KEYCODE_APP_SWITCH", t);
            return false;
        }
    }

    static void injectKey(int keyCode) {
        try {
            Class<?> imClass = Class.forName("android.hardware.input.InputManager");
            Object im = imClass.getMethod("getInstance").invoke(null);
            Method inject = imClass.getMethod("injectInputEvent", InputEvent.class, int.class);
            long now = SystemClock.uptimeMillis();
            KeyEvent down = new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, 0,
                    KeyCharacterMap.VIRTUAL_KEYBOARD, 0,
                    KeyEvent.FLAG_FROM_SYSTEM | KeyEvent.FLAG_VIRTUAL_HARD_KEY,
                    InputDevice.SOURCE_KEYBOARD);
            KeyEvent up = new KeyEvent(now, now + 15, KeyEvent.ACTION_UP, keyCode, 0, 0,
                    KeyCharacterMap.VIRTUAL_KEYBOARD, 0,
                    KeyEvent.FLAG_FROM_SYSTEM | KeyEvent.FLAG_VIRTUAL_HARD_KEY,
                    InputDevice.SOURCE_KEYBOARD);
            boolean okDown = Boolean.TRUE.equals(inject.invoke(im, down, 0));
            boolean okUp = Boolean.TRUE.equals(inject.invoke(im, up, 0));
            if (okDown && okUp) return;
            Log.w(TAG, "InputManager.injectInputEvent returned down=" + okDown + " up=" + okUp);
        } catch (Throwable t) {
            Log.w(TAG, "InputManager.injectInputEvent failed for key=" + keyCode, t);
        }
        // Fallback off the UI thread via Instrumentation.
        new Thread(() -> {
            try {
                new Instrumentation().sendKeyDownUpSync(keyCode);
            } catch (Throwable t) {
                Log.w(TAG, "Instrumentation.sendKeyDownUpSync failed for key=" + keyCode, t);
            }
        }, "AtlasKeyInject").start();
    }
}
