package com.mmwtl.atlaslauncher;

import static com.mmwtl.atlaslauncher.VhalConnection.*;
import static org.junit.Assert.*;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

public class VhalConnectionTest {
    @Test
    public void autoPrioritizesLastSuccessAndNeverUsesCustomAddress() {
        assertArrayEquals(new int[]{ATLAS, PREFACE, TELNET}, order(AUTO, AUTO));
        assertArrayEquals(new int[]{ATLAS, PREFACE, TELNET}, order(AUTO, CUSTOM));
        assertArrayEquals(new int[]{PREFACE, ATLAS, TELNET}, order(AUTO, PREFACE));
        assertArrayEquals(new int[]{CACHED_TELNET, ATLAS, PREFACE, TELNET}, order(AUTO, TELNET));
        for (int mode : new int[]{ATLAS, PREFACE, TELNET, CUSTOM}) {
            assertArrayEquals(new int[]{mode}, order(mode, TELNET));
        }
    }

    @Test
    public void onlyLocalListenersAreCandidates() throws Exception {
        Map<String, InetAddress> hosts = new HashMap<>();
        InetAddress local = InetAddress.getByName("192.168.1.1");
        InetAddress ipv6 = InetAddress.getByName("::1");
        hosts.put(LocalTelnet.procAddress(ipv6), ipv6);
        String row = "4: 0101A8C0:0913 00000000:0000 0A";
        assertNull(LocalTelnet.listener(row, hosts));
        hosts.put(LocalTelnet.procAddress(local), local);
        assertEquals(new InetSocketAddress(local, 2323), LocalTelnet.listener(row, hosts));
        assertEquals(new InetSocketAddress(ipv6, 23), LocalTelnet.listener(
                "1: 00000000000000000000000001000000:0017 00000000:0000 0A", hosts));
        assertNull(LocalTelnet.listener(row.replace("0A", "01"), hosts));
        assertNull(LocalTelnet.listener(row.replace("0913", "15B3"), hosts));
        assertNull(LocalTelnet.listener("sl local_address rem_address st", hosts));
    }

    @Test
    public void standardPortComesBeforeDiscoveryAndAfterCachedEndpoint() throws Exception {
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        Map<String, InetAddress> hosts = new HashMap<>();
        hosts.put("00000000", loopback);
        InetSocketAddress standard = new InetSocketAddress(loopback, 23);
        InetSocketAddress cached = new InetSocketAddress(loopback, 2323);
        assertArrayEquals(new Object[]{standard},
                LocalTelnet.initialEndpoints(hosts, "127.0.0.1", 0, false).toArray());
        assertArrayEquals(new Object[]{cached, standard},
                LocalTelnet.initialEndpoints(hosts, "127.0.0.1", 2323, false).toArray());
        assertArrayEquals(new Object[]{standard},
                LocalTelnet.initialEndpoints(hosts, "127.0.0.1", 23, false).toArray());
        assertTrue(LocalTelnet.initialEndpoints(hosts, "192.0.2.123", 2323, true).isEmpty());
    }

    @Test
    public void ignoresStaleCachedAddress() {
        IOException error = assertThrows(IOException.class,
                () -> new LocalTelnet().connect("192.0.2.123", 2323, true));
        assertTrue(error.getMessage().contains("Сохранённый"));
    }

    @Test(timeout = 8000)
    public void acceptsSlowSilentShell() throws Exception {
        LocalTelnet client = new LocalTelnet();
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            FutureTask<Void> peer = new FutureTask<>(() -> {
                try (Socket socket = server.accept()) {
                    socket.setSoTimeout(2000);
                    BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(),
                            StandardCharsets.UTF_8));
                    String probe = in.readLine();
                    Thread.sleep(1200);
                    reply(socket.getOutputStream(), probe, "");
                    reply(socket.getOutputStream(), in.readLine(), "rpm");
                }
                return null;
            });
            new Thread(peer).start();
            client.connect("127.0.0.1", server.getLocalPort(), true);
            assertEquals("127.0.0.1", client.host());
            assertEquals("rpm\n", client.exec("test-vhal", 1000));
            peer.get(2, TimeUnit.SECONDS);
        } finally {
            client.close();
        }
    }

    @Test(timeout = 5000)
    public void telnetHandlesNegotiationEchoAndDisconnect() throws Exception {
        LocalTelnet client = new LocalTelnet();
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            FutureTask<Void> peer = new FutureTask<>(() -> {
                try (Socket socket = server.accept()) {
                    socket.setSoTimeout(2000);
                    OutputStream out = socket.getOutputStream();
                    out.write(new byte[]{-1, -5, 1, -1, -6, 1, 2, -1, -16});
                    BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(),
                            StandardCharsets.ISO_8859_1));
                    assertEquals(255, in.read());
                    assertEquals(254, in.read());
                    assertEquals(1, in.read());
                    String probe = in.readLine();
                    reply(out, probe, "");
                    String command = in.readLine();
                    assertTrue(command.contains("; test-vhal;"));
                    reply(out, command, "sample");
                }
                return null;
            });
            new Thread(peer).start();
            client.connect("127.0.0.1", server.getLocalPort(), true);
            assertEquals(server.getLocalPort(), client.port());
            assertEquals("sample\n", client.exec("test-vhal", 1000));
            peer.get(2, TimeUnit.SECONDS);
            assertThrows(IOException.class, () -> client.exec("test-vhal", 1000));
        } finally {
            client.close();
        }
    }

    @Test(timeout = 5000)
    public void telnetExecRawPreservesOutputAndSessionOnNonZeroExit() throws Exception {
        LocalTelnet client = new LocalTelnet();
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            FutureTask<Void> peer = new FutureTask<>(() -> {
                try (Socket socket = server.accept()) {
                    socket.setSoTimeout(2000);
                    OutputStream out = socket.getOutputStream();
                    BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(),
                            StandardCharsets.UTF_8));
                    String probe = in.readLine();
                    reply(out, probe, "");
                    String first = in.readLine();
                    replyWithCode(out, first, "partial output\r\n", 127);
                    String second = in.readLine();
                    assertTrue(second.contains("; echo "));
                    replyWithCode(out, second, "no-newline", 0);
                    String third = in.readLine();
                    assertTrue(third.endsWith("$?") && !third.contains(";;"));
                    replyWithCode(out, third, "boom\r\n", 1);
                }
                return null;
            });
            new Thread(peer).start();
            client.connect("127.0.0.1", server.getLocalPort(), true);
            LocalTelnet.Result failed = client.execRaw("missing-cmd", 1000);
            assertEquals(127, failed.exitCode);
            assertEquals("partial output\n", failed.output);
            LocalTelnet.Result inline = client.execRaw("inline-cmd", 1000);
            assertEquals(0, inline.exitCode);
            assertEquals("no-newline", inline.output);
            assertThrows(IOException.class, () -> client.exec("failing-cmd;", 1000));
            peer.get(2, TimeUnit.SECONDS);
        } finally {
            client.close();
        }
    }

    @Test(timeout = 5000)
    public void noEchoPromptStaysOutOfPidAndFailedMountReadIsRejected() throws Exception {
        LocalTelnet client = new LocalTelnet();
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            FutureTask<Void> peer = new FutureTask<>(() -> {
                try (Socket socket = server.accept()) {
                    socket.setSoTimeout(2000);
                    BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(),
                            StandardCharsets.UTF_8));
                    OutputStream out = socket.getOutputStream();
                    byte[] prompt = "root@cityray:/ # ".getBytes(StandardCharsets.UTF_8);
                    replyWithoutEcho(out, in.readLine(), "", 0);
                    for (int i = 0; i < 2; i++) {
                        out.write(prompt);
                        replyWithoutEcho(out, in.readLine(), "4261\r\n", 0);
                    }
                    out.write(prompt);
                    replyWithoutEcho(out, in.readLine(), "mount: Permission denied\r\n", 1);
                }
                return null;
            });
            new Thread(peer).start();
            client.connect("127.0.0.1", server.getLocalPort(), true);
            String first = client.exec("echo 4261", 1000);
            String second = client.exec("echo 4261", 1000);
            assertEquals("4261\n", first);
            assertTrue(SystemUiBarsController.isSystemUiPidStable(first, second));
            IOException error = assertThrows(IOException.class,
                    () -> client.exec(SystemUiBarsController.buildStatusCommand(), 1000));
            assertTrue(error.getMessage().contains("код 1"));
            peer.get(2, TimeUnit.SECONDS);
        } finally {
            client.close();
        }
    }

    @Test(timeout = 7000)
    public void barsReconnectAfterDisconnectAndRequireConfirmedRoot() throws Exception {
        LocalTelnet client = new LocalTelnet();
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            FutureTask<Void> peer = new FutureTask<>(() -> {
                for (int attempt = 0; attempt < 3; attempt++) {
                    try (Socket socket = server.accept()) {
                        socket.setSoTimeout(2000);
                        BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(),
                                StandardCharsets.UTF_8));
                        OutputStream out = socket.getOutputStream();
                        reply(out, in.readLine(), "");
                        String command = in.readLine();
                        if (attempt == 0) {
                            assertTrue(command.contains("; pid;"));
                            continue; // Lost connection during the SystemUI health check.
                        }
                        assertTrue(command.contains("; su 0 /system/bin/sh -c id;"));
                        replyWithCode(out, command, "uid=0(root)\r\n", attempt == 1 ? 0 : 1);
                        if (attempt == 1) reply(out, in.readLine(), "4261");
                    }
                }
                return null;
            });
            new Thread(peer).start();
            int port = server.getLocalPort();
            client.connect("127.0.0.1", port, true);
            assertThrows(IOException.class, () -> client.exec("pid", 1000));
            assertFalse(client.hasSession());
            SystemUiBarsController.RootMethod method = SystemUiBarsController.RootMethod.SU_ZERO;
            SystemUiBarsController.reconnectTelnetRoot(client, "127.0.0.1", port, method);
            assertEquals("4261\n", client.exec("pid", 1000));
            client.closeIfStale();
            assertFalse(client.hasSession());
            assertThrows(IOException.class,
                    () -> SystemUiBarsController.reconnectTelnetRoot(client, "127.0.0.1", port, method));
            assertFalse(client.hasSession());
            peer.get(2, TimeUnit.SECONDS);
        } finally {
            client.close();
        }
    }

    @Test(timeout = 7000)
    public void barsTelnetNonZeroExitPreservesDiagnosticsAndReusesSocketForEmergencyRestart() throws Exception {
        LocalTelnet client = new LocalTelnet();
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            FutureTask<Void> peer = new FutureTask<>(() -> {
                try (Socket socket = server.accept()) {
                    socket.setSoTimeout(2000);
                    BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(),
                            StandardCharsets.UTF_8));
                    OutputStream out = socket.getOutputStream();
                    reply(out, in.readLine(), "");
                    String failed = in.readLine();
                    assertTrue(failed.contains("; restore-idmap;"));
                    replyWithCode(out, failed, "cp: Permission denied\r\nsecond line ignored\r\n", 1);
                    String aliveProbe = in.readLine();
                    assertTrue(aliveProbe.contains("; true;"));
                    reply(out, aliveProbe, "");
                    String restart = in.readLine();
                    assertTrue(restart.contains("; restart-ui;"));
                    reply(out, restart, "");
                }
                return null;
            });
            new Thread(peer).start();
            int port = server.getLocalPort();
            client.connect("127.0.0.1", port, true);
            IOException primaryError = assertThrows(IOException.class,
                    () -> SystemUiBarsController.execTelnet(client, "restore-idmap", 1000));
            assertTrue(primaryError.getMessage().contains("код 1"));
            assertTrue(primaryError.getMessage().contains("cp: Permission denied"));
            assertFalse(primaryError.getMessage().contains("second line"));
            assertTrue(client.hasSession());
            IOException restartError = SystemUiBarsController.runEmergencyRestart(
                    client,
                    SystemUiBarsController.Transport.TELNET,
                    "127.0.0.1",
                    port,
                    SystemUiBarsController.RootMethod.SU_ZERO,
                    unused -> SystemUiBarsController.execTelnet(client, "restart-ui", 1000),
                    primaryError);
            assertNull(restartError);
            assertEquals(0, primaryError.getSuppressed().length);
            assertTrue(client.hasSession());
            peer.get(2, TimeUnit.SECONDS);
        } finally {
            client.close();
        }
    }

    @Test(timeout = 7000)
    public void barsEmergencyRestartReconnectsAfterDropAndSuppressesSecondaryError() throws Exception {
        LocalTelnet client = new LocalTelnet();
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            FutureTask<Void> peer = new FutureTask<>(() -> {
                for (int attempt = 0; attempt < 3; attempt++) {
                    try (Socket socket = server.accept()) {
                        socket.setSoTimeout(2000);
                        BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(),
                                StandardCharsets.UTF_8));
                        OutputStream out = socket.getOutputStream();
                        reply(out, in.readLine(), "");
                        String command = in.readLine();
                        if (attempt == 0) {
                            assertTrue(command.contains("; restore-idmap;"));
                            continue; // Drop connection during restoreBarInsets.
                        }
                        assertTrue(command.contains("; su 0 /system/bin/sh -c id;"));
                        if (attempt == 1) {
                            replyWithCode(out, command, "uid=0(root)\r\n", 0);
                            String restart = in.readLine();
                            assertTrue(restart.contains("; restart-ui;"));
                            reply(out, restart, "");
                        } else {
                            replyWithCode(out, command, "uid=2000(shell)\r\n", 1);
                        }
                    }
                }
                return null;
            });
            new Thread(peer).start();
            int port = server.getLocalPort();
            client.connect("127.0.0.1", port, true);
            IOException primaryError = assertThrows(IOException.class,
                    () -> SystemUiBarsController.execTelnet(client, "restore-idmap", 1000));
            assertFalse(client.hasSession());
            IOException ok = SystemUiBarsController.runEmergencyRestart(
                    client,
                    SystemUiBarsController.Transport.TELNET,
                    "127.0.0.1",
                    port,
                    SystemUiBarsController.RootMethod.SU_ZERO,
                    unused -> SystemUiBarsController.execTelnet(client, "restart-ui", 1000),
                    primaryError);
            assertNull(ok);
            assertEquals(0, primaryError.getSuppressed().length);

            // Second failure where root probe fails -> secondary error is attached via addSuppressed.
            client.close();
            IOException original = new IOException("restore failed");
            IOException secondary = SystemUiBarsController.runEmergencyRestart(
                    client,
                    SystemUiBarsController.Transport.TELNET,
                    "127.0.0.1",
                    port,
                    SystemUiBarsController.RootMethod.SU_ZERO,
                    unused -> SystemUiBarsController.execTelnet(client, "restart-ui", 1000),
                    original);
            assertNotNull(secondary);
            assertEquals(1, original.getSuppressed().length);
            assertSame(secondary, original.getSuppressed()[0]);
            peer.get(2, TimeUnit.SECONDS);
        } finally {
            client.close();
        }
    }

    private static void reply(OutputStream out, String command, String result) throws IOException {
        replyWithCode(out, command, result + "\r\n", 0);
    }

    private static void replyWithCode(OutputStream out, String command, String result, int code) throws IOException {
        out.write(("# " + command + "\r\n").getBytes(StandardCharsets.UTF_8));
        replyWithoutEcho(out, command, result, code);
    }

    private static void replyWithoutEcho(OutputStream out, String command, String result, int code) throws IOException {
        String start = command.substring(5, command.indexOf(';'));
        String marker = command.substring(command.lastIndexOf("echo ") + 5, command.length() - 2);
        out.write((start + "\r\n" + result + marker + code + "\r\n").getBytes(StandardCharsets.UTF_8));
    }
}
