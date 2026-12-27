package dev.tril.render;

import dev.tril.config.Config;

/**
 * Shared optical-bloom & easing base used across TrilVisuals HUD/world overlays
 * (Trail, BlockOverlay, HitMarker, Crosshair, Cosmetics accents) so every visual
 * matches the crisp additive aesthetic of {@link ParticleFx}.
 */
public final class VisualFx {
    private VisualFx() {}

    public static float easeOutCubic(float t) {
        t = Math.clamp(t, 0f, 1f);
        float u = 1f - t;
        return 1f - u * u * u;
    }

    public static float easeOutQuart(float t) {
        t = Math.clamp(t, 0f, 1f);
        float u = 1f - t;
        return 1f - u * u * u * u;
    }

    public static float easeInOutSine(float t) {
        t = Math.clamp(t, 0f, 1f);
        return (float) (0.5 - 0.5 * Math.cos(Math.PI * t));
    }

    public static float easeOutBack(float t) {
        t = Math.clamp(t, 0f, 1f);
        float c1 = 1.70158f, c3 = c1 + 1f;
        float u = t - 1f;
        return 1f + c3 * u * u * u + c1 * u * u;
    }

    public static int fade(int argb, float a) {
        int alpha = Math.clamp(Math.round(a * 255f), 0, 255);
        return (alpha << 24) | (argb & 0x00FFFFFF);
    }

    public static int lerp(int c1, int c2, float t) {
        return Geo.lerp(c1, c2, t);
    }

    public static int chroma(double time, float offset, float sat, float bri) {
        return 0xFF000000 | java.awt.Color.HSBtoRGB((float) ((time + offset) % 1.0 + 1.0) % 1.0f, sat, bri);
    }

    public static int themeWave(double time, float offset) {
        return Geo.lerp(Config.from(), Config.to(), (float) (0.5 + 0.5 * Math.sin(time + offset * Math.PI * 2)));
    }

    /** Multi-pass glowing line segment with soft outer bloom and crisp hot white core. */
    public static void glowLine(Canvas c, float x0, float y0, float x1, float y1, float width, int col, float alpha) {
        if (alpha <= 0.01f) return;
        c.line(width * 3.4f, fade(col, alpha * 0.16f), x0, y0, x1, y1);
        c.line(width * 1.9f, fade(col, alpha * 0.42f), x0, y0, x1, y1);
        c.line(width, fade(col, alpha * 0.92f), x0, y0, x1, y1);
        c.line(Math.max(0.75f, width * 0.42f), fade(0xFFFFFFFF, alpha * 0.85f), x0, y0, x1, y1);
    }

    /** Multi-pass glowing polyline with crisp inner filament. */
    public static void glowPath(Canvas c, float width, int col, float alpha, float... pts) {
        if (alpha <= 0.01f || pts.length < 4) return;
        c.line(width * 3.2f, fade(col, alpha * 0.16f), pts);
        c.line(width * 1.75f, fade(col, alpha * 0.42f), pts);
        c.line(width, fade(col, alpha * 0.95f), pts);
        c.line(Math.max(0.7f, width * 0.40f), fade(0xFFFFFFFF, alpha * 0.78f), pts);
    }

    /** Multi-pass glowing circular ring with optional crisp dark contrast backing. */
    public static void glowRing(Canvas c, float cx, float cy, float r, float width, int col, float alpha) {
        if (alpha <= 0.01f || r <= 0.3f) return;
        c.ring(cx, cy, r, width * 3.2f, fade(col, alpha * 0.16f));
        c.ring(cx, cy, r, width * 1.75f, fade(col, alpha * 0.42f));
        c.ring(cx, cy, r, width, fade(col, alpha * 0.95f));
        c.ring(cx, cy, r, Math.max(0.7f, width * 0.38f), fade(0xFFFFFFFF, alpha * 0.78f));
    }

    /** Centered bright optical impact flash used by HitMarker & burst starts. */
    public static void impactFlash(Canvas c, float cx, float cy, float r, int col, float alpha) {
        if (alpha <= 0.01f || r <= 0.5f) return;
        c.glow(cx, cy, r * 1.85f, fade(col, alpha * 0.36f));
        c.glow(cx, cy, r * 0.9f, fade(0xFFFFFFFF, alpha * 0.72f));
    }

    /** Razor-sharp tapered diamond spike pointing along angle {@code ang} from (cx, cy). */
    public static void flareTick(Canvas c, float cx, float cy, float near, float far, float halfW, double ang, int col, float alpha) {
        if (alpha <= 0.01f || far <= near) return;
        float dx = (float) Math.cos(ang), dy = (float) Math.sin(ang);
        float px = -dy, py = dx;
        float mid = near + (far - near) * 0.28f;
        float x0 = cx + dx * near, y0 = cy + dy * near;
        float xm = cx + dx * mid, ym = cy + dy * mid;
        float x1 = cx + dx * far, y1 = cy + dy * far;

        // Soft optical bloom behind the spike
        c.line(halfW * 2.8f, fade(col, alpha * 0.24f), x0, y0, x1, y1);
        c.poly(fade(col, alpha * 0.95f), fade(col, alpha * 0.35f),
                x0, y0, xm + px * halfW, ym + py * halfW, x1, y1, xm - px * halfW, ym - py * halfW);
        // Inner hot white core
        float cw = halfW * 0.45f;
        c.poly(fade(0xFFFFFFFF, alpha * 0.92f), fade(0xFFFFFFFF, alpha * 0.20f),
                x0, y0, xm + px * cw, ym + py * cw, x1, y1, xm - px * cw, ym - py * cw);
    }

    /** Curved glowing arc centered at (cx, cy), starting from {@code startAngle} radians. */
    public static void glowArc(Canvas c, float cx, float cy, float r, float startAngle, float sweep, float width, int col, float alpha) {
        if (alpha <= 0.01f || Math.abs(sweep) < 0.01f || r <= 0.5f) return;
        int steps = Math.max(4, (int) (Math.abs(sweep) * 14));
        float[] pts = new float[(steps + 1) * 2];
        for (int i = 0; i <= steps; i++) {
            float a = startAngle + sweep * i / steps;
            pts[i * 2] = cx + (float) Math.cos(a) * r;
            pts[i * 2 + 1] = cy + (float) Math.sin(a) * r;
        }
        c.line(width * 2.8f, fade(col, alpha * 0.22f), pts);
        c.line(width, fade(col, alpha * 0.96f), pts);
        c.line(Math.max(0.65f, width * 0.4f), fade(0xFFFFFFFF, alpha * 0.72f), pts);
    }
}
