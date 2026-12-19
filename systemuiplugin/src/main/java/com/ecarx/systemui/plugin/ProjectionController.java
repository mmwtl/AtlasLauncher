package com.ecarx.systemui.plugin;

import android.annotation.SuppressLint;
import android.app.ActivityManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.bluetooth.BluetoothDevice;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.ParcelUuid;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;

/**
 * Integrates stock OneOS CarPlay ({@code com.autolink.carplay} + {@code com.autolink.dcm})
 * and OpenHeadUnit Android Auto ({@code com.andrerinas.headunitrevived.geely}) with the custom
 * status bar and Bluetooth popup.
 *
 * <p>Uses raw Binder transactions matching the decompiled OneOS AIDL descriptors so no OEM SDK
 * jars are bundled. All IPC calls are wrapped in {@code try/catch} so missing services on an
 * emulator or firmware variants never crash {@code com.android.systemui}.
 */
final class ProjectionController {
    // Stock OneOS CarPlay service (com.autolink.carplay.common.aidl.ICarPlayService)
    private static final String CARPLAY_PKG = "com.autolink.carplay";
    private static final String CARPLAY_ACTION = "com.autolink.carplay.action.CarPlayService";
    private static final String CARPLAY_DESCRIPTOR = "com.autolink.carplay.common.aidl.ICarPlayService";
    private static final String CARPLAY_CB_DESCRIPTOR = "com.autolink.carplay.common.aidl.ICarPlayServiceCallback";
    private static final int TX_CP_ADD_CALLBACK = 1;
    private static final int TX_CP_REMOVE_CALLBACK = 2;
    private static final int TX_CP_GET_SESSION_STATUS = 17;
    private static final int TX_CP_REQUEST_UI = 22;
    private static final int TX_CP_GET_DEVICE_NAME = 37;
    private static final int CB_CP_ON_SESSION_STATE_CHANGED = 2;
    private static final int CP_SESSION_ACTIVE = 2;

    // Stock OneOS Device Connect Manager (com.autolink.dcm.IDeviceConnectInterface)
    private static final String DCM_PKG = "com.autolink.dcm";
    private static final String DCM_ACTION = "com.autolink.dcm.DeviceConnectService";
    private static final String DCM_DESCRIPTOR = "com.autolink.dcm.IDeviceConnectInterface";
    private static final String DCM_BIND_PKG_KEY = "BIND_PKG";
    private static final int TX_DCM_GET_BT_CAPABILITY = 7;
    private static final int TX_DCM_CONNECT_BY_ID = 9;
    private static final int TX_DCM_DISCONNECT_BY_ID = 11;

    static final int BT_CAP_UNKNOWN = 0;
    static final int BT_CAP_IPHONE = 1;
    static final int BT_CAP_ANDROID = 2;

    // OpenHeadUnit (Geely & generic builds)
    private static final String[] OHU_PACKAGES = {
            "com.andrerinas.headunitrevived.geely",
            "com.andrerinas.headunitrevived",
            "com.andrerinas.openheadunit"
    };
    private static final String OHU_AUTOMATION_RECEIVER = "com.andrerinas.openheadunit.automation.AutomationReceiver";
    private static final String OHU_AUTOMATION_ACTIVITY = "com.andrerinas.openheadunit.main.AutomationActivity";
    private static final String OHU_PROJECTION_ACTIVITY = "com.andrerinas.openheadunit.aap.AapProjectionActivity";
    private static final String OHU_ACTION_START_WIRELESS = "com.andrerinas.openheadunit.ACTION_START_WIRELESS";
    private static final String OHU_ACTION_CONNECT = "com.andrerinas.openheadunit.ACTION_CONNECT";
    private static final String OHU_ACTION_RAISE_PROJECTION = "com.andrerinas.openheadunit.ACTION_RAISE_PROJECTION";
    private static final String OHU_ACTION_DISCONNECT = "com.andrerinas.openheadunit.ACTION_DISCONNECT";

    private final Context context;
    private final Runnable onStateChanged;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private boolean started;
    private IBinder carPlayBinder;
    private IBinder dcmBinder;
    private boolean carPlayBound;
    private boolean dcmBound;

    private volatile boolean carPlaySessionActive;
    private volatile String carPlayDeviceName = "";
    private volatile boolean androidAutoActive;
    private String lastForegroundPkg = "";
    private String lastForegroundTitle = "";

    private final Binder carPlayCallback = new Binder() {
        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) {
            try {
                if (code == INTERFACE_TRANSACTION) {
                    if (reply != null) reply.writeString(CARPLAY_CB_DESCRIPTOR);
                    return true;
                }
                if (code == CB_CP_ON_SESSION_STATE_CHANGED) {
                    data.enforceInterface(CARPLAY_CB_DESCRIPTOR);
                    int status = data.readInt();
                    boolean active = (status == CP_SESSION_ACTIVE);
                    Log.i(SystemActions.TAG, "CarPlay session callback status=" + status);
                    handler.post(() -> {
                        boolean changed = (carPlaySessionActive != active);
                        carPlaySessionActive = active;
                        if (active) {
                            carPlayDeviceName = queryCarPlayDeviceName();
                        } else {
                            carPlayDeviceName = "";
                        }
                        if (changed) notifyStateChanged();
                    });
                    return true;
                }
            } catch (Throwable t) {
                Log.w(SystemActions.TAG, "CarPlay callback transact failed", t);
            }
            return true;
        }
    };

    private final ServiceConnection carPlayConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            carPlayBinder = service;
            registerCarPlayCallback(service);
            refreshStates();
            Log.i(SystemActions.TAG, "Bound to stock CarPlayService");
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            carPlayBinder = null;
            if (carPlaySessionActive) {
                carPlaySessionActive = false;
                carPlayDeviceName = "";
                notifyStateChanged();
            }
        }
    };

    private final ServiceConnection dcmConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            dcmBinder = service;
            Log.i(SystemActions.TAG, "Bound to stock DeviceConnectService (DCM)");
            notifyStateChanged();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            dcmBinder = null;
        }
    };

    ProjectionController(Context context, Runnable onStateChanged) {
        Context app = context.getApplicationContext();
        this.context = app != null ? app : context;
        this.onStateChanged = onStateChanged;
    }

    void start() {
        if (started) return;
        started = true;
        bindCarPlayService();
        bindDcmService();
        refreshStates();
    }

    void stop() {
        if (!started) return;
        started = false;
        if (carPlayBinder != null) {
            unregisterCarPlayCallback(carPlayBinder);
            carPlayBinder = null;
        }
        if (carPlayBound) {
            try {
                context.unbindService(carPlayConnection);
            } catch (Throwable ignored) {
            }
            carPlayBound = false;
        }
        dcmBinder = null;
        if (dcmBound) {
            try {
                context.unbindService(dcmConnection);
            } catch (Throwable ignored) {
            }
            dcmBound = false;
        }
    }

    void onWindowStateChanged(WindowState state) {
        if (state == null) return;
        lastForegroundPkg = state.packageName != null ? state.packageName : "";
        lastForegroundTitle = state.title != null ? state.title : "";
        refreshStates();
    }

    void refreshStates() {
        boolean cpActive = queryCarPlayActive();
        String cpName = cpActive ? queryCarPlayDeviceName() : "";
        boolean aaActive = queryAndroidAutoActive();
        boolean changed = (cpActive != carPlaySessionActive)
                || (aaActive != androidAutoActive)
                || !cpName.equals(carPlayDeviceName);
        carPlaySessionActive = cpActive;
        carPlayDeviceName = cpName;
        androidAutoActive = aaActive;
        if (changed) {
            notifyStateChanged();
        }
    }

    boolean isCarPlayActive() {
        return carPlaySessionActive;
    }

    String getCarPlayDeviceName() {
        return carPlayDeviceName;
    }

    boolean isCarPlayServiceAvailable() {
        return carPlayBinder != null || dcmBinder != null || isPackageInstalled(CARPLAY_PKG) || isPackageInstalled(DCM_PKG);
    }

    boolean isAndroidAutoActive() {
        return androidAutoActive;
    }

    boolean isOpenHeadUnitInstalled() {
        return findOpenHeadUnitPackage() != null;
    }

    String findOpenHeadUnitPackage() {
        PackageManager pm = context.getPackageManager();
        if (pm == null) return null;
        String bestPkg = null;
        long bestScore = -1L;
        for (String pkg : OHU_PACKAGES) {
            try {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                if (ai == null || !ai.enabled) continue;
                PackageInfo pi = pm.getPackageInfo(pkg, 0);
                @SuppressWarnings("deprecation")
                long score = pi == null ? 0L
                        : (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? pi.getLongVersionCode() : pi.versionCode);
                if (isPackageRunning(pkg)) {
                    score += 1_000_000_000L;
                }
                if (score > bestScore) {
                    bestScore = score;
                    bestPkg = pkg;
                }
            } catch (Throwable ignored) {
            }
        }
        return bestPkg;
    }

    @SuppressWarnings("deprecation")
    private boolean isPackageRunning(String pkg) {
        try {
            ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null) return false;
            List<ActivityManager.RunningServiceInfo> list = am.getRunningServices(100);
            if (list != null) {
                for (ActivityManager.RunningServiceInfo info : list) {
                    if (info != null && info.service != null && pkg.equals(info.service.getPackageName())) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * Queries stock DCM for BT device capability (1 = iPhone/CarPlay, 2 = Android, 0 = unknown).
     */
    @SuppressLint("MissingPermission")
    int getBluetoothCapability(BluetoothDevice device) {
        if (device == null) return BT_CAP_UNKNOWN;
        IBinder remote = dcmBinder;
        if (remote == null) return BT_CAP_UNKNOWN;
        Parcel data = null;
        Parcel reply = null;
        try {
            ParcelUuid[] uuids = device.getUuids();
            if (uuids == null || uuids.length == 0) return BT_CAP_UNKNOWN;
            data = Parcel.obtain();
            reply = Parcel.obtain();
            data.writeInterfaceToken(DCM_DESCRIPTOR);
            data.writeTypedArray(uuids, 0);
            if (remote.transact(TX_DCM_GET_BT_CAPABILITY, data, reply, 0)) {
                reply.readException();
                return reply.readInt();
            }
        } catch (Throwable ignored) {
        } finally {
            if (reply != null) reply.recycle();
            if (data != null) data.recycle();
        }
        return BT_CAP_UNKNOWN;
    }

    boolean isCarPlayActiveForDevice(ConnectivityHelper.BtDeviceItem item) {
        if (!carPlaySessionActive) return false;
        if (item == null) return true;
        if (!carPlayDeviceName.isEmpty() && item.name != null) {
            return carPlayDeviceName.equalsIgnoreCase(item.name.trim());
        }
        return item.connected;
    }

    // ---- CarPlay actions ----

    void handleCarPlayTap(ConnectivityHelper.BtDeviceItem deviceItem) {
        if (carPlaySessionActive) {
            if (deviceItem == null || isCarPlayActiveForDevice(deviceItem)) {
                openCarPlayUi();
                return;
            }
        }
        String mac = deviceItem != null ? deviceItem.address : null;
        connectCarPlay(mac);
    }

    void openCarPlayUi() {
        IBinder remote = carPlayBinder;
        if (remote != null) {
            Parcel data = null;
            try {
                data = Parcel.obtain();
                data.writeInterfaceToken(CARPLAY_DESCRIPTOR);
                data.writeInt(0);
                if (remote.transact(TX_CP_REQUEST_UI, data, null, IBinder.FLAG_ONEWAY)) {
                    return;
                }
            } catch (Throwable t) {
                Log.w(SystemActions.TAG, "ICarPlayService.requestUi failed", t);
            } finally {
                if (data != null) data.recycle();
            }
        }
        if (!launchPackage(CARPLAY_PKG)) {
            SystemActions.toast(context, "CarPlay недоступен");
        }
    }

    void connectCarPlay(String btAddress) {
        disconnectAutoDo();
        if (btAddress != null && !btAddress.trim().isEmpty()) {
            if (transactDcmString(TX_DCM_CONNECT_BY_ID, btAddress.trim())) {
                SystemActions.toast(context, "Подключение CarPlay…");
                handler.postDelayed(this::refreshStates, 1500L);
                return;
            }
        }
        if (carPlaySessionActive) {
            openCarPlayUi();
            return;
        }
        if (!launchPackage(CARPLAY_PKG)) {
            SystemActions.toast(context, "Штатный CarPlay не найден");
        }
    }

    void disconnectCarPlay(String btAddress) {
        if (btAddress != null && !btAddress.trim().isEmpty()) {
            if (transactDcmString(TX_DCM_DISCONNECT_BY_ID, btAddress.trim())) {
                SystemActions.toast(context, "Отключение CarPlay…");
                handler.postDelayed(this::refreshStates, 1200L);
                return;
            }
        }
        SystemActions.toast(context, "Не удалось отключить CarPlay");
    }

    // ---- OpenHeadUnit (Android Auto) actions ----

    boolean handleAndroidAutoTap(ConnectivityHelper.BtDeviceItem deviceItem) {
        if (androidAutoActive) {
            openAndroidAutoUi();
            return true;
        }
        return connectAndroidAuto(deviceItem);
    }

    void openAndroidAutoUi() {
        String pkg = findOpenHeadUnitPackage();
        if (pkg == null) {
            SystemActions.toast(context, "OpenHeadUnit не установлен");
            return;
        }
        // Prefer the active OpenHeadUnit notification's contentIntent: OHU points it directly
        // at the live projection activity when connected, or MainActivity otherwise.
        if (triggerOpenHeadUnitNotificationIntent(pkg)) {
            return;
        }
        if (launchPackage(pkg)) {
            sendOpenHeadUnitAutomation(pkg, OHU_ACTION_RAISE_PROJECTION, null);
            return;
        }
        if (!sendOpenHeadUnitAutomation(pkg, OHU_ACTION_RAISE_PROJECTION, null)) {
            SystemActions.toast(context, "Не удалось открыть OpenHeadUnit");
        }
    }

    private boolean connectAndroidAuto(ConnectivityHelper.BtDeviceItem deviceItem) {
        String pkg = findOpenHeadUnitPackage();
        if (pkg == null) {
            SystemActions.toast(context, "OpenHeadUnit не установлен");
            return false;
        }
        if (deviceItem != null && deviceItem.device != null && !deviceItem.connected) {
            ConnectivityHelper.toggleBluetoothDevice(context, deviceItem.device, true);
        }
        // Sending an automation broadcast does not guarantee that OHU opens its UI.
        boolean opened = launchPackage(pkg);
        boolean startedWireless = sendOpenHeadUnitAutomation(pkg, OHU_ACTION_START_WIRELESS, deviceItem);
        boolean checkedUsb = sendOpenHeadUnitAutomation(pkg, OHU_ACTION_CONNECT, deviceItem);
        if (startedWireless || checkedUsb) {
            SystemActions.toast(context, "Подключение Android Auto…");
            handler.postDelayed(this::refreshStates, 1800L);
        } else if (!opened) {
            SystemActions.toast(context, "Не удалось запустить OpenHeadUnit");
        }
        return opened;
    }

    void disconnectAndroidAuto() {
        String pkg = findOpenHeadUnitPackage();
        if (pkg == null) return;
        if (sendOpenHeadUnitAutomation(pkg, OHU_ACTION_DISCONNECT, null)) {
            SystemActions.toast(context, "Отключение Android Auto…");
            handler.postDelayed(this::refreshStates, 1200L);
        }
    }

    // ---- Internal helpers ----

    private void bindCarPlayService() {
        if (carPlayBound || !isPackageInstalled(CARPLAY_PKG)) return;
        try {
            Intent intent = new Intent(CARPLAY_ACTION);
            intent.setPackage(CARPLAY_PKG);
            carPlayBound = context.bindService(intent, carPlayConnection, Context.BIND_AUTO_CREATE);
        } catch (Throwable t) {
            Log.d(SystemActions.TAG, "bindCarPlayService unavailable: " + t.getMessage());
        }
    }

    private void bindDcmService() {
        if (dcmBound || !isPackageInstalled(DCM_PKG)) return;
        try {
            Intent intent = new Intent(DCM_ACTION);
            intent.setPackage(DCM_PKG);
            intent.putExtra(DCM_BIND_PKG_KEY, context.getPackageName());
            dcmBound = context.bindService(intent, dcmConnection, Context.BIND_AUTO_CREATE);
        } catch (Throwable t) {
            Log.d(SystemActions.TAG, "bindDcmService unavailable: " + t.getMessage());
        }
    }

    private void registerCarPlayCallback(IBinder remote) {
        Parcel data = null;
        try {
            data = Parcel.obtain();
            data.writeInterfaceToken(CARPLAY_DESCRIPTOR);
            data.writeStrongBinder(carPlayCallback);
            remote.transact(TX_CP_ADD_CALLBACK, data, null, IBinder.FLAG_ONEWAY);
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "registerCarPlayCallback failed", t);
        } finally {
            if (data != null) data.recycle();
        }
    }

    private void unregisterCarPlayCallback(IBinder remote) {
        Parcel data = null;
        try {
            data = Parcel.obtain();
            data.writeInterfaceToken(CARPLAY_DESCRIPTOR);
            data.writeStrongBinder(carPlayCallback);
            remote.transact(TX_CP_REMOVE_CALLBACK, data, null, IBinder.FLAG_ONEWAY);
        } catch (Throwable ignored) {
        } finally {
            if (data != null) data.recycle();
        }
    }

    private boolean queryCarPlayActive() {
        IBinder remote = carPlayBinder;
        if (remote != null) {
            Parcel data = null;
            Parcel reply = null;
            try {
                data = Parcel.obtain();
                reply = Parcel.obtain();
                data.writeInterfaceToken(CARPLAY_DESCRIPTOR);
                if (remote.transact(TX_CP_GET_SESSION_STATUS, data, reply, 0)) {
                    reply.readException();
                    return reply.readInt() == CP_SESSION_ACTIVE;
                }
            } catch (Throwable ignored) {
            } finally {
                if (reply != null) reply.recycle();
                if (data != null) data.recycle();
            }
        }
        return readSystemPropertyInt("persist.carplay.status", 0) == 1;
    }

    private String queryCarPlayDeviceName() {
        IBinder remote = carPlayBinder;
        if (remote == null) return "";
        Parcel data = null;
        Parcel reply = null;
        try {
            data = Parcel.obtain();
            reply = Parcel.obtain();
            data.writeInterfaceToken(CARPLAY_DESCRIPTOR);
            if (remote.transact(TX_CP_GET_DEVICE_NAME, data, reply, 0)) {
                reply.readException();
                String name = reply.readString();
                return name != null ? name.trim() : "";
            }
        } catch (Throwable ignored) {
        } finally {
            if (reply != null) reply.recycle();
            if (data != null) data.recycle();
        }
        return "";
    }

    private boolean transactDcmString(int txCode, String value) {
        IBinder remote = dcmBinder;
        if (remote == null) return false;
        Parcel data = null;
        Parcel reply = null;
        try {
            data = Parcel.obtain();
            reply = Parcel.obtain();
            data.writeInterfaceToken(DCM_DESCRIPTOR);
            data.writeString(value);
            if (remote.transact(txCode, data, reply, 0)) {
                reply.readException();
                return true;
            }
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "DCM transact " + txCode + " failed", t);
        } finally {
            if (reply != null) reply.recycle();
            if (data != null) data.recycle();
        }
        return false;
    }

    private void disconnectAutoDo() {
        try {
            Intent intent = new Intent("com.android.systemui.cpaaReceiver");
            intent.setPackage("com.igrs.autolink");
            intent.putExtra("cpaa_exit_autodo", true);
            context.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
    }

    private boolean queryAndroidAutoActive() {
        String pkg = findOpenHeadUnitPackage();
        if (pkg == null) return false;

        // 1. Foreground projection window check
        if (pkg.equals(lastForegroundPkg) && lastForegroundTitle.contains("AapProjectionActivity")) {
            return true;
        }

        // 2. Active notification check (available in com.android.systemui uid=10015):
        // OpenHeadUnit's AapService sets notification contentIntent -> AapProjectionActivity ONLY when connected.
        if (isOpenHeadUnitNotificationConnected(pkg)) {
            return true;
        }

        // 3. Active MediaSession check (AapService creates a MediaSession during active AA sessions)
        if (hasActiveMediaSession(pkg)) {
            return true;
        }
        return false;
    }

    private boolean triggerOpenHeadUnitNotificationIntent(String pkg) {
        StatusBarNotification[] active = queryActiveNotifications();
        if (active == null) return false;
        for (StatusBarNotification sbn : active) {
            if (sbn == null || !pkg.equals(sbn.getPackageName())) continue;
            Notification n = sbn.getNotification();
            if (n != null && n.contentIntent != null) {
                try {
                    n.contentIntent.send();
                    return true;
                } catch (Throwable t) {
                    Log.e(SystemActions.TAG, "Failed to fire OHU notification contentIntent", t);
                }
            }
        }
        return false;
    }

    private boolean isOpenHeadUnitNotificationConnected(String pkg) {
        StatusBarNotification[] active = queryActiveNotifications();
        if (active == null) return false;
        for (StatusBarNotification sbn : active) {
            if (sbn != null && pkg.equals(sbn.getPackageName())
                    && isConnectedOhuNotification(sbn.getNotification())) {
                return true;
            }
        }
        return false;
    }

    private StatusBarNotification[] queryActiveNotifications() {
        try {
            // Try system INotificationManager first (sees all packages from uid=10015)
            Class<?> sm = Class.forName("android.os.ServiceManager");
            IBinder binder = (IBinder) sm.getMethod("getService", String.class).invoke(null, "notification");
            if (binder != null) {
                Class<?> stub = Class.forName("android.app.INotificationManager$Stub");
                Object nm = stub.getMethod("asInterface", IBinder.class).invoke(null, binder);
                StatusBarNotification[] active;
                try {
                    Method m = nm.getClass().getMethod("getActiveNotificationsWithAttribution",
                            String.class, String.class);
                    active = (StatusBarNotification[]) m.invoke(nm, context.getPackageName(), null);
                } catch (NoSuchMethodException ignored) {
                    Method m = nm.getClass().getMethod("getActiveNotifications", String.class);
                    active = (StatusBarNotification[]) m.invoke(nm, context.getPackageName());
                }
                if (active != null) return active;
            }
        } catch (Throwable ignored) {
        }
        // Fallback for standalone preview / own notifications
        try {
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                return nm.getActiveNotifications();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean isConnectedOhuNotification(Notification n) {
        if (n == null) return false;
        PendingIntent pi = n.contentIntent;
        if (pi != null) {
            try {
                Method getIntent = PendingIntent.class.getMethod("getIntent");
                Intent target = (Intent) getIntent.invoke(pi);
                if (target != null && target.getComponent() != null
                        && OHU_PROJECTION_ACTIVITY.equals(target.getComponent().getClassName())) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }
        if (n.extras != null) {
            CharSequence text = n.extras.getCharSequence(Notification.EXTRA_TEXT);
            if (text != null) {
                String lower = text.toString().toLowerCase(Locale.ROOT);
                if (lower.contains("connected") && !lower.contains("disconnected") && !lower.contains("waiting")) {
                    return true;
                }
                if (lower.contains("подключ") && !lower.contains("ожидан") && !lower.contains("отключ")) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean hasActiveMediaSession(String pkg) {
        try {
            MediaSessionManager msm = (MediaSessionManager) context.getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (msm == null) return false;
            List<MediaController> controllers = msm.getActiveSessions(null);
            if (controllers == null) return false;
            for (MediaController mc : controllers) {
                if (mc != null && pkg.equals(mc.getPackageName())) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    @SuppressWarnings("deprecation")
    boolean isOpenHeadUnitServiceRunning() {
        String pkg = findOpenHeadUnitPackage();
        if (pkg == null) return false;
        try {
            ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null) return false;
            List<ActivityManager.RunningServiceInfo> list = am.getRunningServices(100);
            if (list == null) return false;
            for (ActivityManager.RunningServiceInfo info : list) {
                if (info != null && info.service != null && pkg.equals(info.service.getPackageName())) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private boolean sendOpenHeadUnitAutomation(String pkg, String action, ConnectivityHelper.BtDeviceItem deviceItem) {
        PackageManager pm = context.getPackageManager();
        if (pm == null) return false;

        // 1. BroadcastReceiver automation (OpenHeadUnit 4.0+ AutomationReceiver)
        String receiverClass = findMatchingReceiver(pm, pkg, action);
        if (receiverClass != null) {
            try {
                Intent broadcast = new Intent(action);
                broadcast.setComponent(new ComponentName(pkg, receiverClass));
                broadcast.addFlags(Intent.FLAG_RECEIVER_FOREGROUND | Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
                if (deviceItem != null && OHU_ACTION_CONNECT.equals(action)) {
                    if (deviceItem.address != null && !deviceItem.address.isEmpty()) {
                        broadcast.putExtra("mac", deviceItem.address);
                    }
                    if (deviceItem.name != null && !deviceItem.name.isEmpty()) {
                        broadcast.putExtra("device_name", deviceItem.name);
                    }
                }
                context.sendBroadcast(broadcast);
                return true;
            } catch (Throwable t) {
                Log.e(SystemActions.TAG, "OpenHeadUnit broadcast automation failed for " + action, t);
            }
        }

        // 2. Activity automation (AutomationActivity in OHU builds that expose it)
        String activityClass = findMatchingAutomationActivity(pm, pkg, action);
        if (activityClass != null) {
            try {
                Intent intent = new Intent(action);
                intent.setComponent(new ComponentName(pkg, activityClass));
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(intent, SystemActions.defaultDisplayOptions());
                return true;
            } catch (Throwable t) {
                Log.e(SystemActions.TAG, "OpenHeadUnit activity automation failed for " + action, t);
            }
        }
        return false;
    }

    private String findMatchingReceiver(PackageManager pm, String pkg, String action) {
        try {
            List<ResolveInfo> resolved = pm.queryBroadcastReceivers(new Intent(action).setPackage(pkg), 0);
            if (resolved != null) {
                for (ResolveInfo ri : resolved) {
                    if (ri != null && ri.activityInfo != null && ri.activityInfo.exported) {
                        return ri.activityInfo.name;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            PackageInfo pi = pm.getPackageInfo(pkg, PackageManager.GET_RECEIVERS);
            if (pi != null && pi.receivers != null) {
                for (ActivityInfo ai : pi.receivers) {
                    if (ai == null || !ai.exported || ai.name == null) continue;
                    if (OHU_AUTOMATION_RECEIVER.equals(ai.name) || ai.name.endsWith(".AutomationReceiver")) {
                        return ai.name;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private String findMatchingAutomationActivity(PackageManager pm, String pkg, String action) {
        try {
            List<ResolveInfo> resolved = pm.queryIntentActivities(new Intent(action).setPackage(pkg), 0);
            if (resolved != null) {
                for (ResolveInfo ri : resolved) {
                    if (ri != null && ri.activityInfo != null && ri.activityInfo.exported) {
                        return ri.activityInfo.name;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            PackageInfo pi = pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES);
            if (pi != null && pi.activities != null) {
                for (ActivityInfo ai : pi.activities) {
                    if (ai == null || !ai.exported || ai.name == null) continue;
                    if (OHU_AUTOMATION_ACTIVITY.equals(ai.name) || ai.name.endsWith(".AutomationActivity")) {
                        return ai.name;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private boolean launchPackage(String pkg) {
        PackageManager pm = context.getPackageManager();
        if (pm == null) return false;
        android.os.Bundle options = SystemActions.defaultDisplayOptions();
        try {
            Intent launch = pm.getLaunchIntentForPackage(pkg);
            if (launch == null) {
                launch = pm.getLeanbackLaunchIntentForPackage(pkg);
            }
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                context.startActivity(launch, options);
                return true;
            }
        } catch (Throwable t) {
            Log.e(SystemActions.TAG, "launchPackage standard intent failed: " + pkg, t);
        }
        try {
            List<ResolveInfo> mains = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).setPackage(pkg), 0);
            if (mains != null) {
                for (ResolveInfo ri : mains) {
                    if (ri != null && ri.activityInfo != null && ri.activityInfo.exported) {
                        Intent intent = new Intent(Intent.ACTION_MAIN);
                        intent.setComponent(new ComponentName(pkg, ri.activityInfo.name));
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                        context.startActivity(intent, options);
                        return true;
                    }
                }
            }
        } catch (Throwable t) {
            Log.e(SystemActions.TAG, "launchPackage ACTION_MAIN fallback failed: " + pkg, t);
        }
        try {
            PackageInfo pi = pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES);
            if (pi != null && pi.activities != null) {
                String fallback = null;
                for (ActivityInfo ai : pi.activities) {
                    if (ai == null || !ai.exported || ai.name == null) continue;
                    if (ai.name.endsWith(".AutomationActivity") || ai.name.endsWith(".AapProjectionActivity")) {
                        continue;
                    }
                    if (ai.name.contains("Main")) {
                        Intent intent = new Intent(Intent.ACTION_MAIN);
                        intent.setComponent(new ComponentName(pkg, ai.name));
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                        context.startActivity(intent, options);
                        return true;
                    }
                    if (fallback == null) fallback = ai.name;
                }
                if (fallback != null) {
                    Intent intent = new Intent(Intent.ACTION_MAIN);
                    intent.setComponent(new ComponentName(pkg, fallback));
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                    context.startActivity(intent, options);
                    return true;
                }
            }
        } catch (Throwable t) {
            Log.e(SystemActions.TAG, "launchPackage PackageInfo fallback failed: " + pkg, t);
        }
        return false;
    }

    private boolean isPackageInstalled(String pkg) {
        try {
            ApplicationInfo ai = context.getPackageManager().getApplicationInfo(pkg, 0);
            return ai != null && ai.enabled;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    private static int readSystemPropertyInt(String key, int def) {
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            Method getInt = sp.getMethod("getInt", String.class, int.class);
            Object val = getInt.invoke(null, key, def);
            if (val instanceof Integer) return (Integer) val;
        } catch (Throwable ignored) {
        }
        return def;
    }

    private void notifyStateChanged() {
        if (onStateChanged != null) {
            handler.post(onStateChanged);
        }
    }
}
