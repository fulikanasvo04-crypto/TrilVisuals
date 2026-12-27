package dev.tril.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.tril.config.Config;
import dev.tril.modules.Modules;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;

/** Halo, cape and wings in the local player's body space: x = right, y = up, z = forward. */
public final class CosmeticsRenderer {
    private static float run;
    private static double flapPhase;
    private static long last;

    public static void submit(LevelRenderContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        var m = Modules.COSMETICS;
        if (!m.enabled || p == null || mc.level == null || p.isInvisible() || p.isSpectator() || p.isSleeping()) return;
        boolean firstPerson = mc.options.getCameraType().isFirstPerson();
        if (firstPerson && !m.get("first").on()) return;

        long now = System.nanoTime();
        float dt = Math.min((now - last) / 1.0e9f, 0.1f);
        last = now;
        double time = (System.currentTimeMillis() % 1_000_000) / 1000.0;
        float speed = (float) p.getDeltaMovement().horizontalDistance();
        float vertical = (float) p.getDeltaMovement().y;
        float target = Math.clamp(speed * 3.5f + (p.onGround() ? 0 : Math.abs(vertical) * 0.8f), 0f, 1f);
        run += (target - run) * Math.min(1f, dt * 6f);
        boolean flying = p.getAbilities().flying || p.isFallFlying();
        flapPhase += dt * (flying ? 9.0 : 2.0 + run * 6.0);

        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 cam = ctx.levelState().cameraRenderState.pos;
        Vec3 pos = p.getPosition(pt).subtract(cam);
        float yaw = p.yBodyRotO + net.minecraft.util.Mth.wrapDegrees(p.yBodyRot - p.yBodyRotO) * pt;
        float size = m.get("size").value / 100f;
        float drop = p.isCrouching() ? 0.25f : 0f;
        float sway = run, phase = (float) flapPhase;

        PoseStack stack = ctx.poseStack();
        stack.pushPose();
        stack.translate(pos.x, pos.y, pos.z);
        ctx.submitNodeCollector().submitCustomGeometry(stack, RenderTypes.debugFilledBox(), (pose, vc) -> {
            Body b = new Body(vc, pose, Math.toRadians(yaw));
            if (m.get("halo").on()) halo(b, time, p.getBbHeight() + 0.28f, size);
            // gliding turns the body horizontal, so back items would float in the wrong place
            if (p.isFallFlying()) return;
            if (m.get("cape").on()) cape(b, time, drop, sway, size);
            if (m.get("wings").on()) wings(b, time, drop, phase, flying, size);
        });
        stack.popPose();
    }

    private record Body(VertexConsumer vc, PoseStack.Pose pose, double yaw) {
        float[] at(double x, double y, double z) {
            double sin = Math.sin(yaw), cos = Math.cos(yaw);
            return new float[]{(float) (-cos * x - sin * z), (float) y, (float) (-sin * x + cos * z)};
        }

        void quad(float[] a, int ca, float[] b, int cb, float[] c, int cc, float[] d, int cd) {
            Geo.quad(vc, pose, a, ca, b, cb, c, cc, d, cd);
        }
    }

    private static int color(float t, double time) {
        var m = Modules.COSMETICS;
        return switch (m.get("color").index()) {
            case 1 -> 0xFF000000 | java.awt.Color.HSBtoRGB((float) ((time * 0.15 + t * 0.35) % 1.0), 0.8f, 1f);
            case 2 -> Geo.rgb(m.get("r").value, m.get("g").value, m.get("b").value);
            default -> Geo.lerp(Config.from(), Config.to(), (float) (0.5 + 0.5 * Math.sin(time * 1.5 + t * Math.PI * 2)));
        };
    }

    private static void halo(Body b, double time, float height, float size) {
        double y = height + Math.sin(time * 2.0) * 0.04, radius = 0.3 * size, spin = time * 0.9;
        int n = 40;
        for (int i = 0; i < n; i++) {
            double a0 = spin + Math.PI * 2 * i / n, a1 = spin + Math.PI * 2 * (i + 1) / n;
            int c0 = color((float) i / n, time), c1 = color((float) (i + 1) / n, time);
            ring(b, a0, a1, y, radius * 0.88, radius, Geo.alpha(c0, 0.95f), Geo.alpha(c1, 0.95f));
            // soft glow on both sides of the solid ring
            ring(b, a0, a1, y, radius, radius * 1.35, Geo.alpha(c0, 0.4f), Geo.alpha(c1, 0.4f), true);
            if (i % 5 == 0) {
                double mid = (a0 + a1) / 2;
                float[] top = b.at(Math.cos(mid) * radius, y + 0.12 * size, Math.sin(mid) * radius);
                b.quad(b.at(Math.cos(a0) * radius, y, Math.sin(a0) * radius), c0, b.at(Math.cos(a1) * radius, y, Math.sin(a1) * radius), c1,
                        top, Geo.alpha(c1, 0.2f), top, Geo.alpha(c0, 0.2f));
            }
        }
    }

    private static void ring(Body b, double a0, double a1, double y, double in, double out, int c0, int c1) {
        ring(b, a0, a1, y, in, out, c0, c1, false);
    }

    private static void ring(Body b, double a0, double a1, double y, double in, double out, int c0, int c1, boolean fadeOut) {
        int o0 = fadeOut ? c0 & 0xFFFFFF : c0, o1 = fadeOut ? c1 & 0xFFFFFF : c1;
        b.quad(b.at(Math.cos(a0) * in, y, Math.sin(a0) * in), c0, b.at(Math.cos(a1) * in, y, Math.sin(a1) * in), c1,
                b.at(Math.cos(a1) * out, y, Math.sin(a1) * out), o1, b.at(Math.cos(a0) * out, y, Math.sin(a0) * out), o0);
    }

    private static void cape(Body b, double time, float drop, float run, float size) {
        int rows = 14;
        float[][] left = new float[rows + 1][], right = new float[rows + 1][];
        double y = 1.42 - drop, z = -0.17 - drop * 0.3;
        double step = 0.95 * size / rows;
        for (int i = 0; i <= rows; i++) {
            float t = (float) i / rows;
            double half = (0.24 + 0.06 * t) * size;
            double wave = Math.sin(time * (3 + run * 7) - t * 5) * (0.015 + 0.06 * run) * t;
            left[i] = b.at(-half, y, z + wave);
            right[i] = b.at(half, y, z + wave);
            // the angle from vertical grows with speed and towards the hem
            double angle = 0.08 + run * (0.7 + 0.45 * t) + drop;
            y -= Math.cos(angle) * step;
            z -= Math.sin(angle) * step;
        }
        for (int i = 0; i < rows; i++) {
            int c0 = Geo.alpha(color(i / (rows * 2f), time), 0.9f), c1 = Geo.alpha(color((i + 1) / (rows * 2f), time), 0.9f);
            b.quad(left[i], c0, right[i], c0, right[i + 1], c1, left[i + 1], c1);
        }
    }

    private static void wings(Body b, double time, float drop, float phase, boolean flying, float size) {
        int mode = Modules.COSMETICS.get("wingmode").index();
        double open = Math.toRadians(28 + Math.sin(phase) * (flying ? 38 : 14));
        for (int side = -1; side <= 1; side += 2) {
            Wing w = new Wing(b, side, open, 1.25 - drop, -0.19 - drop * 0.3, size);
            if (mode == 0) {
                for (int i = 0; i < 9; i++) {
                    float t = i / 8f;
                    double u = 0.12 + t * 0.95, v = 0.12 + Math.sin(t * Math.PI * 0.8) * 0.38;
                    double len = 0.34 + t * 0.34;
                    int c = color(t * 0.5f, time);
                    int white = Geo.alpha(Geo.lerp(c, 0xFFFFFFFF, 0.75f), 0.92f);
                    w.quad(u - 0.09, v, white, u + 0.09, v + 0.04, white,
                            u + len * 0.45 + 0.04, v - len, Geo.alpha(c, 0.55f), u + len * 0.45 - 0.04, v - len - 0.04, Geo.alpha(c, 0.55f));
                }
                continue;
            }
            double[][] tips = {{1.15, 0.55}, {1.2, 0.0}, {0.9, -0.38}, {0.5, -0.52}, {0.08, -0.25}};
            double elbowU = 0.5, elbowV = 0.42;
            float fill = mode == 1 ? 0.8f : 0.2f;
            for (int i = 0; i < tips.length - 1; i++) {
                int c = color(i / 6f, time);
                int inner = mode == 1 ? Geo.alpha(Geo.lerp(c, 0xFF12000A, 0.8f), fill) : Geo.alpha(c, fill);
                w.quad(elbowU, elbowV, inner, tips[i][0], tips[i][1], Geo.alpha(c, fill),
                        (tips[i][0] + tips[i + 1][0]) * 0.46, (tips[i][1] + tips[i + 1][1]) * 0.5 + 0.08, inner,
                        tips[i + 1][0], tips[i + 1][1], Geo.alpha(c, fill));
            }
            w.quad(0, 0, Geo.alpha(color(0, time), fill), elbowU, elbowV, Geo.alpha(color(0.2f, time), fill),
                    tips[4][0], tips[4][1], Geo.alpha(color(0.4f, time), fill), 0, -0.1, Geo.alpha(color(0, time), fill));
            w.line(0, 0, elbowU, elbowV, 0.035, color(0, time));
            for (int i = 0; i < tips.length; i++) w.line(elbowU, elbowV, tips[i][0], tips[i][1], 0.022, color(i / 6f, time));
        }
    }

    private record Wing(Body b, int side, double open, double y, double z, float size) {
        float[] at(double u, double v) {
            double out = u * size;
            return b.at(side * (0.08 + out * Math.cos(open)), y + v * size, z - out * Math.sin(open));
        }

        void quad(double u0, double v0, int c0, double u1, double v1, int c1, double u2, double v2, int c2, double u3, double v3, int c3) {
            b.quad(at(u0, v0), c0, at(u1, v1), c1, at(u2, v2), c2, at(u3, v3), c3);
        }

        void line(double u0, double v0, double u1, double v1, double width, int c) {
            double du = u1 - u0, dv = v1 - v0, len = Math.hypot(du, dv);
            double nu = -dv / len * width / 2, nv = du / len * width / 2;
            quad(u0 + nu, v0 + nv, c, u1 + nu, v1 + nv, c, u1 - nu, v1 - nv, c, u0 - nu, v0 - nv, c);
        }
    }
}
