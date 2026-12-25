package com.mmwtl.atlaslauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Map;

/** Two device-local generations, including widget IDs and migration flags omitted by export. */
final class HomeSnapshots implements SharedPreferences.OnSharedPreferenceChangeListener {
    private static final String TAG = "HomeSnapshots";
    private static final String GENERATION = "__snapshot_generation";
    private static HomeSnapshots instance; // SharedPreferences holds listeners weakly.
    static boolean recovered;

    private final SharedPreferences home;
    private SharedPreferences latest;
    private SharedPreferences previous;
    private final Handler worker;
    private final Runnable save = this::save;

    static void start(Context context) {
        instance = new HomeSnapshots(context);
    }

    private HomeSnapshots(Context context) {
        home = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        latest = context.getSharedPreferences("home_snapshot_a", Context.MODE_PRIVATE);
        previous = context.getSharedPreferences("home_snapshot_b", Context.MODE_PRIVATE);
        if (generation(previous) > generation(latest)) swap();
        Map<String, ?> current = home.getAll();
        if (!valid(current) && generation(latest) > 0) {
            SharedPreferences.Editor edit = home.edit();
            Map<String, ?> copy = latest.getAll();
            if (current.isEmpty()) {
                copy.forEach((key, value) -> {
                    if (!GENERATION.equals(key)) SettingsBackup.put(edit, key, value);
                });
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

    private static long generation(SharedPreferences prefs) {
        Map<String, ?> values = prefs.getAll();
        Object generation = values.get(GENERATION);
        return generation instanceof Long && valid(values) ? (Long) generation : 0;
    }

    private static boolean valid(Map<String, ?> values) {
        Object layout = values.get(HomeActivity.WIDGETS);
        if (!(layout instanceof String)) return false;
        try {
            JSONArray widgets = new JSONArray((String) layout);
            for (int i = 0; i < widgets.length(); i++) {
                JSONObject widget = widgets.optJSONObject(i);
                if (widget == null) widgets.getInt(i); // Legacy array of IDs.
                else for (String field : new String[]{"id", "x", "y", "width", "height"}) widget.getInt(field);
            }
            return true;
        } catch (JSONException error) {
            return false;
        }
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        worker.removeCallbacks(save);
        worker.postDelayed(save, 1500);
    }

    private void save() {
        Map<String, ?> values = home.getAll();
        if (!valid(values)) return;
        Map<String, ?> last = latest.getAll();
        last.remove(GENERATION);
        if (last.equals(values)) return;
        SharedPreferences.Editor edit = previous.edit().clear();
        values.forEach((key, value) -> SettingsBackup.put(edit, key, value));
        if (edit.putLong(GENERATION, generation(latest) + 1).commit()) swap();
        else Log.e(TAG, "Cannot write settings snapshot");
    }
}
