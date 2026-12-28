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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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

    // Default sphere placement: tune these to taste.
    @Unique private static final float SPHERE_SCALE = 0.55f, SPHERE_UP = 0.22f, SPHERE_INWARD = 0.04f,
            SPHERE_FORWARD = -0.04f, SPHERE_TILT = 12f, SPHERE_TURN = 45f;

    /** ordinal 2 of the float arguments is the swing progress. */
    @ModifyVariable(method = TARGET, at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private float tril$push(float swing, AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand, float originalSwing,
                            ItemStack item, float equip, PoseStack pose, SubmitNodeCollector collector, int light) {
        pose.pushPose();
        dev.tril.game.BetterMc.applyHandSway(pose, hand);
        Module m = Modules.VIEW_MODEL;
        if (m != null && m.enabled) tril$viewModel(m, player, hand, pose);

        // Spheres ignore the re-equip dip: servers refresh their NBT/cooldowns all the time.
        // Placement and size are applied later, to the item itself (tril$sphereStart).
        if (tril$sphereFix() && tril$isSkull(item)) pose.translate(0f, equip * 0.6f, 0f);
        return tril$animate(swing, player, hand, item, pose);
    }

    /** On by default, with or without the ViewModel module. */
    @Unique
    private static boolean tril$sphereFix() {
        return Modules.VIEW_MODEL.getBool("skullFix", true);
    }

    @Unique
    private static boolean tril$isSphere(ItemStack item, ItemDisplayContext context) {
        return (context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND || context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND)
                && tril$sphereFix() && tril$isSkull(item);
    }

    /**
     * Compact sphere in the lower corner. Applied after the vanilla equip and swing transforms,
     * so the swing keeps its vanilla path. First person only: inventory and third person are untouched.
     */
    @Inject(method = "renderItem", at = @At("HEAD"), require = 0)
    private void tril$sphereStart(LivingEntity entity, ItemStack item, ItemDisplayContext context, PoseStack pose,
                                  SubmitNodeCollector collector, int light, CallbackInfo ci) {
        if (!tril$isSphere(item, context)) return;
        float side = context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND ? 1 : -1;
        pose.pushPose();
        pose.translate(-side * SPHERE_INWARD, SPHERE_UP + Modules.VIEW_MODEL.getFloat("skullHeight", 0f), SPHERE_FORWARD);
        pose.mulPose(Axis.XP.rotationDegrees(SPHERE_TILT));
        pose.mulPose(Axis.YP.rotationDegrees(side * SPHERE_TURN));
        pose.scale(SPHERE_SCALE, SPHERE_SCALE, SPHERE_SCALE);
        pose.translate(0f, 0.25f, 0f); // a skull fills the lower half of its block: centre it
    }

    @Inject(method = "renderItem", at = @At("RETURN"), require = 0)
    private void tril$sphereEnd(LivingEntity entity, ItemStack item, ItemDisplayContext context, PoseStack pose,
                                SubmitNodeCollector collector, int light, CallbackInfo ci) {
        if (tril$isSphere(item, context)) pose.popPose();
    }

    @Unique
    private static boolean tril$isSkull(ItemStack item) {
        if (item.isEmpty()) return false;
        if (item.getItem() instanceof BlockItem bi && bi.getBlock() instanceof AbstractSkullBlock) return true;
        return item.is(Items.PLAYER_HEAD) || item.is(Items.SKELETON_SKULL) || item.is(Items.WITHER_SKELETON_SKULL)
                || item.is(Items.ZOMBIE_HEAD) || item.is(Items.CREEPER_HEAD) || item.is(Items.DRAGON_HEAD)
                || item.is(Items.PIGLIN_HEAD);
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

    /**
     * Returns the swing value vanilla should use: 0 while our animation replaces it.
     * Runs after the ViewModel transform, so the pivot follows its offset and size.
     */
    private static float tril$animate(float swing, AbstractClientPlayer player, InteractionHand hand, ItemStack item, PoseStack pose) {
        Module m = Modules.SWING;
        if (!m.enabled || item.isEmpty() || (m.get("sword").on() && !item.is(ItemTags.SWORDS))) return swing;
        // eating, blocking with a shield and drawing a bow keep their vanilla poses
        if (player.isUsingItem() && player.getUsedItemHand() == hand) return swing;

        // own timer, so Speed can make the animation both faster and slower than vanilla
        int i = hand.ordinal();
        long now = System.currentTimeMillis();
        float duration = 300f / m.get("speed").value;
        boolean newSwing = swing > 0 && (tril$previous[i] == 0 || swing < tril$previous[i]);
        // restarting a barely begun animation would make the item jump
        if (newSwing && now - tril$started[i] > duration * 0.7f) tril$started[i] = now;
        tril$previous[i] = swing;
        float t = Math.min(1, (now - tril$started[i]) / duration);

        int mode = m.get("mode").index();
        boolean blocking = mode == 1 && hand == InteractionHand.MAIN_HAND;
        if (t >= 1 && !blocking) return 0;

        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        float side = arm == HumanoidArm.RIGHT ? 1 : -1;
        float power = m.get("power").value / 100f;
        // Asymmetric ease: snappy strike, silky follow-through
        float curve = t < 0.35f ? (float) Math.sin((t / 0.35f) * (Math.PI * 0.5)) : (float) Math.cos(((t - 0.35f) / 0.65f) * (Math.PI * 0.5));
        float anim = curve * power;
        float smooth = t * t * (3f - 2f * t);
        float sine = (float) Math.sin(t * Math.PI) * power;

        // the handle of a held tool in view space
        float px = side * 0.62f, py = -0.66f, pz = -0.76f;
        pose.translate(px, py, pz);
        switch (mode) {
            case 1 -> { // BlockHit: crisp tilted guard + snappy slash bounce
                pose.translate(-side * 0.14f, 0.13f, -0.11f * anim);
                pose.mulPose(Axis.XP.rotationDegrees(-38f * anim));
                pose.mulPose(Axis.ZP.rotationDegrees(side * (52f + 10f * anim)));
                pose.mulPose(Axis.YP.rotationDegrees(side * -78f));
            }
            case 2 -> { // Swipe: dramatic sweeping arc with wrist twist
                pose.translate(-side * 0.28f * anim, 0.09f * anim, -0.12f * anim);
                pose.mulPose(Axis.YP.rotationDegrees(side * 88f * anim));
                pose.mulPose(Axis.XP.rotationDegrees(-72f * anim));
                pose.mulPose(Axis.ZP.rotationDegrees(side * -18f * anim));
            }
            case 3 -> { // Spin: clean 360° whip spin with gentle arc
                pose.translate(0f, 0.12f * sine, -0.32f * sine);
                if (t < 1f) pose.mulPose(Axis.XP.rotationDegrees(-360f * smooth));
            }
            case 4 -> { // Slash: sharp diagonal anime katana cut
                pose.translate(-side * 0.34f * anim, 0.18f * anim - 0.24f * smooth * power, -0.18f * anim);
                pose.mulPose(Axis.YP.rotationDegrees(side * (42f - 95f * smooth) * power));
                pose.mulPose(Axis.ZP.rotationDegrees(side * (-38f + 56f * anim)));
                pose.mulPose(Axis.XP.rotationDegrees(-62f * anim));
            }
            case 5 -> { // Glide: airy floating S-curve sweep
                float wave = (float) Math.sin(t * Math.PI * 2.0) * 0.5f * power;
                pose.translate(-side * 0.16f * sine, 0.08f * sine, -0.16f * sine);
                pose.mulPose(Axis.XP.rotationDegrees(-46f * sine));
                pose.mulPose(Axis.YP.rotationDegrees(side * 28f * wave));
                pose.mulPose(Axis.ZP.rotationDegrees(side * 24f * sine));
            }
            case 6 -> { // Fountain: rising crescent arc with graceful dip
                float arc = (float) Math.sin(Math.pow(t, 0.72) * Math.PI) * power;
                pose.translate(-side * 0.12f * arc, 0.20f * arc - 0.08f * smooth * power, -0.20f * arc);
                pose.mulPose(Axis.XP.rotationDegrees(-88f * arc));
                pose.mulPose(Axis.YP.rotationDegrees(side * 36f * arc));
                pose.mulPose(Axis.ZP.rotationDegrees(side * 16f * (1f - t) * sine));
            }
            default -> { // Smooth: buttery diagonal cleave with subtle roll
                pose.translate(-side * 0.08f * anim, -0.02f * anim, -0.10f * anim);
                pose.mulPose(Axis.XP.rotationDegrees(-58f * anim));
                pose.mulPose(Axis.YP.rotationDegrees(side * 18f * anim));
                pose.mulPose(Axis.ZP.rotationDegrees(side * 16f * anim));
            }
        }
        pose.translate(-px, -py, -pz);
        return 0;
    }

    @Inject(method = TARGET, at = @At("RETURN"))
    private void tril$pop(AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand, float swing,
                          ItemStack item, float equip, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        pose.popPose();
    }
}
