package com.mmwtl.atlaslauncher;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.FileReader;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Local VHAL transport. Only use addresses assigned to this head unit. */
final class LocalTelnet {
    static final class Result {
        final String output;
        final int exitCode;

        Result(String output, int exitCode) {
            this.output = output;
            this.exitCode = exitCode;
        }
    }

    private static final String ANY_IPV6 = "00000000000000000000000000000000";
    private static final int IAC = 255;
    private static final int WILL = 251, WONT = 252, DO = 253, DONT = 254, SB = 250, SE = 240;
    private Socket socket;
    private BufferedInputStream input;
    private OutputStream output;
    private int readTimeout;
    private InetSocketAddress endpoint;
    private int offset;

    int port() {
        return endpoint.getPort();
    }

    String host() {
        return endpoint.getAddress().getHostAddress();
    }

    boolean hasSession() {
        return socket != null;
    }

    // A peer may have closed an idle session. Only probe before a new series of bars commands.
    void closeIfStale() {
        if (socket == null) return;
        try {
            exec("true", 2_500);
        } catch (IOException stale) {
            close();
        }
    }

    void close() {
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
            socket = null;
        }
    }

    // /proc/net/tcp6 stores each 32-bit word in little-endian order on OneOS.
    static String procAddress(InetAddress address) {
        byte[] bytes = address.getAddress();
        StringBuilder hex = new StringBuilder();
        for (int i = 0; i < bytes.length; i++) {
            int b = bytes[i ^ 3] & 255;
            hex.append("0123456789ABCDEF".charAt(b >> 4)).append("0123456789ABCDEF".charAt(b & 15));
        }
        return hex.toString();
    }

    private static Map<String, InetAddress> localAddresses() throws IOException {
        Map<String, InetAddress> hosts = new HashMap<>();
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        InetAddress loopback6 = InetAddress.getByName("::1");
        hosts.put(procAddress(loopback), loopback);
        hosts.put(procAddress(loopback6), loopback6);
        hosts.put("00000000", loopback);
        hosts.put(ANY_IPV6, loopback6);
        hosts.put("0000000000000000FFFF00000100007F", loopback);
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface network = interfaces.nextElement();
                if (!network.isUp()) continue;
                for (InetAddress address : Collections.list(network.getInetAddresses())) {
                    hosts.put(procAddress(address), address);
                }
            }
        } catch (IOException | SecurityException ignored) {
            // Loopback remains available even when interface enumeration is restricted.
        }
        return hosts;
    }

    static InetSocketAddress listener(String row, Map<String, InetAddress> hosts) {
        String[] parts = row.trim().split("\\s+");
        if (parts.length < 4 || !"0A".equals(parts[3])) return null;
        String[] local = parts[1].split(":");
        if (local.length != 2 || local[1].length() != 4) return null;
        InetAddress address = hosts.get(local[0]);
        if (address == null) return null;
        try {
            int port = Integer.parseInt(local[1], 16);
            if (port <= 0 || port == LocalAdbClient.DEFAULT_PORT || port == LocalAdbClient.PREFACE_PORT) return null;
            return new InetSocketAddress(address, port);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    static Set<InetSocketAddress> initialEndpoints(Map<String, InetAddress> hosts, String savedHost,
                                                   int savedPort, boolean preferredOnly) {
        Set<InetSocketAddress> endpoints = new LinkedHashSet<>();
        if (savedPort > 0) {
            for (InetAddress host : hosts.values()) {
                if (host.getHostAddress().equals(savedHost)) {
                    endpoints.add(new InetSocketAddress(host, savedPort));
                    break;
                }
            }
        }
        if (!preferredOnly) endpoints.add(new InetSocketAddress(hosts.get("00000000"), 23));
        return endpoints;
    }

    void connect(String savedHost, int savedPort, boolean preferredOnly) throws IOException {
        if (socket != null) return;
        long deadline = System.nanoTime() + 15_000_000_000L;
        Map<String, InetAddress> hosts = localAddresses();
        Set<InetSocketAddress> initial = initialEndpoints(hosts, savedHost, savedPort, preferredOnly);
        for (InetSocketAddress candidate : initial) {
            if (tryOpen(candidate, deadline)) return;
        }
        if (preferredOnly) throw new IOException("Сохранённый Telnet недоступен");

        Set<InetSocketAddress> listeners = new LinkedHashSet<>();
        boolean restricted = false;
        for (String file : new String[]{"/proc/net/tcp", "/proc/net/tcp6"}) {
            try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
                String row;
                while ((row = reader.readLine()) != null) {
                    InetSocketAddress candidate = listener(row, hosts);
                    if (candidate == null) continue;
                    listeners.add(candidate);
                    if (row.trim().split("\\s+", 3)[1].startsWith(ANY_IPV6 + ":")) {
                        // A dual-stack wildcard can accept IPv4 even if IPv6 is disabled.
                        listeners.add(new InetSocketAddress(hosts.get("00000000"), candidate.getPort()));
                    }
                }
            } catch (IOException | SecurityException ignored) {
                restricted = true;
            }
        }
        listeners.add(new InetSocketAddress(hosts.get("00000000"), 2323));
        listeners.removeAll(initial);
        List<InetSocketAddress> candidates = new ArrayList<>(listeners);
        candidates.sort((a, b) -> Integer.compare(b.getPort(), a.getPort()));
        int tried = 0;
        while (tried < candidates.size() && System.nanoTime() < deadline) {
            offset %= candidates.size();
            tried++;
            if (tryOpen(candidates.get(offset++), deadline)) return;
        }
        throw new IOException("Локальный Telnet не найден. Проверено адресов: "
                + (initial.size() + tried) + "/" + (initial.size() + candidates.size())
                + (restricted ? ". Доступ к списку портов ограничен" : "")
                + (System.nanoTime() >= deadline ? ". Истекло время поиска" : ""));
    }

    private boolean tryOpen(InetSocketAddress candidate, long deadline) {
        try {
            socket = new Socket();
            readTimeout = 0;
            long remainingMs = (deadline - System.nanoTime()) / 1_000_000L;
            if (remainingMs <= 0) throw new SocketTimeoutException();
            socket.connect(candidate, (int) Math.min(1000, remainingMs));
            input = new BufferedInputStream(socket.getInputStream());
            output = socket.getOutputStream();
            long bannerDeadline = Math.min(deadline, System.nanoTime() + 500_000_000L);
            while (true) {
                int b;
                try {
                    b = read(bannerDeadline);
                } catch (SocketTimeoutException done) {
                    break;
                }
                if (b == IAC) negotiate(bannerDeadline);
            }
            // BusyBox can stay silent until the first command. Require both shell markers.
            if (exchange("true", Math.min(deadline, System.nanoTime() + 5_000_000_000L)).exitCode == 0) {
                endpoint = candidate;
                return true;
            }
        } catch (IOException ignored) {
            // Continue with the next local endpoint.
        }
        close();
        return false;
    }

    String exec(String command, int timeoutMs) throws IOException {
        Result result = execRaw(command, timeoutMs);
        if (result.exitCode != 0) {
            close();
            throw new IOException("Ошибка команды Telnet (код " + result.exitCode + ")");
        }
        return result.output;
    }

    /** Executes a command and returns stdout with exit code without closing on non-zero exit. */
    Result execRaw(String command, int timeoutMs) throws IOException {
        if (socket == null) throw new IOException("Telnet отключён");
        try {
            return exchange(command, System.nanoTime() + timeoutMs * 1_000_000L);
        } catch (IOException error) {
            close();
            throw error;
        }
    }

    private boolean negotiate(long deadline) throws IOException {
        int op = read(deadline);
        if (op >= WILL && op <= DONT) {
            int option = read(deadline);
            if (op == WILL || op == DO) {
                output.write(new byte[]{(byte) IAC, (byte) (op == WILL ? DONT : WONT), (byte) option});
            }
        } else if (op == SB) {
            while (read(deadline) != IAC || read(deadline) != SE) { }
        }
        return op == IAC;
    }

    private Result exchange(String command, long deadline) throws IOException {
        String marker = "atlas_" + UUID.randomUUID();
        String start = marker + "_begin";
        String trimmed = trimEnd(command);
        String separator = trimmed.endsWith(";") ? " echo " : "; echo ";
        output.write(("echo " + start + "; " + trimmed + separator + marker + "$?\n")
                .getBytes(StandardCharsets.UTF_8));
        output.flush();
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        StringBuilder result = new StringBuilder();
        boolean started = false;
        for (int bytes = 0; bytes < 262144; bytes++) {
            int b = read(deadline);
            if (b == IAC) {
                if (negotiate(deadline)) line.write(IAC);
            } else if (b == '\n') {
                String text = line.toString("UTF-8");
                line.reset();
                if (!started) {
                    // A no-echo shell can prepend the previous prompt to the first line.
                    started = text.endsWith(start);
                } else {
                    int markerIdx = text.indexOf(marker);
                    if (markerIdx >= 0) {
                        int code = parseExitCode(text.substring(markerIdx + marker.length()));
                        if (code >= 0) {
                            if (markerIdx > 0) result.append(text, 0, markerIdx);
                            return new Result(result.toString(), code);
                        }
                    }
                    result.append(text).append('\n');
                }
            } else if (b != '\r') {
                line.write(b);
            }
        }
        throw new IOException("Слишком длинный ответ Telnet");
    }

    private static String trimEnd(String value) {
        int end = value.length();
        while (end > 0 && Character.isWhitespace(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(0, end);
    }

    private static int parseExitCode(String tail) {
        String trimmed = tail.trim();
        if (trimmed.isEmpty() || trimmed.length() > 5) return -1;
        int value = 0;
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c < '0' || c > '9') return -1;
            value = value * 10 + (c - '0');
        }
        return value;
    }

    private int read(long deadline) throws IOException {
        long left = deadline - System.nanoTime();
        if (left <= 0) throw new SocketTimeoutException("Истекло время ожидания Telnet");
        int timeout = (int) (left / 1_000_000L) + 1;
        if (timeout != readTimeout) {
            socket.setSoTimeout(timeout);
            readTimeout = timeout;
        }
        int b = input.read();
        if (b < 0) throw new EOFException("Telnet отключён");
        return b;
    }
}
