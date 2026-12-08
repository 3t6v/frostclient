package dev.frost.hud;

import dev.frost.core.FpsStats;
import dev.frost.core.Settings;

/** FPS pill: pulse icon, big number, "FPS", optional average and 1% low. */
public final class FpsHud extends PillHud {
    private final FpsStats stats;

    public FpsHud(Settings s, FpsStats stats) { super("fps", s.fpsX, s.fpsY, s); this.stats = stats; enabled = s.fpsEnabled; name = "FPS Counter"; }

    @Override protected String icon() { return "pulse"; }
    @Override protected String value() { return String.valueOf(Math.round(stats.current())); }
    @Override protected String unit() { return "FPS"; }
    @Override protected float scale() { return s.fpsScale; }
    @Override protected int valueColor() { return s.fpsColorByValue ? colorFor(stats.current()) : s.fpsTextColor; }

    @Override protected String detail() {
        StringBuilder b = new StringBuilder();
        if (s.fpsShowAverage) b.append("avg ").append(Math.round(stats.average()));
        if (s.fpsShowOnePercentLow) { if (b.length() > 0) b.append("  "); b.append("1% ").append(Math.round(stats.onePercentLow())); }
        return b.toString();
    }

    static int colorFor(double fps) { return fps >= 60 ? 0xFF7CFFB2 : fps >= 30 ? 0xFFFFE066 : 0xFFFF6B6B; }

    @Override public void saveTo(Settings st) { st.fpsX = x; st.fpsY = y; st.fpsEnabled = enabled; }
}
