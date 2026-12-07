package dev.frost.fabric;

import dev.frost.gui.FrostMenu;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

/** Thin shell: forwards drawing and input to the tested core FrostMenu. UNTESTED in-game. */
public class FrostScreen extends Screen {
    private final FrostMenu menu = new FrostMenu();

    public FrostScreen() { super(Text.literal("Frost Client")); }

    @Override public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // No super.render(): avoids vanilla's background blur, which can only run once per frame.
        menu.render(new YarnRenderer(ctx), mouseX, mouseY);
    }

    @Override public boolean mouseClicked(Click click, boolean doubled) {
        return menu.mousePressed((int) click.x(), (int) click.y(), click.button());
    }

    @Override public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        menu.mouseDragged((int) click.x(), (int) click.y());
        return true;
    }

    @Override public boolean mouseReleased(Click click) { menu.mouseReleased(); return true; }

    @Override public boolean keyPressed(KeyInput input) {
        if (menu.key(input.key()) == FrostMenu.KeyResult.CLOSE) { close(); return true; }
        return true;   // swallow other keys so they don't leak into the game
    }

    @Override public boolean shouldPause() { return false; }

    @Override public void removed() { menu.onClose(); }
}
