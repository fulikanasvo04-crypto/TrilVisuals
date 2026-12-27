package dev.tril.game;

import dev.tril.modules.Modules;
import dev.tril.ui.Hud;
import dev.tril.ui.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** One key press, one swap between the chest slot and an elytra or chestplate. */
public final class ElytraSwap {
    /** Chest armour slot of the inventory menu. */
    private static final int CHEST = 6;
    private static boolean wasDown, requested, toElytra;
    /** -1 while idle, otherwise the number of clicks already made. */
    private static int step = -1;
    private static int source, wait;

    static boolean busy() { return step >= 0; }

    public static void poll(Minecraft mc) {
        boolean down = Keys.down(mc, Modules.ELYTRA_SWAP.get("bind").index());
        if (down && !wasDown && Modules.ELYTRA_SWAP.enabled && mc.player != null && mc.gui.screen() == null) requested = true;
        wasDown = down;
    }

    static void tick(Minecraft mc) {
        poll(mc);
        if (mc.player == null || mc.gameMode == null || !mc.player.isAlive()
                || mc.player.containerMenu != mc.player.inventoryMenu) {
            step = -1;
            requested = false;
            return;
        }
        if (requested) {
            requested = false;
            if (step < 0 && !AutoSwap.busy()) start(mc);
        }
        // once started, the sequence is always finished, so no item is left on the cursor
        if (step < 0 || wait-- > 0) return;

        if (source >= 36) { // hotbar: a single number-key swap
            click(mc, CHEST, source - 36, ContainerInput.SWAP);
            finish(mc);
            return;
        }
        click(mc, step == 1 ? CHEST : source, 0, ContainerInput.PICKUP);
        if (++step == 3) finish(mc);
        else wait = delayTicks() - 1;
    }

    private static void start(Minecraft mc) {
        if (mc.gui.screen() != null || !mc.player.inventoryMenu.getCarried().isEmpty()) return;
        toElytra = !mc.player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA);
        int found = -1, best = -1;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            boolean wanted = toElytra ? stack.is(Items.ELYTRA) : stack.is(ItemTags.CHEST_ARMOR);
            // prefer the piece with the most durability left
            if (wanted && stack.getMaxDamage() - stack.getDamageValue() > best) {
                best = stack.getMaxDamage() - stack.getDamageValue();
                found = i;
            }
        }
        if (found < 0) {
            say(toElytra ? Text.t("Элитры не найдены", "No elytra found") : Text.t("Нагрудник не найден", "No chestplate found"));
            return;
        }
        source = found < 9 ? 36 + found : found;
        step = 0;
        wait = 0;
    }

    private static void click(Minecraft mc, int slot, int button, ContainerInput input) {
        mc.gameMode.handleContainerInput(mc.player.inventoryMenu.containerId, slot, button, input, mc.player);
    }

    private static void finish(Minecraft mc) {
        mc.player.connection.send(new ServerboundContainerClosePacket(mc.player.inventoryMenu.containerId));
        step = -1;
        say(toElytra ? Text.t("Надеты элитры", "Elytra equipped") : Text.t("Надет нагрудник", "Chestplate equipped"));
    }

    private static int delayTicks() {
        return Math.max(1, Math.round(Modules.ELYTRA_SWAP.get("delay").value / 50f));
    }

    private static void say(String text) {
        if (Modules.ELYTRA_SWAP.get("notify").on()) Hud.notify(text);
    }
}
