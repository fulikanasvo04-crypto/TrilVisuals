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

/**
 * Upgraded luminous 3D cosmetics anchored to real eye/body height and swim/elytra pitch.
 * Halo (Ring, Crown, Double, Star Aura, Solar), Wings (Angel, Demon, Neon, Butterfly),
 * Cape (Gradient, Starlight, Nebula), ChinaHat, and gyroscopic Orb Pet.
 */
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

                if (m.getBool("halo", true)) halo(b, time, headTop, size, m.getInt("halomode", 0));
                if (m.getBool("hat", false)) chinaHat(b, time, hatY, size);
                if (m.getBool("cape", true)) cape(b, time, torsoY, drop, run, size, m.getInt("capemode", 1));
                if (m.getBool("wings", true)) wings(b, time, torsoY - 0.14f, drop, (float) flapPhase, flying, size, m.getInt("wingmode", 0));
                if (m.getBool("orb", true)) orbPet(vc, pose, cam, worldPos, yaw, eyeH, time, dt, size);
            }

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

    private record Body(VertexConsumer vc, PoseStack.Pose pose, Vec3 origin, double yaw, double tiltX, double pivotY) {
        float[] at(double x, double y, double z) {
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

        void quad(float[] a, int ca, float[] b, int cb, float[] c, int cc, float[] d, int cd) {
            Geo.quad(vc, pose, a, ca, b, cb, c, cc, d, cd);
        }
    }

    private static int color(float t, double time) {
        var m = Modules.COSMETICS;
        return switch (m.getInt("color", 0)) {
            case 1 -> 0xFF000000 | java.awt.Color.HSBtoRGB((float) ((time * 0.16 + t * 0.38) % 1.0), 0.82f, 1f);
            case 2 -> Geo.rgb(m.getFloat("r", 170), m.getFloat("g", 90), m.getFloat("b", 255));
            default -> Geo.lerp(Config.from(), Config.to(), (float) (0.5 + 0.5 * Math.sin(time * 1.5 + t * Math.PI * 2)));
        };
    }

    private static void halo(Body b, double time, float height, float size, int mode) {
        double bob = Math.sin(time * 2.1) * 0.035;
        double y = height + bob, radius = 0.31 * size, spin = time * 1.15;
        switch (mode) {
            case 1 -> { // Royal Neon Crown
                int points = 8, segs = points * 2;
                double baseY = y - 0.07 * size, r = 0.28 * size;
                for (int i = 0; i < segs; i++) {
                    double a0 = spin * 0.35 + Math.PI * 2 * i / segs;
                    double a1 = spin * 0.35 + Math.PI * 2 * (i + 1) / segs;
                    double h0 = (i % 2 == 0 ? 0.22 : 0.085) * size;
                    double h1 = ((i + 1) % 2 == 0 ? 0.22 : 0.085) * size;
                    int c0 = color((float) i / segs, time), c1 = color((float) (i + 1) / segs, time);
                    // Outer beveled crown wall
                    b.quad(b.at(Math.cos(a0) * r, baseY, Math.sin(a0) * r), Geo.alpha(c0, 0.96f),
                            b.at(Math.cos(a1) * r, baseY, Math.sin(a1) * r), Geo.alpha(c1, 0.96f),
                            b.at(Math.cos(a1) * r * 1.07, baseY + h1, Math.sin(a1) * r * 1.07), Geo.alpha(c1, 0.42f),
                            b.at(Math.cos(a0) * r * 1.07, baseY + h0, Math.sin(a0) * r * 1.07), Geo.alpha(c0, 0.42f));
                    // Inner white-hot band glow
                    b.quad(b.at(Math.cos(a0) * r * 0.95, baseY + 0.036 * size, Math.sin(a0) * r * 0.95), Geo.alpha(0xFFFFFFFF, 0.92f),
                            b.at(Math.cos(a1) * r * 0.95, baseY + 0.036 * size, Math.sin(a1) * r * 0.95), Geo.alpha(0xFFFFFFFF, 0.92f),
                            b.at(Math.cos(a1) * r * 0.95, baseY, Math.sin(a1) * r * 0.95), Geo.alpha(c1, 0.95f),
                            b.at(Math.cos(a0) * r * 0.95, baseY, Math.sin(a0) * r * 0.95), Geo.alpha(c0, 0.95f));
                    // Soft bottom halo bloom
                    ring(b, a0, a1, baseY, r * 0.96, r * 1.32, Geo.alpha(c0, 0.35f), Geo.alpha(c1, 0.35f), true);
                    if (i % 2 == 0) {
                        double gx = Math.cos(a0) * r * 1.08, gz = Math.sin(a0) * r * 1.08, gy = baseY + h0 + 0.04 * size;
                        diamond3D(b, gx, gy, gz, 0.038 * size, Geo.alpha(c0, 0.65f));
                        diamond3D(b, gx, gy, gz, 0.022 * size, 0xFFFFFFFF);
                    }
                }
            }
            case 2 -> { // Gyroscopic Double Rings + Orbiting Nodes
                int n = 42;
                for (int ringIdx = 0; ringIdx < 2; ringIdx++) {
                    double tilt = ringIdx == 0 ? 0.36 : -0.36;
                    double dir = ringIdx == 0 ? 1.0 : -1.25;
                    double r = radius * (ringIdx == 0 ? 1.08 : 0.86);
                    for (int i = 0; i < n; i++) {
                        double a0 = spin * dir + Math.PI * 2 * i / n, a1 = spin * dir + Math.PI * 2 * (i + 1) / n;
                        double y0 = y + Math.sin(a0) * tilt * r, y1 = y + Math.sin(a1) * tilt * r;
                        int c0 = color((float) i / n + ringIdx * 0.5f, time), c1 = color((float) (i + 1) / n + ringIdx * 0.5f, time);
                        b.quad(b.at(Math.cos(a0) * r * 0.90, y0, Math.sin(a0) * r * 0.90), Geo.alpha(0xFFFFFFFF, 0.88f),
                                b.at(Math.cos(a1) * r * 0.90, y1, Math.sin(a1) * r * 0.90), Geo.alpha(0xFFFFFFFF, 0.88f),
                                b.at(Math.cos(a1) * r, y1, Math.sin(a1) * r), Geo.alpha(c1, 0.96f),
                                b.at(Math.cos(a0) * r, y0, Math.sin(a0) * r), Geo.alpha(c0, 0.96f));
                        b.quad(b.at(Math.cos(a0) * r, y0, Math.sin(a0) * r), Geo.alpha(c0, 0.42f),
                                b.at(Math.cos(a1) * r, y1, Math.sin(a1) * r), Geo.alpha(c1, 0.42f),
                                b.at(Math.cos(a1) * r * 1.32, y1, Math.sin(a1) * r * 1.32), c1 & 0xFFFFFF,
                                b.at(Math.cos(a0) * r * 1.32, y0, Math.sin(a0) * r * 1.32), c0 & 0xFFFFFF);
                    }
                    // Orbiting energy node on each ring
                    double na = spin * dir * 1.8;
                    double nr = r * 0.98;
                    diamond3D(b, Math.cos(na) * nr, y + Math.sin(na) * tilt * nr, Math.sin(na) * nr, 0.042 * size, 0xFFFFFFFF);
                }
            }
            case 3 -> { // Star Aura (6 crystals with tapering comet trails)
                int stars = 6;
                for (int i = 0; i < stars; i++) {
                    double a = spin * 1.25 + Math.PI * 2 * i / stars;
                    double sy = y - 0.03 + Math.sin(time * 3.0 + i * 1.4) * 0.09 * size;
                    double r = 0.40 * size;
                    int col = color((float) i / stars, time);
                    double sx = Math.cos(a) * r, sz = Math.sin(a) * r;
                    diamond3D(b, sx, sy, sz, 0.068 * size, Geo.alpha(col, 0.42f));
                    diamond3D(b, sx, sy, sz, 0.048 * size, Geo.alpha(col, 0.96f));
                    diamond3D(b, sx, sy, sz, 0.025 * size, 0xFFFFFFFF);
                    for (int t = 1; t <= 6; t++) {
                        double ta = a - t * 0.12;
                        float fade = 1f - t / 7f;
                        diamond3D(b, Math.cos(ta) * r, sy + Math.sin(time * 3.0 + i * 1.4 - t * 0.22) * 0.02, Math.sin(ta) * r,
                                0.032 * size * fade, Geo.alpha(col, 0.56f * fade));
                    }
                }
            }
            case 4 -> { // Solar Halo (radiant sunbeams + rune ring)
                int n = 48;
                double r = radius * 1.05;
                for (int i = 0; i < n; i++) {
                    double a0 = spin * 0.6 + Math.PI * 2 * i / n, a1 = spin * 0.6 + Math.PI * 2 * (i + 1) / n;
                    int c0 = Geo.lerp(color((float) i / n, time), 0xFFFFD86B, 0.55f);
                    int c1 = Geo.lerp(color((float) (i + 1) / n, time), 0xFFFFD86B, 0.55f);
                    ring(b, a0, a1, y, r * 0.88, r, Geo.alpha(0xFFFFFFFF, 0.95f), Geo.alpha(0xFFFFFFFF, 0.95f), false);
                    ring(b, a0, a1, y, r, r * 1.48, Geo.alpha(c0, 0.46f), Geo.alpha(c1, 0.46f), true);
                    if (i % 4 == 0) { // Sunburst rays fanning upward/outward
                        double mid = (a0 + a1) * 0.5;
                        double rayLen = (0.20 + 0.07 * Math.sin(time * 3.5 + i)) * size;
                        float[] tip = b.at(Math.cos(mid) * (r + rayLen), y + 0.09 * size, Math.sin(mid) * (r + rayLen));
                        b.quad(b.at(Math.cos(a0) * r, y, Math.sin(a0) * r), Geo.alpha(c0, 0.75f),
                                b.at(Math.cos(a1) * r, y, Math.sin(a1) * r), Geo.alpha(c1, 0.75f),
                                tip, c1 & 0xFFFFFF, tip, c0 & 0xFFFFFF);
                    }
                }
            }
            default -> { // Classic Optical Halo Ring
                int n = 48;
                for (int i = 0; i < n; i++) {
                    double a0 = spin + Math.PI * 2 * i / n, a1 = spin + Math.PI * 2 * (i + 1) / n;
                    int c0 = color((float) i / n, time), c1 = color((float) (i + 1) / n, time);
                    ring(b, a0, a1, y, radius * 0.87, radius * 0.93, Geo.alpha(0xFFFFFFFF, 0.94f), Geo.alpha(0xFFFFFFFF, 0.94f), false);
                    ring(b, a0, a1, y, radius * 0.93, radius * 1.04, Geo.alpha(c0, 0.96f), Geo.alpha(c1, 0.96f), false);
                    ring(b, a0, a1, y, radius * 1.04, radius * 1.48, Geo.alpha(c0, 0.44f), Geo.alpha(c1, 0.44f), true);
                    if (i % 6 == 0) {
                        double mid = (a0 + a1) / 2;
                        float[] top = b.at(Math.cos(mid) * radius, y + 0.14 * size, Math.sin(mid) * radius);
                        b.quad(b.at(Math.cos(a0) * radius, y, Math.sin(a0) * radius), Geo.alpha(c0, 0.65f),
                                b.at(Math.cos(a1) * radius, y, Math.sin(a1) * radius), Geo.alpha(c1, 0.65f),
                                top, c1 & 0xFFFFFF, top, c0 & 0xFFFFFF);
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
        int segs = 48;
        double r = 0.58 * size, h = 0.29 * size, y = baseY;
        float[] apex = b.at(0, y + h, 0);
        for (int i = 0; i < segs; i++) {
            double a0 = time * 0.35 + Math.PI * 2 * i / segs;
            double a1 = time * 0.35 + Math.PI * 2 * (i + 1) / segs;
            int c0 = color((float) i / segs, time);
            int c1 = color((float) (i + 1) / segs, time);
            float[] p0 = b.at(Math.cos(a0) * r, y, Math.sin(a0) * r);
            float[] p1 = b.at(Math.cos(a1) * r, y, Math.sin(a1) * r);
            b.quad(p0, Geo.alpha(c0, 0.58f), p1, Geo.alpha(c1, 0.58f), apex, Geo.alpha(0xFFFFFFFF, 0.88f), apex, Geo.alpha(c0, 0.88f));
            // Luminous inner ribs every 6th segment
            if (i % 6 == 0) {
                double mid = (a0 + a1) * 0.5;
                b.quad(p0, Geo.alpha(0xFFFFFFFF, 0.55f),
                        b.at(Math.cos(mid) * r, y, Math.sin(mid) * r), Geo.alpha(0xFFFFFFFF, 0.15f),
                        apex, Geo.alpha(0xFFFFFFFF, 0.65f), apex, Geo.alpha(0xFFFFFFFF, 0.65f));
            }
            ring(b, a0, a1, y, r * 0.94, r * 1.00, Geo.alpha(0xFFFFFFFF, 0.95f), Geo.alpha(0xFFFFFFFF, 0.95f), false);
            ring(b, a0, a1, y, r * 1.00, r * 1.24, Geo.alpha(c0, 0.44f), Geo.alpha(c1, 0.44f), true);
        }
        diamond3D(b, 0, y + h + 0.03 * size, 0, 0.042 * size, Geo.alpha(color(0.5f, time), 0.72f));
        diamond3D(b, 0, y + h + 0.03 * size, 0, 0.022 * size, 0xFFFFFFFF);
    }

    private static void ring(Body b, double a0, double a1, double y, double in, double out, int c0, int c1, boolean fadeOut) {
        int o0 = fadeOut ? c0 & 0xFFFFFF : c0, o1 = fadeOut ? c1 & 0xFFFFFF : c1;
        b.quad(b.at(Math.cos(a0) * in, y, Math.sin(a0) * in), c0, b.at(Math.cos(a1) * in, y, Math.sin(a1) * in), c1,
                b.at(Math.cos(a1) * out, y, Math.sin(a1) * out), o1, b.at(Math.cos(a0) * out, y, Math.sin(a0) * out), o0);
    }

    private static void cape(Body b, double time, float startY, float drop, float run, float size, int capeMode) {
        int rows = 18;
        float[][] left = new float[rows + 1][], right = new float[rows + 1][];
        double[] rowY = new double[rows + 1], rowZ = new double[rows + 1], rowHalf = new double[rows + 1];
        double y = startY - drop, z = -0.17 - drop * 0.3;
        double step = 0.98 * size / rows;
        for (int i = 0; i <= rows; i++) {
            float t = (float) i / rows;
            double half = (0.24 + 0.075 * t) * size;
            double wave = Math.sin(time * (3.2 + run * 7.5) - t * 5.2) * (0.016 + 0.068 * run) * t;
            left[i] = b.at(-half, y, z + wave);
            right[i] = b.at(half, y, z + wave);
            rowY[i] = y;
            rowZ[i] = z + wave - 0.009;
            rowHalf[i] = half;
            double angle = 0.08 + run * (0.72 + 0.45 * t) + drop;
            y -= Math.cos(angle) * step;
            z -= Math.sin(angle) * step;
        }
        for (int i = 0; i < rows; i++) {
            float t0 = i / (float) rows, t1 = (i + 1) / (float) rows;
            int c0, c1;
            if (capeMode == 1) { // Starlight cape
                c0 = Geo.alpha(Geo.lerp(0xFF0A081E, color(t0 * 0.7f, time), 0.25f + 0.55f * t0), 0.96f);
                c1 = Geo.alpha(Geo.lerp(0xFF0A081E, color(t1 * 0.7f, time), 0.25f + 0.55f * t1), 0.96f);
            } else if (capeMode == 2) { // Nebula Aurora cape
                float swirl0 = (float) (0.5 + 0.5 * Math.sin(t0 * 5.0 - time * 1.8));
                float swirl1 = (float) (0.5 + 0.5 * Math.sin(t1 * 5.0 - time * 1.8));
                c0 = Geo.alpha(Geo.lerp(0xFF0C0526, color(swirl0 * 0.8f, time), 0.35f + 0.55f * swirl0), 0.94f);
                c1 = Geo.alpha(Geo.lerp(0xFF0C0526, color(swirl1 * 0.8f, time), 0.35f + 0.55f * swirl1), 0.94f);
            } else { // Gradient
                c0 = Geo.alpha(color(t0 * 0.6f, time), 0.92f);
                c1 = Geo.alpha(color(t1 * 0.6f, time), 0.92f);
            }
            b.quad(left[i], c0, right[i], c0, right[i + 1], c1, left[i + 1], c1);
            // Luminous vertical edge trim
            int trim = Geo.alpha(0xFFFFFFFF, 0.52f + 0.35f * t1);
            b.quad(left[i], trim, b.at(-rowHalf[i] + 0.015 * size, rowY[i], rowZ[i] + 0.008), c0,
                    b.at(-rowHalf[i + 1] + 0.015 * size, rowY[i + 1], rowZ[i + 1] + 0.008), c1, left[i + 1], trim);
            b.quad(b.at(rowHalf[i] - 0.015 * size, rowY[i], rowZ[i] + 0.008), c0, right[i], trim,
                    right[i + 1], trim, b.at(rowHalf[i + 1] - 0.015 * size, rowY[i + 1], rowZ[i + 1] + 0.008), c1);
        }
        // Soft glowing bottom hem
        b.quad(left[rows], Geo.alpha(color(0.8f, time), 0.85f),
                right[rows], Geo.alpha(color(0.2f, time), 0.85f),
                b.at(rowHalf[rows], rowY[rows] - 0.07 * size, rowZ[rows]), color(0.2f, time) & 0xFFFFFF,
                b.at(-rowHalf[rows], rowY[rows] - 0.07 * size, rowZ[rows]), color(0.8f, time) & 0xFFFFFF);

        if (capeMode == 1 || capeMode == 2) {
            int stars = capeMode == 2 ? 22 : 18;
            for (int s = 0; s < stars; s++) {
                float u = (float) (((s * 0.6180339887) % 1.0) * 1.66 - 0.83);
                int r = 1 + (s * 5) % (rows - 2);
                double sx = u * rowHalf[r];
                double sy = rowY[r] - step * 0.35;
                double sz = rowZ[r];
                float twinkle = (float) (0.35 + 0.65 * Math.abs(Math.sin(time * (1.8 + (s % 4) * 0.7) + s * 2.1)));
                int col = Geo.alpha(s % 3 == 0 ? color(s / (float) stars, time) : 0xFFFFFFFF, twinkle);
                double st = (0.016 + (s % 3) * 0.009) * size;
                b.quad(b.at(sx - st, sy, sz), col, b.at(sx, sy + st, sz), col, b.at(sx + st, sy, sz), col, b.at(sx, sy - st, sz), col);
            }
        }
    }

    private static void wings(Body b, double time, float startY, float drop, float phase, boolean flying, float size, int mode) {
        double flapAmp = mode == 3 ? (flying ? 42 : 24) : (flying ? 38 : 14);
        double open = Math.toRadians(28 + Math.sin(phase) * flapAmp);
        for (int side = -1; side <= 1; side += 2) {
            Wing w = new Wing(b, side, open, startY - drop, -0.19 - drop * 0.3, size);
            if (mode == 0) { // Angel (double-row layered luminous feathers)
                for (int i = 0; i < 10; i++) {
                    float t = i / 9f;
                    double u = 0.10 + t * 0.98, v = 0.14 + Math.sin(t * Math.PI * 0.82) * 0.40;
                    double len = 0.36 + t * 0.38;
                    int c = color(t * 0.55f, time);
                    int white = Geo.alpha(Geo.lerp(c, 0xFFFFFFFF, 0.82f), 0.94f);
                    w.quad(u - 0.09, v, white, u + 0.09, v + 0.04, white,
                            u + len * 0.45 + 0.045, v - len, Geo.alpha(c, 0.58f),
                            u + len * 0.45 - 0.045, v - len - 0.04, Geo.alpha(c, 0.18f));
                    // Secondary softer upper plume
                    if (i % 2 == 0) {
                        w.line(u, v + 0.02, u + len * 0.42, v - len * 0.82, 0.018, Geo.alpha(0xFFFFFFFF, 0.65f));
                    }
                }
            } else if (mode == 3) { // Iridescent Butterfly wings with inner veins & shimmer dots
                int segs = 14;
                int cBase = color(0.0f, time), cMid = color(0.35f, time), cTip = color(0.7f, time);
                for (int i = 0; i < segs; i++) {
                    double a0 = -0.1 + Math.PI * 0.88 * i / segs;
                    double a1 = -0.1 + Math.PI * 0.88 * (i + 1) / segs;
                    double r0 = (0.50 + 0.60 * Math.sin(a0)) * (0.86 + 0.14 * Math.cos(a0 * 2));
                    double r1 = (0.50 + 0.60 * Math.sin(a1)) * (0.86 + 0.14 * Math.cos(a1 * 2));
                    double u0 = 0.06 + Math.cos(a0 - 0.35) * r0, v0 = 0.16 + Math.sin(a0 - 0.15) * r0 * 0.95;
                    double u1 = 0.06 + Math.cos(a1 - 0.35) * r1, v1 = 0.16 + Math.sin(a1 - 0.15) * r1 * 0.95;
                    w.quad(0.04, 0.06, Geo.alpha(cBase, 0.90f),
                            u0, v0, Geo.alpha(Geo.lerp(cMid, cTip, (float) i / segs), 0.72f),
                            u1, v1, Geo.alpha(Geo.lerp(cMid, cTip, (float) (i + 1) / segs), 0.72f),
                            0.04, 0.06, Geo.alpha(cBase, 0.90f));
                    w.line(u0, v0, u1, v1, 0.028, Geo.alpha(0xFFFFFFFF, 0.92f));
                    if (i % 3 == 0) w.line(0.04, 0.06, u0 * 0.92, v0 * 0.92, 0.015, Geo.alpha(0xFFFFFFFF, 0.45f));
                }
                for (int i = 0; i < 10; i++) {
                    double a0 = -Math.PI * 0.78 + Math.PI * 0.72 * i / 10.0;
                    double a1 = -Math.PI * 0.78 + Math.PI * 0.72 * (i + 1) / 10.0;
                    double r0 = 0.44 + 0.25 * Math.sin((i / 10.0) * Math.PI);
                    double r1 = 0.44 + 0.25 * Math.sin(((i + 1) / 10.0) * Math.PI);
                    double u0 = 0.06 + Math.cos(a0) * r0 * 1.1, v0 = -0.08 + Math.sin(a0) * r0;
                    double u1 = 0.06 + Math.cos(a1) * r1 * 1.1, v1 = -0.08 + Math.sin(a1) * r1;
                    w.quad(0.04, -0.02, Geo.alpha(cMid, 0.88f),
                            u0, v0, Geo.alpha(cTip, 0.65f),
                            u1, v1, Geo.alpha(cTip, 0.65f),
                            0.04, -0.02, Geo.alpha(cMid, 0.88f));
                    w.line(u0, v0, u1, v1, 0.022, Geo.alpha(0xFFFFFFFF, 0.82f));
                }
            } else { // Demon (1) & Neon (2)
                double[][] tips = {{1.20, 0.58}, {1.26, 0.0}, {0.94, -0.40}, {0.52, -0.54}, {0.08, -0.25}};
                double elbowU = 0.52, elbowV = 0.44;
                float fill = mode == 1 ? 0.86f : 0.22f;
                for (int i = 0; i < tips.length - 1; i++) {
                    int c = color(i / 6f, time);
                    int inner = mode == 1 ? Geo.alpha(Geo.lerp(c, 0xFF14000C, 0.78f), fill) : Geo.alpha(c, fill);
                    w.quad(elbowU, elbowV, inner, tips[i][0], tips[i][1], Geo.alpha(c, fill),
                            (tips[i][0] + tips[i + 1][0]) * 0.46, (tips[i][1] + tips[i + 1][1]) * 0.5 + 0.08, inner,
                            tips[i + 1][0], tips[i + 1][1], Geo.alpha(c, fill));
                }
                w.quad(0, 0, Geo.alpha(color(0, time), fill), elbowU, elbowV, Geo.alpha(color(0.2f, time), fill),
                        tips[4][0], tips[4][1], Geo.alpha(color(0.4f, time), fill), 0, -0.1, Geo.alpha(color(0, time), fill));
                double wireW = mode == 2 ? 0.044 : 0.034;
                w.line(0, 0, elbowU, elbowV, wireW, color(0, time));
                w.line(0, 0, elbowU, elbowV, wireW * 0.45, 0xEEFFFFFF);
                for (int i = 0; i < tips.length; i++) {
                    w.line(elbowU, elbowV, tips[i][0], tips[i][1], mode == 2 ? 0.032 : 0.024, color(i / 6f, time));
                    if (mode == 2) w.line(elbowU, elbowV, tips[i][0], tips[i][1], 0.012, 0xFFFFFFFF);
                }
                for (int i = 0; i < tips.length - 1; i++)
                    w.line(tips[i][0], tips[i][1], tips[i + 1][0], tips[i + 1][1], mode == 2 ? 0.024 : 0.016,
                            mode == 2 ? 0xEEFFFFFF : Geo.alpha(color(i / 5f, time), 0.72f));
            }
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
        int col = color(0.25f, time);
        diamond3D(ob, 0, 0, 0, 0.125 * size, Geo.alpha(col, 0.42f));
        diamond3D(ob, 0, 0, 0, 0.078 * size, Geo.alpha(col, 0.96f));
        diamond3D(ob, 0, 0, 0, 0.044 * size, 0xFFFFFFFF);
        // Primary & counter-tilted gyroscopic rings
        for (int g = 0; g < 2; g++) {
            Body rb = new Body(vc, pose, rel, time * (g == 0 ? 2.4 : -2.9), g == 0 ? 0.35 : -0.55, 0);
            double r = (g == 0 ? 0.175 : 0.145) * size;
            for (int i = 0; i < 16; i++) {
                double a0 = Math.PI * 2 * i / 16.0;
                double a1 = Math.PI * 2 * (i + 1) / 16.0;
                ring(rb, a0, a1, 0, r * 0.88, r,
                        Geo.alpha(color(i / 16f + g * 0.5f, time), 0.84f),
                        Geo.alpha(color((i + 1) / 16f + g * 0.5f, time), 0.84f), false);
            }
        }
        int idx = 0, total = orbTrail.size();
        for (Vec3 t : orbTrail) {
            idx++;
            float k = (float) idx / Math.max(1, total);
            Vec3 tr = t.subtract(cam);
            Body tb = new Body(vc, pose, tr, time * 1.2 + idx, 0, 0);
            diamond3D(tb, 0, 0, 0, 0.048 * size * k, Geo.alpha(color(k, time), 0.60f * k));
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
