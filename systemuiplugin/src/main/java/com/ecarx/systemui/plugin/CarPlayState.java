package com.ecarx.systemui.plugin;

/** OneOS session and DCM use different numeric values for the same phases. */
final class CarPlayState {
    static final int CONNECTING = 1, ACTIVE = 2, DISCONNECTING = 3, DISCONNECTED = 4;
    static final int USB = 1, WIRELESS = 2;
    static final int DCM_CONNECTED = 1, DCM_CONNECTING = 2, DCM_DISCONNECTED = 3, DCM_DISCONNECTING = 4;

    private int session;
    private boolean failed;
    private boolean starting;
    String id = "";
    String address = "";
    String name = "";
    int transport;
    String switchTo;

    boolean active() {
        return session == ACTIVE;
    }

    boolean connecting() {
        return !failed && !active() && (session == CONNECTING || starting);
    }

    void beginConnection(String deviceId, int type) {
        failed = false;
        device(deviceId, DCM_CONNECTING, type);
    }

    boolean update(int status, int type) {
        boolean changed = session != status;
        if (status != session) {
            if (status == ACTIVE || (status == CONNECTING && id.isEmpty())) failed = false;
            starting = false;
        }
        session = status;
        if (status == ACTIVE && type != 0 && transport != type) {
            changed = true;
            transport = type;
        }
        return changed;
    }

    boolean device(String deviceId, int state, int type) {
        if (state == DCM_DISCONNECTED || state == DCM_DISCONNECTING) {
            if (!id.equals(deviceId)) return false;
            starting = false;
            if (session == CONNECTING) failed = true;
            if (state == DCM_DISCONNECTED) {
                id = address = name = "";
                transport = 0;
            }
        } else if (state == DCM_CONNECTING || state == DCM_CONNECTED) {
            if (failed && id.equals(deviceId) && transport == type && state == DCM_CONNECTING) {
                return false; // A late progress report cannot restart a failed attempt.
            }
            if (!id.equals(deviceId) || transport != type) {
                failed = false;
                switchTo = null;
                address = deviceId;
                name = "";
            }
            id = deviceId;
            transport = type;
            if (state == DCM_CONNECTING) starting = true;
        } else {
            return false;
        }
        return true;
    }

    String takeSwitch() {
        if (!id.isEmpty() || (session != DISCONNECTED && session != 0)) return null;
        String next = switchTo;
        switchTo = null;
        return next;
    }

    boolean usbConnecting() {
        return connecting() && transport == USB;
    }

    void fail() {
        failed = true;
        starting = false;
        switchTo = null;
    }

    String subtitle() {
        if (active()) {
            String phone = name.isEmpty() ? "Подключено" : name;
            if (transport == USB) return phone + "\nUSB";
            if (transport == WIRELESS) return phone + "\nБеспроводное";
            return phone;
        }
        String mode = transport == USB ? "USB" : transport == WIRELESS ? "Без проводов" : "";
        String label = connecting() ? "Подключение…"
                : session == DISCONNECTING ? "Отключение…" : "Подключить";
        return mode.isEmpty() || !connecting() ? label : mode + " • " + label;
    }
}
