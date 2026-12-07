package dev.frost.fabric;

import dev.frost.hud.Renderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;

/** Draws core UI through Minecraft 1.21.11 (Yarn) DrawContext. UNTESTED in-game. */
final class YarnRenderer implements Renderer {
    private static final Map<String, ItemStack> CACHE = new HashMap<>();
    private final DrawContext ctx;
    private final MinecraftClient mc = MinecraftClient.getInstance();

    YarnRenderer(DrawContext ctx) { this.ctx = ctx; }

    public int width() { return ctx.getScaledWindowWidth(); }
    public int height() { return ctx.getScaledWindowHeight(); }
    public void fill(int x1, int y1, int x2, int y2, int argb) { ctx.fill(x1, y1, x2, y2, argb); }
    public void text(String s, int x, int y, int argb, boolean shadow) { ctx.drawText(mc.textRenderer, s, x, y, argb, shadow); }
    public int textWidth(String s) { return mc.textRenderer.getWidth(s); }

    public void item(String id, int x, int y) {
        ItemStack st = CACHE.computeIfAbsent(id, k -> {
            Identifier i = Identifier.tryParse(k);
            Item it = i == null ? Items.AIR : Registries.ITEM.get(i);
            return new ItemStack(it == Items.AIR ? Items.PAPER : it);
        });
        ctx.drawItem(st, x, y);
    }

    // 1.21.6+ GUI matrices are 2D (Matrix3x2fStack)
    public void pushScale(float s) { ctx.getMatrices().pushMatrix(); ctx.getMatrices().scale(s, s); }
    public void popScale() { ctx.getMatrices().popMatrix(); }
}
