package com.ecarx.systemui.plugin;

import android.content.Context;

import java.lang.reflect.Method;

/** Read-only ECarX properties, polled by AccessoryStatus off the UI thread. */
final class VehicleIndicators {
    private static final int[] WINDSHIELD = {269027328, 269753088, 269755136, 268697856};
    private static final int SEAT_HEATING = 268763648;
    private static final int[] SEAT_AREAS = {HvacControl.AREA_DRIVER, HvacControl.AREA_PASSENGER,
            HvacControl.AREA_REAR_LEFT, HvacControl.AREA_REAR_RIGHT};
    private final int[] ids = {1051392, 1051648, 268698112, 0, 268698368, 269025536,
            SEAT_HEATING, SEAT_HEATING, SEAT_HEATING, SEAT_HEATING};
    private final Context context;
    private Object car;
    private Object sensors;
    private Object functions;
    private Method sensorValue;
    private Method state;
    private boolean unavailable;

    VehicleIndicators(Context context, int model) {
        this.context = context;
        ids[3] = WINDSHIELD[model >= 0 && model < WINDSHIELD.length ? model : 0];
    }

    Double fuelPercent;

    private float sensor(Class<?> api, int id) throws ReflectiveOperationException {
        if (sensors == null) {
            sensorValue = Class.forName("com.ecarx.xui.adaptapi.car.sensor.ISensor")
                    .getMethod("getSensorLatestValue", int.class);
            sensors = api.getMethod("getSensorManager").invoke(car);
        }
        return sensors == null ? Float.NaN : ((Number) sensorValue.invoke(sensors, id)).floatValue();
    }

    String[] read(int mask, boolean tank) {
        fuelPercent = null;
        String[] result = new String[ids.length];
        if (unavailable) return result;
        try {
            if (car == null) {
                car = Class.forName("com.ecarx.xui.adaptapi.car.Car")
                        .getMethod("create", Context.class).invoke(null, context);
                if (car == null) return result;
            }
            Class<?> api = Class.forName("com.ecarx.xui.adaptapi.car.ICar");
            if (tank) {
                try {
                    float value = sensor(api, 4_211_968);
                    if (value >= 0 && value <= 100) fuelPercent = (double) value;
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    sensors = null;
                }
            }
            for (int i = 0; i < ids.length; i++) {
                if ((mask & (1 << i)) == 0) continue;
                try {
                    if (i < 2) {
                        float t = sensor(api, ids[i]);
                        if (t >= -60 && t <= 85) result[i] = Math.round(t) + "°";
                    } else {
                        if (functions == null) {
                            state = Class.forName("com.ecarx.xui.adaptapi.car.base.ICarFunction")
                                    .getMethod("getFunctionValue", int.class, int.class);
                            functions = api.getMethod("getICarFunction").invoke(car);
                        }
                        if (functions == null) continue;
                        int area = i >= 6 ? SEAT_AREAS[i - 6] : HvacControl.AREA_GLOBAL;
                        int value = (int) state.invoke(functions, ids[i], area);
                        if (i < 5 && value == 1) result[i] = "";
                        if (i >= 5 && value > ids[i] && value <= ids[i] + 3) result[i] = String.valueOf(value - ids[i]);
                    }
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    if (i < 2) sensors = null;
                    else functions = null;
                }
            }
        } catch (ClassNotFoundException | NoSuchMethodException | LinkageError missing) {
            unavailable = true;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            car = null;
        }
        return result;
    }
}
