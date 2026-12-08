package dev.frost.hud;

import dev.frost.core.Settings;
import dev.frost.gui.Icons;

/** A rounded glass pill with an icon, a bold value, an optional unit and optional detail text. */
public abstract class PillHud extends HudElement {
    static final int H = 16;
    static final int MUTED = 0xFF8497B5, EDGE = 0x33A9C9F0, ICON = 0xFF7CC4FF;
    protected final Settings s;

    protected PillHud(String id, int x, int y, Settings s) { super(id, x, y); this.s = s; }

    protected abstract String icon();
    protected abstract String value();
    protected String unit() { return ""; }
    protected String detail() { return ""; }
    protected abstract float scale();
    protected int valueColor() { return 0xFFEFF6FF; }

    private float sc() { return Math.max(0.25f, scale()); }

    private int baseW(Renderer r) {
        int w = 20 + r.textWidthBold(value());
        if (!unit().isEmpty()) w += 3 + r.textWidth(unit());
        if (!detail().isEmpty()) w += 7 + r.textWidth(detail());
        return w + 8;
    }

    @Override public int width(Renderer r) { return Math.round(baseW(r) * sc()); }
    @Override public int height(Renderer r) { return Math.round(H * sc()); }

    @Override public final void render(Renderer r, long now) {
        if (!enabled) return;
        float sc = sc();
        if (x < 0) x = Math.max(0, r.width() - width(r) - 6);        // default: top-right corner until the user moves it
        int vx = Math.round(x / sc), vy = Math.round(y / sc);
        r.pushScale(sc);
        try {
            int w = baseW(r);
            r.roundRect(vx, vy, w, H, 6, EDGE);
            r.roundRect(vx + 1, vy + 1, w - 2, H - 2, 5, s.hudBackground);
            Icons.draw(r, icon(), vx + 11, vy + H / 2f, 4.2f, ICON);
            int tx = vx + 20;
            r.textBold(value(), tx, vy + 4, valueColor(), false);
            tx += r.textWidthBold(value());
            if (!unit().isEmpty()) { r.text(unit(), tx + 3, vy + 4, MUTED, false); tx += 3 + r.textWidth(unit()); }
            if (!detail().isEmpty()) r.text(detail(), tx + 7, vy + 4, MUTED, false);
        } finally { r.popScale(); }
    }
}
