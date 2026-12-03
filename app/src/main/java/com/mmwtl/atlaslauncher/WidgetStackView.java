package com.mmwtl.atlaslauncher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Matrix;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;

import java.util.function.IntConsumer;

/** Hosts a stacked widget and switches its active child on a vertical swipe. */
@SuppressLint({"ViewConstructor", "ClickableViewAccessibility"}) // Programmatic view with swipe and scroll actions.
final class WidgetStackView extends FrameLayout {
    private static final int AXIS_UNDECIDED = 0;
    private static final int AXIS_VERTICAL = 1;
    private static final int AXIS_HORIZONTAL = 2;

    private final IntConsumer onSwipe;
    private final int touchSlop;
    private final Matrix inverse = new Matrix();
    private final float[] point = new float[2];

    private float downX;
    private float downY;
    private int activePointerId = MotionEvent.INVALID_POINTER_ID;
    private int lockedAxis = AXIS_UNDECIDED;
    private boolean invalidGesture;
    private int swipeDirection;
    private boolean swipeEnabled = true;

    WidgetStackView(Context context, IntConsumer onSwipe) {
        super(context);
        this.onSwipe = onSwipe;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setContentDescription("Стак виджетов");
    }

    void setSwipeEnabled(boolean enabled) {
        swipeEnabled = enabled;
    }

    void step(int direction) {
        onSwipe.accept(direction);
    }

    @Override
    public boolean shouldDelayChildPressedState() {
        return swipeEnabled;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        if (!swipeEnabled) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                beginGesture(event);
                return false;

            case MotionEvent.ACTION_MOVE:
                return trackMove(event);

            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_POINTER_UP:
                invalidGesture = true;
                return false;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                activePointerId = MotionEvent.INVALID_POINTER_ID;
                return false;

            default:
                return false;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                beginGesture(event);
                return true;
            case MotionEvent.ACTION_MOVE:
                trackMove(event);
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_POINTER_UP:
                invalidGesture = true;
                return true;
            case MotionEvent.ACTION_UP:
                if (!invalidGesture && event.getPointerCount() == 1
                        && (downY - event.getY()) * swipeDirection > touchSlop)
                    onSwipe.accept(swipeDirection);
                activePointerId = MotionEvent.INVALID_POINTER_ID;
                return true;
            case MotionEvent.ACTION_CANCEL:
                activePointerId = MotionEvent.INVALID_POINTER_ID;
                invalidGesture = true;
                return true;
            default:
                return true;
        }
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setScrollable(true);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
    }

    @Override public boolean performAccessibilityAction(int action, Bundle arguments) {
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) {
            onSwipe.accept(1);
            return true;
        }
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
            onSwipe.accept(-1);
            return true;
        }
        return super.performAccessibilityAction(action, arguments);
    }

    @Override
    public void requestDisallowInterceptTouchEvent(boolean disallowIntercept) {
        if (swipeEnabled && lockedAxis == AXIS_UNDECIDED && disallowIntercept) {
            // Delay the child's request until we know whether this gesture is a scroll,
            // a stack swipe, or a horizontal desktop swipe.
            return;
        }
        super.requestDisallowInterceptTouchEvent(disallowIntercept);
    }

    private void beginGesture(MotionEvent event) {
        downX = event.getX();
        downY = event.getY();
        activePointerId = event.getPointerId(0);
        lockedAxis = AXIS_UNDECIDED;
        invalidGesture = false;
        swipeDirection = 0;
    }

    private boolean trackMove(MotionEvent event) {
        if (invalidGesture || lockedAxis != AXIS_UNDECIDED || event.getPointerCount() != 1) {
            return false;
        }

        int pointerIndex = event.findPointerIndex(activePointerId);
        if (pointerIndex < 0) {
            invalidGesture = true;
            return false;
        }

        float dx = event.getX(pointerIndex) - downX;
        float dy = event.getY(pointerIndex) - downY;
        float absDx = Math.abs(dx);
        float absDy = Math.abs(dy);
        if (Math.max(absDx, absDy) <= touchSlop) {
            return false;
        }

        if (absDy > absDx) {
            lockedAxis = AXIS_VERTICAL;
            int scrollDirection = dy < 0 ? 1 : -1;
            if (!canScrollAt(this, downX, downY, scrollDirection)) swipeDirection = scrollDirection;
            super.requestDisallowInterceptTouchEvent(true);
            return swipeDirection != 0;
        }

        lockedAxis = AXIS_HORIZONTAL;
        super.requestDisallowInterceptTouchEvent(false);
        return false;
    }

    private boolean canScrollAt(View view, float x, float y, int direction) {
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View child = group.getChildAt(i);
                if (child.getVisibility() != VISIBLE) {
                    continue;
                }
                float childX = x + group.getScrollX() - child.getLeft();
                float childY = y + group.getScrollY() - child.getTop();
                Matrix matrix = child.getMatrix();
                if (!matrix.isIdentity() && matrix.invert(inverse)) {
                    point[0] = childX;
                    point[1] = childY;
                    inverse.mapPoints(point);
                    childX = point[0];
                    childY = point[1];
                }
                if (childX >= 0 && childY >= 0
                        && childX < child.getWidth() && childY < child.getHeight()
                        && canScrollAt(child, childX, childY, direction)) return true;
            }
        }
        return view.canScrollVertically(direction);
    }
}
