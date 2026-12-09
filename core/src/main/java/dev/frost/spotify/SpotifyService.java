package dev.frost.spotify;

import dev.frost.core.Settings;
import dev.frost.core.SpotifyPkce;
import dev.frost.net.HttpTransport;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Spotify login (PKCE) and now-playing polling. Read-only: it can see what is playing, never control playback.
 * Every network call goes through the injected HttpTransport.
 */
public final class SpotifyService implements MusicSource {
    public enum State { DISCONNECTED, WAITING, CONNECTED, ERROR }

    public static final int PORT = 49721;
    public static final String REDIRECT = "http://127.0.0.1:" + PORT + "/callback";
    private static final String TOKEN_URL = "https://accounts.spotify.com/api/token";
    private static final String PLAYING_URL = "https://api.spotify.com/v1/me/player/currently-playing?additional_types=track,episode";

    private final Settings s;
    private final HttpTransport http;
    private final Path tokenFile;
    private final LongSupplier clock;

    private volatile State state = State.DISCONNECTED;
    private volatile String message = "Not connected";
    private volatile NowPlaying now;
    private volatile Consumer<NowPlaying> onTrackChange = np -> {};
    private volatile long backoffUntil = 0;
    private volatile boolean running;
    private String refreshToken;
    private SpotifyParser.Token token;
    private volatile ServerSocket callbackServer;
    private Thread poller;

    public SpotifyService(Settings s, HttpTransport http, Path dir, LongSupplier clock) {
        this.s = s; this.http = http; this.clock = clock; this.tokenFile = dir.resolve("spotify.properties");
        loadToken();
    }

    public State state() { return state; }
    @Override public String message() { return message; }
    @Override public NowPlaying nowPlaying() { return now; }
    public void onTrackChange(Consumer<NowPlaying> c) { onTrackChange = c; }

    // ------------------------------------------------------------------ token storage (local file, owner-only where supported)
    private void loadToken() {
        try {
            if (!Files.exists(tokenFile)) return;
            Properties p = new Properties();
            try (var r = Files.newBufferedReader(tokenFile, StandardCharsets.UTF_8)) { p.load(r); }
            String t = p.getProperty("refresh_token");
            if (t != null && !t.isBlank()) { refreshToken = t; state = State.CONNECTED; message = "Connected"; }
        } catch (IOException ignored) {}
    }

    private void saveToken() {
        try {
            Files.createDirectories(tokenFile.getParent());
            Properties p = new Properties(); p.setProperty("refresh_token", refreshToken);
            try (var w = Files.newBufferedWriter(tokenFile, StandardCharsets.UTF_8)) { p.store(w, "Frost Client - Spotify refresh token. Keep private."); }
            try { Files.setPosixFilePermissions(tokenFile, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------")); } catch (Exception ignored) {}
        } catch (IOException e) { message = "Could not save the Spotify login: " + e.getMessage(); }
    }

    public synchronized void disconnect() {
        refreshToken = null; token = null; now = null; backoffUntil = 0;
        try { Files.deleteIfExists(tokenFile); } catch (IOException ignored) {}
        closeServer();
        state = State.DISCONNECTED; message = "Not connected";
    }

    // ------------------------------------------------------------------ login
    /** Opens the Spotify consent page via {@code openUrl} and waits (in the background) for the browser to come back. */
    public synchronized boolean startAuth(Consumer<String> openUrl) {
        String clientId = s.spotifyClientId == null ? "" : s.spotifyClientId.trim();
        if (clientId.isEmpty()) { state = State.ERROR; message = "Paste your Client ID first"; return false; }
        closeServer();
        final String verifier = SpotifyPkce.newVerifier();
        final String expectedState = randomHex(16);
        try {
            ServerSocket ss = new ServerSocket(PORT, 4, InetAddress.getByName("127.0.0.1"));
            ss.setSoTimeout(180_000);
            callbackServer = ss;
            Thread t = new Thread(() -> awaitCallback(ss, clientId, verifier, expectedState), "frost-spotify-login");
            t.setDaemon(true); t.start();
        } catch (IOException e) {
            state = State.ERROR; message = "Port " + PORT + " is busy - close the other program and retry"; return false;
        }
        state = State.WAITING; message = "Waiting for you to approve in the browser...";
        openUrl.accept(SpotifyAuth.authorizeUrl(clientId, REDIRECT, SpotifyPkce.challenge(verifier), expectedState));
        return true;
    }

    private void awaitCallback(ServerSocket ss, String clientId, String verifier, String expectedState) {
        try {
            for (int i = 0; i < 8; i++) {                                      // ignore stray requests (favicon etc.)
                try (Socket sock = ss.accept()) {
                    sock.setSoTimeout(5000);
                    BufferedReader in = new BufferedReader(new InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8));
                    String line = in.readLine();
                    for (int h = 0; h < 64; h++) { String hl = in.readLine(); if (hl == null || hl.isEmpty()) break; }
                    SpotifyAuth.Callback cb = SpotifyAuth.parseCallback(line, expectedState);
                    if (cb == null) { reply(sock, 404, "Not found"); continue; }
                    reply(sock, cb.code() != null ? 200 : 400, cb.code() != null
                        ? "Frost Client is connected to Spotify. You can close this tab." : "Login failed: " + cb.error());
                    if (cb.code() != null) exchangeCode(cb.code(), clientId, verifier); else fail(cb.error());
                    return;
                }
            }
        } catch (java.net.SocketTimeoutException e) {
            if (state == State.WAITING) fail("Login timed out - press Connect again");
        } catch (IOException e) {
            if (state == State.WAITING) fail("Login failed: " + e.getMessage());
        } finally { try { ss.close(); } catch (IOException ignored) {} }
    }

    private static void reply(Socket sock, int code, String text) throws IOException {
        byte[] body = ("<html><body style='font-family:sans-serif;background:#0b1424;color:#eaf6ff;text-align:center;padding-top:15vh'><h2>"
            + text.replace("<", "&lt;") + "</h2></body></html>").getBytes(StandardCharsets.UTF_8);
        OutputStream out = sock.getOutputStream();
        out.write(("HTTP/1.1 " + code + " X\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " + body.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(body); out.flush();
    }

    private void closeServer() { ServerSocket ss = callbackServer; callbackServer = null; if (ss != null) try { ss.close(); } catch (IOException ignored) {} }
    private void fail(String msg) { state = State.ERROR; message = msg; }

    synchronized void exchangeCode(String code, String clientId, String verifier) {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("grant_type", "authorization_code"); p.put("code", code); p.put("redirect_uri", REDIRECT);
        p.put("client_id", clientId); p.put("code_verifier", verifier);
        try {
            HttpTransport.Response r = http.request("POST", TOKEN_URL, Map.of("Content-Type", "application/x-www-form-urlencoded"), SpotifyAuth.form(p).getBytes(StandardCharsets.UTF_8));
            Optional<SpotifyParser.Token> t = r.status() == 200 ? SpotifyParser.parseToken(r.body(), clock.getAsLong()) : Optional.empty();
            if (t.isEmpty() || t.get().refresh() == null) {
                String why = SpotifyParser.parseError(r.body());
                fail("Spotify rejected the login" + (why == null ? " (HTTP " + r.status() + ")" : ": " + why)); return;
            }
            token = t.get(); refreshToken = t.get().refresh(); saveToken();
            state = State.CONNECTED; message = "Connected"; backoffUntil = 0;
        } catch (IOException e) { fail("Could not reach Spotify: " + e.getMessage()); }
    }

    // ------------------------------------------------------------------ access token + polling
    private boolean ensureToken() {
        if (token != null && token.expiresAtMillis() - 30_000 > clock.getAsLong()) return true;
        return refresh();
    }

    private boolean refresh() {
        if (refreshToken == null) return false;
        Map<String, String> p = new LinkedHashMap<>();
        p.put("grant_type", "refresh_token"); p.put("refresh_token", refreshToken); p.put("client_id", s.spotifyClientId == null ? "" : s.spotifyClientId.trim());
        try {
            HttpTransport.Response r = http.request("POST", TOKEN_URL, Map.of("Content-Type", "application/x-www-form-urlencoded"), SpotifyAuth.form(p).getBytes(StandardCharsets.UTF_8));
            if (r.status() == 400 || r.status() == 401) {                      // revoked or wrong client id: stop and ask the user to reconnect
                String why = SpotifyParser.parseError(r.body());
                disconnect(); fail("Spotify login expired - press Connect again" + (why == null ? "" : " (" + why + ")")); return false;
            }
            Optional<SpotifyParser.Token> t = r.status() == 200 ? SpotifyParser.parseToken(r.body(), clock.getAsLong()) : Optional.empty();
            if (t.isEmpty()) { backoffUntil = clock.getAsLong() + 10_000; message = "Spotify token error (HTTP " + r.status() + ")"; return false; }
            token = t.get();
            if (t.get().refresh() != null && !t.get().refresh().equals(refreshToken)) { refreshToken = t.get().refresh(); saveToken(); }
            return true;
        } catch (IOException e) { backoffUntil = clock.getAsLong() + 10_000; message = "Network problem talking to Spotify"; return false; }
    }

    /** One poll of GET /me/player/currently-playing. Safe to call from tests and from the poll thread. */
    public synchronized void pollOnce() {
        if (refreshToken == null || clock.getAsLong() < backoffUntil) return;
        for (int attempt = 0; attempt < 2; attempt++) {
            if (!ensureToken()) return;
            try {
                HttpTransport.Response r = http.request("GET", PLAYING_URL, Map.of("Authorization", "Bearer " + token.access()), null);
                switch (r.status()) {
                    case 200 -> { setNow(SpotifyParser.parseCurrentlyPlaying(r.body(), clock.getAsLong()).orElse(null)); state = State.CONNECTED; message = "Connected"; return; }
                    case 204 -> { setNow(null); state = State.CONNECTED; message = "Connected - nothing playing"; return; }
                    case 401 -> { token = null; if (attempt == 1) { message = "Spotify refused the token"; return; } }
                    case 403 -> { state = State.ERROR; backoffUntil = clock.getAsLong() + 30_000;
                        message = "Spotify refused access: add your account under User management in the Spotify dashboard, and the app owner needs Premium"; return; }
                    case 429 -> { long wait = 10; try { String h = r.header("Retry-After"); if (h != null) wait = Math.max(1, Math.min(120, Long.parseLong(h.trim()))); } catch (NumberFormatException ignored) {}
                        backoffUntil = clock.getAsLong() + wait * 1000; message = "Spotify rate limit - waiting " + wait + "s"; return; }
                    default -> { backoffUntil = clock.getAsLong() + 10_000; message = "Spotify error (HTTP " + r.status() + ")"; return; }
                }
            } catch (IOException e) { backoffUntil = clock.getAsLong() + 10_000; message = "Network problem talking to Spotify"; return; }
        }
    }

    private void setNow(NowPlaying np) {
        NowPlaying old = now; now = np;
        if (np != null && (old == null || !old.id().equals(np.id()))) { try { onTrackChange.accept(np); } catch (RuntimeException ignored) {} }
    }

    // ------------------------------------------------------------------ background loop
    @Override public synchronized void start() {
        if (running) return;
        running = true;
        poller = new Thread(() -> {
            while (running) {
                try { if (s.spotifyEnabled && s.spotifySource == 1) pollOnce(); } catch (RuntimeException e) { message = "Spotify error: " + e.getMessage(); }
                try { Thread.sleep(state == State.ERROR ? 10_000 : 2_500); } catch (InterruptedException e) { return; }
            }
        }, "frost-spotify-poll");
        poller.setDaemon(true); poller.start();
    }

    @Override public synchronized void stop() { running = false; if (poller != null) poller.interrupt(); closeServer(); }

    private static String randomHex(int bytes) {
        byte[] b = new byte[bytes]; new SecureRandom().nextBytes(b);
        StringBuilder sb = new StringBuilder(); for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }
}
