package com.ecarx.systemui.plugin;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;
import android.widget.LinearLayout;

import com.mmwtl.bars.BarOptions;
import com.mmwtl.bars.BarOptions.Backdrop;

/** Keep edge groups anchored and center the middle group within the available gap. */
final class BarRow extends LinearLayout {
    final int[] backdropColors = new int[Backdrop.values().length];
    int rounding;
    int singleHeight;
    int doubleHeight;
    int zoneTransparency = 100;
    boolean lightZones;
    private final Paint zonePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    int[] percent;
    private final int[] slots = new int[3];
    int centerStart;
    int rightStart;
    View app;
    View media;
    View call;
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
            super.onMeasure(widthSpec, heightSpec);
            if (percent == null) balanceNavigation();
        } else {
            // Measure labels before constraining the row so long titles cannot starve the last icons.
            super.onMeasure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), heightSpec);
            int overflow = getMeasuredWidth() - width;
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
        if (percent != null) measureSlots(width - getPaddingLeft() - getPaddingRight());
        setMeasuredDimension(width, getMeasuredHeight());
    }

    private void measureSlots(int available) {
        slots[0] = Math.round(available * percent[0] / 100f);
        slots[2] = Math.round(available * percent[2] / 100f);
        slots[1] = available - slots[0] - slots[2];
        measureZones();
        if (app != null) {
            for (View text : new View[]{media, app}) {
                if (text == call) continue; // Borrow spare space before truncating a caller.
                int z = zone(indexOfChild(text));
                int excess = widths[z] - slots[z];
                if (excess > 0) widths[z] -= excess - shorten(text, excess, text == app ? 64 : 96);
            }
        } else {
            // Reserve room for fixed dividers and keep densely packed buttons usable.
            int unit = Math.round(72 * getResources().getDisplayMetrics().density);
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child.getVisibility() == GONE) continue;
                LayoutParams lp = (LayoutParams) child.getLayoutParams();
                if (lp.weight > 0) widths[zone(i)] -= Math.max(0,
                        child.getMeasuredWidth() - Math.round(unit * lp.weight));
            }
        }
        // Borrow only unused space when a requested zone is narrower than its contents.
        for (int z = 0; z < 3; z++) {
            for (int j = 0; j < 3 && slots[z] < widths[z]; j++) {
                int take = Math.min(widths[z] - slots[z], Math.max(0, slots[j] - widths[j]));
                slots[j] -= take;
                slots[z] += take;
            }
        }
        if (app == null) {
            measureZones();
            resizeSide(0, centerStart, slots[0] - widths[0]);
            resizeSide(centerStart, rightStart, slots[1] - widths[1]);
            resizeSide(rightStart, getChildCount(), slots[2] - widths[2]);
        }
    }

    private void balanceNavigation() {
        measureZones();
        if (widths[0] == 0 || widths[1] == 0 || widths[2] == 0) return;

        // Transfer spare width from the wider side to center the middle group.
        // Never shrink controls below their normal size just to force symmetry.
        int wider = widths[0] > widths[2] ? 0 : 2;
        int unit = getMeasuredHeight() - getPaddingTop() - getPaddingBottom();
        int spare = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (zone(i) != wider || child.getVisibility() == GONE) continue;
            LayoutParams lp = (LayoutParams) child.getLayoutParams();
            if (lp.weight > 0) spare += child.getMeasuredWidth() - Math.round(unit * lp.weight);
        }
        int shift = Math.min(spare, Math.abs(widths[0] - widths[2]) / 2);
        if (shift <= 0) return;
        resizeSide(0, centerStart, wider == 0 ? -shift : shift);
        resizeSide(rightStart, getChildCount(), wider == 2 ? -shift : shift);
    }

    private void resizeSide(int start, int end, int delta) {
        int remaining = 0;
        for (int i = start; i < end; i++) {
            View child = getChildAt(i);
            if (child.getVisibility() != GONE && ((LayoutParams) child.getLayoutParams()).weight > 0) {
                remaining += child.getMeasuredWidth();
            }
        }
        for (int i = start; i < end && remaining > 0; i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE || ((LayoutParams) child.getLayoutParams()).weight == 0) continue;
            int old = child.getMeasuredWidth();
            int extra = Math.round((float) delta * old / remaining);
            measureWidth(child, old + extra);
            delta -= extra;
            remaining -= old;
        }
    }

    private int shorten(View child, int overflow, int minDp) {
        if (child.getVisibility() == GONE) return overflow;
        int min = child == call ? child.getMinimumWidth() : Math.round(minDp * getResources().getDisplayMetrics().density);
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

    @Override protected void dispatchDraw(Canvas canvas) {
        if (app != null) drawBackdrops(canvas);
        if (zoneTransparency < 100) {
            float dp = getResources().getDisplayMetrics().density;
            zonePaint.setColor(BarConfig.background(lightZones ? 0xFFCAD2DB : 0xFF404854, zoneTransparency));
            for (int z = 0; z < 3; z++) {
                int left = getWidth(), right = 0;
                for (int i = 0; i < getChildCount(); i++) {
                    View child = getChildAt(i);
                    if (zone(i) != z || child.getVisibility() != VISIBLE) continue;
                    left = Math.min(left, child.getLeft());
                    right = Math.max(right, child.getRight());
                }
                if (right > left) canvas.drawRoundRect(left + 2 * dp, 6 * dp, right - 2 * dp,
                        getHeight() - 6 * dp, 20 * dp, 20 * dp, zonePaint);
            }
        }
        super.dispatchDraw(canvas);
    }

    private void drawBackdrops(Canvas canvas) {
        Backdrop active = null;
        int left = 0, right = 0, activeZone = -1, height = 0;
        float activeAlpha = 1f;
        for (int i = 0; i <= getChildCount(); i++) {
            View child = getChildAt(i);
            if (child != null && (child.getVisibility() == GONE || child.getAlpha() <= 0.01f)) continue;
            Object tag = child != null && child.getVisibility() == VISIBLE ? child.getTag() : null;
            Backdrop next = tag instanceof Backdrop ? (Backdrop) tag : null;
            float nextAlpha = child != null ? child.getAlpha() : 1f;
            boolean sameAlpha = Math.abs(nextAlpha - activeAlpha) < 0.01f;
            if (next != active || zone(i) != activeZone || !sameAlpha) {
                if (active != null && backdropColors[active.ordinal()] != 0) {
                    int base = backdropColors[active.ordinal()];
                    int alpha = Math.round(Color.alpha(base) * activeAlpha);
                    if (alpha > 0) {
                        zonePaint.setColor((base & 0x00FFFFFF) | (alpha << 24));
                        int top = (getHeight() - height) / 2;
                        float radius = BarOptions.backdropRadius(height, rounding);
                        canvas.drawRoundRect(left, top, right, top + height, radius, radius, zonePaint);
                    }
                }
                active = next;
                activeZone = zone(i);
                activeAlpha = nextAlpha;
                if (active != null) {
                    left = child.getLeft() - ((LayoutParams) child.getLayoutParams()).leftMargin * 3 / 4;
                    boolean stacked = (active == Backdrop.TIME || active == Backdrop.TEMP)
                            && child instanceof LinearLayout && ((LinearLayout) child).getOrientation() == VERTICAL;
                    height = stacked ? doubleHeight : singleHeight;
                }
            }
            if (active != null) {
                right = child.getRight() + ((LayoutParams) child.getLayoutParams()).rightMargin * 3 / 4;
            }
        }
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        measureZones();
        int end = getWidth() - getPaddingRight() - widths[2];
        int center = Math.max(getPaddingLeft() + widths[0],
                Math.min((getWidth() - widths[1]) / 2, end - widths[1]));
        if (percent != null) center = getPaddingLeft() + slots[0] + (slots[1] - widths[1]) / 2;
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
