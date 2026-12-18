package com.ecarx.systemui.plugin;

import android.graphics.Rect;
import android.util.Log;
import android.view.View;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.function.Consumer;

/** Uses the host SystemUI's SurfaceFlinger sampler, excluding the bar's own surface. */
final class BarSampling {
    private static final String HELPER = "com.android.systemui.statusbar.phone.RegionSamplingHelper";
    private final Consumer<Boolean> applyTheme;
    private View target;
    private Object helper;
    private Method destroy;
    private Boolean light;

    BarSampling(Consumer<Boolean> applyTheme) {
        this.applyTheme = applyTheme;
    }

    boolean resolve(boolean windowLight) {
        return light != null ? light : windowLight;
    }

    void update(View view, boolean enabled) {
        if (!enabled) {
            stop();
            return;
        }
        if (target == view) return;
        target = view;
        try {
            ClassLoader loader = SystemActions.getHostContext(view.getContext()).getClassLoader();
            Class<?> type = loader.loadClass(HELPER);
            Class<?> callback = loader.loadClass(HELPER + "$SamplingCallback");
            Method start = type.getDeclaredMethod("start", Rect.class);
            Method visible = type.getDeclaredMethod("setWindowVisible", boolean.class);
            destroy = type.getDeclaredMethod("stopAndDestroy");
            start.setAccessible(true);
            visible.setAccessible(true);
            destroy.setAccessible(true);
            Object listener = Proxy.newProxyInstance(loader, new Class<?>[]{callback}, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getSampledRegion": return bounds(view);
                    case "isSamplingEnabled": return target == view;
                    case "onRegionDarknessChanged":
                        boolean next = !(boolean) args[0];
                        if (target == view && (light == null || light != next)) {
                            light = next;
                            applyTheme.accept(next);
                        }
                        return null;
                    default: return method.invoke(this, args);
                }
            });
            helper = type.getConstructor(View.class, callback).newInstance(view, listener);
            // The controllers own teardown, including when the option changes without a detach.
            view.removeOnAttachStateChangeListener((View.OnAttachStateChangeListener) helper);
            visible.invoke(helper, true);
            start.invoke(helper, bounds(view));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Log.w(SystemActions.TAG, "Bar sampling unavailable, using window flags", e);
            stop();
            target = view; // Retry only after a toggle or reattach.
        }
    }

    private static Rect bounds(View view) {
        int[] xy = new int[2];
        view.getLocationOnScreen(xy);
        return new Rect(xy[0], xy[1], xy[0] + view.getWidth(), xy[1] + view.getHeight());
    }

    void stop() {
        if (helper != null) {
            target.removeOnLayoutChangeListener((View.OnLayoutChangeListener) helper);
            try {
                destroy.invoke(helper);
            } catch (ReflectiveOperationException | RuntimeException e) {
                Log.w(SystemActions.TAG, "Cannot stop bar sampling", e);
            }
            helper = null;
        }
        target = null;
        light = null;
    }
}
