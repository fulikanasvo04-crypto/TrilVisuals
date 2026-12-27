package dev.tril.game;

import dev.tril.modules.Modules;
import dev.tril.ui.Hud;
import dev.tril.ui.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import org.lwjgl.glfw.GLFW;

/** Selects the pearl, throws it on the next tick and returns to the previous slot after the delay. */
public final class MiddleClickPearl {
    private enum State { IDLE, THROW, RESTORE }

    private static State state = State.IDLE;
    private static boolean wasDown, requested;
    private static int slot, previous, wait;

    static boolean busy() { return state != State.IDLE; }

    /** The middle button on a player belongs to the Friends module. */
    static boolean friendClick(Minecraft mc) {
        return Modules.FRIENDS.enabled && mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Player;
    }

    public static void poll(Minecraft mc) {
        int key = Modules.PEARL.get("bind").index();
        boolean down = Keys.down(mc, key);
        if (down && !wasDown && Modules.PEARL.enabled && mc.player != null && mc.gui.screen() == null
                && !(key == GLFW.GLFW_MOUSE_BUTTON_MIDDLE && friendClick(mc))) requested = true;
        wasDown = down;
    }

    static void tick(Minecraft mc) {
        poll(mc);
        if (mc.player == null || mc.gameMode == null || !mc.player.isAlive()) {
            state = State.IDLE;
            requested = false;
            return;
        }
        if (requested) {
            requested = false;
            if (state == State.IDLE && !AutoSwap.busy() && !ElytraSwap.busy()) start(mc);
        }
        if (state == State.IDLE || wait-- > 0) return;
        var inventory = mc.player.getInventory();
        if (state == State.THROW) {
            if (mc.gui.screen() == null && inventory.getSelectedSlot() == slot && inventory.getItem(slot).is(Items.ENDER_PEARL)) {
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                say(Text.t("Эндер-перл брошен", "Ender pearl thrown"));
            }
            state = State.RESTORE;
            wait = Math.max(1, Math.round(Modules.PEARL.get("delay").value / 50f));
        } else {
            // leave the slot alone if the player has already switched by hand
            if (inventory.getSelectedSlot() == slot) inventory.setSelectedSlot(previous);
            state = State.IDLE;
        }
    }

    private static void start(Minecraft mc) {
        if (mc.gui.screen() != null) return;
        var inventory = mc.player.getInventory();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.is(Items.ENDER_PEARL)) continue;
            if (mc.player.getCooldowns().getCooldownPercent(stack, 0) > 0) {
                say(Text.t("Перл перезаряжается", "Pearl is on cooldown"));
                return;
            }
            previous = inventory.getSelectedSlot();
            slot = i;
            inventory.setSelectedSlot(i);
            state = State.THROW;
            wait = 0;
            return;
        }
        say(Text.t("Нет перла в хотбаре", "No pearl in the hotbar"));
    }

    private static void say(String text) {
        if (Modules.PEARL.get("notify").on()) Hud.notify(text);
    }
}
