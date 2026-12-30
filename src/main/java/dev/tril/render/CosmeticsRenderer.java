package dev.tril.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.tril.config.Config;
import dev.tril.modules.Modules;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;

/** Places the cosmetics of CosmeticsModel on players in the world, following swim and elytra poses. */
public final class CosmeticsRenderer {
    private static float run;
    private static double flapPhase;
    private static long last;
    private static final ArrayDeque<Vec3> orbTrail = new ArrayDeque<>();
    private static Vec3 orbSmooth;

    public static void submit(LevelRenderContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        var m = Modules.COSMETICS;
        if (!m.enabled || p == null || mc.level == null) {
            orbTrail.clear();
            orbSmooth = null;
            return;
        }

        long now = System.nanoTime();
        float dt = Math.clamp((now - last) / 1.0e9f, 0.001f, 0.1f);
        last = now;
        double time = (System.currentTimeMillis() % 1_000_000) / 1000.0 * m.getFloat("speed", 100f) / 100f;
        float speed = (float) p.getDeltaMovement().horizontalDistance();
        float vertical = (float) p.getDeltaMovement().y;
        float target = Math.clamp(speed * 3.5f + (p.onGround() ? 0 : Math.abs(vertical) * 0.8f), 0f, 1f);
        run += (target - run) * Math.min(1f, dt * 6f);
        boolean flying = p.getAbilities().flying || p.isFallFlying();
        flapPhase += dt * (flying ? 9.0 : 2.0 + run * 6.0) * m.getFloat("speed", 100f) / 100f;

        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 cam = ctx.levelState().cameraRenderState.pos;
        boolean firstPerson = mc.options.getCameraType().isFirstPerson();
        float size = m.getFloat("size", 100f) / 100f;
        boolean showSelf = !(firstPerson && !m.getBool("first", false)) && !p.isInvisible() && !p.isSpectator() && !p.isSleeping();

        PoseStack stack = ctx.poseStack();
        ctx.submitNodeCollector().submitCustomGeometry(stack, RenderTypes.debugFilledBox(), (pose, vc) -> {
            if (showSelf) {
                Vec3 worldPos = p.getPosition(pt);
                Vec3 rel = worldPos.subtract(cam);
                float yaw = p.yBodyRotO + Mth.wrapDegrees(p.yBodyRot - p.yBodyRotO) * pt;
                float swimAmount = p.getSwimAmount(pt);
                boolean glide = p.isFallFlying();
                boolean swimPose = p.isSwimming() || p.isVisuallySwimming() || swimAmount > 0.05f;

                double bodyTilt = 0, pivotY = 0;
                if (glide) {
                    bodyTilt = Math.toRadians(Math.clamp(90f + p.getXRot(pt), 10f, 130f));
                    pivotY = p.getBbHeight() * 0.55;
                } else if (swimPose) {
                    double swimFactor = Math.max(swimAmount, p.isVisuallySwimming() ? 1.0 : 0.0);
                    bodyTilt = Math.toRadians((90f + p.getXRot(pt) * 0.45f) * swimFactor);
                    pivotY = Math.max(0.24, p.getBbHeight() * 0.5);
                }

                float eyeH = p.getEyeHeight();
                float headTop = glide || swimPose ? 1.72f : eyeH + 0.28f;
                float hatY = glide || swimPose ? 1.62f : eyeH + 0.16f;
                float torsoY = glide || swimPose ? 1.32f : Math.min(1.42f, eyeH - 0.18f);
                float drop = p.isCrouching() && !glide && !swimPose ? 0.08f : 0f;

                Body b = new Body(vc, pose, rel, Math.toRadians(yaw), bodyTilt, pivotY);

                CosmeticsModel.draw(b, time, headTop, hatY, torsoY, drop, run, (float) flapPhase, flying);
                if (m.getInt("acc", 1) == 4) orbPet(vc, pose, cam, worldPos, yaw, eyeH, time, dt, size);
            }

            if (m.getInt("head", 2) == 1 && Modules.FRIENDS.enabled) {
                for (Player other : mc.level.players()) {
                    if (other == p || other.isInvisible() || other.isSpectator() || other.isSleeping()) continue;
                    if (!Config.data.friends.contains(other.getName().getString())) continue;
                    if (p.distanceTo(other) > 48 || !p.hasLineOfSight(other)) continue;
                    Vec3 rel = other.getPosition(pt).subtract(cam);
                    float yaw = other.yBodyRotO + Mth.wrapDegrees(other.yBodyRot - other.yBodyRotO) * pt;
                    float swimAmt = other.getSwimAmount(pt);
                    boolean otherGlide = other.isFallFlying();
                    boolean otherSwim = other.isSwimming() || other.isVisuallySwimming() || swimAmt > 0.05f;
                    double tilt = otherGlide ? Math.toRadians(Math.clamp(90f + other.getXRot(pt), 10f, 130f))
                            : otherSwim ? Math.toRadians((90f + other.getXRot(pt) * 0.45f) * Math.max(swimAmt, other.isVisuallySwimming() ? 1.0 : 0.0)) : 0;
                    double piv = (otherGlide || otherSwim) ? Math.max(0.24, other.getBbHeight() * 0.5) : 0;
                    float hatH = (otherGlide || otherSwim) ? 1.62f : other.getEyeHeight() + 0.16f;
                    Body fb = new Body(vc, pose, rel, Math.toRadians(yaw), tilt, piv);
                    CosmeticsModel.chinaHatOnly(fb, time, hatH, size);
                }
            }
        });
    }

    private static final class Body extends CosmeticsModel.Body {
        private final VertexConsumer vc;
        private final PoseStack.Pose pose;
        private final Vec3 origin;
        private final double yaw, tiltX, pivotY;

        Body(VertexConsumer vc, PoseStack.Pose pose, Vec3 origin, double yaw, double tiltX, double pivotY) {
            this.vc = vc;
            this.pose = pose;
            this.origin = origin;
            this.yaw = yaw;
            this.tiltX = tiltX;
            this.pivotY = pivotY;
        }

        @Override
        public float[] at(double x, double y, double z) {
            double ly = y, lz = z;
            if (tiltX != 0) {
                double relY = y - 1.0;
                double c = Math.cos(tiltX), s = Math.sin(tiltX);
                ly = pivotY + relY * c - z * s;
                lz = relY * s + z * c;
            }
            double sin = Math.sin(yaw), cos = Math.cos(yaw);
            return new float[]{
                    (float) (origin.x + (-cos * x - sin * lz)),
                    (float) (origin.y + ly),
                    (float) (origin.z + (-sin * x + cos * lz))
            };
        }

        @Override
        public void quad(float[] a, int ca, float[] b, int cb, float[] c, int cc, float[] d, int cd) {
            Geo.quad(vc, pose, a, ca, b, cb, c, cc, d, cd);
        }
    }

    /** Companion plasma crystal orb with dual gyroscopic rings and smooth luminous wake. */
    private static void orbPet(VertexConsumer vc, PoseStack.Pose pose, Vec3 cam, Vec3 worldPos, float yaw, float eyeH, double time, float dt, float size) {
        double rad = Math.toRadians(yaw + 55);
        Vec3 target = worldPos.add(
                -Math.sin(rad) * 0.94,
                eyeH + 0.16 + Math.sin(time * 2.5) * 0.13,
                Math.cos(rad) * 0.94
        );
        if (orbSmooth == null || orbSmooth.distanceTo(target) > 8.0) {
            orbSmooth = target;
            orbTrail.clear();
        }
        float follow = 1f - (float) Math.exp(-7.5 * dt);
        orbSmooth = orbSmooth.lerp(target, follow);
        if (orbTrail.isEmpty() || orbTrail.peekLast().distanceTo(orbSmooth) > 0.032) {
            orbTrail.addLast(orbSmooth);
            while (orbTrail.size() > 16) orbTrail.pollFirst();
        }

        Vec3 rel = orbSmooth.subtract(cam);
        Body ob = new Body(vc, pose, rel, time * 1.9, 0.25, 0);
        int col = CosmeticsModel.color(0.25f, time);
        CosmeticsModel.diamond3D(ob, 0, 0, 0, 0.125 * size, Geo.alpha(col, 0.42f));
        CosmeticsModel.diamond3D(ob, 0, 0, 0, 0.078 * size, Geo.alpha(col, 0.96f));
        CosmeticsModel.diamond3D(ob, 0, 0, 0, 0.044 * size, 0xFFFFFFFF);
        // Primary & counter-tilted gyroscopic rings
        for (int g = 0; g < 2; g++) {
            Body rb = new Body(vc, pose, rel, time * (g == 0 ? 2.4 : -2.9), g == 0 ? 0.35 : -0.55, 0);
            double r = (g == 0 ? 0.175 : 0.145) * size;
            for (int i = 0; i < 16; i++) {
                double a0 = Math.PI * 2 * i / 16.0;
                double a1 = Math.PI * 2 * (i + 1) / 16.0;
                CosmeticsModel.ring(rb, a0, a1, 0, r * 0.88, r,
                        Geo.alpha(CosmeticsModel.color(i / 16f + g * 0.5f, time), 0.84f),
                        Geo.alpha(CosmeticsModel.color((i + 1) / 16f + g * 0.5f, time), 0.84f), false);
            }
        }
        int idx = 0, total = orbTrail.size();
        for (Vec3 t : orbTrail) {
            idx++;
            float k = (float) idx / Math.max(1, total);
            Vec3 tr = t.subtract(cam);
            Body tb = new Body(vc, pose, tr, time * 1.2 + idx, 0, 0);
            CosmeticsModel.diamond3D(tb, 0, 0, 0, 0.048 * size * k, Geo.alpha(CosmeticsModel.color(k, time), 0.60f * k));
        }
    }

}
