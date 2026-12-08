package dev.frost.hud;

import dev.frost.core.FpsStats;
import dev.frost.core.Settings;

/** Frame time pill: milliseconds per frame. */
public final class FrameTimeHud extends PillHud {
    private final FpsStats stats;

    public FrameTimeHud(Settings s, FpsStats stats) { super("frametime", s.frameTimeX, s.frameTimeY, s); this.stats = stats; enabled = s.frameTimeEnabled; name = "Frame Time"; }

    @Override protected String icon() { return "gauge"; }
    @Override protected String value() { double f = stats.current(); return f <= 0 ? "0" : String.valueOf(Math.round(1000.0 / f)); }
    @Override protected String unit() { return "ms"; }
    @Override protected float scale() { return s.frameTimeScale; }

    @Override public void saveTo(Settings st) { st.frameTimeX = x; st.frameTimeY = y; st.frameTimeEnabled = enabled; }
}
