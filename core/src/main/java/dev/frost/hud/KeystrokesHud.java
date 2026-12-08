package dev.frost.hud;

import dev.frost.core.FrostCore;
import dev.frost.core.PlayerState;
import dev.frost.core.Settings;

/** WASD, mouse buttons (with CPS) and an optional space bar, as glass key caps. */
public final class KeystrokesHud extends HudElement {
    static final int CAP = 18, GAP = 3, W = 3 * CAP + 2 * GAP;
    private final Settings s;

    public KeystrokesHud(Settings s) { super("keystrokes", s.keysX, s.keysY); this.s = s; enabled = s.keysEnabled; name = "Keystrokes"; }

    private float sc() { return Math.max(0.25f, s.keysScale); }
    private int baseH() { return 3 * CAP + 2 * GAP + (s.keysShowSpace ? GAP + 12 : 0); }
    @Override public int width(Renderer r) { return Math.round(W * sc()); }
    @Override public int height(Renderer r) { return Math.round(baseH() * sc()); }
    @Override public void saveTo(Settings st) { st.keysX = x; st.keysY = y; st.keysEnabled = enabled; }

    private void cap(Renderer r, int x, int y, int w, int h, String label, boolean down) {
        r.roundRect(x, y, w, h, 5, down ? 0xFF5CA8FF : s.hudBackground);
        if (!down) { r.roundRect(x, y, w, h, 5, 0x22A9C9F0); r.roundRect(x + 1, y + 1, w - 2, h - 2, 4, s.hudBackground); }
        if (!label.isEmpty()) r.textBold(label, x + w / 2 - r.textWidthBold(label) / 2, y + (h - 9) / 2, down ? 0xFF08121F : 0xFFEFF6FF, false);
    }

    @Override public void render(Renderer r, long now) {
        if (!enabled) return;
        float sc = sc();
        if (x < 0) x = 6;
        if (y < 0) y = 110;
        int vx = Math.round(x / sc), vy = Math.round(y / sc);
        PlayerState p = FrostCore.state;
        boolean live = p.inWorld;
        r.pushScale(sc);
        try {
            cap(r, vx + CAP + GAP, vy, CAP, CAP, "W", live && p.forward);
            int row2 = vy + CAP + GAP;
            cap(r, vx, row2, CAP, CAP, "A", live && p.left);
            cap(r, vx + CAP + GAP, row2, CAP, CAP, "S", live && p.back);
            cap(r, vx + 2 * (CAP + GAP), row2, CAP, CAP, "D", live && p.right);
            int row3 = row2 + CAP + GAP, mw = (W - GAP) / 2;
            int l = FrostCore.cpsLeft.cps(now), rr = FrostCore.cpsRight.cps(now);
            cap(r, vx, row3, mw, CAP, s.keysShowCps && l > 0 ? String.valueOf(l) : "LMB", p.leftDown);
            cap(r, vx + W - mw, row3, mw, CAP, s.keysShowCps && rr > 0 ? String.valueOf(rr) : "RMB", p.rightDown);
            if (s.keysShowSpace) {
                int row4 = row3 + CAP + GAP;
                cap(r, vx, row4, W, 12, "", live && p.jump);
                r.roundRect(vx + W / 2 - 8, row4 + 5, 16, 2, 1, live && p.jump ? 0xFF08121F : 0xFF8497B5);
            }
        } finally { r.popScale(); }
    }
}
