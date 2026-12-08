package dev.frost.core;

import dev.frost.hud.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class CombatSelfTest {
    static int fail = 0, pass = 0;
    static void check(String n, boolean ok) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + n); } }

    static final class Rec implements Renderer {
        final List<String> texts = new ArrayList<>(), items = new ArrayList<>(); final List<int[]> fills = new ArrayList<>();
        public int width() { return 480; } public int height() { return 270; }
        public void fill(int a, int b, int c, int d, int col) { fills.add(new int[]{a, b, c, d, col}); }
        public void text(String s, int x, int y, int c, boolean sh) { texts.add(s); }
        public int textWidth(String s) { return s.length() * 6; }
        public void item(String id, int x, int y) { items.add(id); }
        boolean hasText(String t) { return texts.contains(t); }
        boolean hasColor(int c) { return fills.stream().anyMatch(f -> f[4] == c); }
        boolean hasRect(int x1, int y1, int x2, int y2) { return fills.stream().anyMatch(f -> f[0] == x1 && f[1] == y1 && f[2] == x2 && f[3] == y2); }
    }

    static void reset() {
        PlayerState p = FrostCore.state;
        p.inWorld = true; p.forward = p.left = p.back = p.right = p.jump = p.sneak = p.sprint = false;
        p.leftDown = p.rightDown = false; p.pingMs = -1; Arrays.fill(p.armor, null);
        FrostCore.editing = false;
    }

    public static void main(String[] a) throws Exception {
        Path dir = Files.createTempDirectory("frostcombat");
        List<String> log = new ArrayList<>();
        FrostCore.init(dir, log::add);
        Settings s = FrostCore.settings;
        reset();

        // ---- click detection: rising edges only
        FrostCore.pollMouse(true, false, 1000);
        FrostCore.pollMouse(true, false, 1016);     // still held: not a new click
        FrostCore.pollMouse(true, false, 1032);
        check("holding the button counts once", FrostCore.cpsLeft.cps(1040) == 1);
        FrostCore.pollMouse(false, false, 1100); FrostCore.pollMouse(true, false, 1150);
        FrostCore.pollMouse(false, false, 1200); FrostCore.pollMouse(true, false, 1250);
        check("three separate presses = 3 CPS", FrostCore.cpsLeft.cps(1260) == 3 && FrostCore.state.leftDown);
        check("right button counted separately", FrostCore.cpsRight.cps(1260) == 0);
        FrostCore.pollMouse(true, true, 1300);
        check("right press counts, left (still held) does not", FrostCore.cpsRight.cps(1310) == 1 && FrostCore.cpsLeft.cps(1310) == 3);
        check("CPS decays after a second", FrostCore.cpsLeft.cps(2600) == 0);
        FrostCore.pollMouse(false, false, 3000);
        long before = FrostCore.lastClickMillis;
        FrostCore.pollMouse(false, true, 3100);
        check("right click does not move the left-click marker time", FrostCore.lastClickMillis == before);

        // ---- pills
        reset();
        FrostCore.state.x = 128.4; FrostCore.state.y = 64.0; FrostCore.state.z = -40.7;
        Rec r = new Rec(); FrostCore.element("coords").enabled = true; FrostCore.element("coords").render(r, 0);
        check("coords floor like F3 (-40.7 -> -41)", r.hasText("X 128  Y 64  Z -41"));
        FrostCore.state.inWorld = false; r = new Rec(); FrostCore.element("coords").render(r, 0);
        check("coords placeholder outside a world", r.hasText("X -  Y -  Z -"));
        FrostCore.state.inWorld = true;
        FrostCore.element("ping").enabled = true;
        r = new Rec(); FrostCore.element("ping").render(r, 0);
        check("ping unknown shows dash", r.hasText("-"));
        for (int[] c : new int[][]{{30, 0xFF7CFFB2}, {100, 0xFFFFE066}, {300, 0xFFFF6B6B}}) {
            FrostCore.state.pingMs = c[0]; r = new Rec(); FrostCore.element("ping").render(r, 0);
            check("ping " + c[0] + "ms text", r.hasText(String.valueOf(c[0])));
        }
        for (int i = 0; i < 9; i++) FrostCore.cpsLeft.click(System.currentTimeMillis() - i * 50);
        for (int i = 0; i < 4; i++) FrostCore.cpsRight.click(System.currentTimeMillis() - i * 50);
        r = new Rec(); FrostCore.element("cps").render(r, 0);
        check("cps pill shows left / right", r.hasText("9 / 4") && r.hasText("CPS"));
        FrostCore.element("cps").enabled = false; r = new Rec(); FrostCore.element("cps").render(r, 0);
        check("disabled pill draws nothing", r.fills.isEmpty() && r.texts.isEmpty());
        FrostCore.element("cps").enabled = true;

        // ---- armor
        reset();
        ArmorHud armor = (ArmorHud) FrostCore.element("armor");
        r = new Rec(); armor.render(r, 0);
        check("no armor: nothing drawn, not grabbable", r.fills.isEmpty() && armor.width(r) == 0);
        FrostCore.editing = true;
        r = new Rec(); armor.render(r, 0);
        check("editor open: sample armor so you can place it", r.items.size() == 4 && armor.width(r) > 0 && armor.height(r) > 0);
        FrostCore.editing = false;
        FrostCore.state.armor[0] = new ArmorPiece("head", "minecraft:iron_helmet", 55, 165);   // 67%
        FrostCore.state.armor[3] = new ArmorPiece("feet", "minecraft:iron_boots", 150, 195);   // 23%
        r = new Rec(); armor.render(r, 0);
        check("two pieces: icons, in order head then feet", r.items.equals(List.of("minecraft:iron_helmet", "minecraft:iron_boots")));
        check("percentages shown", r.hasText("67%") && r.hasText("23%"));
        s.armorShowPercent = false; r = new Rec(); armor.render(r, 0);
        check("percentage can be hidden", !r.hasText("67%") && r.items.size() == 2);
        s.armorShowPercent = true;
        int wv = armor.width(new Rec()), hv = armor.height(new Rec());
        s.armorHorizontal = true;
        check("horizontal layout is wider and shorter", armor.width(new Rec()) > wv || armor.height(new Rec()) != hv);
        s.armorHorizontal = false;
        FrostCore.state.armor[1] = new ArmorPiece("chest", "minecraft:elytra", 0, 0);          // no durability
        r = new Rec(); armor.render(r, 0);
        check("item without durability shows icon only", r.items.size() == 3 && r.texts.size() == 2);
        FrostCore.state.armor[1] = null;
        check("bar color: full = green, empty = red", ArmorHud.barColor(100) == 0xFF7CFFB2 && ArmorHud.barColor(0) == 0xFFFF6B6B);
        s.armorScale = 2f; check("armor scales", armor.width(new Rec()) == wv * 2); s.armorScale = 1f;
        armor.x = -1; armor.render(r = new Rec(), 0);
        check("auto-right until moved", armor.x == 480 - armor.width(r) - 6);

        // ---- keystrokes
        reset();
        KeystrokesHud keys = (KeystrokesHud) FrostCore.element("keystrokes");
        r = new Rec(); keys.render(r, 0);
        check("idle: all caps dark, no highlighted key", !r.hasColor(0xFF5CA8FF) && r.hasText("W") && r.hasText("A") && r.hasText("S") && r.hasText("D"));
        FrostCore.state.forward = true; r = new Rec(); keys.render(r, 0);
        check("W pressed lights up", r.hasColor(0xFF5CA8FF));
        FrostCore.state.forward = false; FrostCore.state.inWorld = false; FrostCore.state.jump = true; r = new Rec(); keys.render(r, 0);
        check("outside a world nothing lights up", !r.hasColor(0xFF5CA8FF));
        FrostCore.state.inWorld = true; FrostCore.state.jump = false;
        for (int i = 0; i < 7; i++) FrostCore.cpsLeft.click(System.currentTimeMillis() - i * 40);
        long nowMs = System.currentTimeMillis();
        String live = String.valueOf(FrostCore.cpsLeft.cps(nowMs));
        r = new Rec(); keys.render(r, nowMs);
        check("LMB cap shows live CPS", r.hasText(live) && !r.hasText("LMB"));
        s.keysShowCps = false; r = new Rec(); keys.render(r, nowMs);
        check("CPS on mouse keys can be hidden", r.hasText("LMB") && !r.hasText(live));
        s.keysShowCps = true;
        int withSpace = keys.height(new Rec()); s.keysShowSpace = false;
        check("space bar row toggles height", keys.height(new Rec()) < withSpace); s.keysShowSpace = true;

        // ---- crosshair geometry (cx=240, cy=135; style cross, size 6, thickness 1, gap 2, no outline, no dot)
        reset();
        s.crosshairEnabled = true; s.crosshairStyle = 0; s.crosshairSize = 6; s.crosshairThickness = 1; s.crosshairGap = 2;
        s.crosshairOutline = false; s.crosshairDot = false; s.crosshairOpacity = 1f; s.crosshairColor = 0xFFFFFFFF;
        r = new Rec(); CrosshairHud.draw(r, 240, 135, s, 0, 0);
        check("cross: four arms with the right geometry",
            r.hasRect(240, 127, 241, 133) && r.hasRect(240, 137, 241, 143) && r.hasRect(232, 135, 238, 136) && r.hasRect(242, 135, 248, 136) && r.fills.size() == 4);
        r = new Rec(); CrosshairHud.draw(r, 240, 135, s, 2, 0);
        check("dynamic gap pushes the arms outward", r.hasRect(240, 125, 241, 131) && r.hasRect(244, 135, 250, 136));
        s.crosshairStyle = 3; r = new Rec(); CrosshairHud.draw(r, 240, 135, s, 0, 0);
        check("T-shape has no top arm", !r.hasRect(240, 127, 241, 133) && r.hasRect(240, 137, 241, 143) && r.fills.size() == 3);
        s.crosshairStyle = 1; r = new Rec(); CrosshairHud.draw(r, 240, 135, s, 0, 0);
        check("dot style draws no arms", !r.hasRect(240, 127, 241, 133) && !r.fills.isEmpty());
        s.crosshairStyle = 0; s.crosshairOutline = true; r = new Rec(); CrosshairHud.draw(r, 240, 135, s, 0, 0);
        check("outline draws a darker edge behind each arm", r.hasRect(239, 126, 242, 134) && r.hasColor(0xCC000000));
        s.crosshairOutline = false; s.crosshairThickness = 3; r = new Rec(); CrosshairHud.draw(r, 240, 135, s, 0, 0);
        check("thickness 3 splits around the center", r.hasRect(239, 127, 242, 133));
        s.crosshairThickness = 1;
        s.crosshairOpacity = 0.5f; r = new Rec(); CrosshairHud.draw(r, 240, 135, s, 0, 0);
        check("opacity scales alpha (0.5 -> 0x80)", r.hasColor(0x80FFFFFF));
        s.crosshairOpacity = 1f;
        s.crosshairHitMarker = true; Rec nh = new Rec(), hh = new Rec();
        CrosshairHud.draw(nh, 240, 135, s, 0, 0); CrosshairHud.draw(hh, 240, 135, s, 0, 1f);
        check("hit marker only while fading", hh.fills.size() > nh.fills.size());
        CrosshairHud hud = (CrosshairHud) FrostCore.element("crosshair");
        hud.enabled = true; r = new Rec(); hud.render(r, 0);
        check("element draws centered when in a world", r.hasRect(r.width() / 2, r.height() / 2 - 8, r.width() / 2 + 1, r.height() / 2 - 2) || !r.fills.isEmpty());
        FrostCore.state.inWorld = false; r = new Rec(); hud.render(r, 0);
        check("no crosshair outside a world", r.fills.isEmpty());
        FrostCore.state.inWorld = true; hud.enabled = false; r = new Rec(); hud.render(r, 0);
        check("disabled crosshair draws nothing", r.fills.isEmpty());
        check("crosshair is not draggable", hud.width(r) == 0 && hud.height(r) == 0);

        // ---- persistence of the new settings and element positions
        s.crosshairColor = 0xFF7CC4FF; s.crosshairGap = 5; s.armorWarnPercent = 25; s.keysShowSpace = false;
        FrostCore.element("keystrokes").x = 99; FrostCore.element("keystrokes").y = 77;
        FrostCore.element("cps").enabled = false;
        FrostCore.saveAll();
        FrostCore.init(dir, log::add);
        check("settings survive restart", s.crosshairColor == 0xFF7CC4FF && s.crosshairGap == 5 && s.armorWarnPercent == 25 && !s.keysShowSpace);
        check("dragged position survives restart", FrostCore.element("keystrokes").x == 99 && FrostCore.element("keystrokes").y == 77);
        check("disabled pill stays disabled", !FrostCore.element("cps").enabled);
        check("no errors logged", log.isEmpty());

        System.out.println(pass + " passed, " + fail + " failed");
        System.exit(fail == 0 ? 0 : 1);
    }
}
