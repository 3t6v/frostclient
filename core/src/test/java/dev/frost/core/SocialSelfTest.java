package dev.frost.core;

import dev.frost.discord.*;
import dev.frost.hud.*;
import dev.frost.net.HttpTransport;
import dev.frost.spotify.*;
import dev.frost.util.Json;

import java.io.IOException;
import java.net.Socket;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

public class SocialSelfTest {
    static int fail = 0, pass = 0;
    static void check(String n, boolean ok) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + n); } }
    static Map<String, Object> o(Object x) { return Json.obj(x); }

    static final class Rec implements Renderer {
        final List<String> texts = new ArrayList<>(); final List<int[]> fills = new ArrayList<>(); final List<int[]> textPos = new ArrayList<>();
        public int width() { return 480; } public int height() { return 270; }
        public void fill(int a, int b, int c, int d, int col) { fills.add(new int[]{a, b, c, d, col}); }
        public void text(String s, int x, int y, int c, boolean sh) { texts.add(s); textPos.add(new int[]{x, y, c}); }
        public int textWidth(String s) { return s.length() * 5; }
        public void item(String id, int x, int y) {}
        boolean has(String t) { return texts.contains(t); }
        int[] posOf(String t) { for (int i = 0; i < texts.size(); i++) if (texts.get(i).equals(t)) return textPos.get(i); return null; }
    }

    static final String TRACK = "{\"is_playing\":true,\"progress_ms\":83000,\"currently_playing_type\":\"track\",\"item\":{\"id\":\"t1\",\"name\":\"Midnight Snowfall\",\"duration_ms\":215000,"
        + "\"artists\":[{\"name\":\"Frost Band\"},{\"name\":\"Aurora\"}],\"album\":{\"name\":\"Winter\",\"images\":[{\"url\":\"https://i/640\",\"width\":640},{\"url\":\"https://i/300\",\"width\":300},{\"url\":\"https://i/64\",\"width\":64}]}}}";

    // ---------------------------------------------------------------- tiny fake Discord (real unix socket, scripted)
    static final class FakeDiscord implements AutoCloseable {
        final Path path; final ServerSocketChannel server; final List<String> received = new CopyOnWriteArrayList<>();
        volatile String handshakeReply = "{\"cmd\":\"DISPATCH\",\"evt\":\"READY\",\"data\":{}}"; volatile int handshakeOp = 1;
        volatile String activityReply = "{\"cmd\":\"SET_ACTIVITY\",\"evt\":null,\"data\":{}}";
        volatile boolean dropAfterHandshake = false;

        FakeDiscord() throws IOException {
            path = Path.of("/tmp/frost-test-" + Long.toHexString(System.nanoTime()) + ".sock");
            server = ServerSocketChannel.open(java.net.StandardProtocolFamily.UNIX);
            server.bind(UnixDomainSocketAddress.of(path));
            Thread t = new Thread(this::run); t.setDaemon(true); t.start();
        }
        void run() {
            while (server.isOpen()) {
                try (SocketChannel c = server.accept()) {
                    var in = java.nio.channels.Channels.newInputStream(c); var out = java.nio.channels.Channels.newOutputStream(c);
                    while (true) {
                        byte[] h = in.readNBytes(8); if (h.length < 8) break;
                        ByteBuffer b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN); int op = b.getInt(), len = b.getInt();
                        String body = new String(in.readNBytes(len), StandardCharsets.UTF_8);
                        received.add(op + ":" + body);
                        if (op == 0) { out.write(frame(handshakeOp, handshakeReply)); if (dropAfterHandshake) break; if (handshakeOp != 1) break; }
                        else if (op == 1) out.write(frame(1, activityReply));
                        out.flush();
                    }
                } catch (IOException ignored) {}
            }
        }
        static byte[] frame(int op, String json) { byte[] j = json.getBytes(StandardCharsets.UTF_8); return ByteBuffer.allocate(8 + j.length).order(ByteOrder.LITTLE_ENDIAN).putInt(op).putInt(j.length).put(j).array(); }
        @Override public void close() throws IOException { server.close(); Files.deleteIfExists(path); }
        DiscordIpc connect(String id) throws IOException { return DiscordIpc.connect(id, List.of(path.toString()), false); }
        long activityCount() { return received.stream().filter(x -> x.startsWith("1:") && x.contains("SET_ACTIVITY")).count(); }
    }

    static boolean waitFor(java.util.function.BooleanSupplier c) throws InterruptedException { for (int i = 0; i < 60 && !c.getAsBoolean(); i++) Thread.sleep(50); return c.getAsBoolean(); }

    public static void main(String[] a) throws Exception {
        // =============================================================== JSON
        Object j = Json.parse("{\"a\":1,\"b\":[true,false,null,\"x\\n\\u0041\\\"\"],\"c\":{\"d\":-2.5e1},\"e\":\"\\u00e9\"}");
        check("json: nested parse", o(j).get("a").equals(1.0) && Json.list(o(j), "b").size() == 4 && Json.list(o(j), "b").get(2) == null);
        check("json: escapes and unicode", Json.list(o(j), "b").get(3).equals("x\nA\"") && Json.str(o(j), "e").equals("é"));
        check("json: numbers", Json.num(Json.obj(o(j), "c"), "d", 0) == -25 && Json.num(o(j), "missing", 7) == 7);
        check("json: accessors tolerate wrong types", Json.str(o(j), "a") == null && Json.obj("x") == null && Json.list(5) == null && Json.bool(o(j), "a", true));
        for (String bad : new String[]{"", "{", "{\"a\":}", "[1,]", "nope", "{\"a\":1} extra", "\"unterminated", "{\"a\" 1}"}) {
            boolean threw = false; try { Json.parse(bad); } catch (IllegalArgumentException e) { threw = true; }
            check("json: rejects " + (bad.isEmpty() ? "empty" : bad), threw);
        }
        Map<String, Object> w = new LinkedHashMap<>(); w.put("s", "a\"b\\c\n"); w.put("n", 3); w.put("d", 1.5); w.put("l", List.of(1, "x", true)); w.put("z", null);
        String out = Json.write(w);
        check("json: write is valid and round-trips", Json.str(o(Json.parse(out)), "s").equals("a\"b\\c\n") && out.contains("\"n\":3") && out.contains("\"d\":1.5") && out.contains("\"z\":null"));

        // =============================================================== Spotify parsing
        long T0 = 1_000_000L;
        NowPlaying np = SpotifyParser.parseCurrentlyPlaying(TRACK, T0).get();
        check("parse: title, artists joined, album", np.title().equals("Midnight Snowfall") && np.artist().equals("Frost Band, Aurora") && np.album().equals("Winter"));
        check("parse: progress, duration, playing", np.progressMs() == 83000 && np.durationMs() == 215000 && np.playing() && np.id().equals("t1"));
        check("parse: smallest cover >= 64px", "https://i/64".equals(np.coverUrl()));
        check("parse: paused flag", !SpotifyParser.parseCurrentlyPlaying(TRACK.replace("\"is_playing\":true", "\"is_playing\":false"), T0).get().playing());
        check("parse: ads are ignored", SpotifyParser.parseCurrentlyPlaying(TRACK.replace("\"track\"", "\"ad\""), T0).isEmpty());
        check("parse: no item / empty / garbage", SpotifyParser.parseCurrentlyPlaying("{\"is_playing\":true,\"item\":null}", T0).isEmpty()
            && SpotifyParser.parseCurrentlyPlaying("", T0).isEmpty() && SpotifyParser.parseCurrentlyPlaying("<html>", T0).isEmpty());
        NowPlaying ep = SpotifyParser.parseCurrentlyPlaying("{\"is_playing\":true,\"progress_ms\":5,\"currently_playing_type\":\"episode\",\"item\":{\"id\":\"e1\",\"name\":\"Episode 1\",\"duration_ms\":60000,\"show\":{\"name\":\"The Show\"},\"images\":[{\"url\":\"https://i/ep\",\"width\":300}]}}", T0).get();
        check("parse: podcast episode uses show as artist", ep.artist().equals("The Show") && "https://i/ep".equals(ep.coverUrl()));
        check("parse: missing artists/album still works", SpotifyParser.parseCurrentlyPlaying("{\"is_playing\":true,\"item\":{\"id\":\"x\",\"name\":\"N\",\"duration_ms\":1000}}", T0).get().artist().isEmpty());
        check("position interpolates while playing", np.positionAt(T0 + 4000) == 87000);
        check("position frozen while paused", SpotifyParser.parseCurrentlyPlaying(TRACK.replace("\"is_playing\":true", "\"is_playing\":false"), T0).get().positionAt(T0 + 9999) == 83000);
        check("position never passes the end", np.positionAt(T0 + 999_999) == 215000);
        check("clock format", NowPlaying.clock(83000).equals("1:23") && NowPlaying.clock(215000).equals("3:35") && NowPlaying.clock(-5).equals("0:00") && NowPlaying.clock(3_605_000).equals("60:05"));
        check("token parse", SpotifyParser.parseToken("{\"access_token\":\"A\",\"refresh_token\":\"R\",\"expires_in\":3600}", 0).get().expiresAtMillis() == 3_600_000
            && SpotifyParser.parseToken("{\"access_token\":\"A\"}", 0).get().refresh() == null && SpotifyParser.parseToken("{\"nope\":1}", 0).isEmpty());
        check("error body parse (both shapes)", "bad".equals(SpotifyParser.parseError("{\"error\":{\"status\":401,\"message\":\"bad\"}}"))
            && "gone".equals(SpotifyParser.parseError("{\"error\":\"invalid_grant\",\"error_description\":\"gone\"}")) && SpotifyParser.parseError("zzz") == null);

        // =============================================================== Spotify auth helpers
        String url = SpotifyAuth.authorizeUrl("cid", SpotifyService.REDIRECT, "CHAL", "ST");
        check("authorize url: PKCE + loopback redirect + scopes", url.startsWith("https://accounts.spotify.com/authorize?") && url.contains("client_id=cid")
            && url.contains("code_challenge_method=S256") && url.contains("code_challenge=CHAL") && url.contains("state=ST")
            && url.contains("redirect_uri=http%3A%2F%2F127.0.0.1%3A49721%2Fcallback") && url.contains("user-read-currently-playing") && !url.contains("secret"));
        check("callback: good code", Objects.equals(SpotifyAuth.parseCallback("GET /callback?code=abc%20d&state=ST HTTP/1.1", "ST").code(), "abc d"));
        check("callback: wrong state refused", SpotifyAuth.parseCallback("GET /callback?code=abc&state=EVIL HTTP/1.1", "ST").code() == null
            && SpotifyAuth.parseCallback("GET /callback?code=abc&state=EVIL HTTP/1.1", "ST").error().contains("State mismatch"));
        check("callback: missing state refused", SpotifyAuth.parseCallback("GET /callback?code=abc HTTP/1.1", "ST").code() == null);
        check("callback: access_denied reported", SpotifyAuth.parseCallback("GET /callback?error=access_denied&state=ST HTTP/1.1", "ST").error().contains("access_denied"));
        check("callback: strays ignored", SpotifyAuth.parseCallback("GET /favicon.ico HTTP/1.1", "ST") == null && SpotifyAuth.parseCallback("POST /callback?code=a&state=ST HTTP/1.1", "ST") == null && SpotifyAuth.parseCallback(null, "ST") == null);
        check("callback: no code", SpotifyAuth.parseCallback("GET /callback?state=ST HTTP/1.1", "ST").error() != null);

        // =============================================================== Spotify service with fake HTTP
        Path dir = Files.createTempDirectory("frostsocial");
        Files.writeString(dir.resolve("spotify.properties"), "refresh_token=RT0\n");
        Settings s = new Settings(); s.spotifyClientId = "cid"; s.spotifyEnabled = true;
        FakeHttp fh = new FakeHttp();
        final long[] clock = {5_000_000L};
        final int[] mode = {200};
        final String[] retryAfter = {null};
        fh.handler = (m, u, h, b) -> {
            if (u.contains("accounts.spotify.com/api/token")) {
                if (b.contains("grant_type=refresh_token")) return mode[0] == -1 ? FakeHttp.json(400, "{\"error\":\"invalid_grant\",\"error_description\":\"Refresh token revoked\"}") : FakeHttp.json(200, "{\"access_token\":\"AT" + fh.log.size() + "\",\"expires_in\":3600}");
                return FakeHttp.json(200, "{\"access_token\":\"AT-login\",\"refresh_token\":\"RT-new\",\"expires_in\":3600}");
            }
            if (u.contains("currently-playing")) {
                if (mode[0] == 204) return FakeHttp.json(204, "");
                if (mode[0] == 401) { mode[0] = 200; return FakeHttp.json(401, "{\"error\":{\"status\":401,\"message\":\"expired\"}}"); }
                if (mode[0] == 403) return FakeHttp.json(403, "{}");
                if (mode[0] == 429) return new HttpTransport.Response(429, new byte[0], retryAfter[0] == null ? Map.of() : Map.of("Retry-After", retryAfter[0]));
                if (mode[0] == 500) return FakeHttp.json(500, "oops");
                if (mode[0] == -2) throw new IOException("boom");
                return FakeHttp.json(200, TRACK);
            }
            return FakeHttp.json(404, "");
        };
        SpotifyService sp = new SpotifyService(s, fh, dir, () -> clock[0]);
        final List<String> changes = new ArrayList<>();
        sp.onTrackChange(n -> changes.add(n.id()));
        check("saved login is picked up on start", sp.state() == SpotifyService.State.CONNECTED);
        sp.pollOnce();
        check("poll: refreshed token, then read what is playing", fh.log.get(0).startsWith("POST https://accounts.spotify.com/api/token") && fh.bodies.get(0).contains("refresh_token=RT0")
            && fh.bodies.get(0).contains("client_id=cid") && fh.log.get(1).contains("GET https://api.spotify.com/v1/me/player/currently-playing"));
        check("poll: result stored", sp.nowPlaying() != null && sp.nowPlaying().title().equals("Midnight Snowfall") && changes.equals(List.of("t1")));
        int before = fh.log.size(); sp.pollOnce();
        check("poll: reuses the access token (no second refresh)", fh.log.size() == before + 1 && changes.size() == 1);
        mode[0] = 204; sp.pollOnce();
        check("204 = nothing playing", sp.nowPlaying() == null && sp.message().contains("nothing playing") && sp.state() == SpotifyService.State.CONNECTED);
        mode[0] = 200; sp.pollOnce();
        check("track change callback fires again after silence", changes.equals(List.of("t1", "t1")));
        mode[0] = 401; int b2 = fh.log.size(); sp.pollOnce();
        check("401 -> refresh once and retry in the same poll", fh.log.size() == b2 + 3 && sp.nowPlaying() != null);
        mode[0] = 403; sp.pollOnce();
        check("403 explains the Spotify dashboard requirement", sp.state() == SpotifyService.State.ERROR && sp.message().contains("User management") && sp.message().contains("Premium"));
        int b3 = fh.log.size(); sp.pollOnce();
        check("403 backs off instead of hammering", fh.log.size() == b3);
        clock[0] += 31_000; mode[0] = 429; retryAfter[0] = "7"; sp.pollOnce();
        check("429 honors Retry-After", sp.message().contains("7s")); int b4 = fh.log.size(); clock[0] += 3000; sp.pollOnce();
        check("429: no request during the wait", fh.log.size() == b4);
        clock[0] += 10_000; mode[0] = 500; sp.pollOnce();
        check("5xx reported and backed off", sp.message().contains("500")); clock[0] += 11_000; mode[0] = -2; sp.pollOnce();
        check("network failure reported, no crash", sp.message().contains("Network"));
        clock[0] += 11_000; mode[0] = 200; sp.pollOnce();
        check("recovers after errors", sp.state() == SpotifyService.State.CONNECTED && sp.nowPlaying() != null);
        clock[0] += 4_000_000; mode[0] = -1; sp.pollOnce();
        check("revoked refresh token disconnects and removes the file", sp.state() == SpotifyService.State.ERROR && sp.message().contains("Connect again") && !Files.exists(dir.resolve("spotify.properties")));
        check("revoked: stops polling", sp.nowPlaying() == null);

        // ---- full login through the real loopback callback (PKCE end to end)
        mode[0] = 200; fh.log.clear(); fh.bodies.clear();
        Settings s2 = new Settings(); SpotifyService lg = new SpotifyService(s2, fh, dir, () -> clock[0]);
        check("connect without a client id is refused", !lg.startAuth(u -> {}) && lg.message().contains("Client ID"));
        s2.spotifyClientId = "cid2";
        final String[] opened = {null};
        check("startAuth opens the consent page", lg.startAuth(u -> opened[0] = u) && opened[0].contains("client_id=cid2") && lg.state() == SpotifyService.State.WAITING);
        String st = null; for (String kv : opened[0].substring(opened[0].indexOf('?') + 1).split("&")) if (kv.startsWith("state=")) st = kv.substring(6);
        String challenge = null; for (String kv : opened[0].substring(opened[0].indexOf('?') + 1).split("&")) if (kv.startsWith("code_challenge=")) challenge = kv.substring(15);
        try (Socket sk = new Socket("127.0.0.1", SpotifyService.PORT)) {
            sk.getOutputStream().write("GET /favicon.ico HTTP/1.1\r\nHost: x\r\n\r\n".getBytes()); sk.getInputStream().readAllBytes();
        }
        String reply;
        try (Socket sk = new Socket("127.0.0.1", SpotifyService.PORT)) {
            sk.getOutputStream().write(("GET /callback?code=CODE123&state=" + st + " HTTP/1.1\r\nHost: x\r\n\r\n").getBytes());
            reply = new String(sk.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        }
        check("browser sees a friendly page", reply.startsWith("HTTP/1.1 200") && reply.contains("connected to Spotify"));
        check("login completes and is saved", waitFor(() -> lg.state() == SpotifyService.State.CONNECTED) && Files.readString(dir.resolve("spotify.properties")).contains("RT-new"));
        String tokenBody = fh.bodies.stream().filter(x -> x.contains("authorization_code")).findFirst().orElse("");
        String verifier = null; for (String kv : tokenBody.split("&")) if (kv.startsWith("code_verifier=")) verifier = java.net.URLDecoder.decode(kv.substring(14), StandardCharsets.UTF_8);
        check("token exchange sends the code + a verifier that matches the challenge", tokenBody.contains("code=CODE123") && verifier != null && SpotifyPkce.challenge(verifier).equals(challenge)
            && tokenBody.contains("redirect_uri=http%3A%2F%2F127.0.0.1%3A49721%2Fcallback") && !tokenBody.contains("client_secret"));
        // wrong state
        Settings s3 = new Settings(); s3.spotifyClientId = "cid3"; SpotifyService lg2 = new SpotifyService(s3, fh, Files.createTempDirectory("frostsocial2"), () -> clock[0]);
        lg2.startAuth(u -> {});
        try (Socket sk = new Socket("127.0.0.1", SpotifyService.PORT)) { sk.getOutputStream().write("GET /callback?code=X&state=EVIL HTTP/1.1\r\n\r\n".getBytes()); sk.getInputStream().readAllBytes(); }
        check("forged callback is rejected", waitFor(() -> lg2.state() == SpotifyService.State.ERROR) && lg2.message().contains("State mismatch") && lg2.nowPlaying() == null);
        lg.disconnect(); lg2.disconnect();
        check("disconnect clears everything", lg.state() == SpotifyService.State.DISCONNECTED && !Files.exists(dir.resolve("spotify.properties")));

        // =============================================================== Lyrics
        NowPlaying lnp = new NowPlaying("t9", "Song, Name", "A & B, C", "Alb um", null, 215_400, 0, true, 0);
        String lurl = LyricsService.url(lnp);
        check("lyrics url: encoded, first artist only, rounded seconds", lurl.contains("track_name=Song%2C+Name") && lurl.contains("artist_name=A+%26+B") && !lurl.contains("C&") && lurl.contains("duration=215"));
        FakeHttp lh = new FakeHttp(); LyricsService ls = new LyricsService(lh);
        lh.handler = (m, u, h, b) -> FakeHttp.json(200, "{\"syncedLyrics\":\"[00:01.00]one\\n[00:02.50]two\",\"plainLyrics\":\"one two\"}");
        ls.request(lnp); check("request marks searching", ls.current().trackId().equals("t9"));
        check("lyrics: synced lines parsed", waitFor(() -> ls.current().synced()) && ls.current().lines().size() == 2 && ls.current().status().equals("Synced lyrics"));
        int calls = lh.log.size(); ls.request(lnp);
        check("lyrics: same track not fetched twice", lh.log.size() == calls);
        lh.handler = (m, u, h, b) -> FakeHttp.json(200, "{\"syncedLyrics\":null,\"plainLyrics\":\"words\"}"); ls.fetch(new NowPlaying("t9", "x", "y", "", null, 1000, 0, true, 0));
        check("lyrics: plain-only is reported honestly", ls.current().status().contains("unsynced") && !ls.current().synced());
        lh.handler = (m, u, h, b) -> FakeHttp.json(404, "{}"); ls.fetch(lnp); check("lyrics: 404", ls.current().status().contains("No lyrics"));
        lh.handler = (m, u, h, b) -> FakeHttp.json(500, ""); ls.fetch(lnp); check("lyrics: server error", ls.current().status().contains("500"));
        lh.handler = (m, u, h, b) -> { throw new IOException("down"); }; ls.fetch(lnp); check("lyrics: network error", ls.current().status().contains("network"));
        lh.handler = (m, u, h, b) -> FakeHttp.json(200, "not json"); ls.fetch(lnp); check("lyrics: garbage response", ls.current().status().contains("not understood"));
        lh.handler = (m, u, h, b) -> FakeHttp.json(200, "{\"syncedLyrics\":\"[00:01.00]late\"}"); ls.fetch(new NowPlaying("OTHER", "x", "y", "", null, 1000, 0, true, 0));
        check("lyrics: late answer for another track is ignored", !ls.current().synced());

        // =============================================================== Cover mosaic
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(48, 48, java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 48; y++) for (int x = 0; x < 48; x++) img.setRGB(x, y, x < 24 ? (y < 24 ? 0xFF0000 : 0x00FF00) : (y < 24 ? 0x0000FF : 0xFFFFFF));
        java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream(); javax.imageio.ImageIO.write(img, "png", png);
        int[] g = CoverArt.mosaic(png.toByteArray()); int n = CoverArt.N;
        check("cover: 24x24 grid with correct quadrant colors", g != null && g.length == n * n && g[0] == 0xFFFF0000 && g[(n - 1) * n] == 0xFF00FF00 && g[n - 1] == 0xFF0000FF && g[n * n - 1] == 0xFFFFFFFF);
        check("cover: undecodable bytes give null (HUD falls back to a tile)", CoverArt.mosaic(new byte[]{1, 2, 3}) == null);
        FakeHttp ch = new FakeHttp(); ch.handler = (m, u, h, b) -> new HttpTransport.Response(200, png.toByteArray(), Map.of());
        CoverArt ca = new CoverArt(ch);
        check("cover: first request returns null and downloads in the background", ca.get("https://i/64") == null && waitFor(() -> ca.get("https://i/64") != null));
        int c0 = ch.log.size(); ca.get("https://i/64"); check("cover: cached", ch.log.size() == c0 && ca.get(null) == null);

        // =============================================================== Discord
        check("discord paths: windows pipes", DiscordIpc.candidatePaths(true, Map.of()).get(0).equals("\\\\.\\pipe\\discord-ipc-0") && DiscordIpc.candidatePaths(true, Map.of()).size() == 10);
        List<String> up = DiscordIpc.candidatePaths(false, Map.of("XDG_RUNTIME_DIR", "/run/user/1000/", "TMPDIR", "/var/tmp"));
        check("discord paths: linux/mac locations incl. flatpak + snap", up.get(0).equals("/run/user/1000/discord-ipc-0") && up.contains("/var/tmp/discord-ipc-3") && up.contains("/tmp/discord-ipc-9")
            && up.contains("/run/user/1000/app/com.discordapp.Discord/discord-ipc-0") && up.contains("/run/user/1000/snap.discord/discord-ipc-0"));
        byte[] fr = FakeDiscord.frame(1, "{\"a\":1}");
        check("discord frame: little-endian opcode + length", fr[0] == 1 && fr[4] == 7 && fr.length == 15);

        try (FakeDiscord fd = new FakeDiscord()) {
            try (DiscordIpc ipc = fd.connect("424242")) {
                check("discord handshake sends v=1 and client id", fd.received.get(0).startsWith("0:") && o(Json.parse(fd.received.get(0).substring(2))).get("client_id").equals("424242") && o(Json.parse(fd.received.get(0).substring(2))).get("v").equals(1.0));
                Map<String, Object> act = new LinkedHashMap<>(); act.put("details", "Hello");
                check("set activity succeeds", ipc.setActivity(1234, act) == null);
                Map<String, Object> sent = o(Json.parse(fd.received.get(1).substring(2)));
                check("set activity payload", sent.get("cmd").equals("SET_ACTIVITY") && o(sent.get("args")).get("pid").equals(1234.0) && o(o(sent.get("args")).get("activity")).get("details").equals("Hello") && sent.get("nonce") != null);
                fd.activityReply = "{\"cmd\":\"SET_ACTIVITY\",\"evt\":\"ERROR\",\"data\":{\"code\":4000,\"message\":\"bad image\"}}";
                check("discord error is surfaced", "bad image".equals(ipc.setActivity(1234, act)));
                check("clearing sends a null activity", ipc.setActivity(1234, null) != null || fd.received.get(fd.received.size() - 1).contains("\"activity\":null"));
            }
        }
        try (FakeDiscord fd = new FakeDiscord()) {
            fd.handshakeOp = 2; fd.handshakeReply = "{\"code\":4000,\"message\":\"Invalid Client ID\"}";
            boolean refused = false; String msg = ""; try { fd.connect("bad"); } catch (IOException e) { refused = true; msg = e.getMessage(); }
            check("discord refusing the handshake is reported", refused && msg.contains("Invalid Client ID"));
        }
        boolean notRunning = false; try { DiscordIpc.connect("1", List.of("/tmp/definitely-not-here-123"), false); } catch (IOException e) { notRunning = true; }
        check("discord not running -> IOException", notRunning);

        // ---- presence builder
        Settings ds = new Settings(); PlayerState ps = new PlayerState(); ds.discordShowServer = false; ds.discordShowSong = false;
        ps.inWorld = false; check("presence: main menu", DiscordPresence.status(ds, ps).equals("In the main menu"));
        ps.inWorld = true; ps.multiplayer = false; check("presence: singleplayer", DiscordPresence.status(ds, ps).equals("Playing singleplayer"));
        ps.multiplayer = true; ps.server = "play.example.net";
        check("presence: server hidden by default (privacy)", DiscordPresence.status(ds, ps).equals("Playing multiplayer") && !Json.write(DiscordPresence.build(ds, ps, null, 1)).contains("example"));
        ds.discordShowServer = true; check("presence: server shown only when enabled", DiscordPresence.status(ds, ps).equals("Playing on play.example.net"));
        ds.discordDetails = "Mode: {mode}  {status}"; ds.discordState = "{song}"; ps.gameMode = "SURVIVAL";
        NowPlaying song = new NowPlaying("s", "Track", "Artist", "", null, 1000, 0, true, 0);
        Map<String, Object> act = DiscordPresence.build(ds, ps, song, 1700000000L);
        check("presence: variables, capitalized mode, empty song dropped", act.get("details").equals("Mode: Survival Playing on play.example.net") && !act.containsKey("state"));
        ds.discordShowSong = true; act = DiscordPresence.build(ds, ps, song, 1700000000L);
        check("presence: song shown only when enabled + playing", "Track - Artist".equals(act.get("state")) && !DiscordPresence.build(ds, ps, new NowPlaying("s", "T", "A", "", null, 1, 0, false, 0), 1).containsKey("state"));
        check("presence: session start timestamp", o(act.get("timestamps")).get("start").equals(1700000000L));
        ds.discordDetails = "x"; ds.discordState = ""; act = DiscordPresence.build(ds, ps, null, 5);
        check("presence: too-short/empty text falls back to Playing Minecraft", act.get("details").equals("Playing Minecraft"));
        ds.discordDetails = "A".repeat(300); check("presence: text capped at 128", ((String) DiscordPresence.build(ds, ps, null, 5).get("details")).length() == 128);
        ds.discordDetails = "{unknown} hi {status}"; check("presence: unknown variables removed", DiscordPresence.build(ds, ps, null, 5).get("details").equals("hi Playing on play.example.net"));
        ds.discordImage = " frost_logo "; check("presence: large image + tooltip", o(DiscordPresence.build(ds, ps, null, 5).get("assets")).get("large_image").equals("frost_logo"));
        ds.discordImage = ""; check("presence: no image when not set", !DiscordPresence.build(ds, ps, null, 5).containsKey("assets"));

        // ---- service loop (fake clock, fake Discord)
        try (FakeDiscord fd = new FakeDiscord()) {
            Settings sv = new Settings(); final int[] attempts = {0}; final boolean[] up2 = {false};
            final Map<String, Object>[] pres = new Map[]{new LinkedHashMap<>(Map.of("details", "One"))};
            DiscordService svc = new DiscordService(sv, () -> pres[0], id -> { attempts[0]++; if (!up2[0]) throw new IOException("Discord is not running"); return fd.connect(id); });
            svc.tick(0); check("service: off while disabled, never connects", svc.status().equals("Off") && attempts[0] == 0);
            sv.discordEnabled = true; svc.tick(0); check("service: asks for the Application ID", svc.status().contains("Application ID") && attempts[0] == 0);
            sv.discordClientId = "777"; svc.tick(0);
            check("service: Discord not running is reported", svc.status().equals("Discord is not running") && attempts[0] == 1);
            svc.tick(1_000); check("service: backs off between attempts", attempts[0] == 1);
            svc.tick(10_001); check("service: retries after the delay", attempts[0] == 2);
            up2[0] = true; svc.tick(30_001); check("service: connects once Discord appears", svc.status().startsWith("Connected") && fd.activityCount() == 1);
            svc.tick(31_000); check("service: unchanged presence not resent", fd.activityCount() == 1);
            pres[0] = new LinkedHashMap<>(Map.of("details", "Two")); svc.tick(32_000);
            check("service: respects Discord's 15s limit", fd.activityCount() == 1);
            svc.tick(46_001); check("service: sends the change after 15s", fd.activityCount() == 2);
            sv.discordEnabled = false; svc.tick(47_000);
            check("service: disabling clears the presence", waitFor(() -> fd.received.get(fd.received.size() - 1).contains("\"activity\":null")) && svc.status().equals("Off"));
        }

        // =============================================================== HUD elements
        Path hd = Files.createTempDirectory("frosthud");
        Files.writeString(hd.resolve("spotify.properties"), "refresh_token=RT\n");
        FakeHttp hh = new FakeHttp();
        hh.handler = (m, u, h, b) -> u.contains("api/token") ? FakeHttp.json(200, "{\"access_token\":\"A\",\"expires_in\":3600}")
            : u.contains("currently-playing") ? FakeHttp.json(200, TRACK) : u.contains("lrclib") ? FakeHttp.json(200, "{\"syncedLyrics\":\"[01:15.00]before\\n[01:20.00]current line\\n[01:25.00]after line\"}")
            : new HttpTransport.Response(200, png.toByteArray(), Map.of());
        FrostCore.http = hh;
        List<String> log = new ArrayList<>();
        FrostCore.init(hd, log::add);
        Settings hs = FrostCore.settings; hs.spotifySource = 1; hs.spotifyEnabled = true; hs.lyricsEnabled = true; hs.spotifyClientId = "cid";
        HudElement spot = FrostCore.element("spotify"), lyr = FrostCore.element("lyrics");
        spot.enabled = true; lyr.enabled = true; FrostCore.state.inWorld = true; FrostCore.editing = false;
        Rec r = new Rec(); spot.render(r, 0);
        check("spotify hud: hidden when nothing plays", r.fills.isEmpty() && spot.width(r) == 0 && lyr.width(r) == 0);
        FrostCore.editing = true; r = new Rec(); spot.render(r, 0);
        check("spotify hud: sample card while the editor is open", r.has("Frost Song") && spot.width(r) > 0);
        FrostCore.editing = false;
        FrostCore.spotify.pollOnce();
        long nowMs = System.currentTimeMillis();
        r = new Rec(); spot.render(r, nowMs);
        check("spotify hud: title, artists, times", r.has("Midnight Snowfall") && r.has("Frost Band, Aurora") && r.has("3:35") && r.texts.stream().anyMatch(t -> t.matches("1:2\\d")));
        check("spotify hud: sticks to bottom-left until moved", spot.x == 6 && spot.y == 270 - spot.height(r) - 6);
        int hExp = spot.height(r); hs.spotifyExpanded = false; Rec rm = new Rec(); spot.render(rm, nowMs);
        check("spotify hud: minimal layout is shorter and one line", spot.height(rm) < hExp && rm.texts.stream().anyMatch(t -> t.startsWith("Midnight Snowfall - ")) && !rm.has("3:35") && !rm.has("Frost Band, Aurora"));
        hs.spotifyExpanded = true; hs.spotifyScale = 2f; check("spotify hud: scales", spot.width(new Rec()) == 176 * 2); hs.spotifyScale = 1f;
        spot.enabled = false; r = new Rec(); spot.render(r, nowMs); check("spotify hud: disabled draws nothing", r.fills.isEmpty()); spot.enabled = true;
        FrostCore.cover.get("https://i/64");
        check("cover loads in the background and the card draws it", waitFor(() -> { Rec t = new Rec(); spot.render(t, System.currentTimeMillis()); return t.fills.stream().filter(f -> f[4] == 0xFFFF0000).count() > 20; }));

        lyr.render(new Rec(), nowMs);                                         // asks for lyrics
        check("lyrics hud: fetched for the playing track", waitFor(() -> FrostCore.lyrics.current().synced()));
        long base = System.currentTimeMillis();
        // position is 83s + elapsed: 1:23 -> after "[01:20] current line"
        r = new Rec(); lyr.render(r, base);
        check("lyrics hud: shows previous, current and next", r.has("before") && r.has("current line") && r.has("after line"));
        int[] firstFrame = r.posOf("current line"); r = new Rec(); lyr.render(r, base + 400);
        check("lyrics hud: lines glide up then settle", r.posOf("current line")[1] < firstFrame[1]);
        check("lyrics hud: current line is brighter than neighbors once settled", r.posOf("current line")[2] == 0xFFFFFFFF && r.posOf("before")[2] == 0xFF8497B5);
        hs.lyricsLines = 1; r = new Rec(); lyr.render(r, base + 400);
        check("lyrics hud: single-line mode", r.has("current line") && !r.has("before") && !r.has("after line"));
        hs.lyricsLines = 3; hs.lyricsOffsetMs = 5000; lyr.render(new Rec(), base + 800); r = new Rec(); lyr.render(r, base + 1200);
        check("lyrics hud: sync offset moves to the later line", r.posOf("after line") != null && r.posOf("after line")[2] == 0xFFFFFFFF && r.posOf("current line")[2] == 0xFF8497B5);
        hs.lyricsOffsetMs = 0;
        int[] y1 = lyr.width(new Rec()) > 0 ? new int[]{lyr.y} : new int[]{-9};
        check("lyrics hud: centered and above the Spotify card", lyr.x + lyr.width(new Rec()) / 2 == 240 && y1[0] > 0 && lyr.y + lyr.height(new Rec()) < spot.y);
        lyr.enabled = false; r = new Rec(); lyr.render(r, base); check("lyrics hud: disabled draws nothing", r.texts.isEmpty()); lyr.enabled = true;
        FrostCore.spotify.disconnect(); r = new Rec(); lyr.render(r, base); spot.render(r, base);
        check("huds hide after disconnecting Spotify", r.texts.isEmpty());
        check("no errors logged", log.isEmpty());
        FrostCore.http = new dev.frost.net.UrlTransport();

        System.out.println(pass + " passed, " + fail + " failed");
        System.exit(fail == 0 ? 0 : 1);
    }
}
