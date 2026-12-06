package com.mmwtl.atlaslauncher;

import android.content.SharedPreferences;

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
    static final String KEY_SERVICE_INTERVAL = "engine_hours_service_interval";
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

    static EngineHoursTracker load(SharedPreferences prefs) {
        return new EngineHoursTracker(
                prefs.getLong(KEY_TOTAL_SECONDS, 0L),
                prefs.getLong(KEY_SERVICE_SECONDS, 0L),
                prefs.getLong(KEY_SESSION_SECONDS, 0L),
                prefs.getInt(KEY_SERVICE_INTERVAL, DEFAULT_SERVICE_INTERVAL_HOURS)
        );
    }

    synchronized void save(SharedPreferences prefs) {
        prefs.edit()
                .putLong(KEY_TOTAL_SECONDS, totalSeconds)
                .putLong(KEY_SERVICE_SECONDS, serviceSeconds)
                .putLong(KEY_SESSION_SECONDS, sessionSeconds)
                .putInt(KEY_SERVICE_INTERVAL, serviceIntervalHours)
                .apply();
        dirty = false;
    }

    synchronized void reloadConfig(SharedPreferences prefs) {
        serviceIntervalHours = clampInterval(prefs.getInt(KEY_SERVICE_INTERVAL, DEFAULT_SERVICE_INTERVAL_HOURS));
    }

    /**
     * Records a new RPM sample at {@code nowElapsedMs}. Pass {@code null} when RPM could not be read
     * (ADB offline or VHAL unavailable). Returns {@code true} if the persisted counters should be flushed.
     */
    synchronized boolean onRpmSample(Double rpm, long nowElapsedMs) {
        lastRpm = rpm;
        boolean runningNow = rpm != null && Double.isFinite(rpm) && rpm >= RPM_RUNNING_THRESHOLD;
        if (runningNow) {
            if (!engineRunning) {
                if (stoppedSinceMs >= 0L && nowElapsedMs - stoppedSinceMs >= SESSION_RESET_STOP_MS) {
                    sessionSeconds = 0L;
                }
                engineRunning = true;
                stoppedSinceMs = -1L;
                lastRunningAtMs = nowElapsedMs;
                return false;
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
            boolean wasRunning = engineRunning;
            engineRunning = false;
            lastRunningAtMs = -1L;
            if (wasRunning) {
                stoppedSinceMs = nowElapsedMs;
                if (dirty) {
                    lastPersistedAtMs = nowElapsedMs;
                    return true;
                }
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
        serviceSeconds = 0L;
        save(prefs);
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
