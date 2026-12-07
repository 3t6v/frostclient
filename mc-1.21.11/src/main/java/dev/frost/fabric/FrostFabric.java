package dev.frost.fabric;

import dev.frost.core.FrostCore;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Thin 1.21.11 (Yarn) adapter. UNTESTED in-game; all logic lives in dev.frost.core. */
public class FrostFabric implements ClientModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger("frostclient");

    @Override public void onInitializeClient() {
        FrostCore.init(FabricLoader.getInstance().getConfigDir().resolve("frostclient"), LOG::warn);

        // System messages only: player chat is spoofable.
        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> { if (!overlay) FrostCore.onSystemMessage(msg.getString()); });

        HudRenderCallback.EVENT.register((ctx, tick) -> {
            FrostCore.onFrame(System.nanoTime());
            FrostCore.render(new YarnRenderer(ctx));
        });

        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of("frostclient", "main"));
        KeyBinding openMenu = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.frostclient.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, category));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openMenu.wasPressed()) {
                if (client.currentScreen == null) client.setScreen(new FrostScreen());
            }
        });

        ClientLifecycleEvents.CLIENT_STOPPING.register(c -> FrostCore.saveAll());
    }
}
