package dev.frost.hud;

/** A draggable HUD widget. Position is the top-left corner in scaled GUI pixels. */
public abstract class HudElement {
    public final String id;
    public int x, y;
    public boolean enabled = true;
    public String name;

    protected HudElement(String id, int x, int y) { this.id = id; this.name = id; this.x = x; this.y = y; }

    /** Copy position + enabled state into settings so it is saved. */
    public void saveTo(dev.frost.core.Settings s) {}

    /** x < 0 means "stick to the right edge until the user drags it". */
    protected void resolveAutoRight(Renderer r) { if (x < 0) x = Math.max(0, r.width() - width(r) - 6); }

    /** y < 0 means "stick to the bottom edge until the user drags it". */
    protected void resolveAutoBottom(Renderer r) { if (y < 0) y = Math.max(0, r.height() - height(r) - 6); }

    public abstract int width(Renderer r);
    public abstract int height(Renderer r);
    public abstract void render(Renderer r, long nowMillis);

    public boolean contains(Renderer r, int px, int py) {
        return enabled && px >= x && py >= y && px < x + width(r) && py < y + height(r);
    }
}
