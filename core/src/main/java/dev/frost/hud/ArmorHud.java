package dev.frost.hud;

import dev.frost.core.ArmorPiece;
import dev.frost.core.FrostCore;
import dev.frost.core.Settings;

import java.util.ArrayList;
import java.util.List;

/** Armor pieces with item icons, a durability bar, a percentage, and a blinking low-durability warning. */
public final class ArmorHud extends HudElement {
    private static final int ROW = 20, COL = 38, PAD = 4;
    private final Settings s;

    public ArmorHud(Settings s) { super("armor", s.armorX, s.armorY); this.s = s; enabled = s.armorEnabled; name = "Armor Status"; }

    private float sc() { return Math.max(0.25f, s.armorScale); }

    /** Real armor, or sample pieces while the HUD editor is open so you can place it. */
    List<ArmorPiece> pieces() {
        List<ArmorPiece> out = new ArrayList<>();
        for (ArmorPiece a : FrostCore.state.armor) if (a != null) out.add(a);
        if (out.isEmpty() && FrostCore.editing) {
            out.add(new ArmorPiece("head", "minecraft:diamond_helmet", 60, 363));
            out.add(new ArmorPiece("chest", "minecraft:diamond_chestplate", 200, 528));
            out.add(new ArmorPiece("legs", "minecraft:diamond_leggings", 480, 495));
            out.add(new ArmorPiece("feet", "minecraft:diamond_boots", 300, 429));
        }
        return out;
    }

    private int baseW(int n) { return s.armorHorizontal ? Math.max(1, n) * COL + 2 * PAD : (s.armorShowPercent ? 66 : 28) + 2 * PAD - 4; }
    private int baseH(int n) { return s.armorHorizontal ? 40 + 2 * PAD - 4 : Math.max(1, n) * ROW + 2 * PAD - 2; }

    @Override public int width(Renderer r) { int n = pieces().size(); return n == 0 ? 0 : Math.round(baseW(n) * sc()); }
    @Override public int height(Renderer r) { int n = pieces().size(); return n == 0 ? 0 : Math.round(baseH(n) * sc()); }
    @Override public void saveTo(Settings st) { st.armorX = x; st.armorY = y; st.armorEnabled = enabled; }

    public static int barColor(int percent) {
        int a = percent >= 50 ? 0xFFFFE066 : 0xFFFF6B6B, b = percent >= 50 ? 0xFF7CFFB2 : 0xFFFFE066;
        float t = percent >= 50 ? (percent - 50) / 50f : percent / 50f;
        int out = 0xFF000000;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int ca = (a >> shift) & 255, cb = (b >> shift) & 255;
            out |= (Math.round(ca + (cb - ca) * t) & 255) << shift;
        }
        return out;
    }

    @Override public void render(Renderer r, long now) {
        if (!enabled) return;
        List<ArmorPiece> ps = pieces();
        if (ps.isEmpty()) return;
        resolveAutoRight(r);
        float sc = sc();
        int vx = Math.round(x / sc), vy = Math.round(y / sc), n = ps.size();
        int w = baseW(n), h = baseH(n);
        r.pushScale(sc);
        try {
            r.roundRect(vx, vy, w, h, 7, 0x33A9C9F0);
            r.roundRect(vx + 1, vy + 1, w - 2, h - 2, 6, s.hudBackground);
            boolean blink = (now / 400) % 2 == 0;
            for (int i = 0; i < n; i++) {
                ArmorPiece a = ps.get(i);
                boolean low = a.isLow(s.armorWarnPercent);
                int pct = a.percent();
                int tc = low ? (blink ? 0xFFFF6B6B : 0xFFFFB3B3) : 0xFFEFF6FF;
                if (s.armorHorizontal) {
                    int cx = vx + PAD + i * COL;
                    r.item(a.itemId(), cx + (COL - 16) / 2, vy + PAD);
                    if (a.hasDurability()) {
                        if (s.armorShowPercent) { String t = pct + "%"; r.textBold(t, cx + COL / 2 - r.textWidthBold(t) / 2, vy + PAD + 18, tc, false); }
                        r.roundRect(cx + 4, vy + PAD + 30, COL - 8, 3, 1, 0xFF28354F);
                        r.roundRect(cx + 4, vy + PAD + 30, Math.max(2, (COL - 8) * pct / 100), 3, 1, barColor(pct));
                    }
                } else {
                    int ry = vy + PAD - 1 + i * ROW;
                    r.item(a.itemId(), vx + PAD, ry + 1);
                    if (a.hasDurability()) {
                        int bx = vx + PAD + 20, bw = w - 2 * PAD - 22;
                        if (s.armorShowPercent) r.textBold(pct + "%", bx, ry + 1, tc, false);
                        r.roundRect(bx, ry + 14, Math.max(8, bw), 3, 1, 0xFF28354F);
                        r.roundRect(bx, ry + 14, Math.max(2, Math.max(8, bw) * pct / 100), 3, 1, barColor(pct));
                    }
                }
            }
        } finally { r.popScale(); }
    }
}
