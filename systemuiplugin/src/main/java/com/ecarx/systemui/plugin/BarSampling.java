package com.ecarx.systemui.plugin;

import android.annotation.TargetApi;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import android.view.CompositionSamplingListener;
import android.view.Display;
import android.view.SurfaceControl;
import android.view.View;
import android.view.ViewTreeObserver;

import com.mmwtl.bars.BarAppearance;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Samples median luma behind a bar via SurfaceFlinger's {@link CompositionSamplingListener}
 * (excluding the bar's own surface) so we can both adapt contrast to real content and detect
 * blank black regions behind non-edge-to-edge windows. Falls back to SystemUI's
 * {@code RegionSamplingHelper} if direct registration is unavailable.
 */
final class BarSampling {
    private static final String HELPER = "com.android.systemui.statusbar.phone.RegionSamplingHelper";
    private static final int MODE_OFF = 0;
    private static final int MODE_DIRECT = 1;
    private static final int MODE_HELPER = 2;
    private static final int MODE_UNAVAILABLE = 3;

    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "atlas-bar-sampling");
        t.setDaemon(true);
        return t;
    });

    private final Runnable onChanged;
    private final Handler main = new Handler(Looper.getMainLooper());

    private View target;
    private int mode = MODE_OFF;
    private Boolean sampledLight;
    private boolean empty;
    private boolean pendingEmpty;
    private float lastLuma = -1f;

    // Direct CompositionSamplingListener state
    private CompositionSamplingListener directListener;
    private Rect registeredRect;
    private boolean drawListenerAttached;
    private boolean drawRetryPosted;

    // RegionSamplingHelper fallback state
    private Object helper;
    private Method helperDestroy;

    private final Runnable markEmptyTask = this::onEmptyDelayElapsed;

    private void onEmptyDelayElapsed() {
        try {
            pendingEmpty = false;
            if (target != null && !empty) {
                empty = true;
                onChanged.run();
            }
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "BarSampling empty timer failed", t);
        }
    }

    private final View.OnLayoutChangeListener layoutListener =
            (v, l, t, r, b, ol, ot, or_, ob) -> {
                try {
                    if (target == v && mode == MODE_DIRECT) {
                        tryRegisterDirect(v);
                    }
                } catch (Throwable e) {
                    Log.w(SystemActions.TAG, "BarSampling layout update failed", e);
                }
            };

    private final ViewTreeObserver.OnDrawListener drawListener = () -> {
        View v = target;
        if (v != null && mode == MODE_DIRECT && !drawRetryPosted) {
            drawRetryPosted = true;
            main.post(() -> {
                drawRetryPosted = false;
                removeDrawListener(v);
                if (target == v && mode == MODE_DIRECT) {
                    try {
                        tryRegisterDirect(v);
                    } catch (Throwable e) {
                        Log.w(SystemActions.TAG, "BarSampling draw retry failed", e);
                    }
                }
            });
        }
    };

    BarSampling(Runnable onChanged) {
        this.onChanged = onChanged;
    }

    boolean hasSample() {
        return sampledLight != null;
    }

    boolean isLight() {
        return Boolean.TRUE.equals(sampledLight);
    }

    boolean isEmpty() {
        return empty;
    }

    String summary() {
        if (target == null || mode == MODE_OFF) return "off";
        if (mode == MODE_DIRECT) {
            if (lastLuma < 0f) return "waiting";
            String state = empty ? "empty" : (Boolean.TRUE.equals(sampledLight) ? "light" : "dark");
            return String.format(Locale.ROOT, "luma=%.3f (%s)", lastLuma, state);
        }
        if (mode == MODE_HELPER) {
            return sampledLight == null ? "helper:waiting" : ("helper:" + (sampledLight ? "light" : "dark"));
        }
        return "unavailable";
    }

    void update(View view, boolean enabled) {
        if (!enabled || view == null) {
            stop();
            return;
        }
        if (target == view) return;
        stop();
        target = view;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            startHelperFallback(view);
            return;
        }
        mode = MODE_DIRECT;
        view.addOnLayoutChangeListener(layoutListener);
        tryRegisterDirect(view);
    }

    @TargetApi(Build.VERSION_CODES.Q)
    private void tryRegisterDirect(View view) {
        if (target != view || mode != MODE_DIRECT) return;
        if (!view.isAttachedToWindow() || view.getWidth() <= 0 || view.getHeight() <= 0) {
            attachDrawListener(view);
            return;
        }
        SurfaceControl stopLayer;
        Method registerMethod;
        Method unregisterMethod;
        try {
            stopLayer = getStopLayer(view);
            registerMethod = findRegisterMethod();
            unregisterMethod = CompositionSamplingListener.class.getMethod(
                    "unregister", CompositionSamplingListener.class);
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "Direct sampling reflection failed, falling back to helper", t);
            startHelperFallback(view);
            return;
        }
        if (stopLayer == null || !stopLayer.isValid()) {
            attachDrawListener(view);
            return;
        }
        Rect bounds = bounds(view);
        if (bounds.isEmpty()) {
            attachDrawListener(view);
            return;
        }
        if (directListener != null && bounds.equals(registeredRect)) {
            return;
        }

        Object stopLayerArg;
        try {
            Class<?> stopParam = registerMethod.getParameterTypes()[2];
            if (IBinder.class.isAssignableFrom(stopParam)) {
                Method getHandle = SurfaceControl.class.getMethod("getHandle");
                stopLayerArg = getHandle.invoke(stopLayer);
                if (stopLayerArg == null) {
                    attachDrawListener(view);
                    return;
                }
            } else {
                stopLayerArg = stopLayer;
            }
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "Cannot resolve SurfaceControl stopLayer, falling back", t);
            startHelperFallback(view);
            return;
        }

        CompositionSamplingListener previous = directListener;
        CompositionSamplingListener next;
        try {
            next = new CompositionSamplingListener(main::post) {
                @Override
                public void onSampleCollected(float medianLuma) {
                    onLumaSample(this, medianLuma);
                }
            };
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "Cannot construct CompositionSamplingListener, falling back", t);
            startHelperFallback(view);
            return;
        }

        directListener = next;
        registeredRect = new Rect(bounds);
        Rect copy = new Rect(bounds);
        IO.execute(() -> {
            unregisterQuietly(previous, unregisterMethod);
            try {
                registerMethod.invoke(null, next, Display.DEFAULT_DISPLAY, stopLayerArg, copy);
            } catch (Throwable t) {
                Log.w(SystemActions.TAG, "CompositionSamplingListener.register failed, falling back", t);
                unregisterQuietly(next, unregisterMethod);
                main.post(() -> {
                    if (target == view && directListener == next) {
                        directListener = null;
                        registeredRect = null;
                        startHelperFallback(view);
                    }
                });
            }
        });
    }

    private void onLumaSample(CompositionSamplingListener sender, float medianLuma) {
        if (sender != directListener || target == null || mode != MODE_DIRECT) return;
        if (Float.isNaN(medianLuma)) return;

        boolean hadSample = sampledLight != null;
        lastLuma = medianLuma;
        boolean nextLight = BarAppearance.nextSampleLight(sampledLight, medianLuma);
        boolean lightChanged = !hadSample || sampledLight != nextLight;
        sampledLight = nextLight;

        boolean nowEmpty = BarAppearance.isEmptyLuma(medianLuma);
        if (nowEmpty) {
            if (!hadSample) {
                // First sample is already blank black; avoid an initial dark flash.
                empty = true;
                onChanged.run();
                return;
            }
            if (!empty && !pendingEmpty) {
                pendingEmpty = true;
                main.postDelayed(markEmptyTask, BarAppearance.EMPTY_DELAY_MS);
            }
            if (lightChanged) {
                onChanged.run();
            }
        } else {
            if (pendingEmpty) {
                pendingEmpty = false;
                main.removeCallbacks(markEmptyTask);
            }
            boolean emptyChanged = empty;
            empty = false;
            if (lightChanged || emptyChanged) {
                onChanged.run();
            }
        }
    }

    private void startHelperFallback(View view) {
        if (target != view) return;
        removeDrawListener(view);
        view.removeOnLayoutChangeListener(layoutListener);
        cancelPendingEmpty();
        empty = false;
        lastLuma = -1f;
        mode = MODE_HELPER;
        try {
            ClassLoader loader = SystemActions.getHostContext(view.getContext()).getClassLoader();
            Class<?> type = loader.loadClass(HELPER);
            Class<?> callback = loader.loadClass(HELPER + "$SamplingCallback");
            Method start = type.getDeclaredMethod("start", Rect.class);
            Method visible = type.getDeclaredMethod("setWindowVisible", boolean.class);
            helperDestroy = type.getDeclaredMethod("stopAndDestroy");
            start.setAccessible(true);
            visible.setAccessible(true);
            helperDestroy.setAccessible(true);
            Object listener = Proxy.newProxyInstance(loader, new Class<?>[]{callback}, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getSampledRegion": return bounds(view);
                    case "isSamplingEnabled": return target == view && mode == MODE_HELPER;
                    case "onRegionDarknessChanged":
                        boolean next = !(boolean) args[0];
                        if (target == view && mode == MODE_HELPER
                                && (sampledLight == null || sampledLight != next)) {
                            sampledLight = next;
                            onChanged.run();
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
            helper = null;
            helperDestroy = null;
            sampledLight = null;
            mode = MODE_UNAVAILABLE;
            onChanged.run();
        }
    }

    void stop() {
        cancelPendingEmpty();
        View old = target;
        target = null;
        mode = MODE_OFF;
        sampledLight = null;
        empty = false;
        lastLuma = -1f;
        registeredRect = null;
        drawRetryPosted = false;

        if (old != null) {
            removeDrawListener(old);
            old.removeOnLayoutChangeListener(layoutListener);
        }
        CompositionSamplingListener listener = directListener;
        directListener = null;
        if (listener != null) {
            Method unregisterMethod = findUnregisterMethodQuietly();
            IO.execute(() -> unregisterQuietly(listener, unregisterMethod));
        }
        if (helper != null) {
            if (old != null) {
                old.removeOnLayoutChangeListener((View.OnLayoutChangeListener) helper);
            }
            try {
                helperDestroy.invoke(helper);
            } catch (ReflectiveOperationException | RuntimeException e) {
                Log.w(SystemActions.TAG, "Cannot stop bar sampling", e);
            }
            helper = null;
            helperDestroy = null;
        }
    }

    private void cancelPendingEmpty() {
        if (pendingEmpty) {
            pendingEmpty = false;
            main.removeCallbacks(markEmptyTask);
        }
    }

    private void attachDrawListener(View view) {
        if (drawListenerAttached) return;
        ViewTreeObserver vto = view.getViewTreeObserver();
        if (vto.isAlive()) {
            vto.addOnDrawListener(drawListener);
            drawListenerAttached = true;
        }
    }

    private void removeDrawListener(View view) {
        if (!drawListenerAttached) return;
        drawListenerAttached = false;
        try {
            ViewTreeObserver vto = view.getViewTreeObserver();
            if (vto.isAlive()) {
                vto.removeOnDrawListener(drawListener);
            }
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "Cannot remove draw listener", t);
        }
    }

    @TargetApi(Build.VERSION_CODES.Q)
    private static SurfaceControl getStopLayer(View view) throws ReflectiveOperationException {
        Method getViewRootImpl = View.class.getMethod("getViewRootImpl");
        Object root = getViewRootImpl.invoke(view);
        if (root == null) return null;
        Method getSurfaceControl = root.getClass().getMethod("getSurfaceControl");
        Object sc = getSurfaceControl.invoke(root);
        return sc instanceof SurfaceControl ? (SurfaceControl) sc : null;
    }

    private static Method findRegisterMethod() throws NoSuchMethodException {
        for (Method m : CompositionSamplingListener.class.getMethods()) {
            if (!"register".equals(m.getName())) continue;
            Class<?>[] params = m.getParameterTypes();
            if (params.length == 4
                    && CompositionSamplingListener.class.isAssignableFrom(params[0])
                    && params[1] == int.class
                    && Rect.class.isAssignableFrom(params[3])) {
                return m;
            }
        }
        throw new NoSuchMethodException("CompositionSamplingListener.register");
    }

    private static Method findUnregisterMethodQuietly() {
        try {
            return CompositionSamplingListener.class.getMethod(
                    "unregister", CompositionSamplingListener.class);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void unregisterQuietly(CompositionSamplingListener listener, Method unregisterMethod) {
        if (listener == null) return;
        if (unregisterMethod != null) {
            try {
                unregisterMethod.invoke(null, listener);
            } catch (Throwable ignored) {
            }
        }
        try {
            listener.destroy();
        } catch (Throwable ignored) {
        }
    }

    private static Rect bounds(View view) {
        int[] xy = new int[2];
        view.getLocationOnScreen(xy);
        return new Rect(xy[0], xy[1], xy[0] + view.getWidth(), xy[1] + view.getHeight());
    }
}
