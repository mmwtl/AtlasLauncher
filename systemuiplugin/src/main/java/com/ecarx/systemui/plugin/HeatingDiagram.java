package com.ecarx.systemui.plugin;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.View;
import android.widget.TextView;

/** Read-only heating diagram. Coordinates use a 106 × 92 viewport. */
final class HeatingDiagram extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path body = new Path();
    private final Path front = new Path();
    private final Path rear = new Path();
    private final BarIcons.IconDrawable air = BarIcons.of(BarIcons.Kind.FRONT_AIR, Color.WHITE);
    private final BarIcons.IconDrawable wheel = BarIcons.of(BarIcons.Kind.WHEEL, Color.WHITE);
    private boolean oemIcons;
    private final String[] levels = new String[5];
    private int active;
    private int tint;
    private int outline;
    private int inactive;
    private int number;
    private int height;

    HeatingDiagram(Context context) {
        super(context);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(21);
        body.moveTo(6, 69);
        body.lineTo(6, 25);
        body.quadTo(6, 10, 16, 6);
        body.quadTo(36, -1, 56, 6);
        body.quadTo(66, 10, 66, 25);
        body.lineTo(66, 69);
        body.quadTo(66, 84, 54, 86);
        body.quadTo(36, 89, 18, 86);
        body.quadTo(6, 84, 6, 69);
        body.close();
        front.moveTo(12, 20);
        front.quadTo(12, 12, 19, 10);
        front.quadTo(36, 5, 53, 10);
        front.quadTo(60, 12, 60, 20);
        front.quadTo(36, 15, 12, 20);
        front.close();
        rear.moveTo(16, 79);
        rear.quadTo(36, 84, 56, 79);
    }

    void setOemIcons(boolean value) {
        if (oemIcons == value) return;
        oemIcons = value;
        air.setOemHeat(value);
        wheel.setOemHeat(value);
        wheel.setHeatLevel(value ? levels[0] : null);
        invalidate();
    }

    void tint(int primary, int heat) {
        tint = heat;
        outline = (primary & 0xFFFFFF) | 0xCE000000;
        inactive = (primary & 0xFFFFFF) | 0x40000000;
        number = Color.luminance(heat) > .18f ? Color.BLACK : Color.WHITE;
        air.setIconColor(heat);
        wheel.setIconColor(heat);
        invalidate();
    }

    private boolean on(int index) {
        return (active & (1 << index)) != 0;
    }

    private static final int AIR_AND_WHEEL = (1 << 2) | (1 << 5);
    private static final int GLASS_AND_SEATS = (1 << 3) | (1 << 4) | (0xf << 6);

    static int viewportWidth(int mask) {
        return ((mask & AIR_AND_WHEEL) != 0 ? 33 : 0) + ((mask & GLASS_AND_SEATS) != 0 ? 73 : 0);
    }

    void update(int mask, int availableHeight, TextView[] indicators, BarIcons.IconDrawable[] icons) {
        int previousWidth = viewportWidth(active);
        height = availableHeight;
        active = mask;
        if (height != getMeasuredHeight() || previousWidth != viewportWidth(mask)) requestLayout();
        StringBuilder description = new StringBuilder();
        for (int i = 2; i < indicators.length; i++) {
            if (on(i)) {
                if (description.length() > 0) description.append(", ");
                description.append(indicators[i].getContentDescription());
                if (i >= 5) levels[i - 5] = icons[i].heatLevel();
            }
        }
        wheel.setHeatLevel(oemIcons ? levels[0] : null);
        setContentDescription(description.toString());
        invalidate();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = Math.round(height * viewportWidth(active) / 92f);
        setMeasuredDimension(resolveSize(width, widthSpec), resolveSize(height, heightSpec));
    }

    @Override protected void onDraw(Canvas canvas) {
        float width = viewportWidth(active);
        if (width == 0) return;
        float scale = Math.min(getWidth() / width, getHeight() / 92f);
        canvas.save();
        canvas.translate((getWidth() - width * scale) / 2, (getHeight() - 92 * scale) / 2);
        canvas.scale(scale, scale);
        if (on(2)) {
            int y = on(5) ? (oemIcons ? 7 : 0) : 28;
            if (oemIcons) air.setBounds(-1, y, 34, y + 35);
            else air.setBounds(-3, y, 34, y + 37);
            air.draw(canvas);
        }
        if (on(5)) {
            int y = on(2) ? (oemIcons ? 49 : 34) : (oemIcons ? 28 : 18);
            if (oemIcons) {
                wheel.setBounds(-1, y, 34, y + 35);
                wheel.draw(canvas);
            } else {
                wheel.setBounds(-3, y, 34, y + 37);
                wheel.draw(canvas);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(tint);
                canvas.drawText(levels[0], 15.5f, y + 51, paint);
            }
        }
        if ((active & GLASS_AND_SEATS) != 0) {
            if ((active & AIR_AND_WHEEL) != 0) canvas.translate(33, 0);
            drawCar(canvas);
        }
        canvas.restore();
    }

    private void drawCar(Canvas canvas) {
        paint.setColor(outline);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.4f);
        canvas.drawPath(body, paint);
        paint.setStrokeWidth(3.5f);
        canvas.drawLine(2, 28, 6, 25, paint);
        canvas.drawLine(66, 25, 70, 28, paint);
        paint.setColor(on(4) ? tint : inactive);
        canvas.drawPath(rear, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(on(3) ? tint : inactive);
        canvas.drawPath(front, paint);
        for (int i = 6; i <= 9; i++) {
            int x = 11 + 27 * (i % 2);
            int y = i < 8 ? 22 : 50;
            paint.setColor(on(i) ? tint : inactive);
            canvas.drawRoundRect(x, y, x + 23, y + 24, 6, 6, paint);
            if (on(i)) {
                paint.setColor(number);
                canvas.drawText(levels[i - 5], x + 11.5f, y + 19, paint);
            }
        }
    }
}
