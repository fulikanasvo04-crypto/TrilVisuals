package dev.tril.game;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.tril.modules.Modules;
import dev.tril.render.Spring;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;

/** Smooth screen scaling, hotbar slot sliding, hand inertia and camera smoothing hooks. */
public final class BetterMc {
    public static final Spring screenScale = new Spring(1f);
    public static final Spring hotbarSlot = new Spring(0f);
    private static final Spring swayYaw = new Spring(0f);
    private static final Spring swayPitch = new Spring(0f);
    private static float lastYaw, lastPitch;
    private static long lastNs;
    private static Object lastScreen;

    private BetterMc() {}

    private static float dt() {
        long now = System.nanoTime();
        float dt = lastNs == 0 ? 0.016f : Math.min((now - lastNs) / 1.0e9f, 0.05f);
        lastNs = now;
        return dt;
    }

    public static void tickScreen(Object current) {
        if (current != lastScreen) {
            lastScreen = current;
            if (current != null && Modules.BETTER_MC.enabled && Modules.BETTER_MC.getBool("screens", true)) {
                screenScale.value = 0.88f;
                screenScale.target = 1f;
            }
        }
    }

    public static float screenScaleValue() {
        if (!Modules.BETTER_MC.enabled || !Modules.BETTER_MC.getBool("screens", true)) return 1f;
        return screenScale.update(dt(), Modules.BETTER_MC.getFloat("speed", 14f));
    }

    public static float smoothSlot(int target) {
        if (!Modules.BETTER_MC.enabled || !Modules.BETTER_MC.getBool("hotbar", true)) {
            hotbarSlot.value = hotbarSlot.target = target;
            return target;
        }
        hotbarSlot.target = target;
        return hotbarSlot.update(dt(), Modules.BETTER_MC.getFloat("speed", 14f) * 1.4f);
    }

    public static void applyHandSway(PoseStack pose, InteractionHand hand) {
        if (!Modules.BETTER_MC.enabled || !Modules.BETTER_MC.getBool("hands", true)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        float dt = dt();
        float dy = mc.player.getYRot() - lastYaw;
        float dp = mc.player.getXRot() - lastPitch;
        lastYaw = mc.player.getYRot();
        lastPitch = mc.player.getXRot();

        float power = Modules.BETTER_MC.getFloat("sway", 100f) / 100f;
        swayYaw.target = Math.clamp(dy * 0.45f * power, -6f, 6f);
        swayPitch.target = Math.clamp(dp * 0.45f * power, -5f, 5f);
        float speed = Modules.BETTER_MC.getFloat("speed", 14f);
        float sy = swayYaw.update(dt, speed * 0.7f);
        float sp = swayPitch.update(dt, speed * 0.7f);
        float side = hand == InteractionHand.MAIN_HAND ? 1f : -1f;
        pose.mulPose(Axis.YP.rotationDegrees(sy * 0.65f * side));
        pose.mulPose(Axis.XP.rotationDegrees(sp * 0.65f));
    }
}
