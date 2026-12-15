package com.mmwtl.atlaslauncher;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Stored indices are part of settings backups. The first three time formats predate the picker. */
final class ClockFormats {
    static final String[] TIMES = {null, "HH:mm", "h:mm", "H:mm", "hh:mm", "HH.mm", "H.mm", "HH mm", "HHmm"};
    static final String[] DATES = {null, "dd.MM.yyyy", "dd.MM.yy", "dd.MM", "d.M.yyyy",
            "dd/MM/yyyy", "dd/MM/yy", "dd/MM", "dd-MM-yyyy", "dd-MM-yy", "dd-MM",
            "yyyy.MM.dd", "yyyy-MM-dd", "d MMMM", "dd MMMM", "d MMMM yyyy", "dd MMMM yyyy",
            "d MMMM yyyy 'г.'", "d MMM", "dd MMM", "d MMM yyyy", "dd MMM yyyy", "LLLL yyyy", "d"};
    static final String[] SEPARATORS = {", ", " ", " . ", " - ", " | ", " • "};
    static final int LEGACY_DATE = -1;

    private ClockFormats() { }

    static boolean twelveHour(int format, boolean system24) {
        return format == 2 || format == 4 || (format == 0 && !system24);
    }

    static String timePattern(int format, boolean system24) {
        if (format <= 0 || format >= TIMES.length) return system24 ? "HH:mm" : "h:mm";
        return TIMES[format];
    }

    static String date(int format, Date now, Locale locale, DateFormat system) {
        if (format == 0) return system.format(now);
        String pattern = format > 0 && format < DATES.length ? DATES[format] : "d MMM, yyyy";
        return new SimpleDateFormat(pattern, locale).format(now);
    }

    static String weekday(int style, int letterCase, Date now, Locale locale) {
        if (style == 0) return "";
        String day = new SimpleDateFormat(style == 1 ? "EEE" : "EEEE", locale).format(now);
        if (letterCase == 1) return day.toLowerCase(locale);
        if (letterCase == 2) return day.toUpperCase(locale);
        if (letterCase == 0 && !day.isEmpty()) return day.substring(0, 1).toUpperCase(locale) + day.substring(1);
        return day; // Preserve the original locale's capitalization for existing clocks.
    }

    static String separator(int index) {
        return SEPARATORS[index >= 0 && index < SEPARATORS.length ? index : 0];
    }
}
