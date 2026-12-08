package dev.frost.hud;

import dev.frost.core.FrostCore;
import dev.frost.core.PlayerState;
import dev.frost.core.Settings;

public final class PingHud extends PillHud {
    public PingHud(Settings s) { super("ping", s.pingX, s.pingY, s); enabled = s.pingEnabled; name = "Ping"; }

    @Override protected String icon() { return "signal"; }
    @Override protected String value() { PlayerState p = FrostCore.state; long now = System.currentTimeMillis(); return p.pingMs >= 0 ? String.valueOf(p.pingMs) : "-"; }
    @Override protected String unit() { return "ms"; }
    @Override protected float scale() { return s.pingScale; }
    @Override protected int valueColor() { int ms = FrostCore.state.pingMs; return ms < 0 ? 0xFFEFF6FF : ms < 80 ? 0xFF7CFFB2 : ms < 150 ? 0xFFFFE066 : 0xFFFF6B6B; }
    @Override public void saveTo(Settings st) { st.pingX = x; st.pingY = y; st.pingEnabled = enabled; }
}
