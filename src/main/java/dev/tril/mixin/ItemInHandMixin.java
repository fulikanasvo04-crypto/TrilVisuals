package dev.tril.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.tril.modules.Module;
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
public class ItemInHandMixin {
    private static final String TARGET = "submitArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V";

    @Inject(method = TARGET, at = @At("HEAD"))
    private void tril$push(AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand, float swing, ItemStack item,
                           float equip, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        pose.pushPose();
        Module m = Modules.VIEW_MODEL;
        if (!m.enabled) return;
        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        boolean right = arm == HumanoidArm.RIGHT;
        String side = right ? "r" : "l";
        pose.translate(m.get(side + "x").value, m.get(side + "y").value, m.get(side + "z").value);
        // scale around the resting position of the hand; scaling around the eye would look unchanged
        float px = right ? 0.56f : -0.56f, size = m.get("size").value / 100f;
        pose.translate(px, -0.52f, -0.72f);
        pose.scale(size, size, size);
        pose.translate(-px, 0.52f, 0.72f);
    }

    @Inject(method = TARGET, at = @At("RETURN"))
    private void tril$pop(AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand, float swing, ItemStack item,
                          float equip, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        pose.popPose();
    }
}
