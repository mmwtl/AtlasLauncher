package com.ecarx.systemui.plugin;

import com.mmwtl.bars.BarOptions;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.hardware.usb.UsbDevice;
import android.view.WindowManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.ParcelUuid;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import org.json.JSONObject;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Integrates stock OneOS CarPlay ({@code com.autolink.carplay} + {@code com.autolink.dcm})
 * and OpenHeadUnit Android Auto ({@code com.geely.headunitrevived},
 * {@code com.andrerinas.headunitrevived*}, {@code com.andrerinas.openheadunit}) with the custom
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
    private static final int CB_CP_ON_SESSION_STATE_CHANGED = 2;
    private static final int CB_CP_ERROR = 8;
    private static final int TX_CP_GET_SESSION_TYPE = 46;
    private static final String DCM_CB_DESCRIPTOR = "com.autolink.dcm.IDeviceConnectCallback";
    private static final int TX_DCM_REGISTER = 1, TX_DCM_UNREGISTER = 2, TX_DCM_LIVING = 6;
    private static final int CB_USB_CP = 6, CB_USB_GONE = 24, CB_USB_DISABLED = 25;
    private static final int CB_CONNECT = 14, CB_DEVICE_STATE = 16, CB_CANCEL_WIRELESS = 26;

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

    // OpenHeadUnit (Geely mods & upstream builds)
    private static final String[] OHU_PACKAGES = {
            "com.geely.headunitrevived",
            "com.andrerinas.headunitrevived.geely",
            "com.andrerinas.headunitrevived",
            "com.andrerinas.openheadunit"
    };
    private static final String OHU_PROJECTION_ACTIVITY = "com.andrerinas.openheadunit.aap.AapProjectionActivity";
    private static final String OHU_ACTION_START_WIRELESS = "com.andrerinas.openheadunit.ACTION_START_WIRELESS";
    private static final String OHU_ACTION_CONNECT = "com.andrerinas.openheadunit.ACTION_CONNECT";
    private static final String OHU_ACTION_RAISE_PROJECTION = "com.andrerinas.openheadunit.ACTION_RAISE_PROJECTION";
    private static final String OHU_ACTION_DISCONNECT = "com.andrerinas.openheadunit.ACTION_DISCONNECT";
    private static final String OHU_ACTION_QUERY_STATE = "com.andrerinas.openheadunit.ACTION_QUERY_STATE";
    private static final String OHU_SESSION_STATE_ACTION = "com.andrerinas.headunitrevived.SESSION_STATE";
    private static final String OHU_EXTRA_STATE = "state";
    private static final String OHU_EXTRA_TRANSPORT = "transport";
    private static final String OHU_EXTRA_REASON = "reason";
    private static final long OHU_QUERY_INTERVAL_MS = 3000L;

    private final Context context;
    private final Runnable onStateChanged;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private boolean started;
    private IBinder carPlayBinder;
    private IBinder dcmBinder;
    private boolean carPlayBound;
    private boolean dcmBound;

    private CarPlayState cp = new CarPlayState();
    private AlertDialog choice;
    private String usbId = "";
    private String usbName = "";
    private int usbDeviceId = -1;
    private boolean carPlayUsbAuto;
    private boolean androidAutoNoUi;
    private String connectedAutoPhone = "";
    private final Runnable autoConnectPhone = this::connectSelectedPhone;
    private final Runnable cancelSwitch = this::expireSwitch;
    private boolean carPlayTimerRunning;
    private final Runnable checkStart = () -> {
        // DCM can accept a request without CarPlayService ever starting a session.
        updateSession(queryCarPlayInt(TX_CP_GET_SESSION_STATUS));
        if (cp.connecting()) carPlayError(5);
    };

    private final AndroidAutoState aa = new AndroidAutoState();
    private String selectedOhuPackage;
    private int aaRevision;
    private boolean aaWaiting;
    private final Runnable expireAndroidAuto = () -> {
        aaWaiting = false;
        if (aa.expire()) {
            aaRevision++;
            notifyStateChanged();
        }
    };
    private final Runnable verifyAndroidAuto = () -> queryAndroidAutoState(false);
    private boolean aaQuerySupported;
    private boolean aaReceiverRegistered;
    private boolean legacyAndroidAutoActive;
    private long lastAaQueryAt;
    private String lastForegroundPkg = "";
    private String lastForegroundTitle = "";

    private final BroadcastReceiver sessionStateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || !OHU_SESSION_STATE_ACTION.equals(intent.getAction())) return;
            int uid = sendingUid(this);
            if (uid < 0) {
                // Android 11 may hide the sender. Only trust the explicit receiver's reply.
                if (started) {
                    handler.removeCallbacks(verifyAndroidAuto);
                    long delay = Math.max(0L, lastAaQueryAt + OHU_QUERY_INTERVAL_MS - SystemClock.elapsedRealtime());
                    handler.postDelayed(verifyAndroidAuto, delay);
                }
                return;
            }
            String pkg = findOpenHeadUnitPackage();
            if (pkg == null || !isOpenHeadUnitUid(uid, pkg)) return;
            String state = intent.getStringExtra(OHU_EXTRA_STATE);
            String transport = intent.getStringExtra(OHU_EXTRA_TRANSPORT);
            String reason = intent.getStringExtra(OHU_EXTRA_REASON);
            if (started) applyAndroidAutoEvent(state, transport, reason);
        }
    };

    private final Runnable syncAndroidAutoState = () -> {
        if (!started) return;
        queryAndroidAutoState(true);
        refreshStates();
    };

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
                    handler.post(() -> {
                        if (started && carPlayBinder != null) updateSession(status);
                    });
                } else if (code == CB_CP_ERROR) {
                    data.enforceInterface(CARPLAY_CB_DESCRIPTOR);
                    int error = data.readInt();
                    handler.post(() -> {
                        if (started && carPlayBinder != null) carPlayError(error);
                    });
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
            clearSwitch();
            cp = new CarPlayState();
            if (dcmBinder != null) dcmRequest(TX_DCM_LIVING);
            notifyStateChanged();
        }
    };

    private final ServiceConnection dcmConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            dcmBinder = service;
            dcmRequest(TX_DCM_REGISTER);
            dcmRequest(TX_DCM_LIVING);
            Log.i(SystemActions.TAG, "Bound to stock DeviceConnectService (DCM)");
            notifyStateChanged();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            dcmBinder = null;
            clearUsb();
            clearSwitch();
            cp.device(cp.id, CarPlayState.DCM_DISCONNECTED, 0);
            cp.fail();
            notifyStateChanged();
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
        resetAndroidAutoState();
        registerOhuSessionReceiver();
        queryAndroidAutoState(true);
        refreshStates();
    }

    void stop() {
        if (!started) return;
        started = false;
        handler.removeCallbacks(autoConnectPhone);
        connectedAutoPhone = "";
        unregisterOhuSessionReceiver();
        resetAndroidAutoState();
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
        if (dcmBinder != null) dcmRequest(TX_DCM_UNREGISTER);
        dcmBinder = null;
        clearUsb();
        clearSwitch();
        cp = new CarPlayState();
        carPlayTimerRunning = false;
        handler.removeCallbacksAndMessages(null);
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
        updateSession(queryCarPlayInt(TX_CP_GET_SESSION_STATUS));
        boolean aaChanged = false;
        String pkg = findOpenHeadUnitPackage();
        if (started && pkg != null && (aaQuerySupported || lastAaQueryAt == 0L)) {
            queryAndroidAutoState(false);
        }
        if (!aaQuerySupported) {
            boolean legacyActive = queryAndroidAutoActiveLegacy(pkg);
            if (legacyActive != legacyAndroidAutoActive) {
                legacyAndroidAutoActive = legacyActive;
                aaChanged = true;
            }
        }
        if (aaChanged) notifyStateChanged();
    }

    private void updateSession(int status) {
        boolean active = status == CarPlayState.ACTIVE;
        if (cp.update(status, active ? queryCarPlayInt(TX_CP_GET_SESSION_TYPE) : 0)) {
            finishSwitch();
            notifyStateChanged();
        }
    }

    boolean isCarPlayActive() {
        return cp.active();
    }

    boolean isCarPlayConnecting() {
        return cp.connecting();
    }

    String carPlaySubtitle() {
        return cp.subtitle();
    }

    String usbLabel() {
        if (!usbId.isEmpty()) return usbName + " • USB";
        if (!usbActive()) return "";
        return (cp.name.isEmpty() ? "iPhone" : cp.name) + " • USB";
    }

    boolean usbActive() {
        return cp.active() && cp.transport == CarPlayState.USB
                && (usbId.isEmpty() || cp.address.isEmpty() || cp.address.equalsIgnoreCase(usbId));
    }

    boolean usbConnecting() {
        return cp.usbConnecting();
    }

    void selectUsb() {
        if (usbActive()) openCarPlayUi();
        else if (!usbId.isEmpty()) selectDevice(usbId, usbName + " по USB");
    }

    boolean isCarPlayServiceAvailable() {
        return carPlayBinder != null || dcmBinder != null || isPackageInstalled(CARPLAY_PKG) || isPackageInstalled(DCM_PKG);
    }

    boolean isAndroidAutoActive() {
        if (aaQuerySupported) return aa.active();
        return legacyAndroidAutoActive;
    }

    boolean isAndroidAutoConnecting() {
        return aaQuerySupported && aa.connecting();
    }

    String androidAutoSubtitle() {
        if (!isOpenHeadUnitInstalled()) return "Не установлен";
        if (aaQuerySupported) return aa.subtitle();
        return legacyAndroidAutoActive ? "Подключено • открыть" : "Подключить";
    }

    boolean isOpenHeadUnitInstalled() {
        return findOpenHeadUnitPackage() != null;
    }

    private String findOpenHeadUnitPackage() {
        String pkg = resolveOpenHeadUnitPackage();
        if (!java.util.Objects.equals(pkg, selectedOhuPackage)) {
            selectedOhuPackage = pkg;
            resetAndroidAutoState();
            if (started) notifyStateChanged();
        }
        return pkg;
    }

    private String resolveOpenHeadUnitPackage() {
        PackageManager pm = context.getPackageManager();
        if (pm == null) return null;
        for (String pkg : OHU_PACKAGES) {
            try {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                if (ai != null && ai.enabled) return pkg;
            } catch (Throwable ignored) {
            }
        }
        return null;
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
        if (!cp.active() || cp.transport == CarPlayState.USB || item == null) return false;
        if (BluetoothAdapter.checkBluetoothAddress(cp.address.toUpperCase(Locale.ROOT))) {
            return cp.address.equalsIgnoreCase(item.address);
        }
        return !cp.name.isEmpty() && item.name != null && cp.name.equalsIgnoreCase(item.name.trim());
    }

    void handleCarPlayTile() {
        if (cp.connecting()) return;
        if (cp.active() || !usbId.isEmpty()) {
            handleCarPlayTap(null);
            return;
        }
        List<ConnectivityHelper.BtDeviceItem> phones = new ArrayList<>();
        for (ConnectivityHelper.BtDeviceItem item : ConnectivityHelper.listBondedBluetoothDevices()) {
            if (getBluetoothCapability(item.device) == BT_CAP_IPHONE) phones.add(item);
        }
        if (phones.isEmpty()) {
            SystemActions.toast(context, "Нет сопряжённых iPhone с поддержкой CarPlay");
        } else if (phones.size() == 1) {
            handleCarPlayTap(phones.get(0));
        } else {
            String[] labels = new String[phones.size()];
            for (int i = 0; i < phones.size(); i++) {
                ConnectivityHelper.BtDeviceItem item = phones.get(i);
                labels[i] = item.name + " · " + item.address.substring(12);
            }
            showCarPlayDialog(new AlertDialog.Builder(context, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Выберите iPhone для CarPlay")
                    .setItems(labels, (dialog, index) -> handleCarPlayTap(phones.get(index)))
                    .setNegativeButton("Отмена", null));
        }
    }

    void handleCarPlayTap(ConnectivityHelper.BtDeviceItem item) {
        if (cp.connecting()) return;
        if (cp.active() && (item == null || isCarPlayActiveForDevice(item))) {
            openCarPlayUi();
        } else if (item != null && item.address != null) {
            selectDevice(item.address, item.name);
        } else if (!usbId.isEmpty()) {
            selectUsb();
        } else if (!launchPackage(CARPLAY_PKG)) {
            SystemActions.toast(context, "Штатный CarPlay не найден");
        }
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

    private void selectDevice(String id, String label) {
        if (cp.connecting() || cp.switchTo != null || id.isEmpty()) return;
        if (!cp.active()) {
            connectCarPlay(id);
            return;
        }
        String previous = cp.id;
        confirm("Отключить текущий CarPlay и подключить " + label + "?", "Переключить", "Отмена", () -> {
            if (!previous.equals(cp.id) || !cp.active()) return;
            if (disconnectCarPlay()) {
                cp.switchTo = id;
                // Expire the request only. Never connect on a timer or a later unrelated disconnect.
                handler.postDelayed(cancelSwitch, 15000L);
            }
        });
    }

    private void connectCarPlay(String id) {
        disconnectAutoDo();
        if (transactDcmString(TX_DCM_CONNECT_BY_ID, id)) {
            cp.beginConnection(id, id.equals(usbId) ? CarPlayState.USB : CarPlayState.WIRELESS);
            notifyStateChanged();
        } else {
            SystemActions.toast(context, "Не удалось запустить подключение CarPlay");
        }
    }

    boolean disconnectCarPlay() {
        if (!cp.id.isEmpty() && transactDcmString(TX_DCM_DISCONNECT_BY_ID, cp.id)) return true;
        SystemActions.toast(context, "Не удалось отключить CarPlay");
        return false;
    }

    private void expireSwitch() {
        if (cp.switchTo == null) return;
        cp.switchTo = null;
        SystemActions.toast(context, "CarPlay не переключён");
    }

    private void finishSwitch() {
        String next = cp.takeSwitch();
        if (next == null) return;
        handler.removeCallbacks(cancelSwitch);
        connectCarPlay(next);
    }

    private void clearSwitch() {
        handler.removeCallbacks(cancelSwitch);
        cp.switchTo = null;
    }

    private void confirm(String message, String yes, String no, Runnable action) {
        showCarPlayDialog(new AlertDialog.Builder(context, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Apple CarPlay").setMessage(message)
                .setPositiveButton(yes, (dialog, which) -> action.run())
                .setNegativeButton(no, null));
    }

    private void showCarPlayDialog(AlertDialog.Builder builder) {
        if (choice != null) choice.dismiss();
        for (int type : new int[]{NavBarController.TYPE_OEM_DOCK, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY}) {
            try {
                choice = builder.create();
                choice.getWindow().setType(type);
                choice.show();
                return;
            } catch (RuntimeException e) {
                Log.w(SystemActions.TAG, "Cannot show CarPlay dialog on window " + type, e);
            }
        }
        SystemActions.toast(context, "Выберите устройство в панели Bluetooth");
    }

    private void clearUsb() {
        if (usbId.equals(cp.switchTo)) clearSwitch();
        usbId = "";
        usbName = "";
        usbDeviceId = -1;
        if (choice != null) choice.dismiss();
        choice = null;
    }

    void setCarPlayUsbAuto(boolean enabled) {
        carPlayUsbAuto = enabled;
    }

    private void usbAttached(UsbDevice device) {
        if (device.getDeviceId() == usbDeviceId) return;
        String serial;
        try {
            serial = device.getSerialNumber();
        } catch (SecurityException e) {
            serial = null;
        }
        if (serial == null || serial.trim().isEmpty()) {
            SystemActions.toast(context, "CarPlay не может определить iPhone по USB");
            return;
        }
        clearUsb();
        usbDeviceId = device.getDeviceId();
        usbId = serial.trim().replace("-", "");
        usbName = device.getProductName() == null ? "iPhone" : device.getProductName();
        notifyStateChanged();
        if (cp.active()) {
            if (!usbActive()) selectDevice(usbId, usbName + " по USB");
        } else if (carPlayUsbAuto) {
            selectUsb();
        } else if (!cp.connecting()) {
            confirm("Подключить " + usbName + " по USB или только заряжать?", "Подключить",
                    "Только зарядка", this::selectUsb);
        }
    }

    private void carPlayError(int code) {
        clearSwitch();
        cp.fail();
        notifyStateChanged();
        String reason = switch (code) {
            case 1 -> "Не удалось открыть соединение с iPhone";
            case 2 -> "iPhone не прошёл проверку подлинности";
            case 3 -> "Не удалось подключиться по Bluetooth";
            case 5 -> "Истекло время подключения";
            case 6, 7 -> "Служба подключения остановлена";
            case 8 -> "Включите CarPlay в настройках iPhone";
            case 9 -> "Обновите iOS на iPhone";
            default -> "Не удалось подключиться";
        };
        SystemActions.toast(context, "CarPlay • " + reason);
    }

    // ---- OpenHeadUnit (Android Auto) actions ----

    void checkBluetoothAutoConnect(String address) {
        if (!started) return;
        String connected = "";
        if (BluetoothAdapter.checkBluetoothAddress(address)) {
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            if (adapter != null && ConnectivityHelper.isDeviceConnected(adapter.getRemoteDevice(address))) {
                connected = address;
            }
        }
        if (connectedAutoPhone.equals(connected)) return;
        handler.removeCallbacks(autoConnectPhone);
        connectedAutoPhone = connected;
        // Allow the initial OHU state query and Bluetooth profile negotiation to finish.
        if (!connected.isEmpty() && !projectionBusy()) handler.postDelayed(autoConnectPhone, 1500L);
    }

    private boolean projectionBusy() {
        return isAndroidAutoActive() || isAndroidAutoConnecting() || isCarPlayActive() || isCarPlayConnecting();
    }

    private void connectSelectedPhone() {
        if (!started || projectionBusy() || connectedAutoPhone.isEmpty()) return;
        // Never start a session based on the exported config broadcast alone.
        BarConfig saved = BarConfig.load(context);
        if (!saved.options.getBoolean(BarOptions.AA_BT_AUTO)
                || !connectedAutoPhone.equals(saved.options.getString(BarOptions.AA_BT_PHONE))) return;
        for (ConnectivityHelper.BtDeviceItem item : ConnectivityHelper.listBondedBluetoothDevices()) {
            if (item.connected && connectedAutoPhone.equals(item.address)) {
                String pkg = findOpenHeadUnitPackage();
                if (pkg != null && aaQuerySupported) connectAndroidAuto(pkg, item, true);
                return;
            }
        }
    }

    void setAndroidAutoNoUi(boolean enabled) {
        androidAutoNoUi = enabled;
    }

    boolean handleAndroidAutoTap(ConnectivityHelper.BtDeviceItem deviceItem) {
        String pkg = findOpenHeadUnitPackage();
        if (isAndroidAutoActive()) {
            openAndroidAutoUi();
            return true;
        }
        if (isAndroidAutoConnecting()) return true;
        handler.removeCallbacks(autoConnectPhone);
        return connectAndroidAuto(pkg, deviceItem, false);
    }

    void openAndroidAutoUi() {
        String pkg = findOpenHeadUnitPackage();
        if (pkg == null) {
            SystemActions.toast(context, "OpenHeadUnit не установлен");
            return;
        }
        if (isAndroidAutoConnecting()) return;
        if (isAndroidAutoActive() && sendOpenHeadUnitAutomation(pkg, OHU_ACTION_RAISE_PROJECTION, null)) {
            return;
        }
        // Older Open Headunit builds have no automation receiver for raising the projection.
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

    // On manual or explicitly configured Bluetooth connections. Android 11 requires foreground location first.
    @SuppressLint("SoonBlockedPrivateApi")
    private void grantAndroidAutoLocation(String pkg) {
        PackageManager pm = context.getPackageManager();
        try {
            String[] requested = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS).requestedPermissions;
            if (requested == null) return;
            for (String permission : new String[] {
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_BACKGROUND_LOCATION
            }) {
                if (!java.util.Arrays.asList(requested).contains(permission)
                        || pm.checkPermission(permission, pkg) == PackageManager.PERMISSION_GRANTED) continue;
                // The OneOS SystemUI shared UID holds GRANT_RUNTIME_PERMISSIONS.
                PackageManager.class.getMethod("grantRuntimePermission", String.class, String.class,
                        android.os.UserHandle.class).invoke(pm, pkg, permission, android.os.Process.myUserHandle());
                if (pm.checkPermission(permission, pkg) != PackageManager.PERMISSION_GRANTED) {
                    throw new SecurityException(permission);
                }
            }
        } catch (ReflectiveOperationException | PackageManager.NameNotFoundException | RuntimeException e) {
            Log.w(SystemActions.TAG, "Cannot grant location to " + pkg, e);
            SystemActions.toast(context, "Разрешите Open Headunit доступ к геолокации «Всегда»");
        }
    }

    private boolean connectAndroidAuto(String pkg, ConnectivityHelper.BtDeviceItem deviceItem, boolean automatic) {
        if (pkg == null) {
            SystemActions.toast(context, "OpenHeadUnit не установлен");
            return false;
        }
        grantAndroidAutoLocation(pkg);
        if (deviceItem != null && deviceItem.device != null && !deviceItem.connected) {
            ConnectivityHelper.toggleBluetoothDevice(context, deviceItem.device, true);
        }
        // AapService owns the connection and raises the projection itself after the handshake;
        // opening Open Headunit's main screen here only added a flash before projection.
        sendOpenHeadUnitAutomation(pkg, OHU_ACTION_START_WIRELESS, null, automatic);
        boolean connected = sendOpenHeadUnitAutomation(pkg, OHU_ACTION_CONNECT, deviceItem, automatic);
        if (connected) {
            if (aaQuerySupported) {
                aaRevision++;
                updateAndroidAuto(aa.markConnecting());
            }
            SystemActions.toast(context, "Подключение Android Auto…");
            scheduleAndroidAutoSync(1800L);
            return true;
        }
        if (automatic) return false;
        if (launchPackage(pkg)) return true;
        SystemActions.toast(context, "Не удалось запустить OpenHeadUnit");
        return false;
    }

    void disconnectAndroidAuto() {
        String pkg = findOpenHeadUnitPackage();
        if (pkg == null) return;
        if (sendOpenHeadUnitAutomation(pkg, OHU_ACTION_DISCONNECT, null)) {
            SystemActions.toast(context, "Отключение Android Auto…");
            scheduleAndroidAutoSync(1200L);
        }
    }

    private void scheduleAndroidAutoSync(long delayMs) {
        handler.removeCallbacks(syncAndroidAutoState);
        handler.postDelayed(syncAndroidAutoState, delayMs);
    }

    private void resetAndroidAutoState() {
        handler.removeCallbacks(expireAndroidAuto);
        handler.removeCallbacks(syncAndroidAutoState);
        handler.removeCallbacks(verifyAndroidAuto);
        aa.reset();
        aaWaiting = false;
        aaRevision++;
        aaQuerySupported = false;
        legacyAndroidAutoActive = false;
        lastAaQueryAt = 0L;
    }

    private void registerOhuSessionReceiver() {
        if (aaReceiverRegistered || context == null) return;
        try {
            IntentFilter filter = new IntentFilter(OHU_SESSION_STATE_ACTION);
            context.registerReceiver(sessionStateReceiver, filter,
                    Build.VERSION.SDK_INT >= 33 ? Context.RECEIVER_EXPORTED : 0);
            aaReceiverRegistered = true;
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "OpenHeadUnit session receiver unavailable", t);
        }
    }

    private void unregisterOhuSessionReceiver() {
        if (!aaReceiverRegistered || context == null) return;
        try {
            context.unregisterReceiver(sessionStateReceiver);
        } catch (Throwable ignored) {
        }
        aaReceiverRegistered = false;
    }

    @SuppressLint("PrivateApi")
    private static int sendingUid(BroadcastReceiver receiver) {
        try {
            Object uid = BroadcastReceiver.class.getMethod("getSendingUid").invoke(receiver);
            return uid instanceof Integer ? (Integer) uid : -1;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    static boolean isOpenHeadUnitPackage(String pkg) {
        if (pkg == null) return false;
        for (String expected : OHU_PACKAGES) {
            if (expected.equals(pkg)) return true;
        }
        return false;
    }

    static boolean matchesOhuSender(String selectedPackage, String[] packages) {
        return selectedPackage != null && packages != null && packages.length == 1
                && selectedPackage.equals(packages[0]);
    }

    private boolean isOpenHeadUnitUid(int uid, String selectedPackage) {
        if (uid < 0) return false;
        try {
            String[] packages = context.getPackageManager().getPackagesForUid(uid);
            return matchesOhuSender(selectedPackage, packages);
        } catch (Throwable ignored) {
        }
        return false;
    }

    private void applyAndroidAutoEvent(String state, String transport, String reason) {
        if (!AndroidAutoState.knownEvent(state)) return;
        aaRevision++;
        boolean changed = aa.updateFromEvent(state, transport, reason);
        updateAndroidAuto(changed);
        if (changed && aa.failed()) {
            SystemActions.toast(context, "Android Auto • " + aa.reasonText());
        }
    }

    private void updateAndroidAuto(boolean changed) {
        boolean first = !aaQuerySupported;
        aaQuerySupported = true;
        // Repeated Connecting replies must never extend the original attempt.
        if (!aa.connecting() || !aaWaiting) {
            aaWaiting = aa.connecting();
            handler.removeCallbacks(expireAndroidAuto);
            if (aa.connecting()) handler.postDelayed(expireAndroidAuto, 30_000L);
            else if (aa.active()) handler.postDelayed(expireAndroidAuto, 40_000L);
        }
        if (changed || first) notifyStateChanged();
    }

    private void applyAndroidAutoQuery(String data) {
        try {
            JSONObject json = new JSONObject(data);
            if (!json.optBoolean("ok", true) || !(json.opt("connected") instanceof Boolean)) return;
            boolean changed = aa.updateFromQuery(
                    json.optBoolean("connected", false),
                    json.optBoolean("wireless", false),
                    json.optString("state", ""));
            updateAndroidAuto(changed);
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "OpenHeadUnit state query returned invalid data", t);
        }
    }

    private void queryAndroidAutoState(boolean force) {
        long now = SystemClock.elapsedRealtime();
        if (!started || (!force && now - lastAaQueryAt < OHU_QUERY_INTERVAL_MS)) return;
        String pkg = findOpenHeadUnitPackage();
        if (pkg == null) return;
        PackageManager pm = context.getPackageManager();
        if (pm == null) return;
        lastAaQueryAt = now;
        String receiverClass = findMatchingReceiver(pm, pkg, OHU_ACTION_QUERY_STATE);
        if (receiverClass == null) return;
        int revision = ++aaRevision;
        try {
            Intent query = new Intent(OHU_ACTION_QUERY_STATE);
            query.setComponent(new ComponentName(pkg, receiverClass));
            query.addFlags(Intent.FLAG_RECEIVER_FOREGROUND | Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
            context.sendOrderedBroadcast(query, null, new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (!started || revision != aaRevision || getResultCode() != 0
                            || !pkg.equals(findOpenHeadUnitPackage())) return;
                    String data = getResultData();
                    if (data != null && !data.isEmpty()) applyAndroidAutoQuery(data);
                }
            }, handler, 0, null, null);
        } catch (Throwable t) {
            Log.e(SystemActions.TAG, "OpenHeadUnit state query failed", t);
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

    private int queryCarPlayInt(int transaction) {
        IBinder remote = carPlayBinder;
        if (remote != null) {
            Parcel data = null;
            Parcel reply = null;
            try {
                data = Parcel.obtain();
                reply = Parcel.obtain();
                data.writeInterfaceToken(CARPLAY_DESCRIPTOR);
                if (remote.transact(transaction, data, reply, 0)) {
                    reply.readException();
                    return reply.readInt();
                }
            } catch (Throwable ignored) {
            } finally {
                if (reply != null) reply.recycle();
                if (data != null) data.recycle();
            }
        }
        return transaction == TX_CP_GET_SESSION_STATUS ? readSystemPropertyInt("persist.carplay.status", 0) : 0;
    }

    // getDeviceName on G636 CarPlayService is a stub. DCM sends the name and
    // addresses after three optional parcelables in both OneOS SDK versions.
    private static String[] readDeviceLabels(Parcel data) {
        try {
            String wifi = data.readString();
            if (wifi != null) {
                if (!wifi.equals("com.autolink.dcm.data.WifiApDevice")) return null;
                for (int i = 0; i < 6; i++) data.readString();
                for (int i = 0; i < 3; i++) data.readInt();
            }
            String bt = data.readString();
            if (bt != null) {
                if (!bt.equals("com.autolink.dcm.data.BtConDevice")) return null;
                data.readString();
                data.readInt();
                String device = data.readString();
                if (device != null) {
                    if (!device.equals(BluetoothDevice.class.getName())) return null;
                    BluetoothDevice.CREATOR.createFromParcel(data);
                }
            }
            String usb = data.readString();
            if (usb != null) {
                if (!usb.equals("com.autolink.dcm.data.UsbConDevice")) return null;
                data.readInt();
                data.readString();
                data.readString();
                data.readInt();
                String device = data.readString();
                if (device != null) {
                    if (!device.equals(UsbDevice.class.getName())) return null;
                    UsbDevice.CREATOR.createFromParcel(data);
                }
            }
            String serial = data.readString();
            String address = data.readString();
            data.readString(); // Wi-Fi MAC
            data.readInt(); // isFirst
            String name = data.readString();
            return new String[]{serial, address, name};
        } catch (RuntimeException e) {
            return null;
        }
    }

    private final Binder dcmCallback = new Binder() {
        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) {
            if (code == INTERFACE_TRANSACTION) {
                if (reply != null) reply.writeString(DCM_CB_DESCRIPTOR);
                return true;
            }
            try {
                data.enforceInterface(DCM_CB_DESCRIPTOR);
                if (code == CB_CONNECT || code == CB_DEVICE_STATE || code == CB_CANCEL_WIRELESS) {
                    readDcmDevice(data, code);
                } else if ((code == CB_USB_CP || code == CB_USB_GONE || code == CB_USB_DISABLED)
                        && data.readInt() != 0) {
                    UsbDevice device = UsbDevice.CREATOR.createFromParcel(data);
                    handler.post(() -> {
                        if (!started || dcmBinder == null) return;
                        if (code == CB_USB_CP) usbAttached(device);
                        else if (code == CB_USB_DISABLED) carPlayError(8);
                        else if (device.getDeviceId() == usbDeviceId) {
                            if (cp.usbConnecting()) cp.fail();
                            clearUsb();
                            notifyStateChanged();
                        }
                    });
                }
            } catch (RuntimeException e) {
                Log.w(SystemActions.TAG, "Invalid DCM event " + code, e);
            }
            return true;
        }
    };

    private void dcmRequest(int transaction) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DCM_DESCRIPTOR);
            if (transaction != TX_DCM_LIVING) data.writeStrongBinder(dcmCallback);
            if (!dcmBinder.transact(transaction, data, reply, 0)) return;
            reply.readException();
            if (transaction == TX_DCM_LIVING) readDcmDevice(reply, CB_DEVICE_STATE);
        } catch (RuntimeException | android.os.RemoteException e) {
            Log.w(SystemActions.TAG, "DCM request failed " + transaction, e);
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    // The DcmDevice prefix is sufficient for state changes even if the SDK layout differs.
    private void readDcmDevice(Parcel data, int event) {
        if (data.readInt() == 0) return;
        String id = data.readString();
        data.readInt(); // connectionType
        int reported = data.readInt();
        int state = event == CB_CONNECT ? CarPlayState.DCM_CONNECTING : reported;
        if (id == null || id.isEmpty() || !"com.autolink.dcm.data.DeviceCapability".equals(data.readString())) return;
        int capability = data.readInt();
        if (capability != 1 && capability != 2) return;
        int type = capability == 2 ? CarPlayState.USB : CarPlayState.WIRELESS;
        String[] labels = readDeviceLabels(data);
        handler.post(() -> {
            if (!started || dcmBinder == null) return;
            if (event == CB_CANCEL_WIRELESS) {
                if (id.equals(cp.id)) {
                    clearSwitch();
                    cp.fail();
                    notifyStateChanged();
                }
                return;
            }
            if (event == CB_CONNECT && cp.active()) return;
            if (!cp.device(id, state, type)) return;
            if (labels != null && id.equals(cp.id)) {
                String address = type == CarPlayState.USB ? labels[0] : labels[1];
                if (address != null && !address.isEmpty()) cp.address = address;
                if (labels[2] != null && !labels[2].trim().isEmpty()) cp.name = labels[2].trim();
            }
            if (state == CarPlayState.DCM_CONNECTING && choice != null) choice.dismiss();
            if (state == CarPlayState.DCM_DISCONNECTED) finishSwitch();
            notifyStateChanged();
        });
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

    // Fallback only for Open Headunit builds without SessionStateIntent or ACTION_QUERY_STATE.
    // The MediaSession check was removed: Open Headunit keeps its MediaSession active while the
    // service is merely running, so it reported Android Auto as connected without a session.
    private boolean queryAndroidAutoActiveLegacy(String pkg) {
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

    private boolean sendOpenHeadUnitAutomation(String pkg, String action, ConnectivityHelper.BtDeviceItem deviceItem) {
        return sendOpenHeadUnitAutomation(pkg, action, deviceItem, false);
    }

    private boolean sendOpenHeadUnitAutomation(String pkg, String action, ConnectivityHelper.BtDeviceItem deviceItem,
                                              boolean automatic) {
        PackageManager pm = context.getPackageManager();
        if (pm == null) return false;

        // 1. BroadcastReceiver automation (OpenHeadUnit 4.0+ AutomationReceiver)
        String receiverClass = findMatchingReceiver(pm, pkg, action);
        if (receiverClass != null) {
            try {
                Intent broadcast = new Intent(action);
                broadcast.setComponent(new ComponentName(pkg, receiverClass));
                broadcast.addFlags(Intent.FLAG_RECEIVER_FOREGROUND | Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
                if ((automatic || androidAutoNoUi) && (OHU_ACTION_START_WIRELESS.equals(action) || OHU_ACTION_CONNECT.equals(action))) {
                    broadcast.putExtra("no_ui", true);
                }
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

        if (automatic) return false;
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
        // One deadline across the DCM request and the CarPlay session handshake.
        if (carPlayTimerRunning != cp.connecting()) {
            carPlayTimerRunning = cp.connecting();
            if (carPlayTimerRunning) handler.postDelayed(checkStart, 30_000L);
            else handler.removeCallbacks(checkStart);
        }
        if (onStateChanged != null) {
            handler.post(onStateChanged);
        }
    }
}
