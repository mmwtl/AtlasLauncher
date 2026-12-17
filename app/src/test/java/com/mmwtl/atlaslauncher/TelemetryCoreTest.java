package com.mmwtl.atlaslauncher;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;

import org.junit.Test;

import java.io.File;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

public class TelemetryCoreTest {
    @Test
    public void autoIsDefaultButExplicitLegacyEndpointsSurviveUpgrade() {
        Map<String, Object> values = new HashMap<>();
        SharedPreferences prefs = preferences(values);
        assertEquals(VhalConnection.AUTO, VhalConnection.mode(prefs));
        values.put(TelemetryHub.KEY_ADB_PORT, 5555);
        assertEquals(VhalConnection.ATLAS, VhalConnection.mode(prefs));
        values.put(TelemetryHub.KEY_ADB_PORT, 7777);
        assertEquals(VhalConnection.PREFACE, VhalConnection.mode(prefs));
        values.put(TelemetryHub.KEY_ADB_HOST, "example.test");
        assertEquals(VhalConnection.CUSTOM, VhalConnection.mode(prefs));
        values.put(VhalConnection.KEY_MODE, VhalConnection.AUTO);
        assertEquals(VhalConnection.AUTO, VhalConnection.mode(prefs));
    }

    @Test
    public void sharedCarSourceDefaultsToDirectAndPrefersSystemOverLegacyGestures() {
        Map<String, Object> values = new HashMap<>();
        SharedPreferences prefs = preferences(values);
        assertTrue(TelemetryHub.directPreferred(prefs));
        values.put(HomeActivity.GESTURES_DIRECT, false);
        assertFalse(TelemetryHub.directPreferred(prefs));
        values.put(TelemetryHub.KEY_CAR_DIRECT, true);
        assertTrue(TelemetryHub.directPreferred(prefs));
        values.put(HomeActivity.GESTURES_DIRECT, true);
        values.put(TelemetryHub.KEY_CAR_DIRECT, false);
        assertFalse(TelemetryHub.directPreferred(prefs));
    }

    @Test
    public void engineHoursAccumulatesRunningTimeAndCapsSleepGaps() {
        EngineHoursTracker tracker = new EngineHoursTracker(3600L, 1800L, 0L, 250);
        // Idle and starter cranking (~300 rpm on G636) below threshold do not count.
        tracker.onRpmSample(0.0, 1_000L);
        tracker.onRpmSample(297.0, 4_000L);
        assertFalse(tracker.snapshot().running);
        assertEquals(3600L, tracker.snapshot().totalSeconds);

        // Engine starts and runs for 5 seconds at fast cadence, then 30 seconds at low cadence.
        tracker.onRpmSample(850.0, 10_000L);
        assertTrue(tracker.snapshot().running);
        tracker.onRpmSample(900.0, 12_500L);
        tracker.onRpmSample(800.0, 15_000L);
        tracker.onRpmSample(810.0, 45_000L);
        assertEquals(3635L, tracker.snapshot().totalSeconds);
        assertEquals(1835L, tracker.snapshot().serviceSeconds);
        assertEquals(35L, tracker.snapshot().sessionSeconds);

        // Huge gap (e.g. head unit slept for 2 hours) must not inflate counters.
        tracker.onRpmSample(820.0, 45_000L + 7_200_000L);
        assertEquals(3635L, tracker.snapshot().totalSeconds);

        // Stopping and restarting after > 5 minutes starts a fresh trip session.
        long stopAt = 45_000L + 7_202_000L;
        tracker.onRpmSample(0.0, stopAt);
        assertFalse(tracker.snapshot().running);
        tracker.onRpmSample(800.0, stopAt + EngineHoursTracker.SESSION_RESET_STOP_MS + 1_000L);
        assertEquals(0L, tracker.snapshot().sessionSeconds);
    }

    @Test
    public void importReplacesRunningTrackerAndClearsPreviousSample() {
        Map<String, Object> values = new HashMap<>();
        SharedPreferences prefs = preferences(values);
        EngineHoursTracker tracker = new EngineHoursTracker(prefs);
        tracker.onRpmSample(800.0, 1000);
        tracker.onRpmSample(800.0, 3900);
        values.put(EngineHoursTracker.KEY_TOTAL_SECONDS, 360000L);
        values.put(EngineHoursTracker.KEY_SERVICE_SECONDS, 90000L);
        values.put(EngineHoursTracker.KEY_SESSION_SECONDS, 1200L);
        values.put(EngineHoursTracker.KEY_SERVICE_INTERVAL, 200);
        tracker.restore(prefs);
        assertEquals(200, tracker.snapshot().serviceIntervalHours);
        tracker.onRpmSample(800.0, 30000);
        tracker.onRpmSample(800.0, 31200);
        tracker.save(prefs);
        assertEquals(360001L, values.get(EngineHoursTracker.KEY_TOTAL_SECONDS));
        assertEquals(90001L, values.get(EngineHoursTracker.KEY_SERVICE_SECONDS));
        assertEquals(1201L, values.get(EngineHoursTracker.KEY_SESSION_SECONDS));

        values.clear(); // Older export without engine hours.
        tracker.restore(prefs);
        tracker.save(prefs);
        assertEquals(0L, tracker.snapshot().totalSeconds);
        assertEquals(0L, tracker.snapshot().serviceSeconds);
        assertEquals(0L, tracker.snapshot().sessionSeconds);
        assertEquals(EngineHoursTracker.DEFAULT_SERVICE_INTERVAL_HOURS, tracker.snapshot().serviceIntervalHours);
        assertEquals(3, values.size());
        for (String key : values.keySet()) assertFalse(InfoWidgets.isEngineHoursPrefKey(key));
        assertTrue(InfoWidgets.isEngineHoursPrefKey(InfoWidgets.EH_PRIMARY));
    }

    @Test
    public void wakeStartsFreshTripWithoutChargingSleepToAnyCounter() {
        SharedPreferences prefs = preferences(new HashMap<>());
        EngineHoursTracker tracker = new EngineHoursTracker(3600, 1800, 1000, 250);
        tracker.checkWake(prefs, 3, 90_000);
        tracker.onRpmSample(800.0, 100_000);
        tracker.checkWake(prefs, 3, 90_000);
        tracker.onRpmSample(800.0, 110_000);
        assertEquals(1010, tracker.snapshot().sessionSeconds);
        tracker.checkWake(prefs, 3, 121_000);
        assertFalse(tracker.snapshot().running);
        assertEquals(0, new EngineHoursTracker(prefs).snapshot().sessionSeconds);
        tracker.onRpmSample(800.0, 145_000);
        assertEquals(0, tracker.snapshot().sessionSeconds);
        assertEquals(3610, tracker.snapshot().totalSeconds);
        assertEquals(1810, tracker.snapshot().serviceSeconds);
        tracker.onRpmSample(800.0, 146_000);
        assertEquals(1, tracker.snapshot().sessionSeconds);
    }

    @Test
    public void restartPreservesTripUnlessSleepExceededThresholdOrBootChanged() {
        SharedPreferences prefs = preferences(new HashMap<>());
        new EngineHoursTracker(3600, 1800, 1000, 250).save(prefs);
        EngineHoursTracker tracker = new EngineHoursTracker(prefs);
        tracker.checkWake(prefs, 3, 100_000);
        tracker = new EngineHoursTracker(prefs);
        tracker.checkWake(prefs, 3, 130_000);
        assertEquals(1000, tracker.snapshot().sessionSeconds);
        tracker = new EngineHoursTracker(prefs);
        tracker.checkWake(prefs, 3, 160_001);
        assertEquals(0, tracker.snapshot().sessionSeconds);
        tracker.onRpmSample(800.0, 180_000);
        tracker.onRpmSample(800.0, 190_000);
        tracker.save(prefs);
        tracker = new EngineHoursTracker(prefs);
        assertEquals(10, tracker.snapshot().sessionSeconds);
        tracker.checkWake(prefs, 4, 0);
        assertEquals(0, tracker.snapshot().sessionSeconds);
        assertEquals(3610, tracker.snapshot().totalSeconds);
        assertEquals(1810, tracker.snapshot().serviceSeconds);
    }

    @Test
    public void missingRpmNeitherSplitsTripNorCreditsOutage() {
        EngineHoursTracker tracker = new EngineHoursTracker(3600, 1800, 1000, 250);
        tracker.onRpmSample(800.0, 1000);
        tracker.onRpmSample(800.0, 31000);
        tracker.onRpmSample(null, 61000);
        assertNull(tracker.snapshot().lastRpm);
        tracker.onRpmSample(800.0, 361001);
        assertEquals(1030, tracker.snapshot().sessionSeconds);
        assertEquals(3630, tracker.snapshot().totalSeconds);
        tracker.onRpmSample(null, 362001);
        tracker.onRpmSample(800.0, 364001);
        tracker.onRpmSample(800.0, 366001);
        assertEquals(1032, tracker.snapshot().sessionSeconds);
        assertEquals(1832, tracker.snapshot().serviceSeconds);
        tracker.onRpmSample(0.0, 367001);
        assertTrue(tracker.onRpmSample(800.0, 667001));
        assertEquals(0, tracker.snapshot().sessionSeconds);
    }

    @Test
    public void engineStateRequiresAConnectedSourceAndValidRpm() {
        assertEquals("VHAL выкл", InfoWidgets.engineState(false, true, 800.0));
        assertEquals("Нет связи", InfoWidgets.engineState(true, false, 800.0));
        assertEquals("Нет данных", InfoWidgets.engineState(true, true, null));
        assertEquals("Стоп", InfoWidgets.engineState(true, true, 0.0));
        assertEquals("Работает", InfoWidgets.engineState(true, true, 400.0));
    }

    @Test
    public void speedAndGearExpireIndependentlyAndFallBackToFreshSources() {
        TelemetryHub.MotionReadings readings = new TelemetryHub.MotionReadings();
        readings.setSpeed(TelemetryHub.SENSOR_CAR_SPEED_IPK, 80, 1000);
        readings.setVhalGear("D4", 1000, 5000);
        readings.setSpeed(TelemetryHub.SENSOR_CAR_SPEED, 0, 4000);
        readings.setGear("P", 4000);
        assertEquals(6000, readings.nextExpiry(4000));
        assertEquals(Integer.valueOf(80), readings.speed(5999, true));
        assertEquals(Integer.valueOf(0), readings.speed(6000, true));
        assertEquals("D4", readings.gear(7999, true));
        assertEquals("P", readings.gear(8000, true));
        assertNull(readings.gear(9000, true));
        readings.setVhalSpeed(30, 9000, 30000);
        assertNull(readings.speed(9000, false));
        assertEquals(Integer.valueOf(30), readings.speed(9000, true));
        assertNull(readings.speed(14000, true));
        readings.setVhalGear("D1", 15000, 2000);
        assertNull(readings.speed(16000, true));
        assertEquals(20000, readings.nextExpiry(16000));
        assertEquals(Long.MAX_VALUE, readings.nextExpiry(20000));
    }

    @Test
    public void onlyRedrawWidgetsWithChangedDisplayedValues() {
        Map<String, Object> values = new HashMap<>();
        SharedPreferences prefs = preferences(values);
        TelemetryHub.Snapshot old = InfoWidgets.demoSnapshot();
        TelemetryHub.Snapshot next = new TelemetryHub.Snapshot(
                18.6, 22.0, old.fuel, 68.0, 420, 24, 58, 920.0, 0, 89.0, 94.0, "P",
                "Комфорт", true, "Подключено", 11, 16, true, old.engineHours);
        assertFalse(InfoWidgets.infoChanged(prefs, -7, old, next));
        assertFalse(InfoWidgets.engineHoursChanged(old, next, 240));
        assertTrue(InfoWidgets.engineHoursChanged(old, next, 384));
        values.put(InfoWidgets.INFO_SPEED, true);
        assertTrue(InfoWidgets.infoChanged(prefs, -7, old, next));
        assertFalse(InfoWidgets.infoChanged(prefs, -17, old, next));
        values.put(InfoWidgets.INFO_GEAR + "-17", true);
        assertTrue(InfoWidgets.infoChanged(prefs, -17, old, next));
        assertFalse(InfoWidgets.infoChanged(prefs, -17, old, InfoWidgets.demoSnapshot()));
    }

    private static SharedPreferences preferences(Map<String, Object> values) {
        ClassLoader loader = TelemetryCoreTest.class.getClassLoader();
        Object editor = Proxy.newProxyInstance(loader, new Class<?>[]{SharedPreferences.Editor.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("apply")) return null;
                    if (!method.getName().equals("putLong") && !method.getName().equals("putString")) {
                        throw new AssertionError(method);
                    }
                    values.put((String) args[0], args[1]);
                    return proxy;
                });
        return (SharedPreferences) Proxy.newProxyInstance(loader, new Class<?>[]{SharedPreferences.class},
                (proxy, method, args) -> method.getName().equals("edit") ? editor : method.getName().equals("contains")
                        ? values.containsKey(args[0]) : values.getOrDefault(args[0], args[1]));
    }

    @Test
    public void serviceHistoryCapturesCountersBeforeResetAndSurvivesRestart() {
        SharedPreferences prefs = preferences(new HashMap<>());
        EngineHoursTracker tracker = new EngineHoursTracker(900_000L, 720_000L, 1_800L, 250);
        assertTrue(EngineHoursTracker.serviceHistory(prefs).isEmpty());
        long before = System.currentTimeMillis();
        tracker.resetService(prefs);
        EngineHoursTracker.ServiceEntry first = EngineHoursTracker.serviceHistory(prefs).get(0);
        assertTrue(first.timestamp >= before && first.timestamp <= System.currentTimeMillis());
        assertEquals(900_000L, first.totalSeconds);
        assertEquals(720_000L, first.serviceSeconds);

        tracker = new EngineHoursTracker(prefs);
        assertEquals(0L, tracker.snapshot().serviceSeconds);
        assertEquals(900_000L, tracker.snapshot().totalSeconds);
        assertEquals(1_800L, tracker.snapshot().sessionSeconds);
        tracker.resetSession(prefs);
        tracker.setTotalHours(550, prefs);
        tracker.setServiceHours(300, prefs);
        assertEquals(1, EngineHoursTracker.serviceHistory(prefs).size());
        tracker.resetService(prefs);
        assertEquals(2, EngineHoursTracker.serviceHistory(prefs).size());
        assertEquals(550 * 3600L, EngineHoursTracker.serviceHistory(prefs).get(0).totalSeconds);
        assertEquals(300 * 3600L, EngineHoursTracker.serviceHistory(prefs).get(0).serviceSeconds);
        assertEquals(720_000L, EngineHoursTracker.serviceHistory(prefs).get(1).serviceSeconds);
        assertEquals(0L, tracker.snapshot().sessionSeconds);
    }

    @Test
    public void engineHoursFormatsHoursAndOverdueProgress() {
        EngineHoursTracker.Snapshot snap = new EngineHoursTracker.Snapshot(
                360_000L, 900_000L, 4_500L, 250, true, 800.0);
        assertEquals("100,0 ч", EngineHoursTracker.formatHoursDecimal(snap.totalSeconds));
        assertEquals("1 ч 15 мин", EngineHoursTracker.formatDuration(snap.sessionSeconds));
        assertEquals(100, snap.serviceProgressPercent());
        assertTrue(snap.serviceOverdue());
    }

    @Test
    public void fuelCalculatorMatchesAtlasFormulaAndFloorBounds() {
        FuelCalculator full = FuelCalculator.of(100.0, 0.5f, 4f);
        assertEquals(54, full.liters);
        assertEquals(54, full.capacityLiters);
        assertEquals("54 л", full.litersText());

        FuelCalculator floor = FuelCalculator.of(0.0, 0.5f, 4f);
        assertTrue(floor.atFloor);
        assertEquals("<4 л", floor.litersText());
        assertEquals(">50 л", floor.freeText());

        assertNull(FuelCalculator.rangeKm(1.0));
        assertEquals(Integer.valueOf(385), FuelCalculator.rangeKm(385.8));
    }

    @Test
    public void fuelWidgetDisplayAndChangeDetectionMatchFuelState() {
        assertEquals("—", FuelWidget.filledDisplay(null));
        assertEquals("—", FuelWidget.freeDisplay(null));

        FuelCalculator normal = FuelCalculator.of(68.0, 0.5f, 4f);
        assertEquals("38", FuelWidget.filledDisplay(normal));
        assertEquals("16", FuelWidget.freeDisplay(normal));

        FuelCalculator floor = FuelCalculator.of(0.0, 0.5f, 4f);
        assertEquals("<4", FuelWidget.filledDisplay(floor));
        assertEquals(">50", FuelWidget.freeDisplay(floor));

        TelemetryHub.Snapshot s1 = new TelemetryHub.Snapshot(null, null, normal, 68.0, 1000L, 420,
                null, null, null, null, null, null, null, null, false, "", 0, 0, false, null);
        TelemetryHub.Snapshot s1SameFuel = new TelemetryHub.Snapshot(20.0, null, normal, 68.0, 2000L, 410,
                50, 60, null, null, null, null, null, null, false, "", 0, 0, false, null);
        TelemetryHub.Snapshot s2Floor = new TelemetryHub.Snapshot(null, null, floor, 0.0, 3000L, null,
                null, null, null, null, null, null, null, null, false, "", 0, 0, false, null);
        TelemetryHub.Snapshot sEmpty = new TelemetryHub.Snapshot(null, null, null, null, 0L, null,
                null, null, null, null, null, null, null, null, false, "", 0, 0, false, null);

        assertTrue(FuelWidget.changed(null, s1));
        assertFalse(FuelWidget.changed(s1, s1SameFuel));
        assertTrue(FuelWidget.changed(s1, s2Floor));
        assertTrue(FuelWidget.changed(s1, sEmpty));
        assertFalse(FuelWidget.changed(sEmpty, sEmpty));
        assertTrue(FuelWidget.isFuelPrefKey(FuelWidget.FUEL_OPACITY));
        assertFalse(FuelWidget.isFuelPrefKey(InfoWidgets.INFO_OPACITY));
        assertEquals("fuel_opacity", BuiltInWidgets.key(FuelWidget.FUEL_OPACITY, HomeActivity.FUEL_WIDGET_ID));
        assertEquals("fuel_opacity-11", BuiltInWidgets.key(FuelWidget.FUEL_OPACITY, HomeActivity.FUEL_WIDGET_ID - HomeActivity.BUILT_IN_STEP));
        assertEquals("+ 4", FuelDetailsDialog.formatSignedOffset(4f));
        assertEquals("− 2,5", FuelDetailsDialog.formatSignedOffset(-2.5f).replace('.', ','));
    }

    @Test
    public void systemMetricsParsesProcStatAndDelta() {
        SystemMetricsSampler.CpuTicks t1 = SystemMetricsSampler.parseCpuTicks("cpu  100 0 50 350 0 0 0 0");
        SystemMetricsSampler.CpuTicks t2 = SystemMetricsSampler.parseCpuTicks("cpu  160 0 70 370 0 0 0 0");
        // total delta = 100, idle delta = 20 => 80% busy
        assertEquals(Integer.valueOf(80), SystemMetricsSampler.cpuPercent(t1, t2));
        assertNull(SystemMetricsSampler.parseCpuTicks("invalid"));
    }

    @Test
    public void cpuUsesOnlyAndroidTimeAcrossDirectAndShellSamples() {
        SystemMetricsSampler.CpuTicks first = SystemMetricsSampler.parseCpuTicks("cpu 100 0 50 350 0 0 0 10");
        SystemMetricsSampler.CpuTicks next = SystemMetricsSampler.parseShellCpuTicks(
                "shell prompt\r\ncpu 130 0 60 390 0 0 0 30 0 0\r\n");
        assertEquals(Integer.valueOf(50), SystemMetricsSampler.cpuPercent(first, next));
        assertNull(SystemMetricsSampler.cpuPercent(next,
                SystemMetricsSampler.parseCpuTicks("cpu 130 0 60 390 0 0 0 100")));
        assertNull(SystemMetricsSampler.parseShellCpuTicks("head: /proc/stat: Permission denied\n"));
        assertNull(SystemMetricsSampler.parseShellCpuTicks("cpu0 100 0 50 350"));
        assertNull(SystemMetricsSampler.cpuPercent(null, next));
    }

    @Test
    public void cpuRecoversAfterRepeatedReadFailures() throws Exception {
        File dir = Files.createTempDirectory("cpu-test").toFile();
        File stat = new File(dir, "stat");
        try {
            SystemMetricsSampler sampler = new SystemMetricsSampler(null, stat);
            for (long time = 0; time <= 90_000; time += 30_000) assertNull(sampler.readCpuTicks(time));
            Files.write(stat.toPath(), "cpu 10 0 0 90\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            assertNull(sampler.readCpuTicks(92_000));
            SystemMetricsSampler.CpuTicks first = sampler.readCpuTicks(120_000);
            Files.write(stat.toPath(), "cpu 20 0 0 120\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            assertEquals(Integer.valueOf(25), SystemMetricsSampler.cpuPercent(first, sampler.readCpuTicks(122_000)));
        } finally {
            Files.deleteIfExists(stat.toPath());
            Files.deleteIfExists(dir.toPath());
        }
    }

    @Test
    public void ramAloneDoesNotRequestCpuAndRemoteAdbIsNotLocal() {
        Map<String, Object> values = new HashMap<>();
        SharedPreferences prefs = preferences(values);
        values.put(InfoWidgets.INFO_CPU, false);
        values.put(InfoWidgets.INFO_RAM, true);
        int demand = InfoWidgets.demandForInfoWidget(prefs, HomeActivity.INFO_WIDGET_ID);
        assertEquals(0, demand & TelemetryHub.NEED_CPU);
        assertTrue((demand & TelemetryHub.NEED_RAM) != 0);
        assertTrue(VhalConnection.isLocal(prefs));
        values.put(TelemetryHub.KEY_ADB_HOST, "example.test");
        assertFalse(VhalConnection.isLocal(prefs));
        values.put(TelemetryHub.KEY_ADB_HOST, "localhost");
        assertTrue(VhalConnection.isLocal(prefs));
    }

    @Test
    public void infoWidgetsChooseBalancedColumnsAndParseDriveModeLabels() {
        assertEquals(4, InfoWidgets.chooseColumns(4, 384, 96));
        assertEquals(4, InfoWidgets.chooseColumns(4, 840, 216));
        assertEquals(4, InfoWidgets.chooseColumns(7, 840, 216));
        assertEquals(2, InfoWidgets.chooseColumns(4, 240, 240));
        assertEquals(1, InfoWidgets.chooseColumns(3, 96, 288));
        assertArrayEquals(new int[]{3, 2}, InfoWidgets.distributeRows(5, 3));
        assertArrayEquals(new int[]{4, 3}, InfoWidgets.distributeRows(7, 4));
        assertArrayEquals(new int[]{4, 3, 3}, InfoWidgets.distributeRows(10, 4));
        assertArrayEquals(new int[]{4, 4, 4}, InfoWidgets.distributeRows(12, 4));
        assertEquals("+21°", InfoWidgets.formatTemp(21.4));
        assertEquals("-4°", InfoWidgets.formatTemp(-4.2));
        assertEquals("—", InfoWidgets.formatTemp(null));

        Map<Integer, String> map = TelemetryHub.parseDriveModeLabels("0=Eco, 1=Comfort; 0x2=Sport");
        assertEquals("Eco", map.get(0));
        assertEquals("Comfort", map.get(1));
        assertEquals("Sport", map.get(2));
        assertEquals("Комфорт", TelemetryHub.defaultDriveModeLabel(570_491_138));
        assertEquals("Спорт", TelemetryHub.defaultDriveModeLabel(570_491_139));
        assertEquals("Интеллект.", TelemetryHub.defaultDriveModeLabel(570_491_158));
        assertNull(TelemetryHub.defaultDriveModeLabel(255));

        assertEquals("P", TelemetryHub.formatEcarxGear(2_097_712));
        assertEquals("R", TelemetryHub.formatEcarxGear(2_097_728));
        assertEquals("N", TelemetryHub.formatEcarxGear(2_097_680));
        assertEquals("D", TelemetryHub.formatEcarxGear(2_097_696));
        assertEquals("M1", TelemetryHub.formatEcarxGear(2_097_665));
        assertEquals("M8", TelemetryHub.formatEcarxGear(2_097_672));
        assertNull(TelemetryHub.formatEcarxGear(-1));
        assertNull(TelemetryHub.formatEcarxGear(0));
        assertEquals(0, TelemetryHub.NEED_SPEED & TelemetryHub.NEED_VHAL_LIVE);
        assertTrue((TelemetryHub.NEED_SPEED & TelemetryHub.NEED_CAR_ANY) != 0);
        assertTrue((TelemetryHub.NEED_GEAR & TelemetryHub.NEED_CAR_ANY) != 0);
        assertTrue((TelemetryHub.NEED_GEAR & TelemetryHub.NEED_VHAL_LIVE) != 0);
    }

    @Test
    public void infoWidgetsParseFormatAndReorderMetrics() {
        assertTrue(InfoWidgets.isInfoPrefKey(InfoWidgets.INFO_ORDER));

        int[] def = InfoWidgets.defaultMetricOrder();
        assertEquals(InfoWidgets.INFO_METRIC_KEYS.length, def.length);
        assertTrue(InfoWidgets.isDefaultOrder(def));
        assertArrayEquals(def, InfoWidgets.parseMetricOrder(null));
        assertArrayEquals(def, InfoWidgets.parseMetricOrder(""));

        // Partial, duplicated and unknown keys fall back to appending remaining defaults in order.
        int[] parsed = InfoWidgets.parseMetricOrder(" info_cpu , unknown_key, info_fuel, info_cpu ");
        assertEquals(4, parsed[0]);
        assertEquals(2, parsed[1]);
        assertEquals(0, parsed[2]);
        assertEquals(1, parsed[3]);
        assertEquals(3, parsed[4]);
        assertFalse(InfoWidgets.isDefaultOrder(parsed));
        assertArrayEquals(parsed, InfoWidgets.parseMetricOrder(InfoWidgets.formatMetricOrder(parsed)));

        // Move forward: ambient (0) -> fuel (2) yields [indoor(1), fuel(2), ambient(0), range(3), ...]
        int[] forward = InfoWidgets.moveMetric(def, 0, 2);
        assertEquals(1, forward[0]);
        assertEquals(2, forward[1]);
        assertEquals(0, forward[2]);
        assertEquals(3, forward[3]);

        // Move backward: ram (5) -> ambient (0) on default order yields [ram(5), ambient(0), indoor(1), ...]
        int[] backward = InfoWidgets.moveMetric(def, 5, 0);
        assertEquals(5, backward[0]);
        assertEquals(0, backward[1]);
        assertEquals(1, backward[2]);
        assertEquals(4, backward[5]);
        assertEquals(6, backward[6]);

        // Moving back restores default order; same-item or invalid moves are no-ops.
        assertTrue(InfoWidgets.isDefaultOrder(InfoWidgets.moveMetric(forward, 0, 1)));
        assertArrayEquals(forward, InfoWidgets.moveMetric(forward, 2, 2));
        assertArrayEquals(forward, InfoWidgets.moveMetric(forward, 99, 2));
    }
}
