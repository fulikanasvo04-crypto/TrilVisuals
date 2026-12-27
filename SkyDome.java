package dev.tril.render;

import dev.tril.config.Config;
import dev.tril.modules.Modules;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.level.material.FogType;

/** Camera-centred 3D atmospheric sky dome: Theme Gradient, Deep Space (nebula + milky way), Neon Sunset, Aurora, Custom. */
public final class SkyDome {
    private static final int RINGS = 28, SEGMENTS = 56;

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
            case 1 -> new int[]{0xFF28124D, 0xFF140836, 0xFF03020E}; // Deep Space
            case 2 -> new int[]{0xFFFF7A2F, 0xFFC0266E, 0xFF2A0F5C}; // Neon Sunset
            case 3 -> new int[]{0xFF0D2838, 0xFF082230, 0xFF030A18}; // Aurora
            case 4 -> new int[]{custom, Geo.lerp(custom, 0xFF080914, 0.45f), Geo.lerp(custom, 0xFF000000, 0.80f)}; // Custom
            default -> new int[]{Config.from(), Geo.lerp(Config.from(), Config.to(), 0.55f), Geo.lerp(Config.to(), 0xFF060718, 0.65f)}; // Theme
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
            for (int i = 0; i < RINGS; i++) {
                double e0 = -Math.PI / 2 + Math.PI * i / RINGS, e1 = -Math.PI / 2 + Math.PI * (i + 1) / RINGS;
                for (int s = 0; s < SEGMENTS; s++) {
                    double a0 = Math.PI * 2 * s / SEGMENTS, a1 = Math.PI * 2 * (s + 1) / SEGMENTS;
                    int c00 = skyColor(c, mode, a0, e0, time);
                    int c10 = skyColor(c, mode, a1, e0, time);
                    int c11 = skyColor(c, mode, a1, e1, time);
                    int c01 = skyColor(c, mode, a0, e1, time);
                    Geo.quad(vc, pose, point(a0, e0, radius), c00, point(a1, e0, radius), c10,
                            point(a1, e1, radius), c11, point(a0, e1, radius), c01);
                }
            }

            // Twinkling stars
            float rStar = radius * 0.96f;
            for (int i = 0; i < stars; i++) {
                double az = i * 2.39996 + time * 0.008;
                double el = Math.asin(0.06 + 0.92 * ((i * 0.6180339887) % 1.0));
                float twinkle = (float) (0.4 + 0.6 * Math.sin(time * (1.2 + (i % 5) * 0.6) + i * 1.7));
                float alpha = Math.clamp(twinkle * starBright, 0f, 1f);
                double size = (0.0018 + (i % 4) * 0.0007) / Math.max(0.22, Math.cos(el));
                double h = 0.0018 + (i % 4) * 0.0007;
                int tint = i % 7 == 0 ? 0xFFA7D8FF : i % 11 == 0 ? 0xFFFFD6F0 : 0xFFF7F5FF;
                int col = Geo.alpha(tint, alpha);
                Geo.quad(vc, pose, point(az - size, el, rStar), col, point(az, el - h, rStar), col,
                        point(az + size, el, rStar), col, point(az, el + h, rStar), col);
            }

            // Aurora shimmering ribbons (mode 3)
            if (mode == 3) {
                float ra = radius * 0.92f;
                int strips = 48;
                for (int band = 0; band < 2; band++) {
                    int bCol1 = band == 0 ? 0xFF22F5A8 : 0xFF38BDF8;
                    int bCol2 = band == 0 ? 0xFF7C3AED : 0xFF10B981;
                    for (int s = 0; s < strips; s++) {
                        double a0 = Math.PI * 2 * s / strips, a1 = Math.PI * 2 * (s + 1) / strips;
                        double w0 = 0.22 + band * 0.14 + Math.sin(a0 * 3 + time * 0.5 + band * 2.0) * 0.10;
                        double w1 = 0.22 + band * 0.14 + Math.sin(a1 * 3 + time * 0.5 + band * 2.0) * 0.10;
                        double h0 = 0.22 + 0.08 * Math.sin(a0 * 5 - time * 0.7);
                        double h1 = 0.22 + 0.08 * Math.sin(a1 * 5 - time * 0.7);
                        float shimmer = (float) (0.30 + 0.30 * Math.sin(a0 * 4 + time * 1.1 + band));
                        int colBot = Geo.alpha(Geo.lerp(bCol1, bCol2, (float) (0.5 + 0.5 * Math.sin(a0 * 2 + time * 0.4))), shimmer);
                        int colTop = Geo.lerp(bCol1, bCol2, 0.5f) & 0xFFFFFF;
                        Geo.quad(vc, pose, point(a0, w0, ra), colBot, point(a1, w1, ra), colBot,
                                point(a1, w1 + h1, ra), colTop, point(a0, w0 + h0, ra), colTop);
                    }
                }
            }
        });
    }

    private static int skyColor(int[] c, int mode, double az, double el, double time) {
        float t = (float) Math.clamp(Math.sin(el) / 0.85, 0.0, 1.0);
        int base = t < 0.45f
                ? Geo.lerp(c[0], c[1], t / 0.45f)
                : Geo.lerp(c[1], c[2], (t - 0.45f) / 0.55f);

        if (mode == 1 && el > 0.05) { // Deep Space: Milky Way diagonal sweep + nebula clouds
            double mw = Math.sin(az - el * 1.4 + time * 0.02);
            float milky = (float) Math.pow(Math.max(0.0, 1.0 - Math.abs(mw) * 1.8), 2.5);
            double neb = 0.5 + 0.5 * Math.sin(az * 2.0 + time * 0.05) * Math.cos(el * 3.0 - time * 0.03);
            base = Geo.lerp(base, 0xFF5A2E8C, milky * 0.38f);
            base = Geo.lerp(base, 0xFF1D4E89, (float) neb * milky * 0.32f);
        } else if (mode == 2 && el > -0.1 && el < 0.42) { // Neon Sunset horizon glow
            float band = 1f - Math.abs((float) (el - 0.04)) / 0.38f;
            float sunSide = (float) (0.5 + 0.5 * Math.cos(az - time * 0.01));
            base = Geo.lerp(base, 0xFFFF9A44, Math.clamp(band * sunSide * 0.48f, 0f, 0.5f));
        } else if (mode == 3 && el > 0.08) { // Aurora ambient glow on upper sky
            float wave = (float) (0.5 + 0.5 * Math.sin(az * 3.0 + time * 0.45));
            base = Geo.lerp(base, 0xFF0E6E58, wave * (float) Math.sin(el) * 0.25f);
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
