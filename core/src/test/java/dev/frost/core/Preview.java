package dev.frost.core;

import dev.frost.gui.FrostMenu;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.util.*;

/** Renders each page to /tmp/preview/*.png. Run manually: java -cp out dev.frost.core.Preview */
public class Preview {
    static void shot(FrostMenu m, String name, int mx, int my) throws Exception {
        PreviewRenderer r = new PreviewRenderer(480, 270, 3);
        FrostCore.render(r);               // HUD pills behind the menu
        m.render(r, mx, my);
        new java.io.File("/tmp/preview").mkdirs();
        r.save("/tmp/preview/" + name + ".png");
    }

    static void click(FrostMenu m, int[] b) { m.mousePressed(b[0] + b[2] / 2, b[1] + b[3] / 2, 0); m.mouseReleased(); }

    public static void main(String[] a) throws Exception {
        FrostCore.init(Files.createTempDirectory("fp"), s -> {});
        long now = System.currentTimeMillis(), day = 86_400_000L;
        Random rnd = new Random(7);
        for (int i = 0; i < 40; i++) {
            boolean in = rnd.nextInt(100) < 52;
            FrostCore.stats.add(new PaymentEvent(now - rnd.nextInt(28) * day - rnd.nextInt(80_000_000), "Player" + rnd.nextInt(6),
                new BigDecimal(1_000_000L * (2 + rnd.nextInt(30))), in ? Direction.INCOMING : Direction.OUTGOING, Optional.empty()));
        }
        long t = 0;
        for (int i = 0; i < 700; i++) { FrostCore.onFrame(t); t += 9_000_000L + (long) (Math.sin(i / 20.0) * 3_000_000L) + rnd.nextInt(2_000_000); }
        // fake sparkline history
        for (int i = 0; i < 60; i++) { FrostCore.fpsHistory[i] = 90 + 35 * Math.sin(i / 6.0) + rnd.nextInt(12); }
        FrostCore.fpsHistoryCount = 60;

        FrostMenu m = new FrostMenu(false);
        click(m, m.tabBounds("HUD")); shot(m, "2_hud", 0, 0);
        click(m, m.tabBounds("Payments")); shot(m, "3_payments", 0, 0);
        click(m, m.tabBounds("HUD")); shot(m, "2b_hud", 0, 0);
        click(m, m.tabBounds("HUD")); click(m, m.bounds("Edit HUD positions")); shot(m, "5_editor", 0, 0);
        m.key(256);
        // in-game view: pills + popup only
        long nowMs = System.currentTimeMillis();
        FrostCore.toasts.push(new PaymentEvent(nowMs, "MMG5L", new BigDecimal("10100000"), Direction.INCOMING,
            Optional.of(PaymentRule.exact("arrow", "Arrow", "minecraft:arrow", "10.1M"))), nowMs - 1500);
        PreviewRenderer ig = new PreviewRenderer(480, 270, 3);
        FrostCore.render(ig);
        ig.save("/tmp/preview/6_ingame.png");
        // ---- combat pack
        FrostCore.state.inWorld = true; FrostCore.state.x = 128.4; FrostCore.state.y = 64; FrostCore.state.z = -40.7; FrostCore.state.pingMs = 42;
        FrostCore.state.forward = true; FrostCore.state.jump = true; FrostCore.state.leftDown = true; FrostCore.state.sprint = true;
        FrostCore.state.armor[0] = new ArmorPiece("head", "minecraft:diamond_helmet", 60, 363);
        FrostCore.state.armor[1] = new ArmorPiece("chest", "minecraft:diamond_chestplate", 200, 528);
        FrostCore.state.armor[2] = new ArmorPiece("legs", "minecraft:iron_leggings", 200, 225);
        FrostCore.state.armor[3] = new ArmorPiece("feet", "minecraft:netherite_boots", 420, 481);
        for (int i = 0; i < 9; i++) FrostCore.cpsLeft.click(System.currentTimeMillis() - i * 100);
        for (int i = 0; i < 4; i++) FrostCore.cpsRight.click(System.currentTimeMillis() - i * 200);
        FrostCore.settings.crosshairEnabled = true; FrostCore.element("crosshair").enabled = true;
        FrostCore.settings.crosshairStyle = 0; FrostCore.settings.crosshairDot = true; FrostCore.settings.crosshairColor = 0xFF7CC4FF; FrostCore.settings.crosshairGap = 3;
        FrostCore.element("coords").enabled = true; FrostCore.element("ping").enabled = true;
        FrostCore.settings.coordsEnabled = true; FrostCore.settings.pingEnabled = true;
        FrostMenu m2 = new FrostMenu(false);
        PreviewRenderer pr0 = new PreviewRenderer(480, 270, 3); m2.render(pr0, 0, 0);
        click(m2, m2.tabBounds("Combat")); shot(m2, "7_combat", 0, 0);
        click(m2, m2.bounds("Crosshair")); shot(m2, "8_crosshair", 0, 0);
        PreviewRenderer ig2 = new PreviewRenderer(480, 270, 3);
        FrostCore.render(ig2);
        ig2.save("/tmp/preview/9_ingame2.png");
        // ---- apps: Spotify HUD, lyrics, Discord
        java.nio.file.Path ad = Files.createTempDirectory("fapps");
        Files.writeString(ad.resolve("spotify.properties"), "refresh_token=abc\n");
        java.awt.image.BufferedImage art = new java.awt.image.BufferedImage(120, 120, java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 120; y++) for (int x = 0; x < 120; x++) art.setRGB(x, y, ((int) (60 + x * 1.2) << 16) | ((int) (90 + y * 0.8) << 8) | (200 - y));
        java.awt.Graphics2D ag = art.createGraphics(); ag.setColor(new java.awt.Color(255, 240, 200)); ag.fillOval(35, 30, 50, 50); ag.dispose();
        java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream(); javax.imageio.ImageIO.write(art, "png", png);
        FakeHttp fh = new FakeHttp();
        fh.handler = (mth, url, hd, body) -> {
            if (url.contains("accounts.spotify.com")) return FakeHttp.json(200, "{\"access_token\":\"tok\",\"expires_in\":3600}");
            if (url.contains("currently-playing")) return FakeHttp.json(200, "{\"is_playing\":true,\"progress_ms\":83000,\"currently_playing_type\":\"track\",\"item\":{\"id\":\"t1\",\"name\":\"Midnight Snowfall\",\"duration_ms\":215000,\"artists\":[{\"name\":\"Frost Band\"},{\"name\":\"Aurora\"}],\"album\":{\"name\":\"Winter\",\"images\":[{\"url\":\"https://img/640\",\"width\":640},{\"url\":\"https://img/64\",\"width\":64}]}}}");
            if (url.contains("lrclib.net")) return FakeHttp.json(200, "{\"syncedLyrics\":\"[01:15.00]Snow falls on the quiet town\\n[01:20.00]Lanterns glowing through the night\\n[01:25.00]Every step leaves a trace of light\\n[01:30.00]Until the morning comes\"}");
            if (url.startsWith("https://img/")) return new dev.frost.net.HttpTransport.Response(200, png.toByteArray(), java.util.Map.of());
            return FakeHttp.json(404, "{}");
        };
        FrostCore.http = fh;
        FrostCore.init(ad, x -> {});
        FrostCore.settings.spotifySource = 1; FrostCore.settings.spotifyClientId = "0123456789abcdef0123456789abcdef";
        FrostCore.settings.spotifyEnabled = true; FrostCore.settings.lyricsEnabled = true; FrostCore.settings.crosshairEnabled = false;
        FrostCore.element("spotify").enabled = true; FrostCore.element("lyrics").enabled = true;
        FrostCore.spotify.pollOnce();
        FrostCore.lyrics.request(FrostCore.spotify.nowPlaying());
        FrostCore.cover.get("https://img/64");
        Thread.sleep(600);
        FrostCore.state.inWorld = true;
        PreviewRenderer warm = new PreviewRenderer(480, 270, 3); FrostCore.render(warm); Thread.sleep(320);   // let the line animation settle
        PreviewRenderer ap = new PreviewRenderer(480, 270, 3); FrostCore.render(ap); ap.save("/tmp/preview/10_spotify_hud.png");
        FrostCore.settings.spotifyExpanded = false;
        PreviewRenderer ap2 = new PreviewRenderer(480, 270, 3); FrostCore.render(ap2); ap2.save("/tmp/preview/10b_spotify_min.png");
        FrostCore.settings.spotifyExpanded = true;
        FrostCore.settings.spotifySource = 0; FrostMenu m3 = new FrostMenu(false);
        PreviewRenderer p0 = new PreviewRenderer(480, 270, 3); m3.render(p0, 0, 0);
        click(m3, m3.tabBounds("Apps")); shot(m3, "11_apps", 0, 0);
        click(m3, m3.bounds("Spotify HUD")); shot(m3, "12_spotify_settings", 0, 0);
        click(m3, m3.bounds("Back")); click(m3, m3.bounds("Discord Presence")); FrostCore.settings.discordClientId = "1234567890123456789"; shot(m3, "13_discord_settings", 0, 0);
        // ---- orbiting lyrics: camera slowly turns while lines spawn and drift around the player
        java.nio.file.Path od = Files.createTempDirectory("forbit");
        Files.writeString(od.resolve("spotify.properties"), "refresh_token=abc\n");
        FakeHttp oh = new FakeHttp();
        String lrc = "[01:20.00]Snow falls on the quiet town\\n[01:22.00]Lanterns glowing through the night\\n[01:24.00]Every step leaves a trace of light\\n[01:26.00]The wind is humming our old song\\n[01:28.00]And the stars are coming down\\n[01:30.00]Hold on to the winter air";
        oh.handler = (mth, url, hd, body) -> {
            if (url.contains("accounts.spotify.com")) return FakeHttp.json(200, "{\"access_token\":\"tok\",\"expires_in\":3600}");
            if (url.contains("currently-playing")) return FakeHttp.json(200, "{\"is_playing\":true,\"progress_ms\":80000,\"currently_playing_type\":\"track\",\"item\":{\"id\":\"o1\",\"name\":\"Midnight Snowfall\",\"duration_ms\":215000,\"artists\":[{\"name\":\"Frost Band\"}]}}");
            if (url.contains("lrclib.net")) return FakeHttp.json(200, "{\"syncedLyrics\":\"" + lrc + "\"}");
            return FakeHttp.json(404, "{}");
        };
        FrostCore.http = oh; FrostCore.init(od, x -> {});
        FrostCore.settings.spotifySource = 1; FrostCore.settings.spotifyClientId = "cid"; FrostCore.settings.lyricsEnabled = true; FrostCore.settings.lyricsStyle = 1; FrostCore.settings.lyricsOrbitSpeed = 8;
        FrostCore.settings.crosshairEnabled = true; FrostCore.element("crosshair").enabled = true; FrostCore.settings.spotifyEnabled = false;
        FrostCore.element("lyrics").enabled = true; FrostCore.state.inWorld = true;
        FrostCore.spotify.pollOnce(); FrostCore.lyrics.request(FrostCore.spotify.nowPlaying()); Thread.sleep(500);
        long ob = System.currentTimeMillis();
        for (int k = 0; k <= 9; k++) {                                   // 9 seconds of play time in 1s steps, camera turning right 8 deg/step
            FrostCore.state.yaw = 0; FrostCore.state.pitch = 0;
            PreviewRenderer step = new PreviewRenderer(480, 270, 1); FrostCore.element("lyrics").render(step, ob + k * 1000L);
        }
        FrostCore.state.yaw = 0; FrostCore.state.pitch = 0;
        PreviewRenderer orb = new PreviewRenderer(480, 270, 3); FrostCore.element("lyrics").render(orb, ob + 9000); FrostCore.element("crosshair").render(orb, ob + 9000);
        orb.save("/tmp/preview/14_orbit.png");
        FrostCore.http = new dev.frost.net.UrlTransport();
        System.out.println("ok");
    }
}
