package com.mmwtl.atlaslauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

/** Two rolling copies and a checkpoint of a configuration unchanged for at least a day. */
final class HomeSnapshots implements SharedPreferences.OnSharedPreferenceChangeListener {
    private static final String TAG = "HomeSnapshots";
    private static final String GENERATION = "__snapshot_generation";
    private static final String SAVED = "__snapshot_saved";
    private static final String SINCE = "__snapshot_since";
    private static HomeSnapshots instance; // SharedPreferences holds listeners weakly.
    static boolean recovered;

    private final SharedPreferences home;
    private final SharedPreferences state;
    private final SharedPreferences checkpoint;
    private volatile SharedPreferences latest;
    private SharedPreferences previous;
    private final Handler worker;
    private final Runnable save = this::save;
    private boolean offered;

    static void start(Context context) {
        instance = new HomeSnapshots(context);
    }

    private HomeSnapshots(Context context) {
        home = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        state = context.getSharedPreferences("home_snapshot_state", Context.MODE_PRIVATE);
        checkpoint = context.getSharedPreferences("home_checkpoint", Context.MODE_PRIVATE);
        latest = context.getSharedPreferences("home_snapshot_a", Context.MODE_PRIVATE);
        previous = context.getSharedPreferences("home_snapshot_b", Context.MODE_PRIVATE);
        if (generation(previous) > generation(latest)) swap();
        Map<String, ?> current = home.getAll();
        SharedPreferences source = generation(latest) > 0 ? latest : checkpoint;
        if (generation(source) > 0) {
            Map<String, ?> copy = data(source);
            if (!current.isEmpty()) checkReset(copy, current, generation(source));
            if (count(current, false) < 0 && !state.getBoolean("paused", false)) {
                SharedPreferences.Editor edit = home.edit();
                if (current.isEmpty()) {
                    copy.forEach((key, value) -> SettingsBackup.put(edit, key, value));
                } else {
                    for (String key : new String[]{HomeActivity.WIDGETS, HomeActivity.WIDGET_PADDING_MIGRATED,
                            HomeActivity.DOCK_WIDGET_MIGRATED}) {
                        if (copy.containsKey(key)) SettingsBackup.put(edit, key, copy.get(key));
                        else edit.remove(key);
                    }
                }
                recovered = true;
                Log.w(TAG, "Restoring " + (current.isEmpty() ? "settings" : "widget layout"));
                edit.apply();
            }
        }
        HandlerThread thread = new HandlerThread(TAG);
        thread.start();
        worker = new Handler(thread.getLooper());
        home.registerOnSharedPreferenceChangeListener(this);
        worker.post(save);
    }

    private void swap() {
        SharedPreferences temp = latest;
        latest = previous;
        previous = temp;
    }

    private static Map<String, ?> data(SharedPreferences prefs) {
        Map<String, ?> values = prefs.getAll();
        values.remove(GENERATION);
        values.remove(SAVED);
        values.remove(SINCE);
        return values;
    }

    private static long generation(SharedPreferences prefs) {
        Map<String, ?> values = prefs.getAll();
        Object generation = values.get(GENERATION);
        return generation instanceof Long && count(values, false) >= 0 ? (Long) generation : 0;
    }

    private static int count(Map<String, ?> values, boolean excludeDock) {
        Object layout = values.get(HomeActivity.WIDGETS);
        if (!(layout instanceof String)) return -1;
        try {
            JSONArray widgets = new JSONArray((String) layout);
            int count = 0;
            for (int i = 0; i < widgets.length(); i++) {
                JSONObject widget = widgets.optJSONObject(i);
                int id = widget == null ? widgets.getInt(i) : widget.getInt("id");
                if (widget != null) {
                    for (String field : new String[]{"x", "y", "width", "height"}) widget.getInt(field);
                }
                if (!excludeDock || id != HomeActivity.DOCK_WIDGET_ID) count++;
            }
            return count;
        } catch (JSONException error) {
            return -1;
        }
    }

    private void checkReset(Map<String, ?> old, Map<String, ?> current, long generation) {
        if (state.getLong("accepted", -1) == generation) return;
        if (SnapshotPolicy.reset(old, current, count(old, true), count(current, true))) {
            state.edit().putBoolean("paused", true).apply();
            Log.w(TAG, "Possible reset, suspending snapshots");
        }
    }

    static boolean paused() {
        return instance.state.getBoolean("paused", false);
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        worker.removeCallbacks(save);
        worker.postDelayed(save, 1500);
    }

    private void save() {
        if (state.getBoolean("paused", false)) return;
        Map<String, ?> values = home.getAll();
        if (count(values, false) < 0) return;
        Map<String, ?> last = data(latest);
        long now = System.currentTimeMillis();
        long id = generation(latest);
        long since = id > 0 ? latest.getLong(SINCE, 0) : 0;
        if (id > 0) {
            checkReset(last, values, id);
            if (state.getBoolean("paused", false)) return;
        }
        since = SnapshotPolicy.stableSince(last, values, since, now);
        long remaining = SnapshotPolicy.DAY - (now - since);
        if (remaining > 0) worker.postDelayed(save, remaining);
        else if (checkpoint.getLong(SINCE, 0) != since || generation(checkpoint) == 0) {
            write(checkpoint, values, id, now, since);
        }
        if (latest.getLong(SINCE, 0) == since && last.equals(values)) {
            if (state.contains("accepted")) state.edit().remove("accepted").apply();
            return;
        }
        if (write(previous, values, Math.max(id, generation(checkpoint)) + 1, now, since)) {
            swap();
            if (state.contains("accepted")) state.edit().remove("accepted").apply();
        }
    }

    private static boolean write(SharedPreferences target, Map<String, ?> values, long id, long now, long since) {
        SharedPreferences.Editor edit = target.edit().clear();
        values.forEach((key, value) -> SettingsBackup.put(edit, key, value));
        boolean ok = edit.putLong(GENERATION, id).putLong(SAVED, now).putLong(SINCE, since).commit();
        if (!ok) Log.e(TAG, "Cannot write settings snapshot");
        return ok;
    }

    static void offerRecovery(Activity activity) {
        if (paused() && !instance.offered) {
            instance.offered = true;
            choose(activity);
        }
    }

    static void choose(Activity activity) {
        List<Map<String, ?>> copies = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        SharedPreferences[] files = {instance.latest, instance.previous, instance.checkpoint};
        String[] names = {"Последняя", "Предыдущая", "Контрольная"};
        for (int i = 0; i < files.length; i++) {
            Map<String, ?> copy = files[i].getAll();
            int widgets = count(copy, false);
            if (widgets < 0 || !(copy.remove(GENERATION) instanceof Long)) continue;
            Object saved = copy.remove(SAVED);
            copy.remove(SINCE);
            String date = saved instanceof Long ? DateFormat.getDateTimeInstance(DateFormat.SHORT,
                    DateFormat.SHORT).format(new Date((Long) saved)) : "дата неизвестна";
            copies.add(copy);
            labels.add(names[i] + " · " + date + "\nВиджетов — " + widgets);
        }
        if (copies.isEmpty()) {
            Toast.makeText(activity, "Нет доступных копий", Toast.LENGTH_LONG).show();
            return;
        }
        AlertDialog.Builder dialog = new AlertDialog.Builder(activity)
                .setTitle(paused() ? "Возможен сброс настроек. Копирование приостановлено" : "Локальные копии")
                .setItems(labels.toArray(new String[0]), (d, index) ->
                        new AlertDialog.Builder(activity).setTitle("Восстановить настройки?")
                                .setMessage(labels.get(index) + "\nТекущие настройки и рабочий стол будут заменены.")
                                .setPositiveButton("Восстановить", (confirm, which) ->
                                        instance.restore(activity, copies.get(index)))
                                .setNegativeButton("Отмена", null).show())
                .setNegativeButton("Закрыть", null);
        if (paused()) dialog.setNeutralButton("Оставить текущие", (d, which) ->
                new AlertDialog.Builder(activity).setTitle("Возобновить копирование?")
                        .setMessage("Текущие настройки начнут заменять старые копии.")
                        .setPositiveButton("Продолжить", (confirm, button) -> instance.resume())
                        .setNegativeButton("Отмена", null).show());
        dialog.show();
    }

    private void resume() {
        state.edit().putLong("accepted", generation(latest)).remove("paused").apply();
        offered = false;
        worker.post(save);
    }

    private void restore(Activity activity, Map<String, ?> copy) {
        recovered = true;
        EngineHoursTracker tracker = TelemetryHub.get(activity).engineHours();
        synchronized (tracker) {
            SharedPreferences.Editor edit = home.edit().clear();
            copy.forEach((key, value) -> SettingsBackup.put(edit, key, value));
            // Restoring an old desktop must not roll back live maintenance counters.
            home.getAll().forEach((key, value) -> {
                if (key.startsWith("engine_hours_")) SettingsBackup.put(edit, key, value);
            });
            edit.putLong(SettingsBackup.IMPORTED, System.currentTimeMillis()).apply();
            tracker.restore(home);
        }
        resume();
        ThemeProvider.notifyChanged(activity);
        if (activity instanceof SettingsActivity) activity.recreate();
        Toast.makeText(activity, "Настройки восстановлены", Toast.LENGTH_SHORT).show();
    }
}
