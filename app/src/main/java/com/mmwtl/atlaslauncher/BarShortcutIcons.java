package com.mmwtl.atlaslauncher;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * Selectable monochrome icon catalog and pure-Canvas preview drawable for bottom bar shortcut
 * slots in {@link SettingsActivity}. Matches the geometric glyphs rendered by
 * {@code com.ecarx.systemui.plugin.BarIcons}.
 */
final class BarShortcutIcons {
    static final class Option {
        final String id;
        final String label;

        Option(String id, String label) {
            this.id = id;
            this.label = label;
        }
    }

    static final Option[] OPTIONS = {
            new Option("nav", "Навигация"),
            new Option("music", "Музыка"),
            new Option("phone", "Телефон"),
            new Option("radio", "Радио"),
            new Option("camera", "Камера"),
            new Option("video", "Видео"),
            new Option("messages", "Чат"),
            new Option("browser", "Браузер"),
            new Option("map", "Карта"),
            new Option("bolt", "Молния"),
            new Option("mic", "Голос"),
            new Option("star", "Звезда")
    };

    private BarShortcutIcons() {
    }

    static String normalize(String id, String fallback) {
        if (id != null && !id.trim().isEmpty()) {
            String trimmed = id.trim();
            for (Option opt : OPTIONS) {
                if (opt.id.equals(trimmed)) return trimmed;
            }
        }
        return fallback;
    }

    static String labelFor(String id, String fallback) {
        String normalized = normalize(id, fallback);
        for (Option opt : OPTIONS) {
            if (opt.id.equals(normalized)) return opt.label;
        }
        return "Звезда";
    }

    static Drawable preview(String iconId, int color) {
        return new PreviewDrawable(normalize(iconId, "star"), color);
    }

    private static final class PreviewDrawable extends Drawable {
        private final String iconId;
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF rect = new RectF();

        PreviewDrawable(String iconId, int color) {
            this.iconId = iconId;
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
            strokePaint.setStrokeJoin(Paint.Join.ROUND);
            strokePaint.setColor(color);
            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(color);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            int size = Math.min(b.width(), b.height());
            if (size <= 0) return;

            float u = size / 24f;
            strokePaint.setStrokeWidth(Math.max(1.4f, 1.85f * u));

            canvas.save();
            canvas.translate(b.exactCenterX() - 12f * u, b.exactCenterY() - 12f * u);
            path.reset();

            switch (iconId) {
                case "nav":
                    path.moveTo(12f * u, 4.2f * u);
                    path.lineTo(19f * u, 19.2f * u);
                    path.lineTo(12f * u, 15.6f * u);
                    path.lineTo(5f * u, 19.2f * u);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    break;

                case "music":
                    path.moveTo(9.5f * u, 16.5f * u);
                    path.lineTo(9.5f * u, 7f * u);
                    path.lineTo(18.5f * u, 5.2f * u);
                    path.lineTo(18.5f * u, 14.8f * u);
                    canvas.drawPath(path, strokePaint);
                    canvas.drawCircle(7.5f * u, 17f * u, 2.2f * u, fillPaint);
                    canvas.drawCircle(16.5f * u, 15.2f * u, 2.2f * u, fillPaint);
                    break;

                case "phone":
                    path.moveTo(6.6f * u, 4.6f * u);
                    path.lineTo(9.4f * u, 4.6f * u);
                    path.lineTo(10.5f * u, 8.7f * u);
                    path.lineTo(8.5f * u, 10.3f * u);
                    path.quadTo(9.9f * u, 13.7f * u, 13.7f * u, 15.5f * u);
                    path.lineTo(15.3f * u, 13.5f * u);
                    path.lineTo(19.4f * u, 14.6f * u);
                    path.lineTo(19.4f * u, 17.4f * u);
                    path.quadTo(19.4f * u, 19.4f * u, 17.2f * u, 19.4f * u);
                    path.cubicTo(10.4f * u, 19.1f * u, 4.9f * u, 13.6f * u, 4.6f * u, 6.8f * u);
                    path.quadTo(4.6f * u, 4.6f * u, 6.6f * u, 4.6f * u);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    break;

                case "radio":
                    canvas.drawLine(6.2f * u, 9.2f * u, 16.5f * u, 4.6f * u, strokePaint);
                    rect.set(4.2f * u, 9.2f * u, 19.8f * u, 19.2f * u);
                    canvas.drawRoundRect(rect, 2.5f * u, 2.5f * u, strokePaint);
                    canvas.drawCircle(8.6f * u, 14.2f * u, 2.2f * u, strokePaint);
                    canvas.drawLine(13.2f * u, 12.6f * u, 16.8f * u, 12.6f * u, strokePaint);
                    canvas.drawLine(13.2f * u, 15.8f * u, 16.8f * u, 15.8f * u, strokePaint);
                    break;

                case "camera":
                    path.moveTo(4.0f * u, 9.4f * u);
                    path.quadTo(4.0f * u, 7.8f * u, 5.6f * u, 7.8f * u);
                    path.lineTo(8.0f * u, 7.8f * u);
                    path.lineTo(9.4f * u, 5.6f * u);
                    path.lineTo(14.6f * u, 5.6f * u);
                    path.lineTo(16.0f * u, 7.8f * u);
                    path.lineTo(18.4f * u, 7.8f * u);
                    path.quadTo(20.0f * u, 7.8f * u, 20.0f * u, 9.4f * u);
                    path.lineTo(20.0f * u, 17.2f * u);
                    path.quadTo(20.0f * u, 18.8f * u, 18.4f * u, 18.8f * u);
                    path.lineTo(5.6f * u, 18.8f * u);
                    path.quadTo(4.0f * u, 18.8f * u, 4.0f * u, 17.2f * u);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    canvas.drawCircle(12f * u, 13.3f * u, 3.0f * u, strokePaint);
                    break;

                case "video":
                    rect.set(4.0f * u, 5.6f * u, 20.0f * u, 18.4f * u);
                    canvas.drawRoundRect(rect, 3.0f * u, 3.0f * u, strokePaint);
                    path.moveTo(10.0f * u, 9.2f * u);
                    path.lineTo(15.6f * u, 12.0f * u);
                    path.lineTo(10.0f * u, 14.8f * u);
                    path.close();
                    canvas.drawPath(path, fillPaint);
                    break;

                case "messages":
                    path.moveTo(6.4f * u, 5.2f * u);
                    path.lineTo(17.6f * u, 5.2f * u);
                    path.quadTo(19.8f * u, 5.2f * u, 19.8f * u, 7.4f * u);
                    path.lineTo(19.8f * u, 14.4f * u);
                    path.quadTo(19.8f * u, 16.6f * u, 17.6f * u, 16.6f * u);
                    path.lineTo(9.8f * u, 16.6f * u);
                    path.lineTo(5.2f * u, 19.4f * u);
                    path.lineTo(6.2f * u, 16.4f * u);
                    path.quadTo(4.2f * u, 16.0f * u, 4.2f * u, 14.2f * u);
                    path.lineTo(4.2f * u, 7.4f * u);
                    path.quadTo(4.2f * u, 5.2f * u, 6.4f * u, 5.2f * u);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    break;

                case "browser":
                    canvas.drawCircle(12f * u, 12f * u, 7.6f * u, strokePaint);
                    rect.set(8.4f * u, 4.4f * u, 15.6f * u, 19.6f * u);
                    canvas.drawOval(rect, strokePaint);
                    canvas.drawLine(4.6f * u, 12f * u, 19.4f * u, 12f * u, strokePaint);
                    break;

                case "map":
                    path.moveTo(12f * u, 19.8f * u);
                    path.cubicTo(12f * u, 19.8f * u, 18.2f * u, 14.2f * u, 18.2f * u, 10.0f * u);
                    path.cubicTo(18.2f * u, 6.5f * u, 15.4f * u, 4.0f * u, 12f * u, 4.0f * u);
                    path.cubicTo(8.6f * u, 4.0f * u, 5.8f * u, 6.5f * u, 5.8f * u, 10.0f * u);
                    path.cubicTo(5.8f * u, 14.2f * u, 12f * u, 19.8f * u, 12f * u, 19.8f * u);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    canvas.drawCircle(12f * u, 10.0f * u, 2.2f * u, strokePaint);
                    break;

                case "bolt":
                    path.moveTo(13.4f * u, 4.0f * u);
                    path.lineTo(6.4f * u, 13.0f * u);
                    path.lineTo(11.6f * u, 13.0f * u);
                    path.lineTo(10.6f * u, 20.0f * u);
                    path.lineTo(17.6f * u, 11.0f * u);
                    path.lineTo(12.4f * u, 11.0f * u);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    break;

                case "mic":
                    rect.set(9.2f * u, 4.2f * u, 14.8f * u, 13.0f * u);
                    canvas.drawRoundRect(rect, 2.8f * u, 2.8f * u, strokePaint);
                    rect.set(6.4f * u, 7.6f * u, 17.6f * u, 16.0f * u);
                    canvas.drawArc(rect, 0f, 180f, false, strokePaint);
                    canvas.drawLine(12f * u, 16.0f * u, 12f * u, 19.6f * u, strokePaint);
                    canvas.drawLine(8.8f * u, 19.6f * u, 15.2f * u, 19.6f * u, strokePaint);
                    break;

                case "star":
                default:
                    path.moveTo(12f * u, 4.2f * u);
                    path.quadTo(12f * u, 12f * u, 19.8f * u, 12f * u);
                    path.quadTo(12f * u, 12f * u, 12f * u, 19.8f * u);
                    path.quadTo(12f * u, 12f * u, 4.2f * u, 12f * u);
                    path.quadTo(12f * u, 12f * u, 12f * u, 4.2f * u);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    break;
            }
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
            strokePaint.setAlpha(alpha);
            fillPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            strokePaint.setColorFilter(colorFilter);
            fillPaint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
