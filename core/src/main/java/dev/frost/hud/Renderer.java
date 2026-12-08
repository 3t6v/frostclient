package dev.frost.hud;

/**
 * The ONLY drawing surface core code sees. Each Minecraft version implements it in a small adapter.
 * The smooth operations (roundRect, dot, line, bold text) have simple fallbacks built from fill/text,
 * so tests and any basic renderer still work; real adapters override them with anti-aliased versions.
 */
public interface Renderer {
    int width();
    int height();
    void fill(int x1, int y1, int x2, int y2, int argb);
    void text(String s, int x, int y, int argb, boolean shadow);
    int textWidth(String s);
    /** Draw a 16x16 item icon by registry id, e.g. "minecraft:paper". Unknown ids draw paper. */
    void item(String itemId, int x, int y);
    /** Scale everything drawn until popScale(). Default: no-op (tests). Adapters override. */
    default void pushScale(float scale) {}
    default void popScale() {}

    /** Bold variants of text/width. Default: same as normal. */
    default void textBold(String s, int x, int y, int argb, boolean shadow) { text(s, x, y, argb, shadow); }
    default int textWidthBold(String s) { return textWidth(s); }

    /** Filled rounded rectangle. Default: stair-stepped corners from fills. */
    default void roundRect(int x, int y, int w, int h, int radius, int argb) {
        if (w <= 0 || h <= 0) return;
        radius = Math.min(radius, Math.min(w, h) / 2);
        if (radius <= 0) { fill(x, y, x + w, y + h, argb); return; }
        fill(x, y + radius, x + w, y + h - radius, argb);
        for (int i = 0; i < radius; i++) {
            double dy = radius - i - 0.5;
            int inset = (int) Math.round(radius - Math.sqrt(radius * radius - dy * dy));
            fill(x + inset, y + i, x + w - inset, y + i + 1, argb);
            fill(x + inset, y + h - 1 - i, x + w - inset, y + h - i, argb);
        }
    }

    /** Filled circle (radius in GUI pixels, may be fractional). */
    default void dot(float cx, float cy, float radius, int argb) {
        int r = Math.max(1, Math.round(radius));
        roundRect(Math.round(cx - r), Math.round(cy - r), r * 2, r * 2, r, argb);
    }

    /** Line of the given thickness, drawn as a chain of dots. */
    default void line(float x1, float y1, float x2, float y2, float thickness, int argb) {
        float dx = x2 - x1, dy = y2 - y1;
        int n = Math.max(1, (int) Math.ceil(Math.hypot(dx, dy)));
        for (int i = 0; i <= n; i++) dot(x1 + dx * i / n, y1 + dy * i / n, thickness / 2f, argb);
    }
}
