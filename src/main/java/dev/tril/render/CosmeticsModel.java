package dev.tril.render;

import dev.tril.config.Config;
import dev.tril.modules.Modules;

/**
 * Cosmetic geometry in player-local coordinates (x = player's right, y = up from the feet, z = forward).
 * The world renderer and the ClickGUI preview both draw from here, so they always match.
 */
public final class CosmeticsModel {
    /** Receives quads; at() maps a local point into the target space. */
    public abstract static class Body {
        public abstract float[] at(double x, double y, double z);

        public abstract void quad(float[] a, int ca, float[] b, int cb, float[] c, int cc, float[] d, int cd);
    }

    /** Draws everything selected in the Cosmetics module, except the floating pets. */
    public static void draw(Body b, double time, float headTop, float hatY, float torsoY, float drop,
                            float run, float phase, boolean flying) {
        var m = Modules.COSMETICS;
        float size = m.getFloat("size", 100f) / 100f;

        switch (m.getInt("head", 2)) {
            case 1 -> chinaHat(b, time, hatY, size);
            case 2 -> halo(b, time, headTop + 0.06f, size, m.getInt("halomode", 0));
            case 3 -> horns(b, time, headTop, size);
            case 4 -> halo(b, time, headTop + 0.03f, size, 1);
            case 5 -> catEars(b, time, headTop, size);
            default -> { }
        }
        if (m.getBool("cape", false)) cape(b, time, torsoY, drop, run, size, m.getInt("capemode", 1));
        int wing = m.getInt("wing", 1);
        if (wing > 0) {
            int[] style = {0, 0, 1, 2, 4, 3};
            wings(b, time, torsoY - 0.14f, drop, phase, flying, size, style[Math.min(wing, 5)]);
        }
        switch (m.getInt("acc", 1)) {
            case 1 -> crystal(b, time, size);
            case 2 -> elementOrbs(b, time, size);
            case 3 -> katana(b, time, drop, size);
            default -> { }
        }
    }

    public static void chinaHatOnly(Body b, double time, float hatY, float size) {
        chinaHat(b, time, hatY, size);
    }

    private static void horns(Body b, double time, float headTop, float size) {
        double base = headTop - 0.07;
        for (int side = -1; side <= 1; side += 2) {
            double px = 0.14, py = base, pr = 0.06 * size;
            for (int i = 1; i <= 5; i++) {
                double t = i / 5.0;
                double x = 0.14 + Math.sin(t * 1.9) * 0.13 * size, y = base + t * t * 0.27 * size + t * 0.05;
                double r = 0.06 * size * (1 - t * 0.92);
                int c = Geo.lerp(0xFF2A0508, color((float) t * 0.5f, time), (float) t);
                for (int k = 0; k < 4; k++) {
                    double a0 = Math.PI / 2 * k, a1 = Math.PI / 2 * (k + 1);
                    int shade = Geo.lerp(c, 0xFF000000, (k % 2) * 0.25f);
                    b.quad(b.at(side * (px + Math.cos(a0) * pr), py, 0.08 + Math.sin(a0) * pr), shade,
                            b.at(side * (px + Math.cos(a1) * pr), py, 0.08 + Math.sin(a1) * pr), shade,
                            b.at(side * (x + Math.cos(a1) * r), y, 0.08 + Math.sin(a1) * r), shade,
                            b.at(side * (x + Math.cos(a0) * r), y, 0.08 + Math.sin(a0) * r), shade);
                }
                px = x;
                py = y;
                pr = r;
            }
        }
    }

    private static void catEars(Body b, double time, float headTop, float size) {
        double y = headTop - 0.04, h = 0.19 * size, w = 0.085 * size;
        int fur = Geo.alpha(color(0.1f, time), 0.98f), pink = 0xFFFFB3D1;
        for (int side = -1; side <= 1; side += 2) {
            double x = side * 0.15;
            float[] tip = b.at(x + side * 0.045 * size, y + h, 0.02);
            float[] fl = b.at(x - w, y, 0.08), fr = b.at(x + w, y, 0.08), back = b.at(x, y, -0.07);
            b.quad(fl, fur, fr, fur, tip, fur, tip, fur);
            int dark = Geo.lerp(fur, 0xFF000000, 0.25f);
            b.quad(fl, dark, back, dark, tip, dark, tip, dark);
            b.quad(back, dark, fr, dark, tip, dark, tip, dark);
            float[] inner = b.at(x + side * 0.03 * size, y + h * 0.66, 0.085);
            b.quad(b.at(x - w * 0.55, y + 0.015, 0.09), pink, b.at(x + w * 0.55, y + 0.015, 0.09), pink, inner, pink, inner, pink);
        }
    }

    private static void crystal(Body b, double time, float size) {
        double cy = 1.62 + Math.sin(time * 2.4) * 0.07, cx = 0.66, r = 0.15 * size;
        double spin = time * 1.8;
        float[] top = b.at(cx, cy + r * 1.5, 0), bottom = b.at(cx, cy - r * 1.5, 0);
        for (int i = 0; i < 4; i++) {
            double a0 = spin + Math.PI / 2 * i, a1 = spin + Math.PI / 2 * (i + 1);
            float[] p0 = b.at(cx + Math.cos(a0) * r, cy, Math.sin(a0) * r);
            float[] p1 = b.at(cx + Math.cos(a1) * r, cy, Math.sin(a1) * r);
            int c = color(i / 4f, time);
            b.quad(top, Geo.alpha(0xFFFFFFFF, 0.92f), p0, Geo.alpha(c, 0.82f), p1, Geo.alpha(c, 0.82f), top, Geo.alpha(0xFFFFFFFF, 0.92f));
            int low = Geo.lerp(c, 0xFF000000, 0.35f);
            b.quad(bottom, Geo.alpha(low, 0.9f), p0, Geo.alpha(c, 0.82f), p1, Geo.alpha(c, 0.82f), bottom, Geo.alpha(low, 0.9f));
        }
        diamond3D(b, cx, cy, 0, r * 0.3, 0xFFFFFFFF);
    }

    private static void elementOrbs(Body b, double time, float size) {
        for (int i = 0; i < 6; i++) {
            boolean fire = i % 2 == 0;
            int c = fire ? 0xFFFF7A1A : 0xFF6FD8FF;
            for (int t = 0; t < 7; t++) {
                double a = time * 1.6 + Math.PI * 2 * i / 6 - t * 0.09;
                double y = 0.95 + Math.sin(a * 2 + i) * 0.28;
                float fade = 1f - t / 7f;
                diamond3D(b, Math.cos(a) * 0.72, y, Math.sin(a) * 0.72, 0.075 * size * fade, Geo.alpha(c, 0.85f * fade));
                if (t == 0) diamond3D(b, Math.cos(a) * 0.72, y, Math.sin(a) * 0.72, 0.032 * size, 0xFFFFFFFF);
            }
        }
    }

    private static void katana(Body b, double time, float drop, float size) {
        double z = -0.22 - drop * 0.5;
        // from the handle above the right shoulder down to the tip beside the left hip
        double x0 = 0.40 * size, y0 = 1.68 - drop, x1 = -0.46 * size, y1 = 0.50 - drop;
        bar(b, x0, y0, x1, y1, 0.0, 0.24, 0.07 * size, z, 0xFF17171D);
        bar(b, x0, y0, x1, y1, 0.24, 0.28, 0.17 * size, z - 0.004, color(0.2f, time));
        bar(b, x0, y0, x1, y1, 0.28, 0.94, 0.085 * size, z, Geo.alpha(Geo.lerp(color(0f, time), 0xFF101018, 0.6f), 1f));
        bar(b, x0, y0, x1, y1, 0.28, 1.0, 0.018 * size, z - 0.008, 0xFFF2F7FF);
        for (int i = 0; i < 4; i++) bar(b, x0, y0, x1, y1, 0.035 + i * 0.05, 0.055 + i * 0.05, 0.075 * size, z - 0.006, color(0.6f, time));
    }

    private static void bar(Body b, double x0, double y0, double x1, double y1, double from, double to,
                            double width, double z, int c) {
        double dx = x1 - x0, dy = y1 - y0, len = Math.hypot(dx, dy);
        double nx = -dy / len * width / 2, ny = dx / len * width / 2;
        double ax = x0 + dx * from, ay = y0 + dy * from, bx = x0 + dx * to, by = y0 + dy * to;
        b.quad(b.at(ax + nx, ay + ny, z), c, b.at(bx + nx, by + ny, z), c, b.at(bx - nx, by - ny, z), c, b.at(ax - nx, ay - ny, z), c);
    }

    static int color(float t, double time) {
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

    static void ring(Body b, double a0, double a1, double y, double in, double out, int c0, int c1, boolean fadeOut) {
        int o0 = fadeOut ? c0 & 0xFFFFFF : c0, o1 = fadeOut ? c1 & 0xFFFFFF : c1;
        b.quad(b.at(Math.cos(a0) * in, y, Math.sin(a0) * in), c0, b.at(Math.cos(a1) * in, y, Math.sin(a1) * in), c1,
                b.at(Math.cos(a1) * out, y, Math.sin(a1) * out), o1, b.at(Math.cos(a0) * out, y, Math.sin(a0) * out), o0);
    }

    static void diamond3D(Body b, double cx, double cy, double cz, double r, int col) {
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
            } else if (mode == 2) { // Cyber: separate neon blades
                for (int i = 0; i < 6; i++) {
                    double t = i / 5.0, a = 0.85 - t * 1.6 + Math.sin(phase - i * 0.35) * 0.04;
                    double len = 1.18 - Math.abs(t - 0.25) * 0.55, cu = Math.cos(a), sv = Math.sin(a);
                    double bu = 0.14 + cu * 0.16, bv = 0.14 + sv * 0.16, tu = 0.14 + cu * len, tv = 0.14 + sv * len;
                    double nu = -sv * 0.065, nv = cu * 0.065;
                    int c = color((float) t * 0.6f, time);
                    w.quad(bu, bv, Geo.alpha(c, 0.55f), bu + cu * 0.2 + nu, bv + sv * 0.2 + nv, Geo.alpha(c, 0.92f),
                            tu, tv, Geo.alpha(c, 0.35f), bu + cu * 0.2 - nu, bv + sv * 0.2 - nv, Geo.alpha(c, 0.92f));
                    w.line(bu, bv, tu, tv, 0.016, 0xEEFFFFFF);
                }
            } else if (mode == 4) { // Dragon: thick bones, scalloped membrane, claws
                double[][] tips = {{1.36, 0.42}, {1.18, -0.20}, {0.78, -0.55}, {0.34, -0.60}};
                double eu = 0.55, ev = 0.62;
                int skin = Geo.lerp(color(0.3f, time), 0xFF101414, 0.45f), bone = Geo.lerp(color(0f, time), 0xFF202424, 0.7f);
                for (int i = 0; i < tips.length - 1; i++) {
                    double mu = (tips[i][0] + tips[i + 1][0]) * 0.5 * 0.86 + eu * 0.14;
                    double mv = (tips[i][1] + tips[i + 1][1]) * 0.5 * 0.86 + ev * 0.14;
                    int m = Geo.alpha(skin, 0.90f - i * 0.04f);
                    w.quad(eu, ev, m, tips[i][0], tips[i][1], m, mu, mv, m, tips[i + 1][0], tips[i + 1][1], m);
                }
                w.quad(0.02, 0.10, Geo.alpha(skin, 0.92f), eu, ev, Geo.alpha(skin, 0.92f),
                        tips[3][0], tips[3][1], Geo.alpha(skin, 0.86f), 0.02, -0.28, Geo.alpha(skin, 0.86f));
                w.line(0, 0.08, eu, ev, 0.085, bone);
                for (double[] tip : tips) {
                    w.line(eu, ev, tip[0], tip[1], 0.04, bone);
                    w.line(tip[0], tip[1], tip[0] + 0.05, tip[1] - 0.1, 0.022, 0xFFE8E0D0);
                }
                w.line(eu, ev, eu + 0.06, ev + 0.18, 0.04, 0xFFE8E0D0);
            } else { // Demon
                double[][] tips = {{1.20, 0.58}, {1.26, 0.0}, {0.94, -0.40}, {0.52, -0.54}, {0.08, -0.25}};
                double elbowU = 0.52, elbowV = 0.44;
                float fill = 0.86f;
                for (int i = 0; i < tips.length - 1; i++) {
                    int c = color(i / 6f, time);
                    int inner = Geo.alpha(Geo.lerp(c, 0xFF14000C, 0.78f), fill);
                    w.quad(elbowU, elbowV, inner, tips[i][0], tips[i][1], Geo.alpha(c, fill),
                            (tips[i][0] + tips[i + 1][0]) * 0.46, (tips[i][1] + tips[i + 1][1]) * 0.5 + 0.08, inner,
                            tips[i + 1][0], tips[i + 1][1], Geo.alpha(c, fill));
                }
                w.quad(0, 0, Geo.alpha(color(0, time), fill), elbowU, elbowV, Geo.alpha(color(0.2f, time), fill),
                        tips[4][0], tips[4][1], Geo.alpha(color(0.4f, time), fill), 0, -0.1, Geo.alpha(color(0, time), fill));
                w.line(0, 0, elbowU, elbowV, 0.045, color(0, time));
                for (int i = 0; i < tips.length; i++) {
                    w.line(elbowU, elbowV, tips[i][0], tips[i][1], 0.026, color(i / 6f, time));
                    // sharp claw on every tip
                    w.line(tips[i][0], tips[i][1], tips[i][0] + 0.08, tips[i][1] + (i == 0 ? 0.1 : -0.1), 0.018, 0xFFF4E9E9);
                }
                for (int i = 0; i < tips.length - 1; i++)
                    w.line(tips[i][0], tips[i][1], tips[i + 1][0], tips[i + 1][1], 0.016,
                            Geo.alpha(color(i / 5f, time), 0.72f));
            }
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
