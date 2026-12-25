package com.mmwtl.atlaslauncher;

import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.*;

public class SnapshotPolicyTest {
    private final Map<String, ?> old = Map.of("theme", "dark", "scale", 120, "widgets", "[1,2]");

    @Test public void detectsBothMissingAndOverwrittenPreferences() {
        assertTrue(SnapshotPolicy.reset(old, Map.of(), 2, 0));
        assertTrue(SnapshotPolicy.reset(old, Map.of("theme", "auto", "scale", 100), 2, 1));
    }

    @Test public void deletingWidgetsOrChangingSettingsAloneDoesNotPause() {
        assertFalse(SnapshotPolicy.reset(old, Map.of("theme", "dark", "scale", 120), 2, 0));
        assertFalse(SnapshotPolicy.reset(old, Map.of(), 2, 2));
        assertFalse(SnapshotPolicy.reset(old, Map.of("theme", "dark"), 2, 0));
    }

    @Test public void countersAndSettingsNavigationDoNotRestartTheDay() {
        long now = 100 + SnapshotPolicy.DAY;
        assertEquals(100, SnapshotPolicy.stableSince(Map.of("theme", "dark"),
                Map.of("theme", "dark", EngineHoursTracker.KEY_TOTAL_SECONDS, 123L,
                        SettingsActivity.TAB, 2), 100, now));
        assertEquals(now, SnapshotPolicy.stableSince(old, Map.of(), 100, now));
        assertEquals(now, SnapshotPolicy.stableSince(old, old, now + 1, now));
        assertEquals(now, SnapshotPolicy.stableSince(old, old, 0, now));
    }
}
