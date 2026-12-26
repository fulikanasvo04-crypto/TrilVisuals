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

    static void overlay(Canvas c, Minecraft mc, float dt) {
        Camera camera = mc.gameRenderer.mainCamera();
        eye = camera.position();
        double yaw = Math.toRadians(camera.yRot()), pitch = Math.toRadians(camera.xRot());
        forward = new double[]{-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch)};
        right = new double[]{-Math.cos(yaw), 0, -Math.sin(yaw)};
        up = new double[]{right[1] * forward[2] - right[2] * forward[1], right[2] * forward[0] - right[0] * forward[2],
                right[0] * forward[1] - right[1] * forward[0]};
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
        if (Modules.LUME.enabled) {
            Vec3 base = mc.player.getPosition(partial);
            for (int i = 0; i < (int) Modules.LUME.value; i++) {
                double angle = i * 2.399 + time * 0.15, radius = 1.8 + (i % 7) * 0.7;
                float[] s = project(base.add(Math.cos(angle) * radius, 0.4 + (i % 5) * 0.55 + Math.sin(time + i) * 0.3, Math.sin(angle) * radius));
                if (s != null) c.glow(s[0], s[1], Math.clamp(focal * 0.05f / s[2], 1.5f, 14), fade(i % 2 == 0 ? Config.from() : Config.to(), 0.8f));
            }
        }
        LivingEntity target = Game.target(mc);
        if (Modules.TARGET_ESP.enabled && target != null && mc.player.hasLineOfSight(target)) {
            Vec3 base = target.getPosition(partial);
            double h = target.getBbHeight(), radius = target.getBbWidth() * 0.9;
            int mode = Modules.TARGET_ESP.getInt("mode", 2);
            float speed = Modules.TARGET_ESP.getFloat("speed", 1.8f);
            float scale = Modules.TARGET_ESP.getFloat("size", 100f) / 100f;
            int colA = Modules.TARGET_ESP.getColor("color", Config.from());
            int colB = Modules.TARGET_ESP.getColor("color", Config.to());

            if (mode == 0) {
                // Режим 0: Кольцо
                circle(c, base.add(0, h * (0.5 + 0.45 * Math.sin(time * speed * 1.4)), 0), radius * scale, 2.5f, colB);
            } else if (mode == 1) {
                // Режим 1: Души
                for (int soul = 0; soul < 3; soul++)
                    for (int t = 0; t < 10; t++) {
                        double angle = time * speed * 1.6 + soul * Math.PI * 2 / 3 - t * 0.13;
                        float[] s = project(base.add(Math.cos(angle) * radius * scale, h * 0.5 + Math.sin(angle * 1.5 + soul) * h * 0.3, Math.sin(angle) * radius * scale));
                        if (s != null) c.glow(s[0], s[1], Math.clamp(focal * 0.09f / s[2], 2, 22) * scale * (1 - t / 12f), fade(colA, 1 - t / 10f));
                    }
            } else {
                // Режим 2: Ромб (4 L-образные скобки со скругленными углами, свечением и вращением)
                float[] center = project(base.add(0, h * 0.52, 0));
                if (center != null) {
                    float size = Math.clamp(focal * 0.58f / center[2], 18f, 95f) * scale;
                    diamond(c, center[0], center[1], size, time * speed, colA, colB);
                }
            }
        }
        float since = (System.currentTimeMillis() - Game.lastHit) / 300f;
        if (Modules.HIT_MARKER.enabled && since < 1) {
            float near = 4 + since * 3, far = near + 6;
            for (int i = 0; i < 4; i++) {
                float sx = i % 2 == 0 ? 1 : -1, sy = i < 2 ? 1 : -1;
                c.line(2, fade(0xFFFFFFFF, 1 - since), cx + sx * near, cy + sy * near, cx + sx * far, cy + sy * far);
            }
        }
        if (Modules.CROSSHAIR.enabled && mc.options.getCameraType().isFirstPerson()) {
            float n = Modules.CROSSHAIR.value;
            c.line(1.6f, Config.to(), cx - n - 3, cy, cx - 3, cy);
            c.line(1.6f, Config.to(), cx + 3, cy, cx + n + 3, cy);
            c.line(1.6f, Config.to(), cx, cy - n - 3, cx, cy - 3);
            c.line(1.6f, Config.to(), cx, cy + 3, cx, cy + n + 3);
        }
    }

        private static void diamond(Canvas c, float x, float y, float size, double angle, int colorA, int colorB) {
        float arm = size * 0.62f;
        float thick = Math.max(2.6f, size * 0.068f);

        for (int i = 0; i < 4; i++) {
            int color = (i % 2 == 0) ? colorA : colorB;
            double a = angle + i * (Math.PI / 2.0);
            float vx = x + (float) Math.cos(a) * size;
            float vy = y + (float) Math.sin(a) * size;

            double a1 = a + Math.PI * 0.75;
            double a2 = a - Math.PI * 0.75;
            float p1x = vx + (float) Math.cos(a1) * arm;
            float p1y = vy + (float) Math.sin(a1) * arm;
            float p2x = vx + (float) Math.cos(a2) * arm;
            float p2y = vy + (float) Math.sin(a2) * arm;

            c.line(thick * 4.4f, fade(color, 0.11f), p1x, p1y, vx, vy);
            c.line(thick * 4.4f, fade(color, 0.11f), vx, vy, p2x, p2y);
            c.line(thick * 2.5f, fade(color, 0.24f), p1x, p1y, vx, vy);
            c.line(thick * 2.5f, fade(color, 0.24f), vx, vy, p2x, p2y);

            c.glow(vx, vy, thick * 3.2f, fade(color, 0.35f));
            c.glow(p1x, p1y, thick * 2.2f, fade(color, 0.25f));
            c.glow(p2x, p2y, thick * 2.2f, fade(color, 0.25f));

            c.line(thick, fade(color, 0.96f), p1x, p1y, vx, vy);
            c.line(thick, fade(color, 0.96f), vx, vy, p2x, p2y);
            c.glow(vx, vy, thick * 0.52f, fade(color, 0.96f));
        }
        }
    
    }

    private static int fade(int argb, float alpha) {
        return (int) (Math.clamp(alpha, 0, 1) * 255) << 24 | argb & 0xFFFFFF;
    }

    /** Returns {x, y, depth} or null when behind the camera. */
    private static float[] project(Vec3 p) {
        double x = p.x - eye.x, y = p.y - eye.y, z = p.z - eye.z;
        double depth = x * forward[0] + y * forward[1] + z * forward[2];
        if (depth < 0.15) return null;
        double r = x * right[0] + y * right[1] + z * right[2], u = x * up[0] + y * up[1] + z * up[2];
        return new float[]{(float) (cx + r / depth * focal), (float) (cy - u / depth * focal), (float) depth};
    }

    private static void segment(Canvas c, Vec3 a, Vec3 b, float width, int color) {
        float[] s = project(a), e = project(b);
        if (s != null && e != null) c.line(width, color, s[0], s[1], e[0], e[1]);
    }

    private static void circle(Canvas c, Vec3 center, double radius, float width, int color) {
        Vec3 last = center.add(radius, 0, 0);
        for (int i = 1; i <= 40; i++) {
            double a = i * Math.PI / 20;
            Vec3 next = center.add(Math.cos(a) * radius, 0, Math.sin(a) * radius);
            segment(c, last, next, width, color);
            last = next;
        }
    }
}
