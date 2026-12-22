package android.car;

import android.content.Context;
import android.os.Handler;

/** Compile-only stub for OneOS {@code android.car.Car}. */
public final class Car {
    public static final String AUDIO_SERVICE = "audio";
    public static final long CAR_WAIT_TIMEOUT_DO_NOT_WAIT = 0L;

    public interface CarServiceLifecycleListener {
        void onLifecycleChanged(Car car, boolean ready);
    }

    public static Car createCar(Context context, Handler handler, long waitTimeoutMs,
                                CarServiceLifecycleListener statusChangeListener) {
        return null;
    }

    public Object getCarManager(String serviceName) {
        return null;
    }

    public void disconnect() {
    }
}
