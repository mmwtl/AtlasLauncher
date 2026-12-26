package com.mmwtl.atlaslauncher;

import android.Manifest;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.provider.Settings;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

final class LauncherPermissions {
    static final String USER_SETUP_COMPLETE = "user_setup_complete";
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
                result = "Нет связи с ADB / Telnet. Откройте «Выдать вручную».";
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
        recordWidgetGrant(app, widgets);
        if (!StockHomeRedirectService.isActive(app) && granted(app, Manifest.permission.WRITE_SECURE_SETTINGS)
                && !enableRedirectService(app)) return "Включите службу Atlas вручную в специальных возможностях Android.";
        return "Проверено через " + connection.address() + ". Статусы в разделе «Выдать вручную».";
    }

    static int recentsSetting(Context app) {
        return Settings.Secure.getInt(app.getContentResolver(), USER_SETUP_COMPLETE, -1);
    }

    static String recentsStatusLabel(int setupComplete) {
        if (setupComplete == 1) return "включены";
        if (setupComplete == 0) return "выключены";
        return "неизвестно";
    }

    static boolean shouldProvisionDevice(int deviceProvisioned, boolean enableRecents) {
        return enableRecents && deviceProvisioned == 0;
    }

    static int targetSetupComplete(boolean enableRecents) {
        return enableRecents ? 1 : 0;
    }

    static String setRecentsEnabled(Context app, boolean enabled) {
        int target = targetSetupComplete(enabled);
        if (!granted(app, Manifest.permission.WRITE_SECURE_SETTINGS)) {
            return "Нет права «Защищённые настройки». Сначала нажмите «Выдать всё автоматически» "
                    + "или выполните через ADB:\nadb shell settings put secure " + USER_SETUP_COMPLETE + " " + target;
        }
        ContentResolver resolver = app.getContentResolver();
        try {
            String deviceKey = Settings.Global.DEVICE_PROVISIONED;
            int device = Settings.Global.getInt(resolver, deviceKey, -1);
            if (shouldProvisionDevice(device, enabled)) {
                Settings.Global.putInt(resolver, deviceKey, 1);
            }
            Settings.Secure.putInt(resolver, USER_SETUP_COMPLETE, target);
            boolean ok = Settings.Secure.getInt(resolver, USER_SETUP_COMPLETE, -1) == target
                    && (!enabled || Settings.Global.getInt(resolver, deviceKey, -1) != 0);
            if (!ok) return "Не удалось изменить настройку «Недавних».";
            if (enabled) {
                return "«Недавние» включены (user_setup_complete=1). Новые открытые приложения появятся в списке. "
                        + "При глубоком сне OneOS остановит их через force-stop и отключит им автозапуск.";
            }
            return "«Недавние» выключены (user_setup_complete=0). Новые приложения не попадут в список и не будут "
                    + "остановлены при глубоком сне. Уже открытые задачи исчезнут после перезагрузки или смахивания.";
        } catch (SecurityException denied) {
            return "Нет доступа к защищённым настройкам Android.";
        }
    }

    // The public API checks binding only while adding a concrete widget.
    static void recordWidgetGrant(Context app, boolean allowed) {
        app.getSharedPreferences("launcher_permissions", Context.MODE_PRIVATE).edit()
                .putBoolean("widget_bind", allowed).apply();
    }

    static String widgetStatus(Context app) {
        SharedPreferences prefs = app.getSharedPreferences("launcher_permissions", Context.MODE_PRIVATE);
        if (!prefs.contains("widget_bind")) return "не проверено";
        return prefs.getBoolean("widget_bind", false) ? "при проверке разрешено" : "при проверке не подтверждено";
    }

    static boolean hasWidgetGrant(String output, String pkg) {
        for (String line : output.split("\n")) {
            if (line.trim().endsWith(" user=0 package=" + pkg)) return true;
        }
        return false;
    }

    static boolean redirectEnabled(Context app) {
        ContentResolver resolver = app.getContentResolver();
        String saved = Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        String component = new ComponentName(app, StockHomeRedirectService.class).flattenToString();
        return withService(saved, component).equals(saved)
                && Settings.Secure.getInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 1;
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
            return redirectEnabled(app);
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
}
