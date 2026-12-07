package dev.frost.fabric;

import dev.frost.core.FrostCore;
import dev.frost.hud.Renderer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

/** Thin 1.21.11 (Yarn) adapter. UNTESTED in-game; all logic lives in dev.frost.core. */
public class FrostFabric implements ClientModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger("frostclient");

    @Override public void onInitializeClient() {
        FrostCore.init(FabricLoader.getInstance().getConfigDir().resolve("frostclient"), LOG::warn);
        // System messages only: player chat is spoofable.
        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> { if (!overlay) FrostCore.onSystemMessage(msg.getString()); });
        HudRenderCallback.EVENT.register((ctx, tick) -> { FrostCore.onFrame(System.nanoTime()); FrostCore.render(new Adapter(ctx)); });
        ClientLifecycleEvents.CLIENT_STOPPING.register(c -> FrostCore.saveAll());
    }

    private static final class Adapter implements Renderer {
        private static final Map<String, ItemStack> CACHE = new HashMap<>();
        private final DrawContext ctx; private final MinecraftClient mc = MinecraftClient.getInstance();
        Adapter(DrawContext ctx) { this.ctx = ctx; }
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
    }
}
