package com.mmwtl.atlaslauncher;

import org.junit.Test;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.Locale;

import static org.junit.Assert.*;

public class ClockFormatsTest {
    private static final Locale RU = Locale.forLanguageTag("ru-RU");
    private static final Date MORNING = new GregorianCalendar(2026, Calendar.SEPTEMBER, 5, 8, 5, 37).getTime();

    @Test public void allTimeChoicesKeepMinutesWithoutSeconds() {
        String[] times = {"08:05", "08:05", "8:05 AM", "8:05", "08:05 AM", "08.05", "8.05", "08 05", "0805"};
        assertEquals(times.length, ClockFormats.TIMES.length);
        for (int i = 0; i < times.length; i++) {
            String pattern = ClockFormats.timePattern(i, true) + (ClockFormats.twelveHour(i, true) ? " a" : "");
            assertEquals(times[i], new SimpleDateFormat(pattern, Locale.US).format(MORNING));
        }
    }

    @Test public void legacyTimeIndicesStillRespectBothSystemModes() {
        assertTrue(ClockFormats.twelveHour(0, false));
        assertEquals("h:mm", ClockFormats.timePattern(0, false));
        for (boolean system24 : new boolean[]{true, false}) {
            assertFalse(ClockFormats.twelveHour(1, system24));
            assertEquals("HH:mm", ClockFormats.timePattern(1, system24));
            assertTrue(ClockFormats.twelveHour(2, system24));
            assertEquals("h:mm", ClockFormats.timePattern(2, system24));
        }
    }

    @Test public void dateOptionsUseLocalizedMonthsAndKeepLeadingZeros() {
        DateFormat system = new SimpleDateFormat("yyyy/MM/dd", RU);
        String[] dates = {"2026/09/05", "05.09.2026", "05.09.26", "05.09", "5.9.2026", "05/09/2026",
                "05/09/26", "05/09", "05-09-2026", "05-09-26", "05-09", "2026.09.05", "2026-09-05",
                "5 сентября", "05 сентября", "5 сентября 2026", "05 сентября 2026", "5 сентября 2026 г.",
                "5 сент.", "05 сент.", "5 сент. 2026", "05 сент. 2026", "сентябрь 2026", "5"};
        assertEquals(dates.length, ClockFormats.DATES.length);
        for (int i = 0; i < dates.length; i++)
            assertEquals("Format " + i, dates[i], ClockFormats.date(i, MORNING, RU, system));
        assertEquals("5 сент., 2026", ClockFormats.date(ClockFormats.LEGACY_DATE, MORNING, RU, system));
    }

    @Test public void weekdayCanBeHiddenShortOrFullAndChangeCase() {
        assertEquals("", ClockFormats.weekday(0, 0, MORNING, RU));
        assertEquals("Сб", ClockFormats.weekday(1, 0, MORNING, RU));
        assertEquals("Суббота", ClockFormats.weekday(2, 0, MORNING, RU));
        assertEquals("суббота", ClockFormats.weekday(2, 1, MORNING, RU));
        assertEquals("СУББОТА", ClockFormats.weekday(2, 2, MORNING, RU));
        assertEquals("Saturday", ClockFormats.weekday(2, 0, MORNING, Locale.US));
    }

    @Test public void widgetCopiesAndOriginalHaveSeparateKeys() {
        assertEquals("clock_date_format", BuiltInWidgets.key(ClockWidget.DATE_FORMAT, -2));
        assertEquals("clock_date_format-12", BuiltInWidgets.key(ClockWidget.DATE_FORMAT, -12));
        assertEquals("clock_font_file-22", BuiltInWidgets.key(ClockFont.FILE, -22));
        assertEquals("clock_font_file", BuiltInWidgets.baseKey("clock_font_file-22"));
    }
}
