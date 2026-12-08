package dev.frost.hud;

import dev.frost.core.FrostCore;
import dev.frost.core.PlayerState;
import dev.frost.core.Settings;
import dev.frost.gui.Icons;

/** Custom crosshair, always centered. Also exposes draw() for the menu's live preview. */
public final class CrosshairHud extends HudElement {
    private final Settings s;
    private float dyn = 0;

    public CrosshairHud(Settings s) { super("crosshair", 0, 0); this.s = s; enabled = s.crosshairEnabled; name = "Crosshair"; }

    @Override public int width(Renderer r) { return 0; }      // centered automatically, not draggable
    @Override public int height(Renderer r) { return 0; }
    @Override public void saveTo(Settings st) { st.crosshairEnabled = enabled; }

    static int withAlpha(int argb, float opacity) {
        int a = Math.round(((argb >>> 24) & 255) * Math.max(0f, Math.min(1f, opacity)));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    @Override public void render(Renderer r, long now) {
        if (!enabled || !FrostCore.state.inWorld) return;
        PlayerState p = FrostCore.state;
        float target = 0;
        if (s.crosshairDynamic) target = (p.forward || p.left || p.back || p.right ? 2 : 0) + (p.jump ? 2 : 0) + (p.sprint ? 1 : 0);
        dyn += (target - dyn) * 0.2f;
        float hit = s.crosshairHitMarker ? Math.max(0f, 1f - (now - FrostCore.lastClickMillis) / 180f) : 0f;
        draw(r, r.width() / 2, r.height() / 2, s, dyn, hit);
    }

    /** Draws the crosshair centered at (cx, cy). dynamicGap widens it; hit (0..1) fades a click marker. */
    public static void draw(Renderer r, int cx, int cy, Settings s, float dynamicGap, float hit) {
        int t = Math.max(1, s.crosshairThickness), len = Math.max(1, s.crosshairSize);
        int gap = Math.max(0, Math.round(s.crosshairGap + dynamicGap));
        int color = withAlpha(s.crosshairColor, s.crosshairOpacity), edge = withAlpha(0xFF000000, s.crosshairOpacity * 0.8f);
        int lo = t / 2, hi = t - lo;                                   // thickness split around the center pixel
        boolean arms = s.crosshairStyle == 0 || s.crosshairStyle == 3;
        if (arms) {
            int[][] a = {
                {cx - lo, cy - gap - len, cx + hi, cy - gap},          // up
                {cx - lo, cy + gap, cx + hi, cy + gap + len},          // down
                {cx - gap - len, cy - lo, cx - gap, cy + hi},          // left
                {cx + gap, cy - lo, cx + gap + len, cy + hi}};         // right
            for (int i = 0; i < 4; i++) {
                if (s.crosshairStyle == 3 && i == 0) continue;         // T-shape: no top arm
                if (s.crosshairOutline) r.fill(a[i][0] - 1, a[i][1] - 1, a[i][2] + 1, a[i][3] + 1, edge);
            }
            for (int i = 0; i < 4; i++) {
                if (s.crosshairStyle == 3 && i == 0) continue;
                r.fill(a[i][0], a[i][1], a[i][2], a[i][3], color);
            }
        } else if (s.crosshairStyle == 2) {
            float radius = len * 0.6f + gap + 1;
            if (s.crosshairOutline) Icons.circle(r, cx + 0.5f, cy + 0.5f, radius, t + 1.6f, edge);
            Icons.circle(r, cx + 0.5f, cy + 0.5f, radius, t, color);
        }
        if (s.crosshairDot || s.crosshairStyle == 1) {
            float dr = Math.max(1f, t * 0.9f);
            if (s.crosshairOutline) r.dot(cx + 0.5f, cy + 0.5f, dr + 0.8f, edge);
            r.dot(cx + 0.5f, cy + 0.5f, dr, color);
        }
        if (hit > 0.01f) {                                             // click marker: four short diagonals
            int hc = withAlpha(0xFFFFFFFF, hit);
            float in = gap + len + 2, out = in + 4;
            for (int sx = -1; sx <= 1; sx += 2) for (int sy = -1; sy <= 1; sy += 2)
                r.line(cx + 0.5f + sx * in, cy + 0.5f + sy * in, cx + 0.5f + sx * out, cy + 0.5f + sy * out, 1.4f, hc);
        }
    }
}
