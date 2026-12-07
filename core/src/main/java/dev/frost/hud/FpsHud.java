package dev.frost.hud;

import dev.frost.core.FpsStats;
import dev.frost.core.Settings;

public final class FpsHud extends HudElement {
    private final Settings s; private final FpsStats stats;

    public FpsHud(Settings s, FpsStats stats) { super("fps", s.fpsX, s.fpsY); this.s = s; this.stats = stats; enabled = s.fpsEnabled; name = "FPS Counter"; }

    private float sc() { return Math.max(0.25f, s.fpsScale); }
    private String line1() { return "FPS " + Math.round(stats.current()); }
    private String line2() {
        StringBuilder b = new StringBuilder();
        if (s.fpsShowAverage) b.append("avg ").append(Math.round(stats.average()));
        if (s.fpsShowOnePercentLow) { if (b.length() > 0) b.append("  "); b.append("1% ").append(Math.round(stats.onePercentLow())); }
        return b.toString();
    }
    private int baseW(Renderer r) { return Math.max(r.textWidth(line1()), r.textWidth(line2())) + 8; }
    private int baseH() { return line2().isEmpty() ? 14 : 24; }

    /** Size on screen (after scaling), used by the HUD editor for hit tests. */
    @Override public int width(Renderer r) { return Math.round(baseW(r) * sc()); }
    @Override public int height(Renderer r) { return Math.round(baseH() * sc()); }

    static int colorFor(double fps) { return fps >= 60 ? 0xFF7CFFB2 : fps >= 30 ? 0xFFFFE066 : 0xFFFF6B6B; }

    @Override public void render(Renderer r, long now) {
        if (!enabled) return;
        float sc = sc();
        int vx = Math.round(x / sc), vy = Math.round(y / sc);
        r.pushScale(sc);
        try {
            r.fill(vx, vy, vx + baseW(r), vy + baseH(), s.fpsBackground);
            r.text(line1(), vx + 4, vy + 3, s.fpsColorByValue ? colorFor(stats.current()) : s.fpsTextColor, true);
            if (!line2().isEmpty()) r.text(line2(), vx + 4, vy + 13, s.fpsTextColor, true);
        } finally { r.popScale(); }
    }
}
