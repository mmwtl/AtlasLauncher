package com.ecarx.systemui.plugin;

import android.car.Car;
import android.car.media.CarAudioManager;
import android.content.Context;
import android.media.AudioManager;
import android.os.Handler;
import android.util.Log;

/**
 * Connects to OneOS {@link CarAudioManager} so the status bar receives volume and mute callbacks
 * for every primary-zone audio group (media, navigation, voice, call, ring) and can adjust them
 * directly. Keeps all {@code android.car.*} references inside {@link Impl} so non-car Android
 * builds (emulator) never trigger {@link NoClassDefFoundError}.
 */
final class CarVolumeBridge {
    interface Listener {
        void onCarVolumeEvent(int groupId, int level, int max, boolean muted, boolean showUi);
    }

    private final Context context;
    private final Handler main;
    private final Listener listener;
    private Impl impl;

    CarVolumeBridge(Context context, Handler main, Listener listener) {
        this.context = context;
        this.main = main;
        this.listener = listener;
    }

    void start() {
        if (impl != null) return;
        try {
            Class.forName("android.car.Car");
            Class.forName("android.car.media.CarAudioManager");
            Class.forName("android.car.media.CarAudioManager$CarExtVolumeCallback");
        } catch (Throwable ignored) {
            return;
        }
        try {
            Impl created = new Impl(context, main, listener);
            created.start();
            impl = created;
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "CarVolumeBridge unavailable", t);
        }
    }

    void stop() {
        Impl active = impl;
        impl = null;
        if (active != null) {
            try {
                active.stop();
            } catch (Throwable ignored) {
            }
        }
    }

    boolean isConnected() {
        Impl active = impl;
        return active != null && active.isConnected();
    }

    SystemActions.VolumeState readGroup(int groupId) {
        Impl active = impl;
        return active != null ? active.readGroup(groupId) : null;
    }

    boolean setGroupVolume(int groupId, int level) {
        Impl active = impl;
        return active != null && active.setGroupVolume(groupId, level);
    }

    boolean toggleGroupMute(int groupId) {
        Impl active = impl;
        return active != null && active.toggleGroupMute(groupId);
    }

    private static final class Impl {
        private final Context context;
        private final Handler main;
        private final Listener listener;
        private Car car;
        private volatile CarAudioManager audioManager;
        private volatile boolean callbackRegistered;

        private final CarAudioManager.CarExtVolumeCallback callback =
                new CarAudioManager.CarExtVolumeCallback() {
                    @Override
                    public void onGroupVolumeChanged(int zoneId, int groupId, int volume, int flags) {
                        if (zoneId != CarAudioManager.PRIMARY_AUDIO_ZONE
                                || groupId == SystemActions.CAR_GROUP_PSD_HEADSET) {
                            return;
                        }
                        CarAudioManager mgr = audioManager;
                        int max = readMax(mgr, groupId);
                        boolean muted = volume <= 0 || readMuted(mgr, groupId);
                        boolean showUi = (flags & AudioManager.FLAG_SHOW_UI) != 0;
                        main.post(() -> listener.onCarVolumeEvent(groupId, volume, max, muted, showUi));
                    }

                    @Override
                    public void onGroupMuteChanged(int zoneId, int groupId, boolean mute, int flags) {
                        if (zoneId != CarAudioManager.PRIMARY_AUDIO_ZONE
                                || groupId == SystemActions.CAR_GROUP_PSD_HEADSET) {
                            return;
                        }
                        CarAudioManager mgr = audioManager;
                        int max = readMax(mgr, groupId);
                        int volume = readVolume(mgr, groupId);
                        boolean showUi = (flags & AudioManager.FLAG_SHOW_UI) != 0;
                        main.post(() -> listener.onCarVolumeEvent(groupId, volume, max, mute || volume <= 0, showUi));
                    }
                };

        Impl(Context context, Handler main, Listener listener) {
            this.context = context;
            this.main = main;
            this.listener = listener;
        }

        void start() {
            car = Car.createCar(context, main, Car.CAR_WAIT_TIMEOUT_DO_NOT_WAIT, (c, ready) -> {
                if (ready) {
                    attachAudioManager(c);
                } else {
                    detachAudioManager();
                }
            });
        }

        void stop() {
            detachAudioManager();
            Car c = car;
            car = null;
            if (c != null) {
                try {
                    c.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }

        boolean isConnected() {
            return audioManager != null && callbackRegistered;
        }

        SystemActions.VolumeState readGroup(int groupId) {
            CarAudioManager mgr = audioManager;
            if (mgr == null) return null;
            try {
                int max = readMax(mgr, groupId);
                int level = Math.max(0, Math.min(max, mgr.getGroupVolume(groupId)));
                boolean muted = level == 0 || readMuted(mgr, groupId);
                return new SystemActions.VolumeState(level, max, muted, true);
            } catch (Throwable t) {
                Log.w(SystemActions.TAG, "CarAudioManager.readGroup(" + groupId + ") failed", t);
                return null;
            }
        }

        boolean setGroupVolume(int groupId, int level) {
            CarAudioManager mgr = audioManager;
            if (mgr == null) return false;
            try {
                int max = readMax(mgr, groupId);
                int clamped = Math.max(0, Math.min(max, level));
                if (clamped > 0 && readMuted(mgr, groupId) && supportsMute(mgr, groupId)) {
                    mgr.setGroupMute(groupId, false, 0);
                }
                mgr.setGroupVolume(groupId, clamped, 0);
                return true;
            } catch (Throwable t) {
                Log.w(SystemActions.TAG, "CarAudioManager.setGroupVolume(" + groupId + ") failed", t);
                return false;
            }
        }

        boolean toggleGroupMute(int groupId) {
            CarAudioManager mgr = audioManager;
            if (mgr == null) return false;
            try {
                if (!supportsMute(mgr, groupId)) return false;
                boolean currentlyMuted = mgr.isGroupMute(groupId);
                mgr.setGroupMute(groupId, !currentlyMuted, 0);
                return true;
            } catch (Throwable t) {
                Log.w(SystemActions.TAG, "CarAudioManager.toggleGroupMute(" + groupId + ") failed", t);
                return false;
            }
        }

        private void attachAudioManager(Car c) {
            try {
                Object service = c.getCarManager(Car.AUDIO_SERVICE);
                if (service instanceof CarAudioManager) {
                    CarAudioManager mgr = (CarAudioManager) service;
                    audioManager = mgr;
                    mgr.registerCarVolumeCallback(callback);
                    callbackRegistered = true;
                }
            } catch (Throwable t) {
                Log.w(SystemActions.TAG, "Failed to register CarExtVolumeCallback", t);
                audioManager = null;
                callbackRegistered = false;
            }
        }

        private void detachAudioManager() {
            CarAudioManager mgr = audioManager;
            boolean registered = callbackRegistered;
            audioManager = null;
            callbackRegistered = false;
            if (mgr != null && registered) {
                try {
                    mgr.unregisterCarVolumeCallback(callback);
                } catch (Throwable ignored) {
                }
            }
        }

        private static int readMax(CarAudioManager mgr, int groupId) {
            if (mgr == null) return SystemActions.CAR_VOLUME_MAX;
            try {
                int max = mgr.getGroupMaxVolume(groupId);
                return max > 0 ? max : SystemActions.CAR_VOLUME_MAX;
            } catch (Throwable ignored) {
                return SystemActions.CAR_VOLUME_MAX;
            }
        }

        private static int readVolume(CarAudioManager mgr, int groupId) {
            if (mgr == null) return 0;
            try {
                return Math.max(0, mgr.getGroupVolume(groupId));
            } catch (Throwable ignored) {
                return 0;
            }
        }

        private static boolean readMuted(CarAudioManager mgr, int groupId) {
            if (mgr == null) return false;
            try {
                return mgr.isGroupMute(groupId);
            } catch (Throwable ignored) {
                return false;
            }
        }

        private static boolean supportsMute(CarAudioManager mgr, int groupId) {
            try {
                return mgr.isGroupSupportMute(groupId);
            } catch (Throwable ignored) {
                return true;
            }
        }
    }
}
