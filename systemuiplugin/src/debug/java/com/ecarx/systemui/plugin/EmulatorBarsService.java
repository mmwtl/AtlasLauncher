package com.ecarx.systemui.plugin;

import android.accessibilityservice.AccessibilityService;
import android.annotation.SuppressLint;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityEvent;

/** Android 11 emulator host. No access to other apps' window contents is needed. */
public final class EmulatorBarsService extends AccessibilityService {
    private float downY;

    @Override
    @SuppressLint("ClickableViewAccessibility") // Swipe only on empty space. Child buttons handle clicks.
    protected void onServiceConnected() {
        MainActivity.startPreviewOverlays(this);
        StatusBarView bar = MainActivity.currentStatusBar();
        int threshold = ViewConfiguration.get(this).getScaledTouchSlop() * 3;
        bar.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                downY = event.getRawY();
            } else if (event.getActionMasked() == MotionEvent.ACTION_MOVE
                    && event.getRawY() - downY > threshold) {
                downY = Float.POSITIVE_INFINITY;
                performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);
            }
            return true;
        });
    }

    @Override
    public void onDestroy() {
        MainActivity.detachPreviewOverlays(this);
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {}

    @Override
    public void onInterrupt() {}
}
