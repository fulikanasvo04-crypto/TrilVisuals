package dev.tril.game;

import dev.tril.modules.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Locale;
import java.util.Set;

/** Automatically loots resources from open farm chests with a configurable delay. */
final class ChestFarm {
    private static final Set<Item> JUNK = Set.of(
            Items.COBBLESTONE, Items.DIRT, Items.ROTTEN_FLESH, Items.POISONOUS_POTATO,
            Items.WHEAT_SEEDS, Items.GRAVEL, Items.ANDESITE, Items.DIORITE, Items.GRANITE
    );
    private static long lastMove;

    private ChestFarm() {}

    static void tick(Minecraft mc) {
        if (!Modules.CHEST_FARM.enabled || mc.player == null || mc.gameMode == null) return;
        if (!(mc.gui.screen() instanceof ContainerScreen screen)) return;

        long now = System.currentTimeMillis();
        long delay = (long) Modules.CHEST_FARM.getFloat("delay", 70f);
        if (now - lastMove < delay) return;

        var menu = screen.getMenu();
        int chestSlots = menu.getRowCount() * 9;
        String filterRaw = Modules.CHEST_FARM.getText("filter", "").trim().toLowerCase(Locale.ROOT);
        String[] filters = filterRaw.isEmpty() ? null : filterRaw.split(",");
        boolean skipJunk = Modules.CHEST_FARM.getBool("skipJunk", true);

        for (int i = 0; i < chestSlots; i++) {
            Slot slot = menu.getSlot(i);
            if (!slot.hasItem()) continue;
            ItemStack st = slot.getItem();
            if (skipJunk && JUNK.contains(st.getItem())) continue;
            if (filters != null && !matches(st, filters)) continue;
            if (!hasRoom(mc, st)) continue;

            mc.gameMode.handleContainerInput(menu.containerId, slot.index, 0, ContainerInput.QUICK_MOVE, mc.player);
            lastMove = now;
            return;
        }

        if (Modules.CHEST_FARM.getBool("autoClose", false)) {
            mc.player.closeContainer();
        }
    }

    private static boolean hasRoom(Minecraft mc, ItemStack incoming) {
        var inv = mc.player.getInventory();
        for (int i = 0; i < 36; i++) {
            ItemStack cur = inv.getItem(i);
            if (cur.isEmpty()) return true;
            if (ItemStack.isSameItemSameComponents(cur, incoming) && cur.getCount() < cur.getMaxStackSize()) {
                return true;
            }
        }
        return false;
    }

    private static boolean matches(ItemStack st, String[] filters) {
        String name = st.getHoverName().getString().toLowerCase(Locale.ROOT);
        String id = st.getItem().toString().toLowerCase(Locale.ROOT);
        for (String raw : filters) {
            String f = raw.trim();
            if (!f.isEmpty() && (name.contains(f) || id.contains(f))) return true;
        }
        return false;
    }
}
