package dev.frost.hud;

import dev.frost.core.Settings;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Clock pill, centered at the top until moved. */
public final class ClockHud extends PillHud {
    private static final DateTimeFormatter H24 = DateTimeFormatter.ofPattern("HH:mm"), H12 = DateTimeFormatter.ofPattern("h:mm a");

    public ClockHud(Settings s) { super("clock", s.clockX, s.clockY, s); enabled = s.clockEnabled; name = "Clock"; }

    @Override protected String icon() { return "clock"; }
    @Override protected String value() { return LocalTime.now().format(s.clock24h ? H24 : H12); }
    @Override protected float scale() { return s.clockScale; }

    @Override public void saveTo(Settings st) { st.clockX = x; st.clockY = y; st.clockEnabled = enabled; }
}
