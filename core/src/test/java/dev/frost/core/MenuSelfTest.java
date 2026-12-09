package dev.frost.core;

import dev.frost.gui.FrostMenu;
import dev.frost.hud.*;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class MenuSelfTest {
    static int fail = 0, pass = 0;
    static void check(String n, boolean ok) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + n); } }

    static final class Rec implements Renderer {
        final List<String> texts = new ArrayList<>(); final List<Float> scales = new ArrayList<>();
        final List<int[]> fills = new ArrayList<>(); final List<String> items = new ArrayList<>();
        int pops = 0, W = 400, H = 300;
        Rec() {} Rec(int w, int h) { W = w; H = h; }
        public int width() { return W; } public int height() { return H; }
        public void fill(int a, int b, int c, int d, int col) { fills.add(new int[]{a, b, c, d, col}); }
        public void text(String s, int x, int y, int c, boolean sh) { texts.add(s); }
        public int textWidth(String s) { return s.length() * 6; }
        public void item(String id, int x, int y) { items.add(id); }
        public void pushScale(float s) { scales.add(s); }
        public void popScale() { pops++; }
    }

    static boolean has(Rec r, String prefix) { return r.texts.stream().anyMatch(t -> t.startsWith(prefix)); }
    static int cx(int[] b) { return b[0] + b[2] / 2; }
    static int cy(int[] b) { return b[1] + b[3] / 2; }
    static void click(FrostMenu m, int[] b) { m.mousePressed(cx(b), cy(b), 0); m.mouseReleased(); }
    static Rec draw(FrostMenu m) { Rec r = new Rec(); m.render(r, 0, 0); return r; }
    static void type(FrostMenu m, String s) { for (char c : s.toUpperCase().toCharArray()) m.key(c == ' ' ? 32 : c); }

    public static void main(String[] a) throws Exception {
        Path dir = Files.createTempDirectory("frostmenu");
        List<String> log = new ArrayList<>();
        FrostCore.init(dir, log::add);
        Settings s = FrostCore.settings;
        FrostMenu m = new FrostMenu(false);
        Rec r = draw(m);

        // ---- shell: sidebar, header, search
        check("sidebar lists every page", has(r, "Home") && has(r, "Combat") && has(r, "HUD") && has(r, "Apps") && has(r, "Payments") && has(r, "Stats") && has(r, "About"));
        check("sidebar has logo, version and section labels", has(r, "Frost Client") && has(r, "Version 0.4") && has(r, "MODULES") && has(r, "CLIENT"));
        check("header shows title + search placeholder", has(r, "Search for"));
        check("starts on Home", m.pageName().equals("Home"));
        check("input before first render is ignored", !new FrostMenu(false).mousePressed(10, 10, 0));
        check("right click ignored", !m.mousePressed(50, 50, 1));
        int[] pb = m.panelBounds();
        check("panel is centered", pb[0] == (400 - pb[2]) / 2);

        // ---- Home dashboard
        check("home shows greeting + dashboard cards", has(r, "Good ") && has(r, "MODULES") && has(r, "ACTIVE") && has(r, "TODAY") && has(r, "PAYMENTS") && has(r, "of 13 active"));
        check("home draws big FPS number scaled", r.scales.contains(1.9f));
        click(m, m.toggleBounds("FPS Counter"));
        check("home toggle flips FPS counter + element", !s.fpsEnabled && !FrostCore.element("fps").enabled);
        click(m, m.toggleBounds("FPS Counter"));
        check("home toggle back on", s.fpsEnabled && FrostCore.element("fps").enabled);
        click(m, m.toggleBounds("Payment Popups"));
        check("home toggle flips payment popups", !s.notificationsEnabled);
        click(m, m.toggleBounds("Payment Popups"));
        check("home popups back on", s.notificationsEnabled);

        // ---- HUD page: cards, then a module's own settings page
        click(m, m.tabBounds("HUD")); r = draw(m);
        check("HUD page: five module cards + edit button", m.pageName().equals("HUD") && has(r, "FPS Counter") && has(r, "Frame Time")
            && has(r, "Clock") && has(r, "Coordinates") && has(r, "Ping") && has(r, "Edit HUD positions") && !has(r, "Show average FPS"));
        click(m, m.toggleBounds("Frame Time"));
        check("card switch flips frame time setting and element", !s.frameTimeEnabled && !FrostCore.element("frametime").enabled);
        click(m, m.toggleBounds("Frame Time"));
        check("card switch back on", s.frameTimeEnabled && FrostCore.element("frametime").enabled);
        click(m, m.bounds("FPS Counter")); r = draw(m);
        check("clicking a card body opens its settings page", m.selectedModule().equals("FPS Counter") && has(r, "FPS Counter settings")
            && has(r, "Back") && has(r, "Show average FPS") && has(r, "Size") && !has(r, "Frame Time"));
        click(m, m.toggleBounds("Show average FPS"));
        check("settings toggle works", !s.fpsShowAverage);
        click(m, m.toggleBounds("Show average FPS"));
        int[] sl = m.bounds("Size");
        m.mousePressed(sl[0] + sl[2], sl[1] + 14, 0);
        check("size slider max 3.0", Math.abs(s.fpsScale - 3.0f) < 1e-6);
        m.mouseDragged(sl[0] - 80, sl[1] + 14);
        check("slider drag clamps to min 0.5", Math.abs(s.fpsScale - 0.5f) < 1e-6);
        m.mouseDragged(sl[0] + sl[2] / 2, sl[1] + 14); m.mouseReleased();
        check("slider middle ~1.8", Math.abs(s.fpsScale - 1.8f) < 0.15);
        s.fpsScale = 1.0f;
        int w1 = FrostCore.element("fps").width(new Rec()); s.fpsScale = 2.0f;
        Rec sr = new Rec();
        check("fps width doubles at 2x", FrostCore.element("fps").width(sr) == w1 * 2);
        FrostCore.element("fps").render(sr, 0);
        check("fps pushes scale 2 and pops", sr.scales.contains(2.0f) && sr.pops == 1);
        s.fpsScale = 1.0f;
        click(m, m.bounds("Back")); r = draw(m);
        check("Back returns to the card grid", m.selectedModule().isEmpty() && has(r, "Frame Time") && !has(r, "Show average FPS"));

        // ---- Combat page + crosshair editor
        click(m, m.tabBounds("Combat")); r = draw(m);
        check("combat page: four cards", m.pageName().equals("Combat") && has(r, "Crosshair") && has(r, "Keystrokes") && has(r, "CPS Counter") && has(r, "Armor Status"));
        click(m, m.toggleBounds("Crosshair"));
        check("crosshair switch enables element", s.crosshairEnabled && FrostCore.element("crosshair").enabled);
        click(m, m.bounds("Crosshair")); r = draw(m);
        check("crosshair editor: preview, presets, style, color, sliders, toggles",
            has(r, "Preview") && has(r, "Classic") && has(r, "Frost") && has(r, "Size") && has(r, "Thickness") && has(r, "Gap")
            && has(r, "Opacity") && has(r, "Outline") && has(r, "Center dot") && has(r, "Dynamic gap") && has(r, "Click marker"));
        check("preview draws at 2x", r.scales.contains(2.0f));
        int[] pr = m.bounds("presets");
        int cw2 = (pr[2] - 4) / 2;
        m.mousePressed(pr[0] + cw2 + 4 + 5, pr[1] + 30 + 5, 0); m.mouseReleased();         // 4th cell = Ring
        check("Ring preset applied", s.crosshairStyle == 2 && s.crosshairDot && s.crosshairColor == 0xFF7CFFB2);
        m.mousePressed(pr[0] + 5, pr[1] + 30 + 5, 0); m.mouseReleased();                    // 3rd cell = Frost
        check("Frost preset applied", s.crosshairStyle == 0 && s.crosshairGap == 3 && s.crosshairColor == 0xFF7CC4FF && s.crosshairDot);
        int[] st2 = m.bounds("Style");
        m.mousePressed(st2[0] + st2[2] * 5 / 8, st2[1] + 4, 0); m.mouseReleased();          // third segment = Ring
        check("style segment sets ring", s.crosshairStyle == 2);
        int[] col = m.bounds("Color");
        m.mousePressed(col[0] + col[2] * 7 / 10, col[1] + 4, 0); m.mouseReleased();         // fourth of five = Red
        check("color segment sets red", s.crosshairColor == 0xFFFF6B6B);
        int[] sz = m.bounds("Size");
        m.mousePressed(sz[0] + sz[2], sz[1] + 14, 0); m.mouseReleased();
        check("crosshair size slider max 20", s.crosshairSize == 20);
        int[] th = m.bounds("Thickness");
        m.mousePressed(th[0] + th[2], th[1] + 14, 0); m.mouseReleased();
        check("thickness max 4 (integer steps)", s.crosshairThickness == 4);
        click(m, m.toggleBounds("Click marker"));
        check("click marker toggle", s.crosshairHitMarker);
        click(m, m.toggleBounds("Outline"));
        check("outline toggle", !s.crosshairOutline);
        click(m, m.bounds("Back"));
        click(m, m.bounds("Keystrokes")); r = draw(m);
        check("keystrokes settings page", has(r, "Keystrokes settings") && has(r, "Show CPS on mouse keys") && has(r, "Show space bar"));
        click(m, m.toggleBounds("Show space bar"));
        check("space bar toggle", !s.keysShowSpace);
        click(m, m.bounds("Back")); click(m, m.bounds("Armor Status")); r = draw(m);
        check("armor settings page", has(r, "Armor Status settings") && has(r, "Horizontal layout") && has(r, "Warn below (%)"));
        int[] warn = m.bounds("Warn below (%)");
        m.mousePressed(warn[0] + warn[2], warn[1] + 14, 0); m.mouseReleased();
        check("armor warn slider steps of 5", s.armorWarnPercent == 50);

        // ---- Apps page: Spotify, Lyrics, Discord + text fields
        check("charFor: letters, shift, digits, punctuation", FrostMenu.charFor(65, 0) == 'a' && FrostMenu.charFor(65, 1) == 'A' && FrostMenu.charFor(49, 0) == '1'
            && FrostMenu.charFor(49, 1) == '!' && FrostMenu.charFor(91, 1) == '{' && FrostMenu.charFor(93, 1) == '}' && FrostMenu.charFor(45, 0) == '-'
            && FrostMenu.charFor(32, 0) == ' ' && FrostMenu.charFor(256, 0) == 0 && FrostMenu.charFor(290, 0) == 0);
        click(m, m.tabBounds("Apps")); r = draw(m);
        check("apps page: three cards", m.pageName().equals("Apps") && has(r, "Spotify HUD") && has(r, "Lyrics") && has(r, "Discord Presence"));
        click(m, m.toggleBounds("Spotify HUD")); click(m, m.toggleBounds("Lyrics")); click(m, m.toggleBounds("Discord Presence"));
        check("app switches flip settings and elements", s.spotifyEnabled && FrostCore.element("spotify").enabled && s.lyricsEnabled && FrostCore.element("lyrics").enabled && s.discordEnabled);
        click(m, m.bounds("Spotify HUD")); r = draw(m);
        check("spotify settings (automatic): no login needed", has(r, "Spotify HUD settings") && has(r, "Status:") && has(r, "Automatic") && has(r, "Web API") && has(r, "Expanded")
            && has(r, "Automatic: reads the Spotify app") && !has(r, "Connect Spotify") && !has(r, "Client ID"));
        int[] src = m.bounds("Source"); m.mousePressed(src[0] + src[2] * 3 / 4, src[1] + 4, 0); m.mouseReleased(); r = draw(m);
        check("choosing Web API reveals the login setup", s.spotifySource == 1 && has(r, "Client ID") && has(r, "Connect Spotify") && has(r, "Disconnect")
            && has(r, "1. developer.spotify.com") && has(r, "2. Redirect URI: http://127.0.0.1") && has(r, "3. Add your account") && has(r, "4. Paste") && !has(r, "Automatic: reads"));
        s.spotifyClientId = "";
        click(m, m.bounds("Connect Spotify")); r = draw(m);
        check("connect without a client id explains what to do", has(r, "Status: Paste your Client ID first"));
        click(m, m.bounds("spotify-id"));
        m.key(65); m.key(66); m.key(49); m.key(50);
        check("typing goes into the focused field", s.spotifyClientId.equals("ab12") && m.key(65) == FrostMenu.KeyResult.NONE && s.spotifyClientId.equals("ab12a"));
        m.key(32); check("spaces are ignored in ID fields", s.spotifyClientId.equals("ab12a"));
        m.key(259); m.key(259); check("backspace removes characters", s.spotifyClientId.equals("ab1"));
        for (int i = 0; i < 5; i++) m.key(259);
        check("backspace on empty is safe", s.spotifyClientId.isEmpty());
        FrostCore.clipboard = () -> "  0123456789abcdef\n0123456789abcdef  ";
        m.key(86, 2);
        check("Ctrl+V pastes, stripping spaces and newlines", s.spotifyClientId.equals("0123456789abcdef0123456789abcdef"));
        FrostCore.clipboard = () -> "z".repeat(200); m.key(86, 2);
        check("paste is capped at the field limit", s.spotifyClientId.length() == 64);
        FrostCore.clipboard = () -> "";
        s.spotifyClientId = "0123456789abcdef0123456789abcdef";
        check("ESC unfocuses the field instead of closing", m.key(256) == FrostMenu.KeyResult.NONE && m.key(65) == FrostMenu.KeyResult.NONE && s.spotifyClientId.length() == 32);
        click(m, m.bounds("spotify-id")); click(m, m.bounds("Layout"));
        check("clicking elsewhere unfocuses the field", m.key(65) == FrostMenu.KeyResult.NONE && s.spotifyClientId.length() == 32);
        int[] lay = m.bounds("Layout");
        m.mousePressed(lay[0] + lay[2] * 3 / 4, lay[1] + 4, 0); m.mouseReleased();
        check("layout: minimal", !s.spotifyExpanded);
        m.mousePressed(lay[0] + 4, lay[1] + 4, 0); m.mouseReleased();
        check("layout: expanded", s.spotifyExpanded);
        int[] ssz = m.bounds("Size"); m.mousePressed(ssz[0] + ssz[2], ssz[1] + 14, 0); m.mouseReleased();
        check("spotify size slider", Math.abs(s.spotifyScale - 3.0f) < 1e-6); s.spotifyScale = 1f;
        click(m, m.bounds("Back")); click(m, m.bounds("Lyrics")); r = draw(m);
        check("lyrics settings", has(r, "Lyrics settings") && has(r, "Status:") && has(r, "Stack") && has(r, "Orbit") && has(r, "1 line") && has(r, "Orbit speed (deg/s)")
            && has(r, "Sync offset (ms)") && has(r, "Uses the song from the Spotify HUD"));
        int[] sty = m.bounds("Style"); m.mousePressed(sty[0] + sty[2] - 4, sty[1] + 4, 0); m.mouseReleased();
        check("lyrics style: orbit", s.lyricsStyle == 1);
        int[] osp = m.bounds("Orbit speed (deg/s)"); m.mousePressed(osp[0] + osp[2], osp[1] + 14, 0); m.mouseReleased();
        check("orbit speed up to 90 deg/s", s.lyricsOrbitSpeed == 90);
        m.mousePressed(sty[0] + 4, sty[1] + 4, 0); m.mouseReleased();
        check("lyrics style: stack", s.lyricsStyle == 0);
        int[] off = m.bounds("Sync offset (ms)");
        m.mousePressed(off[0] + off[2], off[1] + 14, 0); m.mouseReleased();
        check("sync offset max +2000 ms", s.lyricsOffsetMs == 2000);
        m.mousePressed(off[0] + off[2] / 2, off[1] + 14, 0); m.mouseDragged(off[0] - 30, off[1] + 14); m.mouseReleased();
        check("sync offset min -2000 ms", s.lyricsOffsetMs == -2000);
        int[] ln = m.bounds("Lines"); m.mousePressed(ln[0] + 4, ln[1] + 4, 0); m.mouseReleased();
        check("lyrics lines: 1", s.lyricsLines == 1);
        m.mousePressed(ln[0] + ln[2] - 4, ln[1] + 4, 0); m.mouseReleased();
        check("lyrics lines: 3", s.lyricsLines == 3);
        click(m, m.bounds("Back")); click(m, m.bounds("Discord Presence")); r = draw(m);
        check("discord settings", has(r, "Discord Presence settings") && has(r, "Application ID") && has(r, "Top line") && has(r, "Bottom line") && has(r, "Image key or URL")
            && has(r, "Show server address") && has(r, "Show current song") && has(r, "Variables:") && has(r, "Create an app at discord.com"));
        check("discord: server + song are off by default (privacy)", !s.discordShowServer && !s.discordShowSong);
        click(m, m.toggleBounds("Show server address")); click(m, m.toggleBounds("Show current song"));
        check("discord privacy toggles", s.discordShowServer && s.discordShowSong);
        click(m, m.bounds("discord-details"));
        for (int i = 0; i < 20; i++) m.key(259);
        m.key(72, 1); m.key(73, 0); m.key(91, 1);
        check("shifted typing builds text (Hi{)", s.discordDetails.equals("Hi{"));
        m.key(93, 1); m.key(65, 1);
        check("braces and capitals", s.discordDetails.equals("Hi{}A"));
        m.key(256);
        click(m, m.bounds("discord-id")); FrostCore.clipboard = () -> "1234567890123456789"; m.key(86, 2); m.key(256);
        check("discord application id pasted", s.discordClientId.equals("1234567890123456789"));
        FrostCore.clipboard = () -> "";
        click(m, m.bounds("Back"));
        s.discordDetails = "Playing Minecraft"; s.spotifyEnabled = false; s.lyricsEnabled = false; s.discordEnabled = false; s.discordShowServer = false; s.discordShowSong = false; s.spotifySource = 0;

        // ---- Payments page
        click(m, m.tabBounds("Payments")); r = draw(m);
        check("payments page shows its card", has(r, "Payment Popups") && !has(r, "Preview popup"));
        click(m, m.bounds("Payment Popups")); r = draw(m);
        check("payment popups settings page", has(r, "Payment Popups settings") && has(r, "Preview popup"));
        int[] dur = m.bounds("Duration (seconds)");
        m.mousePressed(dur[0] + dur[2] / 2, dur[1] + 14, 0);
        check("duration slider half ~5.5s", Math.abs(s.toastDurationMillis - 5500) <= 500);
        m.mouseDragged(dur[0] + dur[2] + 50, dur[1] + 14);
        check("duration max 10s", s.toastDurationMillis == 10000);
        m.mouseDragged(dur[0] - 50, dur[1] + 14); m.mouseReleased();
        check("duration min 1s", s.toastDurationMillis == 1000);
        click(m, m.toggleBounds("Show background"));
        check("background toggled", s.toastShowBackground);
        int[] top = m.bounds("Distance from top");
        m.mousePressed(top[0] + top[2], top[1] + 14, 0); m.mouseReleased();
        check("distance slider max 120", s.toastOffsetY == 120);
        click(m, m.bounds("Preview popup"));
        check("preview button shows a popup", FrostCore.toasts.activeCount() == 1);
        Rec tr = new Rec(); s.toastScale = 2.0f; FrostCore.toasts.render(tr, System.currentTimeMillis() + 1000);
        check("popup pushes its scale", tr.scales.contains(2.0f) && tr.pops == 1);
        s.toastScale = 1.0f;

        // ---- Stats page
        long now = System.currentTimeMillis(), day = 86_400_000L;
        FrostCore.stats.add(new PaymentEvent(now, "A", new BigDecimal("10000000"), Direction.INCOMING, Optional.empty()));
        FrostCore.stats.add(new PaymentEvent(now, "B", new BigDecimal("2500000"), Direction.OUTGOING, Optional.empty()));
        FrostCore.stats.add(new PaymentEvent(now - day, "C", new BigDecimal("5000000"), Direction.OUTGOING, Optional.empty()));
        click(m, m.tabBounds("Stats")); r = draw(m);
        check("stat cards show NET / IN / OUT for 7 days", has(r, "NET") && has(r, "IN") && has(r, "OUT")
            && has(r, "+2.5M") && has(r, "10M") && has(r, "7.5M"));
        check("ratio line is honest", r.texts.stream().anyMatch(t -> t.startsWith("Sent 2  Got 1") && t.contains("not a win rate")));
        check("chart: green profit bar and red loss bar", r.fills.stream().anyMatch(f -> f[4] == 0xFF7CFFB2) && r.fills.stream().anyMatch(f -> f[4] == 0xFFFF6B6B));
        check("chart axis label", has(r, "+7.5M"));
        check("leaderboard says your chat only", has(r, "Players you traded with (your chat only)"));
        check("leaderboard richest: A first", has(r, "1. A"));
        int[] sort = m.bounds("sort");
        m.mousePressed(sort[0] + sort[2] * 5 / 8, sort[1] + 4, 0); m.mouseReleased();
        r = draw(m);
        check("leaderboard losers: C first", has(r, "1. C"));
        int[] win = m.bounds("window");
        m.mousePressed(win[0] + 2, win[1] + 4, 0); m.mouseReleased(); r = draw(m);
        check("today window: net +7.5M, no red bar", has(r, "+7.5M") && r.fills.stream().noneMatch(f -> f[4] == 0xFFFF6B6B));
        m.mousePressed(win[0] + win[2] - 2, win[1] + 4, 0); m.mouseReleased(); r = draw(m);
        check("all-time window shows net +2.5M", has(r, "+2.5M"));

        // ---- About
        click(m, m.tabBounds("About")); r = draw(m);
        check("about page", has(r, "Frost Client 0.4") && has(r, "Payment popups read system messages only"));

        // ---- Search
        click(m, m.tabBounds("HUD")); draw(m);
        m.mousePressed(m.searchBounds()[0] + 5, m.searchBounds()[1] + 5, 0); m.mouseReleased();
        check("click focuses search", m.isSearchFocused());
        type(m, "pay"); r = draw(m);
        check("typing filters: payment found, fps hidden", m.query().equals("pay") && has(r, "Payment Popups") && !has(r, "FPS Counter") && has(r, "Results for \"pay\""));
        m.key(259);
        check("backspace works", m.query().equals("pa"));
        type(m, "zzz"); r = draw(m);
        check("no match message", has(r, "No modules match"));
        m.key(256);
        check("ESC clears query first", m.query().isEmpty() && m.isSearchFocused());
        type(m, "fps"); r = draw(m);
        check("search by name finds FPS", has(r, "FPS Counter") && !has(r, "Payment Popups"));
        m.mousePressed(cx(m.bounds("FPS Counter")) - 60, cy(m.bounds("FPS Counter")), 0); m.mouseReleased();
        check("clicking a result opens its page", m.query().isEmpty() && m.pageName().equals("HUD") && m.selectedModule().equals("FPS Counter"));
        m.mousePressed(m.searchBounds()[0] + 5, m.searchBounds()[1] + 5, 0); m.mouseReleased();
        type(m, "x"); m.key(257);
        check("ENTER leaves search focus", !m.isSearchFocused());
        m.mousePressed(m.searchBounds()[0] + 5, m.searchBounds()[1] + 5, 0); m.mouseReleased(); m.key(256); // clear 'x'
        check("ESC with empty search just unfocuses (no close)", m.key(256) == FrostMenu.KeyResult.NONE && !m.isSearchFocused());
        draw(m);

        // ---- HUD editor with center snapping
        click(m, m.tabBounds("HUD")); draw(m);
        click(m, m.bounds("Edit HUD positions"));
        check("editor mode on", m.isEditing());
        r = draw(m);
        check("editor shows hint and dotted grid", has(r, "Drag the boxes") && r.fills.size() > 200);
        HudElement fps = FrostCore.element("fps");
        int ox = fps.x, oy = fps.y;
        check("press on FPS box grabs it", m.mousePressed(ox + 4, oy + 4, 0));
        m.mouseDragged(ox + 104, oy + 54);
        check("dragged by delta", fps.x == ox + 100 && fps.y == oy + 50);
        int fw = fps.width(new Rec()), fh = fps.height(new Rec());
        m.mouseDragged(200 - fw / 2 + 3 + 4, oy + 54 + 0);   // center of box is 3px off the vertical guide
        check("snaps to vertical center guide", fps.x == 200 - fw / 2);
        m.mouseDragged(fps.x + 4, 150 - fh / 2 + 2 + 4);
        check("snaps to horizontal center guide", fps.y == 150 - fh / 2);
        m.mouseDragged(ox + 4, 60 + 4);
        m.mouseReleased();
        check("released element keeps its position", fps.x == ox && fps.y == 60);
        check("ESC leaves editor then closes", m.key(256) == FrostMenu.KeyResult.NONE && !m.isEditing() && m.key(256) == FrostMenu.KeyResult.CLOSE);
        check("other keys ignored", m.key(65) == FrostMenu.KeyResult.NONE);

        // ---- fits on small screens (GUI scale 4 on 1080p = 480x270)
        boolean fits = true;
        for (String p : new String[]{"Home", "Combat", "HUD", "Apps", "Payments", "Stats", "About"}) {
            FrostMenu mm = new FrostMenu(false);
            Rec small = new Rec(480, 270); mm.render(small, 0, 0);
            mm.mousePressed(cx(mm.tabBounds(p)), cy(mm.tabBounds(p)), 0); mm.mouseReleased();
            mm.render(small = new Rec(480, 270), 0, 0);
            int[] pn = mm.panelBounds();
            boolean ok = pn[1] >= 0 && pn[1] + pn[3] <= 270 && mm.contentBottom() <= pn[1] + pn[3] - 4;
            if (!ok) { fits = false; System.out.println("  does not fit: " + p + " bottom=" + mm.contentBottom() + " panel=" + Arrays.toString(pn)); }
        }
        for (int srcMode = 0; srcMode <= 1; srcMode++) { s.spotifySource = srcMode;
        for (String[] pm : new String[][]{{"Combat", "Crosshair"}, {"Combat", "Armor Status"}, {"HUD", "FPS Counter"}, {"Apps", "Spotify HUD"}, {"Apps", "Lyrics"}, {"Apps", "Discord Presence"}, {"Payments", "Payment Popups"}}) {
            FrostMenu mm = new FrostMenu(false);
            Rec small = new Rec(480, 270); mm.render(small, 0, 0);
            mm.mousePressed(cx(mm.tabBounds(pm[0])), cy(mm.tabBounds(pm[0])), 0); mm.mouseReleased(); mm.render(new Rec(480, 270), 0, 0);
            mm.mousePressed(cx(mm.bounds(pm[1])), cy(mm.bounds(pm[1])), 0); mm.mouseReleased(); mm.render(new Rec(480, 270), 0, 0);
            int[] pn = mm.panelBounds();
            boolean ok = mm.selectedModule().equals(pm[1]) && pn[1] + pn[3] <= 270 && mm.contentBottom() <= pn[1] + pn[3] - 4;
            if (!ok) { fits = false; System.out.println("  detail does not fit (source " + srcMode + "): " + pm[1] + " bottom=" + mm.contentBottom() + " panel=" + Arrays.toString(pn)); }
        }
        }
        s.spotifySource = 0;
        check("every page and settings page fits inside the panel on 480x270", fits);

        // ---- opening animation
        FrostMenu am = new FrostMenu(true); Rec ar = new Rec(); am.render(ar, 0, 0);
        int animY = am.panelBounds()[1];
        FrostMenu sm = new FrostMenu(false); sm.render(new Rec(), 0, 0);
        check("opening animation starts offset below final position", animY > sm.panelBounds()[1]);

        // ---- saved on close
        m.onClose();
        String props = Files.readString(dir.resolve("settings.properties"));
        check("settings saved on close incl. position", props.contains("fpsX=" + ox) && props.contains("toastOffsetY=120"));
        check("no errors logged", log.isEmpty());

        System.out.println(pass + " passed, " + fail + " failed");
        System.exit(fail == 0 ? 0 : 1);
    }
}
