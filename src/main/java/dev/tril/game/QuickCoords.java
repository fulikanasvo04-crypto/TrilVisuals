package dev.tril.game;

import dev.tril.modules.Modules;
import dev.tril.ui.Hud;
import dev.tril.ui.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Manual hotkey utility to copy formatted X Y Z + facing direction to clipboard / chat. */
final class QuickCoords {
    private static boolean wasDown;
    private static long lastUsed;

    private QuickCoords() {}

    static void tick(Minecraft mc) {
        var m = Modules.QUICK_COORDS;
        if (!m.enabled || mc.player == null || mc.level == null || mc.gui.screen() != null) {
            wasDown = false;
            return;
        }
        int bind = m.get("bind").index();
        boolean down = Keys.down(mc, bind);
        long now = System.currentTimeMillis();
        if (down && !wasDown && now - lastUsed > 400L) {
            lastUsed = now;
            int x = (int) Math.floor(mc.player.getX());
            int y = (int) Math.floor(mc.player.getY());
            int z = (int) Math.floor(mc.player.getZ());
            String[] sides = {"S (+Z)", "W (-X)", "N (-Z)", "E (+X)"};
            String dir = sides[Math.floorMod(Math.round(mc.player.getYRot() / 90f), 4)];
            String plain = String.format("X: %d  Y: %d  Z: %d (%s)", x, y, z, dir);

            if (m.getBool("copy", true) && mc.getWindow() != null) {
                GLFW.glfwSetClipboardString(mc.getWindow().handle(), plain);
            }
            if (m.getBool("send", false) && mc.player.connection != null) {
                mc.player.connection.sendChat(plain);
            } else {
                String msg = Text.t(
                        "§b[TrilVisuals] §fКоординаты: §e" + plain + (m.getBool("copy", true) ? " §7(скопировано)" : ""),
                        "§b[TrilVisuals] §fCoords: §e" + plain + (m.getBool("copy", true) ? " §7(copied)" : "")
                );
                mc.gui.hud.getChat().addClientSystemMessage(Component.literal(msg));
            }
            if (m.getBool("notify", true)) {
                Hud.notify(Text.t("XYZ скопированы: ", "Copied XYZ: ") + x + " " + y + " " + z);
            }
        }
        wasDown = down;
    }
}
