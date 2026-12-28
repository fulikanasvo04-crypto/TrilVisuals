package dev.tril.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.tril.config.Config;
import dev.tril.modules.Modules;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.level.material.FogType;

/**
 * High-fidelity atmospheric 3D sky dome (36x72 smooth mesh) with volumetric sun rays,
 * glowing lunar discs, 4-layer aurora curtains, dual-color Milky Way nebula wisps,
 * shooting stars/meteors, and a pastel Sakura Dusk preset.
 */
public final class SkyDome {
    private static final int RINGS = 36, SEGMENTS = 72;
    private static final int STRIDE = SEGMENTS + 1;
    private static final float[] UNIT_X = new float[(RINGS + 1) * STRIDE];
    private static final float[] UNIT_Y = new float[(RINGS + 1) * STRIDE];
    private static final float[] UNIT_Z = new float[(RINGS + 1) * STRIDE];
    private static final double[] EL_LUT = new double[RINGS + 1];
    private static final double[] AZ_LUT = new double[SEGMENTS + 1];
    private static final int[] DOME_COLORS = new int[(RINGS + 1) * STRIDE];
    private static final int[] PALETTE_BUF = new int[3];
    private static final float[] P0 = new float[3], P1 = new float[3], P2 = new float[3], P3 = new float[3];
    private static final int[][] AURORA_BANDS = {
            {0xFF19FFA8, 0xFF38BDF8, 0xFF7C3AED},
            {0xFF34D399, 0xFF06B6D4, 0xFFA855F7},
            {0xFF6EE7B7, 0xFF818CF8, 0xFFEC4899},
            {0xFF2DD4BF, 0xFF60A5FA, 0xFFC084FC}
    };

    static {
        for (int i = 0; i <= RINGS; i++) {
            double el = -Math.PI * 0.5 + Math.PI * i / RINGS;
            EL_LUT[i] = el;
            double cosEl = Math.cos(el), sinEl = Math.sin(el);
            int row = i * STRIDE;
            for (int s = 0; s <= SEGMENTS; s++) {
                double az = Math.PI * 2.0 * s / SEGMENTS;
                AZ_LUT[s] = az;
                UNIT_X[row + s] = (float) (Math.cos(az) * cosEl);
                UNIT_Y[row + s] = (float) sinEl;
                UNIT_Z[row + s] = (float) (Math.sin(az) * cosEl);
            }
        }
    }

    public static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        return (Modules.SKY_SHADERS.enabled || Modules.CUSTOM_WORLD.enabled) && mc.level != null
                && mc.gameRenderer.mainCamera().getFluidInCamera() == FogType.NONE;
    }

    public static boolean tintFog() {
        return active() && ((Modules.SKY_SHADERS.enabled && Modules.SKY_SHADERS.getBool("fogTint", true)) || (Modules.CUSTOM_WORLD.enabled && Modules.CUSTOM_WORLD.getBool("fog", true)));
    }

    /** {horizon, mid, zenith}, scaled by brightness slider; reuses PALETTE_BUF to avoid GC churn. */
    private static int[] palette() {
        if (Modules.CUSTOM_WORLD.enabled) {
            var cw = Modules.CUSTOM_WORLD;
            int custom = Geo.rgb(cw.getFloat("r", 130), cw.getFloat("g", 75), cw.getFloat("b", 255));
            switch (cw.getInt("sky", 0)) {
                case 1 -> { PALETTE_BUF[0] = 0xFFFF8647; PALETTE_BUF[1] = 0xFFCC2A78; PALETTE_BUF[2] = 0xFF1A0A47; }
                case 2 -> { PALETTE_BUF[0] = 0xFF0B2B3D; PALETTE_BUF[1] = 0xFF061B2E; PALETTE_BUF[2] = 0xFF020714; }
                case 3 -> { PALETTE_BUF[0] = 0xFFFF9EC7; PALETTE_BUF[1] = 0xFF6B3F8E; PALETTE_BUF[2] = 0xFF18113E; }
                case 4 -> {
                    PALETTE_BUF[0] = custom;
                    PALETTE_BUF[1] = Geo.lerp(custom, 0xFF070814, 0.48f);
                    PALETTE_BUF[2] = Geo.lerp(custom, 0xFF000000, 0.84f);
                }
                default -> { PALETTE_BUF[0] = 0xFF23104C; PALETTE_BUF[1] = 0xFF0B0726; PALETTE_BUF[2] = 0xFF02010A; }
            }
            return PALETTE_BUF;
        }
        var m = Modules.SKY_SHADERS;
        int custom = Geo.rgb(m.getFloat("r", 120), m.getFloat("g", 60), m.getFloat("b", 255));
        int c0, c1, c2;
        switch (m.getInt("mode", 1)) {
            case 1 -> { c0 = 0xFF23104C; c1 = 0xFF0B0726; c2 = 0xFF02010A; } // Deep Space
            case 2 -> { c0 = 0xFFFF8647; c1 = 0xFFCC2A78; c2 = 0xFF1A0A47; } // Neon Sunset
            case 3 -> { c0 = 0xFF0B2B3D; c1 = 0xFF061B2E; c2 = 0xFF020714; } // Aurora
            case 4 -> { c0 = custom; c1 = Geo.lerp(custom, 0xFF070814, 0.48f); c2 = Geo.lerp(custom, 0xFF000000, 0.84f); } // Custom
            case 5 -> { c0 = 0xFFFF9EC7; c1 = 0xFF6B3F8E; c2 = 0xFF18113E; } // Sakura Dusk
            default -> {
                c0 = Config.from();
                c1 = Geo.lerp(c0, Config.to(), 0.52f);
                c2 = Geo.lerp(Config.to(), 0xFF050616, 0.72f);
            } // Theme
        }
        float k = 0.25f + 0.75f * m.getFloat("alpha", 80f) / 100f;
        PALETTE_BUF[0] = Geo.lerp(0xFF000000, c0, k);
        PALETTE_BUF[1] = Geo.lerp(0xFF000000, c1, k);
        PALETTE_BUF[2] = Geo.lerp(0xFF000000, c2, k);
        return PALETTE_BUF;
    }

    /** Horizon colour used by FogRendererMixin for seamless terrain blending. */
    public static int horizon() {
        return palette()[0];
    }

    public static void submit(LevelRenderContext ctx) {
        if (!active()) return;
        Minecraft mc = Minecraft.getInstance();
        var m = Modules.SKY_SHADERS;
        int mode = Modules.CUSTOM_WORLD.enabled ? switch (Modules.CUSTOM_WORLD.getInt("sky", 0)) {
            case 1 -> 2; case 2 -> 3; case 3 -> 5; case 4 -> 4; default -> 1;
        } : m.getInt("mode", 1);
        int[] c = palette();
        int p0 = c[0], p1 = c[1], p2 = c[2];
        float radius = Math.max(256f, mc.options.getEffectiveRenderDistance() * 32f);
        int stars = Modules.CUSTOM_WORLD.enabled ? Modules.CUSTOM_WORLD.getInt("stars", 220) : m.getInt("stars", 180);
        float starBright = m.getFloat("starBright", 95f) / 100f;
        boolean shooting = m.getBool("shooting", true);
        float nebula = Modules.CUSTOM_WORLD.enabled
                ? Math.clamp(Modules.CUSTOM_WORLD.getFloat("nebula", 75f) / 100f, 0f, 1.5f)
                : 1.0f;
        double speed = m.getFloat("speed", 1.0f);
        double time = (System.currentTimeMillis() % 10_000_000L) / 1000.0 * speed;

        ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), RenderTypes.debugFilledBox(), (pose, vc) -> {
            // Compute each dome vertex colour once (instead of 4x per quad) using precomputed LUTs
            for (int i = 0; i <= RINGS; i++) {
                double el = EL_LUT[i];
                int row = i * STRIDE;
                for (int s = 0; s < SEGMENTS; s++) {
                    DOME_COLORS[row + s] = skyColor(p0, p1, p2, mode, AZ_LUT[s], el, time, nebula);
                }
                DOME_COLORS[row + SEGMENTS] = DOME_COLORS[row];
            }

            // Smooth multi-stop atmospheric dome with zero float[] allocations & zero trig per frame
            for (int i = 0; i < RINGS; i++) {
                int r0 = i * STRIDE;
                int r1 = r0 + STRIDE;
                for (int s = 0; s < SEGMENTS; s++) {
                    int i00 = r0 + s, i10 = i00 + 1;
                    int i01 = r1 + s, i11 = i01 + 1;
                    Geo.quadRaw(vc, pose,
                            UNIT_X[i00] * radius, UNIT_Y[i00] * radius, UNIT_Z[i00] * radius, DOME_COLORS[i00],
                            UNIT_X[i10] * radius, UNIT_Y[i10] * radius, UNIT_Z[i10] * radius, DOME_COLORS[i10],
                            UNIT_X[i11] * radius, UNIT_Y[i11] * radius, UNIT_Z[i11] * radius, DOME_COLORS[i11],
                            UNIT_X[i01] * radius, UNIT_Y[i01] * radius, UNIT_Z[i01] * radius, DOME_COLORS[i01]);
                }
            }

            // Celestial body: Sun with volumetric crepuscular rays (Sunset) or luminous Moon (Space / Sakura / Theme)
            if (mode == 2) {
                double sunAz = 0.35 + time * 0.004;
                double sunEl = 0.14;
                float rSun = radius * 0.90f;
                drawSunRays(vc, pose, sunAz, sunEl, rSun * 1.01f, time, 0xFFFFAE63, 0xFFFF5E8A);
                drawOrbHalo(vc, pose, sunAz, sunEl, rSun, 0.30, Geo.alpha(0xFFFF6B3D, 0.18f));
                drawOrbHalo(vc, pose, sunAz, sunEl, rSun * 0.99f, 0.15, Geo.alpha(0xFFFFB866, 0.44f));
                drawOrbHalo(vc, pose, sunAz, sunEl, rSun * 0.98f, 0.056, 0xFFFFF5D6);
            } else if (mode == 1 || mode == 5 || mode == 0 || mode == 4) {
                double moonAz = (mode == 5 ? 0.55 : -1.1) + time * 0.003;
                double moonEl = mode == 5 ? 0.24 : 0.46;
                float rMoon = radius * 0.91f;
                int haloCol = switch (mode) {
                    case 5 -> 0xFFFFA8D5;
                    case 0 -> Config.from();
                    case 4 -> p0;
                    default -> 0xFF9AC8FF;
                };
                drawOrbHalo(vc, pose, moonAz, moonEl, rMoon, 0.20, Geo.alpha(haloCol, 0.16f));
                drawOrbHalo(vc, pose, moonAz, moonEl, rMoon * 0.99f, 0.095, Geo.alpha(Geo.lerp(haloCol, 0xFFFFFFFF, 0.55f), 0.36f));
                drawOrbHalo(vc, pose, moonAz, moonEl, rMoon * 0.98f, 0.036, 0xFFF7FAFF);
            }

            // Drifting translucent cloud wisps near the horizon for Sunset & Sakura Dusk
            if (mode == 2 || mode == 5) {
                drawCloudWisps(vc, pose, radius * 0.93f, time,
                        mode == 5 ? 0xFFFFC1DE : 0xFFFF9A62,
                        mode == 5 ? 0xFF9B5DE5 : 0xFFD93682);
            }

            // Twinkling zenith-safe stars + subtle temperature tints + crisp cross-glint hero stars
            float rStar = radius * 0.95f;
            float starModeBoost = (mode == 2) ? 0.50f : (mode == 5 ? 0.85f : 1.0f);
            for (int i = 0; i < stars; i++) {
                double az = i * 2.399963 + time * 0.006;
                double rawEl = (i * 0.6180339887) % 1.0;
                double el = Math.asin(0.05 + 0.93 * rawEl);
                boolean hero = (i % 15 == 0);
                float twinkle = (float) (0.42 + 0.58 * Math.sin(time * (1.1 + (i % 6) * 0.45) + i * 1.9));
                float alpha = Math.clamp(twinkle * starBright * starModeBoost * (hero ? 1.2f : 0.94f), 0f, 1f);
                alpha *= (float) Math.clamp((el - 0.04) / 0.18, 0.0, 1.0);
                if (alpha <= 0.02f) continue;

                double h = (hero ? 0.0046 : 0.0014 + (i % 4) * 0.00058);
                double w = h / Math.max(0.18, Math.cos(el));
                int tint = switch (i % 9) {
                    case 0, 3 -> 0xFF9ED4FF;
                    case 1 -> 0xFFFFE5B8;
                    case 4 -> mode == 5 ? 0xFFFFC2E5 : 0xFFF2C6FF;
                    default -> 0xFFF8FAFF;
                };
                int col = Geo.alpha(tint, alpha);
                pointInto(az - w, el, rStar, P0);
                pointInto(az, el - h, rStar, P1);
                pointInto(az + w, el, rStar, P2);
                pointInto(az, el + h, rStar, P3);
                Geo.quadRaw(vc, pose,
                        P0[0], P0[1], P0[2], col,
                        P1[0], P1[1], P1[2], col,
                        P2[0], P2[1], P2[2], col,
                        P3[0], P3[1], P3[2], col);

                if (hero) {
                    int rayCol = Geo.alpha(tint, alpha * 0.48f);
                    int tipCol = tint & 0x00FFFFFF;
                    double ray = h * 3.8;
                    double rayW = ray / Math.max(0.18, Math.cos(el));
                    pointInto(az - rayW, el, rStar, P0);
                    pointInto(az, el - h * 0.55, rStar, P1);
                    pointInto(az + rayW, el, rStar, P2);
                    pointInto(az, el + h * 0.55, rStar, P3);
                    Geo.quadRaw(vc, pose,
                            P0[0], P0[1], P0[2], tipCol,
                            P1[0], P1[1], P1[2], rayCol,
                            P2[0], P2[1], P2[2], tipCol,
                            P3[0], P3[1], P3[2], rayCol);
                    pointInto(az - w * 0.55, el, rStar, P0);
                    pointInto(az, el - ray, rStar, P1);
                    pointInto(az + w * 0.55, el, rStar, P2);
                    pointInto(az, el + ray, rStar, P3);
                    Geo.quadRaw(vc, pose,
                            P0[0], P0[1], P0[2], rayCol,
                            P1[0], P1[1], P1[2], tipCol,
                            P2[0], P2[1], P2[2], rayCol,
                            P3[0], P3[1], P3[2], tipCol);
                }
            }

            // Animated shooting stars (meteors) streaking smoothly across the sky
            if (shooting && mode != 2) {
                drawShootingStars(vc, pose, radius * 0.92f, time, mode, p0);
            }

            // Four-layer rippling Aurora Borealis curtains with vertical luminous rays (mode 3)
            if (mode == 3) {
                float ra = radius * 0.91f;
                int strips = 72;
                for (int band = 0; band < AURORA_BANDS.length; band++) {
                    int[] bCols = AURORA_BANDS[band];
                    double baseEl = 0.16 + band * 0.11;
                    int topCol = bCols[2] & 0x00FFFFFF;
                    for (int s = 0; s < strips; s++) {
                        double a0 = Math.PI * 2 * s / strips;
                        double a1 = Math.PI * 2 * (s + 1) / strips;
                        double w0 = baseEl + Math.sin(a0 * 3 + time * (0.38 + band * 0.08) + band * 1.9) * 0.085
                                + Math.cos(a0 * 5 - time * 0.25) * 0.032;
                        double w1 = baseEl + Math.sin(a1 * 3 + time * (0.38 + band * 0.08) + band * 1.9) * 0.085
                                + Math.cos(a1 * 5 - time * 0.25) * 0.032;
                        double h0 = 0.25 + 0.10 * Math.sin(a0 * 4 - time * 0.55 + band);
                        double h1 = 0.25 + 0.10 * Math.sin(a1 * 4 - time * 0.55 + band);
                        double ray0 = 0.65 + 0.35 * Math.sin(a0 * 14 + time * 1.1 + band * 2.3);
                        double ray1 = 0.65 + 0.35 * Math.sin(a1 * 14 + time * 1.1 + band * 2.3);
                        float sh0 = (float) Math.clamp((0.20 + 0.36 * (0.5 + 0.5 * Math.sin(a0 * 4 + time * 0.9 + band))) * ray0, 0.04, 0.62);
                        float sh1 = (float) Math.clamp((0.20 + 0.36 * (0.5 + 0.5 * Math.sin(a1 * 4 + time * 0.9 + band))) * ray1, 0.04, 0.62);
                        int bot0 = Geo.alpha(Geo.lerp(bCols[0], bCols[1], (float) (0.5 + 0.5 * Math.sin(a0 * 2 + time * 0.3))), sh0);
                        int bot1 = Geo.alpha(Geo.lerp(bCols[0], bCols[1], (float) (0.5 + 0.5 * Math.sin(a1 * 2 + time * 0.3))), sh1);
                        int mid0 = Geo.alpha(bCols[2], sh0 * 0.42f);
                        int mid1 = Geo.alpha(bCols[2], sh1 * 0.42f);

                        pointInto(a0, w0, ra, P0);
                        pointInto(a1, w1, ra, P1);
                        pointInto(a1, w1 + h1 * 0.46, ra, P2);
                        pointInto(a0, w0 + h0 * 0.46, ra, P3);
                        Geo.quadRaw(vc, pose,
                                P0[0], P0[1], P0[2], bot0,
                                P1[0], P1[1], P1[2], bot1,
                                P2[0], P2[1], P2[2], mid1,
                                P3[0], P3[1], P3[2], mid0);
                        pointInto(a1, w1 + h1, ra, P0);
                        pointInto(a0, w0 + h0, ra, P1);
                        Geo.quadRaw(vc, pose,
                                P3[0], P3[1], P3[2], mid0,
                                P2[0], P2[1], P2[2], mid1,
                                P0[0], P0[1], P0[2], topCol,
                                P1[0], P1[1], P1[2], topCol);
                    }
                }
            }
        });
    }

    private static void drawOrbHalo(VertexConsumer vc, PoseStack.Pose pose,
                                    double az, double el, float r, double angRad, int col) {
        int segs = 28;
        pointInto(az, el, r, P0);
        double w = angRad / Math.max(0.25, Math.cos(el));
        int outer = col & 0x00FFFFFF;
        for (int i = 0; i < segs; i++) {
            double a0 = Math.PI * 2 * i / segs;
            double a1 = Math.PI * 2 * (i + 1) / segs;
            pointInto(az + Math.cos(a0) * w, el + Math.sin(a0) * angRad, r, P1);
            pointInto(az + Math.cos(a1) * w, el + Math.sin(a1) * angRad, r, P2);
            Geo.quadRaw(vc, pose,
                    P0[0], P0[1], P0[2], col,
                    P1[0], P1[1], P1[2], outer,
                    P2[0], P2[1], P2[2], outer,
                    P0[0], P0[1], P0[2], col);
        }
    }

    private static void drawSunRays(VertexConsumer vc, PoseStack.Pose pose,
                                    double az, double el, float r, double time, int cInner, int cOuter) {
        int rays = 10;
        pointInto(az, el, r, P0);
        int tip = cOuter & 0x00FFFFFF;
        for (int i = 0; i < rays; i++) {
            double ang = i * (Math.PI * 2 / rays) + time * 0.04;
            double spread = 0.045 + 0.015 * Math.sin(time * 0.7 + i * 2.1);
            double len = 0.34 + 0.14 * Math.sin(time * 0.9 + i * 1.7);
            double dx0 = Math.cos(ang - spread) * len, dy0 = Math.sin(ang - spread) * len;
            double dx1 = Math.cos(ang + spread) * len, dy1 = Math.sin(ang + spread) * len;
            pointInto(az + dx0, el + dy0 * 0.72, r, P1);
            pointInto(az + dx1, el + dy1 * 0.72, r, P2);
            int base = Geo.alpha(i % 2 == 0 ? cInner : cOuter, 0.16f);
            Geo.quadRaw(vc, pose,
                    P0[0], P0[1], P0[2], base,
                    P1[0], P1[1], P1[2], tip,
                    P2[0], P2[1], P2[2], tip,
                    P0[0], P0[1], P0[2], base);
        }
    }

    private static void drawCloudWisps(VertexConsumer vc, PoseStack.Pose pose, float r, double time, int litCol, int shadeCol) {
        int bands = 14;
        for (int i = 0; i < bands; i++) {
            double az = i * (Math.PI * 2 / bands) + time * 0.012 * (i % 2 == 0 ? 1.0 : 0.65);
            double el = 0.06 + (i % 4) * 0.068;
            double halfW = 0.18 + (i % 3) * 0.075;
            double halfH = 0.022 + (i % 2) * 0.012;
            int col = Geo.alpha(i % 2 == 0 ? litCol : shadeCol, 0.14f);
            int clear = col & 0x00FFFFFF;
            pointInto(az - halfW, el, r, P0);
            pointInto(az, el - halfH, r, P1);
            pointInto(az + halfW, el, r, P2);
            pointInto(az, el + halfH, r, P3);
            Geo.quadRaw(vc, pose,
                    P0[0], P0[1], P0[2], clear,
                    P1[0], P1[1], P1[2], col,
                    P2[0], P2[1], P2[2], clear,
                    P3[0], P3[1], P3[2], Geo.alpha(litCol, 0.20f));
        }
    }

    private static void drawShootingStars(VertexConsumer vc, PoseStack.Pose pose, float r, double time, int mode, int customHorizon) {
        int count = 4;
        int tint = switch (mode) {
            case 5 -> 0xFFFFC9E8;
            case 3 -> 0xFF7CF7D4;
            case 0 -> Config.from();
            case 4 -> customHorizon;
            default -> 0xFFCBE4FF;
        };
        int tailCol = tint & 0x00FFFFFF;
        for (int i = 0; i < count; i++) {
            double period = 5.5 + i * 2.1;
            double local = (time + i * 1.9) % period;
            if (local > 1.25) continue;
            float p = (float) (local / 1.25);
            float alpha = (float) Math.sin(p * Math.PI);
            double startAz = i * 1.57 + Math.floor((time + i * 1.9) / period) * 1.3;
            double startEl = 0.58 + (i % 3) * 0.11;
            double dirAz = 0.42, dirEl = -0.26;
            double headAz = startAz + dirAz * p;
            double headEl = startEl + dirEl * p;
            double tailAz = headAz - dirAz * 0.24;
            double tailEl = headEl - dirEl * 0.24;
            double w = 0.0045 / Math.max(0.25, Math.cos(headEl));
            int headCol = Geo.alpha(0xFFFFFFFF, alpha * 0.95f);
            int midCol = Geo.alpha(tint, alpha * 0.55f);
            pointInto(tailAz, tailEl, r, P0);
            pointInto(headAz - w, headEl - 0.002, r, P1);
            pointInto(headAz, headEl, r, P2);
            pointInto(headAz + w, headEl + 0.002, r, P3);
            Geo.quadRaw(vc, pose,
                    P0[0], P0[1], P0[2], tailCol,
                    P1[0], P1[1], P1[2], midCol,
                    P2[0], P2[1], P2[2], headCol,
                    P3[0], P3[1], P3[2], midCol);
        }
    }

    private static int skyColor(int c0, int c1, int c2, int mode, double az, double el, double time, float nebula) {
        float t = (float) Math.clamp(Math.sin(el) / 0.88, 0.0, 1.0);
        int base = t < 0.42f
                ? Geo.lerp(c0, c1, t / 0.42f)
                : Geo.lerp(c1, c2, (t - 0.42f) / 0.58f);

        if (el > -0.08 && el < 0.26) {
            float h = 1f - Math.abs((float) (el - 0.02)) / 0.24f;
            base = Geo.lerp(base, c0, Math.clamp(h * 0.38f, 0f, 0.38f));
        }

        if (mode == 1 && el > 0.02) { // Deep Space: dual-color Milky Way & nebula wisps
            double mw = Math.sin(az * 0.9 - el * 1.45 + time * 0.015);
            float milky = (float) Math.pow(Math.max(0.0, 1.0 - Math.abs(mw) * 1.65), 2.1);
            double nebA = 0.5 + 0.5 * Math.sin(az * 2.2 + time * 0.04) * Math.cos(el * 3.1 - time * 0.025);
            double nebB = 0.5 + 0.5 * Math.cos(az * 3.1 - el * 2.0 + time * 0.03);
            base = Geo.lerp(base, 0xFF7A32C2, Math.clamp(milky * 0.52f * nebula, 0f, 0.78f));
            base = Geo.lerp(base, 0xFF1F66B5, Math.clamp((float) nebA * milky * 0.45f * nebula, 0f, 0.68f));
            base = Geo.lerp(base, 0xFF18B0CA, Math.clamp((float) (nebB * milky * 0.22 * nebula), 0f, 0.42f));
        } else if (mode == 2 && el > -0.12 && el < 0.50) { // Neon Sunset horizon scatter
            float band = 1f - Math.abs((float) (el - 0.06)) / 0.44f;
            float sunSide = (float) Math.pow(0.5 + 0.5 * Math.cos(az - (0.35 + time * 0.004)), 1.5);
            base = Geo.lerp(base, 0xFFFFA552, Math.clamp(band * sunSide * 0.66f * (0.45f + 0.55f * nebula), 0f, 0.78f));
            base = Geo.lerp(base, 0xFFE03A88, Math.clamp(band * (1f - sunSide * 0.5f) * 0.30f * nebula, 0f, 0.42f));
        } else if (mode == 3 && el > 0.05) { // Aurora ambient upper sky reflection
            float wave = (float) (0.5 + 0.5 * Math.sin(az * 3.0 + time * 0.38));
            base = Geo.lerp(base, 0xFF0E8870, Math.clamp(wave * (float) Math.sin(el) * 0.36f * nebula, 0f, 0.55f));
        } else if (mode == 5 && el > -0.06 && el < 0.62) { // Sakura Dusk pastel clouds
            float glow = (float) (0.5 + 0.5 * Math.sin(az * 1.8 - el * 2.1 + time * 0.06));
            float horizonBand = (float) Math.clamp(1.0 - Math.abs(el - 0.12) / 0.50, 0.0, 1.0);
            base = Geo.lerp(base, 0xFFFF7EB6, Math.clamp(horizonBand * glow * 0.40f * nebula, 0f, 0.58f));
            base = Geo.lerp(base, 0xFF9F5CE8, Math.clamp((float) (Math.sin(el) * (1.0 - glow) * 0.32 * nebula), 0f, 0.48f));
        } else if ((mode == 0 || mode == 4) && el > 0.08) { // Theme / Custom nebula sheen
            float shimmer = (float) (0.5 + 0.5 * Math.sin(az * 2.0 + el * 2.5 + time * 0.12));
            base = Geo.lerp(base, mode == 0 ? Config.to() : c0, Math.clamp(shimmer * (float) Math.sin(el) * 0.28f * nebula, 0f, 0.48f));
        }
        return base;
    }

    private static void pointInto(double az, double el, float r, float[] out) {
        double cosEl = Math.cos(el);
        out[0] = (float) (Math.cos(az) * cosEl) * r;
        out[1] = (float) Math.sin(el) * r;
        out[2] = (float) (Math.sin(az) * cosEl) * r;
    }
}
