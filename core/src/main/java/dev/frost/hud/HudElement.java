package dev.frost.hud;

/** A draggable HUD widget. Position is the top-left corner in scaled GUI pixels. */
public abstract class HudElement {
    public final String id;
    public int x, y;
    public boolean enabled = true;
    public String name;

    protected HudElement(String id, int x, int y) { this.id = id; this.name = id; this.x = x; this.y = y; }

    public abstract int width(Renderer r);
    public abstract int height(Renderer r);
    public abstract void render(Renderer r, long nowMillis);

    public boolean contains(Renderer r, int px, int py) {
        return enabled && px >= x && py >= y && px < x + width(r) && py < y + height(r);
    }
}
