package dev.tril.ui;

import dev.tril.config.Config;

public class ClickScreen extends UiScreen {
    @Override
    public void removed() {
        TextField.blur();
        Config.save();
    }
}
