package com.ecarx.systemui.plugin;

/** Open Headunit session state reported through SessionStateIntent and automation queries. */
final class AndroidAutoState {
    static final int DISCONNECTED = 0, CONNECTING = 1, CONNECTED = 2, PROJECTING = 3, FAILED = 4;
    static final String TRANSPORT_USB = "usb", TRANSPORT_WIFI = "wifi", TRANSPORT_SELF = "self";

    private int state = DISCONNECTED;
    private String transport = "";
    private String reason = "";

    int state() {
        return state;
    }

    String transport() {
        return transport;
    }

    String reason() {
        return reason;
    }

    boolean active() {
        return state == CONNECTED || state == PROJECTING;
    }

    boolean connecting() {
        return state == CONNECTING;
    }

    boolean failed() {
        return state == FAILED;
    }

    void reset() {
        state = DISCONNECTED;
        transport = "";
        reason = "";
    }

    boolean expire() {
        if (connecting()) return apply(FAILED, "", "timeout");
        return active() && apply(DISCONNECTED, "", "");
    }

    static boolean knownEvent(String state) {
        return mapEvent(state) >= 0;
    }

    /** Applies one SessionStateIntent broadcast. Returns whether the visible state changed. */
    boolean updateFromEvent(String newState, String newTransport, String newReason) {
        int mapped = mapEvent(newState);
        if (mapped < 0) return false;
        return apply(mapped, newTransport, newReason);
    }

    /**
     * Applies an ACTION_QUERY_STATE reply. The query is built from CommManager internals, so it
     * covers older builds that have the automation receiver but not SessionStateIntent.
     */
    boolean updateFromQuery(boolean connected, boolean wireless, String stateName) {
        int mapped;
        if ("TransportStarted".equals(stateName)) mapped = PROJECTING;
        else if ("Connecting".equals(stateName)) mapped = CONNECTING;
        else if ("Error".equals(stateName)) mapped = FAILED;
        else if (connected || "Connected".equals(stateName) || "StartingTransport".equals(stateName)
                || "HandshakeComplete".equals(stateName)) mapped = CONNECTED;
        // Release builds may report obfuscated class names while the phone wakes up.
        else if ((connecting() || failed()) && !"Disconnected".equals(stateName)) return false;
        else mapped = DISCONNECTED;
        String queryTransport = mapped == DISCONNECTED ? ""
                : wireless ? TRANSPORT_WIFI : connected ? TRANSPORT_USB : "";
        return apply(mapped, queryTransport, mapped == FAILED ? reason : "");
    }

    /** Immediate feedback after a connect command, until Open Headunit announces the session. */
    boolean markConnecting() {
        boolean changed = state != CONNECTING || !transport.isEmpty() || !reason.isEmpty();
        state = CONNECTING;
        transport = "";
        reason = "";
        return changed;
    }

    private boolean apply(int newState, String newTransport, String newReason) {
        if (newState == CONNECTING && "timeout".equals(reason)) return false;
        String normalizedTransport = normaliseTransport(newTransport);
        String normalizedReason = newReason == null ? "" : newReason.trim();
        if (newState == DISCONNECTED) {
            normalizedTransport = "";
            normalizedReason = "";
        } else if (newState != FAILED) {
            normalizedReason = "";
        }
        boolean changed = state != newState || !transport.equals(normalizedTransport)
                || !reason.equals(normalizedReason);
        state = newState;
        transport = normalizedTransport;
        reason = normalizedReason;
        return changed;
    }

    private static int mapEvent(String value) {
        if ("connecting".equals(value)) return CONNECTING;
        if ("connected".equals(value)) return CONNECTED;
        if ("projecting".equals(value)) return PROJECTING;
        if ("disconnected".equals(value)) return DISCONNECTED;
        if ("failed".equals(value)) return FAILED;
        return -1;
    }

    private static String normaliseTransport(String value) {
        if (TRANSPORT_USB.equals(value) || TRANSPORT_WIFI.equals(value) || TRANSPORT_SELF.equals(value)) {
            return value;
        }
        return "";
    }

    String subtitle() {
        String mode = transportLabel();
        switch (state) {
            case CONNECTING:
                return mode.isEmpty() ? "Подключение…" : mode + " • Подключение…";
            case CONNECTED:
            case PROJECTING:
                return mode.isEmpty() ? "Подключено" : mode + " • Подключено";
            case FAILED:
                return reasonText();
            default:
                return "Подключить";
        }
    }

    String reasonText() {
        if ("timeout".equals(reason)) return "Время вышло. Повторить";
        if ("handshake_failed".equals(reason)) return "Не удалось выполнить подключение";
        if ("peer_silent".equals(reason)) return "Телефон не отвечает";
        if ("connect_failed".equals(reason)) return "Не удалось подключиться";
        if ("user_exit".equals(reason)) return "Подключение отменено";
        return "Не удалось подключиться";
    }

    private String transportLabel() {
        if (TRANSPORT_WIFI.equals(transport)) return "Wi-Fi";
        if (TRANSPORT_USB.equals(transport)) return "USB";
        if (TRANSPORT_SELF.equals(transport)) return "Self Mode";
        return "";
    }
}
