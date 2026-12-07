package dev.frost.hud;

/** The ONLY drawing surface core code sees. Each Minecraft version implements it in ~40 lines. */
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
}
