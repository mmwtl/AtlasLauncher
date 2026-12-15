package com.mmwtl.atlaslauncher;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.view.Gravity;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

/** Detailed fuel readout dialog opened by tapping a built-in fuel widget. */
final class FuelDetailsDialog extends Dialog {
    private final SharedPreferences prefs;
    private final AtlasTheme.Palette palette;
    private final boolean night;
    private final FuelWidget.FuelCardView tank;
    private final TextView primary;
    private final TextView filled;
    private final TextView free;
    private final TextView range;
    private final TextView formula;
    private final TextView received;

    FuelDetailsDialog(HomeActivity home, int widgetId) {
        super(home);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        prefs = home.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        palette = AtlasTheme.palette(home);
        night = (home.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;

        ScrollView scroll = new ScrollView(home);
        scroll.setBackground(AtlasTheme.cardDrawable(home, palette.surface, 28, palette));
        scroll.setClipToOutline(true);
        LinearLayout body = new LinearLayout(home);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24), dp(20), dp(24), dp(24));
        scroll.addView(body);

        LinearLayout header = new LinearLayout(home);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.heading(home, "Данные топлива", 24);
        title.setTextColor(palette.text);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        header.addView(button("Настройки", () -> {
            dismiss();
            SettingsActivity.open(home, SettingsActivity.PAGE_FUEL, widgetId);
        }));
        Button close = button("×", this::dismiss);
        close.setContentDescription("Закрыть");
        close.setTextSize(21);
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(dp(52), dp(48));
        closeParams.leftMargin = dp(8);
        header.addView(close, closeParams);
        body.addView(header);

        LinearLayout summary = new LinearLayout(home);
        summary.setOrientation(LinearLayout.HORIZONTAL);
        summary.setGravity(Gravity.CENTER_VERTICAL);
        tank = new FuelWidget.FuelCardView(home);
        tank.setCornerRadiusDp(20);
        int tankSize = dp(148);
        LinearLayout.LayoutParams tankParams = new LinearLayout.LayoutParams(tankSize, tankSize);
        tankParams.rightMargin = dp(20);
        summary.addView(tank, tankParams);

        LinearLayout values = new LinearLayout(home);
        values.setOrientation(LinearLayout.VERTICAL);
        primary = Ui.heading(home, "", 30);
        primary.setTextColor(palette.text);
        values.addView(primary);
        filled = detailLine();
        values.addView(filled);
        Ui.topMargin(filled, 6);
        free = detailLine();
        values.addView(free);
        Ui.topMargin(free, 4);
        range = detailLine();
        values.addView(range);
        Ui.topMargin(range, 4);
        summary.addView(values, new LinearLayout.LayoutParams(0, -2, 1));
        body.addView(summary);
        Ui.topMargin(summary, 20);

        LinearLayout card = Ui.card(home);
        card.setBackground(Ui.rounded(palette.raised, dp(18)));
        formula = Ui.text(home, "", 16, palette.textMuted);
        formula.setLineSpacing(0, 1.15f);
        card.addView(formula);
        received = Ui.text(home, "", 15, palette.textMuted);
        card.addView(received);
        Ui.topMargin(received, 8);
        body.addView(card);
        Ui.topMargin(card, 20);

        update(TelemetryHub.get(home).snapshot());
        setContentView(scroll);
        getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        getWindow().setLayout(Math.min(home.getResources().getDisplayMetrics().widthPixels - dp(32), dp(560)), -2);
    }

    private int dp(int value) {
        return Ui.dp(getContext(), value);
    }

    private Button button(String text, Runnable action) {
        Button button = Ui.button(getContext(), text);
        button.setMinimumHeight(dp(48));
        button.setTextColor(palette.text);
        button.setBackground(Ui.rounded(palette.raised, dp(14)));
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private TextView detailLine() {
        return Ui.text(getContext(), "", 18, palette.textMuted);
    }

    void update(TelemetryHub.Snapshot snapshot) {
        FuelCalculator fuel = snapshot == null ? null : snapshot.fuel;
        tank.apply(fuel, palette.tileOff, palette, night);
        float mult = TelemetryHub.fuelMultiplier(prefs);
        float offset = TelemetryHub.fuelOffset(prefs);
        int capacity = FuelCalculator.capacityLiters(mult, offset);

        if (fuel == null) {
            primary.setText("Нет данных");
            filled.setText("Залито: —");
            free.setText("Свободно: —");
            range.setText("Запас хода: —");
            formula.setText("Формула: API × " + formatNumber(mult) + " "
                    + formatSignedOffset(offset) + " (бак " + capacity + " л)");
            boolean direct = prefs.getBoolean(TelemetryHub.KEY_CAR_DIRECT, true);
            received.setText(direct
                    ? "Ожидание данных датчика топлива"
                    : "Нет ответа GInputBridge. Проверьте «Runtime внешнего API».");
            return;
        }

        String filledValue = FuelWidget.filledDisplay(fuel);
        String freeValue = FuelWidget.freeDisplay(fuel);
        primary.setText(filledValue + " из " + fuel.capacityLiters + " л");
        filled.setText("Залито: " + filledValue + " л · " + fuel.percent + "%");
        free.setText("Свободно: " + freeValue + " л");
        range.setText(snapshot.fuelRangeKm == null
                ? "Запас хода: —"
                : "Запас хода: " + snapshot.fuelRangeKm + " км");

        Double rawSensor = snapshot.fuelSensorPercent;
        if (rawSensor != null && Double.isFinite(rawSensor)) {
            float calculated = rawSensor.floatValue() * mult + offset;
            formula.setText("Расчёт: " + formatNumber(rawSensor.floatValue())
                    + " × " + formatNumber(mult) + " " + formatSignedOffset(offset)
                    + " = " + formatNumber(calculated) + " л");
        } else {
            formula.setText("Формула: API × " + formatNumber(mult) + " "
                    + formatSignedOffset(offset) + " (бак " + fuel.capacityLiters + " л)");
        }

        if (snapshot.fuelReceivedAtMillis > 0L) {
            String time = DateFormat.getTimeInstance(DateFormat.MEDIUM)
                    .format(new Date(snapshot.fuelReceivedAtMillis));
            received.setText("Последнее значение: " + time);
        } else {
            received.setText("Последнее значение: —");
        }
    }

    static String formatNumber(float value) {
        if (!Float.isFinite(value)) return "—";
        if (Math.abs(value - Math.round(value)) < 0.0001f) {
            return String.format(Locale.getDefault(), "%d", Math.round(value));
        }
        String text = String.format(Locale.getDefault(), "%.3f", value);
        return text.replaceAll("0+$", "").replaceAll("[.,]$", "");
    }

    static String formatSignedOffset(float value) {
        return value < 0f
                ? "− " + formatNumber(Math.abs(value))
                : "+ " + formatNumber(value);
    }
}
