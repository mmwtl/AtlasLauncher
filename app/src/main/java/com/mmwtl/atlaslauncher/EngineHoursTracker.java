package com.mmwtl.atlaslauncher;

import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Accumulates engine running hours from VHAL RPM samples, keeping total hours, hours since the
 * last service (oil change) and current trip session. Caps individual step deltas so head-unit
 * sleep or ADB outages never inflate the counters.
 */
final class EngineHoursTracker {
    static final String KEY_TOTAL_SECONDS = "engine_hours_total_sec";
    static final String KEY_SERVICE_SECONDS = "engine_hours_service_sec";
    static final String KEY_SESSION_SECONDS = "engine_hours_session_sec";
    static final String KEY_BOOT = "engine_hours_boot";
    static final String KEY_SLEEP_MS = "engine_hours_sleep_ms";
    static final String KEY_SERVICE_INTERVAL = "engine_hours_service_interval";
    private static final String KEY_SERVICE_HISTORY = "engine_hours_service_history";
    static final String KEY_BG_ENABLED = "engine_hours_bg_enabled";

    static final int DEFAULT_SERVICE_INTERVAL_HOURS = 250;
    static final int MIN_SERVICE_INTERVAL_HOURS = 50;
    static final int MAX_SERVICE_INTERVAL_HOURS = 500;
    /** RPM at or above this threshold counts as a running engine (starter cranking on G636 is ~300 rpm). */
    static final double RPM_RUNNING_THRESHOLD = 400.0;
    /** Maximum elapsed step credited from a single sample pair (covers 30 s polling + 1 missed sample). */
    static final long MAX_STEP_MS = 75_000L;
    /** Stop duration after which the next engine start begins a fresh trip session. */
    static final long SESSION_RESET_STOP_MS = 5 * 60_000L;
    private static final long SESSION_RESET_SLEEP_MS = 30_000L;
    private static final long PERSIST_INTERVAL_MS = 30_000L;

    private long totalSeconds;
    private long serviceSeconds;
    private long sessionSeconds;
    private int serviceIntervalHours;
    private long remainderMs;

    private boolean engineRunning;
    private Double lastRpm;
    private long lastRunningAtMs = -1L;
    private long stoppedSinceMs = -1L;
    private long lastPersistedAtMs = -1L;
    private boolean dirty;

    EngineHoursTracker(long totalSeconds, long serviceSeconds, long sessionSeconds, int serviceIntervalHours) {
        this.totalSeconds = Math.max(0L, totalSeconds);
        this.serviceSeconds = Math.max(0L, serviceSeconds);
        this.sessionSeconds = Math.max(0L, sessionSeconds);
        this.serviceIntervalHours = clampInterval(serviceIntervalHours);
    }

    EngineHoursTracker(SharedPreferences prefs) {
        restore(prefs);
    }

    /** Import replaces the counters even when the process and its background service survive. */
    synchronized void restore(SharedPreferences prefs) {
        totalSeconds = Math.max(0L, prefs.getLong(KEY_TOTAL_SECONDS, 0L));
        serviceSeconds = Math.max(0L, prefs.getLong(KEY_SERVICE_SECONDS, 0L));
        sessionSeconds = Math.max(0L, prefs.getLong(KEY_SESSION_SECONDS, 0L));
        reloadConfig(prefs);
        remainderMs = 0L;
        lastRunningAtMs = stoppedSinceMs = lastPersistedAtMs = -1L;
        engineRunning = false;
        lastRpm = null;
        dirty = false;
    }

    synchronized void save(SharedPreferences prefs) {
        save(prefs.edit());
    }

    private void save(SharedPreferences.Editor editor) {
        editor
                .putLong(KEY_TOTAL_SECONDS, totalSeconds)
                .putLong(KEY_SERVICE_SECONDS, serviceSeconds)
                .putLong(KEY_SESSION_SECONDS, sessionSeconds)
                .apply();
        dirty = false;
    }

    /** elapsedRealtime includes suspend, uptimeMillis excludes it. Compare only within one boot. */
    synchronized void checkWake(SharedPreferences prefs, long boot, long sleepMs) {
        long previousBoot = prefs.getLong(KEY_BOOT, -1L);
        long previousSleep = prefs.getLong(KEY_SLEEP_MS, -1L);
        long slept = sleepMs - previousSleep;
        // Ignore millisecond rounding between the two clock reads.
        if (previousBoot == boot && slept <= 1L) return;

        SharedPreferences.Editor edit = prefs.edit().putLong(KEY_BOOT, boot).putLong(KEY_SLEEP_MS, sleepMs);
        if (previousBoot >= 0 && (previousBoot != boot || slept > SESSION_RESET_SLEEP_MS)) {
            sessionSeconds = 0L;
            engineRunning = false;
            lastRpm = null;
            lastRunningAtMs = stoppedSinceMs = -1L;
            save(edit);
        } else {
            edit.apply();
        }
    }

    synchronized void reloadConfig(SharedPreferences prefs) {
        serviceIntervalHours = clampInterval(prefs.getInt(KEY_SERVICE_INTERVAL, DEFAULT_SERVICE_INTERVAL_HOURS));
    }

    /**
     * Records a new RPM sample at {@code nowElapsedMs}. Pass {@code null} when RPM could not be read
     * (ADB offline or VHAL unavailable). Returns {@code true} if the persisted counters should be flushed.
     */
    synchronized boolean onRpmSample(Double rpm, long nowElapsedMs) {
        lastRpm = rpm != null && Double.isFinite(rpm) && rpm >= 0 ? rpm : null;
        if (lastRpm != null && lastRpm >= RPM_RUNNING_THRESHOLD) {
            if (!engineRunning) {
                if (stoppedSinceMs >= 0L && nowElapsedMs - stoppedSinceMs >= SESSION_RESET_STOP_MS) {
                    sessionSeconds = 0L;
                    dirty = true;
                }
                engineRunning = true;
                stoppedSinceMs = -1L;
                lastRunningAtMs = nowElapsedMs;
                return dirty;
            }
            if (lastRunningAtMs >= 0L && nowElapsedMs > lastRunningAtMs) {
                long deltaMs = nowElapsedMs - lastRunningAtMs;
                if (deltaMs <= MAX_STEP_MS) {
                    remainderMs += deltaMs;
                    long wholeSeconds = remainderMs / 1_000L;
                    if (wholeSeconds > 0L) {
                        totalSeconds += wholeSeconds;
                        serviceSeconds += wholeSeconds;
                        sessionSeconds += wholeSeconds;
                        remainderMs -= wholeSeconds * 1_000L;
                        dirty = true;
                    }
                }
            }
            lastRunningAtMs = nowElapsedMs;
            if (dirty && (lastPersistedAtMs < 0L || nowElapsedMs - lastPersistedAtMs >= PERSIST_INTERVAL_MS)) {
                lastPersistedAtMs = nowElapsedMs;
                return true;
            }
            return false;
        } else {
            engineRunning = false;
            lastRunningAtMs = -1L;
            // An outage breaks the sampling interval, but cannot establish a five-minute stop.
            if (lastRpm == null) stoppedSinceMs = -1L;
            else if (stoppedSinceMs < 0L) stoppedSinceMs = nowElapsedMs;
            if (dirty) {
                lastPersistedAtMs = nowElapsedMs;
                return true;
            }
            return false;
        }
    }

    synchronized void setTotalHours(double hours, SharedPreferences prefs) {
        if (!Double.isFinite(hours) || hours < 0) return;
        totalSeconds = Math.round(hours * 3600.0);
        save(prefs);
    }

    synchronized void setServiceHours(double hours, SharedPreferences prefs) {
        if (!Double.isFinite(hours) || hours < 0) return;
        serviceSeconds = Math.round(hours * 3600.0);
        save(prefs);
    }

    synchronized void resetService(SharedPreferences prefs) {
        // Newest first. Persist the entry and the reset in the same preference edit.
        String entry = System.currentTimeMillis() + "," + totalSeconds + "," + serviceSeconds;
        String history = prefs.getString(KEY_SERVICE_HISTORY, "");
        serviceSeconds = 0L;
        save(prefs.edit().putString(KEY_SERVICE_HISTORY, history.isEmpty() ? entry : entry + "\n" + history));
    }

    static final class ServiceEntry {
        final long timestamp;
        final long totalSeconds;
        final long serviceSeconds;

        ServiceEntry(long timestamp, long totalSeconds, long serviceSeconds) {
            this.timestamp = timestamp;
            this.totalSeconds = totalSeconds;
            this.serviceSeconds = serviceSeconds;
        }
    }

    static List<ServiceEntry> serviceHistory(SharedPreferences prefs) {
        List<ServiceEntry> entries = new ArrayList<>();
        for (String line : prefs.getString(KEY_SERVICE_HISTORY, "").split("\n")) {
            String[] fields = line.split(",");
            if (fields.length != 3) continue;
            try {
                long time = Long.parseLong(fields[0]);
                long total = Long.parseLong(fields[1]);
                long service = Long.parseLong(fields[2]);
                if (time > 0 && total >= 0 && service >= 0) entries.add(new ServiceEntry(time, total, service));
            } catch (NumberFormatException ignored) {
                // A damaged row in an imported backup should not hide the rest of the log.
            }
        }
        return entries;
    }

    synchronized void resetSession(SharedPreferences prefs) {
        sessionSeconds = 0L;
        save(prefs);
    }

    synchronized Snapshot snapshot() {
        return new Snapshot(totalSeconds, serviceSeconds, sessionSeconds, serviceIntervalHours, engineRunning, lastRpm);
    }

    static int clampInterval(int hours) {
        return Math.max(MIN_SERVICE_INTERVAL_HOURS, Math.min(MAX_SERVICE_INTERVAL_HOURS, hours));
    }

    /** Hours with one decimal and a Russian decimal comma, such as {@code 64,5}. */
    static String formatHours(long seconds) {
        double hours = Math.max(0L, seconds) / 3600.0;
        return String.format(new Locale("ru", "RU"), "%.1f", hours);
    }

    /** Compact hours string such as {@code 64,5 ч} or {@code 0,0 ч}. */
    static String formatHoursDecimal(long seconds) {
        return formatHours(seconds) + " ч";
    }

    /** Duration string for a trip session: {@code 42 мин} or {@code 1 ч 18 мин}. */
    static String formatDuration(long seconds) {
        long clamped = Math.max(0L, seconds);
        long totalMinutes = clamped / 60L;
        long hours = totalMinutes / 60L;
        long minutes = totalMinutes % 60L;
        if (hours == 0L) return minutes + " мин";
        return hours + " ч " + minutes + " мин";
    }

    static final class Snapshot {
        final long totalSeconds;
        final long serviceSeconds;
        final long sessionSeconds;
        final int serviceIntervalHours;
        final boolean running;
        final Double lastRpm;

        Snapshot(long totalSeconds, long serviceSeconds, long sessionSeconds,
                 int serviceIntervalHours, boolean running, Double lastRpm) {
            this.totalSeconds = totalSeconds;
            this.serviceSeconds = serviceSeconds;
            this.sessionSeconds = sessionSeconds;
            this.serviceIntervalHours = serviceIntervalHours;
            this.running = running;
            this.lastRpm = lastRpm;
        }

        int serviceProgressPercent() {
            if (serviceIntervalHours <= 0) return 0;
            double ratio = (serviceSeconds / 3600.0) / serviceIntervalHours;
            return Math.max(0, Math.min(100, (int) Math.round(ratio * 100.0)));
        }

        boolean serviceOverdue() {
            return serviceSeconds >= serviceIntervalHours * 3600L;
        }
    }
}
