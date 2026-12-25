package dev.tril.game;

import dev.tril.modules.Modules;
import dev.tril.ui.Hud;
import dev.tril.ui.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

public final class AutoSwap {
    private static int ticksLeft = 0;
    private static Runnable finishTask = null;

    public static boolean isBusy() {
        return ticksLeft > 0;
    }

    public static void reset() {
        ticksLeft = 0;
        finishTask = null;
    }

    public static void tick(Minecraft mc) {
        if (ticksLeft > 0) {
            ticksLeft--;
            if (ticksLeft == 0 && finishTask != null) {
                Runnable task = finishTask;
                finishTask = null;
                task.run();
            }
        }
    }

    private static boolean matches(ItemStack stack, int type) {
        if (stack.isEmpty()) return false;
        String name = stack.getHoverName().getString().toLowerCase(Locale.ROOT);
        return switch (type) {
            case 0 -> stack.is(Items.PLAYER_HEAD) || name.contains("сфера") || name.contains("шар") || name.contains("orb") || name.contains("sphere");
            case 1 -> name.contains("талисман") || name.contains("talisman");
            case 2 -> stack.is(Items.TOTEM_OF_UNDYING) && !name.contains("талисман") && !name.contains("talisman");
            case 3 -> stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE);
            default -> false;
        };
    }

    private static String label(int type) {
        return switch (type) {
            case 0 -> Text.t("Сфера", "Orb");
            case 1 -> Text.t("Талисман", "Talisman");
            case 2 -> Text.t("Тотем", "Totem");
            case 3 -> Text.t("Яблоко", "GApple");
            default -> "";
        };
    }

    public static void trigger(Minecraft mc) {
        int item1 = Modules.AUTO_SWAP.getInt("item1", 0);
        int item2 = Modules.AUTO_SWAP.getInt("item2", 2);
        ItemStack offhand = mc.player.getOffhandItem();

        int targetType = matches(offhand, item1) ? item2 : item1;
        if (matches(offhand, targetType)) return;

        var inv = mc.player.getInventory();
        int foundSlot = -1;

        for (int i = 0; i < 9; i++) {
            if (matches(inv.getItem(i), targetType)) {
                foundSlot = i;
                break;
            }
        }

        boolean hotbarOnly = Modules.AUTO_SWAP.getBool("hotbar", false);
        if (foundSlot == -1 && !hotbarOnly) {
            for (int i = 9; i < 36; i++) {
                if (matches(inv.getItem(i), targetType)) {
                    foundSlot = i;
                    break;
                }
            }
        }

        if (foundSlot == -1) {
            if (Modules.AUTO_SWAP.getBool("notify", true)) {
                Hud.notify(Text.t("Не найдено: ", "Not found: ") + label(targetType));
            }
            return;
        }

        float baseDelayMs = Modules.AUTO_SWAP.getFloat("delay", 75f);
        int jitterMs = ThreadLocalRandom.current().nextInt(-15, 16);
        int delayTicks = Math.max(1, Math.round((baseDelayMs + jitterMs) / 50f));
        String foundName = inv.getItem(foundSlot).getHoverName().getString();

        if (foundSlot < 9) {
            int prevSlot = inv.getSelectedSlot();
            inv.setSelectedSlot(foundSlot);
            mc.player.connection.send(new ServerboundPlayerActionPacket(
                    ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND,
                    BlockPos.ZERO,
                    Direction.DOWN
            ));
            ticksLeft = delayTicks;
            finishTask = () -> {
                if (mc.player != null) mc.player.getInventory().setSelectedSlot(prevSlot);
                if (Modules.AUTO_SWAP.getBool("notify", true)) Hud.notify("Swap -> " + foundName);
            };
        } else {
            boolean stopMove = Modules.AUTO_SWAP.getBool("stop", true);
            boolean wasUp = mc.options.keyUp.isDown();
            boolean wasDown = mc.options.keyDown.isDown();
            boolean wasLeft = mc.options.keyLeft.isDown();
            boolean wasRight = mc.options.keyRight.isDown();
            boolean wasSprint = mc.options.keySprint.isDown();

            if (stopMove) {
                mc.options.keyUp.setDown(false);
                mc.options.keyDown.setDown(false);
                mc.options.keyLeft.setDown(false);
                mc.options.keyRight.setDown(false);
                mc.options.keySprint.setDown(false);
            }

            final int slotToSwap = foundSlot;
            ticksLeft = delayTicks;
            finishTask = () -> {
                if (mc.player != null && mc.gameMode != null) {
                    mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, slotToSwap, 40, ClickType.SWAP, mc.player);
                    if (Modules.AUTO_SWAP.getBool("notify", true)) Hud.notify("Swap -> " + foundName);
                }
                if (stopMove) {
                    long win = mc.getWindow().handle();
                    mc.options.keyUp.setDown(wasUp && GLFW.glfwGetKey(win, mc.options.keyUp.getDefaultKey().getValue()) == GLFW.GLFW_PRESS);
                    mc.options.keyDown.setDown(wasDown && GLFW.glfwGetKey(win, mc.options.keyDown.getDefaultKey().getValue()) == GLFW.GLFW_PRESS);
                    mc.options.keyLeft.setDown(wasLeft && GLFW.glfwGetKey(win, mc.options.keyLeft.getDefaultKey().getValue()) == GLFW.GLFW_PRESS);
                    mc.options.keyRight.setDown(wasRight && GLFW.glfwGetKey(win, mc.options.keyRight.getDefaultKey().getValue()) == GLFW.GLFW_PRESS);
                    mc.options.keySprint.setDown(wasSprint);
                }
            };
        }
    }
}
