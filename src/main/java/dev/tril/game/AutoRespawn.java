package dev.tril.game;

import dev.tril.modules.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;

final class AutoRespawn {
    private static long since;

    static void tick(Minecraft mc) {
        if (!Modules.AUTO_RESPAWN.enabled || mc.player == null || !(mc.gui.screen() instanceof DeathScreen)) {
            since = 0;
            return;
        }
        long now = System.currentTimeMillis();
        if (since == 0) since = now;
        if (now - since < (long) Modules.AUTO_RESPAWN.get("delay").value) return;
        mc.player.respawn();
        mc.gui.setScreen(null);
        since = 0;
    }
}
