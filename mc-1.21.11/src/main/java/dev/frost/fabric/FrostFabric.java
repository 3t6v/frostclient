package dev.frost.fabric;

import dev.frost.core.ArmorPiece;
import dev.frost.core.FrostCore;
import dev.frost.core.PlayerState;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Thin 1.21.11 (Yarn) adapter. UNTESTED in-game; all logic lives in dev.frost.core. */
public class FrostFabric implements ClientModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger("frostclient");
    private static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final String[] ARMOR_NAMES = {"head", "chest", "legs", "feet"};

    @Override public void onInitializeClient() {
        FrostCore.init(FabricLoader.getInstance().getConfigDir().resolve("frostclient"), LOG::warn);
        // Hooks the core needs from Minecraft: open links (Spotify login) and read the clipboard (paste into text fields).
        FrostCore.urlOpener = url -> {
            try { net.minecraft.util.Util.getOperatingSystem().open(java.net.URI.create(url)); }
            catch (RuntimeException e) { LOG.warn("Could not open the browser", e); }
        };
        FrostCore.clipboard = () -> MinecraftClient.getInstance().keyboard.getClipboard();

        // System messages only: player chat is spoofable.
        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> { if (!overlay) FrostCore.onSystemMessage(msg.getString()); });

        // Hide the vanilla crosshair while the Frost crosshair is on.
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original -> (ctx, tick) -> {
            if (!FrostCore.settings.crosshairEnabled) original.render(ctx, tick);
        });

        HudRenderCallback.EVENT.register((ctx, tick) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.currentScreen == null) {          // count clicks from the raw mouse every frame (accurate CPS)
                long h = mc.getWindow().getHandle();
                FrostCore.pollMouse(GLFW.glfwGetMouseButton(h, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS,
                    GLFW.glfwGetMouseButton(h, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS, System.currentTimeMillis());
            }
            if (mc.player != null) { FrostCore.state.yaw = mc.player.getYaw(); FrostCore.state.pitch = mc.player.getPitch(); }   // every frame: smooth orbiting lyrics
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
            try { snapshot(client); } catch (RuntimeException e) { LOG.warn("Player snapshot failed", e); }
        });

        ClientLifecycleEvents.CLIENT_STOPPING.register(c -> FrostCore.saveAll());
    }

    /** Copies what the HUD needs into core, once per tick. */
    private static void snapshot(MinecraftClient client) {
        PlayerState st = FrostCore.state;
        ClientPlayerEntity p = client.player;
        if (p == null) { st.inWorld = false; return; }
        st.inWorld = true;
        st.x = p.getX(); st.y = p.getY(); st.z = p.getZ();
        GameOptions o = client.options;
        st.forward = o.forwardKey.isPressed(); st.left = o.leftKey.isPressed();
        st.back = o.backKey.isPressed(); st.right = o.rightKey.isPressed();
        st.jump = o.jumpKey.isPressed(); st.sneak = o.sneakKey.isPressed();
        st.sprint = o.sprintKey.isPressed() || p.isSprinting();
        st.multiplayer = !client.isInSingleplayer();
        var server = client.getCurrentServerEntry();
        st.server = server == null ? "" : server.address;
        var gm = client.interactionManager == null ? null : client.interactionManager.getCurrentGameMode();
        st.gameMode = gm == null ? "" : gm.name();
        var net = client.getNetworkHandler();
        var entry = net == null ? null : net.getPlayerListEntry(p.getUuid());
        st.pingMs = entry == null ? -1 : entry.getLatency();
        for (int i = 0; i < ARMOR_SLOTS.length; i++) {
            ItemStack stack = p.getEquippedStack(ARMOR_SLOTS[i]);
            st.armor[i] = stack.isEmpty() ? null
                : new ArmorPiece(ARMOR_NAMES[i], Registries.ITEM.getId(stack.getItem()).toString(), stack.getDamage(), stack.getMaxDamage());
        }
    }
}
