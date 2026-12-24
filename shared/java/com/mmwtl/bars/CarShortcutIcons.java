package com.mmwtl.bars;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/** Shared 24-unit shortcut artwork for the launcher picker and SystemUI. */
public final class CarShortcutIcons {
    private CarShortcutIcons() {
    }

    public static void homeOutline(Canvas canvas, float u, Paint strokePaint, Path path) {
        strokePaint.setStrokeWidth(Math.max(1.5f, 2.1f * u));
        path.reset();
        path.moveTo(4.5f * u, 11.2f * u);
        path.lineTo(12f * u, 4.5f * u);
        path.lineTo(19.5f * u, 11.2f * u);
        path.moveTo(6.5f * u, 9.8f * u);
        path.lineTo(6.5f * u, 19f * u);
        path.lineTo(17.5f * u, 19f * u);
        path.lineTo(17.5f * u, 9.8f * u);
        canvas.drawPath(path, strokePaint);
    }

    public static void fanOutline(Canvas canvas, float u, Paint strokePaint, Path path) {
        // Stock OneOS outlined 4-blade HVAC fan (ic_fan_light_normal):
        // hollow center hub ring + 4 wide sweeping blades with 90-degree symmetry.
        strokePaint.setStrokeWidth(Math.max(1.45f, 1.55f * u));
        canvas.drawCircle(12f * u, 12f * u, 2.55f * u, strokePaint);
        for (int i = 0; i < 4; i++) {
            canvas.save();
            canvas.rotate(i * 90f, 12f * u, 12f * u);
            path.reset();
            path.moveTo(11.35f * u, 9.5f * u);
            path.cubicTo(11.45f * u, 6.7f * u, 12.95f * u, 4.7f * u, 12.4f * u, 3.55f * u);
            path.cubicTo(11.8f * u, 2.35f * u, 8.6f * u, 2.65f * u, 6.15f * u, 5.05f * u);
            path.cubicTo(3.85f * u, 7.35f * u, 4.75f * u, 10.65f * u, 9.5f * u, 11.4f * u);
            canvas.drawPath(path, strokePaint);
            canvas.restore();
        }
    }

    public static void home(Canvas canvas, float u, Paint fill, Path path) {
        path.reset();
        path.moveTo(2 * u, 11 * u);
        path.lineTo(12 * u, 2 * u);
        path.lineTo(22 * u, 11 * u);
        path.lineTo(20 * u, 11 * u);
        path.lineTo(20 * u, 21 * u);
        path.lineTo(14 * u, 21 * u);
        path.lineTo(14 * u, 14 * u);
        path.lineTo(10 * u, 14 * u);
        path.lineTo(10 * u, 21 * u);
        path.lineTo(4 * u, 21 * u);
        path.lineTo(4 * u, 11 * u);
        path.close();
        canvas.drawPath(path, fill);
    }

    public static void fan(Canvas canvas, float u, Paint fill, Path path) {
        canvas.drawCircle(12 * u, 12 * u, 1.7f * u, fill);
        path.reset();
        path.moveTo(10 * u, 10 * u);
        path.cubicTo(3 * u, 2 * u, 17 * u, -1 * u, 14 * u, 6 * u);
        path.lineTo(13 * u, 9.5f * u);
        path.close();
        for (int i = 0; i < 4; i++) {
            canvas.drawPath(path, fill);
            canvas.rotate(90, 12 * u, 12 * u);
        }
    }

    public static void carPlay(Canvas canvas, float u, Paint stroke, Paint fill, Path path) {
        canvas.drawArc(3 * u, 3 * u, 21 * u, 21 * u, 35, 290, false, stroke);
        path.reset();
        path.moveTo(9 * u, 6.5f * u);
        path.lineTo(17.5f * u, 12 * u);
        path.lineTo(9 * u, 17.5f * u);
        path.close();
        canvas.drawPath(path, fill);
    }

    public static void androidAuto(Canvas canvas, float u, Paint fill, Path path) {
        path.reset();
        path.moveTo(10.85f * u, 2.75f * u);
        path.quadTo(12f * u, 0.8f * u, 13.15f * u, 2.75f * u);
        path.lineTo(21.65f * u, 17.55f * u);
        path.quadTo(22.6f * u, 19.3f * u, 20.65f * u, 19.3f * u);
        path.lineTo(18.9f * u, 19.3f * u);
        path.lineTo(12f * u, 7.2f * u);
        path.lineTo(5.1f * u, 19.3f * u);
        path.lineTo(3.35f * u, 19.3f * u);
        path.quadTo(1.4f * u, 19.3f * u, 2.35f * u, 17.55f * u);
        path.close();

        path.moveTo(12f * u, 9.4f * u);
        path.lineTo(19.05f * u, 21.75f * u);
        path.lineTo(18.65f * u, 22.15f * u);
        path.lineTo(12f * u, 19.55f * u);
        path.lineTo(5.35f * u, 22.15f * u);
        path.lineTo(4.95f * u, 21.75f * u);
        path.close();
        canvas.drawPath(path, fill);
    }

    public static void camera360(Canvas canvas, float u, Paint stroke, Path path) {
        canvas.drawRoundRect(8.5f * u, 4 * u, 15.5f * u, 20 * u, 2.5f * u, 2.5f * u, stroke);
        canvas.drawLine(9 * u, 9 * u, 15 * u, 9 * u, stroke);
        canvas.drawLine(9 * u, 16 * u, 15 * u, 16 * u, stroke);
        for (int i = 0; i < 2; i++) {
            canvas.drawArc(2 * u, 2 * u, 22 * u, 22 * u, 140, 80, false, stroke);
            path.reset();
            path.moveTo(1.3f * u, 5.5f * u);
            path.lineTo(4.4f * u, 5.5f * u);
            path.lineTo(4.4f * u, 8.6f * u);
            canvas.drawPath(path, stroke);
            canvas.rotate(180, 12 * u, 12 * u);
        }
    }

    public static void camera360Digits(Canvas canvas, float u, Paint stroke, Path path) {
        stroke.setStrokeWidth(1.7f * u);
        for (int i = 0; i < 2; i++) {
            canvas.drawArc(2 * u, 2 * u, 22 * u, 22 * u, 222, 96, false, stroke);
            path.reset();
            path.moveTo(15 * u, 5.3f * u);
            path.lineTo(18.7f * u, 5.3f * u);
            path.lineTo(18.7f * u, 1.6f * u);
            canvas.drawPath(path, stroke);
            canvas.rotate(180, 12 * u, 12 * u);
        }

        stroke.setStrokeWidth(1.5f * u);
        canvas.drawArc(1 * u, 8 * u, 5.5f * u, 12 * u, -140, 230, false, stroke);
        canvas.drawArc(1 * u, 12 * u, 5.5f * u, 16 * u, -90, 230, false, stroke);
        path.reset();
        path.moveTo(11.5f * u, 8 * u);
        path.quadTo(8 * u, 8 * u, 8 * u, 13.75f * u);
        canvas.drawPath(path, stroke);
        canvas.drawCircle(10.25f * u, 13.75f * u, 2.25f * u, stroke);
        canvas.drawRoundRect(15 * u, 8 * u, 19.5f * u, 16 * u, 2.25f * u, 2.25f * u, stroke);
        stroke.setStrokeWidth(1.2f * u);
        canvas.drawCircle(22.4f * u, 7.8f * u, 1 * u, stroke);
    }
}
