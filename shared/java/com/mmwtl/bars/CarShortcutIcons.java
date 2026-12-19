package com.mmwtl.bars;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/** Shared 24-unit shortcut artwork for the launcher picker and SystemUI. */
public final class CarShortcutIcons {
    private CarShortcutIcons() {
    }

    public static void carPlay(Canvas canvas, float u, Paint stroke, Paint fill, Path path) {
        canvas.drawRoundRect(2 * u, 2 * u, 22 * u, 22 * u, 5 * u, 5 * u, stroke);
        path.reset();
        path.addCircle(12 * u, 12 * u, 7 * u, Path.Direction.CW);
        // Counter-clockwise play cutout.
        path.moveTo(10 * u, 8 * u);
        path.lineTo(10 * u, 16 * u);
        path.lineTo(16 * u, 12 * u);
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
        stroke.setStrokeWidth(1.6f * u);
        canvas.drawArc(1.5f * u, 12 * u, 22.5f * u, 21 * u, -8, 193, false, stroke);
        path.reset();
        path.moveTo(5 * u, 16 * u);
        path.lineTo(1.5f * u, 16 * u);
        path.lineTo(1.5f * u, 12.5f * u);
        canvas.drawPath(path, stroke);
        canvas.drawArc(3 * u, 5 * u, 7 * u, 9 * u, -120, 210, false, stroke);
        canvas.drawArc(3 * u, 9 * u, 7 * u, 13 * u, -90, 210, false, stroke);
        canvas.drawArc(9 * u, 5 * u, 14 * u, 13 * u, 180, 95, false, stroke);
        canvas.drawCircle(11 * u, 11 * u, 2 * u, stroke);
        canvas.drawRoundRect(15 * u, 5 * u, 19 * u, 13 * u, 2 * u, 2 * u, stroke);
        canvas.drawCircle(22 * u, 4 * u, 1 * u, stroke);
    }
}
