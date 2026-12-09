package dev.frost.discord;

import dev.frost.util.Json;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Discord's local IPC protocol: frames of [int32 opcode][int32 length][JSON], little-endian. */
public final class DiscordIpc implements Closeable {
    public static final int HANDSHAKE = 0, FRAME = 1, CLOSE = 2, PING = 3, PONG = 4;
    public record Frame(int op, String json) {}

    private final InputStream in;
    private final OutputStream out;
    private final Closeable link;

    DiscordIpc(InputStream in, OutputStream out, Closeable link) { this.in = in; this.out = out; this.link = link; }

    // ------------------------------------------------------------------ finding Discord
    public static List<String> candidatePaths(boolean windows, Map<String, String> env) {
        List<String> out = new ArrayList<>();
        if (windows) { for (int i = 0; i < 10; i++) out.add("\\\\.\\pipe\\discord-ipc-" + i); return out; }
        List<String> bases = new ArrayList<>();
        for (String k : new String[]{"XDG_RUNTIME_DIR", "TMPDIR", "TMP", "TEMP"}) { String v = env.get(k); if (v != null && !v.isBlank()) bases.add(v.replaceAll("/+$", "")); }
        bases.add("/tmp");
        for (String b : bases) for (String sub : new String[]{"", "/snap.discord", "/app/com.discordapp.Discord"})
            for (int i = 0; i < 10; i++) out.add(b + sub + "/discord-ipc-" + i);
        return out;
    }

    /** Connects to the first reachable Discord socket and performs the handshake. */
    public static DiscordIpc connect(String clientId) throws IOException {
        boolean win = System.getProperty("os.name", "").toLowerCase().contains("win");
        return connect(clientId, candidatePaths(win, System.getenv()), win);
    }

    public static DiscordIpc connect(String clientId, List<String> paths, boolean windows) throws IOException {
        IOException last = null;
        for (String path : paths) {
            DiscordIpc ipc = null;
            try {
                ipc = open(path, windows);
                Map<String, Object> hs = new LinkedHashMap<>(); hs.put("v", 1); hs.put("client_id", clientId);
                ipc.write(HANDSHAKE, Json.write(hs));
                Frame f = ipc.read();
                if (f.op() == FRAME && f.json().contains("READY")) return ipc;
                String msg = Json.str(Json.obj(Json.parse(f.json())), "message");
                ipc.close();
                throw new IOException("Discord refused the handshake" + (msg == null ? "" : ": " + msg));
            } catch (IOException e) { last = e; if (ipc != null) ipc.closeQuietly(); if (e.getMessage() != null && e.getMessage().startsWith("Discord refused")) throw e; }
        }
        throw last != null ? last : new IOException("Discord is not running");
    }

    private static DiscordIpc open(String path, boolean windows) throws IOException {
        if (windows) {
            RandomAccessFile f = new RandomAccessFile(path, "rw");
            return new DiscordIpc(new InputStream() {
                @Override public int read() throws IOException { return f.read(); }
                @Override public int read(byte[] b, int o, int l) throws IOException { return f.read(b, o, l); }
            }, new OutputStream() {
                @Override public void write(int b) throws IOException { f.write(b); }
                @Override public void write(byte[] b, int o, int l) throws IOException { f.write(b, o, l); }
            }, f);
        }
        SocketChannel ch = SocketChannel.open(StandardProtocolFamily.UNIX);
        try { ch.connect(UnixDomainSocketAddress.of(path)); } catch (IOException e) { ch.close(); throw e; }
        return new DiscordIpc(Channels.newInputStream(ch), Channels.newOutputStream(ch), ch);
    }

    // ------------------------------------------------------------------ frames
    static byte[] encode(int op, String json) {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        return ByteBuffer.allocate(8 + body.length).order(ByteOrder.LITTLE_ENDIAN).putInt(op).putInt(body.length).put(body).array();
    }

    public synchronized void write(int op, String json) throws IOException { out.write(encode(op, json)); out.flush(); }

    public synchronized Frame read() throws IOException {
        byte[] h = in.readNBytes(8);
        if (h.length < 8) throw new IOException("Discord closed the connection");
        ByteBuffer b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
        int op = b.getInt(), len = b.getInt();
        if (len < 0 || len > 64 * 1024) throw new IOException("Unreasonable frame size " + len);
        byte[] body = in.readNBytes(len);
        if (body.length < len) throw new IOException("Discord closed the connection");
        return new Frame(op, new String(body, StandardCharsets.UTF_8));
    }

    /** SET_ACTIVITY. Pass null to clear the presence. Returns Discord's error message, or null on success. */
    public String setActivity(long pid, Map<String, Object> activity) throws IOException {
        Map<String, Object> args = new LinkedHashMap<>(); args.put("pid", pid); args.put("activity", activity);
        Map<String, Object> cmd = new LinkedHashMap<>();
        cmd.put("cmd", "SET_ACTIVITY"); cmd.put("args", args); cmd.put("nonce", java.util.UUID.randomUUID().toString());
        write(FRAME, Json.write(cmd));
        Frame r = read();
        while (r.op() == PING) { write(PONG, r.json()); r = read(); }
        if (r.op() == CLOSE) throw new IOException("Discord closed the connection");
        Map<String, Object> m = Json.obj(Json.parse(r.json()));
        return "ERROR".equals(Json.str(m, "evt")) ? Json.str(Json.obj(m, "data"), "message") : null;
    }

    @Override public void close() throws IOException { link.close(); }
    private void closeQuietly() { try { close(); } catch (IOException ignored) {} }
}
