package dev.frost.hud;

import dev.frost.core.FrostCore;
import dev.frost.core.PlayerState;
import dev.frost.core.Settings;

public final class CpsHud extends PillHud {
    public CpsHud(Settings s) { super("cps", s.cpsX, s.cpsY, s); enabled = s.cpsEnabled; name = "CPS Counter"; }

    @Override protected String icon() { return "cursor"; }
    @Override protected String value() { PlayerState p = FrostCore.state; long now = System.currentTimeMillis(); return FrostCore.cpsLeft.cps(now) + " / " + FrostCore.cpsRight.cps(now); }
    @Override protected String unit() { return "CPS"; }
    @Override protected float scale() { return s.cpsScale; }
    @Override public void saveTo(Settings st) { st.cpsX = x; st.cpsY = y; st.cpsEnabled = enabled; }
}
