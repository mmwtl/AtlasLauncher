package com.ecarx.systemui.plugin;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Log;
import android.view.KeyEvent;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Tracks the active media session for the custom top status bar using a two-tier strategy:
 * <ol>
 *   <li><b>AtlasMediaWidget (priority 1):</b> push broadcast {@link #ACTION_MEDIA_STATE_CHANGED}
 *       plus pull {@link #STATE_URI} ({@code call("getMediaState")} / {@code query}) — covers both
 *       Android players and OneOS native sources (FM radio, BT audio, USB).</li>
 *   <li><b>System {@link MediaSessionManager} (fallback):</b> reads active Android sessions directly
 *       under {@code com.android.systemui} ({@code MEDIA_CONTENT_CONTROL}) when AtlasMediaWidget is
 *       not installed or has no active state.</li>
 * </ol>
 */
final class MediaSessionTracker {
    static final String MEDIA_WIDGET_PACKAGE = "com.mmwtl.atlasmediawidget";
    static final String ACTION_MEDIA_STATE_CHANGED = MEDIA_WIDGET_PACKAGE + ".action.MEDIA_STATE_CHANGED";
    static final String ACTION_MEDIA_COMMAND = MEDIA_WIDGET_PACKAGE + ".action.MEDIA_COMMAND";
    static final String EXTRA_COMMAND = "command";
    static final String EXTRA_CUSTOM_ACTION = "custom_action";
    static final String EXTRA_PACKAGE_NAME = "package_name";
    static final String AUTHORITY = MEDIA_WIDGET_PACKAGE + ".media";
    static final Uri STATE_URI = Uri.parse("content://" + AUTHORITY + "/state");
    static final String METHOD_GET_MEDIA_STATE = "getMediaState";

    static final String KEY_PROTOCOL_VERSION = "protocol_version";
    static final String KEY_ACTIVE = "active";
    static final String KEY_PLAYING = "playing";
    static final String KEY_TITLE = "title";
    static final String KEY_ARTIST = "artist";
    static final String KEY_SOURCE = "source";
    static final String KEY_PLAYER_ICON = "player_icon_res_id";
    static final String KEY_PACKAGE_NAME = "package_name";
    static final String KEY_UPDATED_AT = "updated_at";
    static final String KEY_CUSTOM_ACTIONS = "custom_actions";

    private static final int MAX_CUSTOM_ACTIONS = 8;

    static final class CustomAction {
        final String action;
        final String name;
        final int iconResId;
        final String packageName;

        CustomAction(String action, String name, int iconResId, String packageName) {
            this.action = action == null ? "" : action;
            this.name = name == null ? "" : name.trim();
            this.iconResId = iconResId;
            this.packageName = packageName == null ? "" : packageName.trim();
        }

        String label() {
            return name.isEmpty() ? action : name;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof CustomAction)) return false;
            CustomAction other = (CustomAction) o;
            return iconResId == other.iconResId
                    && action.equals(other.action)
                    && name.equals(other.name)
                    && packageName.equals(other.packageName);
        }

        @Override
        public int hashCode() {
            return Objects.hash(action, name, iconResId, packageName);
        }
    }

    static final class Snapshot {
        static final Snapshot EMPTY = new Snapshot(false, false, "", "", "", "", false, 0L);

        final boolean active;
        final boolean playing;
        final String title;
        final String artist;
        final String source;
        final String packageName;
        final boolean fromWidget;
        final long updatedAt;
        int playerIconResId;
        long duration = -1;
        long position = -1;
        long positionElapsed;
        float speed = 1f;
        boolean canSeek;
        String artworkUri;
        Bitmap artwork;
        List<CustomAction> customActions = Collections.emptyList();

        long positionNow() {
            if (position < 0 || duration <= 0) return -1;
            long delta = playing && positionElapsed > 0
                    ? Math.max(0, SystemClock.elapsedRealtime() - positionElapsed) : 0;
            return Math.min(duration, Math.max(0, position + (long) (delta * speed)));
        }

        Snapshot(boolean active, boolean playing, String title, String artist,
                 String source, String packageName, boolean fromWidget, long updatedAt) {
            this.active = active;
            this.playing = playing;
            this.title = safe(title);
            this.artist = safe(artist);
            this.source = safe(source);
            this.packageName = safe(packageName);
            this.fromWidget = fromWidget;
            this.updatedAt = updatedAt;
        }

        // AtlasMediaWidget publishes a display label, not a MediaSource.Id. Android
        // players use the app name in place of the Online label.
        BarIcons.Kind sourceIcon() {
            switch (packageName) {
                case "com.geely.headunitrevived":
                case "com.andrerinas.headunitrevived.geely":
                case "com.andrerinas.headunitrevived":
                case "com.andrerinas.openheadunit":
                    return BarIcons.Kind.SOURCE_PROJECTION;
            }
            switch (source.toUpperCase(java.util.Locale.ROOT)) {
                case "BT":
                case "BLUETOOTH": return BarIcons.Kind.SOURCE_BT;
                case "AM":
                case "FM":
                case "RADIO":
                case "РАДИО": return BarIcons.Kind.SOURCE_RADIO;
                case "USB": return BarIcons.Kind.SOURCE_USB;
                case "CPAA":
                case "CARPLAY":
                case "ANDROID AUTO":
                case "CARPLAY / ANDROID AUTO": return BarIcons.Kind.SOURCE_PROJECTION;
                case "OTHER":
                case "ДРУГОЕ":
                case "UNKNOWN":
                case "НЕИЗВЕСТНО": return BarIcons.Kind.MUSIC;
                default: return source.isEmpty() && packageName.isEmpty()
                        ? BarIcons.Kind.MUSIC : BarIcons.Kind.SOURCE_ONLINE;
            }
        }

        String displayLabel() {
            if (!artist.isEmpty() && !title.isEmpty()) {
                return artist + " — " + title;
            }
            if (!title.isEmpty()) return title;
            if (!artist.isEmpty()) return artist;
            if (!source.isEmpty()) return source;
            return "";
        }

        boolean hasVisibleContent() {
            return active && !displayLabel().isEmpty();
        }

        private static String safe(String s) {
            return s == null ? "" : s.trim();
        }
    }

    interface Listener {
        void onMediaChanged(Snapshot snapshot);
    }

    private final Context safeContext;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private boolean started;
    private boolean widgetReceiverRegistered;
    private boolean widgetObserverRegistered;
    private boolean sessionsListenerRegistered;

    private Snapshot widgetSnapshot = Snapshot.EMPTY;
    private Snapshot systemSnapshot = Snapshot.EMPTY;
    private Snapshot currentSnapshot = Snapshot.EMPTY;

    private MediaController activeSystemController;
    private final List<MediaController> watchedControllers = new ArrayList<>();

    private final BroadcastReceiver widgetReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            Bundle extras = intent.getExtras();
            if (extras != null) {
                widgetSnapshot = fromBundle(extras);
            } else {
                widgetSnapshot = loadFromWidgetProvider();
            }
            recomputeAndNotify();
        }
    };

    private final ContentObserver widgetObserver = new ContentObserver(handler) {
        @Override
        public void onChange(boolean selfChange) {
            widgetSnapshot = loadFromWidgetProvider();
            recomputeAndNotify();
        }
    };

    private final MediaSessionManager.OnActiveSessionsChangedListener activeSessionsListener =
            this::updateSystemControllers;

    private final MediaController.Callback controllerCallback = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            refreshSystemSnapshot();
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            refreshSystemSnapshot();
        }

        @Override
        public void onSessionDestroyed() {
            pollSystemSessions();
        }
    };

    MediaSessionTracker(Context context, Listener listener) {
        Context app = context != null ? context.getApplicationContext() : null;
        this.safeContext = app != null ? app : context;
        this.listener = listener;
    }

    Snapshot snapshot() {
        return currentSnapshot;
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    void start() {
        if (started || safeContext == null) return;
        started = true;

        // 1. Register AtlasMediaWidget push broadcast & ContentProvider observer
        if (!widgetReceiverRegistered) {
            try {
                IntentFilter filter = new IntentFilter(ACTION_MEDIA_STATE_CHANGED);
                if (Build.VERSION.SDK_INT >= 33) {
                    safeContext.registerReceiver(widgetReceiver, filter, Context.RECEIVER_EXPORTED);
                } else {
                    safeContext.registerReceiver(widgetReceiver, filter);
                }
                widgetReceiverRegistered = true;
            } catch (Throwable t) {
                Log.w(SystemActions.TAG, "Failed to register media state receiver", t);
            }
        }
        if (!widgetObserverRegistered) {
            try {
                safeContext.getContentResolver().registerContentObserver(STATE_URI, false, widgetObserver);
                widgetObserverRegistered = true;
            } catch (Throwable t) {
                Log.d(SystemActions.TAG, "Media state ContentObserver unavailable: " + t.getMessage());
            }
        }
        widgetSnapshot = loadFromWidgetProvider();

        // 2. Register system MediaSessionManager fallback (works inside com.android.systemui)
        try {
            MediaSessionManager msm = (MediaSessionManager) safeContext.getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (msm != null) {
                msm.addOnActiveSessionsChangedListener(activeSessionsListener, null, handler);
                sessionsListenerRegistered = true;
                updateSystemControllers(msm.getActiveSessions(null));
            }
        } catch (Throwable t) {
            // Expected in non-privileged standalone preview app without MEDIA_CONTENT_CONTROL.
            Log.d(SystemActions.TAG, "MediaSessionManager direct access unavailable: " + t.getMessage());
        }

        recomputeAndNotify();
    }

    void stop() {
        if (!started) return;
        started = false;
        if (widgetReceiverRegistered) {
            try {
                safeContext.unregisterReceiver(widgetReceiver);
            } catch (Throwable ignored) {
            }
            widgetReceiverRegistered = false;
        }
        if (widgetObserverRegistered) {
            try {
                safeContext.getContentResolver().unregisterContentObserver(widgetObserver);
            } catch (Throwable ignored) {
            }
            widgetObserverRegistered = false;
        }
        if (sessionsListenerRegistered) {
            try {
                MediaSessionManager msm = (MediaSessionManager) safeContext.getSystemService(Context.MEDIA_SESSION_SERVICE);
                if (msm != null) msm.removeOnActiveSessionsChangedListener(activeSessionsListener);
            } catch (Throwable ignored) {
            }
            sessionsListenerRegistered = false;
        }
        clearWatchedControllers();
    }

    void playPause() {
        if (currentSnapshot.fromWidget) {
            sendWidgetCommand("PLAY_PAUSE");
            return;
        }
        MediaController ctrl = activeSystemController;
        if (ctrl != null) {
            try {
                if (currentSnapshot.playing) {
                    ctrl.getTransportControls().pause();
                } else {
                    ctrl.getTransportControls().play();
                }
                return;
            } catch (Throwable ignored) {
            }
        }
        SystemActions.injectKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
    }

    void next() {
        if (currentSnapshot.fromWidget) {
            sendWidgetCommand("NEXT");
            return;
        }
        MediaController ctrl = activeSystemController;
        if (ctrl != null) {
            try {
                ctrl.getTransportControls().skipToNext();
                return;
            } catch (Throwable ignored) {
            }
        }
        SystemActions.injectKey(KeyEvent.KEYCODE_MEDIA_NEXT);
    }

    void previous() {
        if (currentSnapshot.fromWidget) {
            sendWidgetCommand("PREVIOUS");
            return;
        }
        MediaController ctrl = activeSystemController;
        if (ctrl != null) {
            try {
                ctrl.getTransportControls().skipToPrevious();
                return;
            } catch (Throwable ignored) {
            }
        }
        SystemActions.injectKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS);
    }

    void openPlayer() {
        if (safeContext == null) return;
        String pkg = currentSnapshot.packageName;
        if (!pkg.isEmpty()) {
            try {
                Intent launch = safeContext.getPackageManager().getLaunchIntentForPackage(pkg);
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    safeContext.startActivity(launch);
                    return;
                }
            } catch (Throwable t) {
                Log.w(SystemActions.TAG, "Failed to open media player package: " + pkg, t);
            }
        }
        if (currentSnapshot.fromWidget) {
            sendWidgetCommand("OPEN");
        }
    }

    void seekTo(long position) {
        if (!currentSnapshot.canSeek || position < 0 || position > currentSnapshot.duration) return;
        if (currentSnapshot.fromWidget) {
            sendWidgetCommand("SEEK_TO", position);
        } else if (activeSystemController != null) {
            try {
                activeSystemController.getTransportControls().seekTo(position);
            } catch (RuntimeException e) {
                Log.w(SystemActions.TAG, "Media seek failed", e);
            }
        }
    }

    void customAction(CustomAction action) {
        if (action == null || action.action.isEmpty() || !currentSnapshot.fromWidget) return;
        if (safeContext == null) return;
        try {
            Intent intent = new Intent(ACTION_MEDIA_COMMAND)
                    .setPackage(MEDIA_WIDGET_PACKAGE)
                    .putExtra(EXTRA_COMMAND, "CUSTOM_ACTION")
                    .putExtra(EXTRA_CUSTOM_ACTION, action.action);
            if (!action.packageName.isEmpty()) {
                intent.putExtra(EXTRA_PACKAGE_NAME, action.packageName);
            }
            safeContext.sendBroadcast(intent);
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "sendWidgetCustomAction failed: " + action.action, t);
        }
    }

    private void sendWidgetCommand(String command) {
        sendWidgetCommand(command, -1);
    }

    private void sendWidgetCommand(String command, long position) {
        if (safeContext == null) return;
        try {
            Intent intent = new Intent(ACTION_MEDIA_COMMAND)
                    .setPackage(MEDIA_WIDGET_PACKAGE)
                    .putExtra(EXTRA_COMMAND, command);
            if (position >= 0) intent.putExtra("position_ms", position);
            safeContext.sendBroadcast(intent);
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "sendWidgetCommand failed: " + command, t);
        }
    }

    private Snapshot loadFromWidgetProvider() {
        if (safeContext == null) return Snapshot.EMPTY;
        try {
            Bundle bundle = safeContext.getContentResolver().call(STATE_URI, METHOD_GET_MEDIA_STATE, null, null);
            if (bundle != null) {
                return fromBundle(bundle);
            }
        } catch (Throwable ignored) {
        }
        try (Cursor c = safeContext.getContentResolver().query(STATE_URI, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                Snapshot snapshot = new Snapshot(
                        colBool(c, KEY_ACTIVE),
                        colBool(c, KEY_PLAYING),
                        colStr(c, KEY_TITLE),
                        colStr(c, KEY_ARTIST),
                        colStr(c, KEY_SOURCE),
                        colStr(c, KEY_PACKAGE_NAME),
                        true,
                        colLong(c, KEY_UPDATED_AT)
                );
                snapshot.playerIconResId = (int) colLong(c, KEY_PLAYER_ICON);
                snapshot.duration = colLong(c, "duration_ms");
                if (c.getColumnIndex("position_ms") >= 0) snapshot.position = colLong(c, "position_ms");
                snapshot.positionElapsed = colLong(c, "position_elapsed_ms");
                snapshot.canSeek = colBool(c, "can_seek");
                snapshot.artworkUri = colStr(c, "artwork_uri");
                snapshot.customActions = parseCustomActions(colStr(c, KEY_CUSTOM_ACTIONS));
                return snapshot;
            }
        } catch (Throwable ignored) {
        }
        return Snapshot.EMPTY;
    }

    private static Snapshot fromBundle(Bundle b) {
        if (b == null) return Snapshot.EMPTY;
        Snapshot snapshot = new Snapshot(
                b.getBoolean(KEY_ACTIVE, false),
                b.getBoolean(KEY_PLAYING, false),
                b.getString(KEY_TITLE, ""),
                b.getString(KEY_ARTIST, ""),
                b.getString(KEY_SOURCE, ""),
                b.getString(KEY_PACKAGE_NAME, ""),
                true,
                b.getLong(KEY_UPDATED_AT, 0L)
        );
        snapshot.playerIconResId = b.getInt(KEY_PLAYER_ICON, 0);
        snapshot.duration = b.getLong("duration_ms", -1);
        snapshot.position = b.getLong("position_ms", -1);
        snapshot.positionElapsed = b.getLong("position_elapsed_ms", 0);
        snapshot.canSeek = b.getBoolean("can_seek", false);
        snapshot.artworkUri = b.getString("artwork_uri");
        snapshot.customActions = parseCustomActions(b.getString(KEY_CUSTOM_ACTIONS));
        return snapshot;
    }

    static List<CustomAction> parseCustomActions(String json) {
        if (json == null || json.trim().isEmpty()) return Collections.emptyList();
        try {
            JSONArray array = new JSONArray(json);
            if (array.length() == 0) return Collections.emptyList();
            List<CustomAction> result = new ArrayList<>(Math.min(array.length(), MAX_CUSTOM_ACTIONS));
            for (int i = 0; i < array.length() && result.size() < MAX_CUSTOM_ACTIONS; i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) continue;
                String action = item.optString("action", "");
                String name = item.optString("name", "");
                int iconResId = item.optInt("icon_res_id", 0);
                String packageName = item.optString("package_name", "");
                if (action.trim().isEmpty() || iconResId == 0 || packageName.trim().isEmpty()) continue;
                result.add(new CustomAction(action, name, iconResId, packageName));
            }
            return result.isEmpty() ? Collections.emptyList() : Collections.unmodifiableList(result);
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    private void pollSystemSessions() {
        if (!sessionsListenerRegistered || safeContext == null) return;
        try {
            MediaSessionManager msm = (MediaSessionManager) safeContext.getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (msm != null) {
                updateSystemControllers(msm.getActiveSessions(null));
            }
        } catch (Throwable ignored) {
        }
    }

    private void updateSystemControllers(List<MediaController> controllers) {
        clearWatchedControllers();
        if (controllers != null) {
            for (MediaController ctrl : controllers) {
                if (ctrl == null) continue;
                try {
                    ctrl.registerCallback(controllerCallback, handler);
                    watchedControllers.add(ctrl);
                } catch (Throwable ignored) {
                }
            }
        }
        refreshSystemSnapshot();
    }

    private void clearWatchedControllers() {
        for (MediaController ctrl : watchedControllers) {
            try {
                ctrl.unregisterCallback(controllerCallback);
            } catch (Throwable ignored) {
            }
        }
        watchedControllers.clear();
        activeSystemController = null;
    }

    private void refreshSystemSnapshot() {
        MediaController chosen = null;
        for (MediaController ctrl : watchedControllers) {
            if (isPlaying(ctrl)) {
                chosen = ctrl;
                break;
            }
        }
        if (chosen == null) {
            for (MediaController ctrl : watchedControllers) {
                if (hasMetadataTitle(ctrl)) {
                    chosen = ctrl;
                    break;
                }
            }
        }
        activeSystemController = chosen;
        if (chosen == null) {
            systemSnapshot = Snapshot.EMPTY;
        } else {
            MediaMetadata md = chosen.getMetadata();
            String title = md != null ? firstNonEmpty(
                    md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
                    md.getString(MediaMetadata.METADATA_KEY_TITLE)) : "";
            String artist = md != null ? firstNonEmpty(
                    md.getString(MediaMetadata.METADATA_KEY_ARTIST),
                    md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
                    md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)) : "";
            String pkg = chosen.getPackageName();
            String source = SystemActions.resolveAppLabel(safeContext, pkg);
            boolean playing = isPlaying(chosen);
            boolean active = playing || !title.isEmpty() || !artist.isEmpty();
            systemSnapshot = new Snapshot(active, playing, title, artist, source, pkg, false, System.currentTimeMillis());
            if (md != null) {
                systemSnapshot.duration = md.getLong(MediaMetadata.METADATA_KEY_DURATION);
                systemSnapshot.artwork = md.getDescription().getIconBitmap();
            }
            PlaybackState state = chosen.getPlaybackState();
            if (state != null) {
                systemSnapshot.position = state.getPosition();
                systemSnapshot.positionElapsed = state.getLastPositionUpdateTime();
                systemSnapshot.speed = state.getState() == PlaybackState.STATE_PLAYING
                        ? state.getPlaybackSpeed() : 0f;
                systemSnapshot.canSeek = (state.getActions() & PlaybackState.ACTION_SEEK_TO) != 0;
            }
        }
        recomputeAndNotify();
    }

    private void recomputeAndNotify() {
        Snapshot next = widgetSnapshot.hasVisibleContent() ? widgetSnapshot
                : systemSnapshot.hasVisibleContent() ? systemSnapshot
                : Snapshot.EMPTY;
        currentSnapshot = next;
        if (listener != null) {
            listener.onMediaChanged(next);
        }
    }

    private static boolean isPlaying(MediaController ctrl) {
        if (ctrl == null) return false;
        PlaybackState st = ctrl.getPlaybackState();
        if (st == null) return false;
        int state = st.getState();
        return state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING;
    }

    private static boolean hasMetadataTitle(MediaController ctrl) {
        if (ctrl == null) return false;
        MediaMetadata md = ctrl.getMetadata();
        if (md == null) return false;
        return !TextUtils.isEmpty(md.getString(MediaMetadata.METADATA_KEY_TITLE))
                || !TextUtils.isEmpty(md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE));
    }

    private static String firstNonEmpty(String... values) {
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) return v.trim();
        }
        return "";
    }

    private static boolean colBool(Cursor c, String name) {
        int idx = c.getColumnIndex(name);
        return idx >= 0 && c.getInt(idx) != 0;
    }

    private static String colStr(Cursor c, String name) {
        int idx = c.getColumnIndex(name);
        return idx < 0 ? "" : c.getString(idx);
    }

    private static long colLong(Cursor c, String name) {
        int idx = c.getColumnIndex(name);
        return idx < 0 ? 0L : c.getLong(idx);
    }
}
