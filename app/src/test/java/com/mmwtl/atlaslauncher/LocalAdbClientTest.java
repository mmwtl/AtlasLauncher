package com.mmwtl.atlaslauncher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.util.concurrent.atomic.AtomicReference;

public class LocalAdbClientTest {
    private static final int A_CNXN = 0x4e584e43;
    private static final int A_AUTH = 0x48545541;
    private static final int A_OPEN = 0x4e45504f;
    private static final int A_OKAY = 0x59414b4f;
    private static final int A_WRTE = 0x45545257;
    private static final int A_CLSE = 0x45534c43;

    @Rule
    public final TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void buildsAndReadsAdbPacketWithChecksum() throws IOException {
        byte[] payload = "shell:echo ok\0".getBytes(StandardCharsets.UTF_8);
        byte[] raw = LocalAdbClient.buildPacket(A_OPEN, 7, 0, payload);
        LocalAdbClient.Packet parsed = LocalAdbClient.readPacket(new DataInputStream(new ByteArrayInputStream(raw)));
        assertEquals(A_OPEN, parsed.command);
        assertEquals(7, parsed.arg0);
        assertEquals(0, parsed.arg1);
        assertEquals("shell:echo ok\0", new String(parsed.payload, StandardCharsets.UTF_8));
    }

    @Test
    public void encodesRsa2048PublicKeyStructAndSignsToken() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        KeyPair pair = gen.generateKeyPair();

        byte[] struct = LocalAdbClient.encodeAdbPublicKeyStruct((RSAPublicKey) pair.getPublic());
        assertEquals(524, struct.length);
        ByteBuffer buf = ByteBuffer.wrap(struct).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(64, buf.getInt(0));
        assertEquals(65537, buf.getInt(520));

        byte[] encoded = LocalAdbClient.encodeAdbPublicKey((RSAPublicKey) pair.getPublic(), "test@host");
        String text = new String(encoded, StandardCharsets.UTF_8);
        assertTrue(text.endsWith(" test@host\0"));

        byte[] sig = LocalAdbClient.signToken(pair.getPrivate(), new byte[20]);
        assertEquals(256, sig.length);
    }

    @Test
    public void recoveryClientClosesWithoutSendingAnAuthorizationKey() throws Exception {
        try (ServerSocket server = new ServerSocket(0)) {
            java.util.concurrent.FutureTask<Integer> reply = new java.util.concurrent.FutureTask<>(() -> {
                try (Socket socket = server.accept()) {
                    socket.setSoTimeout(3_000);
                    DataInputStream input = new DataInputStream(socket.getInputStream());
                    assertEquals(A_CNXN, LocalAdbClient.readPacket(input).command);
                    LocalAdbClient.writePacket(socket.getOutputStream(), A_AUTH, 1, 0, new byte[20]);
                    return input.read();
                }
            });
            new Thread(reply).start();
            LocalAdbClient client = new LocalAdbClient();
            try {
                client.exec("127.0.0.1", server.getLocalPort(), "id", 3_000);
                org.junit.Assert.fail("Expected authorization rejection");
            } catch (IOException expected) {
                assertTrue(expected.getMessage().contains("авторизац"));
            } finally {
                client.close();
            }
            assertEquals(-1, reply.get().intValue());
        }
    }

    @Test
    public void executesShellCommandOverMockAdbServerWithAuth() throws Exception {
        AtomicReference<Throwable> serverError = new AtomicReference<>();
        try (ServerSocket server = new ServerSocket(0)) {
            int port = server.getLocalPort();
            Thread thread = new Thread(() -> {
                try (Socket client = server.accept()) {
                    DataInputStream in = new DataInputStream(client.getInputStream());
                    OutputStream out = client.getOutputStream();

                    LocalAdbClient.Packet cnxn = LocalAdbClient.readPacket(in);
                    assertEquals(A_CNXN, cnxn.command);

                    // Challenge with AUTH_TOKEN; expect AUTH_SIGNATURE, then accept with CNXN.
                    LocalAdbClient.writePacket(out, A_AUTH, 1, 0, new byte[20]);
                    LocalAdbClient.Packet sig = LocalAdbClient.readPacket(in);
                    assertEquals(A_AUTH, sig.command);
                    assertEquals(2, sig.arg0);
                    assertEquals(256, sig.payload.length);

                    LocalAdbClient.writePacket(out, A_CNXN, 0x01000000, 4096,
                            "device::ro.product.name=atlas\0".getBytes(StandardCharsets.UTF_8));

                    LocalAdbClient.Packet open = LocalAdbClient.readPacket(in);
                    assertEquals(A_OPEN, open.command);
                    int localId = open.arg0;
                    int remoteId = 42;
                    LocalAdbClient.writePacket(out, A_OKAY, remoteId, localId, new byte[0]);
                    LocalAdbClient.writePacket(out, A_WRTE, remoteId, localId,
                            "floatValues: [825.0]\n".getBytes(StandardCharsets.UTF_8));
                    LocalAdbClient.Packet ack = LocalAdbClient.readPacket(in);
                    assertEquals(A_OKAY, ack.command);
                    LocalAdbClient.writePacket(out, A_CLSE, remoteId, localId, new byte[0]);
                } catch (Throwable t) {
                    serverError.set(t);
                }
            });
            thread.start();

            LocalAdbClient client = new LocalAdbClient(temp.newFolder("adb"));
            try {
                String out = client.exec("127.0.0.1", port, "dumpsys test", 3_000);
                assertEquals("floatValues: [825.0]\n", out);
            } finally {
                client.close();
            }
            thread.join(3_000);
            if (serverError.get() != null) throw new AssertionError(serverError.get());
        }
    }

    @Test
    public void validatesHostAndPort() {
        assertTrue(LocalAdbClient.isValidHost("127.0.0.1"));
        assertFalse(LocalAdbClient.isValidHost(""));
        assertFalse(LocalAdbClient.isValidHost("127.0.0.1 bad"));
        assertTrue(LocalAdbClient.isValidPort(5555));
        assertFalse(LocalAdbClient.isValidPort(0));
        assertFalse(LocalAdbClient.isValidPort(70000));
    }

    @Test
    public void detectsRootUidFromIdOutput() {
        assertTrue(LocalAdbClient.isRootIdOutput("uid=0(root) gid=0(root) groups=0(root)\n"));
        assertTrue(LocalAdbClient.isRootIdOutput("uid=0"));
        assertFalse(LocalAdbClient.isRootIdOutput("uid=2000(shell) gid=2000(shell)\n"));
        assertFalse(LocalAdbClient.isRootIdOutput("uid=01000(system)"));
        assertFalse(LocalAdbClient.isRootIdOutput(""));
        assertFalse(LocalAdbClient.isRootIdOutput(null));
    }

    @Test
    public void ensureRootSkipsRestartWhenAlreadyUid0() throws Exception {
        AtomicReference<Throwable> serverError = new AtomicReference<>();
        try (ServerSocket server = new ServerSocket(0)) {
            int port = server.getLocalPort();
            Thread thread = new Thread(() -> {
                try (Socket client = server.accept()) {
                    DataInputStream in = new DataInputStream(client.getInputStream());
                    OutputStream out = client.getOutputStream();

                    assertEquals(A_CNXN, LocalAdbClient.readPacket(in).command);
                    LocalAdbClient.writePacket(out, A_CNXN, 0x01000000, 4096,
                            "device::ro.product.name=atlas\0".getBytes(StandardCharsets.UTF_8));

                    LocalAdbClient.Packet open = LocalAdbClient.readPacket(in);
                    assertEquals(A_OPEN, open.command);
                    assertEquals("shell:id\0", new String(open.payload, StandardCharsets.UTF_8));
                    int localId = open.arg0;
                    LocalAdbClient.writePacket(out, A_OKAY, 10, localId, new byte[0]);
                    LocalAdbClient.writePacket(out, A_WRTE, 10, localId,
                            "uid=0(root) gid=0(root)\n".getBytes(StandardCharsets.UTF_8));
                    assertEquals(A_OKAY, LocalAdbClient.readPacket(in).command);
                    LocalAdbClient.writePacket(out, A_CLSE, 10, localId, new byte[0]);
                } catch (Throwable t) {
                    serverError.set(t);
                }
            });
            thread.start();

            LocalAdbClient client = new LocalAdbClient(temp.newFolder("adb-already-root"));
            try {
                client.ensureRoot("127.0.0.1", port, 3_000);
            } finally {
                client.close();
            }
            thread.join(3_000);
            if (serverError.get() != null) throw new AssertionError(serverError.get());
        }
    }

    @Test
    public void ensureRootRequestsRootServiceAndReconnects() throws Exception {
        AtomicReference<Throwable> serverError = new AtomicReference<>();
        try (ServerSocket server = new ServerSocket(0)) {
            int port = server.getLocalPort();
            Thread thread = new Thread(() -> {
                try {
                    // Connection 1: shell (uid=2000), receives root: and restarts.
                    try (Socket first = server.accept()) {
                        DataInputStream in = new DataInputStream(first.getInputStream());
                        OutputStream out = first.getOutputStream();

                        assertEquals(A_CNXN, LocalAdbClient.readPacket(in).command);
                        LocalAdbClient.writePacket(out, A_CNXN, 0x01000000, 4096,
                                "device::ro.product.name=atlas\0".getBytes(StandardCharsets.UTF_8));

                        LocalAdbClient.Packet idOpen = LocalAdbClient.readPacket(in);
                        assertEquals("shell:id\0", new String(idOpen.payload, StandardCharsets.UTF_8));
                        LocalAdbClient.writePacket(out, A_OKAY, 11, idOpen.arg0, new byte[0]);
                        LocalAdbClient.writePacket(out, A_WRTE, 11, idOpen.arg0,
                                "uid=2000(shell) gid=2000(shell)\n".getBytes(StandardCharsets.UTF_8));
                        assertEquals(A_OKAY, LocalAdbClient.readPacket(in).command);
                        LocalAdbClient.writePacket(out, A_CLSE, 11, idOpen.arg0, new byte[0]);
                        assertEquals(A_CLSE, LocalAdbClient.readPacket(in).command);

                        LocalAdbClient.Packet rootOpen = LocalAdbClient.readPacket(in);
                        assertEquals("root:\0", new String(rootOpen.payload, StandardCharsets.UTF_8));
                        LocalAdbClient.writePacket(out, A_OKAY, 12, rootOpen.arg0, new byte[0]);
                        LocalAdbClient.writePacket(out, A_WRTE, 12, rootOpen.arg0,
                                "restarting adbd as root\n".getBytes(StandardCharsets.UTF_8));
                        assertEquals(A_OKAY, LocalAdbClient.readPacket(in).command);
                        LocalAdbClient.writePacket(out, A_CLSE, 12, rootOpen.arg0, new byte[0]);
                    }

                    // Connection 2: restarted adbd now reports uid=0.
                    try (Socket second = server.accept()) {
                        DataInputStream in = new DataInputStream(second.getInputStream());
                        OutputStream out = second.getOutputStream();

                        assertEquals(A_CNXN, LocalAdbClient.readPacket(in).command);
                        LocalAdbClient.writePacket(out, A_CNXN, 0x01000000, 4096,
                                "device::ro.product.name=atlas\0".getBytes(StandardCharsets.UTF_8));

                        LocalAdbClient.Packet idOpen = LocalAdbClient.readPacket(in);
                        assertEquals("shell:id\0", new String(idOpen.payload, StandardCharsets.UTF_8));
                        LocalAdbClient.writePacket(out, A_OKAY, 21, idOpen.arg0, new byte[0]);
                        LocalAdbClient.writePacket(out, A_WRTE, 21, idOpen.arg0,
                                "uid=0(root) gid=0(root)\n".getBytes(StandardCharsets.UTF_8));
                        assertEquals(A_OKAY, LocalAdbClient.readPacket(in).command);
                        LocalAdbClient.writePacket(out, A_CLSE, 21, idOpen.arg0, new byte[0]);
                    }
                } catch (Throwable t) {
                    serverError.set(t);
                }
            });
            thread.start();

            LocalAdbClient client = new LocalAdbClient(temp.newFolder("adb-escalate-root"));
            try {
                client.ensureRoot("127.0.0.1", port, 5_000);
            } finally {
                client.close();
            }
            thread.join(5_000);
            if (serverError.get() != null) throw new AssertionError(serverError.get());
        }
    }
}
