package com.ecarx.systemui.plugin;

import com.mmwtl.bars.LauncherTrace;
import com.mmwtl.bars.OneOsRegistry;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.database.ContentObserver;
import android.os.Binder;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;

import java.util.function.Consumer;
import java.util.function.IntSupplier;

/**
 * Connects to OneOS {@code OneOSApiService} to read active calls and register {@code IDockBarService}
 * (service id 21) so OEM/third-party apps see a live dock binder with custom bars enabled.
 */
final class OneOsCalls implements ServiceConnection {
    private static final String API = "com.geely.service.oneosapi";
    private static final String MANAGER = "com.geely.lib.oneosapi.IServiceManager";
    private static final String PHONE = "com.geely.lib.oneosapi.phone.inter.IBluetoothService";
    private static final String LISTENER = "com.geely.lib.oneosapi.phone.inter.IBluetoothServicesListener";
    private static final String DOCK = "com.geely.lib.oneosapi.systemui.IDockBarService";
    private static final int SERVICE_DOCK_BAR = 21;
    private static final String PRIVACY = "controlPrivacyMode";

    static final class Call {
        final String label;
        final long duration;

        Call(String label, long duration) {
            this.label = label;
            this.duration = duration;
        }
    }

    private final Context context;
    private final Consumer<Call> display;
    private final IntSupplier dockStatus;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final HandlerThread thread = new HandlerThread("AtlasCalls");
    private Handler worker;
    private volatile boolean bound;
    private IBinder manager;
    private IBinder phone;
    private final Runnable connect = this::connectPhone;
    private final IBinder.DeathRecipient death = () -> worker.post(this::reconnect);
    private final ContentObserver privacy = new ContentObserver(main) {
        @Override public void onChange(boolean selfChange) {
            if (bound) worker.post(OneOsCalls.this::refresh);
        }
    };

    private final Binder listener = new Binder() {
        { attachInterface(null, LISTENER); }

        @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
                throws RemoteException {
            if (code < 1 || code > 3) return super.onTransact(code, data, reply, flags);
            data.enforceInterface(LISTENER);
            // onCallAdded and onCallAddedOther take inout items. Return them unchanged.
            if (reply != null) {
                reply.writeNoException();
                if (code != 2) reply.appendFrom(data, data.dataPosition(), data.dataAvail());
            }
            worker.post(OneOsCalls.this::refresh);
            return true;
        }
    };

    private final Binder dockService = new Binder() {
        { attachInterface(null, DOCK); }

        @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
                throws RemoteException {
            if (code < 1 || code > 11) return super.onTransact(code, data, reply, flags);
            data.enforceInterface(DOCK);
            LauncherTrace.transaction(SERVICE_DOCK_BAR, code);
            if (reply != null) {
                reply.writeNoException();
                if (code == 7) reply.writeInt(dockStatus.getAsInt());
                else if (code == 11) reply.writeInt(0);
            }
            return true;
        }
    };

    OneOsCalls(Context context, Consumer<Call> display, IntSupplier dockStatus) {
        this.context = context;
        this.display = display;
        this.dockStatus = dockStatus;
    }

    void start() {
        try {
            bound = context.bindService(new Intent().setClassName(API, API + ".OneOSApiService"),
                    this, Context.BIND_AUTO_CREATE);
            if (!bound) return;
            if (worker != null) return;
            thread.start();
            worker = new Handler(thread.getLooper());
            context.getContentResolver().registerContentObserver(Settings.System.getUriFor(PRIVACY), false, privacy);
        } catch (RuntimeException e) {
            Log.w(SystemActions.TAG, "OneOS phone unavailable", e);
        }
    }

    @Override public void onBindingDied(ComponentName name) {
        if (!bound) return;
        onServiceDisconnected(name);
        context.unbindService(this);
        bound = false;
        start();
    }

    void stop() {
        if (worker == null) return;
        context.getContentResolver().unregisterContentObserver(privacy);
        if (bound) context.unbindService(this);
        bound = false;
        worker.post(() -> {
            disconnect();
            thread.quit();
        });
    }

    @Override public void onServiceConnected(ComponentName name, IBinder service) {
        if (bound) worker.post(() -> {
            disconnect();
            manager = service;
            registerDockService();
            connectPhone();
        });
    }

    private boolean emulateDock;

    void setDockEmulation(boolean enabled) {
        if (worker == null) {
            emulateDock = enabled;
            return;
        }
        worker.post(() -> {
            if (emulateDock == enabled) return;
            emulateDock = enabled;
            registerDockService();
        });
    }

    void onWake() {
        if (!bound) {
            start();
            return;
        }
        worker.post(() -> {
            if (manager == null) return;
            if (phone == null || !phone.isBinderAlive()) reconnect();
            if (emulateDock && OneOsRegistry.missing(manager, SERVICE_DOCK_BAR, dockService)) {
                registerDockService();
            }
        });
    }

    private void registerDockService() {
        if (manager == null) return;
        LauncherTrace.event("SystemUI dock emulate=" + emulateDock);
        if (!emulateDock) return;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(MANAGER);
            data.writeInt(SERVICE_DOCK_BAR);
            data.writeStrongBinder(dockService);
            if (manager.transact(1, data, reply, 0)) {
                reply.readException();
                LauncherTrace.event("addService returned 21");
            } else {
                LauncherTrace.event("addService rejected 21");
            }
        } catch (RemoteException | RuntimeException e) {
            LauncherTrace.event("addService failed 21 " + e.getClass().getSimpleName());
            Log.w(SystemActions.TAG, "OneOS dock binder registration failed", e);
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    @Override public void onServiceDisconnected(ComponentName name) {
        if (bound) worker.post(this::disconnect);
    }

    private void disconnect() {
        worker.removeCallbacks(connect);
        manager = null;
        if (phone != null && phone.isBinderAlive()) {
            try {
                phone.unlinkToDeath(death, 0);
                subscribe(false);
            } catch (RemoteException | RuntimeException ignored) {
            }
        }
        phone = null;
        publish(null);
    }

    private void reconnect() {
        phone = null;
        publish(null);
        worker.removeCallbacks(connect);
        if (manager != null) connectPhone();
    }

    private void connectPhone() {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(MANAGER);
            data.writeInt(14);
            if (!manager.transact(2, data, reply, 0)) return;
            reply.readException();
            IBinder service = reply.readStrongBinder();
            if (service == null) {
                // The phone app can register after SystemUI starts.
                worker.postDelayed(connect, 10000);
                return;
            }
            if (!PHONE.equals(service.getInterfaceDescriptor())) return;
            phone = service;
            phone.linkToDeath(death, 0);
            subscribe(true);
            refresh();
        } catch (RemoteException | RuntimeException e) {
            Log.w(SystemActions.TAG, "OneOS phone connection failed", e);
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    private void subscribe(boolean enable) throws RemoteException {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(PHONE);
            data.writeStrongBinder(listener);
            if (enable) data.writeString(context.getPackageName());
            if (phone.transact(enable ? 1 : 2, data, reply, 0)) reply.readException();
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    private void refresh() {
        if (phone == null) return;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        Call active = null;
        try {
            if (Settings.System.getInt(context.getContentResolver(), PRIVACY, 1) != 0) {
                data.writeInterfaceToken(PHONE);
                if (phone.transact(24, data, reply, 0)) {
                    reply.readException();
                    active = readActive(reply);
                }
            }
        } catch (RemoteException | RuntimeException e) {
            Log.w(SystemActions.TAG, "OneOS call state unavailable", e);
        } finally {
            data.recycle();
            reply.recycle();
        }
        publish(active);
    }

    private void publish(Call call) {
        main.post(() -> {
            if (bound) display.accept(call);
        });
    }

    static Call readActive(Parcel items) {
        int count = items.readInt();
        for (int i = 0; i < count; i++) {
            if (items.readInt() == 0) continue;
            items.readLong(); // contact ID, shared by calls from the same number
            int state = items.readInt();
            String number = items.readString();
            long duration = items.readLong();
            String name = items.readString();
            boolean privateCall = items.readByte() != 0;
            items.readString(); // photo URI
            items.readByte(); // mute
            if (state != 4 || privateCall) continue;
            String label = TextUtils.isEmpty(name) ? number : name;
            return new Call(TextUtils.isEmpty(label) ? "Разговор" : label, duration);
        }
        return null;
    }
}
