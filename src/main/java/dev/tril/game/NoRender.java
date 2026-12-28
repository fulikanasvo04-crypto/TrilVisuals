package dev.tril.game;

import dev.tril.modules.Modules;

public final class NoRender {
    public static boolean on(String setting) {
        return Modules.NO_RENDER.enabled && Modules.NO_RENDER.getBool(setting, false);
    }
}
