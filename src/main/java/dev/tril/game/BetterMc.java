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
    private static final Spring camYaw = new Spring(0f);
    private static final Spring camPitch = new Spring(0f);
    private static float lastYaw, lastPitch;
    private static boolean handInit, camInit;
    private static long lastScreenNs, lastHotbarNs, lastHandNs, lastCamYawNs, lastCamPitchNs;
    private static Object lastScreen;

    private BetterMc() {}

    private static float stepDt(long prevNs, long nowNs) {
        if (prevNs == 0) return 0.016f;
        return Math.clamp((nowNs - prevNs) / 1.0e9f, 0.0001f, 0.05f);
    }

    private static float wrapDelta(float d) {
        while (d > 180f) d -= 360f;
        while (d < -180f) d += 360f;
        return d;
    }

    public static void tickScreen(Object current) {
        if (current != lastScreen) {
            lastScreen = current;
            if (current != null && Modules.BETTER_MC.enabled && Modules.BETTER_MC.getBool("screens", true)) {
                screenScale.value = 0.88f;
                screenScale.target = 1f;
                lastScreenNs = System.nanoTime();
            }
        }
    }

    public static float screenScaleValue() {
        if (!Modules.BETTER_MC.enabled || !Modules.BETTER_MC.getBool("screens", true)) {
            screenScale.value = screenScale.target = 1f;
            return 1f;
        }
        long now = System.nanoTime();
        float dt = stepDt(lastScreenNs, now);
        lastScreenNs = now;
        return screenScale.update(dt, Modules.BETTER_MC.getFloat("speed", 14f));
    }

    public static float smoothSlot(int target) {
        long now = System.nanoTime();
        float dt = stepDt(lastHotbarNs, now);
        lastHotbarNs = now;
        if (!Modules.BETTER_MC.enabled || !Modules.BETTER_MC.getBool("hotbar", true)) {
            hotbarSlot.value = hotbarSlot.target = target;
            return target;
        }
        hotbarSlot.target = target;
        return hotbarSlot.update(dt, Modules.BETTER_MC.getFloat("speed", 14f) * 1.4f);
    }

    public static void applyHandSway(PoseStack pose, InteractionHand hand) {
        if (!Modules.BETTER_MC.enabled || !Modules.BETTER_MC.getBool("hands", true)) {
            handInit = false;
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        long now = System.nanoTime();
        float dt = stepDt(lastHandNs, now);
        lastHandNs = now;

        float curYaw = mc.player.getYRot();
        float curPitch = mc.player.getXRot();
        if (!handInit) {
            lastYaw = curYaw;
            lastPitch = curPitch;
            handInit = true;
        }
        float dy = wrapDelta(curYaw - lastYaw);
        float dp = curPitch - lastPitch;
        lastYaw = curYaw;
        lastPitch = curPitch;

        float power = Modules.BETTER_MC.getFloat("sway", 100f) / 100f;
        swayYaw.target = Math.clamp(dy * 0.48f * power, -7f, 7f);
        swayPitch.target = Math.clamp(dp * 0.48f * power, -6f, 6f);
        float speed = Modules.BETTER_MC.getFloat("speed", 14f);
        float sy = swayYaw.update(dt, speed * 0.72f);
        float sp = swayPitch.update(dt, speed * 0.72f);
        float side = hand == InteractionHand.MAIN_HAND ? 1f : -1f;
        pose.mulPose(Axis.YP.rotationDegrees(sy * 0.65f * side));
        pose.mulPose(Axis.XP.rotationDegrees(sp * 0.65f));
    }

    public static float smoothCameraYaw(float targetYaw) {
        if (!Modules.BETTER_MC.enabled || !Modules.BETTER_MC.getBool("camera", true)) {
            camInit = false;
            return targetYaw;
        }
        long now = System.nanoTime();
        float dt = stepDt(lastCamYawNs, now);
        lastCamYawNs = now;
        if (!camInit) {
            camYaw.value = camYaw.target = targetYaw;
            camInit = true;
            return targetYaw;
        }
        // Unwrap target relative to current spring value to avoid 360-degree spins
        float delta = wrapDelta(targetYaw - camYaw.value);
        camYaw.target = camYaw.value + delta;
        float speed = Math.clamp(Modules.BETTER_MC.getFloat("speed", 14f) * 1.45f, 8f, 38f);
        return camYaw.update(dt, speed);
    }

    public static float smoothCameraPitch(float targetPitch) {
        if (!Modules.BETTER_MC.enabled || !Modules.BETTER_MC.getBool("camera", true)) {
            lastCamPitchNs = 0;
            return targetPitch;
        }
        long now = System.nanoTime();
        float dt = stepDt(lastCamPitchNs, now);
        lastCamPitchNs = now;
        camPitch.target = Math.clamp(targetPitch, -90f, 90f);
        if (Math.abs(camPitch.value - camPitch.target) > 45f) {
            camPitch.value = camPitch.target;
            return camPitch.target;
        }
        float speed = Math.clamp(Modules.BETTER_MC.getFloat("speed", 14f) * 1.45f, 8f, 38f);
        return Math.clamp(camPitch.update(dt, speed), -90f, 90f);
    }
}
