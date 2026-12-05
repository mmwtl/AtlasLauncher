package com.mmwtl.atlaslauncher;

import android.app.ActivityManager;
import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;

/** Best-effort unprivileged CPU (/proc/stat delta) and RAM (ActivityManager) sampler. */
final class SystemMetricsSampler {
    private static final File PROC_STAT = new File("/proc/stat");
    private static final int MAX_FAILURES = 3;

    private final ActivityManager activityManager;
    private CpuTicks previous;
    private int failures;
    private boolean cpuDisabled;

    SystemMetricsSampler(Context context) {
        activityManager = context.getApplicationContext().getSystemService(ActivityManager.class);
    }

    void resetBaseline() {
        previous = null;
    }

    Integer readCpuPercent() {
        if (cpuDisabled) return null;
        CpuTicks current;
        try (BufferedReader reader = new BufferedReader(new FileReader(PROC_STAT))) {
            current = parseCpuTicks(reader.readLine());
        } catch (IOException | SecurityException ignored) {
            return recordFailure();
        }
        if (current == null) return recordFailure();
        failures = 0;
        Integer percent = cpuPercent(previous, current);
        previous = current;
        return percent;
    }

    Integer readRamPercent() {
        if (activityManager == null) return null;
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        activityManager.getMemoryInfo(info);
        if (info.totalMem <= 0) return null;
        long used = Math.max(0, info.totalMem - info.availMem);
        return clampPercent(Math.round(used * 100f / info.totalMem));
    }

    private Integer recordFailure() {
        previous = null;
        if (++failures >= MAX_FAILURES) cpuDisabled = true;
        return null;
    }

    static CpuTicks parseCpuTicks(String line) {
        if (line == null) return null;
        String[] parts = line.trim().split("\\s+");
        if (parts.length < 5 || !"cpu".equals(parts[0])) return null;
        try {
            long user = Long.parseLong(parts[1]);
            long nice = Long.parseLong(parts[2]);
            long system = Long.parseLong(parts[3]);
            long idle = Long.parseLong(parts[4]);
            long ioWait = part(parts, 5);
            long irq = part(parts, 6);
            long softIrq = part(parts, 7);
            long steal = part(parts, 8);
            return new CpuTicks(user + nice + system + idle + ioWait + irq + softIrq + steal, idle + ioWait);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    static Integer cpuPercent(CpuTicks prev, CpuTicks curr) {
        if (prev == null || curr == null) return null;
        long totalDelta = curr.total - prev.total;
        long idleDelta = curr.idle - prev.idle;
        if (totalDelta <= 0 || idleDelta < 0) return null;
        return clampPercent(Math.round((totalDelta - idleDelta) * 100f / totalDelta));
    }

    private static long part(String[] parts, int index) {
        return index < parts.length ? Long.parseLong(parts[index]) : 0L;
    }

    private static int clampPercent(int value) {
        return Math.max(0, Math.min(100, value));
    }

    static final class CpuTicks {
        final long total;
        final long idle;

        CpuTicks(long total, long idle) {
            this.total = total;
            this.idle = idle;
        }
    }
}
