package com.ecarx.systemui.plugin;

import android.accessibilityservice.AccessibilityService;
import android.annotation.SuppressLint;
import android.os.Build;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

/** Android 11 emulator host. No access to other apps' window contents is needed. */
public final class EmulatorBarsService extends AccessibilityService implements AccessoryStatus.Preview {
    private float downY;

    @Override
    public double fuelPercent() {
        return 68;
    }

    @Override
    public String[] vehicleReadings() {
        if (!"ranchu".equals(Build.HARDWARE) && !"goldfish".equals(Build.HARDWARE)) return null;
        // BarOptions.VEHICLE order. Empty text shows just the active glass icon.
        return new String[]{"−12°", "23°", "", "", "", "2", "3", "1", "2", "1"};
    }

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
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence pkgSeq = event.getPackageName();
        if (pkgSeq == null || pkgSeq.length() == 0) return;
        String pkg = pkgSeq.toString();
        if ("com.google.android.inputmethod.latin".equals(pkg)) return;
        CharSequence clsSeq = event.getClassName();
        String cls = clsSeq == null ? "" : clsSeq.toString();
        Bundle bundle = new Bundle(4);
        bundle.putInt("displayId", 0);
        bundle.putString("packageName", pkg);
        bundle.putString("title", cls);
        bundle.putInt("type", WindowManager.LayoutParams.TYPE_BASE_APPLICATION);
        MainActivity.onWindowChange(bundle);
    }

    @Override
    public void onInterrupt() {}
}
