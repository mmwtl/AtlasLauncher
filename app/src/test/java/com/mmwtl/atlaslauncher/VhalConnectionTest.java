package com.mmwtl.atlaslauncher;

import static com.mmwtl.atlaslauncher.VhalConnection.*;
import static org.junit.Assert.*;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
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
    public void onlyLocalListenersAreCandidates() {
        assertEquals(2323, LocalTelnet.listenerPort("  1: 0100007F:0913 00000000:0000 0A"));
        assertEquals(23, LocalTelnet.listenerPort("2: 00000000:0017 00000000:0000 0A"));
        assertEquals(0, LocalTelnet.listenerPort("3: 0100007F:0913 00000000:0000 01"));
        assertEquals(0, LocalTelnet.listenerPort("4: 0101A8C0:0913 00000000:0000 0A"));
        assertEquals(0, LocalTelnet.listenerPort("sl local_address rem_address st"));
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
                    String probe = in.readLine();
                    reply(out, probe, probe.substring(5, probe.indexOf(';')));
                    assertEquals(255, in.read());
                    assertEquals(254, in.read());
                    assertEquals(1, in.read());
                    String command = in.readLine();
                    assertTrue(command.startsWith("test-vhal;"));
                    reply(out, command, "sample");
                }
                return null;
            });
            new Thread(peer).start();
            client.connect(server.getLocalPort(), true);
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
