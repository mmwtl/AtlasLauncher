package android.car.media;

/** Compile-only stub for OneOS {@code android.car.media.CarAudioManager}. */
public final class CarAudioManager {
    public static final int PRIMARY_AUDIO_ZONE = 0;

    public static abstract class CarExtVolumeCallback {
        public void onGroupVolumeChanged(int zoneId, int groupId, int volume, int flags) {
        }

        public void onGroupMuteChanged(int zoneId, int groupId, boolean mute, int flags) {
        }
    }

    public void registerCarVolumeCallback(CarExtVolumeCallback callback) {
    }

    public void unregisterCarVolumeCallback(CarExtVolumeCallback callback) {
    }

    public int getGroupVolume(int groupId) {
        return 0;
    }

    public int getGroupMaxVolume(int groupId) {
        return 0;
    }

    public int getGroupMinVolume(int groupId) {
        return 0;
    }

    public void setGroupVolume(int groupId, int index, int flags) {
    }

    public boolean isGroupMute(int groupId) {
        return false;
    }

    public void setGroupMute(int groupId, boolean mute, int flags) {
    }

    public boolean isGroupSupportMute(int groupId) {
        return false;
    }
}
