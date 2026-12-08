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
        System.out.println("ok");
    }
}
