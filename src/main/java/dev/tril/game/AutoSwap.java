package dev.tril.game;

import dev.tril.modules.Modules;
import dev.tril.ui.Hud;
import dev.tril.ui.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Fast offhand item swap (totem, shield, player head/orb, golden apple). */
public final class AutoSwap {
    private static final int OFFHAND = 45;
    private static boolean wasDown, requested;
    private static int step = -1, source, wait;
    private static Item targetItem;

    private AutoSwap() {}

    public static void poll(Minecraft mc) {
        boolean down = Keys.down(mc, Modules.AUTO_SWAP.get("bind").index());
        if (down && !wasDown && Modules.AUTO_SWAP.enabled && mc.player != null && mc.gui.screen() == null) {
            requested = true;
        }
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
            if (step < 0) start(mc);
        }
        if (step < 0 || wait-- > 0) return;

        if (step == 0) click(mc, source, 0, ContainerInput.PICKUP);
        else if (step == 1) click(mc, OFFHAND, 0, ContainerInput.PICKUP);
        else click(mc, source, 0, ContainerInput.PICKUP);

        if (++step == 3) {
            mc.player.connection.send(new ServerboundContainerClosePacket(mc.player.inventoryMenu.containerId));
            step = -1;
            if (Modules.AUTO_SWAP.getBool("notify", true)) {
                Hud.notify(Text.t("Свап: ", "Swapped: ") + new ItemStack(targetItem).getHoverName().getString());
            }
        } else {
            wait = Math.max(1, Math.round(Modules.AUTO_SWAP.getFloat("delay", 50f) / 50f)) - 1;
        }
    }

    private static void start(Minecraft mc) {
        if (mc.gui.screen() != null || !mc.player.inventoryMenu.getCarried().isEmpty()) return;
        Item a = resolve(Modules.AUTO_SWAP.getInt("item1", 0));
        Item b = resolve(Modules.AUTO_SWAP.getInt("item2", 3));
        Item off = mc.player.getOffhandItem().getItem();
        targetItem = (off == a) ? b : a;

        int found = -1;
        for (int i = 0; i < 36; i++) {
            ItemStack st = mc.player.getInventory().getItem(i);
            if (!st.isEmpty() && st.getItem() == targetItem) {
                found = i;
                break;
            }
        }
        if (found < 0) {
            if (Modules.AUTO_SWAP.getBool("notify", true)) {
                Hud.notify(Text.t("Предмет не найден", "Item not found"));
            }
            return;
        }
        source = found < 9 ? 36 + found : found;
        step = 0;
        wait = 0;
    }

    private static Item resolve(int index) {
        return switch (index) {
            case 1 -> Items.SHIELD;
            case 2 -> Items.PLAYER_HEAD;
            case 3 -> Items.GOLDEN_APPLE;
            default -> Items.TOTEM_OF_UNDYING;
        };
    }

    private static void click(Minecraft mc, int slot, int button, ContainerInput input) {
        mc.gameMode.handleContainerInput(mc.player.inventoryMenu.containerId, slot, button, input, mc.player);
    }
}
