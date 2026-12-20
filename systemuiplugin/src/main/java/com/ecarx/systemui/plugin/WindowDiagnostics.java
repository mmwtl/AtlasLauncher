package com.ecarx.systemui.plugin;

import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.os.RemoteException;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Read the focused window and its display from one Android 11 WindowManager snapshot. */
final class WindowDiagnostics {
    static String read(int displayId) {
        try {
            Class<?> services = Class.forName("android.os.ServiceManager");
            IBinder window = (IBinder) services.getMethod("getService", String.class).invoke(null, "window");
            if (window == null) return "Служба WindowManager недоступна";
            ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
            try (BufferedReader lines = new BufferedReader(new InputStreamReader(
                    new ParcelFileDescriptor.AutoCloseInputStream(pipe[0]), StandardCharsets.UTF_8))) {
                try (ParcelFileDescriptor writer = pipe[1]) {
                    window.dumpAsync(writer.getFileDescriptor(), new String[]{"-a"});
                }
                return parse(lines, displayId);
            }
        } catch (IOException | RemoteException | ReflectiveOperationException | SecurityException e) {
            return "WindowManager недоступен: " + e.getMessage();
        }
    }

    static String parse(BufferedReader lines, int displayId) throws IOException {
        boolean display = false;
        boolean focused = false;
        String focus = null;
        String frame = "нет данных";
        String insets = "нет данных";
        String bottom = "нет данных";
        String dock = "нет данных";
        String nav = "нет данных";
        String extra = "нет данных";
        String line;
        while ((line = lines.readLine()) != null) {
            line = line.trim();
            if (line.startsWith("Permission Denial")) return "Нет доступа к WindowManager (DUMP)";
            if (line.startsWith("Display: mDisplayId=")) {
                display = field(line, "mDisplayId=").equals(Integer.toString(displayId));
            } else if (line.startsWith("Window #") && line.contains(" Window{")) {
                display = false;
                focused = focus != null && line.endsWith(" " + focus + ":");
            } else if (display && line.startsWith("mCurrentFocus=Window{")) {
                focus = line.substring("mCurrentFocus=".length());
            } else if (display && line.startsWith("mDock=")) {
                dock = field(line, "mDock=");
            } else if (display && line.startsWith("InsetsSource type=ITYPE_NAVIGATION_BAR ")) {
                nav = source(line);
            } else if (display && line.startsWith("InsetsSource type=ITYPE_EXTRA_NAVIGATION_BAR ")) {
                extra = source(line);
            } else if (focused && line.startsWith("mFrame=")) {
                frame = field(line, "mFrame=");
            } else if (focused && line.startsWith("Cur insets:")) {
                String content = field(line, "content=");
                int comma = content.lastIndexOf(',');
                if (comma >= 0 && content.endsWith("]")) {
                    bottom = content.substring(comma + 1, content.length() - 1) + " px";
                }
                insets = "content " + content + "\nvisible " + field(line, "visible=")
                        + "  stable " + field(line, "stable=");
            }
        }
        if (focus == null) return "WindowManager: нет данных об окне в фокусе на дисплее " + displayId;
        return "Фокус: " + focus + "\nРамка окна: " + frame
                + "\nНижний отступ окна (content): " + bottom + "\n" + insets
                + "\nРабочая область (mDock): " + dock + "\nНавигация: " + nav + "\nExtra nav: " + extra;
    }

    private static String source(String line) {
        return field(line, "frame=") + " visible=" + field(line, "visible=");
    }

    private static String field(String line, String key) {
        int start = line.indexOf(key);
        if (start < 0) return "?";
        start += key.length();
        int end = line.indexOf(' ', start);
        return line.substring(start, end < 0 ? line.length() : end);
    }
}
