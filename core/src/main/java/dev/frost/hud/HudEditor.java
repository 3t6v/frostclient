package dev.frost.hud;

import java.util.List;

/** Drag logic for the HUD editor screen. The screen only forwards mouse events here. */
public final class HudEditor {
    public static final int SNAP = 5;   // pixels: how close to a center guide before snapping
    private final List<HudElement> elements;
    private HudElement dragging;
    private int grabDx, grabDy;
    private boolean snapX, snapY;

    public HudEditor(List<HudElement> elements) { this.elements = elements; }

    /** Topmost (last-drawn) element under the cursor wins. */
    public boolean press(Renderer r, int mx, int my) {
        for (int i = elements.size() - 1; i >= 0; i--) {
            HudElement e = elements.get(i);
            if (e.contains(r, mx, my)) { dragging = e; grabDx = mx - e.x; grabDy = my - e.y; return true; }
        }
        return false;
    }

    public void drag(Renderer r, int mx, int my) {
        if (dragging == null) return;
        int w = dragging.width(r), h = dragging.height(r);
        int maxX = Math.max(0, r.width() - w);
        int maxY = Math.max(0, r.height() - h);
        int x = Math.max(0, Math.min(maxX, mx - grabDx));
        int y = Math.max(0, Math.min(maxY, my - grabDy));
        snapX = Math.abs(x + w / 2 - r.width() / 2) <= SNAP;
        snapY = Math.abs(y + h / 2 - r.height() / 2) <= SNAP;
        if (snapX) x = Math.max(0, Math.min(maxX, r.width() / 2 - w / 2));
        if (snapY) y = Math.max(0, Math.min(maxY, r.height() / 2 - h / 2));
        dragging.x = x; dragging.y = y;
    }

    public HudElement release() { HudElement e = dragging; dragging = null; snapX = snapY = false; return e; }
    public HudElement dragging() { return dragging; }
    public boolean snappedX() { return snapX; }
    public boolean snappedY() { return snapY; }
}
