package com.mmwtl.atlaslauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/**
 * Built-in fuel card widget ({@link HomeActivity#FUEL_WIDGET_ID}) inspired by AtlasAppWidget's
 * two-tone fuel tile. Top half shows free tank volume over the themed card surface (honouring
 * opacity); bottom half shows filled volume over the theme accent with a fixed split line and
 * fuel pump icon.
 */
final class FuelWidget {
    static final String FUEL_OPACITY = "fuel_opacity";
    static final String FREE_LABEL = "СВОБОДНО";
    static final String FILLED_LABEL = "ТОПЛИВО";
    private static final float FIXED_FUEL_TOP = 0.48f;
    private static final int CARD_RADIUS_DP = 24;

    private FuelWidget() {
    }

    static boolean isFuelPrefKey(String baseKey) {
        return FUEL_OPACITY.equals(baseKey);
    }

    static boolean changed(TelemetryHub.Snapshot old, TelemetryHub.Snapshot next) {
        if (old == null) return true;
        FuelCalculator a = old.fuel;
        FuelCalculator b = next == null ? null : next.fuel;
        if (a == null && b == null) return false;
        if (a == null || b == null) return true;
        return a.liters != b.liters || a.freeLiters != b.freeLiters || a.atFloor != b.atFloor;
    }

    static String filledDisplay(FuelCalculator fuel) {
        if (fuel == null) return "—";
        return (fuel.atFloor ? "<" : "") + fuel.liters;
    }

    static String freeDisplay(FuelCalculator fuel) {
        if (fuel == null) return "—";
        return (fuel.atFloor ? ">" : "") + fuel.freeLiters;
    }

    static TelemetryHub.Snapshot previewSnapshot(SharedPreferences prefs) {
        FuelCalculator fuel = FuelCalculator.of(68.0, TelemetryHub.fuelMultiplier(prefs), TelemetryHub.fuelOffset(prefs));
        return new TelemetryHub.Snapshot(null, null, fuel, 68.0, 0L, 420,
                null, null, null, null, null, null, null, null, false, "", 0, 0, false, null);
    }

    static View create(Context context, HomeActivity.WidgetPlacement placement, TelemetryHub.Snapshot snapshot) {
        FuelCardView view = new FuelCardView(context);
        update(context, view, placement, snapshot);
        return view;
    }

    static void update(Context context, View hostView, HomeActivity.WidgetPlacement placement,
                       TelemetryHub.Snapshot snapshot) {
        FuelCardView view = (FuelCardView) hostView;
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        AtlasTheme.Palette palette = AtlasTheme.palette(context);
        int topSurface = BuiltInWidgets.surface(context, palette.tileOff, prefs, FUEL_OPACITY, placement.id);
        boolean night = isNight(context);
        FuelCalculator fuel = snapshot == null ? null : snapshot.fuel;
        view.apply(fuel, topSurface, palette, night);
    }

    private static boolean isNight(Context context) {
        return (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    /** Standalone themed two-tone fuel card view used on desktop, picker preview, settings and dialog. */
    static final class FuelCardView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clipPath = new Path();
        private final Path pumpPath = new Path();
        private final RectF cardRect = new RectF();
        private final RectF strokeRect = new RectF();
        private final RectF pumpBody = new RectF();
        private final RectF pumpDisplay = new RectF();
        private final Typeface valueFace = Typeface.create(Typeface.DEFAULT, Typeface.BOLD);
        private final Typeface unitFace = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL);
        private final Typeface labelFace = Typeface.create("sans-serif-condensed", Typeface.BOLD);

        private int topSurface;
        private int fuelColor;
        private int dividerColor;
        private int dotColor;
        private int topValueColor;
        private int topLabelColor;
        private int bottomTextColor;
        private int strokeColor;
        private boolean hasStroke;
        private boolean night;
        private String freeValue;
        private String filledValue;
        private boolean available;
        private float cornerRadiusPx;
        private float strokeWidthPx;

        FuelCardView(Context context) {
            super(context);
            cornerRadiusPx = Ui.dp(context, CARD_RADIUS_DP);
            strokeWidthPx = Math.max(1f, Ui.dp(context, 1));
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        }

        void setCornerRadiusDp(int radiusDp) {
            cornerRadiusPx = Ui.dp(getContext(), radiusDp);
            invalidate();
        }

        void apply(FuelCalculator fuel, int topSurface, AtlasTheme.Palette palette, boolean night) {
            this.topSurface = topSurface;
            this.fuelColor = palette.accent;
            this.topValueColor = palette.text;
            this.topLabelColor = palette.textMuted;
            this.bottomTextColor = palette == AtlasTheme.ATLAS.day || palette == AtlasTheme.ATLAS.night
                    ? 0xFF171717 : CustomThemes.bestOnAccent(fuelColor);
            this.dotColor = palette.text;
            this.night = night;
            // Subtle luminous meniscus separating empty surface from fuel fill in both day and night palettes.
            this.dividerColor = AtlasTheme.withAlpha(night ? palette.text : Color.WHITE, night ? 0x99 : 0xCC);
            this.hasStroke = palette.strokeAlpha > 0;
            this.strokeColor = AtlasTheme.withAlpha(palette.stroke, palette.strokeAlpha);
            this.available = fuel != null;
            this.freeValue = freeDisplay(fuel);
            this.filledValue = filledDisplay(fuel);
            if (fuel == null) {
                setContentDescription("Топливо: нет данных");
            } else {
                setContentDescription("Топливо: " + filledValue + " л, свободно " + freeValue + " л");
            }
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float width = w;
            float height = h;
            float minimum = Math.min(width, height);
            float radius = Math.min(cornerRadiusPx, minimum * 0.45f);
            float fuelTop = height * FIXED_FUEL_TOP;

            cardRect.set(0f, 0f, width, height);
            clipPath.reset();
            clipPath.addRoundRect(cardRect, radius, radius, Path.Direction.CW);

            int save = canvas.save();
            canvas.clipPath(clipPath);

            // Top half: translucent themed card surface ("empty tank").
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(topSurface);
            canvas.drawRect(0f, 0f, width, fuelTop, paint);

            // Bottom half: solid theme accent ("fuel").
            paint.setColor(fuelColor);
            canvas.drawRect(0f, fuelTop, width, height, paint);

            // Horizontal meniscus divider.
            float dividerHeight = Math.max(1f, minimum * 0.010f);
            paint.setColor(dividerColor);
            canvas.drawRect(0f, fuelTop, width, fuelTop + dividerHeight, paint);

            float padX = Math.min(width * 0.095f, height * 0.13f);
            float topHalfH = fuelTop;
            float bottomHalfH = height - fuelTop;

            // Compute pump geometry first so bottom text never collides with it on narrow cards.
            float pumpSizeRef = Math.min(minimum, bottomHalfH * 1.92f);
            float pumpBodyW = pumpSizeRef * 0.088f;
            float pumpBodyH = pumpSizeRef * 0.148f;
            float pumpTotalW = pumpBodyW * 1.65f;
            float pumpLeft = width - padX - pumpTotalW;
            float pumpTop = height - Math.min(height * 0.095f, bottomHalfH * 0.22f) - pumpBodyH;

            // Fit value & label sizes against both half-height and available width.
            float availableTopW = Math.max(1f, width - padX * 2f);
            float availableBottomW = Math.max(1f, width - padX * 2f - pumpTotalW - minimum * 0.04f);
            float topValueSize = fitValueSize(freeValue, available, minimum * 0.23f, topHalfH * 0.46f, availableTopW);
            float bottomValueSize = fitValueSize(filledValue, available, minimum * 0.24f, bottomHalfH * 0.46f, availableBottomW);
            float valueSize = Math.min(topValueSize, bottomValueSize);

            float topLabelSize = fitLabelSize(FREE_LABEL, minimum * 0.092f, topHalfH * 0.20f, availableTopW);
            float bottomLabelSize = fitLabelSize(FILLED_LABEL, minimum * 0.096f, bottomHalfH * 0.20f, availableBottomW);
            float labelSize = Math.min(topLabelSize, bottomLabelSize);

            // Measure top text right edge so the dot matrix stays cleanly clear of the numbers/label.
            float topTextRight = padX + Math.max(
                    measureValueWidth(freeValue, available, valueSize),
                    measureLabelWidth(FREE_LABEL, labelSize)
            );
            drawDotField(canvas, width, topHalfH, minimum, padX, topTextRight);

            // Draw top ("free") and bottom ("filled") values & labels.
            drawValue(canvas, freeValue, available, padX, fuelTop * 0.49f, valueSize, topValueColor);
            drawLabel(canvas, FREE_LABEL, padX, fuelTop * 0.80f, labelSize, topLabelColor);

            drawValue(canvas, filledValue, available, padX, fuelTop + bottomHalfH * 0.44f, valueSize, bottomTextColor);
            drawLabel(canvas, FILLED_LABEL, padX, fuelTop + bottomHalfH * 0.76f, labelSize, bottomTextColor);

            // Draw fuel pump in bottom-right corner if there is room next to text.
            float bottomTextRight = padX + Math.max(
                    measureValueWidth(filledValue, available, valueSize),
                    measureLabelWidth(FILLED_LABEL, labelSize)
            );
            if (pumpLeft > bottomTextRight + minimum * 0.02f) {
                drawFuelPump(canvas, pumpLeft, pumpTop, pumpBodyW, pumpBodyH, pumpSizeRef);
            }

            canvas.restoreToCount(save);

            if (hasStroke) {
                float halfStroke = strokeWidthPx / 2f;
                strokeRect.set(halfStroke, halfStroke, width - halfStroke, height - halfStroke);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(strokeWidthPx);
                paint.setColor(strokeColor);
                float strokeRadius = Math.max(0f, radius - halfStroke);
                canvas.drawRoundRect(strokeRect, strokeRadius, strokeRadius, paint);
            }
        }

        private float fitValueSize(String value, boolean showUnit, float preferred, float maxByHeight, float maxWidth) {
            float size = Math.max(1f, Math.min(preferred, maxByHeight));
            float measured = measureValueWidth(value, showUnit, size);
            if (measured > maxWidth && measured > 0f) {
                size = Math.max(1f, size * (maxWidth / measured));
            }
            return size;
        }

        private float fitLabelSize(String label, float preferred, float maxByHeight, float maxWidth) {
            float size = Math.max(1f, Math.min(preferred, maxByHeight));
            float measured = measureLabelWidth(label, size);
            if (measured > maxWidth && measured > 0f) {
                size = Math.max(1f, size * (maxWidth / measured));
            }
            return size;
        }

        private float measureValueWidth(String value, boolean showUnit, float textSize) {
            paint.setTextSize(textSize);
            paint.setTypeface(valueFace);
            float w = paint.measureText(value);
            if (showUnit) {
                paint.setTextSize(Math.max(1f, textSize * 0.72f));
                paint.setTypeface(unitFace);
                w += textSize * 0.15f + paint.measureText("L");
            }
            return w;
        }

        private float measureLabelWidth(String text, float textSize) {
            paint.setTextSize(textSize);
            paint.setTypeface(labelFace);
            return paint.measureText(text);
        }

        private void drawDotField(Canvas canvas, float width, float topHalfH, float minimum,
                                  float padX, float textRight) {
            int columns = 6;
            int rows = 6;
            float step = Math.min(minimum * 0.062f, topHalfH * 0.10f);
            float stepY = Math.min(step * 0.78f, topHalfH * 0.095f);
            float gridW = (columns - 1) * step;
            float startX = width - padX - gridW;
            float minGap = minimum * 0.04f;
            if (startX < textRight + minGap) {
                // Shrink step slightly or reduce columns on narrow cards so dots stay clean.
                float available = width - padX - (textRight + minGap);
                if (available <= step) return;
                columns = Math.max(2, Math.min(6, (int) (available / step) + 1));
                gridW = (columns - 1) * step;
                startX = width - padX - gridW;
            }
            float startY = topHalfH * 0.24f;
            float radius = Math.max(0.8f, minimum * 0.0105f);
            paint.setStyle(Paint.Style.FILL);
            int maxAlpha = night ? 62 : 52;
            int minAlpha = night ? 14 : 12;
            for (int row = 0; row < rows; row++) {
                float y = startY + row * stepY;
                if (y + radius >= topHalfH - minimum * 0.03f) break;
                for (int column = 0; column < columns; column++) {
                    float tRow = 1f - (float) row / Math.max(1, rows - 1);
                    float tCol = (float) column / Math.max(1, columns - 1);
                    int alpha = Math.round(minAlpha + (maxAlpha - minAlpha) * (0.78f * tRow + 0.22f * tCol));
                    paint.setColor(AtlasTheme.withAlpha(dotColor, alpha));
                    canvas.drawCircle(startX + column * step, y, radius, paint);
                }
            }
        }

        private void drawValue(Canvas canvas, String value, boolean showUnit, float left,
                               float centerY, float textSize, int color) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTextSize(textSize);
            paint.setTypeface(valueFace);
            Paint.FontMetrics metrics = paint.getFontMetrics();
            float baseline = centerY - (metrics.ascent + metrics.descent) / 2f;
            canvas.drawText(value, left, baseline, paint);

            if (showUnit) {
                float numberWidth = paint.measureText(value);
                paint.setTextSize(Math.max(1f, textSize * 0.72f));
                paint.setTypeface(unitFace);
                canvas.drawText("L", left + numberWidth + textSize * 0.15f, baseline, paint);
            }
        }

        private void drawLabel(Canvas canvas, String text, float left, float centerY,
                               float textSize, int color) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTextSize(textSize);
            paint.setTypeface(labelFace);
            Paint.FontMetrics metrics = paint.getFontMetrics();
            float baseline = centerY - (metrics.ascent + metrics.descent) / 2f;
            canvas.drawText(text, left, baseline, paint);
        }

        private void drawFuelPump(Canvas canvas, float left, float top, float bodyWidth,
                                  float bodyHeight, float sizeRef) {
            float stroke = Math.max(1.2f, sizeRef * 0.014f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(bottomTextColor);

            pumpBody.set(left, top, left + bodyWidth, top + bodyHeight);
            canvas.drawRoundRect(pumpBody, stroke * 1.3f, stroke * 1.3f, paint);

            pumpDisplay.set(
                    left + bodyWidth * 0.17f,
                    top + bodyHeight * 0.13f,
                    left + bodyWidth * 0.83f,
                    top + bodyHeight * 0.48f
            );
            canvas.drawRoundRect(pumpDisplay, stroke * 0.45f, stroke * 0.45f, paint);
            canvas.drawLine(left - stroke * 1.3f, pumpBody.bottom,
                    pumpBody.right + stroke * 1.3f, pumpBody.bottom, paint);

            pumpPath.reset();
            pumpPath.moveTo(pumpBody.right, top + bodyHeight * 0.31f);
            pumpPath.lineTo(pumpBody.right + bodyWidth * 0.27f, top + bodyHeight * 0.42f);
            pumpPath.lineTo(pumpBody.right + bodyWidth * 0.27f, top + bodyHeight * 0.69f);
            pumpPath.cubicTo(
                    pumpBody.right + bodyWidth * 0.27f, top + bodyHeight * 0.90f,
                    pumpBody.right + bodyWidth * 0.62f, top + bodyHeight * 0.91f,
                    pumpBody.right + bodyWidth * 0.62f, top + bodyHeight * 0.70f
            );
            pumpPath.lineTo(pumpBody.right + bodyWidth * 0.62f, top + bodyHeight * 0.48f);
            canvas.drawPath(pumpPath, paint);
            paint.setStrokeCap(Paint.Cap.BUTT);
        }
    }
}
