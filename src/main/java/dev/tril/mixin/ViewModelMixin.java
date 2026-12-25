package dev.tril.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.tril.modules.Modules;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class ViewModelMixin {

    @Inject(method = "submitArmWithItem", at = @At("HEAD"))
    private void tril$applyViewModel(
            AbstractClientPlayer player,
            float partialTicks,
            float pitch,
            InteractionHand hand,
            float swingProgress,
            ItemStack stack,
            float equipProgress,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            int light,
            CallbackInfo ci
    ) {
        if (!Modules.VIEW_MODEL.enabled) return;

        boolean mainHand = hand == InteractionHand.MAIN_HAND;
        boolean rightArm = mainHand
                ? player.getMainArm() == HumanoidArm.RIGHT
                : player.getMainArm() == HumanoidArm.LEFT;

        float tx = rightArm ? Modules.VIEW_MODEL.getFloat("rx", 0f) : Modules.VIEW_MODEL.getFloat("lx", 0f);
        float ty = rightArm ? Modules.VIEW_MODEL.getFloat("ry", 0f) : Modules.VIEW_MODEL.getFloat("ly", 0f);
        float tz = rightArm ? Modules.VIEW_MODEL.getFloat("rz", 0f) : Modules.VIEW_MODEL.getFloat("lz", 0f);
        float scale = Modules.VIEW_MODEL.getFloat("scale", 100f) / 100f;

        poseStack.translate(tx, ty, tz);
        poseStack.scale(scale, scale, scale);
    }
}
