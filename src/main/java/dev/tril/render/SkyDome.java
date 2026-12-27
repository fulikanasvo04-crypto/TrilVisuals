package dev.tril.render;

import dev.tril.config.Config;
import dev.tril.modules.Modules;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.level.material.FogType;

/**
 * Upgraded atmospheric 3D sky dome (36x72 smooth mesh):
 * Theme Gradient, Deep Space (dual-color Milky Way & nebula wisps),
 * Neon Sunset (glowing low sun halo & twilight bloom), Aurora (3 rippling curtains), and Custom.
 */
public final class SkyDome {
    private static final int RINGS = 36, SEGMENTS = 72;

    public static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        return Modules.SKY_SHADERS.enabled && mc.level != null
                && mc.gameRenderer.mainCamera().getFluidInCamera() == FogType.NONE;
    }

    public static boolean tintFog() {
        return active() && Modules.SKY_SHADERS.getBool("fogTint", true);
    }

    /** {horizon, mid, zenith}, scaled by brightness slider. */
    private static int[] palette() {
        var m = Modules.SKY_SHADERS;
        int custom = Geo.rgb(m.getFloat("r", 120), m.getFloat("g", 60), m.getFloat("b", 255));
        int[] c = switch (m.getInt("mode", 1)) {
            case 1 -> new int[]{0xFF211044, 0xFF0E0829, 0xFF02010B}; // Deep Space
            case 2 -> new int[]{0xFFFF8342, 0xFFC02A74, 0xFF1E0B4A}; // Neon Sunset
            case 3 -> new int[]{0xFF0B2536, 0xFF061B2A, 0xFF020712}; // Aurora
            case 4 -> new int[]{custom, Geo.lerp(custom, 0xFF070814, 0.48f), Geo.lerp(custom, 0xFF000000, 0.84f)}; // Custom
            default -> new int[]{Config.from(), Geo.lerp(Config.from(), Config.to(), 0.52f), Geo.lerp(Config.to(), 0xFF050616, 0.72f)}; // Theme
        };
        float k = 0.25f + 0.75f * m.getFloat("alpha", 75f) / 100f;
        return new int[]{
                Geo.lerp(0xFF000000, c[0], k),
                Geo.lerp(0xFF000000, c[1], k),
                Geo.lerp(0xFF000000, c[2], k)
        };
    }

    /** Horizon colour used by FogRendererMixin for seamless terrain blending. */
    public static int horizon() {
        return palette()[0];
    }

    public static void submit(LevelRenderContext ctx) {
        if (!active()) return;
        Minecraft mc = Minecraft.getInstance();
        var m = Modules.SKY_SHADERS;
        int mode = m.getInt("mode", 1);
        int[] c = palette();
        float radius = Math.max(256f, mc.options.getEffectiveRenderDistance() * 32f);
        int stars = m.getInt("stars", 140);
        float starBright = m.getFloat("starBright", 85f) / 100f;
        double speed = m.getFloat("speed", 1.0f);
        double time = (System.currentTimeMillis() % 10_000_000L) / 1000.0 * speed;

        ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), RenderTypes.debugFilledBox(), (pose, vc) -> {
            // Smooth multi-stop atmospheric dome
            for (int i = 0; i < RINGS; i++) {
                double e0 = -Math.PI / 2 + Math.PI * i / RINGS;
                double e1 = -Math.PI / 2 + Math.PI * (i + 1) / RINGS;
                for (int s = 0; s < SEGMENTS; s++) {
                    double a0 = Math.PI * 2 * s / SEGMENTS;
                    double a1 = Math.PI * 2 * (s + 1) / SEGMENTS;
                    int c00 = skyColor(c, mode, a0, e0, time);
                    int c10 = skyColor(c, mode, a1, e0, time);
                    int c11 = skyColor(c, mode, a1, e1, time);
                    int c01 = skyColor(c, mode, a0, e1, time);
                    Geo.quad(vc, pose,
                            point(a0, e0, radius), c00,
                            point(a1, e0, radius), c10,
                            point(a1, e1, radius), c11,
                            point(a0, e1, radius), c01);
                }
            }

            // Neon Sunset glowing sun disc + layered atmospheric halo (mode 2)
            if (mode == 2) {
                double sunAz = 0.35 + time * 0.004;
                double sunEl = 0.14;
                float rSun = radius * 0.90f;
                drawSunHalo(vc, pose, sunAz, sunEl, rSun, 0.24, Geo.alpha(0xFFFF6B3D, 0.22f));
                drawSunHalo(vc, pose, sunAz, sunEl, rSun * 0.99f, 0.12, Geo.alpha(0xFFFFB15C, 0.42f));
                drawSunHalo(vc, pose, sunAz, sunEl, rSun * 0.98f, 0.052, 0xFFFFF2CC);
            }

            // Twinkling zenith-safe stars + subtle Milky Way cluster bias + cross-glint hero stars
            float rStar = radius * 0.95f;
            float starModeBoost = (mode == 2) ? 0.45f : 1.0f;
            for (int i = 0; i < stars; i++) {
                double az = i * 2.399963 + time * 0.006;
                double rawEl = (i * 0.6180339887) % 1.0;
                double el = Math.asin(0.05 + 0.93 * rawEl);
                boolean hero = (i % 19 == 0);
                float twinkle = (float) (0.45 + 0.55 * Math.sin(time * (1.1 + (i % 6) * 0.45) + i * 1.9));
                float alpha = Math.clamp(twinkle * starBright * starModeBoost * (hero ? 1.15f : 0.92f), 0f, 1f);
                // Fade out slightly right at horizon haze
                alpha *= (float) Math.clamp((el - 0.04) / 0.18, 0.0, 1.0);
                if (alpha <= 0.02f) continue;

                double h = (hero ? 0.0042 : 0.0014 + (i % 4) * 0.00055);
                double w = h / Math.max(0.18, Math.cos(el));
                int tint = switch (i % 9) {
                    case 0, 3 -> 0xFFA5D8FF; // cool blue
                    case 1 -> 0xFFFFE5B8;    // warm gold
                    case 4 -> 0xFFF2C6FF;    // pale lavender
                    default -> 0xFFF8F9FF;   // pure white
                };
                int col = Geo.alpha(tint, alpha);
                Geo.quad(vc, pose,
                        point(az - w, el, rStar), col,
                        point(az, el - h, rStar), col,
                        point(az + w, el, rStar), col,
                        point(az, el + h, rStar), col);

                // Soft cross glint rays on hero stars
                if (hero) {
                    int rayCol = Geo.alpha(tint, alpha * 0.42f);
                    int tipCol = tint & 0x00FFFFFF;
                    double ray = h * 3.1;
                    double rayW = ray / Math.max(0.18, Math.cos(el));
                    Geo.quad(vc, pose,
                            point(az - rayW, el, rStar), tipCol,
                            point(az, el - h * 0.55, rStar), rayCol,
                            point(az + rayW, el, rStar), tipCol,
                            point(az, el + h * 0.55, rStar), rayCol);
                    Geo.quad(vc, pose,
                            point(az - w * 0.55, el, rStar), rayCol,
                            point(az, el - ray, rStar), tipCol,
                            point(az + w * 0.55, el, rStar), rayCol,
                            point(az, el + ray, rStar), tipCol);
                }
            }

            // Three-layer rippling Aurora Borealis curtains (mode 3)
            if (mode == 3) {
                float ra = radius * 0.91f;
                int strips = 64;
                int[][] bands = {
                        {0xFF1BF7A5, 0xFF38BDF8, 0xFF7C3AED},
                        {0xFF34D399, 0xFF06B6D4, 0xFFA855F7},
                        {0xFF6EE7B7, 0xFF818CF8, 0xFFEC4899}
                };
                for (int band = 0; band < 3; band++) {
                    double baseEl = 0.20 + band * 0.13;
                    for (int s = 0; s < strips; s++) {
                        double a0 = Math.PI * 2 * s / strips;
                        double a1 = Math.PI * 2 * (s + 1) / strips;
                        double w0 = baseEl + Math.sin(a0 * 3 + time * (0.38 + band * 0.1) + band * 1.9) * 0.085
                                + Math.cos(a0 * 5 - time * 0.25) * 0.03;
                        double w1 = baseEl + Math.sin(a1 * 3 + time * (0.38 + band * 0.1) + band * 1.9) * 0.085
                                + Math.cos(a1 * 5 - time * 0.25) * 0.03;
                        double h0 = 0.24 + 0.09 * Math.sin(a0 * 4 - time * 0.55 + band);
                        double h1 = 0.24 + 0.09 * Math.sin(a1 * 4 - time * 0.55 + band);
                        float sh0 = (float) Math.clamp(0.18 + 0.34 * (0.5 + 0.5 * Math.sin(a0 * 4 + time * 0.9 + band)), 0.05, 0.58);
                        float sh1 = (float) Math.clamp(0.18 + 0.34 * (0.5 + 0.5 * Math.sin(a1 * 4 + time * 0.9 + band)), 0.05, 0.58);
                        int bot0 = Geo.alpha(Geo.lerp(bands[band][0], bands[band][1], (float) (0.5 + 0.5 * Math.sin(a0 * 2 + time * 0.3))), sh0);
                        int bot1 = Geo.alpha(Geo.lerp(bands[band][0], bands[band][1], (float) (0.5 + 0.5 * Math.sin(a1 * 2 + time * 0.3))), sh1);
                        int mid0 = Geo.alpha(bands[band][2], sh0 * 0.38f);
                        int mid1 = Geo.alpha(bands[band][2], sh1 * 0.38f);
                        int topCol = bands[band][2] & 0x00FFFFFF;

                        // Lower luminous curtain
                        Geo.quad(vc, pose,
                                point(a0, w0, ra), bot0,
                                point(a1, w1, ra), bot1,
                                point(a1, w1 + h1 * 0.45, ra), mid1,
                                point(a0, w0 + h0 * 0.45, ra), mid0);
                        // Upper soft feather fade
                        Geo.quad(vc, pose,
                                point(a0, w0 + h0 * 0.45, ra), mid0,
                                point(a1, w1 + h1 * 0.45, ra), mid1,
                                point(a1, w1 + h1, ra), topCol,
                                point(a0, w0 + h0, ra), topCol);
                    }
                }
            }
        });
    }

    private static void drawSunHalo(com.mojang.blaze3d.vertex.VertexConsumer vc,
                                    com.mojang.blaze3d.vertex.PoseStack.Pose pose,
                                    double az, double el, float r, double angRad, int col) {
        int segs = 24;
        float[] center = point(az, el, r);
        double w = angRad / Math.max(0.25, Math.cos(el));
        for (int i = 0; i < segs; i++) {
            double a0 = Math.PI * 2 * i / segs;
            double a1 = Math.PI * 2 * (i + 1) / segs;
            float[] p0 = point(az + Math.cos(a0) * w, el + Math.sin(a0) * angRad, r);
            float[] p1 = point(az + Math.cos(a1) * w, el + Math.sin(a1) * angRad, r);
            int outer = col & 0x00FFFFFF;
            Geo.quad(vc, pose, center, col, p0, outer, p1, outer, center, col);
        }
    }

    private static int skyColor(int[] c, int mode, double az, double el, double time) {
        float t = (float) Math.clamp(Math.sin(el) / 0.88, 0.0, 1.0);
        int base = t < 0.42f
                ? Geo.lerp(c[0], c[1], t / 0.42f)
                : Geo.lerp(c[1], c[2], (t - 0.42f) / 0.58f);

        // Soft horizon atmospheric haze for seamless terrain blending
        if (el > -0.08 && el < 0.24) {
            float h = 1f - Math.abs((float) (el - 0.02)) / 0.22f;
            base = Geo.lerp(base, c[0], Math.clamp(h * 0.35f, 0f, 0.35f));
        }

        if (mode == 1 && el > 0.02) { // Deep Space: dual-color Milky Way & nebula wisps
            double mw = Math.sin(az * 0.9 - el * 1.45 + time * 0.015);
            float milky = (float) Math.pow(Math.max(0.0, 1.0 - Math.abs(mw) * 1.75), 2.3);
            double nebA = 0.5 + 0.5 * Math.sin(az * 2.2 + time * 0.04) * Math.cos(el * 3.1 - time * 0.025);
            double nebB = 0.5 + 0.5 * Math.cos(az * 3.1 - el * 2.0 + time * 0.03);
            base = Geo.lerp(base, 0xFF6B2FA8, milky * 0.42f);
            base = Geo.lerp(base, 0xFF1E5C9E, (float) nebA * milky * 0.38f);
            base = Geo.lerp(base, 0xFF16A0B8, (float) (nebB * milky * 0.16));
        } else if (mode == 2 && el > -0.12 && el < 0.48) { // Neon Sunset horizon scatter
            float band = 1f - Math.abs((float) (el - 0.06)) / 0.42f;
            float sunSide = (float) Math.pow(0.5 + 0.5 * Math.cos(az - (0.35 + time * 0.004)), 1.6);
            base = Geo.lerp(base, 0xFFFF9C4A, Math.clamp(band * sunSide * 0.62f, 0f, 0.62f));
            base = Geo.lerp(base, 0xFFD93682, Math.clamp(band * (1f - sunSide * 0.5f) * 0.25f, 0f, 0.28f));
        } else if (mode == 3 && el > 0.06) { // Aurora ambient upper sky reflection
            float wave = (float) (0.5 + 0.5 * Math.sin(az * 3.0 + time * 0.38));
            base = Geo.lerp(base, 0xFF0E7A66, wave * (float) Math.sin(el) * 0.28f);
        } else if ((mode == 0 || mode == 4) && el > 0.08) { // Subtle drifting sheen for Theme & Custom
            float shimmer = (float) (0.5 + 0.5 * Math.sin(az * 2.0 + el * 2.5 + time * 0.12));
            base = Geo.lerp(base, mode == 0 ? Config.to() : c[0], shimmer * (float) Math.sin(el) * 0.14f);
        }
        return base;
    }

    private static float[] point(double az, double el, float r) {
        return new float[]{
                (float) (Math.cos(az) * Math.cos(el)) * r,
                (float) Math.sin(el) * r,
                (float) (Math.sin(az) * Math.cos(el)) * r
        };
    }
}
