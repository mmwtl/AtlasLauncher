package com.mmwtl.atlaslauncher;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

final class SnapshotPolicy {
    static final long DAY = TimeUnit.DAYS.toMillis(1);

    private static boolean transientKey(String key) {
        switch (key) {
            case EngineHoursTracker.KEY_TOTAL_SECONDS:
            case EngineHoursTracker.KEY_SERVICE_SECONDS:
            case EngineHoursTracker.KEY_SESSION_SECONDS:
            case EngineHoursTracker.KEY_SLEEP_MS:
            case EngineHoursTracker.KEY_BOOT:
            case HomeActivity.SLIDESHOW_CHANGED_AT:
            case HomeActivity.SLIDESHOW_BOOT:
            case HomeActivity.SLIDESHOW_CHANGED_AT + "_night":
            case HomeActivity.SLIDESHOW_BOOT + "_night":
            case SettingsActivity.TAB:
            case SettingsBackup.IMPORTED:
            case HomeActivity.WIDGETS_HIDDEN:
                return true;
            default:
                return false;
        }
    }

    static long stableSince(Map<String, ?> old, Map<String, ?> current, long since, long now) {
        if (since <= 0 || since > now) return now;
        Map<String, ?> before = new HashMap<>(old);
        Map<String, ?> after = new HashMap<>(current);
        before.keySet().removeIf(SnapshotPolicy::transientKey);
        after.keySet().removeIf(SnapshotPolicy::transientKey);
        return before.equals(after) ? since : now;
    }

    static boolean reset(Map<String, ?> old, Map<String, ?> current, int before, int after) {
        if (before <= 0 || after * 2 > before) return false;
        int total = 0;
        int changed = 0;
        for (String key : old.keySet()) {
            if (transientKey(key) || key.equals(HomeActivity.WIDGETS)
                    || key.equals(HomeActivity.WIDGET_PADDING_MIGRATED)
                    || key.equals(HomeActivity.DOCK_WIDGET_MIGRATED)) continue;
            total++;
            if (!Objects.equals(old.get(key), current.get(key))) changed++;
        }
        return changed >= 2 && changed * 2 >= total;
    }
}
