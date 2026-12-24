package com.ecarx.systemui.plugin;

import com.mmwtl.bars.BarOptions;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Map;

import java.lang.reflect.Method;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Keep storage and car service calls off the SystemUI thread. */
final class AccessoryStatus {
    interface Preview {
        String[] vehicleReadings();
    }

    // ECarX IWpc
    private static final int WORK_MODE = 637600000;
    private static final int AUTO = 637600001;
    private static final int CHARGE_STATES = 637665536;
    private static final int CHARGING = 637665539;
    private static final int FAST_CHARGING = 637665568;

    private final Context context;
    private final ImageView wpc;
    private final ValueAnimator animation = ValueAnimator.ofInt(0, 101);
    private BarIcons.Kind current;
    private final View usb;
    private final Handler main = new Handler(Looper.getMainLooper());
    private ScheduledExecutorService worker;
    private boolean showWpc;
    private boolean showUsb;

    private final TextView[] indicators = new TextView[BarOptions.VEHICLE.length];
    private final LinearLayout temperatures;
    private final LinearLayout heating;
    private final GradientDrawable heatBackground = new GradientDrawable();
    private int enabled;
    private int glass;

    AccessoryStatus(Context context, ImageView wpc, View usb, Map<String, View> elements) {
        temperatures = group(wpc.getContext());
        heating = group(wpc.getContext());
        elements.put(BarOptions.TEMPERATURE, temperatures);
        elements.put(BarOptions.HEATING, heating);
        BarIcons.Kind[] kinds = {BarIcons.Kind.OUTSIDE, BarIcons.Kind.CABIN, BarIcons.Kind.FRONT_AIR,
                BarIcons.Kind.WINDSHIELD, BarIcons.Kind.REAR_HEAT, BarIcons.Kind.WHEEL,
                BarIcons.Kind.DRIVER_HEAT, BarIcons.Kind.PASSENGER_HEAT};
        for (int i = 0; i < indicators.length; i++) {
            TextView label = new TextView(wpc.getContext());
            label.setSingleLine();
            label.setGravity(android.view.Gravity.CENTER);
            label.setLayoutParams(new LinearLayout.LayoutParams(-2, -2));
            label.setCompoundDrawables(BarIcons.of(kinds[i], android.graphics.Color.WHITE), null, null, null);
            label.setVisibility(View.GONE);
            indicators[i] = label;
            (i < 2 ? temperatures : heating).addView(label);
        }
        this.context = context;
        this.wpc = wpc;
        this.usb = usb;
        // OneOS loops 101 frames at 25 fps. The fill is illustrative, not battery telemetry.
        animation.setDuration(4040);
        animation.setInterpolator(new LinearInterpolator());
        animation.setRepeatCount(ValueAnimator.INFINITE);
        animation.addUpdateListener(a -> wpc.setImageLevel((int) a.getAnimatedValue()));
    }

    private static LinearLayout group(Context context) {
        LinearLayout row = new LinearLayout(context);
        row.setLayoutParams(new LinearLayout.LayoutParams(-2, -2));
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBaselineAligned(false);
        row.setVisibility(View.GONE);
        return row;
    }

    void resize(int size, float textSp) {
        heatBackground.setCornerRadius(size * .45f);
        for (TextView label : indicators) {
            boolean temperature = label.getParent() == temperatures;
            int gap = Math.round(size * (temperature ? .10f : .03f));
            label.setPadding(gap, 0, gap, 0);
            label.setCompoundDrawablePadding(temperature ? gap : 0);
            label.setTextSize(temperature ? textSp : textSp * .84f);
            android.graphics.drawable.Drawable icon = label.getCompoundDrawables()[0];
            icon.setBounds(0, 0, size, size);
            label.setCompoundDrawables(icon, null, null, null);
        }
    }

    void tint(int primary, int heat) {
        heatBackground.setColor((heat & 0x00FFFFFF) | 0x26000000);
        for (int i = 0; i < indicators.length; i++) {
            int color = i < 2 ? primary : heat;
            indicators[i].setTextColor(color);
            ((BarIcons.IconDrawable) indicators[i].getCompoundDrawables()[0]).setIconColor(color);
        }
    }

    void update(BarConfig config) {
        boolean background = config != null && config.options.getBoolean(BarOptions.HEAT_BACKGROUND);
        heating.setBackground(background ? heatBackground : null);
        int inset = background ? Math.round(6 * heating.getResources().getDisplayMetrics().density) : 0;
        heating.setPadding(inset, inset / 2, inset, inset / 2);
        boolean charge = config != null && config.topWpc;
        boolean storage = config != null && config.topUsb;
        int mask = 0;
        if (config != null) {
            for (int i = 0; i < indicators.length; i++) {
                if (config.options.getBoolean(BarOptions.vehicle(BarOptions.VEHICLE[i]))) mask |= 1 << i;
            }
        }
        int model = config == null ? 0 : config.options.getInt(BarOptions.GLASS);
        if (showWpc == charge && showUsb == storage && enabled == mask && glass == model) return;
        enabled = mask;
        glass = model;
        temperatures.setVisibility(View.GONE);
        heating.setVisibility(View.GONE);
        final int requested = mask;
        String[] preview = wpc.getContext() instanceof Preview host ? host.vehicleReadings() : null;
        showWpc = charge;
        showUsb = storage;
        if (worker != null) worker.shutdownNow();
        worker = null;
        if (!charge) showCharge(null);
        if (!storage) usb.setVisibility(View.GONE);
        if (!charge && !storage && requested == 0) return;

        ScheduledExecutorService active = Executors.newSingleThreadScheduledExecutor();
        worker = active;
        active.scheduleWithFixedDelay(new Runnable() {
            private final VehicleIndicators vehicle = new VehicleIndicators(context, model);
            private Object functions;
            private Method read;
            private boolean unavailable;

            @Override
            public void run() {
                boolean mounted = storage && hasStorage();
                BarIcons.Kind charging = charge ? readCharge() : null;
                String[] readings = requested == 0 ? null : preview != null ? preview : vehicle.read(requested);
                main.post(() -> {
                    if (worker != active) return;
                    usb.setVisibility(mounted ? View.VISIBLE : View.GONE);
                    showCharge(charging);
                    if (readings != null) {
                        boolean hasTemperature = false;
                        boolean hasHeat = false;
                        for (int i = 0; i < indicators.length; i++) {
                            TextView label = indicators[i];
                            String value = (requested & (1 << i)) != 0 ? readings[i] : null;
                            label.setVisibility(value == null ? View.GONE : View.VISIBLE);
                            if (value == null) continue;
                            if (i < 2) hasTemperature = true;
                            else hasHeat = true;
                            if (value.contentEquals(label.getText()) && label.getContentDescription() != null) continue;
                            label.setText(value);
                            label.setContentDescription(BarOptions.LABELS[i] + " " + value);
                        }
                        temperatures.setVisibility(hasTemperature ? View.VISIBLE : View.GONE);
                        heating.setVisibility(hasHeat ? View.VISIBLE : View.GONE);
                    }
                });
            }

            private BarIcons.Kind readCharge() {
                if (unavailable) return null;
                try {
                    if (functions == null) {
                        Object car = Class.forName("com.ecarx.xui.adaptapi.car.Car")
                                .getMethod("create", Context.class).invoke(null, context);
                        if (car == null) return null;
                        functions = Class.forName("com.ecarx.xui.adaptapi.car.ICar")
                                .getMethod("getICarFunction").invoke(car);
                        // G636 registers WPC in the global area. Explicit zone 0 is unsupported.
                        read = Class.forName("com.ecarx.xui.adaptapi.car.base.ICarFunction")
                                .getMethod("getFunctionValue", int.class);
                    }
                    if (functions == null || (int) read.invoke(functions, WORK_MODE) != AUTO) return null;
                    int state = (int) read.invoke(functions, CHARGE_STATES);
                    return chargeIcon(state);
                } catch (ClassNotFoundException | NoSuchMethodException | LinkageError e) {
                    unavailable = true;
                } catch (ReflectiveOperationException | RuntimeException e) {
                    functions = null;
                }
                return null;
            }
        }, 0, 3, TimeUnit.SECONDS);
    }

    static BarIcons.Kind chargeIcon(int state) {
        switch (state) {
            case CHARGING: return BarIcons.Kind.WPC;
            case FAST_CHARGING: return BarIcons.Kind.WPC_FAST;
            case 637665540: return BarIcons.Kind.WPC_FULL;
            case 637665541: // Error
            case 637665542: // Overheat
            case 637665543: // Overpower
            case 637665544: // Foreign object
            case 637665552: // Overvoltage
                return BarIcons.Kind.WPC_ERROR;
            default: return null;
        }
    }

    private void showCharge(BarIcons.Kind kind) {
        if (current == kind) return;
        current = kind;
        animation.cancel();
        if (kind == null) {
            wpc.setVisibility(View.GONE);
            return;
        }
        ((BarIcons.IconDrawable) wpc.getDrawable()).setKind(kind);
        String label;
        switch (kind) {
            case WPC_FAST: label = "Быстрая беспроводная зарядка"; break;
            case WPC_FULL: label = "Телефон полностью заряжен"; break;
            case WPC_ERROR: label = "Ошибка беспроводной зарядки"; break;
            default: label = "Беспроводная зарядка";
        }
        wpc.setContentDescription(label);
        wpc.setVisibility(View.VISIBLE);
        if (kind == BarIcons.Kind.WPC || kind == BarIcons.Kind.WPC_FAST) animation.start();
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
