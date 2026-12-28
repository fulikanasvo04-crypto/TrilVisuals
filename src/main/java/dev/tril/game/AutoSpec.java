package dev.tril.game;

import dev.tril.modules.Modules;
import dev.tril.ui.Hud;
import net.minecraft.client.Minecraft;

/** Sends /spec (or custom command) on hotkey press. */
final class AutoSpec {
    private static boolean wasDown;
    private static long lastSent;

    private AutoSpec() {}

    static void tick(Minecraft mc) {
        if (!Modules.AUTO_SPEC.enabled || mc.player == null || mc.player.connection == null || mc.gui.screen() != null) {
            wasDown = false;
            return;
        }
        int bind = Modules.AUTO_SPEC.get("bind").index();
        boolean down = Keys.down(mc, bind);
        long now = System.currentTimeMillis();
        if (down && !wasDown && now - lastSent > 400) {
            String cmd = Modules.AUTO_SPEC.getText("cmd", "/spec").trim();
            if (!cmd.isEmpty()) {
                mc.player.connection.sendCommand(cmd.startsWith("/") ? cmd.substring(1) : cmd);
                lastSent = now;
                if (Modules.AUTO_SPEC.getBool("notify", true)) Hud.notify("AutoSpec: " + cmd);
            }
        }
        wasDown = down;
    }
}
