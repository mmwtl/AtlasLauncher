package com.mmwtl.atlaslauncher;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.FileReader;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Local VHAL transport. Only connect to loopback, never to other machines on the car network. */
final class LocalTelnet {
    private static final int IAC = 255;
    private static final int WILL = 251, WONT = 252, DO = 253, DONT = 254, SB = 250, SE = 240;
    private Socket socket;
    private BufferedInputStream input;
    private OutputStream output;
    private int readTimeout;
    private int port;
    private int offset;

    int port() {
        return port;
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

    static int listenerPort(String row) {
        String[] parts = row.trim().split("\\s+");
        if (parts.length < 4 || !"0A".equals(parts[3])) return 0;
        String[] local = parts[1].split(":");
        if (local.length != 2 || local[1].length() != 4) return 0;
        switch (local[0]) {
            case "0100007F":
            case "00000000":
            case "00000000000000000000000000000000":
            case "0000000000000000FFFF00000100007F":
                try {
                    return Integer.parseInt(local[1], 16);
                } catch (NumberFormatException ignored) {
                    return 0;
                }
            default:
                return 0;
        }
    }

    private static List<Integer> localPorts() {
        Set<Integer> ports = new LinkedHashSet<>();
        ports.add(23);
        ports.add(2323);
        for (String file : new String[]{"/proc/net/tcp", "/proc/net/tcp6"}) {
            try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
                String row;
                while ((row = reader.readLine()) != null) {
                    int candidate = listenerPort(row);
                    if (candidate > 0) ports.add(candidate);
                }
            } catch (IOException | SecurityException ignored) {
                // Some builds restrict /proc/net. Known and previously saved ports still work.
            }
        }
        ports.remove(LocalAdbClient.DEFAULT_PORT);
        ports.remove(LocalAdbClient.PREFACE_PORT);
        return new ArrayList<>(ports);
    }

    void connect(int preferred, boolean preferredOnly) throws IOException {
        if (socket != null) return;
        long deadline = System.nanoTime() + 3_000_000_000L;
        if (preferred > 0 && tryOpen(preferred, deadline)) return;
        if (!preferredOnly) {
            List<Integer> ports = localPorts();
            for (int i = 0; i < ports.size() && System.nanoTime() < deadline; i++) {
                offset %= ports.size();
                int candidate = ports.get(offset++);
                if (candidate != preferred && tryOpen(candidate, deadline)) return;
            }
        }
        throw new IOException("Локальный Telnet не найден");
    }

    private boolean tryOpen(int candidate, long deadline) {
        try {
            socket = new Socket();
            readTimeout = 0;
            socket.connect(new InetSocketAddress(LocalAdbClient.DEFAULT_HOST, candidate), 250);
            input = new BufferedInputStream(socket.getInputStream());
            output = socket.getOutputStream();
            // Require a Telnet greeting or shell prompt before sending anything to a dynamic port.
            if (candidate != 23 && candidate != 2323) {
                input.mark(256);
                int previous = read(Math.min(deadline, System.nanoTime() + 200_000_000L));
                boolean greeting = previous == IAC;
                long promptDeadline = Math.min(deadline, System.nanoTime() + 200_000_000L);
                for (int i = 0; !greeting && i < 254; i++) {
                    int next = read(promptDeadline);
                    greeting = (previous == '#' || previous == '$') && next == ' ';
                    previous = next;
                }
                if (!greeting) throw new IOException("Нет приглашения shell");
                input.reset();
            }
            String probe = "atlas_" + UUID.randomUUID();
            if (exchange("echo " + probe, Math.min(deadline, System.nanoTime() + 800_000_000L))
                    .trim().endsWith(probe)) {
                port = candidate;
                return true;
            }
        } catch (IOException ignored) {
            // Continue with the next local endpoint.
        }
        close();
        return false;
    }

    String exec(String command, int timeoutMs) throws IOException {
        try {
            return exchange(command, System.nanoTime() + timeoutMs * 1_000_000L);
        } catch (IOException error) {
            close();
            throw error;
        }
    }

    private String exchange(String command, long deadline) throws IOException {
        String marker = "atlas_" + UUID.randomUUID();
        output.write((command + "; echo " + marker + "$?\n").getBytes(StandardCharsets.UTF_8));
        output.flush();
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        StringBuilder result = new StringBuilder();
        while (result.length() + line.size() < 262144) {
            int b = read(deadline);
            if (b == IAC) {
                int op = read(deadline);
                if (op >= WILL && op <= DONT) {
                    int option = read(deadline);
                    if (op == WILL || op == DO) {
                        output.write(new byte[]{(byte) IAC, (byte) (op == WILL ? DONT : WONT), (byte) option});
                    }
                } else if (op == SB) {
                    while (read(deadline) != IAC || read(deadline) != SE) { }
                } else if (op == IAC) line.write(IAC);
            } else if (b == '\n') {
                String text = line.toString("UTF-8");
                line.reset();
                if (text.contains(marker + "$?")) {
                    result.setLength(0); // Discard prompt and echoed command.
                } else if (text.startsWith(marker)) {
                    if (!text.equals(marker + "0")) throw new IOException("Ошибка команды Telnet");
                    return result.toString();
                } else {
                    result.append(text).append('\n');
                }
            } else if (b != '\r') {
                line.write(b);
            }
        }
        throw new IOException("Слишком длинный ответ Telnet");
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
