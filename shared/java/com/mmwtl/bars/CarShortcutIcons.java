package com.mmwtl.bars;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/** Shared 24-unit shortcut artwork for the launcher picker and SystemUI. */
public final class CarShortcutIcons {
    private CarShortcutIcons() {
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
        path.moveTo(11 * u, 2.5f * u);
        path.quadTo(12 * u, 0.6f * u, 13 * u, 2.5f * u);
        path.lineTo(22 * u, 20 * u);
        path.lineTo(15 * u, 16 * u);
        path.lineTo(12 * u, 10 * u);
        path.lineTo(9 * u, 16 * u);
        path.lineTo(2 * u, 20 * u);
        path.close();
        path.moveTo(12 * u, 17 * u);
        path.lineTo(20 * u, 21.5f * u);
        path.lineTo(12 * u, 20 * u);
        path.lineTo(4 * u, 21.5f * u);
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
