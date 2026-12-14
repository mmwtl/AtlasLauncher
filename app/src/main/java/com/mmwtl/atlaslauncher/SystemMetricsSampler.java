package com.mmwtl.atlaslauncher;

import android.app.ActivityManager;
import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;

/** Best-effort unprivileged CPU (/proc/stat delta) and RAM (ActivityManager) sampler. */
final class SystemMetricsSampler {
    private final File procStat;
    private static final long DIRECT_RETRY_MS = 30_000L;

    private final ActivityManager activityManager;
    private long retryDirectAt;

    SystemMetricsSampler(Context context) {
        this(context.getApplicationContext().getSystemService(ActivityManager.class), new File("/proc/stat"));
    }

    SystemMetricsSampler(ActivityManager activityManager, File procStat) {
        this.activityManager = activityManager;
        this.procStat = procStat;
    }

    CpuTicks readCpuTicks(long now) {
        if (now < retryDirectAt) return null;
        try (BufferedReader reader = new BufferedReader(new FileReader(procStat))) {
            return parseCpuTicks(reader.readLine());
        } catch (IOException | SecurityException ignored) {
            // Access may be restricted by firmware. Avoid repeated denials on every poll.
            retryDirectAt = now + DIRECT_RETRY_MS;
            return null;
        }
    }

    static CpuTicks parseShellCpuTicks(String output) {
        for (String line : output.split("\n")) {
            CpuTicks ticks = parseCpuTicks(line);
            if (ticks != null) return ticks;
        }
        return null;
    }

    Integer readRamPercent() {
        if (activityManager == null) return null;
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        activityManager.getMemoryInfo(info);
        if (info.totalMem <= 0) return null;
        long used = Math.max(0, info.totalMem - info.availMem);
        return clampPercent(Math.round(used * 100f / info.totalMem));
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
            // Exclude steal from both busy and total time: Android could not use these ticks.
            return new CpuTicks(user + nice + system + idle + ioWait + irq + softIrq, idle + ioWait);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    static Integer cpuPercent(CpuTicks prev, CpuTicks curr) {
        if (prev == null || curr == null) return null;
        long totalDelta = curr.total - prev.total;
        long idleDelta = curr.idle - prev.idle;
        if (totalDelta <= 0 || idleDelta < 0 || idleDelta > totalDelta) return null;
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
