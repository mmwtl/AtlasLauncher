package com.ecarx.systemui.plugin;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.util.Log;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.IntConsumer;

/** One subscription per enabled hotspot. A missing list is distinct from an empty list. */
final class HotspotClients {
    static final int UNKNOWN = -1;
    // Serialize binder calls off the SystemUI thread, including rapid off/on transitions.
    private static final Executor WORKER = Executors.newSingleThreadExecutor();
    private final Handler handler;
    private final IntConsumer update;
    private Object source;
    private volatile Object listener;
    private volatile boolean stopped;
    private Method unregister;

    HotspotClients(Handler handler, IntConsumer update) {
        this.handler = handler;
        this.update = update;
    }

    void start(Context context) {
        WORKER.execute(() -> subscribe(context));
    }

    private void subscribe(Context context) {
        if (stopped) return;
        try {
            Class<?> api = Class.forName("com.ecarx.xui.adaptapi.wifiap.WifiAp");
            Object ap = api.getMethod("create", Context.class).invoke(null, context);
            if (ap != null && Boolean.TRUE.equals(ap.getClass().getMethod("isWifiApEnabled").invoke(ap))) {
                Class<?> callback = Class.forName("com.ecarx.xui.adaptapi.wifiap.IWifiApClientCallback");
                source = ap;
                listener = callbackFor(callback);
                unregister = api.getMethod("unsetWifiApClientCallback", callback);
                if (Boolean.TRUE.equals(api.getMethod("setWifiApClientCallback", callback).invoke(ap, listener))) {
                    publish(listener, api.getMethod("getWifiApClients").invoke(ap));
                    return;
                }
                unsubscribe();
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            unsubscribe();
        }
        try {
            // Android 11 SystemUI can observe SoftAP even on builds without the TCAM adapter.
            Class<?> callback = Class.forName("android.net.wifi.WifiManager$SoftApCallback");
            source = context.getSystemService(WifiManager.class);
            listener = callbackFor(callback);
            unregister = WifiManager.class.getMethod("unregisterSoftApCallback", callback);
            WifiManager.class.getMethod("registerSoftApCallback", Executor.class, callback)
                    .invoke(source, (Executor) handler::post, listener);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            unsubscribe();
            Log.d(SystemActions.TAG, "Hotspot client count unavailable", e);
        }
    }

    private Object callbackFor(Class<?> type) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                case "toString": return "AtlasHotspotClients";
                case "onWifiApClientChanged":
                case "onConnectedClientsChanged":
                    publish(proxy, args[args.length - 1]);
                    break;
            }
            return null;
        });
    }

    private void publish(Object callback, Object clients) {
        int count = clients instanceof List ? ((List<?>) clients).size() : UNKNOWN;
        handler.post(() -> {
            if (!stopped && listener == callback) update.accept(count);
        });
    }

    void stop() {
        stopped = true;
        WORKER.execute(this::unsubscribe);
    }

    private void unsubscribe() {
        Object old = listener;
        listener = null;
        try {
            if (unregister != null && old != null) unregister.invoke(source, old);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Log.d(SystemActions.TAG, "Hotspot client callback removal failed", e);
        }
        unregister = null;
        source = null;
    }
}
