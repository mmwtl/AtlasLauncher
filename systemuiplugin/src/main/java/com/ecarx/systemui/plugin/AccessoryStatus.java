package com.ecarx.systemui.plugin;

import android.content.Context;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.view.View;

import java.lang.reflect.Method;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Keep storage and car service calls off the SystemUI thread. */
final class AccessoryStatus {
    // ECarX IWpc
    private static final int CHARGE_STATES = 637665536;
    private static final int CHARGING = 637665539;
    private static final int FAST_CHARGING = 637665568;

    private final Context context;
    private final View wpc;
    private final View usb;
    private final Handler main = new Handler(Looper.getMainLooper());
    private ScheduledExecutorService worker;
    private boolean showWpc;
    private boolean showUsb;

    AccessoryStatus(Context context, View wpc, View usb) {
        this.context = context;
        this.wpc = wpc;
        this.usb = usb;
    }

    void update(boolean charge, boolean storage) {
        if (showWpc == charge && showUsb == storage) return;
        showWpc = charge;
        showUsb = storage;
        if (worker != null) worker.shutdownNow();
        worker = null;
        if (!charge) wpc.setVisibility(View.GONE);
        if (!storage) usb.setVisibility(View.GONE);
        if (!charge && !storage) return;

        ScheduledExecutorService active = Executors.newSingleThreadScheduledExecutor();
        worker = active;
        active.scheduleWithFixedDelay(new Runnable() {
            private Object functions;
            private Method read;
            private boolean unavailable;

            @Override
            public void run() {
                boolean mounted = storage && hasStorage();
                boolean charging = charge && isCharging();
                main.post(() -> {
                    if (worker != active) return;
                    usb.setVisibility(mounted ? View.VISIBLE : View.GONE);
                    wpc.setVisibility(charging ? View.VISIBLE : View.GONE);
                });
            }

            private boolean isCharging() {
                if (unavailable) return false;
                try {
                    if (functions == null) {
                        Object car = Class.forName("com.ecarx.xui.adaptapi.car.Car")
                                .getMethod("create", Context.class).invoke(null, context);
                        if (car == null) return false;
                        functions = Class.forName("com.ecarx.xui.adaptapi.car.ICar")
                                .getMethod("getICarFunction").invoke(car);
                        read = Class.forName("com.ecarx.xui.adaptapi.car.base.ICarFunction")
                                .getMethod("getFunctionValue", int.class, int.class);
                    }
                    if (functions == null) return false;
                    int state = (int) read.invoke(functions, CHARGE_STATES, 0);
                    return state == CHARGING || state == FAST_CHARGING;
                } catch (ClassNotFoundException | NoSuchMethodException | LinkageError e) {
                    unavailable = true;
                } catch (ReflectiveOperationException | RuntimeException e) {
                    functions = null;
                }
                return false;
            }
        }, 0, 3, TimeUnit.SECONDS);
    }

    private boolean hasStorage() {
        try {
            StorageManager manager = context.getSystemService(StorageManager.class);
            if (manager == null) return false;
            for (StorageVolume volume : manager.getStorageVolumes()) {
                if (!volume.isRemovable() || volume.isEmulated()) continue;
                String state = volume.getState();
                if (Environment.MEDIA_MOUNTED.equals(state)
                        || Environment.MEDIA_MOUNTED_READ_ONLY.equals(state)) return true;
            }
        } catch (RuntimeException ignored) {
            // Storage service may be unavailable during startup.
        }
        return false;
    }
}
