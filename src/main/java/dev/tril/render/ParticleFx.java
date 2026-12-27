package dev.tril.render;

import dev.tril.config.Config;

/**
 * Reusable additive particle rendering library (the visual "base" for Particles,
 * FireFly, JumpCircle bursts, and KillEffects). Renders crisp, resolution-independent
 * shapes with optical radial bloom via NanoVG NVG_LIGHTER blending.
 */
public final class ParticleFx {
    public static final int STAR = 0, ORB = 1, SPARK = 2, SNOWFLAKE = 3, SAKURA = 4, HEART = 5, CRYSTAL = 6;

    private ParticleFx() {}

    /** Draws a single glowing particle sprite at screen coordinates (x, y). */
    public static void draw(Canvas c, int shape, float x, float y, float sz, float rot, int col, float glow) {
        if (sz <= 0.4f || ((col >>> 24) & 0xFF) <= 1) return;
        switch (shape) {
            case ORB -> c.orbBokeh(x, y, sz, col, glow);
            case SPARK -> c.starFlare(x, y, sz * 1.15f, rot, col, glow);
            case SNOWFLAKE -> c.snowflake(x, y, sz * 1.15f, rot, col, glow);
            case SAKURA -> c.petal(x, y, sz * 1.1f, rot, col, glow);
            case HEART -> c.heart(x, y, sz * 1.0f, rot * 0.25f, col, glow);
            case CRYSTAL -> c.crystalShard(x, y, sz * 1.12f, rot, col, glow);
            default -> c.starFlare(x, y, sz * 1.25f, rot, col, glow);
        }
    }

    /** Velocity-oriented comet spark streak from (x0, y0) to (x1, y1). */
    public static void streak(Canvas c, float x0, float y0, float x1, float y1, float width, int col, float glow) {
        if (((col >>> 24) & 0xFF) <= 1) return;
        c.sparkStreak(x0, y0, x1, y1, width, col, glow);
    }

    /** Picks a harmonious sakura-palette tint for petal/heart particles. */
    public static int sakuraTint(int seed) {
        return switch (Math.floorMod(seed, 3)) {
            case 0 -> 0xFFFFB7D5;
            case 1 -> 0xFFFF8EC7;
            default -> 0xFFFFE2F0;
        };
    }

    /** Picks a theme-harmonized accent color with optional hue shift. */
    public static int themeTint(int mode, int seed, double time, int customArgb) {
        return switch (mode) {
            case 1 -> 0xFF000000 | java.awt.Color.HSBtoRGB((float) ((time * 0.22 + seed * 0.07) % 1.0), 0.72f, 1f);
            case 2 -> sakuraTint(seed);
            case 3 -> customArgb;
            default -> Geo.lerp(Config.from(), Config.to(), (float) (0.5 + 0.5 * Math.sin(seed * 1.7 + time * 0.8)));
        };
    }
}
