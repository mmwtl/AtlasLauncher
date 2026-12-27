package com.mmwtl.atlaslauncher;

import android.content.Context;
import android.util.Base64;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;

import javax.crypto.Cipher;

/**
 * Minimal pure-Java ADB-over-TCP client for talking to local {@code adbd} (e.g. {@code 127.0.0.1:5555})
 * without external libraries. Supports both unauthenticated userdebug {@code adbd} and RSA-2048
 * {@code AUTH} handshakes.
 */
final class LocalAdbClient {
    static final String DEFAULT_HOST = "127.0.0.1";
    static final int DEFAULT_PORT = 5555;
    static final int PREFACE_PORT = 7777;

    private static final String TAG = "AtlasAdb";
    private static final int A_CNXN = 0x4e584e43;
    private static final int A_AUTH = 0x48545541;
    private static final int A_OPEN = 0x4e45504f;
    private static final int A_OKAY = 0x59414b4f;
    private static final int A_CLSE = 0x45534c43;
    private static final int A_WRTE = 0x45545257;

    private static final int AUTH_TOKEN = 1;
    private static final int AUTH_SIGNATURE = 2;
    private static final int AUTH_RSAPUBLICKEY = 3;

    private static final int PROTOCOL_VERSION = 0x01000000;
    private static final int MAX_PAYLOAD = 256 * 1024;
    private static final int CONNECT_TIMEOUT_MS = 3_000;
    private static final int READ_TIMEOUT_MS = 4_000;
    private static final int MAX_OUTPUT_BYTES = 256 * 1024;
    private static final int RSA_WORDS = 64; // 2048 bits / 32

    // ASN.1 DigestInfo prefix for SHA-1 (used by ADB AUTH_SIGNATURE).
    private static final byte[] SHA1_DIGEST_INFO_PREFIX = {
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e,
            0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14
    };

    private final File keyDir;
    private KeyPair keyPair;
    private Socket socket;
    private DataInputStream in;
    private OutputStream out;
    private String connectedHost;
    private int connectedPort;
    private int nextLocalId = 1;

    /** Background recovery must never create keys or open an authorization dialog. */
    LocalAdbClient() {
        keyDir = null;
    }

    LocalAdbClient(Context context) {
        this(new File(context.getApplicationContext().getNoBackupFilesDir(), "adb"));
    }

    LocalAdbClient(File keyDir) {
        this.keyDir = keyDir;
    }

    synchronized boolean isConnectedTo(String host, int port) {
        return socket != null && !socket.isClosed() && socket.isConnected()
                && host.equals(connectedHost) && port == connectedPort;
    }

    synchronized void close() {
        Socket old = socket;
        socket = null;
        in = null;
        out = null;
        connectedHost = null;
        connectedPort = 0;
        if (old != null) {
            try {
                old.close();
            } catch (IOException ignored) {
            }
        }
    }

    /** Executes a shell command on {@code host:port} and returns stdout, or throws {@link IOException}. */
    synchronized String exec(String host, int port, String command, int timeoutMs) throws IOException {
        return openService(host, port, "shell:" + command, timeoutMs);
    }

    /**
     * Ensures {@code adbd} on {@code host:port} is running as {@code uid=0} (root).
     * If {@code id} is already {@code uid=0}, returns immediately; otherwise requests {@code root:}
     * and reconnects while {@code adbd} restarts.
     */
    synchronized void ensureRoot(String host, int port, int timeoutMs) throws IOException {
        if (!isValidHost(host) || !isValidPort(port)) {
            throw new IOException("Некорректный адрес ADB: " + host + ":" + port);
        }
        String idBefore = exec(host, port, "id", Math.min(3_000, Math.max(1_000, timeoutMs)));
        if (isRootIdOutput(idBefore)) {
            return;
        }
        String reply = "";
        try {
            reply = openService(host, port, "root:", Math.min(4_000, Math.max(1_000, timeoutMs)));
        } catch (IOException ignored) {
            // adbd commonly drops the socket immediately while restarting as root.
        } finally {
            close();
        }
        String lower = reply.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("cannot run as root") || lower.contains("production builds")) {
            throw new IOException("adbd не поддерживает root: " + reply.trim());
        }

        long deadline = System.currentTimeMillis() + Math.max(3_000, timeoutMs);
        IOException lastError = null;
        while (System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(300);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IOException("Ожидание перезапуска adbd прервано", interrupted);
            }
            try {
                String idAfter = exec(host, port, "id", 2_500);
                if (isRootIdOutput(idAfter)) {
                    return;
                }
                lastError = new IOException("ADB после root всё ещё не uid=0: " + idAfter.trim());
            } catch (IOException error) {
                lastError = error;
            }
        }
        if (lastError != null) {
            throw new IOException("Не удалось перевести ADB в root: " + lastError.getMessage(), lastError);
        }
        throw new IOException("Не удалось перевести ADB в root (таймаут ожидания)");
    }

    static boolean isRootIdOutput(String output) {
        if (output == null) return false;
        int idx = output.indexOf("uid=0");
        while (idx >= 0) {
            int after = idx + 5;
            if (after == output.length()) return true;
            char c = output.charAt(after);
            if (!Character.isDigit(c)) return true;
            idx = output.indexOf("uid=0", after);
        }
        return false;
    }

    private String openService(String host, int port, String service, int timeoutMs) throws IOException {
        if (!isValidHost(host) || !isValidPort(port)) {
            throw new IOException("Некорректный адрес ADB: " + host + ":" + port);
        }
        ensureConnected(host, port);
        int localId = nextLocalId++;
        if (nextLocalId <= 0) nextLocalId = 1;
        socket.setSoTimeout(Math.max(500, timeoutMs));
        try {
            byte[] dest = (service + "\0").getBytes(StandardCharsets.UTF_8);
            writePacket(out, A_OPEN, localId, 0, dest);

            int remoteId = 0;
            ByteArrayOutputStream stdout = new ByteArrayOutputStream();
            while (true) {
                Packet packet = readPacket(in);
                if (packet.command == A_OKAY && packet.arg1 == localId) {
                    remoteId = packet.arg0;
                } else if (packet.command == A_WRTE && packet.arg1 == localId) {
                    if (remoteId == 0) remoteId = packet.arg0;
                    if (packet.payload.length > 0 && stdout.size() < MAX_OUTPUT_BYTES) {
                        int allow = Math.min(packet.payload.length, MAX_OUTPUT_BYTES - stdout.size());
                        stdout.write(packet.payload, 0, allow);
                    }
                    writePacket(out, A_OKAY, localId, remoteId, new byte[0]);
                } else if (packet.command == A_CLSE && (packet.arg1 == localId || packet.arg0 == remoteId)) {
                    writePacket(out, A_CLSE, localId, packet.arg0, new byte[0]);
                    break;
                } else if (packet.command == A_CLSE) {
                    // Stale close from a previous stream.
                    continue;
                } else if (packet.command == A_CNXN) {
                    // Ignore unexpected reconnect banner.
                    continue;
                }
            }
            return stdout.toString(StandardCharsets.UTF_8.name());
        } catch (IOException error) {
            close();
            throw error;
        }
    }

    private void ensureConnected(String host, int port) throws IOException {
        if (isConnectedTo(host, port)) return;
        close();
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
            s.setSoTimeout(READ_TIMEOUT_MS);
            DataInputStream input = new DataInputStream(s.getInputStream());
            OutputStream output = s.getOutputStream();

            byte[] identity = "host::features=shell_v2,cmd\0".getBytes(StandardCharsets.UTF_8);
            writePacket(output, A_CNXN, PROTOCOL_VERSION, MAX_PAYLOAD, identity);

            boolean sentSignature = false;
            boolean sentPublicKey = false;
            while (true) {
                Packet reply;
                try {
                    reply = readPacket(input);
                } catch (SocketTimeoutException timeout) {
                    if (sentPublicKey) throw new IOException("Ожидание подтверждения ключа ADB на ГУ", timeout);
                    throw timeout;
                }
                if (reply.command == A_CNXN) {
                    socket = s;
                    in = input;
                    out = output;
                    connectedHost = host;
                    connectedPort = port;
                    return;
                }
                if (reply.command == A_AUTH && reply.arg0 == AUTH_TOKEN) {
                    if (keyDir == null) throw new IOException("ADB требует авторизацию");
                    KeyPair pair = loadOrCreateKeys();
                    if (!sentSignature) {
                        byte[] sig = signToken(pair.getPrivate(), reply.payload);
                        writePacket(output, A_AUTH, AUTH_SIGNATURE, 0, sig);
                        sentSignature = true;
                    } else if (!sentPublicKey) {
                        byte[] pub = encodeAdbPublicKey((RSAPublicKey) pair.getPublic(), "atlaslauncher@localhost");
                        // Public key approval may wait briefly if the system dialog pops up.
                        s.setSoTimeout(10_000);
                        writePacket(output, A_AUTH, AUTH_RSAPUBLICKEY, 0, pub);
                        sentPublicKey = true;
                    } else {
                        throw new IOException("ADB отклонил ключ авторизации");
                    }
                } else {
                    throw new IOException("Неожиданный ответ ADB: 0x" + Integer.toHexString(reply.command));
                }
            }
        } catch (IOException | GeneralSecurityException error) {
            try {
                s.close();
            } catch (IOException ignored) {
            }
            if (error instanceof IOException) throw (IOException) error;
            throw new IOException("Ошибка ключей ADB", error);
        }
    }

    private KeyPair loadOrCreateKeys() throws IOException, GeneralSecurityException {
        if (keyPair != null) return keyPair;
        if (!keyDir.isDirectory() && !keyDir.mkdirs()) {
            throw new IOException("Не удалось создать папку ключей ADB");
        }
        File privFile = new File(keyDir, "adbkey.pkcs8");
        File pubFile = new File(keyDir, "adbkey.pub.x509");
        if (privFile.isFile() && pubFile.isFile()) {
            try {
                KeyFactory factory = KeyFactory.getInstance("RSA");
                PrivateKey priv = factory.generatePrivate(new PKCS8EncodedKeySpec(readBytes(privFile)));
                PublicKey pub = factory.generatePublic(new X509EncodedKeySpec(readBytes(pubFile)));
                keyPair = new KeyPair(pub, priv);
                return keyPair;
            } catch (GeneralSecurityException | IOException error) {
                Log.w(TAG, "Regenerating corrupted ADB keypair", error);
                //noinspection ResultOfMethodCallIgnored
                privFile.delete();
                //noinspection ResultOfMethodCallIgnored
                pubFile.delete();
            }
        }
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair generated = generator.generateKeyPair();
        writeOwnerOnly(privFile, generated.getPrivate().getEncoded());
        writeOwnerOnly(pubFile, generated.getPublic().getEncoded());
        keyPair = generated;
        return keyPair;
    }

    static boolean isValidHost(String host) {
        if (host == null || host.isEmpty() || host.length() > 253) return false;
        for (int i = 0; i < host.length(); i++) {
            char c = host.charAt(i);
            if (Character.isWhitespace(c) || Character.isISOControl(c)) return false;
        }
        return true;
    }

    static boolean isValidPort(int port) {
        return port >= 1 && port <= 65_535;
    }

    /** Signs an ADB AUTH token using PKCS#1 v1.5 SHA-1 DigestInfo padding. */
    static byte[] signToken(PrivateKey privateKey, byte[] token) throws GeneralSecurityException {
        byte[] payload = new byte[SHA1_DIGEST_INFO_PREFIX.length + token.length];
        System.arraycopy(SHA1_DIGEST_INFO_PREFIX, 0, payload, 0, SHA1_DIGEST_INFO_PREFIX.length);
        System.arraycopy(token, 0, payload, SHA1_DIGEST_INFO_PREFIX.length, token.length);
        Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        cipher.init(Cipher.ENCRYPT_MODE, privateKey);
        return cipher.doFinal(payload);
    }

    /**
     * Encodes an RSA-2048 public key in the binary format expected by Android {@code adbd},
     * Base64-encoded with trailing identity and NUL terminator.
     */
    static byte[] encodeAdbPublicKey(RSAPublicKey publicKey, String label) {
        byte[] binary = encodeAdbPublicKeyStruct(publicKey);
        String base64 = base64NoWrap(binary);
        return (base64 + " " + label + "\0").getBytes(StandardCharsets.UTF_8);
    }

    static byte[] encodeAdbPublicKeyStruct(RSAPublicKey publicKey) {
        BigInteger n = publicKey.getModulus();
        BigInteger r32 = BigInteger.ONE.shiftLeft(32);
        BigInteger r = BigInteger.ONE.shiftLeft(RSA_WORDS * 32);
        BigInteger rr = r.modPow(BigInteger.valueOf(2), n);
        BigInteger rem = n.remainder(r32);
        int n0inv = r32.subtract(rem.modInverse(r32)).intValue();

        ByteBuffer buf = ByteBuffer.allocate(4 + 4 + RSA_WORDS * 4 + RSA_WORDS * 4 + 4)
                .order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(RSA_WORDS);
        buf.putInt(n0inv);
        writeLittleEndianWords(buf, n, RSA_WORDS);
        writeLittleEndianWords(buf, rr, RSA_WORDS);
        buf.putInt(publicKey.getPublicExponent().intValue());
        return buf.array();
    }

    private static void writeLittleEndianWords(ByteBuffer buf, BigInteger value, int words) {
        BigInteger mask = BigInteger.ONE.shiftLeft(32).subtract(BigInteger.ONE);
        BigInteger remaining = value;
        for (int i = 0; i < words; i++) {
            buf.putInt(remaining.and(mask).intValue());
            remaining = remaining.shiftRight(32);
        }
    }

    private static String base64NoWrap(byte[] data) {
        try {
            return Base64.encodeToString(data, Base64.NO_WRAP);
        } catch (RuntimeException ignored) {
            // JVM unit tests run without android.util.Base64 implementation.
            return java.util.Base64.getEncoder().encodeToString(data);
        }
    }

    static byte[] buildPacket(int command, int arg0, int arg1, byte[] payload) {
        byte[] data = payload == null ? new byte[0] : payload;
        ByteBuffer buf = ByteBuffer.allocate(24 + data.length).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(command);
        buf.putInt(arg0);
        buf.putInt(arg1);
        buf.putInt(data.length);
        buf.putInt(checksum(data));
        buf.putInt(command ^ 0xffffffff);
        buf.put(data);
        return buf.array();
    }

    static void writePacket(OutputStream out, int command, int arg0, int arg1, byte[] payload) throws IOException {
        out.write(buildPacket(command, arg0, arg1, payload));
        out.flush();
    }

    static Packet readPacket(DataInputStream in) throws IOException {
        byte[] header = new byte[24];
        in.readFully(header);
        ByteBuffer buf = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        int command = buf.getInt();
        int arg0 = buf.getInt();
        int arg1 = buf.getInt();
        int length = buf.getInt();
        int checksum = buf.getInt();
        int magic = buf.getInt();
        if (magic != (command ^ 0xffffffff)) {
            throw new IOException("Повреждённый заголовок пакета ADB");
        }
        if (length < 0 || length > MAX_PAYLOAD * 2) {
            throw new IOException("Слишком большой пакет ADB: " + length);
        }
        byte[] payload = new byte[length];
        if (length > 0) {
            in.readFully(payload);
        }
        // ADB protocol v1+ may omit checksum; check only when non-zero.
        if (checksum != 0 && checksum != checksum(payload)) {
            throw new IOException("Ошибка контрольной суммы пакета ADB");
        }
        return new Packet(command, arg0, arg1, payload);
    }

    static int checksum(byte[] payload) {
        int sum = 0;
        for (byte b : payload) sum += (b & 0xff);
        return sum;
    }

    private static byte[] readBytes(File file) throws IOException {
        try (FileInputStream stream = new FileInputStream(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[1024];
            int read;
            while ((read = stream.read(buf)) >= 0) out.write(buf, 0, read);
            return out.toByteArray();
        }
    }

    private static void writeOwnerOnly(File file, byte[] data) throws IOException {
        File tmp = new File(file.getParentFile(), file.getName() + ".tmp");
        try (FileOutputStream stream = new FileOutputStream(tmp)) {
            stream.write(data);
        }
        if (!tmp.renameTo(file)) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            throw new IOException("Не удалось сохранить ключ ADB");
        }
        //noinspection ResultOfMethodCallIgnored
        file.setReadable(false, false);
        //noinspection ResultOfMethodCallIgnored
        file.setWritable(false, false);
        //noinspection ResultOfMethodCallIgnored
        file.setReadable(true, true);
        //noinspection ResultOfMethodCallIgnored
        file.setWritable(true, true);
    }

    static final class Packet {
        final int command;
        final int arg0;
        final int arg1;
        final byte[] payload;

        Packet(int command, int arg0, int arg1, byte[] payload) {
            this.command = command;
            this.arg0 = arg0;
            this.arg1 = arg1;
            this.payload = payload;
        }
    }
}
