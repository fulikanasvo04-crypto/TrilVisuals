package dev.tril.game;

import dev.tril.mixin.ContainerScreenAccessor;
import dev.tril.modules.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.lwjgl.glfw.GLFW;

/** Shift + drag and mouse wheel quick-move, both limited by the delay setting. */
public final class ItemScroller {
    private static long lastMove;
    private static int lastSlot = -1;

    public static void drag(Minecraft mc) {
        long window = mc.getWindow().handle();
        boolean held = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS
                && (GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS);
        if (!held || !(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            lastSlot = -1;
            return;
        }
        Slot slot = ((ContainerScreenAccessor) screen).tril$hoveredSlot();
        if (slot == null) return;
        if (lastSlot == -1) lastSlot = slot.index; // vanilla shift-click already moved the first one
        else if (slot.index != lastSlot && move(mc, screen, slot)) lastSlot = slot.index;
    }

    /** Returns true when the scroll was used. */
    public static boolean wheel(Minecraft mc, Screen current, double amount) {
        if (amount == 0 || !Modules.ITEM_SCROLLER.get("wheel").on() || !(current instanceof AbstractContainerScreen<?> screen)) return false;
        Slot slot = ((ContainerScreenAccessor) screen).tril$hoveredSlot();
        return slot != null && move(mc, screen, slot);
    }

    private static boolean move(Minecraft mc, AbstractContainerScreen<?> screen, Slot slot) {
        long now = System.currentTimeMillis();
        if (!Modules.ITEM_SCROLLER.enabled || mc.player == null || mc.gameMode == null || !slot.hasItem()
                || !screen.getMenu().getCarried().isEmpty() || now - lastMove < Modules.ITEM_SCROLLER.get("delay").index()) return false;
        lastMove = now;
        mc.gameMode.handleContainerInput(screen.getMenu().containerId, slot.index, 0, ContainerInput.QUICK_MOVE, mc.player);
        return true;
    }
}
