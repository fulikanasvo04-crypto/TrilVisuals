package dev.tril.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.tril.modules.Module;
import dev.tril.modules.Modules;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AbstractSkullBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public class ItemInHandMixin {
    private static final String TARGET = "submitArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V";

    @Inject(method = TARGET, at = @At("HEAD"))
    private void tril$push(AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand, float swing,
                           ItemStack item, float equip, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        pose.pushPose();
        // heads and spheres sit low in the hand, so lift them even when ViewModel is off
        boolean isSkull = item.getItem() instanceof BlockItem bi && bi.getBlock() instanceof AbstractSkullBlock;
        if (isSkull) pose.translate(0f, 0.2f, 0f);

        Module m = Modules.VIEW_MODEL;
        if (m == null || !m.enabled) return;

        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        boolean right = arm == HumanoidArm.RIGHT;
        String side = right ? "r" : "l";

        float x = (float) m.get(side + "x").value;
        float y = (float) m.get(side + "y").value;
        float z = (float) m.get(side + "z").value;

        pose.translate(x, y, z);

        float px = right ? 0.56f : -0.56f;
        float py = -0.52f;
        float pz = -0.72f;
        float size = (float) m.get("size").value / 100f;

        pose.translate(px, py, pz);
        pose.scale(size, size, size);
        pose.translate(-px, -py, -pz);
    }

    @Inject(method = TARGET, at = @At("RETURN"))
    private void tril$pop(AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand, float swing,
                          ItemStack item, float equip, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        pose.popPose();
    }
}
