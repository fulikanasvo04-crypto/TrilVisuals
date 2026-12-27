package dev.tril.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.tril.modules.Module;
import dev.tril.modules.Modules;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AbstractSkullBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public class ItemInHandMixin {
    private static final String TARGET = "submitArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V";

    /** ordinal 2 of the float arguments is the swing progress. */
    @ModifyVariable(method = TARGET, at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private float tril$push(float swing, AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand, float originalSwing,
                            ItemStack item, float equip, PoseStack pose, SubmitNodeCollector collector, int light) {
        pose.pushPose();
        // heads and spheres sit low in the hand, so lift them even when ViewModel is off
        boolean isSkull = item.getItem() instanceof BlockItem bi && bi.getBlock() instanceof AbstractSkullBlock;
        if (isSkull) pose.translate(0f, 0.2f, 0f);

        Module m = Modules.VIEW_MODEL;
        if (m != null && m.enabled) tril$viewModel(m, player, hand, pose);
        return tril$animate(swing, player, hand, item, pose);
    }

    private static void tril$viewModel(Module m, AbstractClientPlayer player, InteractionHand hand, PoseStack pose) {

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

    @Unique private static final long[] tril$started = new long[2];
    @Unique private static final float[] tril$previous = new float[2];

    /** Returns the swing value vanilla should use: 0 while our animation replaces it. */
    private static float tril$animate(float swing, AbstractClientPlayer player, InteractionHand hand, ItemStack item, PoseStack pose) {
        Module m = Modules.SWING;
        if (!m.enabled || item.isEmpty() || (m.get("sword").on() && !item.is(ItemTags.SWORDS))) return swing;

        // own timer, so Speed can make the animation both faster and slower than vanilla
        int i = hand.ordinal();
        long now = System.currentTimeMillis();
        if (swing > 0 && (tril$previous[i] == 0 || swing < tril$previous[i])) tril$started[i] = now;
        tril$previous[i] = swing;
        float t = (now - tril$started[i]) * m.get("speed").value / 300f;
        int mode = m.get("mode").index();
        boolean running = t < 1;
        boolean blocking = mode == 1 && hand == InteractionHand.MAIN_HAND;
        if (!running && !blocking) return 0;

        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        float side = arm == HumanoidArm.RIGHT ? 1 : -1;
        float power = m.get("power").value / 100f;
        float wave = running ? (float) Math.sin(Math.sqrt(t) * Math.PI) * power : 0;

        // rotate around the place where the item is held
        pose.translate(side * 0.56f, -0.52f, -0.72f);
        switch (mode) {
            case 1 -> {
                pose.mulPose(Axis.YP.rotationDegrees(side * 25));
                pose.mulPose(Axis.XP.rotationDegrees(-20 - 55 * wave));
                pose.mulPose(Axis.ZP.rotationDegrees(side * 20));
            }
            case 2 -> {
                pose.translate(-side * 0.2f * wave, 0, 0);
                pose.mulPose(Axis.YP.rotationDegrees(side * 70 * wave));
                pose.mulPose(Axis.ZP.rotationDegrees(side * 40 * wave));
            }
            case 3 -> {
                if (running) pose.mulPose(Axis.XP.rotationDegrees(-360 * t));
            }
            default -> {
                pose.translate(0, -0.08f * wave, -0.1f * wave);
                pose.mulPose(Axis.XP.rotationDegrees(-60 * wave));
                pose.mulPose(Axis.ZP.rotationDegrees(side * 15 * wave));
            }
        }
        pose.translate(-side * 0.56f, 0.52f, 0.72f);
        return 0;
    }

    @Inject(method = TARGET, at = @At("RETURN"))
    private void tril$pop(AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand, float swing,
                          ItemStack item, float equip, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        pose.popPose();
    }
}
