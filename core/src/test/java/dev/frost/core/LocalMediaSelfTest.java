package dev.frost.core;

import dev.frost.hud.*;
import dev.frost.net.HttpTransport;
import dev.frost.spotify.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

public class LocalMediaSelfTest {
    static int fail = 0, pass = 0;
    static void check(String n, boolean ok) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + n); } }
    static final char SEP = 31;
    static String join(String... f) { return String.join(String.valueOf(SEP), f); }
    static boolean waitFor(java.util.function.BooleanSupplier c) throws InterruptedException { for (int i = 0; i < 80 && !c.getAsBoolean(); i++) Thread.sleep(25); return c.getAsBoolean(); }

    static final class Rec implements Renderer {
        final List<String> texts = new ArrayList<>(); final List<int[]> pos = new ArrayList<>();
        public int width() { return 480; } public int height() { return 270; }
        public void fill(int a, int b, int c, int d, int col) {}
        public void text(String s, int x, int y, int c, boolean sh) { texts.add(s); pos.add(new int[]{x, y, c}); }
        public int textWidth(String s) { return s.length() * 5; }
        public void item(String id, int x, int y) {}
        boolean has(String t) { return texts.contains(t); }
    }

    public static void main(String[] a) throws Exception {
        long NOW = 1_700_000_000_000L;

        // =============================================================== macOS
        List<String> mc = MacMediaProvider.command();
        check("mac: osascript, checks Spotify is running first (never launches it)", mc.get(0).equals("osascript") && String.join(" ", mc).contains("System Events") && String.join(" ", mc).contains("NOTRUNNING"));
        String macOut = join("playing", "Midnight Snowfall", "Frost Band", "Winter", "215000", "83,5", "spotify:track:abc123", "https://i.scdn.co/image/xyz") + "\n";
        NowPlaying m = MacMediaProvider.parse(macOut, NOW).get();
        check("mac: fields, locale decimal comma, ms conversion", m.title().equals("Midnight Snowfall") && m.artist().equals("Frost Band") && m.album().equals("Winter")
            && m.durationMs() == 215000 && m.progressMs() == 83500 && m.playing() && m.id().equals("spotify:track:abc123") && "https://i.scdn.co/image/xyz".equals(m.coverUrl()));
        check("mac: paused", !MacMediaProvider.parse(macOut.replace("playing", "paused"), NOW).get().playing());
        check("mac: stopped / not running / garbage / short -> empty", MacMediaProvider.parse(macOut.replace("playing", "stopped"), NOW).isEmpty()
            && MacMediaProvider.parse("NOTRUNNING", NOW).isEmpty() && MacMediaProvider.parse("", NOW).isEmpty() && MacMediaProvider.parse("a" + SEP + "b", NOW).isEmpty()
            && MacMediaProvider.parse(join("playing", "T", "A", "Al", "NaN", "1", "id", ""), NOW).isEmpty());
        check("mac: missing artwork becomes no cover", MacMediaProvider.parse(join("playing", "T", "A", "Al", "1000", "0", "id", "missing value"), NOW).get().coverUrl() == null);
        MacMediaProvider mp = new MacMediaProvider((cmd, t) -> new ProcessRunner.Result(0, macOut));
        check("mac: poll goes through the runner", mp.poll(NOW).get().title().equals("Midnight Snowfall"));
        check("mac: nonzero exit = nothing loaded", new MacMediaProvider((cmd, t) -> new ProcessRunner.Result(1, "")).poll(NOW).isEmpty());
        boolean threw = false; try { new MacMediaProvider((cmd, t) -> { throw new IOException("no osascript"); }).poll(NOW); } catch (IOException e) { threw = e.getMessage().contains("Spotify"); }
        check("mac: failure to run is reported plainly", threw);

        // =============================================================== Linux
        List<String> lc = LinuxMediaProvider.command();
        check("linux: playerctl for the spotify player", lc.get(0).equals("playerctl") && lc.contains("spotify") && lc.get(lc.size() - 1).contains("{{xesam:title}}") && lc.get(lc.size() - 1).indexOf(SEP) > 0);
        String linOut = join("Playing", "Midnight Snowfall", "Frost Band, Aurora", "Winter", "215000000", "83500000", "https://open.spotify.com/image/abc", "/com/spotify/track/abc") + "\n";
        NowPlaying l = LinuxMediaProvider.parse(linOut, NOW).get();
        check("linux: microseconds converted to ms", l.durationMs() == 215000 && l.progressMs() == 83500 && l.playing() && l.artist().equals("Frost Band, Aurora") && l.id().equals("/com/spotify/track/abc") && l.coverUrl() != null);
        check("linux: paused / stopped / short", !LinuxMediaProvider.parse(linOut.replace("Playing", "Paused"), NOW).get().playing()
            && LinuxMediaProvider.parse(linOut.replace("Playing", "Stopped"), NOW).isEmpty() && LinuxMediaProvider.parse("x" + SEP + "y", NOW).isEmpty() && LinuxMediaProvider.parse("", NOW).isEmpty());
        check("linux: spotify not running (exit 1) = empty", new LinuxMediaProvider((cmd, t) -> new ProcessRunner.Result(1, "")).poll(NOW).isEmpty());
        threw = false; try { new LinuxMediaProvider((cmd, t) -> { throw new IOException("not found"); }).poll(NOW); } catch (IOException e) { threw = e.getMessage().contains("playerctl"); }
        check("linux: missing playerctl explained", threw);

        // =============================================================== Windows (line parsing; the process itself needs Windows)
        check("windows script: filters to Spotify and exits when Minecraft closes", WindowsMediaProvider.SCRIPT.contains("*Spotify*") && WindowsMediaProvider.SCRIPT.contains("%PID%")
            && WindowsMediaProvider.SCRIPT.contains("Get-Process -Id $mcPid") && WindowsMediaProvider.SCRIPT.contains("UTF8") && WindowsMediaProvider.SCRIPT.contains("GlobalSystemMediaTransportControlsSessionManager"));
        WindowsMediaProvider wp = new WindowsMediaProvider();
        final Map<String, byte[]> covers = new LinkedHashMap<>(); wp.setCoverSink(covers::put);
        String line = "{\"running\":true,\"title\":\"Midnight Snowfall\",\"artist\":\"Frost Band\",\"album\":\"Winter\",\"status\":\"Playing\",\"pos\":80000,\"dur\":215000,\"upd\":" + (NOW - 3000) + "}";
        NowPlaying w = wp.ingest(line, NOW).get();
        check("windows: fields", w.title().equals("Midnight Snowfall") && w.artist().equals("Frost Band") && w.album().equals("Winter") && w.durationMs() == 215000 && w.playing());
        check("windows: position corrected for time since Windows last updated it", w.progressMs() == 83000);
        check("windows: no cover yet", w.coverUrl() == null && covers.isEmpty());
        check("windows: paused position is not advanced", wp.ingest(line.replace("Playing", "Paused"), NOW).get().progressMs() == 80000);
        check("windows: position never exceeds the duration", wp.ingest(line.replace("\"pos\":80000", "\"pos\":214000"), NOW).get().progressMs() == 215000);
        check("windows: a stale/zero update time adds no drift", wp.ingest(line.replace("\"upd\":" + (NOW - 3000), "\"upd\":0"), NOW).get().progressMs() == 80000);
        check("windows: byte-order mark from PowerShell is stripped", wp.ingest("\uFEFF" + line, NOW).isPresent());
        check("windows: not running / stopped / no title / garbage -> empty", wp.ingest("{\"running\":false}", NOW).isEmpty() && wp.ingest(line.replace("Playing", "Stopped"), NOW).isEmpty()
            && wp.ingest(line.replace("Midnight Snowfall", ""), NOW).isEmpty() && wp.ingest("nonsense", NOW).isEmpty() && wp.ingest("", NOW).isEmpty());
        boolean wthrew = false; try { wp.ingest("{\"error\":\"Class not registered\"}", NOW); } catch (IOException e) { wthrew = e.getMessage().contains("Class not registered"); }
        check("windows: script failure is surfaced", wthrew);
        String b64 = Base64.getEncoder().encodeToString("IMAGE".getBytes(StandardCharsets.UTF_8));
        NowPlaying wc = wp.ingest(line.replace("}", ",\"art\":\"" + b64 + "\"}"), NOW).get();
        check("windows: cover bytes handed to the sink under a local key", wc.coverUrl() != null && wc.coverUrl().startsWith("local:") && new String(covers.get(wc.coverUrl())).equals("IMAGE"));
        check("windows: cover stays attached on later lines for the same track", wp.ingest(line, NOW).get().coverUrl() != null);
        check("windows: a new track has no cover until its art arrives", wp.ingest(line.replace("Midnight Snowfall", "Other Song"), NOW).get().coverUrl() == null);
        check("windows: bad base64 is ignored, not fatal", wp.ingest(line.replace("Midnight Snowfall", "Third").replace("}", ",\"art\":\"@@@\"}"), NOW).get().coverUrl() == null);

        // =============================================================== LocalMediaService (fake provider)
        final AtomicInteger polls = new AtomicInteger(), closes = new AtomicInteger();
        final NowPlaying[] answer = {new NowPlaying("i", "Song", "Art", "", null, 1000, 0, true, 0)};
        final boolean[] fail2 = {false};
        LocalMediaService.Provider fake = new LocalMediaService.Provider() {
            public Optional<NowPlaying> poll(long n) throws IOException { polls.incrementAndGet(); if (fail2[0]) throw new IOException("Install 'playerctl'"); return Optional.ofNullable(answer[0]); }
            public long intervalMillis() { return 20; }
            public void close() { closes.incrementAndGet(); }
        };
        Settings ls = new Settings();
        LocalMediaService svc = new LocalMediaService(ls, fake, () -> NOW);
        svc.pollOnce();
        check("service: playing", svc.nowPlaying() != null && svc.message().contains("playing"));
        answer[0] = new NowPlaying("i", "Song", "Art", "", null, 1000, 0, false, 0); svc.pollOnce();
        check("service: paused", svc.message().contains("paused"));
        answer[0] = null; svc.pollOnce();
        check("service: Spotify not open", svc.nowPlaying() == null && svc.message().contains("Open the Spotify app"));
        fail2[0] = true; svc.pollOnce();
        check("service: provider failure is shown", svc.message().contains("playerctl") && svc.nowPlaying() == null);
        fail2[0] = false; answer[0] = new NowPlaying("i", "Song", "Art", "", null, 1000, 0, true, 0);
        polls.set(0); ls.spotifyEnabled = false; ls.lyricsEnabled = false; ls.discordEnabled = false;
        svc.start(); Thread.sleep(250);
        check("service: idle while nothing needs the song (no wasted processes)", polls.get() == 0 && svc.message().startsWith("Off"));
        ls.spotifyEnabled = true;
        check("service: starts polling when the Spotify card is on", waitFor(() -> polls.get() >= 3 && svc.nowPlaying() != null));
        ls.spotifySource = 1; int atSwitch; Thread.sleep(80); atSwitch = polls.get(); Thread.sleep(150);
        check("service: stops polling when the Web API source is chosen", polls.get() <= atSwitch + 1 && waitFor(() -> closes.get() >= 1));
        ls.spotifySource = 0; ls.spotifyEnabled = false; ls.lyricsEnabled = true; polls.set(0);
        check("service: lyrics alone also trigger it", waitFor(() -> polls.get() >= 2));
        ls.lyricsEnabled = false; ls.discordEnabled = true; ls.discordShowSong = false; Thread.sleep(150); polls.set(0); Thread.sleep(150);
        check("service: discord without song display does not", polls.get() <= 1);
        ls.discordShowSong = true;
        check("service: discord with song display does", waitFor(() -> polls.get() >= 2));
        svc.stop(); int closed = closes.get();
        check("service: stop closes the provider", closed >= 2);
        check("provider chosen by OS", LocalMediaService.forOs("Windows 11", ProcessRunner.SYSTEM) instanceof WindowsMediaProvider
            && LocalMediaService.forOs("Mac OS X", ProcessRunner.SYSTEM) instanceof MacMediaProvider && LocalMediaService.forOs("Linux", ProcessRunner.SYSTEM) instanceof LinuxMediaProvider);

        // =============================================================== FrostCore picks the source
        FrostCore.localProvider = () -> fake;
        FrostCore.init(Files.createTempDirectory("frostlocal"), x -> {});
        FrostCore.settings.spotifySource = 0;
        check("core: automatic source is the local one", FrostCore.music() == FrostCore.local);
        FrostCore.settings.spotifySource = 1;
        check("core: Web API source is the Spotify service", FrostCore.music() == FrostCore.spotify);
        FrostCore.settings.spotifySource = 0;
        check("core: nowPlaying() reads the chosen source", FrostCore.nowPlaying() == null || FrostCore.nowPlaying().title().equals("Song"));

        // =============================================================== Orbit lyrics (pure math)
        OrbitLyrics o = new OrbitLyrics();
        final int W = 480, H = 270;
        o.update("t", "Snow falls", 0, 0, 1000);
        List<OrbitLyrics.Item> it = o.layout(W, H, 0, 0, 1000 + 600, 0, 70);
        check("orbit: a new line appears in front of you", it.size() == 1 && Math.abs(it.get(0).x() - W / 2f) < 3 && it.get(0).current() && it.get(0).text().equals("Snow falls"));
        check("orbit: floats above the horizon", it.get(0).y() < H / 2f - 10);
        float x0 = it.get(0).x();
        float xr = o.layout(W, H, 30, 0, 1600, 0, 70).get(0).x(), xl = o.layout(W, H, -30, 0, 1600, 0, 70).get(0).x();
        check("orbit: turning right moves it left on screen, turning left moves it right", xr < x0 - 20 && xl > x0 + 20);
        check("orbit: pinned in the world (turning 90 degrees hides it)", o.layout(W, H, 90, 0, 1600, 0, 70).isEmpty() && o.layout(W, H, 180, 0, 1600, 0, 70).isEmpty());
        check("orbit: it orbits by itself over time", o.layout(W, H, 0, 0, 3000, 30, 70).get(0).x() > x0 + 20);
        OrbitLyrics odd = new OrbitLyrics(); odd.update("t2", "odd line", 1, 0, 0);
        check("orbit: odd lines drift the other way (a halo, not a conveyor)", odd.layout(W, H, 0, 0, 2000, 30, 70).get(0).x() < W / 2f - 20);
        float yLevel = o.layout(W, H, 0, 0, 1600, 0, 70).get(0).y();
        check("orbit: looking up lowers it, looking down raises it", o.layout(W, H, 0, -25, 1600, 0, 70).get(0).y() > yLevel + 15 && o.layout(W, H, 0, 25, 1600, 0, 70).get(0).y() < yLevel - 15);
        check("orbit: fades in", o.layout(W, H, 0, 0, 1000, 0, 70).get(0).alpha() < 0.05f && o.layout(W, H, 0, 0, 1130, 0, 70).get(0).alpha() > 0.2f && o.layout(W, H, 0, 0, 1600, 0, 70).get(0).alpha() > 0.9f);
        check("orbit: fades out near the end of its life", o.layout(W, H, 0, 0, 1000 + 8500, 0, 70).get(0).alpha() < 0.3f);
        check("orbit: gone after its life", o.layout(W, H, 0, 0, 1000 + 9001, 0, 70).isEmpty() && o.count() == 0);
        OrbitLyrics side = new OrbitLyrics(); side.update("a", "x", 0, 0, 0);
        float front = side.layout(W, H, 0, 0, 800, 0, 70).get(0).scale();
        check("orbit: nearer (in front) is bigger than at the side", front > side.layout(W, H, -60, 0, 800, 0, 70).get(0).scale() + 0.2f);
        check("orbit: pops in (grows) when it appears", side.layout(W, H, 0, 0, 50, 0, 70).get(0).scale() < side.layout(W, H, 0, 0, 800, 0, 70).get(0).scale());
        OrbitLyrics m2 = new OrbitLyrics();
        m2.update("t", "one", 0, 0, 0); m2.update("t", "two", 1, 40, 2000); m2.update("t", "two", 1, 40, 2100); m2.update("t", "", 2, 0, 3000); m2.update("t", "x", -1, 0, 3500);
        check("orbit: same index doesn't duplicate; blank and not-started lines are skipped", m2.count() == 2);
        List<OrbitLyrics.Item> two = m2.layout(W, H, 20, 0, 3000, 0, 70);
        check("orbit: only the newest line is 'current'", two.stream().filter(OrbitLyrics.Item::current).count() == 1 && two.stream().filter(OrbitLyrics.Item::current).findFirst().get().text().equals("two"));
        check("orbit: far lines are drawn first", two.get(0).scale() <= two.get(1).scale());
        for (int i = 0; i < 12; i++) m2.update("t", "line" + i, 10 + i, 0, 4000 + i);
        check("orbit: at most five lines alive", m2.count() == 5);
        m2.update("other", "new", 0, 0, 5000);
        check("orbit: changing track clears the old lines", m2.count() == 1);
        m2.update("other", "again", 3, 0, 6000); m2.update("other", "back", 1, 0, 7000);
        check("orbit: seeking back spawns again", m2.count() == 3);
        OrbitLyrics bob = new OrbitLyrics(); bob.update("a", "x", 0, 0, 0);
        float yy1 = bob.layout(W, H, 0, 0, 1000, 0, 70).get(0).y(), yy2 = bob.layout(W, H, 0, 0, 1400, 0, 70).get(0).y();
        check("orbit: gentle bobbing stays small", Math.abs(yy1 - yy2) <= 5);
        check("orbit: yaw wraps around 360", Math.abs(OrbitLyrics.wrap(370) - 10) < 1e-9 && Math.abs(OrbitLyrics.wrap(-190) - 170) < 1e-9 && Math.abs(OrbitLyrics.wrap(540) - 180) < 1e-9);
        OrbitLyrics wrapTest = new OrbitLyrics(); wrapTest.update("a", "x", 0, 350, 0);
        check("orbit: works across the 0/360 seam", Math.abs(wrapTest.layout(W, H, 350, 0, 800, 0, 70).get(0).x() - W / 2f) < 3 && !wrapTest.layout(W, H, 10, 0, 800, 0, 70).isEmpty());

        // =============================================================== orbit lyrics through the HUD (fake Web API source)
        java.nio.file.Path dir = Files.createTempDirectory("frostorbit");
        Files.writeString(dir.resolve("spotify.properties"), "refresh_token=RT\n");
        FakeHttp fh = new FakeHttp();
        fh.handler = (mm, u, h, b) -> u.contains("api/token") ? FakeHttp.json(200, "{\"access_token\":\"A\",\"expires_in\":3600}")
            : u.contains("currently-playing") ? FakeHttp.json(200, "{\"is_playing\":true,\"progress_ms\":83000,\"currently_playing_type\":\"track\",\"item\":{\"id\":\"t1\",\"name\":\"N\",\"duration_ms\":215000,\"artists\":[{\"name\":\"A\"}]}}")
            : u.contains("lrclib") ? FakeHttp.json(200, "{\"syncedLyrics\":\"[01:15.00]before\\n[01:20.00]current line\\n[01:25.00]after line\"}") : FakeHttp.json(404, "{}");
        FrostCore.http = fh;
        FrostCore.init(dir, x -> {});
        Settings hs = FrostCore.settings; hs.spotifySource = 1; hs.spotifyClientId = "cid"; hs.lyricsEnabled = true; hs.lyricsStyle = 1; hs.lyricsOrbitSpeed = 0;
        HudElement lyr = FrostCore.element("lyrics"); lyr.enabled = true; FrostCore.state.inWorld = true; FrostCore.state.yaw = 0; FrostCore.state.pitch = 0; FrostCore.editing = false;
        FrostCore.spotify.pollOnce();
        long t0 = System.currentTimeMillis(); Rec r = new Rec(); lyr.render(r, t0);
        check("orbit hud: waits for lyrics", r.texts.isEmpty());
        waitFor(() -> FrostCore.lyrics.current().synced());
        t0 = System.currentTimeMillis(); r = new Rec(); lyr.render(r, t0); r = new Rec(); lyr.render(r, t0 + 600);
        check("orbit hud: the current lyric floats in front", r.has("current line") && !r.has("before") && !r.has("after line"));
        check("orbit hud: not draggable in orbit mode", lyr.width(new Rec()) == 0 && lyr.height(new Rec()) == 0);
        FrostCore.state.yaw = 120; r = new Rec(); lyr.render(r, t0 + 700);
        check("orbit hud: turning away hides it", r.texts.isEmpty());
        FrostCore.state.yaw = 0; hs.lyricsStyle = 0; r = new Rec(); lyr.render(r, t0 + 900);
        check("stack style is unchanged and draggable", lyr.width(new Rec()) > 0);
        hs.lyricsStyle = 1; FrostCore.spotify.disconnect(); r = new Rec(); lyr.render(r, t0 + 1000);
        check("orbit hud: nothing after disconnecting", r.texts.isEmpty());
        FrostCore.editing = true; Rec sample = new Rec(); lyr.render(sample, 10_000); sample = new Rec(); lyr.render(sample, 10_700);
        check("orbit hud: sample lyrics while the HUD editor is open", !sample.texts.isEmpty());
        FrostCore.editing = false;
        FrostCore.http = new dev.frost.net.UrlTransport();

        System.out.println(pass + " passed, " + fail + " failed");
        System.exit(fail == 0 ? 0 : 1);
    }
}
