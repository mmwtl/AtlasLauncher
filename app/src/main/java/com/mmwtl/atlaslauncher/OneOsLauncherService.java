package com.mmwtl.atlaslauncher;

import com.mmwtl.bars.LauncherTrace;
import com.mmwtl.bars.OneOsRegistry;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Binder;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;

import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Registers OneOS launcher binders ({@code ILauncherService} id 22 and {@code IShotCutsService}
 * id 20) with {@code com.geely.service.oneosapi.OneOSApiService} so apps relying on
 * {@code OneOSApiManager.getLauncherManager()} see a live launcher without launching stock
 * Launcher3.
 */
final class OneOsLauncherService implements ServiceConnection {
    private static final String TAG = "AtlasLauncher";
    static final String API_PACKAGE = "com.geely.service.oneosapi";
    static final String API_SERVICE = API_PACKAGE + ".OneOSApiService";
    static final String SERVICE_MANAGER = "com.geely.lib.oneosapi.IServiceManager";
    static final String LAUNCHER_SERVICE = "com.geely.lib.oneosapi.launcher.ILauncherService";
    static final String SHORTCUTS_SERVICE = "com.geely.lib.oneosapi.launcher.IShotCutsService";
    static final String HOME_LISTENER = "com.geely.lib.oneosapi.launcher.listener.IEnterOrExitHomePageChangeListener";
    static final String WIDGET_LISTENER = "com.geely.lib.oneosapi.launcher.listener.IWidgetListDisplayChangeListener";
    static final String PAGE_LISTENER = "com.geely.lib.oneosapi.launcher.listener.ILauncherPageSwitchListener";

    static final int SERVICE_SHORTCUTS = 20;
    static final int SERVICE_LAUNCHER = 22;
    static final int TX_ADD_SERVICE = 1;

    static final int TX_TOGGLE_WIDGET = 1;
    static final int TX_REGISTER_HOME_LISTENER = 8;
    static final int TX_UNREGISTER_HOME_LISTENER = 9;
    static final int TX_REGISTER_WIDGET_LISTENER = 12;
    static final int TX_UNREGISTER_WIDGET_LISTENER = 13;
    static final int TX_REGISTER_PAGE_LISTENER = 14;
    static final int TX_UNREGISTER_PAGE_LISTENER = 15;
    static final int TX_IS_WIDGETS_SHOWING = 20;
    static final int TX_OPEN_APPLETS_WITH_DISPLAY = 21;
    static final int TX_GET_SHORTCUTS = 1;

    private final Context context;
    private final HandlerThread thread = new HandlerThread("AtlasOneOsLauncher");
    private Handler worker;
    private volatile boolean bound;
    private volatile IBinder manager;

    private volatile boolean homeVisible;
    private volatile boolean widgetsVisible = true;
    private volatile int currentPage;

    private final CopyOnWriteArrayList<ListenerEntry> homeListeners = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<ListenerEntry> widgetListeners = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<ListenerEntry> pageListeners = new CopyOnWriteArrayList<>();

    private static final class ListenerEntry {
        final IBinder binder;
        final IBinder.DeathRecipient death;

        ListenerEntry(IBinder binder, IBinder.DeathRecipient death) {
            this.binder = binder;
            this.death = death;
        }
    }

    private final Binder shortcutsBinder = new Binder() {
        {
            attachInterface(null, SHORTCUTS_SERVICE);
        }

        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code == TX_GET_SHORTCUTS) {
                data.enforceInterface(SHORTCUTS_SERVICE);
                LauncherTrace.transaction(SERVICE_SHORTCUTS, code);
                data.readString();
                if (reply != null) {
                    reply.writeNoException();
                    reply.writeInt(0);
                }
                return true;
            }
            return super.onTransact(code, data, reply, flags);
        }
    };

    private final Binder launcherBinder = new Binder() {
        {
            attachInterface(null, LAUNCHER_SERVICE);
        }

        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code < TX_TOGGLE_WIDGET || code > TX_OPEN_APPLETS_WITH_DISPLAY) {
                return super.onTransact(code, data, reply, flags);
            }
            data.enforceInterface(LAUNCHER_SERVICE);
            LauncherTrace.transaction(SERVICE_LAUNCHER, code);
            switch (code) {
                case TX_REGISTER_HOME_LISTENER:
                    IBinder homeListener = data.readStrongBinder();
                    registerListener(homeListeners, homeListener);
                    postNotifySingle(homeListeners, homeListener, HOME_LISTENER, homeVisible ? 1 : 0);
                    break;
                case TX_UNREGISTER_HOME_LISTENER:
                    unregisterListener(homeListeners, data.readStrongBinder());
                    break;
                case TX_REGISTER_WIDGET_LISTENER: {
                    IBinder listener = data.readStrongBinder();
                    registerListener(widgetListeners, listener);
                    postNotifySingle(widgetListeners, listener, WIDGET_LISTENER, widgetsVisible ? 1 : 0);
                    break;
                }
                case TX_UNREGISTER_WIDGET_LISTENER:
                    unregisterListener(widgetListeners, data.readStrongBinder());
                    break;
                case TX_REGISTER_PAGE_LISTENER: {
                    IBinder listener = data.readStrongBinder();
                    registerListener(pageListeners, listener);
                    postNotifySingle(pageListeners, listener, PAGE_LISTENER, currentPage);
                    break;
                }
                case TX_UNREGISTER_PAGE_LISTENER:
                    unregisterListener(pageListeners, data.readStrongBinder());
                    break;
                case TX_IS_WIDGETS_SHOWING: {
                    boolean isPsd = data.readInt() != 0;
                    if (reply != null) {
                        reply.writeNoException();
                        reply.writeInt(isWidgetsShowing(isPsd) ? 1 : 0);
                    }
                    return true;
                }
                default:
                    // Remaining OneOS launcher methods (map/weather widget hooks, applets, search, etc.)
                    // have void return types and no AtlasLauncher counterpart.
                    break;
            }
            if (reply != null) {
                reply.writeNoException();
            }
            return true;
        }
    };

    OneOsLauncherService(Context context) {
        this.context = context.getApplicationContext();
    }

    void start() {
        if (bound) return;
        try {
            bound = context.bindService(
                    new Intent().setClassName(API_PACKAGE, API_SERVICE),
                    this, Context.BIND_AUTO_CREATE);
            LauncherTrace.event("OneOS bind=" + bound);
            if (!bound) return;
            if (worker != null) return;
            thread.start();
            worker = new Handler(thread.getLooper());
        } catch (RuntimeException e) {
            bound = false;
            Log.w(TAG, "OneOS API service unavailable", e);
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
        try {
            if (bound) context.unbindService(this);
        } catch (RuntimeException ignored) {
        }
        bound = false;
        manager = null;
        worker.post(() -> {
            clearListeners(homeListeners);
            clearListeners(widgetListeners);
            clearListeners(pageListeners);
            thread.quitSafely();
        });
    }

    void setState(boolean home, boolean widgets, int page) {
        setHomeVisible(home);
        setWidgetsVisible(widgets);
        setCurrentPage(page);
    }

    void setHomeVisible(boolean visible) {
        if (homeVisible == visible) return;
        homeVisible = visible;
        postNotifyAll(homeListeners, HOME_LISTENER, visible ? 1 : 0);
    }

    void setWidgetsVisible(boolean visible) {
        if (widgetsVisible == visible) return;
        widgetsVisible = visible;
        postNotifyAll(widgetListeners, WIDGET_LISTENER, visible ? 1 : 0);
    }

    void setCurrentPage(int page) {
        if (currentPage == page) return;
        currentPage = page;
        postNotifyAll(pageListeners, PAGE_LISTENER, page);
    }

    boolean isWidgetsShowing(boolean isPsd) {
        return isWidgetsShowing(isPsd, homeVisible, widgetsVisible);
    }

    static boolean isWidgetsShowing(boolean isPsd, boolean homeVisible, boolean widgetsVisible) {
        return !isPsd && homeVisible && widgetsVisible;
    }

    @Override
    public void onServiceConnected(ComponentName name, IBinder service) {
        Handler h = worker;
        if (!bound || h == null || service == null) return;
        manager = service;
        h.post(() -> {
            if (!bound || manager != service) return;
            addService(service, SERVICE_LAUNCHER, launcherBinder);
            addService(service, SERVICE_SHORTCUTS, shortcutsBinder);
        });
    }

    @Override
    public void onServiceDisconnected(ComponentName name) {
        manager = null;
        // ServiceConnection stays bound; Android calls onServiceConnected again if OneOSApiService restarts.
    }

    void onWake() {
        if (!bound) start();
        if (!bound || worker == null) return;
        worker.post(() -> {
            IBinder service = manager;
            if (!bound || service == null) {
                LauncherTrace.event("wake OneOS manager disconnected");
                return;
            }
            if (OneOsRegistry.missing(service, SERVICE_LAUNCHER, launcherBinder)) {
                addService(service, SERVICE_LAUNCHER, launcherBinder);
            }
            if (OneOsRegistry.missing(service, SERVICE_SHORTCUTS, shortcutsBinder)) {
                addService(service, SERVICE_SHORTCUTS, shortcutsBinder);
            }
        });
        postNotifyAll(homeListeners, HOME_LISTENER, homeVisible ? 1 : 0);
        postNotifyAll(pageListeners, PAGE_LISTENER, currentPage);
        postNotifyAll(widgetListeners, WIDGET_LISTENER, widgetsVisible ? 1 : 0);
    }

    private static void addService(IBinder manager, int type, IBinder binder) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(SERVICE_MANAGER);
            data.writeInt(type);
            data.writeStrongBinder(binder);
            if (manager.transact(TX_ADD_SERVICE, data, reply, 0)) {
                reply.readException();
                LauncherTrace.event("addService returned " + type);
            } else {
                LauncherTrace.event("addService rejected " + type);
            }
        } catch (RemoteException | RuntimeException e) {
            LauncherTrace.event("addService failed " + type + " " + e.getClass().getSimpleName());
            Log.w(TAG, "Cannot register OneOS service " + type, e);
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    private void registerListener(CopyOnWriteArrayList<ListenerEntry> list, IBinder binder) {
        if (binder == null) return;
        for (ListenerEntry existing : list) {
            if (existing.binder.equals(binder)) return;
        }
        IBinder.DeathRecipient death = () -> removeEntry(list, binder, false);
        try {
            binder.linkToDeath(death, 0);
        } catch (RemoteException e) {
            return;
        } catch (RuntimeException ignored) {
        }
        list.add(new ListenerEntry(binder, death));
    }

    private void unregisterListener(CopyOnWriteArrayList<ListenerEntry> list, IBinder binder) {
        if (binder == null) return;
        removeEntry(list, binder, true);
    }

    private static void removeEntry(CopyOnWriteArrayList<ListenerEntry> list, IBinder binder, boolean unlink) {
        for (ListenerEntry entry : list) {
            if (!entry.binder.equals(binder)) continue;
            list.remove(entry);
            if (unlink) {
                try {
                    entry.binder.unlinkToDeath(entry.death, 0);
                } catch (RuntimeException ignored) {
                }
            }
            return;
        }
    }

    private static void clearListeners(CopyOnWriteArrayList<ListenerEntry> list) {
        for (ListenerEntry entry : list) {
            try {
                entry.binder.unlinkToDeath(entry.death, 0);
            } catch (RuntimeException ignored) {
            }
        }
        list.clear();
    }

    private void postNotifySingle(CopyOnWriteArrayList<ListenerEntry> list, IBinder binder,
            String descriptor, int value) {
        Handler h = worker;
        if (!bound || h == null || binder == null) return;
        h.post(() -> {
            if (!bound) return;
            if (!sendInt(binder, descriptor, value)) {
                removeEntry(list, binder, true);
            }
        });
    }

    private void postNotifyAll(CopyOnWriteArrayList<ListenerEntry> list, String descriptor, int value) {
        Handler h = worker;
        if (!bound || h == null || list.isEmpty()) return;
        h.post(() -> {
            if (!bound) return;
            for (ListenerEntry entry : list) {
                if (!sendInt(entry.binder, descriptor, value)) {
                    removeEntry(list, entry.binder, true);
                }
            }
        });
    }

    private static boolean sendInt(IBinder target, String descriptor, int value) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(descriptor);
            data.writeInt(value);
            if (target.transact(1, data, reply, 0)) {
                reply.readException();
            }
            return true;
        } catch (RemoteException e) {
            return false;
        } catch (RuntimeException e) {
            Log.w(TAG, "OneOS launcher listener callback failed", e);
            return true;
        } finally {
            data.recycle();
            reply.recycle();
        }
    }
}
