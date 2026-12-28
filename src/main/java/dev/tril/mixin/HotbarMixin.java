package dev.tril.mixin;

import dev.tril.game.BetterMc;
import dev.tril.modules.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(Gui.class)
public class HotbarMixin {
    @ModifyArg(
            method = "extractItemHotbar",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V",
                    ordinal = 1),
            index = 2,
            require = 0
    )
    private int tril$smoothSlotX(int originalX) {
        if (!Modules.BETTER_MC.enabled || !Modules.BETTER_MC.getBool("hotbar", true)) return originalX;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return originalX;
        int selected = mc.player.getInventory().getSelectedSlot();
        float anim = BetterMc.smoothSlot(selected);
        return Math.round(originalX + (anim - selected) * 20f);
    }
}
