package com.ecarx.systemui.plugin;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Lightweight ECarX {@code ICarFunction} bridge for reading and stepping dual-zone HVAC
 * temperature from the custom bottom navigation bar without blocking SystemUI's main thread.
 */
final class HvacControl {
    static final int FUNC_TEMPERATURE = 268828928;
    static final int AREA_DRIVER = 1;
    static final int AREA_PASSENGER = 4;
    static final float TEMP_MIN = 16.0f;
    static final float TEMP_MAX = 28.0f;
    static final float TEMP_STEP = 0.5f;

    private static final String CAR_CLASS = "com.ecarx.xui.adaptapi.car.Car";
    private static final String CAR_INTERFACE = "com.ecarx.xui.adaptapi.car.ICar";
    private static final String FUNCTION_INTERFACE = "com.ecarx.xui.adaptapi.car.base.ICarFunction";

    interface Listener {
        void onTemperaturesChanged(float driverTemp, float passengerTemp);
    }

    private final Context appContext;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "AtlasHvacControl");
        t.setDaemon(true);
        return t;
    });

    private volatile Listener listener;
    private volatile float driverTemp = Float.NaN;
    private volatile float passengerTemp = Float.NaN;
    private volatile boolean apiChecked;
    private volatile boolean apiAvailable;
    private volatile boolean demoFallback;

    // Accessed only on worker thread
    private Method createMethod;
    private Method getFunctionsMethod;
    private Method getFloatMethod;
    private Method setFloatMethod;
    private Object carInstance;
    private Object functionsInstance;

    HvacControl(Context context) {
        Context app = context != null ? context.getApplicationContext() : null;
        this.appContext = app != null ? app : context;
    }

    void setListener(Listener listener) {
        this.listener = listener;
        notifyListener();
    }

    float getDriverTemp() {
        return driverTemp;
    }

    float getPassengerTemp() {
        return passengerTemp;
    }

    void enableDemoFallback() {
        this.demoFallback = true;
        if (!isValidTemp(driverTemp)) driverTemp = 22.0f;
        if (!isValidTemp(passengerTemp)) passengerTemp = 21.5f;
        notifyListener();
    }

    void refreshAsync() {
        worker.execute(() -> {
            if (!ensureConnected()) {
                if (demoFallback) {
                    if (!isValidTemp(driverTemp)) driverTemp = 22.0f;
                    if (!isValidTemp(passengerTemp)) passengerTemp = 21.5f;
                    notifyListener();
                }
                return;
            }
            float d = readTempLocked(AREA_DRIVER);
            float p = readTempLocked(AREA_PASSENGER);
            boolean changed = false;
            if (isValidTemp(d) && d != driverTemp) {
                driverTemp = d;
                changed = true;
            }
            if (isValidTemp(p) && p != passengerTemp) {
                passengerTemp = p;
                changed = true;
            }
            if (changed) {
                notifyListener();
            }
        });
    }

    void stepTemperature(int area, float delta) {
        float current = (area == AREA_PASSENGER) ? passengerTemp : driverTemp;
        if (isValidTemp(current)) {
            float optimistic = clampTemp(current + delta);
            if (area == AREA_PASSENGER) passengerTemp = optimistic;
            else driverTemp = optimistic;
            notifyListener();
        }
        worker.execute(() -> {
            if (!ensureConnected()) {
                if (demoFallback && !isValidTemp(current)) {
                    float init = clampTemp((area == AREA_PASSENGER ? 21.5f : 22.0f) + delta);
                    if (area == AREA_PASSENGER) passengerTemp = init;
                    else driverTemp = init;
                    notifyListener();
                }
                return;
            }
            float base = (area == AREA_PASSENGER) ? passengerTemp : driverTemp;
            if (!isValidTemp(base)) {
                float read = readTempLocked(area);
                if (!isValidTemp(read)) return;
                base = clampTemp(read + delta);
            }
            float target = clampTemp(base);
            writeTempLocked(area, target);
            if (area == AREA_PASSENGER) passengerTemp = target;
            else driverTemp = target;
            notifyListener();
        });
    }

    private boolean ensureConnected() {
        if (appContext == null) return false;
        if (!apiChecked) {
            apiChecked = true;
            try {
                createMethod = Class.forName(CAR_CLASS).getMethod("create", Context.class);
                getFunctionsMethod = Class.forName(CAR_INTERFACE).getMethod("getICarFunction");
                Class<?> fnClass = Class.forName(FUNCTION_INTERFACE);
                getFloatMethod = fnClass.getMethod("getCustomizeFunctionValue", int.class, int.class);
                setFloatMethod = fnClass.getMethod("setCustomizeFunctionValue", int.class, int.class, float.class);
                apiAvailable = true;
            } catch (Throwable t) {
                apiAvailable = false;
                Log.w(SystemActions.TAG, "ECarX HVAC API unavailable: " + t.getMessage());
            }
        }
        if (!apiAvailable) return false;
        try {
            if (carInstance == null) {
                carInstance = createMethod.invoke(null, appContext);
            }
            if (functionsInstance == null && carInstance != null) {
                functionsInstance = getFunctionsMethod.invoke(carInstance);
            }
            return functionsInstance != null;
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "ECarX HVAC connect failed: " + t.getMessage());
            return false;
        }
    }

    private float readTempLocked(int area) {
        try {
            Object val = getFloatMethod.invoke(functionsInstance, FUNC_TEMPERATURE, area);
            if (val instanceof Float) {
                return (Float) val;
            }
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "ECarX read temperature failed (area=" + area + "): " + t.getMessage());
        }
        return Float.NaN;
    }

    private void writeTempLocked(int area, float value) {
        try {
            setFloatMethod.invoke(functionsInstance, FUNC_TEMPERATURE, area, value);
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "ECarX write temperature failed (area=" + area + ", val=" + value + "): "
                    + t.getMessage());
        }
    }

    private void notifyListener() {
        Listener l = listener;
        if (l == null) return;
        float d = driverTemp;
        float p = passengerTemp;
        main.post(() -> {
            try {
                l.onTemperaturesChanged(d, p);
            } catch (Throwable ignored) {
            }
        });
    }

    static boolean isValidTemp(float temp) {
        return !Float.isNaN(temp) && temp >= 10f && temp <= 40f;
    }

    static float clampTemp(float temp) {
        float rounded = Math.round(temp / TEMP_STEP) * TEMP_STEP;
        return Math.max(TEMP_MIN, Math.min(TEMP_MAX, rounded));
    }

    static String formatTemp(float temp) {
        if (!isValidTemp(temp)) return "--°";
        return String.format(Locale.ROOT, "%.1f°", temp);
    }
}
