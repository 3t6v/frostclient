package dev.frost.fabric;

import dev.frost.core.FrostCore;
import dev.frost.hud.Renderer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

/**
 * Thin 26.x (Mojang names) adapter. UNTESTED, and the MOST LIKELY file to need a fix:
 * GuiGraphics method names changed between 1.21.x and 26.x. Paste compile errors and I will correct them.
 */
public class FrostFabric implements ClientModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger("frostclient");

    @Override public void onInitializeClient() {
        FrostCore.init(FabricLoader.getInstance().getConfigDir().resolve("frostclient"), LOG::warn);
        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> { if (!overlay) FrostCore.onSystemMessage(msg.getString()); });
        HudElementRegistry.attachElementAfter(VanillaHudElements.SUBTITLES, Identifier.fromNamespaceAndPath("frostclient", "hud"),
            (g, tick) -> { FrostCore.onFrame(System.nanoTime()); FrostCore.render(new Adapter(g)); });
        ClientLifecycleEvents.CLIENT_STOPPING.register(c -> FrostCore.saveAll());
    }

    private static final class Adapter implements Renderer {
        private static final Map<String, ItemStack> CACHE = new HashMap<>();
        private final GuiGraphics g; private final Minecraft mc = Minecraft.getInstance();
        Adapter(GuiGraphics g) { this.g = g; }
        public int width() { return g.guiWidth(); }
        public int height() { return g.guiHeight(); }
        public void fill(int x1, int y1, int x2, int y2, int argb) { g.fill(x1, y1, x2, y2, argb); }
        public void text(String s, int x, int y, int argb, boolean shadow) { g.drawString(mc.font, s, x, y, argb, shadow); }
        public int textWidth(String s) { return mc.font.width(s); }
        public void item(String id, int x, int y) {
            ItemStack st = CACHE.computeIfAbsent(id, k -> {
                Identifier i = Identifier.tryParse(k);
                Item it = i == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(i);
                return new ItemStack(it == Items.AIR ? Items.PAPER : it);
            });
            g.renderItem(st, x, y);
        }
    }
}
