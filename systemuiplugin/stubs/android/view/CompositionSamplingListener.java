package android.view;

import android.graphics.Rect;

import java.util.concurrent.Executor;

/** Compile-only stub for the hidden framework class present on Android 10+ (including OneOS API 30). */
public abstract class CompositionSamplingListener {
    public CompositionSamplingListener(Executor executor) {
    }

    public abstract void onSampleCollected(float medianLuma);

    public void destroy() {
    }

    public static void register(CompositionSamplingListener listener,
                                int displayId, SurfaceControl stopLayer, Rect samplingArea) {
    }

    public static void unregister(CompositionSamplingListener listener) {
    }
}
