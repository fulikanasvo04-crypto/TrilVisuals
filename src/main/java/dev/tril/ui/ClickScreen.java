package dev.tril.ui;

import dev.tril.config.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

public class ClickScreen extends UiScreen {
    private final Screen parent;

    public ClickScreen() {
        this(null);
    }

    public ClickScreen(Screen parent) {
        this.parent = parent;
    }

    @Override
    public void onClose() {
        TextField.blur();
        Config.save();
        if (parent != null) Minecraft.getInstance().gui.setScreen(parent);
        else super.onClose();
    }

    @Override
    public void removed() {
        TextField.blur();
        Config.save();
    }
}
