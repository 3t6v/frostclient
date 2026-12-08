package dev.frost.hud;

import dev.frost.core.FrostCore;
import dev.frost.core.PlayerState;
import dev.frost.core.Settings;

public final class CoordsHud extends PillHud {
    public CoordsHud(Settings s) { super("coords", s.coordsX, s.coordsY, s); enabled = s.coordsEnabled; name = "Coordinates"; }

    @Override protected String icon() { return "pin"; }
    @Override protected String value() { PlayerState p = FrostCore.state; long now = System.currentTimeMillis(); return p.inWorld ? "X " + (int) Math.floor(p.x) + "  Y " + (int) Math.floor(p.y) + "  Z " + (int) Math.floor(p.z) : "X -  Y -  Z -"; }
    @Override protected String unit() { return ""; }
    @Override protected float scale() { return s.coordsScale; }
    @Override public void saveTo(Settings st) { st.coordsX = x; st.coordsY = y; st.coordsEnabled = enabled; }
}
