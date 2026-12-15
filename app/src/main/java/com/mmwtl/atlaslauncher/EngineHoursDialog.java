package com.mmwtl.atlaslauncher;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.Gravity;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import static com.mmwtl.atlaslauncher.EngineHoursTracker.formatHoursDecimal;

final class EngineHoursDialog extends Dialog {
    private final SharedPreferences prefs;
    private final TelemetryHub hub;
    private final AtlasTheme.Palette palette;
    private final TextView state, total, trip, service, remaining, history;
    private final ProgressBar progress;
    private AlertDialog confirmation;
    private EngineHoursTracker.Snapshot lastHours;

    EngineHoursDialog(HomeActivity home, int widgetId) {
        super(home);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        prefs = home.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        hub = TelemetryHub.get(home);
        palette = AtlasTheme.palette(home);
        ScrollView scroll = new ScrollView(home);
        scroll.setBackground(AtlasTheme.cardDrawable(home, palette.surface, 28, palette));
        scroll.setClipToOutline(true);
        LinearLayout body = new LinearLayout(home);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24), dp(20), dp(24), dp(24));
        scroll.addView(body);

        LinearLayout header = new LinearLayout(home);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.heading(home, "Моточасы", 24);
        title.setTextColor(palette.text);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        header.addView(button("Настройки", () -> {
            dismiss();
            SettingsActivity.open(home, SettingsActivity.PAGE_ENGINE_HOURS, widgetId);
        }));
        Button close = button("×", this::dismiss);
        close.setContentDescription("Закрыть");
        close.setTextSize(21);
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(dp(52), dp(48));
        closeParams.leftMargin = dp(8);
        header.addView(close, closeParams);
        body.addView(header);
        state = Ui.text(home, "", 16, palette.textMuted);
        body.addView(state);
        Ui.topMargin(state, 8);

        LinearLayout counters = new LinearLayout(home);
        total = counter(counters, "Общие моточасы");
        trip = counter(counters, "Текущая поездка");
        body.addView(counters);
        Ui.topMargin(counters, 20);

        LinearLayout card = Ui.card(home);
        card.setBackground(Ui.rounded(palette.raised, dp(18)));
        service = Ui.text(home, "", 16, palette.textMuted);
        card.addView(service);
        progress = new ProgressBar(home, null, android.R.attr.progressBarStyleHorizontal);
        progress.setProgressBackgroundTintList(ColorStateList.valueOf(palette.stroke));
        card.addView(progress, new LinearLayout.LayoutParams(-1, dp(14)));
        Ui.topMargin(progress, 10);
        remaining = Ui.heading(home, "", 20);
        card.addView(remaining);
        Ui.topMargin(remaining, 6);
        body.addView(card);
        Ui.topMargin(card, 18);

        LinearLayout actions = new LinearLayout(home);
        Button done = button("ТО выполнено", () -> confirmReset(true));
        done.setBackground(Ui.rounded(palette.accent, dp(14)));
        done.setTextColor(palette.onAccent);
        actions.addView(done, new LinearLayout.LayoutParams(0, -1, 1));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, 1);
        params.leftMargin = dp(10);
        actions.addView(button("Сбросить поездку", () -> confirmReset(false)), params);
        body.addView(actions);
        TextView heading = Ui.heading(home, "История ТО", 18);
        heading.setTextColor(palette.text);
        body.addView(heading);
        Ui.topMargin(heading, 24);
        history = Ui.text(home, "", 15, palette.textMuted);
        body.addView(history);
        Ui.topMargin(history, 8);
        refreshHistory();
        update(hub.snapshot());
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

    private TextView counter(LinearLayout row, String caption) {
        LinearLayout column = new LinearLayout(getContext());
        column.setOrientation(LinearLayout.VERTICAL);
        column.addView(Ui.text(getContext(), caption, 15, palette.textMuted));
        TextView value = Ui.heading(getContext(), "", 26);
        value.setTextColor(palette.text);
        column.addView(value);
        row.addView(column, new LinearLayout.LayoutParams(0, -2, 1));
        return value;
    }

    void update(TelemetryHub.Snapshot snapshot) {
        EngineHoursTracker.Snapshot hours = snapshot.engineHours;
        String status = InfoWidgets.engineState(prefs.getBoolean(TelemetryHub.KEY_ADB_ENABLED, false),
                snapshot.adbConnected, snapshot.rpm);
        state.setText(snapshot.rpm == null ? status : "Двигатель · " + status + " · "
                + Math.round(snapshot.rpm) + " об/мин");
        if (lastHours != null && lastHours.totalSeconds == hours.totalSeconds
                && lastHours.serviceSeconds == hours.serviceSeconds
                && lastHours.sessionSeconds == hours.sessionSeconds
                && lastHours.serviceIntervalHours == hours.serviceIntervalHours) return;
        lastHours = hours;
        total.setText(formatHoursDecimal(hours.totalSeconds));
        trip.setText(EngineHoursTracker.formatDuration(hours.sessionSeconds));
        int percent = hours.serviceProgressPercent();
        service.setText(getContext().getString(R.string.engine_hours_interval,
                formatHoursDecimal(hours.serviceSeconds), hours.serviceIntervalHours, percent));
        long left = hours.serviceIntervalHours * 3600L - hours.serviceSeconds;
        int color = left <= 0 ? (Color.luminance(palette.surface) > 0.5 ? 0xFFBA2931 : 0xFFFF8989) : palette.accent;
        progress.setProgress(percent);
        progress.setProgressTintList(ColorStateList.valueOf(color));
        remaining.setTextColor(left <= 0 ? color : palette.text);
        remaining.setText(left == 0 ? "Пора пройти ТО" : (left > 0 ? "До ТО осталось " : "ТО просрочено на ")
                + (Math.abs(left) < 180 ? "менее 0,1 ч" : formatHoursDecimal(Math.abs(left))));
    }

    private void refreshHistory() {
        List<EngineHoursTracker.ServiceEntry> entries = EngineHoursTracker.serviceHistory(prefs);
        SimpleDateFormat date = new SimpleDateFormat("dd.MM.yyyy · HH:mm", Locale.getDefault());
        StringBuilder text = new StringBuilder();
        for (EngineHoursTracker.ServiceEntry entry : entries) {
            if (text.length() > 0) text.append("\n\n");
            text.append(date.format(new Date(entry.timestamp))).append("\nВсего ")
                    .append(formatHoursDecimal(entry.totalSeconds)).append(" · За интервал ")
                    .append(formatHoursDecimal(entry.serviceSeconds));
        }
        history.setText(entries.isEmpty() ? "Здесь появятся дата и показания после первого ТО." : text);
    }

    private void confirmReset(boolean maintenance) {
        confirmation = new AlertDialog.Builder(getContext())
                .setTitle(maintenance ? "Отметить ТО выполненным?" : "Сбросить текущую поездку?")
                .setMessage(maintenance ? getContext().getString(R.string.engine_hours_reset_message)
                        : "Общие моточасы и счётчик ТО сохранятся.")
                .setNegativeButton("Отмена", null)
                .setPositiveButton(maintenance ? "ТО выполнено" : "Сбросить", (dialog, which) -> {
                    if (maintenance) {
                        hub.engineHours().resetService(prefs);
                        refreshHistory();
                    } else {
                        hub.engineHours().resetSession(prefs);
                    }
                    hub.notifyListeners();
                }).show();
        confirmation.getWindow().setLayout(Math.min(getContext().getResources().getDisplayMetrics().widthPixels
                - dp(48), dp(480)), -2);
    }

    @Override protected void onStop() {
        if (confirmation != null) confirmation.dismiss();
        super.onStop();
    }
}
