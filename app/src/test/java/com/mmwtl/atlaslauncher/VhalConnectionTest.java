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
                    reply(socket.getOutputStream(), probe, probe.substring(5, probe.indexOf(';')));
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
                    reply(out, probe, probe.substring(5, probe.indexOf(';')));
                    String command = in.readLine();
                    assertTrue(command.startsWith("test-vhal;"));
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

    private static void reply(OutputStream out, String command, String result) throws IOException {
        String marker = command.substring(command.lastIndexOf("echo ") + 5, command.length() - 2);
        out.write(("# " + command + "\r\n" + result + "\r\n" + marker + "0\r\n")
                .getBytes(StandardCharsets.UTF_8));
    }
}
