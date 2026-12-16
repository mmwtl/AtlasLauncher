package com.mmwtl.atlaslauncher;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.View;

import java.text.DateFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** The desktop and both settings previews use the same measured lines. */
@SuppressLint("ViewConstructor") // Created with a widget placement, never inflated from XML.
final class ClockWidget extends View {
    static final String DATE_FORMAT = "clock_date_format";
    static final String WEEKDAY = "clock_weekday";
    static final String LETTER_CASE = "clock_weekday_case";
    static final String DATE_FIRST = "clock_date_first";
    static final String SPLIT = "clock_split";
    static final String SEPARATOR = "clock_separator";
    static final String ONLY_TIME = "clock_font_time_only";
    static final String ALIGN = "clock_align";
    static final String GAP = "clock_gap";
    static final String TIME_SIZE = "clock_time_size";
    static final String DATE_SIZE = "clock_date_size";
    static final String DAY_SIZE = "clock_day_size";
    static final String VERTICAL = "clock_vertical";
    static final String LARGE_PERIOD = "clock_large_period";

    private final HomeActivity.WidgetPlacement placement;
    private final SharedPreferences prefs;
    private final List<Line> lines = new ArrayList<>();
    private float width, height, gap, align;
    private Typeface sample;

    ClockWidget(Context context, HomeActivity.WidgetPlacement placement) {
        super(context);
        this.placement = placement;
        prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        update();
    }

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            update();
        }
    };

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        IntentFilter filter = new IntentFilter(Intent.ACTION_TIME_TICK);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        filter.addAction(Intent.ACTION_LOCALE_CHANGED);
        getContext().registerReceiver(receiver, filter);
        update();
    }

    @Override protected void onDetachedFromWindow() {
        getContext().unregisterReceiver(receiver);
        super.onDetachedFromWindow();
    }

    void preview(Typeface font) {
        sample = font;
        update();
    }

    private String key(String base) {
        return BuiltInWidgets.key(base, placement.id);
    }

    private int number(String base, int fallback) {
        return prefs.getInt(key(base), fallback);
    }

    private boolean enabled(String base) {
        return prefs.getBoolean(key(base), false);
    }

    private Paint paint(Typeface face, int color, float size, String scaleKey) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        paint.setTypeface(face);
        paint.setColor(color);
        int percent = Math.max(50, Math.min(200, number(scaleKey, 100)));
        paint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,
                size * percent / 100f, getResources().getDisplayMetrics()));
        return paint;
    }

    void update() {
        Context context = getContext();
        Configuration config = getResources().getConfiguration();
        Locale locale = config.getLocales().get(0);
        Date now = new Date();
        boolean showDate = placement.height >= 2 * HomeActivity.WIDGET_SIZE_UNIT_DP
                && prefs.getBoolean(key(BuiltInWidgets.CLOCK_DATE), true);
        if (placement.clockSize == 0) placement.clockSize = Math.max(28, Math.min(placement.width / 5,
                Math.round(placement.height / (showDate ? 2.2f : 1.3f))));
        int size = placement.clockSize;
        float small = Math.max(18, size / 5f);
        boolean night = (config.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        int color = night ? number(BuiltInWidgets.CLOCK_COLOR_NIGHT, Color.WHITE)
                : number(BuiltInWidgets.CLOCK_COLOR_DAY, Color.BLACK);
        int muted = Color.argb(Color.alpha(color) * 3 / 4, Color.red(color), Color.green(color), Color.blue(color));
        int weight = number(BuiltInWidgets.CLOCK_WEIGHT, 0);
        Typeface builtin = BuiltInWidgets.typeface(number(BuiltInWidgets.CLOCK_FONT, 0), weight);
        Typeface custom = sample != null ? sample : ClockFont.load(context, prefs.getString(key(ClockFont.FILE), null));
        Typeface face = custom == null ? builtin : BuiltInWidgets.weighted(custom, weight);
        Typeface text = enabled(ONLY_TIME) ? builtin : face;

        lines.clear();
        align = Math.max(0, Math.min(2, number(ALIGN, 1))) / 2f;
        gap = Ui.dp(context, Math.max(0, Math.min(32, number(GAP, 0))));
        int format = number(BuiltInWidgets.CLOCK_FORMAT, 0);
        boolean system24 = DateFormat.is24HourFormat(context);
        String pattern = ClockFormats.timePattern(format, system24);
        Paint digits = paint(face, color, size, TIME_SIZE);
        Line time = line();
        if (enabled(VERTICAL)) {
            String hours = pattern.substring(0, pattern.charAt(0) == pattern.charAt(1) ? 2 : 1);
            time.digits(new SimpleDateFormat(hours, locale).format(now), digits, 2);
            time = line();
            time.digits(new SimpleDateFormat("mm", locale).format(now), digits, 2);
        } else {
            time.digits(new SimpleDateFormat(pattern, locale).format(now), digits, 4);
        }
        if (ClockFormats.twelveHour(format, system24)) {
            Paint period = paint(text, muted, enabled(LARGE_PERIOD) ? size : Math.max(16, size / 4f), TIME_SIZE);
            String label = " " + new SimpleDateFormat("a", locale).format(now);
            time.add(label, period);
            float widest = 0;
            for (String value : new DateFormatSymbols(locale).getAmPmStrings())
                widest = Math.max(widest, period.measureText(" " + value));
            time.reserve += Math.max(0, widest - period.measureText(label));
        }
        if (showDate) {
            String date = ClockFormats.date(number(DATE_FORMAT, ClockFormats.LEGACY_DATE),
                    now, locale, DateFormat.getDateFormat(context));
            String day = ClockFormats.weekday(number(WEEKDAY, 1), number(LETTER_CASE, -1), now, locale);
            Paint datePaint = paint(text, muted, small, DATE_SIZE);
            Paint dayPaint = paint(text, muted, small, DAY_SIZE);
            boolean dateFirst = enabled(DATE_FIRST) || day.isEmpty();
            Line bottom = line();
            bottom.add(dateFirst ? date : day, dateFirst ? datePaint : dayPaint);
            if (!day.isEmpty()) {
                if (enabled(SPLIT)) bottom = line();
                else bottom.add(ClockFormats.separator(number(SEPARATOR, 0)), datePaint);
                bottom.add(dateFirst ? day : date, dateFirst ? dayPaint : datePaint);
            }
        }

        width = 0;
        height = gap * (lines.size() - 1);
        StringBuilder description = new StringBuilder();
        for (Line row : lines) {
            width = Math.max(width, row.width + row.reserve);
            height += row.bottom - row.top;
            if (description.length() > 0) description.append('\n');
            for (Part part : row.parts) description.append(part.text);
        }
        setContentDescription(description);
        invalidate();
    }

    private Line line() {
        Line line = new Line();
        lines.add(line);
        return line;
    }

    float contentWidth() {
        return width;
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float inset = Ui.dp(getContext(), 8);
        float available = getWidth() - 2 * inset;
        if (available <= 0 || width <= 0 || height <= 0) return;
        float scale = Math.min(1, Math.min(available / width, getHeight() / height));
        canvas.save();
        canvas.translate(inset, (getHeight() - scale * height) / 2);
        canvas.scale(scale, scale);
        float y = 0;
        for (Line row : lines) {
            float x = (available / scale - row.width) * align;
            y -= row.top;
            for (Part part : row.parts) {
                canvas.drawText(part.text, x, y, part.paint);
                x += part.width;
            }
            y += row.bottom + gap;
        }
        canvas.restore();
    }

    private static final class Part {
        final String text;
        final Paint paint;
        final float width;

        Part(String text, Paint paint) {
            this.text = text;
            this.paint = paint;
            width = paint.measureText(text);
        }
    }

    private static final class Line {
        final List<Part> parts = new ArrayList<>();
        float width, reserve, top, bottom;

        void add(String text, Paint paint) {
            Part part = new Part(text, paint);
            parts.add(part);
            width += part.width;
            Paint.FontMetrics metrics = paint.getFontMetrics();
            top = Math.min(top, metrics.top);
            bottom = Math.max(bottom, metrics.bottom);
        }

        // Reserve the widest digits even before 10 o'clock, so the scale stays stable.
        void digits(String text, Paint paint, int count) {
            add(text, paint);
            float widest = 0;
            for (int i = 0; i < 10; i++) widest = Math.max(widest, paint.measureText(Integer.toString(i)));
            float separators = paint.measureText(text.replaceAll("\\p{Nd}", ""));
            reserve = Math.max(0, widest * count + separators - width);
        }
    }
}
