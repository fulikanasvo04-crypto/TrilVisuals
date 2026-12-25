package dev.tril.mixin;

import dev.tril.modules.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
public abstract class ItemScrollerMixin<T extends AbstractContainerMenu> {

    @Shadow @Final protected T menu;
    @Shadow protected Slot hoveredSlot;
    @Unique private long tril$lastScrollMs;

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void tril$onScrollMove(double mouseX, double mouseY, double scrollX, double scrollY, CallbackInfoReturnable<Boolean> cir) {
        if (!Modules.ITEM_SCROLLER.enabled || !Modules.ITEM_SCROLLER.getBool("wheel", true)) return;
        if (hoveredSlot == null || !hoveredSlot.hasItem()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameMode == null) return;

        long win = mc.getWindow().handle();
        boolean shift = GLFW.glfwGetKey(win, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(win, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
        if (!shift) return;

        long now = System.currentTimeMillis();
        long delay = (long) Modules.ITEM_SCROLLER.getFloat("delay", 60f);
        if (now - tril$lastScrollMs < delay) {
            cir.setReturnValue(true);
            return;
        }
        tril$lastScrollMs = now;

        mc.gameMode.handleInventoryMouseClick(
                menu.containerId,
                hoveredSlot.index,
                0,
                ContainerInput.QUICK_MOVE,
                mc.player
        );
        cir.setReturnValue(true);
    }
}
