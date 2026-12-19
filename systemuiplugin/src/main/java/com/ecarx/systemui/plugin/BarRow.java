package com.ecarx.systemui.plugin;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

/** Keep edge groups anchored and center the middle group within the available gap. */
final class BarRow extends LinearLayout {
    int centerStart;
    int rightStart;
    View app;
    View media;
    private final int[] widths = new int[3];

    BarRow(Context context) {
        super(context);
        setBaselineAligned(false);
    }

    private int zone(int index) {
        return index < centerStart ? 0 : index < rightStart ? 1 : 2;
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        if (app == null) {
            // Keep the relative touch widths of navigation, temperature and volume controls.
            int desired = getPaddingLeft() + getPaddingRight();
            int unit = Math.round(120 * getResources().getDisplayMetrics().density);
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child.getVisibility() == GONE) continue;
                LayoutParams lp = (LayoutParams) child.getLayoutParams();
                desired += lp.leftMargin + lp.rightMargin + lp.width + Math.round(unit * lp.weight);
            }
            super.onMeasure(MeasureSpec.makeMeasureSpec(Math.min(width, desired), MeasureSpec.EXACTLY), heightSpec);
        } else {
            // Measure labels before constraining the row so long titles cannot starve the last icons.
            super.onMeasure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), heightSpec);
            measureZones();
            int overflow = getMeasuredWidth() - width;
            if (zone(indexOfChild(media)) == 1) {
                int side = Math.max(getPaddingLeft() + widths[0], getPaddingRight() + widths[2]);
                int excess = 2 * side + widths[1] - width;
                if (excess > 0) overflow -= excess - shorten(media, excess, 180);
            }
            if (overflow > 0) overflow = shorten(media, overflow, 96);
            if (overflow > 0) overflow = shorten(app, overflow, 64);
            if (overflow > 0) {
                int available = width - getPaddingLeft() - getPaddingRight();
                for (int i = 0; i < getChildCount(); i++) {
                    View child = getChildAt(i);
                    if (child.getVisibility() == GONE) continue;
                    LayoutParams lp = (LayoutParams) child.getLayoutParams();
                    available -= lp.leftMargin + lp.rightMargin;
                }
                float ratio = Math.max(0, available) / (float) Math.max(1, available + overflow);
                for (int i = 0; i < getChildCount(); i++) {
                    View child = getChildAt(i);
                    if (child.getVisibility() != GONE) measureWidth(child, (int) (child.getMeasuredWidth() * ratio));
                }
            }
        }
        setMeasuredDimension(width, getMeasuredHeight());
    }

    private int shorten(View child, int overflow, int minDp) {
        if (child.getVisibility() == GONE) return overflow;
        int min = Math.round(minDp * getResources().getDisplayMetrics().density);
        int delta = Math.min(overflow, Math.max(0, child.getMeasuredWidth() - min));
        measureWidth(child, child.getMeasuredWidth() - delta);
        return overflow - delta;
    }

    private void measureWidth(View child, int width) {
        child.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(child.getMeasuredHeight(), MeasureSpec.EXACTLY));
    }

    private void measureZones() {
        java.util.Arrays.fill(widths, 0);
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            LayoutParams lp = (LayoutParams) child.getLayoutParams();
            widths[zone(i)] += lp.leftMargin + child.getMeasuredWidth() + lp.rightMargin;
        }
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        measureZones();
        int end = getWidth() - getPaddingRight() - widths[2];
        int center = Math.max(getPaddingLeft() + widths[0],
                Math.min((getWidth() - widths[1]) / 2, end - widths[1]));
        int x = getPaddingLeft();
        for (int i = 0; i < getChildCount(); i++) {
            if (i == centerStart) x = center;
            if (i == rightStart) x = end;
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            LayoutParams lp = (LayoutParams) child.getLayoutParams();
            x += lp.leftMargin;
            int y = (getHeight() - child.getMeasuredHeight()) / 2;
            child.layout(x, y, x + child.getMeasuredWidth(), y + child.getMeasuredHeight());
            x += child.getMeasuredWidth() + lp.rightMargin;
        }
    }
}
