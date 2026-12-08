package dev.frost.core;

import dev.frost.hud.*;
import dev.frost.util.PropsMapper;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class HudSelfTest {
    static int fail = 0, pass = 0;
    static void check(String n, boolean ok) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + n); } }

    static final class Rec implements Renderer {
        final List<int[]> fills = new ArrayList<>(); final List<String> texts = new ArrayList<>(); final List<String> items = new ArrayList<>(); final List<int[]> itemPos = new ArrayList<>();
        public int width() { return 400; } public int height() { return 300; }
        public void fill(int a, int b, int c, int d, int col) { fills.add(new int[]{a, b, c, d, col}); }
        public void text(String s, int x, int y, int c, boolean sh) { texts.add(s); }
        public int textWidth(String s) { return s.length() * 6; }
        public void item(String id, int x, int y) { items.add(id); itemPos.add(new int[]{x, y}); }
    }

    public static void main(String[] args) throws Exception {
        // FPS stats: steady 100 fps
        FpsStats f = new FpsStats(600);
        long t = 0;
        for (int i = 0; i < 300; i++) { f.onFrame(t); t += 10_000_000L; }
        check("current 100", Math.abs(f.current() - 100) < 0.01);
        check("average 100", Math.abs(f.average() - 100) < 0.01);
        check("1% low 100 when steady", Math.abs(f.onePercentLow() - 100) < 0.01);
        // add 3 stutter frames of 100ms among 300 -> 1% low must drop hard, average only slightly
        FpsStats g = new FpsStats(600); t = 0;
        for (int i = 0; i < 297; i++) { g.onFrame(t); t += 10_000_000L; }
        for (int i = 0; i < 3; i++) { g.onFrame(t); t += 100_000_000L; }
        g.onFrame(t);
        check("stutter: 1% low ~10", Math.abs(g.onePercentLow() - 10) < 0.5);
        check("stutter: average above 1% low", g.average() > 30);
        check("empty stats safe", new FpsStats(10).current() == 0 && new FpsStats(10).onePercentLow() == 0);
        FpsStats ring = new FpsStats(5); t = 0;
        for (int i = 0; i < 50; i++) { ring.onFrame(t); t += (i < 40 ? 100_000_000L : 10_000_000L); }
        check("ring buffer forgets old frames", ring.average() > 60);

        // CPS
        CpsCounter c = new CpsCounter();
        for (int i = 0; i < 8; i++) c.click(1000 + i * 100);
        check("cps 8", c.cps(1800) == 8);
        check("cps decays", c.cps(2150) == 6 && c.cps(5000) == 0);

        // Armor
        ArmorPiece a = new ArmorPiece("head", "minecraft:iron_helmet", 55, 165);
        check("armor percent", a.percent() == 67 && a.remaining() == 110);
        check("armor low warn", new ArmorPiece("chest", "x", 150, 165).isLow(15) && !a.isLow(15));
        check("no durability item", !new ArmorPiece("head", "minecraft:carved_pumpkin", 0, 0).isLow(15));
        check("over-damaged clamps", new ArmorPiece("head", "x", 999, 165).percent() == 0);

        // LRC
        String lrc = "[ar:Someone]\n[ti:Song]\n[00:12.00]First line\n[00:17.5]Second\n[00:05.00][01:00.00]Repeats\n[bad\nplain text\n";
        var lines = LrcParser.parse(lrc);
        check("lrc count 4", lines.size() == 4);
        check("lrc sorted", lines.get(0).text().equals("Repeats") && lines.get(0).timeMillis() == 5000);
        check("lrc fraction .5 = 500ms", lines.get(2).timeMillis() == 17500);
        check("lrc repeated stamp", lines.get(3).timeMillis() == 60000 && lines.get(3).text().equals("Repeats"));
        check("index before start", LrcParser.currentIndex(lines, 1000) == -1);
        check("index mid", LrcParser.currentIndex(lines, 13000) == 1);
        check("index exact boundary", LrcParser.currentIndex(lines, 17500) == 2);
        check("index end", LrcParser.currentIndex(lines, 999999) == 3);
        check("empty/null lrc", LrcParser.parse("").isEmpty() && LrcParser.parse(null).isEmpty());
        var off = LrcParser.parse("[offset:+500]\n[00:10.00]x");
        check("lrc offset positive = earlier", off.get(0).timeMillis() == 9500);

        // PKCE: RFC 7636 appendix B vector
        check("pkce RFC vector", SpotifyPkce.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk")
            .equals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"));
        String v = SpotifyPkce.newVerifier();
        check("pkce verifier len/charset", v.length() == 96 && v.matches("[A-Za-z0-9\\-._~]+"));
        check("pkce verifiers differ", !v.equals(SpotifyPkce.newVerifier()));

        // Settings persistence
        Path p = Files.createTempFile("frost", ".properties");
        Settings s1 = new Settings(); s1.toastDurationMillis = 9000; s1.toastScale = 1.5f; s1.fpsShowAverage = false; s1.toastAccent = 0xFF112233;
        PropsMapper.save(s1, p);
        Settings s2 = new Settings();
        check("settings load no errors", PropsMapper.load(s2, p) == 0);
        check("settings round trip", s2.toastDurationMillis == 9000 && s2.toastScale == 1.5f && !s2.fpsShowAverage && s2.toastAccent == 0xFF112233);
        Files.writeString(p, "toastDurationMillis=notanumber\nfpsX=77\nfpsShowAverage=maybe\n");
        Settings s3 = new Settings();
        check("bad values tolerated", PropsMapper.load(s3, p) == 2 && s3.fpsX == 77 && s3.toastDurationMillis == 4000 && s3.fpsShowAverage);
        check("missing file ok", PropsMapper.load(new Settings(), Path.of("/nonexistent/x.properties")) == 0);
        Files.deleteIfExists(p);

        // FPS HUD render + color
        Settings st = new Settings();
        FpsStats hs = new FpsStats(100); t = 0; for (int i = 0; i < 50; i++) { hs.onFrame(t); t += 20_000_000L; }
        FpsHud hud = new FpsHud(st, hs); Rec r = new Rec();
        hud.render(r, 0);
        check("fps pill draws value, unit and avg/1% detail", r.texts.get(0).equals("50") && r.texts.get(1).equals("FPS") && r.texts.get(2).startsWith("avg 50"));
        hud.enabled = false; Rec r2 = new Rec(); hud.render(r2, 0);
        check("disabled hud draws nothing", r2.fills.isEmpty() && r2.texts.isEmpty());

        // HUD editor drag + clamping
        Settings es = new Settings(); FpsHud h1 = new FpsHud(es, hs); h1.x = 50; h1.y = 50;
        HudEditor ed = new HudEditor(new ArrayList<>(List.of(h1)));
        Rec er = new Rec();
        check("press misses empty space", !ed.press(er, 300, 250));
        check("press hits element", ed.press(er, 55, 55));
        ed.drag(er, 155, 105);
        check("drag moves by delta", h1.x == 150 && h1.y == 100);
        ed.drag(er, 5000, 5000);
        check("drag clamps to screen", h1.x + h1.width(er) == 400 && h1.y + h1.height(er) == 300);
        ed.drag(er, -500, -500);
        check("drag clamps to origin", h1.x == 0 && h1.y == 0);
        check("release returns element", ed.release() == h1 && ed.release() == null);

        // Toast: top middle, transparent, icon + name + amount + game name
        Settings ts = new Settings();
        ToastHud th = new ToastHud(ts);
        PaymentEvent ev = new PaymentEvent(0, "Steve", new BigDecimal("10100000"), Direction.INCOMING,
            Optional.of(PaymentRule.exact("arrow", "Arrow", "minecraft:arrow", "10.1M")));
        th.push(ev, 1000);
        Rec t0 = new Rec(); th.render(t0, 1000);
        check("toast starts above the screen", t0.itemPos.get(0)[1] < 0);
        Rec t1 = new Rec(); th.render(t1, 2000);
        int textW = "10.1M - Arrow".length() * 6;                       // widest line
        check("toast centered horizontally at rest", t1.itemPos.get(0)[0] == (400 - (16 + 8 + textW)) / 2);
        check("toast rests at top offset", t1.itemPos.get(0)[1] == ts.toastOffsetY + (30 - 16) / 2);
        check("toast transparent: no fills by default", t1.fills.isEmpty());
        check("toast shows icon, name, amount and game name", t1.items.get(0).equals("minecraft:arrow")
            && t1.texts.size() == 2 && t1.texts.get(0).equals("Steve") && t1.texts.get(1).equals("10.1M - Arrow"));
        Rec t2 = new Rec(); th.render(t2, 1000 + ts.toastDurationMillis - 1);
        check("toast slides back up at the end", t2.itemPos.get(0)[1] < ts.toastOffsetY + 7);
        Rec t3 = new Rec(); th.render(t3, 1000 + ts.toastDurationMillis);
        check("toast expires", t3.items.isEmpty() && th.activeCount() == 0);
        th.push(ev, 0); th.push(ev, 0); Rec t4 = new Rec(); th.render(t4, 1500);
        check("toasts stack vertically", t4.itemPos.get(0)[1] != t4.itemPos.get(1)[1]);
        Settings ts2 = new Settings(); ts2.toastShowDetails = false; ts2.toastShowBackground = true;
        ToastHud th2 = new ToastHud(ts2); th2.push(ev, 0);
        Rec t5 = new Rec(); th2.render(t5, 1000);
        check("details off = name only; background on", t5.texts.size() == 1 && t5.fills.size() == 1);

        // FrostCore wiring end to end
        Path dir = Files.createTempDirectory("frostcore");
        List<String> log = new ArrayList<>();
        FrostCore.init(dir, log::add);
        FrostCore.onSystemMessage("Steve paid you $10.2M");
        FrostCore.onSystemMessage("Steve paid you $10.2M");
        check("core: one toast, one stat entry", FrostCore.toasts.activeCount() == 1 && FrostCore.stats.size() == 1);
        FrostCore.settings.notificationsEnabled = false;
        FrostCore.onSystemMessage("Alex paid you $10M");
        check("core: disabled setting suppresses", FrostCore.stats.size() == 1);
        FrostCore.saveAll();
        check("core: files written", Files.exists(dir.resolve("settings.properties")) && Files.exists(dir.resolve("payments.tsv")));
        FrostCore.init(dir, log::add);
        check("core: state survives restart", FrostCore.stats.size() == 1 && !FrostCore.settings.notificationsEnabled);
        check("core: no errors logged", log.isEmpty());

        System.out.println(pass + " passed, " + fail + " failed");
        System.exit(fail == 0 ? 0 : 1);
    }
}
