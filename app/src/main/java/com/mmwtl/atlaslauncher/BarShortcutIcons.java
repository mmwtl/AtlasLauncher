package com.mmwtl.atlaslauncher;

import com.mmwtl.bars.BarOptions;
import com.mmwtl.bars.CarShortcutIcons;

import android.content.Context;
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
            new Option("home_outline", "Домой (контур)"),
            new Option("home_solid", "Домой (заливка)"),
            new Option("fan_outline", "Вентилятор (контур)"),
            new Option("fan", "Вентилятор (заливка)"),
            new Option("nav", "Навигация"),
            new Option("map", "Карта"),
            new Option("radar", "Радар"),
            new Option("speed", "Спидометр"),
            new Option("music", "Музыка"),
            new Option("headphones", "Наушники"),
            new Option("radio", "Радио"),
            new Option("video", "Видео"),
            new Option("phone", "Телефон"),
            new Option("messages", "Чат"),
            new Option("mic", "Голос"),
            new Option("browser", "Браузер"),
            new Option("camera", "Камера"),
            new Option("wheel", "Руль"),
            new Option("fuel", "АЗС"),
            new Option("weather", "Погода"),
            new Option("sun", "Яркость"),
            new Option("moon", "Ночь"),
            new Option("book", "Книга"),
            new Option("folder", "Файлы"),
            new Option("wrench", "Сервис"),
            new Option("bolt", "Молния"),
            new Option("grid", "Приложения"),
            new Option("star", "Звезда"),
            new Option("carplay", "CarPlay"),
            new Option("android_auto", "Android Auto"),
            new Option("camera_360", "Камера 360°"),
            new Option("car", "Камера 360° с цифрами")
    };

    private BarShortcutIcons() {
    }

    static String normalize(String id, String fallback) {
        if (id != null && !id.trim().isEmpty()) {
            String trimmed = id.trim();
            String custom = BarOptions.customIconToken(trimmed);
            if (custom != null) return BarOptions.customIconId(custom);
            for (Option opt : OPTIONS) {
                if (opt.id.equals(trimmed)) return trimmed;
            }
        }
        return fallback;
    }

    static String labelFor(String id, String fallback) {
        String normalized = normalize(id, fallback);
        if (BarOptions.customIconToken(normalized) != null) return "Своя иконка";
        for (Option opt : OPTIONS) {
            if (opt.id.equals(normalized)) return opt.label;
        }
        return "Звезда";
    }

    static String labelFor(Context context, String id, String fallback) {
        String normalized = normalize(id, fallback);
        if (BarOptions.customIconToken(normalized) != null) {
            String custom = BarCustomIcons.labelFor(context, normalized);
            if (custom != null) return custom;
            normalized = fallback;
        }
        for (Option opt : OPTIONS) {
            if (opt.id.equals(normalized)) return opt.label;
        }
        return "Звезда";
    }

    static Drawable preview(String iconId, int color) {
        return new PreviewDrawable(normalize(iconId, "star"), color);
    }

    static Drawable preview(Context context, String iconId, int color) {
        if (BarOptions.customIconToken(iconId) != null) {
            Drawable custom = BarCustomIcons.preview(context, iconId, color);
            if (custom != null) return custom;
        }
        return preview(iconId, color);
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
                case "home_outline":
                    CarShortcutIcons.homeOutline(canvas, u, strokePaint, path);
                    break;
                case "home_solid":
                    CarShortcutIcons.home(canvas, u, fillPaint, path);
                    break;
                case "fan_outline":
                    CarShortcutIcons.fanOutline(canvas, u, strokePaint, path);
                    break;
                case "fan":
                    CarShortcutIcons.fan(canvas, u, fillPaint, path);
                    break;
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

                case "carplay":
                    CarShortcutIcons.carPlay(canvas, u, strokePaint, fillPaint, path);
                    break;
                case "android_auto":
                    CarShortcutIcons.androidAuto(canvas, u, fillPaint, path);
                    break;
                case "camera_360":
                    CarShortcutIcons.camera360(canvas, u, strokePaint, path);
                    break;
                case "car":
                    CarShortcutIcons.camera360Digits(canvas, u, strokePaint, path);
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

                case "radar":
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.75f * u));
                    canvas.drawCircle(12f * u, 12f * u, 7.8f * u, strokePaint);
                    canvas.drawCircle(12f * u, 12f * u, 4.2f * u, strokePaint);
                    canvas.drawLine(12f * u, 12f * u, 17.4f * u, 6.6f * u, strokePaint);
                    canvas.drawCircle(12f * u, 12f * u, 1.5f * u, fillPaint);
                    break;

                case "speed":
                    rect.set(4.2f * u, 5.2f * u, 19.8f * u, 20.8f * u);
                    canvas.drawArc(rect, 150f, 240f, false, strokePaint);
                    canvas.drawLine(12f * u, 13.2f * u, 16.6f * u, 8.8f * u, strokePaint);
                    canvas.drawCircle(12f * u, 13.2f * u, 1.7f * u, fillPaint);
                    break;

                case "wheel":
                    canvas.drawCircle(12f * u, 12f * u, 7.8f * u, strokePaint);
                    canvas.drawCircle(12f * u, 12f * u, 2.1f * u, strokePaint);
                    canvas.drawLine(4.6f * u, 11.2f * u, 10.0f * u, 11.8f * u, strokePaint);
                    canvas.drawLine(19.4f * u, 11.2f * u, 14.0f * u, 11.8f * u, strokePaint);
                    canvas.drawLine(12f * u, 14.1f * u, 12f * u, 19.6f * u, strokePaint);
                    break;

                case "fuel":
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.8f * u));
                    rect.set(4.6f * u, 4.8f * u, 14.2f * u, 19.2f * u);
                    canvas.drawRoundRect(rect, 1.8f * u, 1.8f * u, strokePaint);
                    rect.set(6.8f * u, 7.2f * u, 12.0f * u, 11.0f * u);
                    canvas.drawRect(rect, strokePaint);
                    path.moveTo(14.2f * u, 9.2f * u);
                    path.lineTo(16.6f * u, 9.2f * u);
                    path.quadTo(18.0f * u, 9.2f * u, 18.0f * u, 10.8f * u);
                    path.lineTo(18.0f * u, 16.0f * u);
                    path.quadTo(18.0f * u, 17.6f * u, 19.2f * u, 17.6f * u);
                    path.quadTo(20.2f * u, 17.6f * u, 20.2f * u, 16.2f * u);
                    path.lineTo(20.2f * u, 8.6f * u);
                    path.lineTo(17.8f * u, 6.2f * u);
                    canvas.drawPath(path, strokePaint);
                    break;

                case "weather":
                    path.moveTo(7.0f * u, 17.6f * u);
                    path.lineTo(17.2f * u, 17.6f * u);
                    path.cubicTo(20.2f * u, 17.6f * u, 20.6f * u, 12.6f * u, 17.2f * u, 12.0f * u);
                    path.cubicTo(17.0f * u, 7.6f * u, 11.4f * u, 6.2f * u, 9.2f * u, 10.2f * u);
                    path.cubicTo(5.2f * u, 9.8f * u, 3.6f * u, 13.8f * u, 4.8f * u, 16.4f * u);
                    path.quadTo(5.4f * u, 17.6f * u, 7.0f * u, 17.6f * u);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    break;

                case "sun":
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.8f * u));
                    canvas.drawCircle(12f * u, 12f * u, 3.8f * u, strokePaint);
                    for (int i = 0; i < 8; i++) {
                        double angle = Math.toRadians(i * 45.0);
                        float x1 = 12f * u + (float) (Math.cos(angle) * 6.4f * u);
                        float y1 = 12f * u + (float) (Math.sin(angle) * 6.4f * u);
                        float x2 = 12f * u + (float) (Math.cos(angle) * 8.6f * u);
                        float y2 = 12f * u + (float) (Math.sin(angle) * 8.6f * u);
                        canvas.drawLine(x1, y1, x2, y2, strokePaint);
                    }
                    break;

                case "moon":
                    path.moveTo(14.8f * u, 4.8f * u);
                    path.cubicTo(8.6f * u, 5.2f * u, 4.8f * u, 10.6f * u, 6.4f * u, 15.8f * u);
                    path.cubicTo(8.0f * u, 20.2f * u, 14.6f * u, 20.8f * u, 18.6f * u, 16.8f * u);
                    path.cubicTo(13.6f * u, 17.4f * u, 10.4f * u, 13.0f * u, 12.2f * u, 8.2f * u);
                    path.quadTo(13.0f * u, 6.0f * u, 14.8f * u, 4.8f * u);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    break;

                case "book":
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.8f * u));
                    path.moveTo(12f * u, 7.0f * u);
                    path.quadTo(8.4f * u, 5.4f * u, 4.2f * u, 6.4f * u);
                    path.lineTo(4.2f * u, 17.6f * u);
                    path.quadTo(8.4f * u, 16.6f * u, 12f * u, 18.4f * u);
                    path.quadTo(15.6f * u, 16.6f * u, 19.8f * u, 17.6f * u);
                    path.lineTo(19.8f * u, 6.4f * u);
                    path.quadTo(15.6f * u, 5.4f * u, 12f * u, 7.0f * u);
                    path.lineTo(12f * u, 18.4f * u);
                    canvas.drawPath(path, strokePaint);
                    break;

                case "headphones":
                    rect.set(5.2f * u, 5.0f * u, 18.8f * u, 18.6f * u);
                    canvas.drawArc(rect, 180f, 180f, false, strokePaint);
                    rect.set(4.4f * u, 12.4f * u, 8.0f * u, 18.4f * u);
                    canvas.drawRoundRect(rect, 1.6f * u, 1.6f * u, strokePaint);
                    rect.set(16.0f * u, 12.4f * u, 19.6f * u, 18.4f * u);
                    canvas.drawRoundRect(rect, 1.6f * u, 1.6f * u, strokePaint);
                    break;

                case "folder":
                    path.moveTo(4.2f * u, 7.4f * u);
                    path.quadTo(4.2f * u, 5.8f * u, 5.8f * u, 5.8f * u);
                    path.lineTo(9.8f * u, 5.8f * u);
                    path.lineTo(11.6f * u, 8.0f * u);
                    path.lineTo(18.2f * u, 8.0f * u);
                    path.quadTo(19.8f * u, 8.0f * u, 19.8f * u, 9.6f * u);
                    path.lineTo(19.8f * u, 17.0f * u);
                    path.quadTo(19.8f * u, 18.6f * u, 18.2f * u, 18.6f * u);
                    path.lineTo(5.8f * u, 18.6f * u);
                    path.quadTo(4.2f * u, 18.6f * u, 4.2f * u, 17.0f * u);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    break;

                case "wrench":
                    path.moveTo(14.8f * u, 5.0f * u);
                    path.cubicTo(12.2f * u, 5.2f * u, 10.8f * u, 7.8f * u, 11.8f * u, 10.2f * u);
                    path.lineTo(5.6f * u, 16.4f * u);
                    path.quadTo(4.6f * u, 17.4f * u, 5.6f * u, 18.4f * u);
                    path.quadTo(6.6f * u, 19.4f * u, 7.6f * u, 18.4f * u);
                    path.lineTo(13.8f * u, 12.2f * u);
                    path.cubicTo(16.2f * u, 13.2f * u, 18.8f * u, 11.8f * u, 19.0f * u, 9.2f * u);
                    path.lineTo(16.4f * u, 10.2f * u);
                    path.lineTo(13.8f * u, 7.6f * u);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    break;

                case "grid":
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.8f * u));
                    rect.set(4.8f * u, 4.8f * u, 10.6f * u, 10.6f * u);
                    canvas.drawRoundRect(rect, 1.8f * u, 1.8f * u, strokePaint);
                    rect.set(13.4f * u, 4.8f * u, 19.2f * u, 10.6f * u);
                    canvas.drawRoundRect(rect, 1.8f * u, 1.8f * u, strokePaint);
                    rect.set(4.8f * u, 13.4f * u, 10.6f * u, 19.2f * u);
                    canvas.drawRoundRect(rect, 1.8f * u, 1.8f * u, strokePaint);
                    rect.set(13.4f * u, 13.4f * u, 19.2f * u, 19.2f * u);
                    canvas.drawRoundRect(rect, 1.8f * u, 1.8f * u, strokePaint);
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
