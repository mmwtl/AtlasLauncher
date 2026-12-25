package com.ecarx.systemui.plugin;

import com.mmwtl.bars.BarOptions;
import com.mmwtl.atlaslauncher.FuelCalculator;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Bundle;
import android.util.TypedValue;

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
        double fuelPercent();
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
    private boolean pinWpc;
    private int wpcTint;
    private boolean showUsb;

    private final TextView[] indicators = new TextView[BarOptions.VEHICLE.length];
    private final BarIcons.IconDrawable[] icons = new BarIcons.IconDrawable[indicators.length];
    private final LinearLayout temperatures;
    private final LinearLayout fuel;
    private final TextView free;
    private final TextView remaining;
    private final android.animation.ArgbEvaluator backdropBlend = new android.animation.ArgbEvaluator();
    private int fuelTransparency;
    private int heatTransparency;
    private final GradientDrawable fuelBackground = new GradientDrawable();
    private final GradientDrawable fillBackground = new GradientDrawable();
    private final BarIcons.IconDrawable pump = BarIcons.of(BarIcons.Kind.FUEL, Color.WHITE);
    private boolean fuelByLevel;
    private boolean lightTheme;
    private int fuelPercent;
    private int fuelTint;
    private boolean showFuel;
    private float multiplier;
    private float offset;
    // Each column pairs a glass indicator with a cabin indicator, then the two rear seats.
    private static final int[] HEAT_TOP = {2, 3, 4, 8};
    private static final int[] HEAT_BOTTOM = {5, 6, 7, 9};
    private int activeHeat;
    private final HeatingDiagram diagram;
    private int diagramHeight;
    private boolean showDiagram;
    private final View topDivider;
    private final View bottomDivider;
    private final LinearLayout heating;
    private final LinearLayout topHeatRow;
    private final LinearLayout bottomHeatRow;
    private final GradientDrawable heatBackground = new GradientDrawable();
    private int enabled;
    private int glass;

    AccessoryStatus(Context context, ImageView wpc, View usb, Map<String, View> elements) {
        temperatures = group(wpc.getContext());
        heating = new LinearLayout(wpc.getContext()) {
            private float scale;

            // BarRow may narrow the group after measuring it. Keep the last seat and its level visible.
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                super.onMeasure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), heightSpec);
                int width = resolveSize(getMeasuredWidth(), widthSpec);
                int padding = getPaddingLeft() + getPaddingRight();
                scale = width < getMeasuredWidth()
                        ? Math.max(0, width - padding) / (float) Math.max(1, getMeasuredWidth() - padding) : 1f;
                setMeasuredDimension(width, getMeasuredHeight());
            }

            @Override protected void dispatchDraw(Canvas canvas) {
                int save = canvas.save();
                canvas.scale(scale, scale, getPaddingLeft(), getHeight() / 2f);
                super.dispatchDraw(canvas);
                canvas.restoreToCount(save);
            }
        };
        heating.setLayoutParams(new LinearLayout.LayoutParams(-2, -2));
        heating.setBaselineAligned(false);
        heating.setClipToPadding(false);
        heating.setVisibility(View.GONE);
        heating.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        topHeatRow = group(wpc.getContext());
        bottomHeatRow = group(wpc.getContext());
        heating.addView(topHeatRow);
        heating.addView(bottomHeatRow);
        diagram = new HeatingDiagram(wpc.getContext());
        diagram.setVisibility(View.GONE);
        heating.addView(diagram, new LinearLayout.LayoutParams(-2, -2));
        topDivider = rearDivider(wpc.getContext());
        bottomDivider = rearDivider(wpc.getContext());
        fuel = group(wpc.getContext());
        fuel.setOrientation(LinearLayout.VERTICAL);
        free = fuelRow();
        remaining = fuelRow();
        elements.put(BarOptions.FUEL, fuel);
        elements.put(BarOptions.TEMPERATURE, temperatures);
        elements.put(BarOptions.HEATING, heating);
        BarIcons.Kind[] kinds = {BarIcons.Kind.OUTSIDE, BarIcons.Kind.CABIN, BarIcons.Kind.FRONT_AIR,
                BarIcons.Kind.WINDSHIELD, BarIcons.Kind.REAR_HEAT, BarIcons.Kind.WHEEL,
                BarIcons.Kind.DRIVER_HEAT, BarIcons.Kind.PASSENGER_HEAT,
                BarIcons.Kind.REAR_LEFT_HEAT, BarIcons.Kind.REAR_RIGHT_HEAT};
        for (int i = 0; i < indicators.length; i++) {
            TextView label = new TextView(wpc.getContext());
            label.setSingleLine();
            label.setGravity(android.view.Gravity.CENTER);
            label.setLayoutParams(new LinearLayout.LayoutParams(-2, -2));
            icons[i] = BarIcons.of(kinds[i], Color.WHITE);
            label.setIncludeFontPadding(false);
            label.setCompoundDrawables(icons[i], null, null, null);
            label.setVisibility(View.GONE);
            indicators[i] = label;
            (i < 2 ? temperatures : topHeatRow).addView(label);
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

    private static View rearDivider(Context context) {
        View divider = new View(context);
        float density = context.getResources().getDisplayMetrics().density;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Math.max(1, Math.round(2 * density)), -1);
        lp.leftMargin = lp.rightMargin = Math.round(5 * density);
        divider.setLayoutParams(lp);
        return divider;
    }

    private TextView fuelRow() {
        TextView row = new TextView(fuel.getContext());
        row.setGravity(Gravity.CENTER);
        row.setIncludeFontPadding(false);
        row.setSingleLine();
        fuel.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return row;
    }

    void resize(int size, float textSp, int height, int single, int doubled,
                int pillPadV, int rounding, Bundle options) {
        boolean stacked = options.getBoolean(BarOptions.TEMP_STACK)
                && options.getBoolean(BarOptions.vehicle("ambient")) && options.getBoolean(BarOptions.vehicle("indoor"));
        boolean showIcons = options.getBoolean(BarOptions.TEMP_ICONS, true);
        temperatures.setOrientation(stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        temperatures.setGravity(Gravity.CENTER);
        boolean onlyRemaining = options.getBoolean(BarOptions.FUEL_ONLY);
        fuelTransparency = options.getInt(BarOptions.Backdrop.FUEL.transparency);
        heatTransparency = options.getInt(BarOptions.Backdrop.HEATING.transparency, 85);
        boolean backdrop = options.getBoolean(BarOptions.FUEL_BACKGROUND, true) && fuelTransparency < 100;
        int alpha = Math.round(255 * (100 - fuelTransparency) / 100f);
        fuelBackground.setAlpha(alpha);
        fillBackground.setAlpha(alpha);
        fuelByLevel = options.getInt(BarOptions.FUEL_COLOR) == 3;
        fuel.setBackground(backdrop ? fuelBackground : null);
        remaining.setBackground(backdrop ? fillBackground : null);
        int fuelHeight = backdrop ? (onlyRemaining ? single : doubled) : height;
        float radius = BarOptions.backdropRadius(fuelHeight, rounding);
        fuelBackground.setCornerRadius(radius);
        int rowHeight = onlyRemaining ? fuelHeight : fuelHeight / 2;
        int padV = backdrop ? (onlyRemaining ? pillPadV : pillPadV / 2) : 0;
        int pumpSize = Math.min(onlyRemaining ? size : Math.round(size * .7f), rowHeight - 2 * padV);
        pump.setBounds(0, 0, pumpSize, pumpSize);
        remaining.setCompoundDrawablePadding(size / 12);
        remaining.setCompoundDrawables(options.getBoolean(BarOptions.FUEL_ICON) ? pump : null, null, null, null);
        free.setVisibility(onlyRemaining ? View.GONE : View.VISIBLE);
        if (onlyRemaining) fillBackground.setCornerRadius(radius);
        else fillBackground.setCornerRadii(new float[]{0, 0, 0, 0, radius, radius, radius, radius});
        updateFuelDescription();
        float fuelSp = textSp * options.getInt(BarOptions.FUEL_TEXT, 100) / 100f;
        float temperatureSp = textSp * options.getInt(BarOptions.TEMP_TEXT, 100) / 100f;
        int pad = backdrop ? size / 3 : size / 12;
        for (TextView row : new TextView[]{free, remaining}) {
            row.getLayoutParams().height = backdrop
                    ? (row == free ? rowHeight : fuelHeight - (onlyRemaining ? 0 : rowHeight))
                    : LinearLayout.LayoutParams.WRAP_CONTENT;
            row.setPadding(pad, padV, pad, padV);
            row.setTextSize(fuelSp);
            fitRow(row, rowHeight - 2 * padV);
        }
        int layout = options.getInt(BarOptions.HEAT_LAYOUT, options.getBoolean(BarOptions.HEAT_STACK) ? 1 : 0);
        boolean heatStack = layout == 1;
        boolean oemHeat = options.getInt(BarOptions.HEAT_ICONS) == 1;
        showDiagram = layout == 2;
        diagram.setOemIcons(oemHeat);
        boolean background = options.getBoolean(BarOptions.HEAT_BACKGROUND) && heatTransparency < 100;
        if (heatStack != (heating.getOrientation() == LinearLayout.VERTICAL)) {
            heating.setOrientation(heatStack ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
            topHeatRow.removeAllViews();
            bottomHeatRow.removeAllViews();
            if (heatStack) {
                for (int index : HEAT_TOP) topHeatRow.addView(indicators[index]);
                for (int index : HEAT_BOTTOM) bottomHeatRow.addView(indicators[index]);
                topHeatRow.addView(topDivider, 3);
                bottomHeatRow.addView(bottomDivider, 3);
            } else {
                for (int i = 2; i < indicators.length; i++) topHeatRow.addView(indicators[i]);
            }
        }
        heating.setBackground(background ? heatBackground : null);
        int inset = background ? size / 3 : 0;
        int heatPad = background ? pillPadV : 0;
        heating.setPadding(inset, heatPad, inset, heatPad);
        int heatBlock = heatStack || showDiagram ? doubled : single;
        heating.getLayoutParams().height = background ? heatBlock : LinearLayout.LayoutParams.WRAP_CONTENT;
        int heatHeight = ((background ? heatBlock : height) - 2 * heatPad) / (heatStack ? 2 : 1);
        diagramHeight = Math.min(heatHeight, Math.round(size * (background ? 1.6f : 2.4f)));
        updateHeatVisibility();
        heatBackground.setCornerRadius(BarOptions.backdropRadius(heatBlock, rounding));
        int tempHeight = options.getBoolean(BarOptions.Backdrop.TEMP.enabled)
                && options.getInt(BarOptions.Backdrop.TEMP.transparency) < 100
                ? (stacked ? doubled : single) - 2 : height;
        for (int i = 0; i < indicators.length; i++) {
            TextView label = indicators[i];
            boolean temperature = label.getParent() == temperatures;
            int gap = Math.round(size * (temperature ? .10f : .03f));
            label.setPadding(gap, 0, gap, 0);
            label.setCompoundDrawablePadding(temperature ? gap : 0);
            label.setTextSize(temperature ? temperatureSp : textSp * .84f);
            int side = size;
            if (temperature) {
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) label.getLayoutParams();
                lp.width = stacked ? LinearLayout.LayoutParams.MATCH_PARENT : LinearLayout.LayoutParams.WRAP_CONTENT;
                label.setLayoutParams(lp);
                label.setGravity(stacked ? Gravity.END | Gravity.CENTER_VERTICAL : Gravity.CENTER);
                side = Math.min(stacked ? Math.round(size * .7f) : size, stacked ? tempHeight / 2 : tempHeight);
                fitRow(label, stacked ? tempHeight / 2 : tempHeight);
            } else {
                side = Math.min(side, heatHeight);
                fitRow(label, heatHeight);
                icons[i].setOemHeat(oemHeat);
            }
            icons[i].setBounds(0, 0, side, side);
            label.setCompoundDrawables(temperature && !showIcons ? null : icons[i], null, null, null);
        }
    }

    private void updateHeatVisibility() {
        heating.setVisibility(activeHeat != 0 ? View.VISIBLE : View.GONE);
        diagram.setVisibility(showDiagram ? View.VISIBLE : View.GONE);
        if (showDiagram) {
            topHeatRow.setVisibility(View.GONE);
            bottomHeatRow.setVisibility(View.GONE);
            diagram.update(activeHeat, diagramHeight, indicators, icons);
            return;
        }
        boolean stacked = heating.getOrientation() == LinearLayout.VERTICAL;
        boolean top = false;
        boolean bottom = false;
        for (int column = 0; column < HEAT_TOP.length; column++) {
            int a = HEAT_TOP[column];
            int b = HEAT_BOTTOM[column];
            boolean upper = (activeHeat & (1 << a)) != 0;
            boolean lower = (activeHeat & (1 << b)) != 0;
            top |= upper;
            bottom |= lower;
            int empty = stacked && (upper || lower) ? View.INVISIBLE : View.GONE;
            indicators[a].setVisibility(upper ? View.VISIBLE : empty);
            indicators[b].setVisibility(lower ? View.VISIBLE : empty);
        }
        topHeatRow.setVisibility(top || (!stacked && bottom) ? View.VISIBLE : View.GONE);
        bottomHeatRow.setVisibility(stacked && bottom ? View.VISIBLE : View.GONE);
        int divider = (activeHeat & ((1 << 8) | (1 << 9))) != 0 ? View.VISIBLE : View.GONE;
        topDivider.setVisibility(divider);
        bottomDivider.setVisibility(divider);
    }

    private void updateFuelDescription() {
        fuel.setContentDescription(free.getVisibility() == View.GONE
                ? "В баке " + remaining.getText()
                : "Свободно " + free.getText() + ", в баке " + remaining.getText());
    }

    static void fitRow(TextView row, int height) {
        if (row.getLineHeight() > height) {
            row.setTextSize(TypedValue.COMPLEX_UNIT_PX, row.getTextSize() * (height - 1) / row.getLineHeight());
        }
    }

    static int levelColor(int percent, boolean light) {
        if (percent > 40) return light ? 0xFF08773C : 0xFF62D992;
        if (percent >= 20) return light ? 0xFF896600 : 0xFFFFD54F;
        return light ? 0xFFBD2525 : 0xFFFF7373;
    }

    private void updateFuelTint() {
        boolean backdrop = remaining.getBackground() != null && fuelTransparency < 50;
        int color = fuelByLevel ? levelColor(fuelPercent, !backdrop && lightTheme) : fuelTint;
        fillBackground.setColor(color);
        int foreground = !backdrop ? color : Color.luminance(color) > .18f ? Color.BLACK : Color.WHITE;
        remaining.setTextColor(foreground);
        pump.setIconColor(foreground);
    }

    void tint(int primary, int heat, int fuelFill, int pillFill, boolean light, int chargingColor) {
        lightTheme = light;
        wpcTint = chargingColor;
        updateChargeTint();
        fuelTint = fuelFill;
        fuelBackground.setColor(pillFill);
        free.setTextColor(primary);
        updateFuelTint();
        diagram.tint(primary, heat);
        topDivider.setBackgroundColor((heat & 0xFFFFFF) | 0x99000000);
        bottomDivider.setBackgroundColor((heat & 0xFFFFFF) | 0x99000000);
        // Preserve the original tint at 85%, and keep the icons distinct on opaque backgrounds.
        int heatFill = (int) backdropBlend.evaluate(15f / Math.max(15, 100 - heatTransparency),
                light ? 0xFFCAD2DB : 0xFF404854, heat);
        heatBackground.setColor(BarConfig.background(heatFill, heatTransparency));
        for (int i = 0; i < indicators.length; i++) {
            int color = i < 2 ? primary : heat;
            indicators[i].setTextColor(color);
            icons[i].setIconColor(color);
        }
    }

    void update(BarConfig config) {
        boolean charge = config != null && config.topWpc;
        boolean pinned = charge && config.options.getBoolean(BarOptions.WPC_PIN);
        boolean storage = config != null && config.topUsb;
        int mask = 0;
        if (config != null) {
            for (int i = 0; i < indicators.length; i++) {
                if (config.options.getBoolean(BarOptions.vehicle(BarOptions.VEHICLE[i]))) mask |= 1 << i;
            }
        }
        int model = config == null ? 0 : config.options.getInt(BarOptions.GLASS);
        boolean tank = config != null && config.options.getBoolean(BarOptions.vehicle(BarOptions.FUEL));
        float mult = tank ? config.options.getFloat(BarOptions.FUEL_MULTIPLIER, FuelCalculator.DEFAULT_MULTIPLIER) : 0;
        float add = tank ? config.options.getFloat(BarOptions.FUEL_OFFSET, FuelCalculator.DEFAULT_OFFSET) : 0;
        if (showWpc == charge && pinWpc == pinned && showUsb == storage && enabled == mask && glass == model
                && showFuel == tank && multiplier == mult && offset == add) return;
        showFuel = tank;
        multiplier = mult;
        offset = add;
        fuel.setVisibility(View.GONE);
        enabled = mask;
        activeHeat = 0;
        glass = model;
        temperatures.setVisibility(View.GONE);
        heating.setVisibility(View.GONE);
        final int requested = mask;
        Preview host = wpc.getContext() instanceof Preview p ? p : null;
        String[] preview = host == null ? null : host.vehicleReadings();
        pinWpc = pinned;
        showWpc = charge;
        showUsb = storage;
        if (worker != null) worker.shutdownNow();
        worker = null;
        wpc.setOnClickListener(null);
        wpc.setEnabled(true);
        if (!charge) showCharge(null);
        if (!storage) usb.setVisibility(View.GONE);
        if (!charge && !storage && !tank && requested == 0) return;

        ScheduledExecutorService active = Executors.newSingleThreadScheduledExecutor();
        worker = active;
        class Poll implements Runnable {
            private final VehicleIndicators vehicle = new VehicleIndicators(context, model);
            private Object functions;
            private Method read;
            private boolean unavailable;

            @Override
            public void run() {
                boolean mounted = storage && hasStorage();
                BarIcons.Kind charging = charge ? readCharge() : null;
                String[] readings = preview;
                if (readings == null && (requested != 0 || tank)) readings = vehicle.read(requested, tank);
                Double percent = preview != null ? Double.valueOf(host.fuelPercent()) : vehicle.fuelPercent;
                FuelCalculator level = tank ? FuelCalculator.of(percent, mult, add) : null;
                String[] values = readings;
                main.post(() -> {
                    if (worker != active) return;
                    usb.setVisibility(mounted ? View.VISIBLE : View.GONE);
                    showCharge(pinned && charging == null ? BarIcons.Kind.WPC_IDLE : charging);
                    if (level != null && fuelPercent != level.percent) {
                        fuelPercent = level.percent;
                        updateFuelTint();
                    }
                    if (level != null && (!level.freeText().contentEquals(free.getText())
                            || !level.litersText().contentEquals(remaining.getText()))) {
                        free.setText(level.freeText());
                        remaining.setText(level.litersText());
                        updateFuelDescription();
                    }
                    fuel.setVisibility(level == null ? View.GONE : View.VISIBLE);
                    if (requested != 0) {
                        boolean hasTemperature = false;
                        int previousHeat = activeHeat;
                        boolean heatChanged = false;
                        activeHeat = 0;
                        for (int i = 0; i < indicators.length; i++) {
                            TextView label = indicators[i];
                            String value = (requested & (1 << i)) != 0 ? values[i] : null;
                            if (i < 2) label.setVisibility(value == null ? View.GONE : View.VISIBLE);
                            if (value == null) continue;
                            if (i < 2) hasTemperature = true;
                            else activeHeat |= 1 << i;
                            if (i >= 5) {
                                if (value.equals(icons[i].heatLevel())) continue;
                                icons[i].setHeatLevel(value);
                            } else {
                                if (value.contentEquals(label.getText()) && label.getContentDescription() != null) continue;
                                label.setText(value);
                            }
                            if (i >= 2) heatChanged = true;
                            label.setContentDescription(BarOptions.LABELS[i] + " " + value);
                        }
                        temperatures.setVisibility(hasTemperature ? View.VISIBLE : View.GONE);
                        if (heatChanged || activeHeat != previousHeat) updateHeatVisibility();
                    }
                });
            }

            private void toggleCharge() {
                Boolean confirmed;
                try {
                    confirmed = functions == null ? null : toggleWorkMode(functions, read);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    confirmed = null;
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
                BarIcons.Kind charging = readCharge();
                String message = BarOptions.chargingMessage(confirmed);
                main.post(() -> {
                    if (worker != active) return;
                    wpc.setEnabled(true);
                    showCharge(pinned && charging == null ? BarIcons.Kind.WPC_IDLE : charging);
                    SystemActions.toast(context, message);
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
                    if (functions == null) return null;
                    int mode = (int) read.invoke(functions, WORK_MODE);
                    if (mode == 0 && pinned) return BarIcons.Kind.WPC_OFF;
                    if (mode != AUTO) return null;
                    int state = (int) read.invoke(functions, CHARGE_STATES);
                    return chargeIcon(state);
                } catch (ClassNotFoundException | NoSuchMethodException | LinkageError e) {
                    unavailable = true;
                } catch (ReflectiveOperationException | RuntimeException e) {
                    functions = null;
                }
                return null;
            }
        }
        Poll poll = new Poll();
        active.scheduleWithFixedDelay(poll, 0, 3, TimeUnit.SECONDS);
        if (charge) {
            wpc.setOnClickListener(v -> {
                v.setEnabled(false);
                active.execute(poll::toggleCharge);
            });
        }
    }

    // Read the global mode at tap time. An idle icon alone does not tell us the mode.
    static Boolean toggleWorkMode(Object functions, Method read)
            throws ReflectiveOperationException, InterruptedException {
        int mode = (int) read.invoke(functions, WORK_MODE);
        if (mode != 0 && mode != AUTO) return null;
        int target = mode == AUTO ? 0 : AUTO;
        Method write = read.getDeclaringClass().getMethod("setFunctionValue", int.class, int.class);
        if (!Boolean.TRUE.equals(write.invoke(functions, WORK_MODE, target))) return null;
        for (int attempt = 0; attempt <= 5; attempt++) {
            if (attempt > 0) Thread.sleep(200);
            if ((int) read.invoke(functions, WORK_MODE) == target) return target == AUTO;
        }
        return null;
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

    private void updateChargeTint() {
        int gray = lightTheme ? 0xFF686868 : 0xFF999999;
        ((BarIcons.IconDrawable) wpc.getDrawable()).setIconColor(current == BarIcons.Kind.WPC_OFF ? gray : wpcTint);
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
        updateChargeTint();
        String label;
        switch (kind) {
            case WPC_OFF: label = "Беспроводная зарядка выключена"; break;
            case WPC_IDLE: label = "Беспроводная зарядка не активна"; break;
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
