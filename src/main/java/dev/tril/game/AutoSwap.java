package dev.tril.game;

import dev.tril.modules.Module;
import dev.tril.modules.Modules;
import dev.tril.ui.Hud;
import dev.tril.ui.Text;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;
import java.util.function.Predicate;

/**
 * One swap per key press, one action per step, driven by client ticks.
 * Hotbar:    SELECT -> SWAP -> RESTORE -> CONFIRM
 * Inventory: STOP -> SWAP -> RESUME -> CONFIRM
 */
public final class AutoSwap {
    private enum State { IDLE, STOP, SELECT, SWAP, RESTORE, RESUME, CONFIRM }

    private enum Kind { SPHERE, TALISMAN, TOTEM, APPLE }

    private static final Kind[] FIRST = {Kind.SPHERE, Kind.TALISMAN, Kind.TOTEM, Kind.APPLE};
    private static final Kind[] SECOND = {Kind.TOTEM, Kind.TALISMAN, Kind.SPHERE, Kind.APPLE};
    private static final int OFFHAND_BUTTON = 40, CONFIRM_TICKS = 20;

    private static State state = State.IDLE;
    private static Kind wanted;
    private static String itemName;
    private static int slot, previousSlot, wait, confirmLeft, cooldown;
    private static boolean keyWasDown, requested, stopping, moved;

    /** Polled every frame so a tap shorter than one tick is not lost. Only the press edge counts. */
    public static void poll(Minecraft mc) {
        int key = Modules.AUTO_SWAP.get("bind").index();
        boolean down = key != 0 && GLFW.glfwGetKey(mc.getWindow().handle(), key) == GLFW.GLFW_PRESS;
        if (down && !keyWasDown && Modules.AUTO_SWAP.enabled && mc.player != null && mc.gui.screen() == null
                && state == State.IDLE && cooldown == 0) requested = true;
        keyWasDown = down;
    }

    static void tick(Minecraft mc) {
        if (mc.player == null || mc.gameMode == null) {
            state = State.IDLE;
            requested = false;
            return;
        }
        if (cooldown > 0) cooldown--;
        if (requested) {
            requested = false;
            start(mc);
        }
        if (state == State.IDLE) return;
        if (state != State.CONFIRM && (mc.gui.screen() != null || !mc.player.isAlive()
                || mc.player.containerMenu != mc.player.inventoryMenu)) {
            abort(mc);
            return;
        }
        // a held key repeats and would press movement again, so release on every tick while stopping
        if (stopping) release(mc);
        if (wait > 0) {
            wait--;
            return;
        }
        switch (state) {
            case STOP -> state = State.SWAP;
            case SELECT -> {
                previousSlot = mc.player.getInventory().getSelectedSlot();
                mc.player.getInventory().setSelectedSlot(slot); // the game syncs the slot on its next tick
                moved = true;
                advance(State.SWAP);
            }
            case SWAP -> {
                if (!matches(mc.player.getInventory().getItem(slot), wanted)) {
                    abort(mc);
                    return;
                }
                if (slot < 9) {
                    mc.player.connection.send(new ServerboundPlayerActionPacket(
                            ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ZERO, Direction.DOWN));
                    advance(State.RESTORE);
                } else {
                    // inventory indices 9..35 equal their slot ids in the player menu
                    mc.gameMode.handleContainerInput(mc.player.inventoryMenu.containerId, slot, OFFHAND_BUTTON, ContainerInput.SWAP, mc.player);
                    advance(State.RESUME);
                }
            }
            case RESTORE -> {
                restoreSlot(mc);
                confirm();
            }
            case RESUME -> {
                resume(mc);
                confirm();
            }
            case CONFIRM -> {
                if (matches(mc.player.getOffhandItem(), wanted)) {
                    say("AutoSwap: " + itemName);
                    finish();
                } else if (--confirmLeft <= 0) {
                    say(Text.t("AutoSwap: сервер не подтвердил свап", "AutoSwap: swap not confirmed"));
                    finish();
                }
            }
            case IDLE -> { }
        }
    }

    private static void start(Minecraft mc) {
        if (mc.gui.screen() != null || mc.player.containerMenu != mc.player.inventoryMenu
                || !mc.player.inventoryMenu.getCarried().isEmpty()) return;
        Module m = Modules.AUTO_SWAP;
        Kind first = FIRST[m.get("first").index()], second = SECOND[m.get("second").index()];
        ItemStack offhand = mc.player.getOffhandItem();
        wanted = matches(offhand, first) ? second : first;
        if (matches(offhand, wanted)) return;

        slot = find(mc, m.get("hotbar").on() ? 9 : 36);
        if (slot == -1) {
            say(Text.t("AutoSwap: предмет не найден", "AutoSwap: item not found"));
            cooldown = 4;
            return;
        }
        itemName = mc.player.getInventory().getItem(slot).getHoverName().getString();
        if (slot < 9) {
            state = State.SELECT;
            wait = 0;
        } else {
            state = State.STOP;
            stopping = m.get("stop").on();
            if (stopping) release(mc);
            wait = stopping ? Math.clamp(delayTicks(), 1, 2) : 0;
        }
    }

    /** Hotbar first (0-8), then the main inventory (9-35). A plain totem beats one named as a talisman. */
    private static int find(Minecraft mc, int limit) {
        Predicate<ItemStack> exact = stack -> matches(stack, wanted);
        int found = search(mc, limit, exact);
        if (found == -1 && wanted == Kind.TOTEM) found = search(mc, limit, stack -> stack.is(Items.TOTEM_OF_UNDYING));
        return found;
    }

    private static int search(Minecraft mc, int limit, Predicate<ItemStack> test) {
        for (int i = 0; i < limit; i++)
            if (test.test(mc.player.getInventory().getItem(i))) return i;
        return -1;
    }

    private static boolean matches(ItemStack stack, Kind kind) {
        if (stack.isEmpty()) return false;
        String name = stack.getHoverName().getString().toLowerCase(Locale.ROOT);
        boolean talisman = name.contains("талисман") || name.contains("talisman");
        return switch (kind) {
            case SPHERE -> !talisman && (stack.is(Items.PLAYER_HEAD) || name.contains("сфера") || name.contains("шар") || name.contains("orb"));
            case TALISMAN -> talisman;
            // a talisman-named totem is accepted only through the fallback in find()
            case TOTEM -> !talisman && stack.is(Items.TOTEM_OF_UNDYING);
            case APPLE -> stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE);
        };
    }

    private static int delayTicks() {
        return Math.max(1, Math.round(Modules.AUTO_SWAP.get("delay").value / 50f));
    }

    private static void advance(State next) {
        state = next;
        wait = delayTicks() - 1;
    }

    private static void confirm() {
        state = State.CONFIRM;
        confirmLeft = CONFIRM_TICKS;
    }

    private static void release(Minecraft mc) {
        var o = mc.options;
        for (KeyMapping key : new KeyMapping[]{o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump, o.keySprint}) key.setDown(false);
        mc.player.setSprinting(false);
    }

    private static void resume(Minecraft mc) {
        if (stopping && mc.gui.screen() == null) KeyMapping.setAll(); // re-read the keys that are physically held
        stopping = false;
    }

    private static void restoreSlot(Minecraft mc) {
        // leave the slot alone if the player has scrolled away in the meantime
        if (moved && mc.player.getInventory().getSelectedSlot() == slot) mc.player.getInventory().setSelectedSlot(previousSlot);
        moved = false;
    }

    private static void abort(Minecraft mc) {
        restoreSlot(mc);
        resume(mc);
        finish();
    }

    private static void finish() {
        state = State.IDLE;
        moved = stopping = false;
        cooldown = 4;
    }

    private static void say(String text) {
        if (Modules.AUTO_SWAP.get("notify").on()) Hud.notify(text);
    }
}
