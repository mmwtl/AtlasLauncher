package com.mmwtl.atlaslauncher;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

final class LauncherPermissions {
    private static final AtomicBoolean running = new AtomicBoolean();
    private static final String AUTO = "auto_permissions";

    static SharedPreferences options(Context context) {
        return context.getSharedPreferences("launcher_permissions", Context.MODE_PRIVATE);
    }

    static boolean enabled(Context context) {
        return options(context).getBoolean(AUTO, false);
    }

    static void enable(Context context, boolean enabled) {
        options(context).edit().putBoolean(AUTO, enabled).apply();
    }

    static void check(Context context, Consumer<String> callback) {
        Context app = context.getApplicationContext();
        if (!enabled(app)) return;
        if (!running.compareAndSet(false, true)) {
            callback.accept("Проверка уже выполняется");
            return;
        }
        new Thread(() -> {
            SharedPreferences prefs = app.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
            VhalConnection connection = new VhalConnection(app, prefs);
            String result;
            try {
                result = apply(app, prefs, connection);
            } catch (IOException e) {
                result = "Не удалось проверить разрешения. Проверьте локальное подключение ADB / Telnet.";
            } finally {
                connection.close();
                running.set(false);
            }
            options(app).edit().putString("result", result).apply();
            callback.accept(result);
        }, "LauncherPermissions").start();
    }

    private static boolean granted(Context app, String permission) {
        return app.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private static String apply(Context app, SharedPreferences prefs, VhalConnection connection) throws IOException {
        String pkg = app.getPackageName();
        if (!android.os.Process.myUserHandle().equals(android.os.UserHandle.getUserHandleForUid(0)))
            return "Автовыдача доступна только основному пользователю ГУ";
        int user = 0;
        String query = "dumpsys appwidget | grep -F 'user=" + user + " package=" + pkg + "'; echo done";
        String match = "user=" + user + " package=" + pkg;
        boolean widgets = connection.execLocal(query, 6000).contains(match);
        if (!enabled(app)) return "";
        StringBuilder commands = new StringBuilder();
        if (!widgets) commands.append("appwidget grantbind --package ").append(pkg).append(" --user ").append(user).append("; ");
        if (!Settings.System.canWrite(app)) commands.append("appops set --user ").append(user).append(" ").append(pkg).append(" WRITE_SETTINGS allow; ");
        if (!Settings.canDrawOverlays(app)) commands.append("appops set --user ").append(user).append(" ").append(pkg).append(" SYSTEM_ALERT_WINDOW allow; ");
        if (!granted(app, Manifest.permission.WRITE_SECURE_SETTINGS))
            commands.append("pm grant --user ").append(user).append(" ").append(pkg).append(" android.permission.WRITE_SECURE_SETTINGS; ");
        boolean location = needsLocation(prefs);
        if (location && !granted(app, Manifest.permission.ACCESS_FINE_LOCATION))
            commands.append("pm grant --user ").append(user).append(" ").append(pkg).append(" android.permission.ACCESS_FINE_LOCATION; ");
        if (commands.length() > 0) widgets = connection.execLocal(commands + query, 12000).contains(match);
        return connection.address() + "\nВиджеты " + status(widgets)
                + " · Изменение настроек " + status(Settings.System.canWrite(app))
                + " · Поверх окон " + status(Settings.canDrawOverlays(app))
                + " · Переключение GPS " + status(granted(app, Manifest.permission.WRITE_SECURE_SETTINGS))
                + (location ? " · Геолокация " + status(granted(app, Manifest.permission.ACCESS_FINE_LOCATION)) : "");
    }

    private static boolean needsLocation(SharedPreferences prefs) {
        try {
            JSONArray widgets = new JSONArray(prefs.getString(HomeActivity.WIDGETS, "[]"));
            for (int i = 0; i < widgets.length(); i++) {
                if (widgets.optJSONObject(i) == null) continue;
                int id = widgets.getJSONObject(i).getInt("id");
                if (!HomeActivity.isBuiltIn(id, HomeActivity.CONNECTIVITY_WIDGET_ID)) continue;
                if (prefs.getBoolean(BuiltInWidgets.key(BuiltInWidgets.CONNECTIVITY_GPS, id), false)
                        || prefs.getInt(BuiltInWidgets.key(BuiltInWidgets.CONNECTIVITY_STYLE, id),
                        BuiltInWidgets.STYLE_STATE) == BuiltInWidgets.STYLE_NETWORK) return true;
            }
        } catch (JSONException ignored) { }
        return false;
    }

    private static String status(boolean granted) {
        return granted ? "✓" : "— не подтверждено";
    }
}
