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

/** 3D cosmetics anchored to real eye/body height and swim/elytra pitch: x = right, y = up, z = forward. */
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
        double time = (System.currentTimeMillis() % 1_000_000) / 1000.0;
        float speed = (float) p.getDeltaMovement().horizontalDistance();
        float vertical = (float) p.getDeltaMovement().y;
        float target = Math.clamp(speed * 3.5f + (p.onGround() ? 0 : Math.abs(vertical) * 0.8f), 0f, 1f);
        run += (target - run) * Math.min(1f, dt * 6f);
        boolean flying = p.getAbilities().flying || p.isFallFlying();
        flapPhase += dt * (flying ? 9.0 : 2.0 + run * 6.0);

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

                // Accurate body pitch & pivot so cosmetics stay aligned underwater, swimming, and gliding
                double bodyTilt = 0;
                double pivotY = 0;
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

                if (m.getBool("halo", true)) halo(b, time, headTop, size, m.getInt("halomode", 0));
                if (m.getBool("hat", false)) chinaHat(b, time, hatY, size);
                if (m.getBool("cape", true)) cape(b, time, torsoY, drop, run, size, m.getInt("capemode", 1));
                if (m.getBool("wings", true)) wings(b, time, torsoY - 0.14f, drop, (float) flapPhase, flying, size, m.getInt("wingmode", 0));
                if (m.getBool("orb", true)) orbPet(vc, pose, cam, worldPos, yaw, eyeH, time, dt, size);
            }

            // ChinaHat rendered on visible friends as well
            if (m.getBool("hat", false) && Modules.FRIENDS.enabled) {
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
                    chinaHat(fb, time, hatH, size);
                }
            }
        });
    }

    /** Transforms body-local coordinates with optional pitch tilt around pivotY for swimming/gliding. */
    private record Body(VertexConsumer vc, PoseStack.Pose pose, Vec3 origin, double yaw, double tiltX, double pivotY) {
        float[] at(double x, double y, double z) {
            double ly = y, lz = z;
            if (tiltX != 0) {
                double relY = y - 1.0; // model torso center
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

        void quad(float[] a, int ca, float[] b, int cb, float[] c, int cc, float[] d, int cd) {
            Geo.quad(vc, pose, a, ca, b, cb, c, cc, d, cd);
        }
    }

    private static int color(float t, double time) {
        var m = Modules.COSMETICS;
        return switch (m.getInt("color", 0)) {
            case 1 -> 0xFF000000 | java.awt.Color.HSBtoRGB((float) ((time * 0.15 + t * 0.35) % 1.0), 0.8f, 1f);
            case 2 -> Geo.rgb(m.getFloat("r", 170), m.getFloat("g", 90), m.getFloat("b", 255));
            default -> Geo.lerp(Config.from(), Config.to(), (float) (0.5 + 0.5 * Math.sin(time * 1.5 + t * Math.PI * 2)));
        };
    }

    private static void halo(Body b, double time, float height, float size, int mode) {
        double bob = Math.sin(time * 2.0) * 0.035;
        double y = height + bob, radius = 0.30 * size, spin = time * 1.1;
        switch (mode) {
            case 1 -> { // Crown (jagged neon crown)
                int points = 8;
                int segs = points * 2;
                double baseY = y - 0.07 * size;
                double r = 0.27 * size;
                for (int i = 0; i < segs; i++) {
                    double a0 = spin * 0.4 + Math.PI * 2 * i / segs;
                    double a1 = spin * 0.4 + Math.PI * 2 * (i + 1) / segs;
                    double h0 = (i % 2 == 0 ? 0.20 : 0.08) * size;
                    double h1 = ((i + 1) % 2 == 0 ? 0.20 : 0.08) * size;
                    int c0 = color((float) i / segs, time), c1 = color((float) (i + 1) / segs, time);
                    // Lower crown band
                    b.quad(b.at(Math.cos(a0) * r, baseY, Math.sin(a0) * r), Geo.alpha(c0, 0.95f),
                            b.at(Math.cos(a1) * r, baseY, Math.sin(a1) * r), Geo.alpha(c1, 0.95f),
                            b.at(Math.cos(a1) * r * 1.05, baseY + h1, Math.sin(a1) * r * 1.05), Geo.alpha(c1, 0.35f),
                            b.at(Math.cos(a0) * r * 1.05, baseY + h0, Math.sin(a0) * r * 1.05), Geo.alpha(c0, 0.35f));
                    // Inner rim glow
                    b.quad(b.at(Math.cos(a0) * r * 0.96, baseY + 0.03 * size, Math.sin(a0) * r * 0.96), Geo.alpha(0xFFFFFFFF, 0.85f),
                            b.at(Math.cos(a1) * r * 0.96, baseY + 0.03 * size, Math.sin(a1) * r * 0.96), Geo.alpha(0xFFFFFFFF, 0.85f),
                            b.at(Math.cos(a1) * r * 0.96, baseY, Math.sin(a1) * r * 0.96), Geo.alpha(c1, 0.9f),
                            b.at(Math.cos(a0) * r * 0.96, baseY, Math.sin(a0) * r * 0.96), Geo.alpha(c0, 0.9f));
                    if (i % 2 == 0) {
                        double gx = Math.cos(a0) * r * 1.05, gz = Math.sin(a0) * r * 1.05, gy = baseY + h0 + 0.03 * size;
                        diamond3D(b, gx, gy, gz, 0.028 * size, 0xFFFFFFFF);
                    }
                }
            }
            case 2 -> { // Double rotating angled rings
                int n = 36;
                for (int ringIdx = 0; ringIdx < 2; ringIdx++) {
                    double tilt = ringIdx == 0 ? 0.32 : -0.32;
                    double dir = ringIdx == 0 ? 1.0 : -1.2;
                    double r = radius * (ringIdx == 0 ? 1.05 : 0.85);
                    for (int i = 0; i < n; i++) {
                        double a0 = spin * dir + Math.PI * 2 * i / n, a1 = spin * dir + Math.PI * 2 * (i + 1) / n;
                        double y0 = y + Math.sin(a0) * tilt * r, y1 = y + Math.sin(a1) * tilt * r;
                        int c0 = color((float) i / n + ringIdx * 0.5f, time), c1 = color((float) (i + 1) / n + ringIdx * 0.5f, time);
                        b.quad(b.at(Math.cos(a0) * r * 0.88, y0, Math.sin(a0) * r * 0.88), Geo.alpha(c0, 0.95f),
                                b.at(Math.cos(a1) * r * 0.88, y1, Math.sin(a1) * r * 0.88), Geo.alpha(c1, 0.95f),
                                b.at(Math.cos(a1) * r, y1, Math.sin(a1) * r), Geo.alpha(c1, 0.95f),
                                b.at(Math.cos(a0) * r, y0, Math.sin(a0) * r), Geo.alpha(c0, 0.95f));
                        b.quad(b.at(Math.cos(a0) * r, y0, Math.sin(a0) * r), Geo.alpha(c0, 0.35f),
                                b.at(Math.cos(a1) * r, y1, Math.sin(a1) * r), Geo.alpha(c1, 0.35f),
                                b.at(Math.cos(a1) * r * 1.28, y1, Math.sin(a1) * r * 1.28), c1 & 0xFFFFFF,
                                b.at(Math.cos(a0) * r * 1.28, y0, Math.sin(a0) * r * 1.28), c0 & 0xFFFFFF);
                    }
                }
            }
            case 3 -> { // Star Aura (orbiting glowing stars around head)
                int stars = 6;
                for (int i = 0; i < stars; i++) {
                    double a = spin * 1.2 + Math.PI * 2 * i / stars;
                    double sy = y - 0.04 + Math.sin(time * 3.0 + i * 1.4) * 0.08 * size;
                    double r = 0.38 * size;
                    int col = color((float) i / stars, time);
                    double sx = Math.cos(a) * r, sz = Math.sin(a) * r;
                    diamond3D(b, sx, sy, sz, 0.055 * size, Geo.alpha(col, 0.95f));
                    diamond3D(b, sx, sy, sz, 0.028 * size, 0xEEFFFFFF);
                    // Short orbiting trail
                    for (int t = 1; t <= 4; t++) {
                        double ta = a - t * 0.14;
                        float fade = 1f - t / 5f;
                        diamond3D(b, Math.cos(ta) * r, sy + Math.sin(time * 3.0 + i * 1.4 - t * 0.2) * 0.02, Math.sin(ta) * r,
                                0.032 * size * fade, Geo.alpha(col, 0.5f * fade));
                    }
                }
            }
            default -> { // Classic Ring
                int n = 40;
                for (int i = 0; i < n; i++) {
                    double a0 = spin + Math.PI * 2 * i / n, a1 = spin + Math.PI * 2 * (i + 1) / n;
                    int c0 = color((float) i / n, time), c1 = color((float) (i + 1) / n, time);
                    ring(b, a0, a1, y, radius * 0.86, radius, Geo.alpha(c0, 0.95f), Geo.alpha(c1, 0.95f), false);
                    ring(b, a0, a1, y, radius, radius * 1.38, Geo.alpha(c0, 0.42f), Geo.alpha(c1, 0.42f), true);
                    if (i % 5 == 0) {
                        double mid = (a0 + a1) / 2;
                        float[] top = b.at(Math.cos(mid) * radius, y + 0.12 * size, Math.sin(mid) * radius);
                        b.quad(b.at(Math.cos(a0) * radius, y, Math.sin(a0) * radius), c0, b.at(Math.cos(a1) * radius, y, Math.sin(a1) * radius), c1,
                                top, Geo.alpha(c1, 0.18f), top, Geo.alpha(c0, 0.18f));
                    }
                }
            }
        }
    }

    private static void diamond3D(Body b, double cx, double cy, double cz, double r, int col) {
        float[] top = b.at(cx, cy + r, cz), bot = b.at(cx, cy - r, cz);
        float[] n = b.at(cx, cy, cz + r * 0.7), s = b.at(cx, cy, cz - r * 0.7);
        float[] e = b.at(cx + r * 0.7, cy, cz), w = b.at(cx - r * 0.7, cy, cz);
        b.quad(top, col, n, col, e, col, top, col);
        b.quad(top, col, e, col, s, col, top, col);
        b.quad(top, col, s, col, w, col, top, col);
        b.quad(top, col, w, col, n, col, top, col);
        b.quad(bot, col, e, col, n, col, bot, col);
        b.quad(bot, col, s, col, e, col, bot, col);
        b.quad(bot, col, w, col, s, col, bot, col);
        b.quad(bot, col, n, col, w, col, bot, col);
    }

    private static void chinaHat(Body b, double time, float baseY, float size) {
        int segs = 36;
        double r = 0.56 * size;
        double h = 0.28 * size;
        double y = baseY;
        float[] apex = b.at(0, y + h, 0);
        int apexCol = Geo.alpha(0xFFFFFFFF, 0.92f);
        for (int i = 0; i < segs; i++) {
            double a0 = time * 0.35 + Math.PI * 2 * i / segs;
            double a1 = time * 0.35 + Math.PI * 2 * (i + 1) / segs;
            int c0 = color((float) i / segs, time);
            int c1 = color((float) (i + 1) / segs, time);
            float[] p0 = b.at(Math.cos(a0) * r, y, Math.sin(a0) * r);
            float[] p1 = b.at(Math.cos(a1) * r, y, Math.sin(a1) * r);
            // Cone surface
            b.quad(p0, Geo.alpha(c0, 0.62f), p1, Geo.alpha(c1, 0.62f), apex, Geo.alpha(c1, 0.85f), apex, Geo.alpha(apexCol, 0.85f));
            // Glowing outer brim ring
            ring(b, a0, a1, y, r * 0.94, r * 1.03, Geo.alpha(c0, 0.95f), Geo.alpha(c1, 0.95f), false);
            ring(b, a0, a1, y, r * 1.03, r * 1.18, Geo.alpha(c0, 0.38f), Geo.alpha(c1, 0.38f), true);
        }
    }

    private static void ring(Body b, double a0, double a1, double y, double in, double out, int c0, int c1, boolean fadeOut) {
        int o0 = fadeOut ? c0 & 0xFFFFFF : c0, o1 = fadeOut ? c1 & 0xFFFFFF : c1;
        b.quad(b.at(Math.cos(a0) * in, y, Math.sin(a0) * in), c0, b.at(Math.cos(a1) * in, y, Math.sin(a1) * in), c1,
                b.at(Math.cos(a1) * out, y, Math.sin(a1) * out), o1, b.at(Math.cos(a0) * out, y, Math.sin(a0) * out), o0);
    }

    private static void cape(Body b, double time, float startY, float drop, float run, float size, int capeMode) {
        int rows = 14;
        float[][] left = new float[rows + 1][], right = new float[rows + 1][];
        double[] rowY = new double[rows + 1], rowZ = new double[rows + 1], rowHalf = new double[rows + 1];
        double y = startY - drop, z = -0.17 - drop * 0.3;
        double step = 0.95 * size / rows;
        for (int i = 0; i <= rows; i++) {
            float t = (float) i / rows;
            double half = (0.24 + 0.06 * t) * size;
            double wave = Math.sin(time * (3 + run * 7) - t * 5) * (0.015 + 0.06 * run) * t;
            left[i] = b.at(-half, y, z + wave);
            right[i] = b.at(half, y, z + wave);
            rowY[i] = y;
            rowZ[i] = z + wave - 0.008;
            rowHalf[i] = half;
            double angle = 0.08 + run * (0.7 + 0.45 * t) + drop;
            y -= Math.cos(angle) * step;
            z -= Math.sin(angle) * step;
        }
        for (int i = 0; i < rows; i++) {
            float t0 = i / (float) rows, t1 = (i + 1) / (float) rows;
            int c0, c1;
            if (capeMode == 1) { // Starlight cape (deep cosmic gradient)
                c0 = Geo.alpha(Geo.lerp(0xFF0A081E, color(t0 * 0.7f, time), 0.25f + 0.5f * t0), 0.96f);
                c1 = Geo.alpha(Geo.lerp(0xFF0A081E, color(t1 * 0.7f, time), 0.25f + 0.5f * t1), 0.96f);
            } else {
                c0 = Geo.alpha(color(i / (rows * 2f), time), 0.92f);
                c1 = Geo.alpha(color((i + 1) / (rows * 2f), time), 0.92f);
            }
            b.quad(left[i], c0, right[i], c0, right[i + 1], c1, left[i + 1], c1);
        }
        if (capeMode == 1) {
            // Twinkling stars embedded inside the Starlight cape
            for (int s = 0; s < 16; s++) {
                float u = (float) (((s * 0.6180339887) % 1.0) * 1.7 - 0.85);
                int r = 1 + (s * 5) % (rows - 2);
                double sx = u * rowHalf[r];
                double sy = rowY[r] - step * 0.35;
                double sz = rowZ[r];
                float twinkle = (float) (0.35 + 0.65 * Math.abs(Math.sin(time * (1.8 + (s % 4) * 0.7) + s * 2.1)));
                int col = Geo.alpha(s % 3 == 0 ? color(s / 16f, time) : 0xFFFFFFFF, twinkle);
                double st = (0.015 + (s % 3) * 0.008) * size;
                b.quad(b.at(sx - st, sy, sz), col, b.at(sx, sy + st, sz), col, b.at(sx + st, sy, sz), col, b.at(sx, sy - st, sz), col);
            }
        }
    }

    private static void wings(Body b, double time, float startY, float drop, float phase, boolean flying, float size, int mode) {
        double flapAmp = mode == 3 ? (flying ? 42 : 24) : (flying ? 38 : 14);
        double open = Math.toRadians(28 + Math.sin(phase) * flapAmp);
        for (int side = -1; side <= 1; side += 2) {
            Wing w = new Wing(b, side, open, startY - drop, -0.19 - drop * 0.3, size);
            if (mode == 0) { // Angel
                for (int i = 0; i < 9; i++) {
                    float t = i / 8f;
                    double u = 0.12 + t * 0.95, v = 0.12 + Math.sin(t * Math.PI * 0.8) * 0.38;
                    double len = 0.34 + t * 0.34;
                    int c = color(t * 0.5f, time);
                    int white = Geo.alpha(Geo.lerp(c, 0xFFFFFFFF, 0.75f), 0.92f);
                    w.quad(u - 0.09, v, white, u + 0.09, v + 0.04, white,
                            u + len * 0.45 + 0.04, v - len, Geo.alpha(c, 0.55f), u + len * 0.45 - 0.04, v - len - 0.04, Geo.alpha(c, 0.55f));
                }
            } else if (mode == 3) { // Butterfly (vibrant curved gradient upper + lower lobes)
                int segs = 12;
                int cBase = color(0.0f, time), cMid = color(0.35f, time), cTip = color(0.7f, time);
                // Upper wing lobe
                for (int i = 0; i < segs; i++) {
                    double a0 = -0.1 + Math.PI * 0.88 * i / segs;
                    double a1 = -0.1 + Math.PI * 0.88 * (i + 1) / segs;
                    double r0 = (0.48 + 0.58 * Math.sin(a0)) * (0.85 + 0.15 * Math.cos(a0 * 2));
                    double r1 = (0.48 + 0.58 * Math.sin(a1)) * (0.85 + 0.15 * Math.cos(a1 * 2));
                    double u0 = 0.06 + Math.cos(a0 - 0.35) * r0, v0 = 0.16 + Math.sin(a0 - 0.15) * r0 * 0.95;
                    double u1 = 0.06 + Math.cos(a1 - 0.35) * r1, v1 = 0.16 + Math.sin(a1 - 0.15) * r1 * 0.95;
                    w.quad(0.04, 0.06, Geo.alpha(cBase, 0.88f),
                            u0, v0, Geo.alpha(Geo.lerp(cMid, cTip, (float) i / segs), 0.72f),
                            u1, v1, Geo.alpha(Geo.lerp(cMid, cTip, (float) (i + 1) / segs), 0.72f),
                            0.04, 0.06, Geo.alpha(cBase, 0.88f));
                    w.line(u0, v0, u1, v1, 0.025, Geo.alpha(0xFFFFFFFF, 0.85f));
                }
                // Lower wing lobe
                for (int i = 0; i < 8; i++) {
                    double a0 = -Math.PI * 0.78 + Math.PI * 0.72 * i / 8.0;
                    double a1 = -Math.PI * 0.78 + Math.PI * 0.72 * (i + 1) / 8.0;
                    double r0 = 0.42 + 0.24 * Math.sin((i / 8.0) * Math.PI);
                    double r1 = 0.42 + 0.24 * Math.sin(((i + 1) / 8.0) * Math.PI);
                    double u0 = 0.06 + Math.cos(a0) * r0 * 1.1, v0 = -0.08 + Math.sin(a0) * r0;
                    double u1 = 0.06 + Math.cos(a1) * r1 * 1.1, v1 = -0.08 + Math.sin(a1) * r1;
                    w.quad(0.04, -0.02, Geo.alpha(cMid, 0.85f),
                            u0, v0, Geo.alpha(cTip, 0.65f),
                            u1, v1, Geo.alpha(cTip, 0.65f),
                            0.04, -0.02, Geo.alpha(cMid, 0.85f));
                    w.line(u0, v0, u1, v1, 0.02, Geo.alpha(0xFFFFFFFF, 0.75f));
                }
            } else { // Demon (1) & Neon (2)
                double[][] tips = {{1.15, 0.55}, {1.2, 0.0}, {0.9, -0.38}, {0.5, -0.52}, {0.08, -0.25}};
                double elbowU = 0.5, elbowV = 0.42;
                float fill = mode == 1 ? 0.82f : 0.16f;
                for (int i = 0; i < tips.length - 1; i++) {
                    int c = color(i / 6f, time);
                    int inner = mode == 1 ? Geo.alpha(Geo.lerp(c, 0xFF12000A, 0.8f), fill) : Geo.alpha(c, fill);
                    w.quad(elbowU, elbowV, inner, tips[i][0], tips[i][1], Geo.alpha(c, fill),
                            (tips[i][0] + tips[i + 1][0]) * 0.46, (tips[i][1] + tips[i + 1][1]) * 0.5 + 0.08, inner,
                            tips[i + 1][0], tips[i + 1][1], Geo.alpha(c, fill));
                }
                w.quad(0, 0, Geo.alpha(color(0, time), fill), elbowU, elbowV, Geo.alpha(color(0.2f, time), fill),
                        tips[4][0], tips[4][1], Geo.alpha(color(0.4f, time), fill), 0, -0.1, Geo.alpha(color(0, time), fill));
                double wireW = mode == 2 ? 0.042 : 0.032;
                w.line(0, 0, elbowU, elbowV, wireW, color(0, time));
                for (int i = 0; i < tips.length; i++) w.line(elbowU, elbowV, tips[i][0], tips[i][1], mode == 2 ? 0.030 : 0.022, color(i / 6f, time));
                if (mode == 2) {
                    for (int i = 0; i < tips.length - 1; i++)
                        w.line(tips[i][0], tips[i][1], tips[i + 1][0], tips[i + 1][1], 0.02, 0xDDFFFFFF);
                }
            }
        }
    }

    /** Companion crystal orb hovering near the player's shoulder with a smooth glowing wake. */
    private static void orbPet(VertexConsumer vc, PoseStack.Pose pose, Vec3 cam, Vec3 worldPos, float yaw, float eyeH, double time, float dt, float size) {
        double rad = Math.toRadians(yaw + 55);
        Vec3 target = worldPos.add(
                -Math.sin(rad) * 0.92,
                eyeH + 0.14 + Math.sin(time * 2.6) * 0.12,
                Math.cos(rad) * 0.92
        );
        if (orbSmooth == null || orbSmooth.distanceTo(target) > 8.0) {
            orbSmooth = target;
            orbTrail.clear();
        }
        float follow = 1f - (float) Math.exp(-7.5 * dt);
        orbSmooth = orbSmooth.lerp(target, follow);
        if (orbTrail.isEmpty() || orbTrail.peekLast().distanceTo(orbSmooth) > 0.035) {
            orbTrail.addLast(orbSmooth);
            while (orbTrail.size() > 14) orbTrail.pollFirst();
        }

        Vec3 rel = orbSmooth.subtract(cam);
        Body ob = new Body(vc, pose, rel, time * 1.9, 0, 0);
        int col = color(0.25f, time);
        diamond3D(ob, 0, 0, 0, 0.11 * size, Geo.alpha(col, 0.55f));
        diamond3D(ob, 0, 0, 0, 0.072 * size, Geo.alpha(col, 0.96f));
        diamond3D(ob, 0, 0, 0, 0.040 * size, 0xFFFFFFFF);
        // Tiny orbiting halo ring around the companion orb
        for (int i = 0; i < 12; i++) {
            double a0 = time * 2.4 + Math.PI * 2 * i / 12.0;
            double a1 = time * 2.4 + Math.PI * 2 * (i + 1) / 12.0;
            double r = 0.16 * size;
            ring(ob, a0, a1, 0, r * 0.86, r, Geo.alpha(color(i / 12f, time), 0.78f), Geo.alpha(color((i + 1) / 12f, time), 0.78f), false);
        }

        // Trailing sparkles behind the orb
        int idx = 0, total = orbTrail.size();
        for (Vec3 t : orbTrail) {
            idx++;
            float k = (float) idx / Math.max(1, total);
            Vec3 tr = t.subtract(cam);
            Body tb = new Body(vc, pose, tr, time * 1.2 + idx, 0, 0);
            diamond3D(tb, 0, 0, 0, 0.045 * size * k, Geo.alpha(color(k, time), 0.55f * k));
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
            if (len < 1e-5) return;
            double nu = -dv / len * width / 2, nv = du / len * width / 2;
            quad(u0 + nu, v0 + nv, c, u1 + nu, v1 + nv, c, u1 - nu, v1 - nv, c, u0 - nu, v0 - nv, c);
        }
    }
}
