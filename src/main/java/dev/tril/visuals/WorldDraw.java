package dev.tril.visuals;

import dev.tril.game.Game;
import dev.tril.modules.Modules;
import dev.tril.render.Canvas;
import dev.tril.render.VisualFx;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** World-to-screen projection with near plane clipping, shared by the PvP visuals. */
public final class WorldDraw {
    private static final double NEAR = 0.1;
    private static double ex, ey, ez, fx, fy, fz, rx, rz, ux, uy, uz;
    private static float focal, cx, cy, stretch;

    public static void update(Canvas c, Minecraft mc) {
        Camera cam = mc.gameRenderer.mainCamera();
        Vec3 eye = cam.position();
        ex = eye.x; ey = eye.y; ez = eye.z;
        double yaw = Math.toRadians(cam.yRot()), pitch = Math.toRadians(cam.xRot());
        fx = -Math.sin(yaw) * Math.cos(pitch);
        fy = -Math.sin(pitch);
        fz = Math.cos(yaw) * Math.cos(pitch);
        rx = -Math.cos(yaw);
        rz = -Math.sin(yaw);
        ux = -rz * fy;
        uy = rz * fx - rx * fz;
        uz = rx * fy;
        cx = c.width * 0.5f;
        cy = c.height * 0.5f;
        focal = (float) (cy / Math.tan(Math.toRadians(Game.fov) * 0.5));
        stretch = Modules.ASPECT_RATIO.enabled
                ? c.width / Math.max(1f, c.height) / Math.clamp(Modules.ASPECT_RATIO.getFloat("ratio", 1.33f), 0.5f, 3f)
                : 1f;
    }

    private static double depth(Vec3 p) {
        return (p.x - ex) * fx + (p.y - ey) * fy + (p.z - ez) * fz;
    }

    private static void put(Vec3 p, float[] out, int at) {
        double x = p.x - ex, y = p.y - ey, z = p.z - ez;
        double k = focal / Math.max(NEAR, x * fx + y * fy + z * fz);
        out[at] = (float) (cx + (x * rx + z * rz) * k * stretch);
        out[at + 1] = (float) (cy - (x * ux + y * uy + z * uz) * k);
    }

    /** Screen position of a point, or null when it is behind the camera. */
    public static float[] project(Vec3 p) {
        if (depth(p) < NEAR) return null;
        float[] out = new float[2];
        put(p, out, 0);
        return out;
    }

    public static void line(Canvas c, Vec3 a, Vec3 b, float width, int col, float alpha) {
        double da = depth(a), db = depth(b);
        if (da < NEAR && db < NEAR) return;
        if (da < NEAR) a = a.lerp(b, (NEAR - da) / (db - da));
        else if (db < NEAR) b = b.lerp(a, (NEAR - db) / (da - db));
        float[] s = new float[4];
        put(a, s, 0);
        put(b, s, 2);
        VisualFx.glowLine(c, s[0], s[1], s[2], s[3], width, col, alpha);
    }

    /** Glowing polyline through points[from..to], split where it leaves the view. */
    public static void path(Canvas c, List<Vec3> points, int from, int to, float width, int col, float alpha) {
        float[] run = new float[(to - from + 1) * 2];
        int n = 0;
        for (int i = from; i <= to; i++) {
            Vec3 p = points.get(i);
            if (depth(p) >= NEAR) {
                put(p, run, n);
                n += 2;
                continue;
            }
            flush(c, run, n, width, col, alpha);
            n = 0;
        }
        flush(c, run, n, width, col, alpha);
    }

    private static void flush(Canvas c, float[] run, int n, float width, int col, float alpha) {
        if (n >= 4) VisualFx.glowPath(c, width, col, alpha, java.util.Arrays.copyOf(run, n));
    }

    /** Filled world quad, clipped against the near plane. */
    public static void quad(Canvas c, int col, Vec3... v) {
        float[] out = new float[16];
        int n = 0;
        for (int i = 0; i < v.length; i++) {
            Vec3 a = v[i], b = v[(i + 1) % v.length];
            double da = depth(a), db = depth(b);
            if (da >= NEAR) {
                put(a, out, n);
                n += 2;
            }
            if ((da >= NEAR) != (db >= NEAR)) {
                put(a.lerp(b, (NEAR - da) / (db - da)), out, n);
                n += 2;
            }
        }
        if (n >= 6) c.fillPolyCount(col, out, n);
    }

    /** Circle of the given radius lying in the plane spanned by the unit vectors a and b. */
    public static void circle(Canvas c, Vec3 center, Vec3 a, Vec3 b, double radius, float width, int col, float alpha) {
        Vec3 last = null;
        for (int i = 0; i <= 64; i++) {
            double t = i * Math.PI * 2 / 64;
            Vec3 p = center.add(a.scale(Math.cos(t) * radius)).add(b.scale(Math.sin(t) * radius));
            if (last != null) line(c, last, p, width, col, alpha);
            last = p;
        }
    }

    /** Small glass badge centred at cx with an accent border. */
    public static void badge(Canvas c, float cx, float y, String title, String sub, int accent) {
        float w = c.textWidth(title, 12, true);
        if (!sub.isEmpty()) w = Math.max(w, c.textWidth(sub, 9.5f, false));
        w += 30;
        float h = sub.isEmpty() ? 24 : 36, x = cx - w / 2;
        c.rect(x, y, w, h, 8, Canvas.GRAPHITE);
        c.roundedOutline(x, y, w, h, 8, 1.2f, accent);
        c.centered(title, cx, y + 12.5f, 12, true, accent);
        if (!sub.isEmpty()) c.centered(sub, cx, y + 27, 9.5f, false, Canvas.TEXT);
    }
}
