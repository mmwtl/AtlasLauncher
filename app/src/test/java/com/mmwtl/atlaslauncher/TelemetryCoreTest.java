package com.mmwtl.atlaslauncher;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Map;

public class TelemetryCoreTest {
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
    public void systemMetricsParsesProcStatAndDelta() {
        SystemMetricsSampler.CpuTicks t1 = SystemMetricsSampler.parseCpuTicks("cpu  100 0 50 350 0 0 0 0");
        SystemMetricsSampler.CpuTicks t2 = SystemMetricsSampler.parseCpuTicks("cpu  160 0 70 370 0 0 0 0");
        // total delta = 100, idle delta = 20 => 80% busy
        assertEquals(Integer.valueOf(80), SystemMetricsSampler.cpuPercent(t1, t2));
        assertNull(SystemMetricsSampler.parseCpuTicks("invalid"));
    }

    @Test
    public void infoWidgetsChooseBalancedColumnsAndParseDriveModeLabels() {
        assertEquals(4, InfoWidgets.chooseColumns(4, 384, 96));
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
