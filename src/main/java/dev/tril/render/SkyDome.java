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

    public static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        return (Modules.SKY_SHADERS.enabled || Modules.CUSTOM_WORLD.enabled) && mc.level != null
                && mc.gameRenderer.mainCamera().getFluidInCamera() == FogType.NONE;
    }

    public static boolean tintFog() {
        return active() && ((Modules.SKY_SHADERS.enabled && Modules.SKY_SHADERS.getBool("fogTint", true)) || (Modules.CUSTOM_WORLD.enabled && Modules.CUSTOM_WORLD.getBool("fog", true)));
    }

    /** {horizon, mid, zenith}, scaled by brightness slider. */
    private static int[] palette() {
        if (Modules.CUSTOM_WORLD.enabled) {
            var cw = Modules.CUSTOM_WORLD;
            int custom = Geo.rgb(cw.getFloat("r", 130), cw.getFloat("g", 75), cw.getFloat("b", 255));
            return switch (cw.getInt("sky", 0)) {
                case 1 -> new int[]{0xFFFF8647, 0xFFCC2A78, 0xFF1A0A47};
                case 2 -> new int[]{0xFF0B2B3D, 0xFF061B2E, 0xFF020714};
                case 3 -> new int[]{0xFFFF9EC7, 0xFF6B3F8E, 0xFF18113E};
                case 4 -> new int[]{custom, Geo.lerp(custom, 0xFF070814, 0.48f), Geo.lerp(custom, 0xFF000000, 0.84f)};
                default -> new int[]{0xFF23104C, 0xFF0B0726, 0xFF02010A};
            };
        }
        var m = Modules.SKY_SHADERS;
        int custom = Geo.rgb(m.getFloat("r", 120), m.getFloat("g", 60), m.getFloat("b", 255));
        int[] c = switch (m.getInt("mode", 1)) {
            case 1 -> new int[]{0xFF23104C, 0xFF0B0726, 0xFF02010A}; // Deep Space
            case 2 -> new int[]{0xFFFF8647, 0xFFCC2A78, 0xFF1A0A47}; // Neon Sunset
            case 3 -> new int[]{0xFF0B2B3D, 0xFF061B2E, 0xFF020714}; // Aurora
            case 4 -> new int[]{custom, Geo.lerp(custom, 0xFF070814, 0.48f), Geo.lerp(custom, 0xFF000000, 0.84f)}; // Custom
            case 5 -> new int[]{0xFFFF9EC7, 0xFF6B3F8E, 0xFF18113E}; // Sakura Dusk
            default -> new int[]{Config.from(), Geo.lerp(Config.from(), Config.to(), 0.52f), Geo.lerp(Config.to(), 0xFF050616, 0.72f)}; // Theme
        };
        float k = 0.25f + 0.75f * m.getFloat("alpha", 80f) / 100f;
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
        int mode = Modules.CUSTOM_WORLD.enabled ? switch (Modules.CUSTOM_WORLD.getInt("sky", 0)) {
            case 1 -> 2; case 2 -> 3; case 3 -> 5; case 4 -> 4; default -> 1;
        } : m.getInt("mode", 1);
        int[] c = palette();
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
            // Smooth multi-stop atmospheric dome
            for (int i = 0; i < RINGS; i++) {
                double e0 = -Math.PI / 2 + Math.PI * i / RINGS;
                double e1 = -Math.PI / 2 + Math.PI * (i + 1) / RINGS;
                for (int s = 0; s < SEGMENTS; s++) {
                    double a0 = Math.PI * 2 * s / SEGMENTS;
                    double a1 = Math.PI * 2 * (s + 1) / SEGMENTS;
                    Geo.quad(vc, pose,
                            point(a0, e0, radius), skyColor(c, mode, a0, e0, time, nebula),
                            point(a1, e0, radius), skyColor(c, mode, a1, e0, time, nebula),
                            point(a1, e1, radius), skyColor(c, mode, a1, e1, time, nebula),
                            point(a0, e1, radius), skyColor(c, mode, a0, e1, time, nebula));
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
                    case 4 -> c[0];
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
                    case 0, 3 -> 0xFF9ED4FF; // cool blue
                    case 1 -> 0xFFFFE5B8;    // warm gold
                    case 4 -> mode == 5 ? 0xFFFFC2E5 : 0xFFF2C6FF; // rose / lavender
                    default -> 0xFFF8FAFF;   // pure white
                };
                int col = Geo.alpha(tint, alpha);
                Geo.quad(vc, pose,
                        point(az - w, el, rStar), col,
                        point(az, el - h, rStar), col,
                        point(az + w, el, rStar), col,
                        point(az, el + h, rStar), col);

                if (hero) {
                    int rayCol = Geo.alpha(tint, alpha * 0.48f);
                    int tipCol = tint & 0x00FFFFFF;
                    double ray = h * 3.8;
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

            // Animated shooting stars (meteors) streaking smoothly across the sky
            if (shooting && mode != 2) {
                drawShootingStars(vc, pose, radius * 0.92f, time, mode, c);
            }

            // Four-layer rippling Aurora Borealis curtains with vertical luminous rays (mode 3)
            if (mode == 3) {
                float ra = radius * 0.91f;
                int strips = 72;
                int[][] bands = {
                        {0xFF19FFA8, 0xFF38BDF8, 0xFF7C3AED},
                        {0xFF34D399, 0xFF06B6D4, 0xFFA855F7},
                        {0xFF6EE7B7, 0xFF818CF8, 0xFFEC4899},
                        {0xFF2DD4BF, 0xFF60A5FA, 0xFFC084FC}
                };
                for (int band = 0; band < bands.length; band++) {
                    double baseEl = 0.16 + band * 0.11;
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
                        int bot0 = Geo.alpha(Geo.lerp(bands[band][0], bands[band][1], (float) (0.5 + 0.5 * Math.sin(a0 * 2 + time * 0.3))), sh0);
                        int bot1 = Geo.alpha(Geo.lerp(bands[band][0], bands[band][1], (float) (0.5 + 0.5 * Math.sin(a1 * 2 + time * 0.3))), sh1);
                        int mid0 = Geo.alpha(bands[band][2], sh0 * 0.42f);
                        int mid1 = Geo.alpha(bands[band][2], sh1 * 0.42f);
                        int topCol = bands[band][2] & 0x00FFFFFF;

                        Geo.quad(vc, pose,
                                point(a0, w0, ra), bot0,
                                point(a1, w1, ra), bot1,
                                point(a1, w1 + h1 * 0.46, ra), mid1,
                                point(a0, w0 + h0 * 0.46, ra), mid0);
                        Geo.quad(vc, pose,
                                point(a0, w0 + h0 * 0.46, ra), mid0,
                                point(a1, w1 + h1 * 0.46, ra), mid1,
                                point(a1, w1 + h1, ra), topCol,
                                point(a0, w0 + h0, ra), topCol);
                    }
                }
            }
        });
    }

    private static void drawOrbHalo(VertexConsumer vc, PoseStack.Pose pose,
                                    double az, double el, float r, double angRad, int col) {
        int segs = 28;
        float[] center = point(az, el, r);
        double w = angRad / Math.max(0.25, Math.cos(el));
        int outer = col & 0x00FFFFFF;
        for (int i = 0; i < segs; i++) {
            double a0 = Math.PI * 2 * i / segs;
            double a1 = Math.PI * 2 * (i + 1) / segs;
            float[] p0 = point(az + Math.cos(a0) * w, el + Math.sin(a0) * angRad, r);
            float[] p1 = point(az + Math.cos(a1) * w, el + Math.sin(a1) * angRad, r);
            Geo.quad(vc, pose, center, col, p0, outer, p1, outer, center, col);
        }
    }

    private static void drawSunRays(VertexConsumer vc, PoseStack.Pose pose,
                                    double az, double el, float r, double time, int cInner, int cOuter) {
        int rays = 10;
        for (int i = 0; i < rays; i++) {
            double ang = i * (Math.PI * 2 / rays) + time * 0.04;
            double spread = 0.045 + 0.015 * Math.sin(time * 0.7 + i * 2.1);
            double len = 0.34 + 0.14 * Math.sin(time * 0.9 + i * 1.7);
            double dx0 = Math.cos(ang - spread) * len, dy0 = Math.sin(ang - spread) * len;
            double dx1 = Math.cos(ang + spread) * len, dy1 = Math.sin(ang + spread) * len;
            float[] origin = point(az, el, r);
            float[] p0 = point(az + dx0, el + dy0 * 0.72, r);
            float[] p1 = point(az + dx1, el + dy1 * 0.72, r);
            int base = Geo.alpha(i % 2 == 0 ? cInner : cOuter, 0.16f);
            int tip = cOuter & 0x00FFFFFF;
            Geo.quad(vc, pose, origin, base, p0, tip, p1, tip, origin, base);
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
            Geo.quad(vc, pose,
                    point(az - halfW, el, r), clear,
                    point(az, el - halfH, r), col,
                    point(az + halfW, el, r), clear,
                    point(az, el + halfH, r), Geo.alpha(litCol, 0.20f));
        }
    }

    private static void drawShootingStars(VertexConsumer vc, PoseStack.Pose pose, float r, double time, int mode, int[] c) {
        int count = 4;
        int tint = switch (mode) {
            case 5 -> 0xFFFFC9E8;
            case 3 -> 0xFF7CF7D4;
            case 0 -> Config.from();
            case 4 -> c[0];
            default -> 0xFFCBE4FF;
        };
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
            int tailCol = tint & 0x00FFFFFF;
            Geo.quad(vc, pose,
                    point(tailAz, tailEl, r), tailCol,
                    point(headAz - w, headEl - 0.002, r), midCol,
                    point(headAz, headEl, r), headCol,
                    point(headAz + w, headEl + 0.002, r), midCol);
        }
    }

    private static int skyColor(int[] c, int mode, double az, double el, double time, float nebula) {
        float t = (float) Math.clamp(Math.sin(el) / 0.88, 0.0, 1.0);
        int base = t < 0.42f
                ? Geo.lerp(c[0], c[1], t / 0.42f)
                : Geo.lerp(c[1], c[2], (t - 0.42f) / 0.58f);

        if (el > -0.08 && el < 0.26) {
            float h = 1f - Math.abs((float) (el - 0.02)) / 0.24f;
            base = Geo.lerp(base, c[0], Math.clamp(h * 0.38f, 0f, 0.38f));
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
            base = Geo.lerp(base, mode == 0 ? Config.to() : c[0], Math.clamp(shimmer * (float) Math.sin(el) * 0.28f * nebula, 0f, 0.48f));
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
