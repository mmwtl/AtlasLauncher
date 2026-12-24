package com.mmwtl.atlaslauncher;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import com.mmwtl.bars.BarOptions;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.GnssStatus;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;

import java.io.IOException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * Process-local telemetry hub for built-in info widgets, connectivity GPS status and engine-hours
 * tracking. Reads:
 * <ul>
 *   <li>ambient/cabin temperature, fuel percentage, fuel range, speed and gear via GInputBridge or ECarX {@code ISensor};</li>
 *   <li>drive-mode property via GInputBridge or ECarX {@code ICarFunction};</li>
 *   <li>CPU and RAM via {@link SystemMetricsSampler};</li>
 *   <li>engine RPM, drive gear step (D1..D8), and speed fallback via {@link VhalConnection} + {@link VhalTelemetry};</li>
 *   <li>GPS/GNSS satellite count via {@link LocationManager}.</li>
 * </ul>
 * Polls only what active desktop widgets (or the optional background engine-hours service) actually need.
 */
final class TelemetryHub {
    private static final String TAG = "AtlasTelemetry";

    // Demand bitmask passed by HomeActivity / EngineHoursService.
    static final int NEED_CAR_SENSORS = 1;
    static final int NEED_RAM = 1 << 1;
    static final int NEED_VHAL_RPM = 1 << 2;
    static final int NEED_SPEED = 1 << 3;
    static final int NEED_VHAL_COOLANT = 1 << 4;
    static final int NEED_VHAL_OIL = 1 << 5;
    static final int NEED_GEAR = 1 << 6;
    static final int NEED_DRIVE_MODE = 1 << 7;
    static final int NEED_GNSS = 1 << 8;
    static final int NEED_ENGINE_HOURS = 1 << 9;
    static final int NEED_CPU = 1 << 10;
    private static final int NEED_SYSTEM_METRICS = NEED_CPU | NEED_RAM;
    static final int NEED_CAR_ANY = NEED_CAR_SENSORS | NEED_SPEED | NEED_GEAR | NEED_DRIVE_MODE;
    static final int NEED_VHAL_LIVE = NEED_VHAL_RPM | NEED_VHAL_COOLANT | NEED_VHAL_OIL | NEED_GEAR;
    static final int NEED_VHAL_ANY = NEED_VHAL_LIVE | NEED_ENGINE_HOURS;

    // Verified ECarX / GInputBridge sensor IDs (from AtlasClimateWidget, AtlasAppWidget & G636 AdaptAPI).
    static final int SENSOR_TEMPERATURE_AMBIENT = 1_051_392;
    static final int SENSOR_TEMPERATURE_INDOOR = 1_051_648;
    static final int SENSOR_FUEL_PERCENTAGE = 4_211_968;
    static final int SENSOR_RANGE_FUEL = 1_054_720;
    /** ECarX {@code ISensor.SENSOR_TYPE_CAR_SPEED} (m/s). */
    static final int SENSOR_CAR_SPEED = 1_048_832;
    /** ECarX {@code ISensor.SENSOR_TYPE_CAR_SPEED_FROM_IPK} (cluster speedometer, m/s). */
    static final int SENSOR_CAR_SPEED_IPK = 1_055_232;
    /** ECarX {@code ISensor.SENSOR_TYPE_GEAR} (event codes {@code ISensorEvent.GEAR_*}). */
    static final int SENSOR_GEAR = 2_097_664;
    /** ECarX AdaptAPI {@code IDriveMode.DM_FUNC_DRIVE_MODE_SELECT} (0x22010100, global zone). */
    static final int PROP_DRIVE_MODE_SELECT = 570_491_136;

    // GInputBridge broadcast contract.
    private static final String GIB_PACKAGE = "com.salat.gbinder";
    private static final String GIB_GET_FLOAT_SENSOR = GIB_PACKAGE + ".GET_FLOAT_SENSOR";
    private static final String GIB_GET_INT_SENSOR = GIB_PACKAGE + ".GET_INT_SENSOR";
    private static final String GIB_LISTEN_SENSOR = GIB_PACKAGE + ".LISTEN_SENSOR_CHANGES";
    private static final String GIB_GET_INT_PROPERTY = GIB_PACKAGE + ".GET_INT_PROPERTY";
    private static final String GIB_LISTEN_PROPERTY = GIB_PACKAGE + ".LISTEN_PROPERTY_CHANGES";
    private static final String GIB_SENSOR_FLOAT_RESULT = GIB_PACKAGE + ".SENSOR_FLOAT_RESULT";
    private static final String GIB_SENSOR_FLOAT_CHANGED = GIB_PACKAGE + ".SENSOR_FLOAT_CHANGED";
    private static final String GIB_SENSOR_INT_RESULT = GIB_PACKAGE + ".SENSOR_INT_RESULT";
    private static final String GIB_SENSOR_INT_CHANGED = GIB_PACKAGE + ".SENSOR_INT_CHANGED";
    private static final String GIB_PROPERTY_INT_RESULT = GIB_PACKAGE + ".PROPERTY_INT_RESULT";
    private static final String GIB_PROPERTY_INT_CHANGED = GIB_PACKAGE + ".PROPERTY_INT_CHANGED";
    private static final int AREA_GLOBAL = Integer.MIN_VALUE;

    // SharedPreferences keys for telemetry settings.
    static final String KEY_ADB_ENABLED = "telemetry_adb_enabled";
    static final String KEY_ADB_HOST = "telemetry_adb_host";
    static final String KEY_ADB_PORT = "telemetry_adb_port";
    static final String KEY_ADB_POLL_MS = "telemetry_adb_poll_ms";
    static final String KEY_FUEL_MULTIPLIER = BarOptions.FUEL_MULTIPLIER;
    static final String KEY_FUEL_OFFSET = BarOptions.FUEL_OFFSET;
    static final String KEY_DRIVE_MODE_PROP_ID = "telemetry_drive_mode_prop_id";
    static final String KEY_DRIVE_MODE_AREA = "telemetry_drive_mode_area";
    static final String KEY_DRIVE_MODE_LABELS = "telemetry_drive_mode_labels";
    static final String KEY_CAR_DIRECT = "telemetry_car_direct";

    static final int DEFAULT_ADB_POLL_MS = 2_000;
    /** Low-cadence VHAL poll used when only engine hours are needed (desktop or background). */
    static final long ENGINE_HOURS_POLL_MS = 30_000L;
    private static final long SYSTEM_POLL_MS = 2_000L;
    private static final long GIB_REFRESH_MS = 60_000L;
    private static final long DIRECT_FAST_POLL_MS = 1_000L;
    private static final long DIRECT_SENSOR_POLL_MS = 5_000L;
    private static final long READING_STALE_MS = 150_000L;
    private static final long VHAL_STALE_MS = 20_000L;

    interface Listener {
        void onTelemetryUpdated(Snapshot snapshot);
    }

    private static volatile TelemetryHub instance;

    static TelemetryHub get(Context context) {
        if (instance == null) {
            synchronized (TelemetryHub.class) {
                if (instance == null) {
                    instance = new TelemetryHub(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    private final Context context;
    private final SharedPreferences prefs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final HandlerThread workerThread;
    private final Handler worker;
    private final SystemMetricsSampler systemSampler;
    private final Handler vhalWorker;
    private final VhalConnection connection;
    private final EngineHoursTracker engineHours;
    private final int bootCount;
    private final Set<Listener> listeners = new CopyOnWriteArraySet<>();

    // Active demands.
    private volatile int desktopDemand;
    private volatile boolean desktopVisible;
    private volatile boolean backgroundEngineHours;

    // Latest readings + timestamps (elapsedRealtime).
    private volatile Double ambientTempC;
    private volatile long ambientAt;
    private volatile Double indoorTempC;
    private volatile long indoorAt;
    private volatile Double fuelPercent;
    private volatile long fuelAt;
    private volatile long fuelReceivedAtMillis;
    private volatile Double fuelRangeKm;
    private volatile long fuelRangeAt;
    private volatile Integer driveModeRaw;
    private volatile long driveModeAt;
    private final MotionReadings motion = new MotionReadings();
    private long nextGibRefresh;

    // Speed and gear age independently. A successful RPM poll must never revive an old speed.
    static final class MotionReadings {
        static final long TTL_MS = 5_000L;
        private Integer clusterSpeed, carSpeed, vhalSpeed;
        private String carGear, vhalGear;
        private long clusterUntil, carUntil, speedUntil, carGearUntil, gearUntil;

        synchronized void setSpeed(int sensor, Integer value, long now) {
            if (sensor == SENSOR_CAR_SPEED_IPK) {
                clusterSpeed = value;
                clusterUntil = now + TTL_MS;
            } else {
                carSpeed = value;
                carUntil = now + TTL_MS;
            }
        }

        synchronized void setGear(String value, long now) {
            carGear = value;
            carGearUntil = now + TTL_MS;
        }

        synchronized void setVhalSpeed(Integer value, long now, long interval) {
            vhalSpeed = value;
            speedUntil = now + vhalLifetime(interval);
        }

        synchronized void setVhalGear(String value, long now, long interval) {
            vhalGear = value;
            gearUntil = now + vhalLifetime(interval);
        }

        private static long vhalLifetime(long interval) {
            // Allow time for the configured 5 s poll, never extend readings to the 30 s hours cadence.
            return interval == 5_000L ? 7_000L : TTL_MS;
        }

        synchronized Integer speed(long now, boolean allowVhal) {
            if (now < clusterUntil && clusterSpeed != null) return clusterSpeed;
            if (now < carUntil && carSpeed != null) return carSpeed;
            return allowVhal && now < speedUntil ? vhalSpeed : null;
        }

        synchronized String gear(long now, boolean allowVhal) {
            if (allowVhal && now < gearUntil && vhalGear != null) return vhalGear;
            return now < carGearUntil ? carGear : null;
        }

        synchronized long nextExpiry(long now) {
            long next = Long.MAX_VALUE;
            for (long end : new long[]{clusterUntil, carUntil, speedUntil, carGearUntil, gearUntil}) {
                if (end > now) next = Math.min(next, end);
            }
            return next;
        }
    }

    private SystemMetricsSampler.CpuTicks previousCpu;
    private volatile Object cpuRequest;
    private volatile boolean cpuUsesShell;
    private long retryShellAt;
    private volatile Integer cpuPercent;
    private volatile Integer ramPercent;

    private volatile Double rpm;
    private volatile Double coolantTempC;
    private volatile Double oilTempC;
    private volatile long vhalAt;
    private volatile boolean adbConnected;
    private volatile String adbStatus = "Отключён";

    private volatile int gnssUsed;
    private volatile int gnssVisible;
    private volatile boolean gnssFix;
    private boolean gnssRegistered;
    private boolean gibRegistered;

    private DirectSensorLink directLink;

    private final Runnable systemPollTask = new Runnable() {
        @Override public void run() {
            if (!desktopVisible || (desktopDemand & NEED_SYSTEM_METRICS) == 0) return;
            if ((desktopDemand & NEED_CPU) != 0) pollCpu();
            if ((desktopDemand & NEED_RAM) != 0) ramPercent = systemSampler.readRamPercent();
            notifyListeners();
            worker.postDelayed(this, SYSTEM_POLL_MS);
        }
    };

    private void pollCpu() {
        long now = SystemClock.elapsedRealtime();
        SystemMetricsSampler.CpuTicks direct = systemSampler.readCpuTicks(now);
        if (direct != null || !cpuShellEnabled()) {
            cpuRequest = null;
            retryShellAt = 0;
            if (cpuUsesShell) {
                cpuUsesShell = false;
                vhalWorker.post(this::closeIdleConnection);
            }
            acceptCpu(direct);
            return;
        }
        if (cpuRequest != null || now < retryShellAt) return;

        // Serialize shell access with VHAL without blocking RAM and vehicle sensors.
        cpuUsesShell = true;
        Object request = new Object();
        cpuRequest = request;
        vhalWorker.post(() -> {
            if (cpuRequest != request) return;
            SystemMetricsSampler.CpuTicks sample = null;
            try {
                if (cpuShellEnabled()) {
                    sample = SystemMetricsSampler.parseShellCpuTicks(connection.exec("head -n 1 /proc/stat", 2_000));
                }
            } catch (IOException error) {
                Log.d(TAG, "CPU fallback failed: " + error.getMessage());
            }
            SystemMetricsSampler.CpuTicks result = sample;
            worker.post(() -> {
                if (cpuRequest != request) return;
                cpuRequest = null;
                if (!cpuShellEnabled()) return;
                if (result == null) retryShellAt = SystemClock.elapsedRealtime() + 10_000L;
                acceptCpu(result);
                notifyListeners();
            });
        });
    }

    private boolean cpuShellEnabled() {
        return desktopVisible && (desktopDemand & NEED_CPU) != 0
                && prefs.getBoolean(KEY_ADB_ENABLED, false) && VhalConnection.isLocal(prefs);
    }

    private void closeIdleConnection() {
        if (!prefs.getBoolean(KEY_ADB_ENABLED, false)
                || ((effectiveDemand() & NEED_VHAL_ANY) == 0 && !(cpuUsesShell && cpuShellEnabled()))) {
            connection.close();
        }
    }

    private void acceptCpu(SystemMetricsSampler.CpuTicks sample) {
        cpuPercent = SystemMetricsSampler.cpuPercent(previousCpu, sample);
        previousCpu = sample;
    }

    private final Runnable carPollTask = new Runnable() {
        @Override public void run() {
            int demand = effectiveDemand();
            if ((demand & NEED_CAR_ANY) == 0) return;
            if (useDirectCar()) {
                pollDirectCar(demand);
                long delay = desktopVisible && (demand & (NEED_SPEED | NEED_GEAR)) != 0
                        ? DIRECT_FAST_POLL_MS : DIRECT_SENSOR_POLL_MS;
                worker.postDelayed(this, delay);
            } else {
                long now = SystemClock.elapsedRealtime();
                boolean refresh = now >= nextGibRefresh;
                requestGibSensors(demand, refresh);
                if (refresh) nextGibRefresh = now + GIB_REFRESH_MS;
                // LISTEN only reports changes. Refresh constant speed/gear before they expire.
                worker.postDelayed(this, (demand & (NEED_SPEED | NEED_GEAR)) != 0 ? 2_000L : GIB_REFRESH_MS);
            }
        }
    };

    private final Runnable vhalPollTask = new Runnable() {
        @Override public void run() {
            int demand = effectiveDemand();
            boolean adbEnabled = prefs.getBoolean(KEY_ADB_ENABLED, false);
            if (!adbEnabled || (demand & NEED_VHAL_ANY) == 0) {
                adbConnected = false;
                adbStatus = adbEnabled ? "Ожидание" : "Отключён";
                closeIdleConnection();
                return;
            }
            pollVhalOnce(demand);
            long interval = vhalPollIntervalMs(demand);
            vhalWorker.postDelayed(this, adbConnected ? interval : Math.max(5_000L, interval));
        }
    };

    private final BroadcastReceiver gibReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context ctx, Intent intent) {
            if (intent == null || useDirectCar()) return;
            String action = intent.getAction();
            if (GIB_SENSOR_FLOAT_RESULT.equals(action) || GIB_SENSOR_FLOAT_CHANGED.equals(action)) {
                Integer id = parseIntExtra(intent, "id");
                Double value = parseDoubleExtra(intent, "value");
                if (id != null && value != null) {
                    applyCarSensor(id, value);
                    notifyListeners();
                }
            } else if (GIB_SENSOR_INT_RESULT.equals(action) || GIB_SENSOR_INT_CHANGED.equals(action)) {
                Integer id = parseIntExtra(intent, "id");
                Integer value = parseIntExtra(intent, "value");
                if (id != null && value != null && id == SENSOR_GEAR) {
                    applyCarGear(value);
                    notifyListeners();
                }
            } else if (GIB_PROPERTY_INT_RESULT.equals(action) || GIB_PROPERTY_INT_CHANGED.equals(action)) {
                Integer id = parseIntExtra(intent, "id");
                Integer value = parseIntExtra(intent, "value");
                int drivePropId = configuredDriveModePropId();
                if (id != null && value != null && drivePropId != 0 && id == drivePropId) {
                    driveModeRaw = value;
                    driveModeAt = SystemClock.elapsedRealtime();
                    notifyListeners();
                }
            }
        }
    };

    private final GnssStatus.Callback gnssCallback = new GnssStatus.Callback() {
        @Override public void onSatelliteStatusChanged(GnssStatus status) {
            int total = status.getSatelliteCount();
            int used = 0;
            for (int i = 0; i < total; i++) {
                if (status.usedInFix(i)) used++;
            }
            gnssVisible = total;
            gnssUsed = used;
            gnssFix = used >= 4;
            notifyListeners();
        }

        @Override public void onStopped() {
            gnssVisible = 0;
            gnssUsed = 0;
            gnssFix = false;
            notifyListeners();
        }
    };

    private TelemetryHub(Context context) {
        this.context = context;
        this.prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        this.workerThread = new HandlerThread("AtlasTelemetry");
        this.workerThread.start();
        this.worker = new Handler(workerThread.getLooper());
        this.systemSampler = new SystemMetricsSampler(context);
        HandlerThread vhalThread = new HandlerThread("AtlasVhal");
        vhalThread.start();
        vhalWorker = new Handler(vhalThread.getLooper());
        connection = new VhalConnection(context, prefs);
        this.engineHours = new EngineHoursTracker(prefs);
        bootCount = Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, 0);
        checkWake();
    }

    private void checkWake() {
        engineHours.checkWake(prefs, bootCount, SystemClock.elapsedRealtime() - SystemClock.uptimeMillis());
    }

    void addListener(Listener listener) {
        listeners.add(listener);
    }

    void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    EngineHoursTracker engineHours() {
        return engineHours;
    }

    void setDesktopVisible(boolean visible, int demand) {
        if (visible) checkWake();
        this.desktopVisible = visible;
        this.desktopDemand = visible ? demand : 0;
        reconcile();
        if (visible) notifyListeners();
        else main.removeCallbacks(expireMotion);
    }

    void setBackgroundEngineHours(boolean active) {
        this.backgroundEngineHours = active;
        reconcile();
    }

    void onSettingsChanged() {
        worker.post(() -> {
            cpuRequest = null;
            retryShellAt = 0;
        });
        vhalWorker.post(connection::close);
        reconcile();
        notifyListeners();
    }

    /** Runs a one-shot diagnostic probe over ADB or Telnet and reports the result on the main thread. */
    void probeVhal(ProbeCallback callback) {
        vhalWorker.post(() -> {
            List<Integer> props = new ArrayList<>();
            props.add(VhalTelemetry.PROP_G636_ENGINE_RPM);
            props.add(VhalTelemetry.PROP_ENGINE_RPM);
            props.add(VhalTelemetry.PROP_PERF_VEHICLE_SPEED);
            props.add(VhalTelemetry.PROP_G636_SELECTOR);
            props.add(VhalTelemetry.PROP_G636_DRIVE_GEAR);
            props.add(VhalTelemetry.PROP_GEAR_SELECTION);
            try {
                String out = connection.exec(VhalTelemetry.buildBatchCommand(props), 5_000);
                Map<Integer, Double> values = VhalTelemetry.parseBatchOutput(out);
                StringBuilder summary = new StringBuilder("Подключено к ").append(connection.address());
                if (values.isEmpty()) {
                    summary.append("\nVHAL не вернул значений (проверьте наличие car_service / IVehicle).");
                } else {
                    Double resolvedRpm = VhalTelemetry.resolveRpm(values);
                    if (resolvedRpm != null) {
                        summary.append("\nОбороты: ").append(Math.round(resolvedRpm)).append(" об/мин");
                        if (values.containsKey(VhalTelemetry.PROP_G636_ENGINE_RPM)) {
                            summary.append(" (G636)");
                        }
                    }
                    if (values.containsKey(VhalTelemetry.PROP_PERF_VEHICLE_SPEED)) {
                        Integer kmh = VhalTelemetry.speedKmh(values.get(VhalTelemetry.PROP_PERF_VEHICLE_SPEED));
                        if (kmh != null) summary.append("\nСкорость: ").append(kmh).append(" км/ч");
                    }
                    String resolvedGear = VhalTelemetry.resolveGear(values);
                    if (resolvedGear != null) {
                        summary.append("\nПередача: ").append(resolvedGear);
                    }
                }
                String text = summary.toString();
                main.post(() -> callback.onResult(true, text));
            } catch (IOException error) {
                String text = "Ошибка подключения\n"
                        + (error.getMessage() != null ? error.getMessage() : error.getClass().getSimpleName());
                main.post(() -> callback.onResult(false, text));
            } finally {
                closeIdleConnection();
            }
        });
    }

    interface ProbeCallback {
        void onResult(boolean ok, String message);
    }

    Snapshot snapshot() {
        long now = SystemClock.elapsedRealtime();
        long staleMs = Math.max(VHAL_STALE_MS, vhalPollIntervalMs(effectiveDemand()) * 2L + 10_000L);
        boolean vhalFresh = vhalAt > 0 && now - vhalAt <= staleMs;
        float mult = fuelMultiplier(prefs);
        float offset = fuelOffset(prefs);
        Double freshFuelPct = isFresh(fuelAt, now) ? fuelPercent : null;
        FuelCalculator fuel = FuelCalculator.of(freshFuelPct, mult, offset);
        Integer range = isFresh(fuelRangeAt, now) ? FuelCalculator.rangeKm(fuelRangeKm) : null;
        String modeLabel = isFresh(driveModeAt, now) ? formatDriveMode(driveModeRaw) : null;
        boolean connected = adbConnected && prefs.getBoolean(KEY_ADB_ENABLED, false);
        return new Snapshot(
                isFresh(ambientAt, now) ? ambientTempC : null,
                isFresh(indoorAt, now) ? indoorTempC : null,
                fuel,
                freshFuelPct,
                freshFuelPct != null ? fuelReceivedAtMillis : 0L,
                range,
                cpuPercent,
                ramPercent,
                connected && vhalFresh ? rpm : null,
                motion.speed(now, connected),
                vhalFresh ? coolantTempC : null,
                vhalFresh ? oilTempC : null,
                motion.gear(now, connected),
                modeLabel,
                connected,
                adbStatus,
                gnssUsed,
                gnssVisible,
                gnssFix,
                engineHours.snapshot()
        );
    }

    static float fuelMultiplier(SharedPreferences prefs) {
        float value = prefs.getFloat(KEY_FUEL_MULTIPLIER, FuelCalculator.DEFAULT_MULTIPLIER);
        return FuelCalculator.isValid(value, FuelCalculator.DEFAULT_OFFSET) ? value : FuelCalculator.DEFAULT_MULTIPLIER;
    }

    static float fuelOffset(SharedPreferences prefs) {
        float value = prefs.getFloat(KEY_FUEL_OFFSET, FuelCalculator.DEFAULT_OFFSET);
        return FuelCalculator.isValid(FuelCalculator.DEFAULT_MULTIPLIER, value) ? value : FuelCalculator.DEFAULT_OFFSET;
    }

    private int effectiveDemand() {
        int demand = desktopVisible ? desktopDemand : 0;
        if (backgroundEngineHours && prefs.getBoolean(KEY_ADB_ENABLED, false)) {
            demand |= NEED_ENGINE_HOURS;
        }
        return demand;
    }

    private long vhalPollIntervalMs(int demand) {
        if (desktopVisible && (demand & NEED_VHAL_LIVE) != 0) {
            return Math.max(1_000L, prefs.getInt(KEY_ADB_POLL_MS, DEFAULT_ADB_POLL_MS));
        }
        return ENGINE_HOURS_POLL_MS;
    }

    private void reconcile() {
        int demand = effectiveDemand();
        updateGnss(desktopVisible && (desktopDemand & NEED_GNSS) != 0);
        worker.post(() -> {
            // System metrics
            worker.removeCallbacks(systemPollTask);
            if (!desktopVisible || (desktopDemand & NEED_CPU) == 0) {
                cpuRequest = null;
                cpuUsesShell = false;
                acceptCpu(null);
            }
            if (!desktopVisible || (desktopDemand & NEED_RAM) == 0) ramPercent = null;
            if (desktopVisible && (desktopDemand & NEED_SYSTEM_METRICS) != 0) {
                worker.post(systemPollTask);
            }

            // Car sensors (GIB / Direct ECarX)
            worker.removeCallbacks(carPollTask);
            boolean needCar = (demand & NEED_CAR_ANY) != 0;
            if (needCar) {
                nextGibRefresh = 0L;
                if (!useDirectCar()) ensureGibReceiver(true);
                else ensureGibReceiver(false);
                worker.post(carPollTask);
            } else {
                ensureGibReceiver(false);
            }
        });
        vhalWorker.post(() -> {
            vhalWorker.removeCallbacks(vhalPollTask);
            boolean adbEnabled = prefs.getBoolean(KEY_ADB_ENABLED, false);
            if (!adbEnabled || (demand & (NEED_ENGINE_HOURS | NEED_VHAL_RPM)) == 0) {
                // Leaving HOME without background tracking breaks the pair of RPM samples.
                if (rpm != null) recordRpm(null, SystemClock.elapsedRealtime());
            }
            if (adbEnabled && (demand & NEED_VHAL_ANY) != 0) {
                vhalWorker.post(vhalPollTask);
            } else {
                adbConnected = false;
                adbStatus = adbEnabled ? "Ожидание" : "Отключён";
                closeIdleConnection();
            }
        });
    }

    static boolean directPreferred(SharedPreferences prefs) {
        // Older backups may contain only the gesture preference. An explicit System choice wins.
        return prefs.getBoolean(KEY_CAR_DIRECT, prefs.getBoolean(HomeActivity.GESTURES_DIRECT, true));
    }

    private boolean useDirectCar() {
        return directPreferred(prefs) && DirectCar.available();
    }

    private int configuredDriveModePropId() {
        String raw = prefs.getString(KEY_DRIVE_MODE_PROP_ID, "");
        if (raw == null || raw.trim().isEmpty()) return PROP_DRIVE_MODE_SELECT;
        int parsed = VhalTelemetry.parsePropertyId(raw);
        return parsed == -1 ? PROP_DRIVE_MODE_SELECT : parsed;
    }

    private int configuredDriveModeArea() {
        String raw = prefs.getString(KEY_DRIVE_MODE_AREA, "");
        if (raw == null || raw.trim().isEmpty()) return AREA_GLOBAL;
        int parsed = VhalTelemetry.parsePropertyId(raw);
        return parsed == -1 ? AREA_GLOBAL : parsed;
    }

    private String formatDriveMode(Integer raw) {
        if (raw == null || raw < 0 || raw == 255) return null;
        String custom = prefs.getString(KEY_DRIVE_MODE_LABELS, "");
        Map<Integer, String> map = parseDriveModeLabels(custom);
        String named = map.get(raw);
        if (named != null) return named;
        String builtin = defaultDriveModeLabel(raw);
        return builtin != null ? builtin : "#" + raw;
    }

    /** Built-in labels for ECarX {@code IDriveMode.DRIVE_MODE_SELECTION_*} and raw PA codes 1..14. */
    static String defaultDriveModeLabel(int raw) {
        switch (raw) {
            case 255: return null;
            case 570_491_137: case 1: case 570_491_152: return "Эко";
            case 570_491_138: case 2: return "Комфорт";
            case 570_491_139: case 3: return "Спорт";
            case 570_491_200: case 4: return "Индивид.";
            case 570_491_155: case 5: return "Внедорожн.";
            case 570_491_158: case 6: return "Интеллект.";
            case 570_491_157: case 7: return "Спорт+";
            case 570_491_142: case 8: return "Электро";
            case 570_491_143: case 9: return "Гибрид";
            case 570_491_144: case 10: return "Мощность";
            case 570_491_145: case 11: return "Снег";
            case 570_491_149: case 12: return "Песок";
            case 570_491_146: case 13: return "Грязь";
            case 570_491_147: case 14: return "Камни";
            case 570_491_140: return "XC";
            case 570_491_141: return "Спуск";
            case 570_491_148: return "PHEV";
            case 570_491_150: return "AWD";
            case 570_491_151: return "Экономия";
            case 570_491_153: return "Обычный";
            case 570_491_154: return "eAWD";
            case 570_491_156: return "Эко+";
            default: return null;
        }
    }

    /** Parses {@code "0=Eco,1=Comfort,2=Sport"} style custom mappings for drive mode enum codes. */
    static Map<Integer, String> parseDriveModeLabels(String raw) {
        if (raw == null || raw.trim().isEmpty()) return Collections.emptyMap();
        Map<Integer, String> result = new HashMap<>();
        for (String entry : raw.split("[,;\\n]")) {
            int eq = entry.indexOf('=');
            if (eq <= 0 || eq >= entry.length() - 1) continue;
            int code = VhalTelemetry.parsePropertyId(entry.substring(0, eq).trim());
            String label = entry.substring(eq + 1).trim();
            if (code != -1 && !label.isEmpty()) result.put(code, label);
        }
        return result;
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    @SuppressWarnings("deprecation")
    private void ensureGibReceiver(boolean register) {
        if (register == gibRegistered) return;
        if (register) {
            IntentFilter filter = new IntentFilter();
            filter.addAction(GIB_SENSOR_FLOAT_RESULT);
            filter.addAction(GIB_SENSOR_FLOAT_CHANGED);
            filter.addAction(GIB_SENSOR_INT_RESULT);
            filter.addAction(GIB_SENSOR_INT_CHANGED);
            filter.addAction(GIB_PROPERTY_INT_RESULT);
            filter.addAction(GIB_PROPERTY_INT_CHANGED);
            try {
                if (Build.VERSION.SDK_INT >= 33) {
                    context.registerReceiver(gibReceiver, filter, Context.RECEIVER_EXPORTED);
                } else {
                    context.registerReceiver(gibReceiver, filter);
                }
                gibRegistered = true;
            } catch (RuntimeException error) {
                Log.w(TAG, "Cannot register GIB receiver", error);
            }
        } else {
            try {
                context.unregisterReceiver(gibReceiver);
            } catch (IllegalArgumentException ignored) {
            }
            gibRegistered = false;
        }
    }

    private void requestGibSensors(int demand, boolean refresh) {
        if (refresh && (demand & NEED_CAR_SENSORS) != 0) {
            int[] sensors = {SENSOR_TEMPERATURE_AMBIENT, SENSOR_TEMPERATURE_INDOOR,
                    SENSOR_FUEL_PERCENTAGE, SENSOR_RANGE_FUEL};
            for (int id : sensors) {
                sendGib(new Intent(GIB_LISTEN_SENSOR).setPackage(GIB_PACKAGE).putExtra("id", id));
                sendGib(new Intent(GIB_GET_FLOAT_SENSOR).setPackage(GIB_PACKAGE).putExtra("id", id));
            }
        }
        if ((demand & NEED_SPEED) != 0) {
            int[] speedSensors = {SENSOR_CAR_SPEED_IPK, SENSOR_CAR_SPEED};
            for (int id : speedSensors) {
                if (refresh) sendGib(new Intent(GIB_LISTEN_SENSOR).setPackage(GIB_PACKAGE).putExtra("id", id));
                sendGib(new Intent(GIB_GET_FLOAT_SENSOR).setPackage(GIB_PACKAGE).putExtra("id", id));
            }
        }
        if ((demand & NEED_GEAR) != 0) {
            if (refresh) sendGib(new Intent(GIB_LISTEN_SENSOR).setPackage(GIB_PACKAGE).putExtra("id", SENSOR_GEAR));
            sendGib(new Intent(GIB_GET_INT_SENSOR).setPackage(GIB_PACKAGE).putExtra("id", SENSOR_GEAR));
        }
        int driveProp = configuredDriveModePropId();
        if (refresh && (demand & NEED_DRIVE_MODE) != 0 && driveProp != 0 && driveProp != -1) {
            int area = configuredDriveModeArea();
            sendGib(new Intent(GIB_LISTEN_PROPERTY).setPackage(GIB_PACKAGE)
                    .putExtra("id", driveProp).putExtra("area", area));
            sendGib(new Intent(GIB_GET_INT_PROPERTY).setPackage(GIB_PACKAGE)
                    .putExtra("id", driveProp).putExtra("area", area));
        }
    }

    private void sendGib(Intent intent) {
        try {
            context.sendBroadcast(intent);
        } catch (RuntimeException error) {
            Log.w(TAG, "Cannot send GIB broadcast " + intent.getAction(), error);
        }
    }

    private void pollDirectCar(int demand) {
        if (directLink == null) directLink = DirectSensorLink.connect(context);
        if (directLink == null) return;
        if ((demand & NEED_CAR_SENSORS) != 0) {
            int[] sensors = {SENSOR_TEMPERATURE_AMBIENT, SENSOR_TEMPERATURE_INDOOR,
                    SENSOR_FUEL_PERCENTAGE, SENSOR_RANGE_FUEL};
            for (int id : sensors) {
                Float value = directLink.getFloatSensor(id);
                if (value != null && Float.isFinite(value)) {
                    applyCarSensor(id, value.doubleValue());
                }
            }
        }
        if ((demand & NEED_SPEED) != 0) {
            Float ipk = directLink.getFloatSensor(SENSOR_CAR_SPEED_IPK);
            if (ipk != null && Float.isFinite(ipk) && ipk >= 0f && ipk != Float.MIN_VALUE) {
                applyCarSensor(SENSOR_CAR_SPEED_IPK, ipk.doubleValue());
            } else {
                motion.setSpeed(SENSOR_CAR_SPEED_IPK, null, SystemClock.elapsedRealtime());
                Float raw = directLink.getFloatSensor(SENSOR_CAR_SPEED);
                if (raw != null && Float.isFinite(raw) && raw >= 0f && raw != Float.MIN_VALUE) {
                    applyCarSensor(SENSOR_CAR_SPEED, raw.doubleValue());
                }
            }
        }
        if ((demand & NEED_GEAR) != 0) {
            Integer rawGear = directLink.getEventSensor(SENSOR_GEAR);
            if (rawGear != null) {
                applyCarGear(rawGear);
            }
        }
        int driveProp = configuredDriveModePropId();
        if ((demand & NEED_DRIVE_MODE) != 0 && driveProp != 0 && driveProp != -1) {
            Integer val = directLink.getIntProperty(driveProp, configuredDriveModeArea());
            if (val != null) {
                driveModeRaw = val;
                driveModeAt = SystemClock.elapsedRealtime();
            }
        }
        notifyListeners();
    }

    private void applyCarSensor(int id, double value) {
        long now = SystemClock.elapsedRealtime();
        if (id == SENSOR_TEMPERATURE_AMBIENT) {
            ambientTempC = value;
            ambientAt = now;
        } else if (id == SENSOR_TEMPERATURE_INDOOR) {
            indoorTempC = value;
            indoorAt = now;
        } else if (id == SENSOR_FUEL_PERCENTAGE) {
            fuelPercent = value;
            fuelAt = now;
            fuelReceivedAtMillis = System.currentTimeMillis();
        } else if (id == SENSOR_RANGE_FUEL) {
            fuelRangeKm = value;
            fuelRangeAt = now;
        } else if (id == SENSOR_CAR_SPEED_IPK || id == SENSOR_CAR_SPEED) {
            if (value >= 0.0 && value != Float.MIN_VALUE) {
                motion.setSpeed(id, VhalTelemetry.speedKmh(value), now);
            }
        }
    }

    private void applyCarGear(int rawGear) {
        String formatted = formatEcarxGear(rawGear);
        if (formatted != null) motion.setGear(formatted, SystemClock.elapsedRealtime());
    }

    /** Formats ECarX {@code ISensorEvent.GEAR_*} event codes to P/R/N/D/M1..M10. */
    static String formatEcarxGear(int code) {
        switch (code) {
            case 2_097_712: return "P"; // GEAR_PARK
            case 2_097_728: return "R"; // GEAR_REVERSE
            case 2_097_680: return "N"; // GEAR_NEUTRAL
            case 2_097_696: return "D"; // GEAR_DRIVE
            default:
                if (code >= 2_097_665 && code <= 2_097_674) {
                    return "M" + (code - 2_097_664); // GEAR_FIRST..GEAR_TENTH
                }
                return null;
        }
    }

    private void recordRpm(Double value, long now) {
        checkWake();
        rpm = value;
        if (engineHours.onRpmSample(value, now)) engineHours.save(prefs);
    }

    private void pollVhalOnce(int demand) {
        long now = SystemClock.elapsedRealtime();
        List<Integer> props = new ArrayList<>();
        boolean wantRpm = (demand & (NEED_VHAL_RPM | NEED_ENGINE_HOURS)) != 0;
        if (wantRpm) {
            props.add(VhalTelemetry.PROP_G636_ENGINE_RPM);
            props.add(VhalTelemetry.PROP_ENGINE_RPM);
        }
        boolean wantVhalSpeed = (demand & NEED_SPEED) != 0
                && motion.speed(now, false) == null;
        if (wantVhalSpeed) props.add(VhalTelemetry.PROP_PERF_VEHICLE_SPEED);
        if ((demand & NEED_VHAL_COOLANT) != 0) props.add(VhalTelemetry.PROP_ENGINE_COOLANT_TEMP);
        if ((demand & NEED_VHAL_OIL) != 0) props.add(VhalTelemetry.PROP_ENGINE_OIL_TEMP);
        if ((demand & NEED_GEAR) != 0) {
            props.add(VhalTelemetry.PROP_G636_SELECTOR);
            props.add(VhalTelemetry.PROP_G636_DRIVE_GEAR);
            props.add(VhalTelemetry.PROP_GEAR_SELECTION);
        }
        if (props.isEmpty()) return;

        try {
            String output = connection.exec(VhalTelemetry.buildBatchCommand(props), 3_500);
            if (!prefs.getBoolean(KEY_ADB_ENABLED, false) || demand != effectiveDemand()) return;
            now = SystemClock.elapsedRealtime();
            Map<Integer, Double> parsed = VhalTelemetry.parseBatchOutput(output);
            adbConnected = true;
            adbStatus = connection.address() + (parsed.isEmpty() ? " · Нет данных VHAL" : " · VHAL доступен");
            vhalAt = now;
            if (wantRpm) recordRpm(VhalTelemetry.resolveRpm(parsed), now);
            if (wantVhalSpeed) {
                motion.setVhalSpeed(VhalTelemetry.speedKmh(parsed.get(VhalTelemetry.PROP_PERF_VEHICLE_SPEED)),
                        now, vhalPollIntervalMs(demand));
            }
            if ((demand & NEED_VHAL_COOLANT) != 0) {
                coolantTempC = parsed.get(VhalTelemetry.PROP_ENGINE_COOLANT_TEMP);
            }
            if ((demand & NEED_VHAL_OIL) != 0) {
                oilTempC = parsed.get(VhalTelemetry.PROP_ENGINE_OIL_TEMP);
            }
            if ((demand & NEED_GEAR) != 0) {
                motion.setVhalGear(VhalTelemetry.resolveGear(parsed), now, vhalPollIntervalMs(demand));
            }
        } catch (IOException error) {
            adbConnected = false;
            adbStatus = "Нет связи";
            if (wantRpm) recordRpm(null, SystemClock.elapsedRealtime());
            Log.d(TAG, "VHAL poll failed: " + error.getMessage());
        }
        notifyListeners();
    }

    @SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    private void updateGnss(boolean needed) {
        LocationManager lm = context.getSystemService(LocationManager.class);
        if (lm == null) return;
        boolean granted = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        boolean want = needed && granted;
        if (want == gnssRegistered) return;
        if (want) {
            try {
                lm.registerGnssStatusCallback(gnssCallback, main);
                gnssRegistered = true;
            } catch (RuntimeException error) {
                Log.w(TAG, "Cannot register GNSS callback", error);
            }
        } else {
            try {
                lm.unregisterGnssStatusCallback(gnssCallback);
            } catch (RuntimeException ignored) {
            }
            gnssRegistered = false;
            gnssVisible = 0;
            gnssUsed = 0;
            gnssFix = false;
        }
    }

    private boolean updatePending;
    private final Runnable expireMotion = this::dispatchUpdate;

    /** Batch replies from the same GIB request without postponing delivery during a stream of events. */
    synchronized void notifyListeners() {
        if (!desktopVisible || listeners.isEmpty() || updatePending) return;
        updatePending = true;
        main.postDelayed(() -> {
            synchronized (TelemetryHub.this) {
                updatePending = false;
            }
            dispatchUpdate();
        }, 60L);
    }

    private void dispatchUpdate() {
        main.removeCallbacks(expireMotion);
        if (!desktopVisible || listeners.isEmpty()) return;
        // Expire the last value even when there are no other sensors or the worker is blocked.
        long now = SystemClock.elapsedRealtime();
        long next = motion.nextExpiry(now);
        if (next != Long.MAX_VALUE) main.postDelayed(expireMotion, next - now);
        Snapshot snap = snapshot();
        for (Listener listener : listeners) listener.onTelemetryUpdated(snap);
    }

    private static boolean isFresh(long timestamp, long now) {
        return timestamp > 0 && now >= timestamp && now - timestamp <= READING_STALE_MS;
    }

    @SuppressWarnings("deprecation")
    private static Object rawExtra(Intent intent, String key) {
        try {
            Bundle extras = intent.getExtras();
            return extras == null ? null : extras.get(key);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static Integer parseIntExtra(Intent intent, String key) {
        Object raw = rawExtra(intent, key);
        if (raw == null) return null;
        try {
            return Integer.parseInt(raw.toString().trim());
        } catch (NumberFormatException ignored) {
            try {
                double d = Double.parseDouble(raw.toString().trim());
                return Double.isFinite(d) ? (int) Math.round(d) : null;
            } catch (NumberFormatException ignored2) {
                return null;
            }
        }
    }

    private static Double parseDoubleExtra(Intent intent, String key) {
        Object raw = rawExtra(intent, key);
        if (raw == null) return null;
        try {
            double d = Double.parseDouble(raw.toString().trim());
            return Double.isFinite(d) ? d : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    /** Reflection adapter for ECarX {@code ISensor} and {@code ICarFunction} without bundling OEM jars. */
    private static final class DirectSensorLink {
        private static final String CAR = "com.ecarx.xui.adaptapi.car.Car";
        private static final String ICAR = "com.ecarx.xui.adaptapi.car.ICar";
        private static final String SENSOR = "com.ecarx.xui.adaptapi.car.sensor.ISensor";
        private static final String FUNCTION = "com.ecarx.xui.adaptapi.car.base.ICarFunction";

        private final Context context;
        private final Method create;
        private final Method getSensorManager;
        private final Method getFunctionManager;
        private final Method getSensorLatestValue;
        private final Method getSensorEvent;
        private final Method getIntZoned;
        private Object car;
        private Object sensors;
        private Object functions;

        private DirectSensorLink(Context context) throws ReflectiveOperationException {
            this.context = context;
            create = Class.forName(CAR).getMethod("create", Context.class);
            Class<?> iCar = Class.forName(ICAR);
            getSensorManager = iCar.getMethod("getSensorManager");
            getFunctionManager = iCar.getMethod("getICarFunction");
            Class<?> iSensor = Class.forName(SENSOR);
            getSensorLatestValue = iSensor.getMethod("getSensorLatestValue", int.class);
            getSensorEvent = iSensor.getMethod("getSensorEvent", int.class);
            getIntZoned = Class.forName(FUNCTION).getMethod("getFunctionValue", int.class, int.class);
        }

        static DirectSensorLink connect(Context context) {
            try {
                return new DirectSensorLink(context);
            } catch (ReflectiveOperationException | LinkageError ignored) {
                return null;
            }
        }

        Float getFloatSensor(int id) {
            try {
                ensure();
                if (sensors == null) return null;
                Object value = getSensorLatestValue.invoke(sensors, id);
                return value instanceof Number ? ((Number) value).floatValue() : null;
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                return null;
            }
        }

        Integer getEventSensor(int id) {
            try {
                ensure();
                if (sensors == null) return null;
                Object value = getSensorEvent.invoke(sensors, id);
                return value instanceof Number ? ((Number) value).intValue() : null;
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                return null;
            }
        }

        Integer getIntProperty(int id, int area) {
            try {
                ensure();
                if (functions == null) return null;
                Object value = getIntZoned.invoke(functions, id, area);
                return value instanceof Number ? ((Number) value).intValue() : null;
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                return null;
            }
        }

        private void ensure() throws ReflectiveOperationException {
            if (car == null) car = create.invoke(null, context);
            if (car != null && sensors == null) sensors = getSensorManager.invoke(car);
            if (car != null && functions == null) functions = getFunctionManager.invoke(car);
        }
    }

    static final class Snapshot {
        final Double ambientTempC;
        final Double indoorTempC;
        final FuelCalculator fuel;
        final Double fuelSensorPercent;
        final long fuelReceivedAtMillis;
        final Integer fuelRangeKm;
        final Integer cpuPercent;
        final Integer ramPercent;
        final Double rpm;
        final Integer speedKmh;
        final Double coolantTempC;
        final Double oilTempC;
        final String gear;
        final String driveMode;
        final boolean adbConnected;
        final String adbStatus;
        final int gnssUsed;
        final int gnssVisible;
        final boolean gnssFix;
        final EngineHoursTracker.Snapshot engineHours;

        Snapshot(Double ambientTempC, Double indoorTempC, FuelCalculator fuel, Double fuelSensorPercent,
                 Integer fuelRangeKm, Integer cpuPercent, Integer ramPercent, Double rpm, Integer speedKmh,
                 Double coolantTempC, Double oilTempC, String gear, String driveMode, boolean adbConnected,
                 String adbStatus, int gnssUsed, int gnssVisible, boolean gnssFix,
                 EngineHoursTracker.Snapshot engineHours) {
            this(ambientTempC, indoorTempC, fuel, fuelSensorPercent, 0L, fuelRangeKm, cpuPercent, ramPercent,
                    rpm, speedKmh, coolantTempC, oilTempC, gear, driveMode, adbConnected, adbStatus,
                    gnssUsed, gnssVisible, gnssFix, engineHours);
        }

        Snapshot(Double ambientTempC, Double indoorTempC, FuelCalculator fuel, Double fuelSensorPercent,
                 long fuelReceivedAtMillis, Integer fuelRangeKm, Integer cpuPercent, Integer ramPercent,
                 Double rpm, Integer speedKmh, Double coolantTempC, Double oilTempC, String gear,
                 String driveMode, boolean adbConnected, String adbStatus, int gnssUsed, int gnssVisible,
                 boolean gnssFix, EngineHoursTracker.Snapshot engineHours) {
            this.ambientTempC = ambientTempC;
            this.indoorTempC = indoorTempC;
            this.fuel = fuel;
            this.fuelSensorPercent = fuelSensorPercent;
            this.fuelReceivedAtMillis = fuelReceivedAtMillis;
            this.fuelRangeKm = fuelRangeKm;
            this.cpuPercent = cpuPercent;
            this.ramPercent = ramPercent;
            this.rpm = rpm;
            this.speedKmh = speedKmh;
            this.coolantTempC = coolantTempC;
            this.oilTempC = oilTempC;
            this.gear = gear;
            this.driveMode = driveMode;
            this.adbConnected = adbConnected;
            this.adbStatus = adbStatus;
            this.gnssUsed = gnssUsed;
            this.gnssVisible = gnssVisible;
            this.gnssFix = gnssFix;
            this.engineHours = engineHours;
        }
    }
}
