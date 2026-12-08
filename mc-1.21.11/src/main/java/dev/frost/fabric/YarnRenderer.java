package dev.frost.fabric;

import dev.frost.hud.Renderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/**
 * Draws core UI through Minecraft 1.21.11 (Yarn). UNTESTED in-game.
 *  - Rounded shapes: anti-aliased white sprites (textures/gui/rr_<R>.png) tinted with the requested color and
 *    drawn 1 texel = 1 screen pixel, so edges stay crisp at any GUI scale.
 *  - Text: Poppins through the frostclient:ui / frostclient:ui_bold font definitions.
 */
final class YarnRenderer implements Renderer {
    private static final Map<String, ItemStack> ITEMS = new HashMap<>();
    private static final Identifier[] SPRITES = new Identifier[65];
    private static final Style REGULAR = Style.EMPTY.withFont(new StyleSpriteSource.Font(Identifier.of("frostclient", "ui")));
    private static final Style BOLD = Style.EMPTY.withFont(new StyleSpriteSource.Font(Identifier.of("frostclient", "ui_bold")));
    /** Nudge text up/down (GUI pixels) if Poppins sits a little high or low in the boxes. */
    private static final int TEXT_DY = 0;

    private final DrawContext ctx;
    private final MinecraftClient mc = MinecraftClient.getInstance();
    private final double guiScale = mc.getWindow().getScaleFactor();
    private final ArrayDeque<Float> scales = new ArrayDeque<>();
    private float cur = 1f;     // scale pushed by core (HUD size sliders, big numbers)

    YarnRenderer(DrawContext ctx) { this.ctx = ctx; }

    public int width() { return ctx.getScaledWindowWidth(); }
    public int height() { return ctx.getScaledWindowHeight(); }
    public void fill(int x1, int y1, int x2, int y2, int argb) { ctx.fill(x1, y1, x2, y2, argb); }

    // ---------------------------------------------------------------- text
    public void text(String s, int x, int y, int argb, boolean shadow) {
        ctx.drawText(mc.textRenderer, Text.literal(s).setStyle(REGULAR), x, y + TEXT_DY, argb, shadow);
    }
    public int textWidth(String s) { return mc.textRenderer.getWidth(Text.literal(s).setStyle(REGULAR)); }
    public void textBold(String s, int x, int y, int argb, boolean shadow) {
        ctx.drawText(mc.textRenderer, Text.literal(s).setStyle(BOLD), x, y + TEXT_DY, argb, shadow);
    }
    public int textWidthBold(String s) { return mc.textRenderer.getWidth(Text.literal(s).setStyle(BOLD)); }

    // ---------------------------------------------------------------- items + scale
    public void item(String id, int x, int y) {
        ItemStack st = ITEMS.computeIfAbsent(id, k -> {
            Identifier i = Identifier.tryParse(k);
            Item it = i == null ? Items.AIR : Registries.ITEM.get(i);
            return new ItemStack(it == Items.AIR ? Items.PAPER : it);
        });
        ctx.drawItem(st, x, y);
    }

    // 1.21.6+ GUI matrices are 2D (Matrix3x2fStack)
    public void pushScale(float s) { scales.push(s); cur *= s; ctx.getMatrices().pushMatrix(); ctx.getMatrices().scale(s, s); }
    public void popScale() { cur /= scales.pop(); ctx.getMatrices().popMatrix(); }

    // ---------------------------------------------------------------- smooth shapes
    private static Identifier sprite(int r) {
        if (SPRITES[r] == null) SPRITES[r] = Identifier.of("frostclient", "textures/gui/rr_" + r + ".png");
        return SPRITES[r];
    }

    /** Pixels on screen per unit of the current coordinate space. */
    private float f() { return (float) (guiScale * cur); }

    public void roundRect(int x, int y, int w, int h, int radius, int argb) {
        if (w <= 0 || h <= 0) return;
        float f = f();
        int X = Math.round(x * f), Y = Math.round(y * f);
        rrDev(X, Y, Math.round((x + w) * f) - X, Math.round((y + h) * f) - Y, Math.round(radius * f), argb);
    }

    public void dot(float cx, float cy, float radius, int argb) {
        float f = f();
        int diameter = Math.max(4, Math.round(2 * radius * f));
        final int d = (diameter & 1) == 1 ? diameter + 1 : diameter;   // sprite size is 2R+2: always even
        final int r = (d - 2) / 2;
        final int X = Math.round(cx * f - d / 2f), Y = Math.round(cy * f - d / 2f);
        deviceSpace(() -> ctx.drawTexture(RenderPipelines.GUI_TEXTURED, sprite(r), X, Y, 0f, 0f, d, d, d, d, d, d, argb));
    }

    /** Rounded rect in raw screen pixels, as a 9-slice of the pre-rendered sprite. */
    private void rrDev(int X, int Y, int W, int H, int R, int argb) {
        if (W <= 0 || H <= 0) return;
        R = Math.max(1, Math.min(64, Math.min(R, Math.min(W, H) / 2)));
        final int r = R, S = 2 * r + 2, midW = W - 2 * r, midH = H - 2 * r;
        final Identifier id = sprite(r);
        deviceSpace(() -> {
            piece(id, X, Y, 0, 0, r, r, r, r, S, argb);                                   // corners
            piece(id, X + W - r, Y, r + 2, 0, r, r, r, r, S, argb);
            piece(id, X, Y + H - r, 0, r + 2, r, r, r, r, S, argb);
            piece(id, X + W - r, Y + H - r, r + 2, r + 2, r, r, r, r, S, argb);
            if (midW > 0) {                                                               // top / bottom edges
                piece(id, X + r, Y, r, 0, midW, r, 2, r, S, argb);
                piece(id, X + r, Y + H - r, r, r + 2, midW, r, 2, r, S, argb);
            }
            if (midH > 0) {                                                               // left / right edges
                piece(id, X, Y + r, 0, r, r, midH, r, 2, S, argb);
                piece(id, X + W - r, Y + r, r + 2, r, r, midH, r, 2, S, argb);
            }
            if (midW > 0 && midH > 0) piece(id, X + r, Y + r, r, r, midW, midH, 2, 2, S, argb);   // center
        });
    }

    private void piece(Identifier id, int x, int y, int u, int v, int w, int h, int regionW, int regionH, int tex, int argb) {
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, id, x, y, (float) u, (float) v, w, h, regionW, regionH, tex, tex, argb);
    }

    /** Run drawing in raw screen pixels (undo the GUI scale for the duration). */
    private void deviceSpace(Runnable draw) {
        float inv = 1f / f();
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().scale(inv, inv);
        try { draw.run(); } finally { ctx.getMatrices().popMatrix(); }
    }
}
