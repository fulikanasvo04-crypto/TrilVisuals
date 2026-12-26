package dev.tril.ui;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** Base for screens whose pixels are drawn by the overlay. */
public abstract class UiScreen extends Screen {
    protected UiScreen() {
        super(Component.literal("TrilVisuals"));
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        return ClickGui.key(event.key()) || TextField.key(event.key()) || super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return TextField.typed(event.codepoint());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
