package dev.frost.hud;

import dev.frost.core.FpsStats;
import dev.frost.core.Settings;

public final class FpsHud extends HudElement {
    private final Settings s; private final FpsStats stats;

    public FpsHud(Settings s, FpsStats stats) { super("fps", s.fpsX, s.fpsY); this.s = s; this.stats = stats; enabled = s.fpsEnabled; }

    private String line1() { return "FPS " + Math.round(stats.current()); }
    private String line2() {
        StringBuilder b = new StringBuilder();
        if (s.fpsShowAverage) b.append("avg ").append(Math.round(stats.average()));
        if (s.fpsShowOnePercentLow) { if (b.length() > 0) b.append("  "); b.append("1% ").append(Math.round(stats.onePercentLow())); }
        return b.toString();
    }

    @Override public int width(Renderer r) { return Math.max(r.textWidth(line1()), r.textWidth(line2())) + 8; }
    @Override public int height(Renderer r) { return line2().isEmpty() ? 14 : 24; }

    static int colorFor(double fps) { return fps >= 60 ? 0xFF7CFFB2 : fps >= 30 ? 0xFFFFE066 : 0xFFFF6B6B; }

    @Override public void render(Renderer r, long now) {
        if (!enabled) return;
        r.fill(x, y, x + width(r), y + height(r), s.fpsBackground);
        r.text(line1(), x + 4, y + 3, s.fpsColorByValue ? colorFor(stats.current()) : s.fpsTextColor, true);
        if (!line2().isEmpty()) r.text(line2(), x + 4, y + 13, s.fpsTextColor, true);
    }
}
