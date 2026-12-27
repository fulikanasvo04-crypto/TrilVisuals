package dev.tril.ui;

import dev.tril.config.Config;
import dev.tril.game.Game;
import dev.tril.modules.Modules;
import dev.tril.render.Canvas;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class WorldFx {
    private static Vec3 eye;
    private static double[] fwd, rgt, up;
    private static float focal, cx, cy;
    private static double spin;
    private static long spinTime;

    static void overlay(Canvas c, Minecraft mc, float dt) {
        Camera cam = mc.gameRenderer.mainCamera();
        eye = cam.position();
        double y = Math.toRadians(cam.yRot()), p = Math.toRadians(cam.xRot());
        fwd = new double[]{-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p)};
        rgt = new double[]{-Math.cos(y), 0, -Math.sin(y)};
        up = new double[]{rgt[1]*fwd[2]-rgt[2]*fwd[1], rgt[2]*fwd[0]-rgt[0]*fwd[2], rgt[0]*fwd[1]-rgt[1]*fwd[0]};
        cx = c.width / 2; cy = c.height / 2;
        focal = (float) (cy / Math.tan(Math.toRadians(Game.fov) / 2));
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        double time = (System.currentTimeMillis() % 1_000_000) / 1000.0;

        renderSkyShader(c, mc, time);

        if (Modules.JUMP_CIRCLE.enabled) {
            long now = System.currentTimeMillis();
            for (Game.Wave w : Game.waves) {
                float age = (now - w.born()) / 800f;
                if (age < 1) circle(c, w.at(), 0.3 + 1.4 * (1 - (1 - age) * (1 - age)), 3, fade(Config.to(), 1 - age));
            }
        }
        if (Modules.TRAIL.enabled) {
            Vec3 last = null; int i = 0, sz = Game.trail.size();
            for (Vec3 pt3 : Game.trail) {
                if (last != null) segment(c, last, pt3, 4f * i / sz + 1, fade(Config.from(), (float) i / sz));
                last = pt3; i++;
            }
        }
        if (Modules.LUME.enabled && mc.player != null && mc.level != null) {
            var pm = Modules.LUME;
            int mode = pm.get("mode") != null ? pm.get("mode").index() : 0;
            int shape = pm.get("shape") != null ? pm.get("shape").index() : 0;
            int cnt = (int) pm.v();
            if ((mode == 1 && mc.player.getDeltaMovement().horizontalDistance() > 0.005) || mode == 2) {
                Vec3 base = mc.player.getPosition(pt);
                for (int i = 0; i < cnt; i++) {
                    double a = i * 2.399 + time * 0.45, r = 1.0 + (i % 5) * 0.42;
                    Vec3 pos = base.add(Math.cos(a) * r, 0.35 + (i % 4) * 0.48 + Math.sin(time * 2.2 + i) * 0.25, Math.sin(a) * r);
                    if (visible(mc, pos)) {
                        float[] s = project(pos);
                        if (s != null) drawParticle(c, shape, s[0], s[1], Math.clamp(focal * 0.11f / s[2], 3.5f, 18f), time * 1.8 + i, fade(i % 2 == 0 ? Config.from() : Config.to(), 0.92f));
                    }
                }
            }
            LivingEntity ht = Game.target(mc);
            float ha = (System.currentTimeMillis() - Game.lastHit) / 1000f;
            if ((mode == 0 || mode == 2) && ht != null && ha >= 0 && ha < 1.2f) {
                Vec3 tb = ht.getPosition(pt).add(0, ht.getBbHeight() * 0.5, 0);
                float fadeOut = 1f - ha / 1.2f;
                for (int i = 0; i < cnt; i++) {
                    double a = i * 2.399 + ha * 3.0, ex = 0.35 + ha * (1.25 + (i % 4) * 0.25);
                    Vec3 pos = tb.add(Math.cos(a) * ex, Math.sin(i * 1.7 + ha * 3.5) * (0.45 + ha * 0.55), Math.sin(a) * ex);
                    if (visible(mc, pos)) {
                        float[] s = project(pos);
                        if (s != null) drawParticle(c, shape, s[0], s[1], Math.clamp(focal * 0.13f / s[2], 4f, 22f), ha * 4.0 + i, fade(i % 2 == 0 ? Config.from() : Config.to(), 0.96f * fadeOut));
                    }
                }
            }
        }
        LivingEntity target = Game.target(mc);
        if (Modules.TARGET_ESP.enabled && target != null && mc.player.hasLineOfSight(target)) esp(c, target, pt);
        renderHandShader(c, mc, time);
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
            c.line(1.6f, Config.to(), cx - n - 3, cy, cx - 3, cy); c.line(1.6f, Config.to(), cx + 3, cy, cx + n + 3, cy);
            c.line(1.6f, Config.to(), cx, cy - n - 3, cx, cy - 3); c.line(1.6f, Config.to(), cx, cy + 3, cx, cy + n + 3);
        }
    }

    private static void renderSkyShader(Canvas c, Minecraft mc, double time) {
        if (!Modules.SKY_SHADERS.enabled || mc.level == null || mc.player == null) return;
        var sm = Modules.SKY_SHADERS;
        int mode = sm.get("mode").index();
        float alpha = sm.get("alpha").value / 100f;
        int stars = (int) sm.get("stars").value;
        int col1 = switch (mode) {
            case 1 -> 0xFF1A103C;
            case 2 -> 0xFFFF5E3A;
            case 3 -> 0xFF000000 | (int) sm.get("r").value << 16 | (int) sm.get("g").value << 8 | (int) sm.get("b").value;
            default -> Config.from();
        };
        int col2 = switch (mode) {
            case 1 -> 0xFF5B2EFF;
            case 2 -> 0xFFA820FF;
            case 3 -> col1;
            default -> Config.to();
        };
        for (int i = 0; i < 24; i++) {
            double az = i * Math.PI / 12 + time * 0.04;
            double el = 0.28 + (i % 4) * 0.22;
            Vec3 skyPt = eye.add(Math.cos(az) * Math.cos(el) * 60, Math.sin(el) * 60, Math.sin(az) * Math.cos(el) * 60);
            if (visible(mc, skyPt)) {
                float[] s = project(skyPt);
                if (s != null) {
                    int col = lerp(col1, col2, (float) ((Math.sin(az + time * 0.3) + 1) * 0.5));
                    c.glow(s[0], s[1], Math.max(85f, c.width * 0.16f), fade(col, alpha * 0.28f));
                }
            }
        }
        for (int i = 0; i < stars; i++) {
            double az = i * 2.39996 + time * 0.025;
            double el = 0.14 + ((i * 37) % 100) / 100.0 * 0.82;
            Vec3 starPt = eye.add(Math.cos(az) * Math.cos(el) * 75, Math.sin(el) * 75, Math.sin(az) * Math.cos(el) * 75);
            if (visible(mc, starPt)) {
                float[] s = project(starPt);
                if (s != null) {
                    float twinkle = (float) (0.45 + 0.55 * Math.sin(time * 3.0 + i * 1.7));
                    float sz = 1.6f + (i % 3) * 0.9f;
                    int sCol = lerp(col2, 0xFFFFFFFF, 0.65f);
                    c.glow(s[0], s[1], sz * 2.2f, fade(sCol, alpha * twinkle * 0.85f));
                }
            }
        }
    }

    private static void renderHandShader(Canvas c, Minecraft mc, double time) {
        if (!Modules.HAND_SHADERS.enabled || mc.player == null || !mc.options.getCameraType().isFirstPerson()) return;
        var hm = Modules.HAND_SHADERS;
        int mode = hm.get("mode").index();
        float alpha = hm.get("alpha").value / 100f;
        float speed = hm.get("speed").value;
        int col = switch (mode) {
            case 1 -> java.awt.Color.HSBtoRGB((float) ((time * speed * 0.18) % 1.0), 0.85f, 1.0f);
            case 2 -> lerp(Config.from(), Config.to(), (float) ((Math.sin(time * speed * 2.5) + 1) * 0.5));
            case 3 -> 0xFF000000 | (int) hm.get("r").value << 16 | (int) hm.get("g").value << 8 | (int) hm.get("b").value;
            default -> Config.to();
        };
        float pulse = mode == 2 ? (float) (0.65 + 0.35 * Math.sin(time * speed * 3.0)) : 1.0f;
        float swing = mc.player.getAttackAnim(mc.getDeltaTracker().getGameTimeDeltaPartialTick(true));
        float rx = c.width * 0.80f - swing * 28f;
        float ry = c.height * 0.78f + (float) Math.sin(time * 2.0) * 4f - swing * 18f;
        float rSize = Math.min(c.width, c.height) * 0.24f;
        c.glow(rx, ry, rSize, fade(col, alpha * pulse * 0.36f));
        c.glow(rx + 18f, ry + 18f, rSize * 0.62f, fade(lerp(col, 0xFFFFFFFF, 0.35f), alpha * pulse * 0.28f));
        if (!mc.player.getOffhandItem().isEmpty()) {
            float lx = c.width * 0.20f;
            float ly = c.height * 0.80f + (float) Math.cos(time * 2.0) * 4f;
            c.glow(lx, ly, rSize * 0.88f, fade(col, alpha * pulse * 0.32f));
        }
    }

    private static boolean visible(Minecraft mc, Vec3 pos) {
        return mc.level.clip(new ClipContext(eye, pos, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() == HitResult.Type.MISS;
    }

    private static void drawParticle(Canvas c, int shape, float x, float y, float sz, double rot, int col) {
        float a = ((col >>> 24) & 0xFF) / 255f;
        c.glow(x, y, sz * 1.45f, fade(col, a * 0.35f));
        switch (shape) {
            case 0 -> {
                float st = Math.max(1.3f, sz * 0.16f);
                for (int i = 0; i < 5; i++) {
                    double a1 = rot + i * Math.PI * 0.4, a2 = rot + (i + 2) * Math.PI * 0.4;
                    c.line(st, col, x + (float) Math.cos(a1) * sz, y + (float) Math.sin(a1) * sz, x + (float) Math.cos(a2) * sz, y + (float) Math.sin(a2) * sz);
                }
                c.glow(x, y, sz * 0.45f, fade(0xFFFFFFFF, a * 0.85f));
            }
            case 2 -> {
                float st = Math.max(1.4f, sz * 0.18f), cs = (float) Math.cos(rot), sn = (float) Math.sin(rot);
                c.line(st, col, x - cs * sz, y - sn * sz, x + cs * sz, y + sn * sz);
                c.line(st, col, x + sn * sz, y - cs * sz, x - sn * sz, y + cs * sz);
                c.glow(x, y, sz * 0.5f, fade(0xFFFFFFFF, a * 0.9f));
            }
            case 3 -> {
                float st = Math.max(1.2f, sz * 0.15f);
                for (int i = 0; i < 3; i++) {
                    double ang = rot + i * Math.PI / 3;
                    float dx = (float) Math.cos(ang) * sz, dy = (float) Math.sin(ang) * sz;
                    c.line(st, col, x - dx, y - dy, x + dx, y + dy);
                }
                c.glow(x, y, sz * 0.4f, fade(0xFFFFFFFF, a * 0.8f));
            }
            default -> {
                c.glow(x, y, sz, col);
                c.glow(x, y, sz * 0.42f, fade(0xFFFFFFFF, a * 0.85f));
            }
        }
    }

    private static void esp(Canvas c, LivingEntity target, float pt) {
        var m = Modules.TARGET_ESP;
        long now = System.nanoTime();
        spin += Math.min((now - spinTime) / 1.0e9, 0.05) * m.get("speed").value;
        spinTime = now;
        float sc = m.get("size").value / 100f;
        boolean theme = m.get("color").index() == 0;
        int col1 = theme ? Config.from() : (0xFF000000 | (int) m.get("r").value << 16 | (int) m.get("g").value << 8 | (int) m.get("b").value);
        int col2 = theme ? Config.to() : col1;
        float hitAge = (System.currentTimeMillis() - Game.lastHit) / 600f, hurt = (hitAge >= 0 && hitAge < 1f) ? (1f - hitAge) : 0f;
        if (hurt > 0) { col1 = lerp(col1, 0xFFFF1A35, hurt); col2 = lerp(col2, 0xFFFF1A35, hurt); }
        Vec3 base = target.getPosition(pt);
        double h = target.getBbHeight(), rad = target.getBbWidth() * 0.85 * sc;
        switch (m.get("mode").index()) {
            case 0 -> {
                double wave = 0.5 + 0.46 * Math.sin(spin * 2.2), dir = Math.cos(spin * 2.2);
                for (int l = 6; l >= 0; l--) {
                    double yPos = Math.clamp(h * wave - dir * l * 0.045 * h, 0.05, h - 0.05);
                    circle(c, base.add(0, yPos, 0), rad, l == 0 ? 2.6f : 1.8f, fade(lerp(col1, col2, (float) (yPos / h)), l == 0 ? 0.98f : 0.35f * (1f - l / 7f)));
                }
                Vec3 mc3 = base.add(0, h * wave, 0);
                for (int i = 0; i < 24; i++) {
                    double a = i * Math.PI / 12 + spin * 1.5;
                    float[] s = project(mc3.add(Math.cos(a) * rad, 0, Math.sin(a) * rad));
                    if (s != null) c.glow(s[0], s[1], Math.clamp(focal * 0.055f * sc / s[2], 2f, 14f), fade(lerp(col1, col2, (float) ((Math.sin(a) + 1) * 0.5)), 0.55f));
                }
            }
            case 1 -> {
                for (int soul = 0; soul < 3; soul++) {
                    int sCol = soul % 2 == 0 ? col1 : col2;
                    for (int t = 14; t >= 0; t--) {
                        double a = spin * 2.4 + soul * Math.PI * 2 / 3 - t * 0.11;
                        float[] s = project(base.add(Math.cos(a) * rad, h * 0.5 + Math.sin(a * 1.6 + soul * 2.1) * h * 0.34, Math.sin(a) * rad));
                        if (s != null) {
                            float k = 1f - t / 15f, rg = Math.clamp(focal * 0.11f * sc / s[2], 2.5f, 34f) * (0.35f + 0.65f * k);
                            c.glow(s[0], s[1], rg, fade(sCol, 0.85f * k * k));
                            if (t == 0) c.glow(s[0], s[1], rg * 0.42f, fade(0xFFFFFFFF, 0.95f));
                        }
                    }
                }
            }
            default -> {
                float[] s = project(base.add(0, h * 0.52, 0));
                if (s != null) {
                    float sz = Math.clamp(focal * (float) h * 0.31f / s[2], 16, 135) * sc * (1f + hurt * 0.18f);
                    float rot = (float) (Math.PI / 4 + spin), arm = sz * 0.48f, st = Math.max(2.4f, sz * 0.072f), gr = Math.max(7f, sz * 0.24f);
                    float cs = (float) Math.cos(rot), sn = (float) Math.sin(rot);
                    float[][] corners = {{-sz,-sz,1,0,0,1},{sz,-sz,-1,0,0,1},{sz,sz,-1,0,0,-1},{-sz,sz,1,0,0,-1}};
                    for (int idx = 0; idx < 4; idx++) {
                        float[] k = corners[idx]; int cc = lerp(col1, col2, idx / 3f);
                        float lx = k[0], ly = k[1], ex1 = lx + k[2] * arm, ey1 = ly + k[3] * arm, ex2 = lx + k[4] * arm, ey2 = ly + k[5] * arm;
                        float px = s[0] + lx * cs - ly * sn, py = s[1] + lx * sn + ly * cs;
                        float p1x = s[0] + ex1 * cs - ey1 * sn, p1y = s[1] + ex1 * sn + ey1 * cs;
                        float p2x = s[0] + ex2 * cs - ey2 * sn, p2y = s[1] + ex2 * sn + ey2 * cs;
                        c.glow(px, py, gr, fade(cc, 0.42f)); c.glow((px+p1x)*0.5f, (py+p1y)*0.5f, gr*0.85f, fade(cc, 0.30f)); c.glow((px+p2x)*0.5f, (py+p2y)*0.5f, gr*0.85f, fade(cc, 0.30f));
                        c.glow(p1x, p1y, gr*0.65f, fade(cc, 0.25f)); c.glow(p2x, p2y, gr*0.65f, fade(cc, 0.25f));
                        c.line(st*2.4f, fade(cc, 0.24f), px, py, p1x, p1y); c.line(st*2.4f, fade(cc, 0.24f), px, py, p2x, p2y);
                        c.line(st, fade(cc, 0.98f), px, py, p1x, p1y); c.line(st, fade(cc, 0.98f), px, py, p2x, p2y);
                        c.glow(px, py, st*0.85f, fade(0xFFFFFFFF, 0.65f)); c.glow(p1x, p1y, st*0.75f, fade(cc, 0.9f)); c.glow(p2x, p2y, st*0.75f, fade(cc, 0.9f));
                    }
                }
            }
        }
    }

    private static int lerp(int c1, int c2, float t) {
        t = Math.clamp(t, 0f, 1f);
        int r = (int) (((c1 >> 16) & 0xFF) + (((c2 >> 16) & 0xFF) - ((c1 >> 16) & 0xFF)) * t);
        int g = (int) (((c1 >> 8) & 0xFF) + (((c2 >> 8) & 0xFF) - ((c1 >> 8) & 0xFF)) * t);
        int b = (int) ((c1 & 0xFF) + ((c2 & 0xFF) - (c1 & 0xFF)) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int fade(int argb, float a) { return (int) (Math.clamp(a, 0, 1) * 255) << 24 | argb & 0xFFFFFF; }

    private static float[] project(Vec3 p) {
        double x = p.x - eye.x, y = p.y - eye.y, z = p.z - eye.z, d = x * fwd[0] + y * fwd[1] + z * fwd[2];
        if (d < 0.15) return null;
        return new float[]{(float) (cx + (x * rgt[0] + y * rgt[1] + z * rgt[2]) / d * focal), (float) (cy - (x * up[0] + y * up[1] + z * up[2]) / d * focal), (float) d};
    }

    private static void segment(Canvas c, Vec3 a, Vec3 b, float w, int col) { float[] s = project(a), e = project(b); if (s != null && e != null) c.line(w, col, s[0], s[1], e[0], e[1]); }

    private static void circle(Canvas c, Vec3 ctr, double r, float w, int col) {
        Vec3 last = ctr.add(r, 0, 0);
        for (int i = 1; i <= 48; i++) { double a = i * Math.PI / 24; Vec3 nxt = ctr.add(Math.cos(a) * r, 0, Math.sin(a) * r); segment(c, last, nxt, w, col); last = nxt; }
    }
}

