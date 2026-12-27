package dev.tril.game;

import dev.tril.modules.Modules;
import dev.tril.ui.Hud;
import dev.tril.ui.Text;
import net.minecraft.client.Minecraft;

/** Executes up to 3 user-configured chat commands bound to hotkeys. */
final class AutoCommand {
    private static final boolean[] wasDown = new boolean[3];
    private static long lastSent;

    static void tick(Minecraft mc) {
        if (!Modules.AUTO_COMMAND.enabled || mc.player == null || mc.player.connection == null || mc.gui.screen() != null) {
            for (int i = 0; i < 3; i++) wasDown[i] = false;
            return;
        }
        long now = System.currentTimeMillis();
        var m = Modules.AUTO_COMMAND;
        for (int i = 0; i < 3; i++) {
            int slot = i + 1;
            int bind = m.get("key" + slot).index();
            boolean down = Keys.down(mc, bind);
            if (down && !wasDown[i] && now - lastSent > 350) {
                String cmd = m.getText("cmd" + slot, "").trim();
                if (!cmd.isEmpty()) {
                    if (cmd.startsWith("/")) mc.player.connection.sendCommand(cmd.substring(1));
                    else mc.player.connection.sendChat(cmd);
                    lastSent = now;
                    if (m.getBool("notify", true)) Hud.notify(Text.t("Команда: ", "Command: ") + cmd);
                }
            }
            wasDown[i] = down;
        }
    }
}
