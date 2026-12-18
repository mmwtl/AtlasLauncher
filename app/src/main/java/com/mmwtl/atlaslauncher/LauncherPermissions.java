package com.mmwtl.atlaslauncher;

import android.Manifest;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.provider.Settings;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

final class LauncherPermissions {
    private static final AtomicBoolean running = new AtomicBoolean();

    static void grant(Context context, Consumer<String> callback) {
        Context app = context.getApplicationContext();
        if (!running.compareAndSet(false, true)) {
            callback.accept("Проверка уже выполняется");
            return;
        }
        new Thread(() -> {
            VhalConnection connection = new VhalConnection(app,
                    app.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE));
            String result;
            try {
                result = apply(app, connection);
            } catch (IOException e) {
                result = "Не удалось проверить разрешения. Проверьте локальное подключение ADB / Telnet.";
            } finally {
                connection.close();
                running.set(false);
            }
            callback.accept(result);
        }, "LauncherPermissions").start();
    }

    private static boolean granted(Context app, String permission) {
        return app.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private static String apply(Context app, VhalConnection connection) throws IOException {
        String pkg = app.getPackageName();
        if (!android.os.Process.myUserHandle().equals(android.os.UserHandle.getUserHandleForUid(0)))
            return "Выдача прав доступна только основному пользователю ГУ";
        String match = "user=0 package=" + pkg;
        String query = "dumpsys appwidget | grep -F '" + match + "'; echo done";
        boolean widgets = hasWidgetGrant(connection.execLocal(query, 6000), pkg);
        StringBuilder commands = new StringBuilder();
        if (!widgets) commands.append("appwidget grantbind --package ").append(pkg).append(" --user 0; ");
        String appOps = "appops set --user 0 " + pkg;
        if (!Settings.System.canWrite(app)) commands.append(appOps).append(" WRITE_SETTINGS allow; ");
        if (!Settings.canDrawOverlays(app)) commands.append(appOps).append(" SYSTEM_ALERT_WINDOW allow; ");
        String grant = "pm grant --user 0 " + pkg + " ";
        if (!granted(app, Manifest.permission.WRITE_SECURE_SETTINGS))
            commands.append(grant).append(Manifest.permission.WRITE_SECURE_SETTINGS).append("; ");
        if (!granted(app, Manifest.permission.ACCESS_FINE_LOCATION))
            commands.append(grant).append(Manifest.permission.ACCESS_FINE_LOCATION).append("; ");
        if (commands.length() > 0) widgets = hasWidgetGrant(connection.execLocal(commands + query, 12000), pkg);
        boolean secure = granted(app, Manifest.permission.WRITE_SECURE_SETTINGS);
        boolean service = StockHomeRedirectService.isActive(app) || (secure && enableRedirectService(app));
        return connection.address() + "\nПривязка виджетов " + status(widgets)
                + "\nИзменение настроек " + status(Settings.System.canWrite(app))
                + " · Поверх окон " + status(Settings.canDrawOverlays(app))
                + "\nЗащищённые настройки " + status(secure)
                + " · Геолокация " + status(granted(app, Manifest.permission.ACCESS_FINE_LOCATION))
                + "\nСпециальные возможности Atlas " + (service ? "— включены" : "— включите вручную в Android");
    }

    static boolean hasWidgetGrant(String output, String pkg) {
        for (String line : output.split("\n")) {
            if (line.trim().endsWith(" user=0 package=" + pkg)) return true;
        }
        return false;
    }

    private static boolean enableRedirectService(Context app) {
        ContentResolver resolver = app.getContentResolver();
        String key = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES;
        String component = new ComponentName(app, StockHomeRedirectService.class).flattenToString();
        try {
            String current = Settings.Secure.getString(resolver, key);
            String updated = withService(current, component);
            if (!updated.equals(current) && !Settings.Secure.putString(resolver, key, updated)) return false;
            if (Settings.Secure.getInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 0
                    && !Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)) return false;
            String saved = Settings.Secure.getString(resolver, key);
            return withService(saved, component).equals(saved)
                    && Settings.Secure.getInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 1;
        } catch (SecurityException denied) {
            return false;
        }
    }

    static String withService(String current, String component) {
        if (current == null || current.isEmpty()) return component;
        for (String entry : current.split(":")) {
            if (component.equals(entry)) return current;
        }
        return current + ":" + component;
    }

    private static String status(boolean granted) {
        return granted ? "✓" : "— не подтверждено";
    }
}
