package dev.tril.ui;

import dev.tril.config.Config;
import dev.tril.game.Game;
import dev.tril.modules.Modules;
import dev.tril.render.Canvas;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** World effects projected to the screen and drawn in 2D. */
final class WorldFx {
    private static Vec3 eye;
    private static double[] forward, right, up;
    private static float focal, cx, cy;
    private static double spin;
    private static long spinTime;

    static void overlay(Canvas c, Minecraft mc, float dt) {
        Camera camera = mc.gameRenderer.mainCamera();
        eye = camera.position();
        double yaw = Math.toRadians(camera.yRot()), pitch = Math.toRadians(camera.xRot());
        forward = new double[]{-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch)};
        right = new double[]{-Math.cos(yaw), 0, -Math.sin(yaw)};
        up = new double[]{
                right[1] * forward[2] - right[2] * forward[1],
                right[2] * forward[0] - right[0] * forward[2],
                right[0] * forward[1] - right[1] * forward[0]
        };
        cx = c.width / 2;
        cy = c.height / 2;
        focal = (float) (cy / Math.tan(Math.toRadians(Game.fov) / 2));
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        double time = (System.currentTimeMillis() % 1_000_000) / 1000.0;

        if (Modules.JUMP_CIRCLE.enabled) {
            long now = System.currentTimeMillis();
            for (Game.Wave w : Game.waves) {
                float age = (now - w.born()) / 800f;
                if (age < 1) circle(c, w.at(), 0.3 + 1.4 * (1 - (1 - age) * (1 - age)), 3, fade(Config.to(), 1 - age));
            }
        }

        if (Modules.TRAIL.enabled) {
            Vec3 last = null;
            int i = 0, size = Game.trail.size();
            for (Vec3 point : Game.trail) {
                if (last != null) segment(c, last, point, 4f * i / size + 1, fade(Config.from(), (float) i / size));
                last = point;
                i++;
            }
        }

        if (Modules.LUME.enabled && mc.player != null) {
            var pm = Modules.LUME;
            var ms = pm.get("mode") != null ? pm.get("mode") : pm.get("spawn");
            int mode = ms != null ? ms.index() : 0;
            int count = (int) pm.v();
            double speed = mc.player.getDeltaMovement().horizontalDistance();

            if ((mode == 1 && speed > 0.005) || mode == 2) {
                Vec3 base = mc.player.getPosition(partial);
                for (int i = 0; i < count; i++) {
                    double angle = i * 2.399 + time * 0.45;
                    double radius = 1.0 + (i % 5) * 0.42;
                    double py = 0.35 + (i % 4) * 0.48 + Math.sin(time * 2.2 + i) * 0.25;
                    float[] s = project(base.add(Math.cos(angle) * radius, py, Math.sin(angle) * radius));
                    if (s != null) {
                        c.glow(s[0], s[1], Math.clamp(focal * 0.09f / s[2], 3f, 20f), fade(i % 2 == 0 ? Config.from() : Config.to(), 0.9f));
                    }
                }
            }

            LivingEntity ht = Game.target(mc);
            float ha = (System.currentTimeMillis() - Game.lastHit) / 1000f;
            if ((mode == 0 || mode == 2) && ht != null && ha >= 0 && ha < 1.2f) {
                Vec3 tb = ht.getPosition(partial).add(0, ht.getBbHeight() * 0.5, 0);
                float fadeOut = 1f - (ha / 1.2f);
                for (int i = 0; i < count; i++) {
                    double angle = i * 2.399 + ha * 3.0;
                    double expand = 0.35 + ha * (1.25 + (i % 4) * 0.25);
                    double dy = Math.sin(i * 1.7 + ha * 3.5) * (0.45 + ha * 0.55);
                    float[] s = project(tb.add(Math.cos(angle) * expand, dy, Math.sin(angle) * expand));
                    if (s != null) {
                        c.glow(s[0], s[1], Math.clamp(focal * 0.10f / s[2], 3.5f, 22f), fade(i % 2 == 0 ? Config.from() : Config.to(), 0.95f * fadeOut));
                    }
                }
            }
        }

        LivingEntity target = Game.target(mc);
        if (Modules.TARGET_ESP.enabled && target != null && mc.player.hasLineOfSight(target)) {
            esp(c, target, partial);
        }

        float since = (System.currentTimeMillis() - Game.lastHit) / 300f;
        if (Modules.HIT_MARKER.enabled && since < 1) {
            float near = 4 + since * 3, far = near + 6;
            for (int i = 0; i < 4; i++) {
                float sx = i % 2 == 0 ? 1 : -1, sy = i < 2 ? 1 : -1;
                c.line(2, fade(0xFFFFFF, 1 - since), cx + sx * near, cy + sy * near, cx + sx * far, cy + sy * far);
            }
        }

        if (Modules.CROSSHAIR.enabled && mc.options.getCameraType().isFirstPerson()) {
            float n = Modules.CROSSHAIR.v();
            c.line(1.6f, Config.to(), cx - n - 3, cy, cx - 3, cy);
            c.line(1.6f, Config.to(), cx + 3, cy, cx + n + 3, cy);
            c.line(1.6f, Config.to(), cx, cy - n - 3, cx, cy - 3);
            c.line(1.6f, Config.to(), cx, cy + 3, cx, cy + n + 3);
        }
    }

    private static void esp(Canvas c, LivingEntity target, float partial) {
        var m = Modules.TARGET_ESP;
        long now = System.nanoTime();
        spin += Math.min((now - spinTime) / 1.0e9, 0.05) * m.get("speed").value;
        spinTime = now;
        float sc = m.get("size").value / 100f;
        int col = m.get("color").index() == 0 ? Config.to()
                : 0xFF000000 | m.get("r").index() << 16 | m.get("g").index() << 8 | m.get("b").index();
        Vec3 base = target.getPosition(partial);
        double h = target.getBbHeight(), rad = target.getBbWidth() * 0.9 * sc;

        switch (m.get("mode").index()) {
            case 0 -> circle(c, base.add(0, h * (0.5 + 0.45 * Math.sin(spin * 1.6)), 0), rad, 2.5f, col);
            case 1 -> {
                for (int soul = 0; soul < 3; soul++) {
                    for (int t = 0; t < 10; t++) {
                        double a = spin * 2 + soul * Math.PI * 2 / 3 - t * 0.13;
                        float[] s = project(base.add(Math.cos(a) * rad, h * 0.5 + Math.sin(a * 1.5 + soul) * h * 0.3, Math.sin(a) * rad));
                        if (s != null) c.glow(s[0], s[1], Math.clamp(focal * 0.09f * sc / s[2], 2, 30) * (1 - t / 12f), fade(col, 1 - t / 10f));
                    }
                }
            }
            default -> {
                float[] s = project(base.add(0, h * 0.5, 0));
                if (s != null) {
                    float sz = Math.clamp(focal * (float) h * 0.32f / s[2], 14, 130) * sc;
                    float rot = (float) (Math.PI / 4 + spin);
                    float arm = sz * 0.46f;
                    float st = Math.max(2.2f, sz * 0.07f);
                    float gr = Math.max(6f, sz * 0.22f);
                    float cs = (float) Math.cos(rot), sn = (float) Math.sin(rot);

                    for (float[] k : new float[][]{{-sz, -sz, 1, 0, 0, 1}, {sz, -sz, -1, 0, 0, 1}, {sz, sz, -1, 0, 0, -1}, {-sz, sz, 1, 0, 0, -1}}) {
                        float lx = k[0], ly = k[1];
                        float ex1 = lx + k[2] * arm, ey1 = ly + k[3] * arm;
                        float ex2 = lx + k[4] * arm, ey2 = ly + k[5] * arm;

                        float px = s[0] + lx * cs - ly * sn, py = s[1] + lx * sn + ly * cs;
                        float p1x = s[0] + ex1 * cs - ey1 * sn, p1y = s[1] + ex1 * sn + ey1 * cs;
                        float p2x = s[0] + ex2 * cs - ey2 * sn, p2y = s[1] + ex2 * sn + ey2 * cs;

                        c.glow(px, py, gr, fade(col, 0.38f));
                        c.glow((px + p1x) * 0.5f, (py + p1y) * 0.5f, gr * 0.85f, fade(col, 0.28f));
                        c.glow((px + p2x) * 0.5f, (py + p2y) * 0.5f, gr * 0.85f, fade(col, 0.28f));

                        c.line(st * 2.2f, fade(col, 0.25f), px, py, p1x, p1y);
                        c.line(st * 2.2f, fade(col, 0.25f), px, py, p2x, p2y);
                        c.line(st, fade(col, 0.98f), px, py, p1x, p1y);
                        c.line(st, fade(col, 0.98f), px, py, p2x, p2y);
                    }
                }
            }
        }
    }

    private static int fade(int argb, float a) {
        return (int) (Math.clamp(a, 0, 1) * 255) << 24 | argb & 0xFFFFFF;
    }

    private static float[] project(Vec3 p) {
        double x = p.x - eye.x, y = p.y - eye.y, z = p.z - eye.z;
        double d = x * forward[0] + y * forward[1] + z * forward[2];
        if (d < 0.15) return null;
        return new float[]{
                (float) (cx + (x * right[0] + y * right[1] + z * right[2]) / d * focal),
                (float) (cy - (x * up[0] + y * up[1] + z * up[2]) / d * focal),
                (float) d
        };
    }

    private static void segment(Canvas c, Vec3 a, Vec3 b, float w, int col) {
        float[] s = project(a), e = project(b);
        if (s != null && e != null) c.line(w, col, s[0], s[1], e[0], e[1]);
    }

    private static void circle(Canvas c, Vec3 ctr, double r, float w, int col) {
        Vec3 last = ctr.add(r, 0, 0);
        for (int i = 1; i <= 40; i++) {
            double a = i * Math.PI / 20;
            Vec3 nxt = ctr.add(Math.cos(a) * r, 0, Math.sin(a) * r);
            segment(c, last, nxt, w, col);
            last = nxt;
        }
    }
}
