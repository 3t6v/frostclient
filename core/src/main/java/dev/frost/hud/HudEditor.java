package dev.frost.hud;

import java.util.List;

/** Drag logic for the HUD editor screen. The screen only forwards mouse events here. */
public final class HudEditor {
    private final List<HudElement> elements;
    private HudElement dragging;
    private int grabDx, grabDy;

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
        int maxX = Math.max(0, r.width() - dragging.width(r));
        int maxY = Math.max(0, r.height() - dragging.height(r));
        dragging.x = Math.max(0, Math.min(maxX, mx - grabDx));
        dragging.y = Math.max(0, Math.min(maxY, my - grabDy));
    }

    public HudElement release() { HudElement e = dragging; dragging = null; return e; }
}
