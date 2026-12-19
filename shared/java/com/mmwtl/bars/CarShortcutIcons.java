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

    public static void car(Canvas canvas, float u, Paint stroke, Paint fill, Path path) {
        path.reset();
        path.moveTo(3 * u, 10 * u);
        path.lineTo(5 * u, 5 * u);
        path.quadTo(5.5f * u, 4 * u, 7 * u, 4 * u);
        path.lineTo(17 * u, 4 * u);
        path.quadTo(18.5f * u, 4 * u, 19 * u, 5 * u);
        path.lineTo(21 * u, 10 * u);
        canvas.drawPath(path, stroke);
        canvas.drawRoundRect(2.5f * u, 10 * u, 21.5f * u, 18 * u, 2 * u, 2 * u, stroke);
        for (int x = 6; x <= 18; x += 12) {
            canvas.drawCircle(x * u, 14 * u, 1.3f * u, fill);
            canvas.drawRoundRect((x - 2) * u, 18 * u, (x + 2) * u, 21 * u, u, u, fill);
        }
    }
}
