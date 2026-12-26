package dev.tril.ui;

import dev.tril.config.Config;
import dev.tril.game.Game;
import dev.tril.modules.Modules;
import dev.tril.render.Canvas;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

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
        up = new double[]{right[1] * forward[2] - right[2] * forward[1], right[2] * forward[0] - right[0] * forward[2], right[0] * forward[1] - right[1] * forward[0]};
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

        if (Modules.PARTICLES.enabled && mc.player != null) {
            var pm = Modules.PARTICLES;
            var modeSetting = pm.get("mode") != null ? pm.get("mode") : pm.get("spawn");
            int modeIdx = modeSetting != null ? modeSetting.index() : 0;
            int count = (int) pm.v();
            double speed = mc.player.getDeltaMovement().horizontalDistance();
            if ((modeIdx == 1 && speed > 0.01) || modeIdx == 2) {
                Vec3 base = mc.player.getPosition(partial);
                for (int i = 0; i < count; i++) {
                    double angle = i * 2.399 + time * 0.15, radius = 1.8 + (i % 7) * 0.7;
                    float[] s = project(base.add(Math.cos(angle) * radius, 0.4 + (i % 5) * 0.55 + Math.sin(time + i) * 0.3, Math.sin(angle) * radius));
                    if (s != null) c.glow(s[0], s[1], Math.clamp(focal * 0.05f / s[2], 1.5f, 14), fade(i % 2 == 0 ? Config.from() : Config.to(), 0.8f));
                }
            }
            LivingEntity hitTarget = Game.target(mc);
            float hitAge = (System.currentTimeMillis() - Game.lastHit) / 1000f;
            if ((modeIdx == 0 || modeIdx == 2) && hitTarget != null && hitAge >= 0 && hitAge < 1.2f) {
                Vec3 targetBase = hitTarget.getPosition(partial).add(0, hitTarget.getBbHeight() * 0.5, 0);
                float fadeOut = 1f - (hitAge / 1.2f);
                for (int i = 0; i < count; i++) {
                    double angle = i * 2.399 + hitAge * 2.5, expand = 0.4 + hitAge * (1.1 + (i % 4) * 0.25);
                    double dy = Math.sin(i * 1.7 + hitAge * 3.0) * (0.4 + hitAge * 0.5);
                    float[] s = project(targetBase.add(Math.cos(angle) * expand, dy, Math.sin(angle) * expand));
                    if (s != null) c.glow(s[0], s[1], Math.clamp(focal * 0.06f / s[2], 2f, 16), fade(i % 2 == 0 ? Config.from() : Config.to(), 0.95f * fadeOut));
                }
            }
        }

        LivingEntity target = Game.target(mc);
        if (Modules.TARGET_ESP.enabled && target != null && mc.player.hasLineOfSight(target)) esp(c, target, partial);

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

    private static double spin;
    private static long spinTime;

    private static void esp(Canvas c, LivingEntity target, float partial) {
        var m = Modules.TARGET_ESP;
        long now = System.nanoTime();
        spin += Math.min((now - spinTime) / 1.0e9, 0.05) * m.get("speed").value;
        spinTime = now;
        float scale = m.get("size").value / 100f;
        int color = m.get("color").index() == 0 ? Config.to()
                : 0xFF000000 | (int) m.get("r").index() << 16 | (int) m.get("g").index() << 8 | (int) m.get("b").index();
        Vec3 base = target.getPosition(partial);
        double h = target.getBbHeight(), radius = target.getBbWidth() * 0.9 * scale;

        switch (m.get("mode").index()) {
            case 0 -> circle(c, base.add(0, h * (0.5 + 0.45 * Math.sin(spin * 1.6)), 0), radius, 2.5f, color);
            case 1 -> {
                for (int soul = 0; soul < 3; soul++) {
                    for (int t = 0; t < 10; t++) {
                        double angle = spin * 2 + soul * Math.PI * 2 / 3 - t * 0.13;
                        float[] s = project(base.add(Math.cos(angle) * radius, h * 0.5 + Math.sin(angle * 1.5 + soul) * h * 0.3, Math.sin(angle) * radius));
                        if (s != null) c.glow(s[0], s[1], Math.clamp(focal * 0.09f * scale / s[2], 2, 30) * (1 - t / 12f), fade(color, 1 - t / 10f));
                    }
                }
            }
            default -> {
                float[] s = project(base.add(0, h * 0.5, 0));
                if (s != null) {
                    float size = Math.clamp(focal * (float) h * 0.32f / s[2], 14, 130) * scale;
                    float rot = (float) (Math.PI / 4 + spin), arm = size * 0.52f;
                    float stroke = Math.max(2.2f, size * 0.075f), glowRadius = Math.max(6f, size * 0.22f);
                    float cos = (float) Math.cos(rot), sin = (float) Math.sin(rot);
                    float[][] corners = {{-size, -size, 1, 0, 0, 1}, {size, -size, -1, 0, 0, 1}, {size, size, -1, 0, 0, -1}, {-size, size, 1, 0, 0, -1}};
                    for (float[] corner : corners) {
                        float lx = corner[0], ly = corner[1], ex1 = lx + corner[2] * arm, ey1 = ly + corner[3] * arm, ex2 = lx + corner[4] * arm, ey2 = ly + corner[5] * arm;
                        float px = s[0] + lx * cos - ly * sin, py = s[1] + lx * sin + ly * cos;
                        float p1x = s[0] + ex1 * cos - ey1 * sin, p1y = s[1] + ex1 * sin + ey1 * cos;
                        float p2x = s[0] + ex2 * cos - ey2 * sin, p2y = s[1] + ex2 * sin + ey2 * cos;
                        c.glow(px, py, glowRadius, fade(color, 0.38f));
                        c.glow((px + p1x) * 0.5f, (py + p1y) * 0.5f, glowRadius * 0.85f, fade(color, 0.28f));
                        c.glow((px + p2x) * 0.5f, (py + p2y) * 0.5f, glowRadius * 0.85f, fade(color, 0.28f));
                        c.line(stroke * 2.2f, fade(color, 0.25f), px, py, p1x, p1y);
                        c.line(stroke * 2.2f, fade(color, 0.25f), px, py, p2x, p2y);
                        c.line(stroke, fade(color, 0.98f), px, py, p1x, p1y);
                        c.line(stroke, fade(color, 0.98f), px, py, p2x, p2y);
                    }
                }
            }
        }
    }

    private static int fade(int argb, float alpha) { return (int) (Math.clamp(alpha, 0, 1) * 255) << 24 | argb & 0xFFFFFF; }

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
