package dev.tril.render;

import dev.tril.config.Config;
import dev.tril.modules.Modules;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.level.material.FogType;

/** Camera-centred 3D sky dome with twinkling stars. Vanilla sky and fog colour are handled by mixins. */
public final class SkyDome {
    private static final int RINGS = 24, SEGMENTS = 48;

    public static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        return Modules.SKY_SHADERS.enabled && mc.level != null
                && mc.gameRenderer.mainCamera().getFluidInCamera() == FogType.NONE;
    }

    /** {horizon, zenith}, already scaled by the brightness slider. */
    private static int[] palette() {
        var m = Modules.SKY_SHADERS;
        int custom = Geo.rgb(m.get("r").value, m.get("g").value, m.get("b").value);
        int[] c = switch (m.get("mode").index()) {
            case 1 -> new int[]{0xFF3B1D72, 0xFF050318};
            case 2 -> new int[]{0xFFFF7A30, 0xFF4B1580};
            case 3 -> new int[]{custom, Geo.lerp(custom, 0xFF000000, 0.75f)};
            default -> new int[]{Config.from(), Geo.lerp(Config.to(), 0xFF080A20, 0.6f)};
        };
        float k = 0.3f + 0.7f * m.get("alpha").value / 100f;
        return new int[]{Geo.lerp(0xFF000000, c[0], k), Geo.lerp(0xFF000000, c[1], k)};
    }

    /** Fog uses exactly the horizon colour, so terrain fades into the dome without a seam. */
    public static int horizon() {
        return palette()[0];
    }

    public static void submit(LevelRenderContext ctx) {
        if (!active()) return;
        Minecraft mc = Minecraft.getInstance();
        int[] c = palette();
        float radius = Math.max(256f, mc.options.getEffectiveRenderDistance() * 32f);
        int stars = (int) Modules.SKY_SHADERS.get("stars").value;
        double time = (System.currentTimeMillis() % 1_000_000) / 1000.0;

        ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), RenderTypes.debugFilledBox(), (pose, vc) -> {
            for (int i = 0; i < RINGS; i++) {
                double e0 = -Math.PI / 2 + Math.PI * i / RINGS, e1 = -Math.PI / 2 + Math.PI * (i + 1) / RINGS;
                int c0 = gradient(c, e0), c1 = gradient(c, e1);
                for (int s = 0; s < SEGMENTS; s++) {
                    double a0 = Math.PI * 2 * s / SEGMENTS, a1 = Math.PI * 2 * (s + 1) / SEGMENTS;
                    Geo.quad(vc, pose, point(a0, e0, radius), c0, point(a1, e0, radius), c0,
                            point(a1, e1, radius), c1, point(a0, e1, radius), c1);
                }
            }
            for (int i = 0; i < stars; i++) {
                double az = i * 2.39996 + time * 0.004;
                double el = Math.asin(0.08 + 0.9 * ((i * 0.6180339887) % 1.0));
                float twinkle = (float) (0.55 + 0.45 * Math.sin(time * (1.5 + i % 4) + i * 1.7));
                double size = (0.0016 + (i % 3) * 0.0008) / Math.max(0.2, Math.cos(el));
                double h = 0.0016 + (i % 3) * 0.0008;
                float r = radius * 0.97f;
                int col = Geo.alpha(0xFFF4F1FF, twinkle);
                Geo.quad(vc, pose, point(az - size, el, r), col, point(az, el - h, r), col,
                        point(az + size, el, r), col, point(az, el + h, r), col);
            }
        });
    }

    private static int gradient(int[] c, double elevation) {
        float t = (float) Math.clamp(Math.sin(elevation) / 0.85, 0.0, 1.0);
        return Geo.lerp(c[0], c[1], (float) Math.pow(t, 0.7));
    }

    private static float[] point(double az, double el, float r) {
        return new float[]{(float) (Math.cos(az) * Math.cos(el)) * r, (float) Math.sin(el) * r, (float) (Math.sin(az) * Math.cos(el)) * r};
    }
}
