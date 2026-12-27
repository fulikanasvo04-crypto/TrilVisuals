package dev.tril.game;

import dev.tril.modules.Modules;
import dev.tril.ui.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.network.chat.Component;

/** Prints player death coordinates (X, Y, Z) to client chat once per death. */
final class DeathCoords {
    private static boolean reported;

    static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            reported = false;
            return;
        }
        boolean dead = mc.gui.screen() instanceof DeathScreen || mc.player.isDeadOrDying();
        if (!dead) {
            reported = false;
            return;
        }
        if (reported || !Modules.DEATH_COORDS.enabled) return;
        reported = true;
        int x = (int) Math.floor(mc.player.getX());
        int y = (int) Math.floor(mc.player.getY());
        int z = (int) Math.floor(mc.player.getZ());
        String msg = Text.t(
                String.format("§b[TrilVisuals] §fКоординаты смерти: §eX: %d  Y: %d  Z: %d", x, y, z),
                String.format("§b[TrilVisuals] §fDeath coords: §eX: %d  Y: %d  Z: %d", x, y, z)
        );
        mc.gui.hud.getChat().addClientSystemMessage(Component.literal(msg));
    }
}
