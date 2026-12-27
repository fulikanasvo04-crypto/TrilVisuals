package dev.tril.ui;

import dev.tril.config.Config;
import dev.tril.game.Game;
import dev.tril.modules.Module;
import dev.tril.modules.Modules;
import dev.tril.render.Canvas;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class WorldFx {
    private static Vec3 eye;
    private static double[] fwd, rgt, up;
    private static float focal, cx, cy;
    private static double spin;
    private static float spread;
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

        if (Modules.JUMP_CIRCLE.enabled) jumpCircles(c, time);
        if (Modules.TRAIL.enabled) trail(c, mc, pt, time);
        if (Modules.BLOCK_OVERLAY.enabled) blockOverlay(c, mc, time);
        if (Modules.FIRE_FLY.enabled) fireFlies(c, mc, pt, dt, time);
        else fireflies.clear();
        if (Modules.KILL_EFFECT.enabled) killEffects(c, time);
        if (Modules.LUME.enabled) particles(c, mc, pt, dt);
        else sparks.clear();
        if (Modules.HITBOX.enabled) hitboxes(c, mc, pt);
        LivingEntity target = Game.target(mc);
        if (Modules.TARGET_ESP.enabled && target != null && mc.player.hasLineOfSight(target)) esp(c, target, pt);
        if (Modules.HIT_MARKER.enabled) hitMarker(c);
        if (Modules.CROSSHAIR.enabled && mc.options.getCameraType().isFirstPerson()) crosshair(c, mc, pt, dt);
    }

    private static int trailColor(float f, double time) {
        var m = Modules.TRAIL;
        return switch (m.get("color").index()) {
            case 1 -> 0xFF000000 | java.awt.Color.HSBtoRGB((float) ((time * 0.25 + f * 0.6) % 1.0), 0.75f, 1f);
            case 2 -> custom(m);
            default -> lerp(Config.to(), Config.from(), f); // from() at the player, to() at the tail
        };
    }

    private static void trail(Canvas c, Minecraft mc, float pt, double time) {
        var m = Modules.TRAIL;
        int mode = m.get("mode").index(), size = Game.trail.size();
        float width = m.get("width").value;
        boolean firstPerson = mc.options.getCameraType().isFirstPerson();
        // In first person skip the closest 4 points and anything within 0.75 blocks; F5 shows the full trail from the feet
        int endIndex = firstPerson ? Math.max(0, size - 4) : size - 1;
        double skip = firstPerson ? 0.75 : 0.0;
        Vec3 feet = mc.player.getPosition(pt);
        Vec3[] p = Game.trail.toArray(new Vec3[0]);
        for (int i = 0; i < endIndex && i + 1 < size; i++) {
            Vec3 a = p[i], b = p[i + 1];
            double moved = a.distanceTo(b);
            if (moved < 0.02 || moved > 6) continue; // standing still or teleported
            if (firstPerson && Math.hypot(b.x - feet.x, b.z - feet.z) < skip) continue;
            float f = (float) (i + 1) / size;
            long id = Game.trailCount - size + i;
            if (mode == 2) {
                double seed = id * 2.399;
                for (int k = 0; k < 2; k++) {
                    Vec3 at = a.lerp(b, k * 0.5).add(Math.cos(seed + k * 3) * 0.18, 0.12 + 0.12 * Math.sin(seed * 1.7 + time * 2 + k), Math.sin(seed + k * 3) * 0.18);
                    float[] s = project(at);
                    if (s != null) drawParticle(c, (int) ((id + k) & 1), s[0], s[1], Math.clamp(focal * 0.018f * width / s[2], 1.5f, 20f) * (0.4f + 0.6f * f),
                            time * 2 + seed, fade(trailColor(f, time), f), 0.6f);
                }
                continue;
            }
            if (mode == 3 && Math.floorMod(id, 4L) >= 2) continue;
            // Catmull-Rom: a smooth curve through the tick positions
            Vec3 before = p[Math.max(0, i - 1)], after = p[Math.min(size - 1, i + 2)];
            Vec3 last = a;
            for (int k = 1; k <= 4; k++) {
                double t = k / 4.0, t2 = t * t, t3 = t2 * t;
                Vec3 next = before.scale(-0.5 * t3 + t2 - 0.5 * t).add(a.scale(1.5 * t3 - 2.5 * t2 + 1))
                        .add(b.scale(-1.5 * t3 + 2 * t2 + 0.5 * t)).add(after.scale(0.5 * t3 - 0.5 * t2));
                float g = (float) (i + t) / size;
                int col = trailColor(g, time);
                if (mode == 1) {
                    segment(c, last, next, width * 0.7f, fade(col, g));
                } else {
                    float w = width * (0.25f + 0.75f * g);
                    segment(c, last, next, w * 3.5f, fade(col, 0.12f * g));
                    segment(c, last, next, w * 2f, fade(col, 0.28f * g));
                    segment(c, last, next, w, fade(col, g));
                    if (mode == 0) segment(c, last, next, w * 0.35f, fade(0xFFFFFFFF, 0.7f * g));
                }
                last = next;
            }
        }
    }

    private static final class Spark {
        Vec3 pos, velocity;
        final Vec3 center; // null for hit bursts
        double angle, radius;
        float age;
        final float life;
        final int color;

        Spark(Vec3 pos, Vec3 velocity, Vec3 center, float life, int color) {
            this.pos = pos;
            this.velocity = velocity;
            this.center = center;
            this.life = life;
            this.color = color;
        }
    }

    private static final java.util.ArrayList<Spark> sparks = new java.util.ArrayList<>();
    private static final java.util.Random random = new java.util.Random();
    private static long seenHit;
    private static float walkDebt;
    private static net.minecraft.world.level.Level sparkLevel;

    private static void particles(Canvas c, Minecraft mc, float pt, float dt) {
        var m = Modules.LUME;
        int mode = m.get("mode").index(), shape = m.get("shape").index(), count = (int) m.get("count").value;
        float scale = m.get("size").value / 100f, glow = m.get("glow").value / 100f;
        if (sparkLevel != mc.level) {
            sparks.clear();
            sparkLevel = mc.level;
        }

        if (Game.lastHit != seenHit) {
            seenHit = Game.lastHit;
            if (mode != 1 && System.currentTimeMillis() - seenHit < 500) {
                LivingEntity hit = Game.attacked() != null ? Game.attacked() : Game.target(mc);
                Vec3 from = hit != null ? hit.getPosition(pt).add(0, hit.getBbHeight() * 0.6, 0)
                        : mc.player.getEyePosition(pt).add(mc.player.getViewVector(pt).scale(2));
                for (int i = 0; i < count; i++) {
                    double a = random.nextDouble() * Math.PI * 2, speed = 1.5 + random.nextDouble() * 3;
                    Vec3 velocity = new Vec3(Math.cos(a) * speed, 0.5 + random.nextDouble() * 3, Math.sin(a) * speed);
                    sparks.add(new Spark(from, velocity, null, 0.8f + random.nextFloat() * 0.6f, i % 2 == 0 ? Config.from() : Config.to()));
                }
            }
        }

        if (mode != 0 && mc.player.getDeltaMovement().horizontalDistance() > 0.005) {
            walkDebt += count * dt;
            while (walkDebt >= 1) {
                walkDebt--;
                Vec3 base = mc.player.getPosition(pt);
                Spark s = new Spark(base, Vec3.ZERO, base.add(0, random.nextDouble() * 0.8, 0), 1.2f + random.nextFloat() * 0.6f,
                        random.nextBoolean() ? Config.from() : Config.to());
                s.angle = random.nextDouble() * Math.PI * 2;
                s.radius = 0.7 + random.nextDouble() * 0.9;
                s.pos = s.center.add(Math.cos(s.angle) * s.radius, 0, Math.sin(s.angle) * s.radius);
                sparks.add(s);
            }
        }
        while (sparks.size() > 240) sparks.removeFirst();

        float drag = (float) Math.exp(-2.8 * dt);
        for (var it = sparks.iterator(); it.hasNext(); ) {
            Spark s = it.next();
            s.age += dt;
            if (s.age >= s.life) {
                it.remove();
                continue;
            }
            if (s.center == null) {
                s.velocity = new Vec3(s.velocity.x * drag, s.velocity.y * drag - 4.5 * dt, s.velocity.z * drag);
                s.pos = s.pos.add(s.velocity.scale(dt));
            } else {
                s.angle += dt * 2.6;
                s.pos = s.center.add(Math.cos(s.angle) * s.radius, s.age * 0.9, Math.sin(s.angle) * s.radius);
            }
            if (!visible(mc, s.pos)) continue;
            float[] at = project(s.pos);
            if (at == null) continue;
            float left = 1 - s.age / s.life, appear = Math.min(1, s.age * 8);
            float sz = Math.clamp(focal * 0.09f * scale / at[2], 2f, 26f * scale) * (0.5f + 0.5f * left);
            drawParticle(c, shape, at[0], at[1], sz, s.age * 3 + s.angle, fade(s.color, Math.min(1, left * 1.6f) * appear), glow);
        }
    }

    private static boolean visible(Minecraft mc, Vec3 pos) {
        return mc.level.clip(new ClipContext(eye, pos, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() == HitResult.Type.MISS;
    }

    private static void drawParticle(Canvas c, int shape, float x, float y, float sz, double rot, int col, float glow) {
        float a = ((col >>> 24) & 0xFF) / 255f;
        if (glow > 0) c.glow(x, y, sz * (1.2f + glow), fade(col, a * 0.6f * glow));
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
        float hurt = Game.hurt(target);
        float sc = m.get("size").value / 100f * (1 + 0.14f * hurt); // every mode swells a little on a hit
        boolean theme = m.get("color").index() == 0;
        int col1 = theme ? Config.from() : (0xFF000000 | (int) m.get("r").value << 16 | (int) m.get("g").value << 8 | (int) m.get("b").value);
        int col2 = theme ? Config.to() : col1;
        if (m.get("color").index() == 2) {
            float hue = (System.currentTimeMillis() % 4000) / 4000f;
            col1 = 0xFF000000 | java.awt.Color.HSBtoRGB(hue, 0.75f, 1f);
            col2 = 0xFF000000 | java.awt.Color.HSBtoRGB(hue + 0.22f, 0.75f, 1f);
        }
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
            case 3 -> chains(c, base.add(0, h * 0.5, 0), h, target.getBbWidth() * 0.95 * sc, col1, col2);
            case 4 -> lightning(c, base, h, target.getBbWidth() * 0.8 * sc, col1, col2, hurt, m.get("speed").value);
            case 5 -> atom(c, base.add(0, h * 0.5, 0), Math.max(rad * 1.3, h * 0.45 * sc), sc, col1, col2);
            case 6 -> helix(c, base, h, Math.max(rad, 0.4 * sc), sc, col1, col2);
            case 7 -> sigil(c, base.add(0, 0.03, 0), Math.max(0.9 * sc, rad * 2), col1, col2, hurt);
            case 8 -> box(c, base, h, Math.max(rad, 0.4 * sc), sc, col1, col2, hurt);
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

    /** A polyline drawn as a wide soft stroke under a thin bright one; width is in blocks. */
    private static void neon(Canvas c, double width, int col, float alpha, Vec3... pts) {
        float[] xy = new float[pts.length * 2];
        float depth = 0;
        for (int i = 0; i < pts.length; i++) {
            float[] s = project(pts[i]);
            if (s == null) return; // the piece reaches behind the camera
            xy[i * 2] = s[0];
            xy[i * 2 + 1] = s[1];
            depth = s[2];
        }
        float w = Math.clamp((float) (focal * width / depth), 0.8f, 5f);
        c.line(w * 3.2f, fade(col, 0.2f * alpha), xy);
        c.line(w, fade(col, alpha), xy);
    }

    /** Glowing ball with a white core; size is in blocks. */
    private static void orb(Canvas c, Vec3 at, double size, int col, float alpha) {
        float[] s = project(at);
        if (s == null) return;
        float r = Math.clamp((float) (focal * size / s[2]), 1.2f, 16f);
        c.glow(s[0], s[1], r * 3, fade(col, 0.65f * alpha));
        c.rect(s[0] - r * 0.7f, s[1] - r * 0.7f, r * 1.4f, r * 1.4f, r * 0.7f, fade(col, alpha));
        c.rect(s[0] - r * 0.35f, s[1] - r * 0.35f, r * 0.7f, r * 0.7f, r * 0.35f, fade(0xFFFFFFFF, alpha));
    }

    private static void atom(Canvas c, Vec3 mid, double r, float sc, int col1, int col2) {
        double[] tilts = {Math.PI / 3, -Math.PI / 3, 0};
        for (int o = 0; o < 3; o++) {
            double tilt = tilts[o], yaw = spin * 0.35;
            java.util.function.DoubleFunction<Vec3> orbit = a -> {
                double x = Math.cos(a) * r, y = Math.sin(a) * Math.sin(tilt) * r, z = Math.sin(a) * Math.cos(tilt) * r;
                return mid.add(x * Math.cos(yaw) - z * Math.sin(yaw), y, x * Math.sin(yaw) + z * Math.cos(yaw));
            };
            Vec3 last = orbit.apply(0);
            for (int i = 1; i <= 40; i++) {
                Vec3 next = orbit.apply(i * Math.PI / 20);
                segment(c, last, next, 1, fade(lerp(col1, col2, o / 2f), 0.25f));
                last = next;
            }
            double head = spin * 2.6 + o * 2.1;
            for (int t = 14; t >= 1; t--) { // the tail fades from the first colour into the second
                float k = 1 - t / 15f;
                neon(c, 0.022 * sc * k, lerp(col2, col1, k), k, orbit.apply(head - t * 0.12), orbit.apply(head - (t - 1) * 0.12));
            }
            orb(c, orbit.apply(head), 0.05 * sc, col1, 1);
        }
    }

    private static void helix(Canvas c, Vec3 base, double h, double r, float sc, int col1, int col2) {
        final int balls = 26;
        for (int strand = 0; strand < 2; strand++) {
            for (int i = 0; i < balls; i++) {
                double f = (i / (double) balls + spin * 0.12) % 1; // climbs from the feet to the head
                double a = f * Math.PI * 4 + spin * 1.2 + strand * Math.PI;
                float alpha = (float) Math.min(1, Math.sin(f * Math.PI) * 2.2);
                int col = lerp(col1, col2, (float) (0.5 + 0.5 * Math.sin(f * Math.PI * 2 + spin + strand * Math.PI)));
                orb(c, base.add(Math.cos(a) * r, f * h * 1.05, Math.sin(a) * r), 0.03 * sc, col, alpha);
            }
        }
    }

    private static Vec3 onGround(Vec3 center, double r, double angle) {
        return center.add(Math.cos(angle) * r, 0, Math.sin(angle) * r);
    }

    private static void sigil(Canvas c, Vec3 center, double r, int col1, int col2, float hurt) {
        double turn = spin * 0.6, width = 0.014 * (1 + hurt);
        float[] mid = project(center);
        if (mid != null) c.glow(mid[0], mid[1], Math.clamp((float) (focal * r / mid[2]), 8f, 260f), fade(col1, 0.14f + 0.3f * hurt));
        double[] rings = {r, r * 0.86, r * 0.4};
        for (double ring : rings)
            for (int part = 0; part < 6; part++) {
                Vec3[] arc = new Vec3[9];
                for (int i = 0; i <= 8; i++) arc[i] = onGround(center, ring, (part * 8 + i) * Math.PI / 24 + turn);
                neon(c, width, lerp(col1, col2, 1 - Math.abs(part - 3) / 3f), 0.95f, arc);
            }
        for (int i = 0; i < 36; i++) { // divisions between the outer rings, every third one longer
            double a = i * Math.PI / 18 + turn;
            segment(c, onGround(center, i % 3 == 0 ? r * 0.86 : r * 0.93, a), onGround(center, r, a), 1.2f, fade(col2, 0.8f));
        }
        double star = -spin * 0.9;
        for (int t = 0; t < 2; t++) { // two triangles make the hexagram
            Vec3[] tri = new Vec3[4];
            for (int i = 0; i <= 3; i++) tri[i] = onGround(center, r * 0.86, star + t * Math.PI / 3 + i * Math.PI * 2 / 3);
            neon(c, width, t == 0 ? col1 : col2, 0.95f, tri);
        }
        for (int i = 0; i < 6; i++) orb(c, onGround(center, r * 0.86, star + i * Math.PI / 3), 0.03 * (1 + hurt), i % 2 == 0 ? col1 : col2, 1);
    }

    private static void box(Canvas c, Vec3 base, double h, double r, float sc, int col1, int col2, float hurt) {
        double squeeze = 1 - 0.09 * (0.5 + 0.5 * Math.sin(spin * 2.5)), turn = spin * 1.1;
        double half = r * squeeze, height = h * 1.08 * squeeze * (1 + 0.14 * hurt), bottom = (h - height) / 2;
        Vec3[] v = new Vec3[8];
        for (int i = 0; i < 8; i++) { // 0-3 bottom, 4-7 top
            double a = turn + (i % 4) * Math.PI / 2 + Math.PI / 4;
            v[i] = base.add(Math.cos(a) * half * 1.414, bottom + (i < 4 ? 0 : height), Math.sin(a) * half * 1.414);
        }
        double width = 0.012 * (1 + hurt);
        for (int i = 0; i < 4; i++) {
            int next = (i + 1) % 4;
            neon(c, width, col1, 0.95f, v[i], v[next]);
            neon(c, width, col2, 0.95f, v[i + 4], v[next + 4]);
            neon(c, width, lerp(col1, col2, 0.5f), 0.95f, v[i], v[i + 4]);
        }
        for (int i = 0; i < 8; i++) orb(c, v[i], 0.028 * sc * (1 + hurt), i < 4 ? col1 : col2, 1);
    }

    /** Two crossing tilted loops of links; neighbouring links are turned by 90 degrees. */
    private static void chains(Canvas c, Vec3 mid, double h, double r, int col1, int col2) {
        r = Math.max(r, 0.35);
        double tilt = h * 0.3;
        int links = Math.max(16, (int) (Math.PI * 2 * Math.hypot(r, tilt * 0.7) / 0.13));
        for (int chain = 0; chain < 2; chain++) {
            double side = chain == 0 ? 1 : -1;
            for (int i = 0; i < links; i++) {
                double a = Math.PI * 2 * i / links + spin * side;
                // the slope is fixed in space while the links travel along it
                Vec3 at = mid.add(Math.cos(a) * r, Math.cos(a) * tilt * side, Math.sin(a) * r);
                Vec3 along = new Vec3(-Math.sin(a) * r, -Math.sin(a) * tilt * side, Math.cos(a) * r).normalize();
                Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
                Vec3 across = i % 2 == 0 ? out : along.cross(out).normalize();
                float[] pts = new float[22];
                float depth = 1;
                boolean ok = true;
                for (int j = 0; j <= 10 && ok; j++) {
                    double u = Math.PI * 2 * j / 10;
                    float[] s = project(at.add(along.scale(Math.cos(u) * 0.09)).add(across.scale(Math.sin(u) * 0.045)));
                    if (s == null) ok = false;
                    else { pts[j * 2] = s[0]; pts[j * 2 + 1] = s[1]; depth = s[2]; }
                }
                if (!ok) continue;
                int col = lerp(col1, col2, (float) ((Math.sin(a) + 1) * 0.5));
                float width = Math.clamp(focal * 0.018f / depth, 1f, 4f);
                c.line(width * 3, fade(col, 0.22f), pts);
                c.line(width, fade(col, 0.95f), pts);
            }
        }
    }

    /** Jagged bolts that are regenerated a few times per second. */
    private static void lightning(Canvas c, Vec3 base, double h, double r, int col1, int col2, float hurt, float speed) {
        long frame = System.currentTimeMillis() / (long) (140 / Math.max(0.5f, speed));
        int bolts = hurt > 0 ? 10 : 6;
        for (int b = 0; b < bolts; b++) {
            java.util.Random rnd = new java.util.Random(frame * 31 + b * 7919L);
            double a = rnd.nextDouble() * Math.PI * 2, turn = (rnd.nextDouble() - 0.5) * 3;
            double y0 = rnd.nextDouble() * h, y1 = rnd.nextDouble() * h;
            float[] pts = new float[18];
            float depth = 1;
            boolean ok = true;
            for (int i = 0; i <= 8 && ok; i++) {
                double t = i / 8.0, j = i == 0 || i == 8 ? 0 : 0.11;
                double ang = a + turn * t, rad = r + (rnd.nextDouble() - 0.5) * j * 2;
                float[] s = project(base.add(Math.cos(ang) * rad, y0 + (y1 - y0) * t + (rnd.nextDouble() - 0.5) * j * 2, Math.sin(ang) * rad));
                if (s == null) ok = false;
                else { pts[i * 2] = s[0]; pts[i * 2 + 1] = s[1]; depth = s[2]; }
            }
            if (!ok) continue;
            int col = lerp(col1, col2, (float) b / bolts);
            float width = Math.clamp(focal * 0.014f / depth, 0.8f, 3.5f) * (1 + hurt);
            c.line(width * 5, fade(col, 0.16f), pts);
            c.line(width * 2.2f, fade(col, 0.6f), pts);
            c.line(width * 0.8f, fade(0xFFFFFFFF, 0.95f), pts);
        }
    }

    /** Boxes only for entities the player can actually see. */
    private static void hitboxes(Canvas c, Minecraft mc, float pt) {
        var m = Modules.HITBOX;
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity e) || e == mc.player || e.isInvisible() || !e.isAlive()) continue;
            boolean wanted = e instanceof Player ? m.get("players").on() : e instanceof Mob && m.get("mobs").on();
            if (!wanted || mc.player.distanceTo(e) > 48 || !mc.player.hasLineOfSight(e)) continue;
            int col = switch (m.get("color").index()) {
                case 1 -> 0xFF000000 | java.awt.Color.HSBtoRGB((System.currentTimeMillis() % 4000) / 4000f, 0.75f, 1f);
                case 2 -> 0xFF000000 | (int) m.get("r").value << 16 | (int) m.get("g").value << 8 | (int) m.get("b").value;
                default -> Config.to();
            };
            if (m.get("hurt").on()) col = lerp(col, 0xFFFF1A35, Game.hurt(e));
            AABB box = e.getBoundingBox().move(e.getPosition(pt).subtract(e.position()));
            Vec3[] v = new Vec3[8];
            for (int i = 0; i < 8; i++)
                v[i] = new Vec3((i & 1) == 0 ? box.minX : box.maxX, (i & 2) == 0 ? box.minY : box.maxY, (i & 4) == 0 ? box.minZ : box.maxZ);
            float fill = m.get("fill").value / 100f;
            if (fill > 0) {
                // only faces turned towards the camera, so the alpha does not stack
                boolean[] front = {eye.x < box.minX, eye.x > box.maxX, eye.y < box.minY, eye.y > box.maxY, eye.z < box.minZ, eye.z > box.maxZ};
                int[][] faces = {{0, 2, 6, 4}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 1, 3, 2}, {4, 5, 7, 6}};
                for (int f = 0; f < 6; f++) {
                    if (!front[f]) continue;
                    float[] pts = new float[8];
                    boolean ok = true;
                    for (int i = 0; i < 4 && ok; i++) {
                        float[] s = project(v[faces[f][i]]);
                        if (s == null) ok = false;
                        else { pts[i * 2] = s[0]; pts[i * 2 + 1] = s[1]; }
                    }
                    if (ok) c.poly(fade(col, fill), fade(col, fill), pts);
                }
            }
            float width = m.get("width").value;
            for (int i = 0; i < 8; i++)
                for (int bit = 1; bit <= 4; bit <<= 1)
                    if ((i & bit) == 0) segment(c, v[i], v[i | bit], width, col);
        }
    }

    private static int custom(Module m) {
        return 0xFF000000 | (int) m.get("r").value << 16 | (int) m.get("g").value << 8 | (int) m.get("b").value;
    }

    private static void jumpCircles(Canvas c, double time) {
        var m = Modules.JUMP_CIRCLE;
        int mode = m.get("mode").index();
        double radius = m.get("radius").value;
        float width = m.get("width").value, life = 800f / m.get("speed").value;
        long now = System.currentTimeMillis();
        for (Game.Wave w : Game.waves) {
            float age = (now - w.born()) / life;
            if (age < 0 || age >= 1.4f) continue;
            if (mode == 1) {
                wave(c, w.at(), age, radius, width, time);
                // the second ring starts later and travels slower
                wave(c, w.at(), (age - 0.2f) / 1.2f, radius * 0.65, width * 0.7f, time);
            } else if (mode == 2) {
                if (age >= 1) continue;
                double r = 0.3 + (radius - 0.3) * ease(age), turn = age * 2.5 + time;
                Vec3[] star = new Vec3[10];
                for (int i = 0; i < 10; i++) {
                    double a = turn + i * Math.PI / 5, k = i % 2 == 0 ? r : r * 0.45;
                    star[i] = w.at().add(Math.cos(a) * k, 0, Math.sin(a) * k);
                }
                for (int i = 0; i < 10; i++) {
                    int col = waveColor(i / 10f, time);
                    segment(c, star[i], star[(i + 1) % 10], width * 3.5f, fade(col, 0.2f * (1 - age)));
                    segment(c, star[i], star[(i + 1) % 10], width, fade(col, 1 - age));
                }
            } else if (age < 1) {
                wave(c, w.at(), age, radius, width, time);
                for (int tail = 1; tail <= 4; tail++) {
                    float t = age - tail * 0.05f;
                    if (t > 0) circle(c, w.at(), 0.3 + (radius - 0.3) * ease(t), width * 0.6f, fade(waveColor(0.5f, time), (1 - age) * (0.3f - tail * 0.05f)));
                }
            }
        }
    }

    private static double ease(float t) { return 1 - (1 - t) * (1 - t); }

    private static void wave(Canvas c, Vec3 at, float age, double radius, float width, double time) {
        if (age < 0 || age >= 1) return;
        double r = 0.3 + (radius - 0.3) * ease(age);
        Vec3 last = at.add(r, 0, 0);
        for (int i = 1; i <= 48; i++) {
            double a = i * Math.PI / 24;
            Vec3 next = at.add(Math.cos(a) * r, 0, Math.sin(a) * r);
            int col = waveColor(i / 48f, time);
            segment(c, last, next, width * 3, fade(col, 0.2f * (1 - age)));
            segment(c, last, next, width, fade(col, 1 - age));
            last = next;
        }
    }

    private static int waveColor(float t, double time) {
        var m = Modules.JUMP_CIRCLE;
        return switch (m.get("color").index()) {
            case 1 -> 0xFF000000 | java.awt.Color.HSBtoRGB((float) ((time * 0.3 + t) % 1.0), 0.75f, 1f);
            case 2 -> custom(m);
            // there and back, so the gradient has no seam on a closed ring
            default -> lerp(Config.from(), Config.to(), 1 - Math.abs(t * 2 - 1));
        };
    }

    private static void hitMarker(Canvas c) {
        var m = Modules.HIT_MARKER;
        float t = (System.currentTimeMillis() - Game.lastHit) / m.get("time").value;
        if (t < 0 || t >= 1) return;
        float size = m.get("size").value, a = 1 - t;
        int col = switch (m.get("color").index()) {
            case 1 -> 0xFFFFFFFF;
            case 2 -> Game.crit ? 0xFFFF2A3D : 0xFFFFFFFF;
            case 3 -> custom(m);
            default -> Config.to();
        };
        switch (m.get("mode").index()) {
            case 1 -> {
                float r = size * (0.4f + 1.6f * (float) ease(t));
                c.ring(cx, cy, r, 5, fade(col, a * 0.22f));
                c.ring(cx, cy, r, 1.5f, fade(col, a));
            }
            case 2 -> {
                c.glow(cx, cy, size * 1.4f, fade(col, a * 0.35f));
                for (int i = 0; i < 8; i++) {
                    double ang = i * Math.PI / 4;
                    float len = size * (i % 2 == 0 ? 1.5f : 0.9f) * (0.6f + 0.6f * (float) ease(t));
                    float dx = (float) Math.cos(ang), dy = (float) Math.sin(ang);
                    // a thin triangle gives a sharp tip
                    c.poly(fade(col, a), fade(col, a * 0.4f), cx - dy * 1.6f, cy + dx * 1.6f, cx + dx * len, cy + dy * len, cx + dy * 1.6f, cy - dx * 1.6f);
                }
            }
            default -> {
                float near = size * 0.4f + size * 0.5f * (float) ease(t), far = near + size * 0.6f;
                for (int i = 0; i < 4; i++) {
                    float sx = i % 2 == 0 ? 1 : -1, sy = i < 2 ? 1 : -1;
                    c.glow(cx + sx * (near + far) / 2, cy + sy * (near + far) / 2, size * 0.7f, fade(col, a * 0.35f));
                    c.line(5, fade(col, a * 0.22f), cx + sx * near, cy + sy * near, cx + sx * far, cy + sy * far);
                    c.line(1.8f, fade(col, a), cx + sx * near, cy + sy * near, cx + sx * far, cy + sy * far);
                }
            }
        }
    }

    private static void crosshair(Canvas c, Minecraft mc, float pt, float dt) {
        var m = Modules.CROSSHAIR;
        int mode = m.get("mode").index();
        float size = m.v(), gap = m.get("gap").value, thick = m.get("thick").value;
        boolean outline = m.get("outline").on();
        int col = switch (m.get("color").index()) {
            case 1 -> 0xFFFFFFFF;
            case 2 -> custom(m);
            default -> Config.to();
        };
        float charge = mc.player.getAttackStrengthScale(pt);

        float wanted = 0;
        if (mode == 3) {
            wanted = (float) Math.min(8, mc.player.getDeltaMovement().horizontalDistance() * 22)
                    + (mc.player.onGround() ? 0 : 4) + 6 * mc.player.getAttackAnim(pt);
        }
        spread += (wanted - spread) * Math.min(1, dt * 14);

        if (mode == 1) {
            float r = size + gap;
            if (outline) c.ring(cx, cy, r, thick + 2, 0xA0000000);
            boolean charging = m.get("cooldown").on() && charge < 1;
            c.ring(cx, cy, r, thick, charging ? fade(col, 0.3f) : col);
            if (charging) arc(c, r, charge, thick + 0.4f, col);
            return;
        }
        if (mode == 2) {
            float r = Math.max(1.2f, size * 0.35f);
            c.glow(cx, cy, r * 4.5f, fade(col, 0.45f));
            if (outline) c.ring(cx, cy, r + 0.6f, 1.2f, 0xA0000000);
            c.rect(cx - r, cy - r, r * 2, r * 2, r, col);
        } else {
            float near = gap + spread, far = near + size;
            for (int i = 0; i < 4; i++) {
                float dx = i == 0 ? 1 : i == 1 ? -1 : 0, dy = i == 2 ? 1 : i == 3 ? -1 : 0;
                if (outline) c.line(thick + 2, 0xA0000000, cx + dx * near, cy + dy * near, cx + dx * far, cy + dy * far);
                c.line(thick, col, cx + dx * near, cy + dy * near, cx + dx * far, cy + dy * far);
            }
        }
        if (m.get("cooldown").on() && charge < 1) {
            float y = cy + gap + spread + size + 6;
            c.rect(cx - 9, y, 18, 2.5f, 1.2f, 0xA0000000);
            c.rect(cx - 9, y, 18 * charge, 2.5f, 1.2f, col);
        }
    }

    /** Clockwise from 12 o'clock. */
    private static void arc(Canvas c, float r, float part, float width, int col) {
        int steps = Math.max(1, (int) (48 * part));
        float[] p = new float[(steps + 1) * 2];
        for (int i = 0; i <= steps; i++) {
            double a = -Math.PI / 2 + Math.PI * 2 * part * i / steps;
            p[i * 2] = cx + (float) Math.cos(a) * r;
            p[i * 2 + 1] = cy + (float) Math.sin(a) * r;
        }
        c.line(width, col, p);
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

    // ==================== BLOCK OVERLAY ====================
    private static void blockOverlay(Canvas c, Minecraft mc, double time) {
        if (!(mc.hitResult instanceof BlockHitResult bhr) || bhr.getType() != HitResult.Type.BLOCK) return;
        var m = Modules.BLOCK_OVERLAY;
        BlockPos pos = bhr.getBlockPos();
        if (mc.level.isEmptyBlock(pos)) return;
        int mode = m.getInt("mode", 2);
        float fill = m.getFloat("fill", 24f) / 100f;
        float lineW = m.getFloat("width", 2.0f);
        double speed = m.getFloat("speed", 1.5f);
        boolean isCustom = m.getInt("color", 0) == 1;
        int baseA = isCustom ? custom(m) : Config.from();
        int baseB = isCustom ? custom(m) : Config.to();

        double pad = 0.004;
        AABB box = new AABB(pos.getX() - pad, pos.getY() - pad, pos.getZ() - pad,
                pos.getX() + 1 + pad, pos.getY() + 1 + pad, pos.getZ() + 1 + pad);
        Vec3[] v = new Vec3[8];
        for (int i = 0; i < 8; i++)
            v[i] = new Vec3((i & 1) == 0 ? box.minX : box.maxX, (i & 2) == 0 ? box.minY : box.maxY, (i & 4) == 0 ? box.minZ : box.maxZ);

        float pulseWave = mode == 4 ? (float) (0.55 + 0.45 * Math.sin(time * speed * 3.5)) : 1.0f;
        int colBot = baseA, colTop = baseB;
        if (mode == 3) { // Shader: Chroma
            float h = (float) ((time * speed * 0.18) % 1.0);
            colBot = 0xFF000000 | java.awt.Color.HSBtoRGB(h, 0.85f, 1f);
            colTop = 0xFF000000 | java.awt.Color.HSBtoRGB((h + 0.25f) % 1f, 0.85f, 1f);
        } else if (mode == 4) { // Shader: Pulse
            float shift = (float) (0.5 + 0.5 * Math.sin(time * speed * 2.2));
            colBot = lerp(baseA, baseB, shift);
            colTop = lerp(baseB, 0xFFFFFFFF, 0.25f * pulseWave);
        }

        // Fill faces (skip for Outline-only mode 0)
        if (mode != 0 && fill > 0.01f) {
            boolean[] front = {eye.x < box.minX, eye.x > box.maxX, eye.y < box.minY, eye.y > box.maxY, eye.z < box.minZ, eye.z > box.maxZ};
            int[][] faces = {{0, 2, 6, 4}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 1, 3, 2}, {4, 5, 7, 6}};
            for (int f = 0; f < 6; f++) {
                if (!front[f]) continue;
                float[] pts = new float[8];
                boolean ok = true;
                for (int i = 0; i < 4 && ok; i++) {
                    float[] s = project(v[faces[f][i]]);
                    if (s == null) ok = false;
                    else { pts[i * 2] = s[0]; pts[i * 2 + 1] = s[1]; }
                }
                if (!ok) continue;
                float fa = fill * (mode == 4 ? (0.65f + 0.55f * pulseWave) : 1.0f);
                if (mode == 2 || mode == 3 || mode == 4) {
                    int fc1 = fade(colBot, fa), fc2 = fade(colTop, fa);
                    if (f == 2) fc2 = fc1; // bottom face
                    if (f == 3) fc1 = fc2; // top face
                    c.poly(fc1, fc2, pts);
                } else {
                    int fc = fade(baseA, fa);
                    c.poly(fc, fc, pts);
                }
            }
        }

        // Edges
        for (int i = 0; i < 8; i++) {
            for (int bit = 1; bit <= 4; bit <<= 1) {
                if ((i & bit) != 0) continue;
                int j = i | bit;
                int edgeCol = (mode == 2 || mode == 3 || mode == 4)
                        ? lerp(colBot, colTop, ((i & 2) != 0 && (j & 2) != 0) ? 1f : ((i & 2) != 0 || (j & 2) != 0) ? 0.5f : 0f)
                        : baseA;
                if (mode == 4) segment(c, v[i], v[j], lineW * 2.4f, fade(edgeCol, 0.25f * pulseWave));
                else if (mode == 2 || mode == 3) segment(c, v[i], v[j], lineW * 2.0f, fade(edgeCol, 0.22f));
                segment(c, v[i], v[j], lineW, fade(edgeCol, mode == 4 ? (0.7f + 0.3f * pulseWave) : 0.96f));
            }
        }
    }

    // ==================== KILL EFFECT (incl. 3D DRONE) ====================
    private static void killEffects(Canvas c, double time) {
        if (Game.killEvents.isEmpty()) return;
        var m = Modules.KILL_EFFECT;
        float sc = m.getFloat("scale", 100f) / 100f;
        long now = System.currentTimeMillis();
        for (Game.KillEvent ev : Game.killEvents) {
            float age = (now - ev.born()) / 1000f;
            if (age < 0 || age > 3.5f) continue;
            int col1, col2;
            switch (m.getInt("color", 0)) {
                case 1 -> {
                    float h = (float) ((time * 0.35 + ev.born() * 0.001) % 1.0);
                    col1 = 0xFF000000 | java.awt.Color.HSBtoRGB(h, 0.85f, 1f);
                    col2 = 0xFF000000 | java.awt.Color.HSBtoRGB((h + 0.22f) % 1f, 0.85f, 1f);
                }
                case 2 -> { col1 = custom(m); col2 = lerp(col1, 0xFFFFFFFF, 0.35f); }
                default -> { col1 = Config.from(); col2 = Config.to(); }
            }
            switch (ev.mode()) {
                case 1 -> killLightning(c, ev.pos(), age, sc, col1, col2);
                case 2 -> killAscension(c, ev.pos(), age, sc, col1, col2);
                case 3 -> killFirework(c, ev.pos(), age, sc, col1, col2, ev.born());
                default -> killDrone(c, ev.pos(), age, sc, col1, col2, ev.born());
            }
        }
    }

    private static void killDrone(Canvas c, Vec3 target, float age, float sc, int col1, int col2, long seed) {
        double angle = (seed % 360) * Math.PI / 180.0;
        Vec3 start = target.add(Math.cos(angle) * 6.5 * sc, 9.5 * sc, Math.sin(angle) * 6.5 * sc);
        Vec3 ctrl = target.add(Math.cos(angle) * 2.2 * sc, 7.2 * sc, Math.sin(angle) * 2.2 * sc);
        float diveDur = 1.15f;

        if (age < diveDur) {
            float t = Math.clamp(age / diveDur, 0f, 1f);
            float e = t * t * (0.4f + 0.6f * t); // accelerating dive curve
            // Luminous bezier trail behind the diving drone
            for (int i = 1; i <= 14; i++) {
                float tp = Math.max(0f, e - i * 0.032f);
                float tq = Math.max(0f, e - (i - 1) * 0.032f);
                float k = 1f - i / 15f;
                Vec3 p0 = quadBezier(start, ctrl, target.add(0, 0.25, 0), tp);
                Vec3 p1 = quadBezier(start, ctrl, target.add(0, 0.25, 0), tq);
                neon(c, 0.045 * sc * k, lerp(col2, 0xFFFF5A1F, k), 0.85f * k, p0, p1);
            }

            Vec3 pos = quadBezier(start, ctrl, target.add(0, 0.25, 0), e);
            Vec3 ahead = quadBezier(start, ctrl, target.add(0, 0.25, 0), Math.min(1f, e + 0.04f));
            Vec3 dir = ahead.subtract(pos).normalize();
            Vec3 side = new Vec3(-dir.z, 0, dir.x);
            if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
            else side = side.normalize();
            Vec3 upVec = side.cross(dir).normalize();

            double rBody = 0.24 * sc;
            double armLen = 0.62 * sc;
            // Draw drone 4 arms and spinning propellers
            for (int i = 0; i < 4; i++) {
                double a = Math.PI / 4 + i * Math.PI / 2;
                Vec3 tip = pos.add(dir.scale(Math.cos(a) * armLen)).add(side.scale(Math.sin(a) * armLen));
                neon(c, 0.055 * sc, 0xFF282C38, 0.96f, pos, tip);
                segment(c, pos, tip, Math.max(1.8f, 2.5f * sc), fade(col1, 0.85f));
                // Spinning rotor blades
                double rot = age * 28.0 + i * 1.1;
                double pr = 0.26 * sc;
                Vec3 bladeA = tip.add(dir.scale(Math.cos(rot) * pr)).add(side.scale(Math.sin(rot) * pr));
                Vec3 bladeB = tip.subtract(dir.scale(Math.cos(rot) * pr)).subtract(side.scale(Math.sin(rot) * pr));
                segment(c, bladeA, bladeB, Math.max(1.4f, 2.0f * sc), fade(0xFFE2E8F0, 0.85f));
                Vec3 bladeC = tip.add(dir.scale(-Math.sin(rot) * pr)).add(side.scale(Math.cos(rot) * pr));
                Vec3 bladeD = tip.subtract(dir.scale(-Math.sin(rot) * pr)).subtract(side.scale(Math.cos(rot) * pr));
                segment(c, bladeC, bladeD, Math.max(1.0f, 1.4f * sc), fade(col2, 0.55f));
                orb(c, tip.add(upVec.scale(0.05 * sc)), 0.04 * sc, col2, 0.9f);
            }
            // Drone chassis core
            orb(c, pos, rBody * 0.65, 0xFF1E222B, 0.95f);
            neon(c, 0.06 * sc, col1, 0.95f, pos.subtract(dir.scale(rBody * 0.9)), pos.add(dir.scale(rBody * 0.9)));
            // Blinking red tactical LED indicator
            boolean ledOn = ((int) (age * 16)) % 2 == 0;
            Vec3 nose = pos.add(dir.scale(rBody * 0.95)).add(upVec.scale(0.06 * sc));
            orb(c, nose, 0.075 * sc, ledOn ? 0xFFFF1E2E : 0xFF5A0B12, ledOn ? 1.0f : 0.45f);
            // Ground target lock ring
            double lockR = (1.6 - 0.9 * t) * sc;
            circle(c, target.add(0, 0.04, 0), lockR, 2.0f, fade(0xFFFF2E3A, 0.35f + 0.5f * t));
        } else {
            // Impact explosion: fiery-neon flash + ground shockwave ring + flying sparks & stars
            float exp = Math.clamp((age - diveDur) / 1.4f, 0f, 1f);
            float inv = 1f - exp;
            Vec3 boom = target.add(0, 0.35, 0);
            float[] center = project(boom);
            if (center != null && exp < 0.6f) {
                float fk = 1f - exp / 0.6f;
                float fr = Math.clamp(focal * (2.6f * sc * (0.4f + exp)) / center[2], 14f, 220f);
                c.glow(center[0], center[1], fr * 1.4f, fade(0xFFFF4500, 0.72f * fk * fk));
                c.glow(center[0], center[1], fr * 0.9f, fade(col1, 0.8f * fk));
                c.glow(center[0], center[1], fr * 0.45f, fade(0xFFFFFFFF, 0.95f * fk));
            }
            // Ground shockwave rings
            double ringR = (0.3 + ease(exp) * 3.8) * sc;
            circle(c, target.add(0, 0.05, 0), ringR, 4.5f * inv + 1.0f, fade(0xFFFF6A1A, 0.85f * inv));
            circle(c, target.add(0, 0.08, 0), ringR * 0.72, 3.0f * inv + 0.8f, fade(col2, 0.9f * inv));
            // Scattering sparks and stars with gravity
            java.util.Random rnd = new java.util.Random(seed * 31L + 7);
            for (int i = 0; i < 28; i++) {
                double a = rnd.nextDouble() * Math.PI * 2;
                double spd = (1.6 + rnd.nextDouble() * 4.2) * sc;
                double vy = (2.2 + rnd.nextDouble() * 4.8) * sc;
                double px = target.x + Math.cos(a) * spd * exp * 1.2;
                double py = Math.max(target.y + 0.06, target.y + 0.3 + vy * exp - 5.2 * exp * exp);
                double pz = target.z + Math.sin(a) * spd * exp * 1.2;
                float[] s = project(new Vec3(px, py, pz));
                if (s != null) {
                    int sparkCol = i % 3 == 0 ? 0xFFFF8C24 : (i % 2 == 0 ? col1 : col2);
                    float sz = Math.clamp(focal * 0.09f * sc / s[2], 2f, 18f) * inv;
                    drawParticle(c, i % 3 == 0 ? 0 : 2, s[0], s[1], sz, age * 5 + i, fade(sparkCol, inv), 0.75f);
                }
            }
        }
    }

    private static Vec3 quadBezier(Vec3 p0, Vec3 p1, Vec3 p2, float t) {
        double u = 1.0 - t;
        return p0.scale(u * u).add(p1.scale(2 * u * t)).add(p2.scale(t * t));
    }

    private static void killLightning(Canvas c, Vec3 target, float age, float sc, int col1, int col2) {
        if (age > 0.9f) return;
        float inv = 1f - age / 0.9f;
        java.util.Random rnd = new java.util.Random((long) (age * 18) * 1337L + 17);
        int segs = 12;
        Vec3 last = target.add(0, 14.0 * sc, 0);
        for (int i = 1; i <= segs; i++) {
            float t = (float) i / segs;
            double j = (i == segs) ? 0 : 0.55 * sc;
            Vec3 next = target.add((rnd.nextDouble() - 0.5) * j * 2, (14.0 * (1f - t)) * sc, (rnd.nextDouble() - 0.5) * j * 2);
            neon(c, 0.09 * sc * inv, lerp(col1, col2, t), inv, last, next);
            segment(c, last, next, Math.max(1.2f, 3.0f * inv), fade(0xFFFFFFFF, inv));
            last = next;
        }
        circle(c, target.add(0, 0.05, 0), (0.25 + (1 - inv) * 2.8) * sc, 3.5f * inv + 0.8f, fade(col2, inv));
    }

    private static void killAscension(Canvas c, Vec3 target, float age, float sc, int col1, int col2) {
        if (age > 2.2f) return;
        float t = age / 2.2f, inv = 1f - t;
        double y = target.y + 0.4 + Math.pow(t, 1.3) * 8.5 * sc;
        Vec3 soul = new Vec3(target.x + Math.sin(age * 4) * 0.25 * sc, y, target.z + Math.cos(age * 4) * 0.25 * sc);
        for (int i = 1; i <= 18; i++) {
            float pt = Math.max(0f, t - i * 0.018f);
            float k = 1f - i / 19f;
            double ty = target.y + 0.4 + Math.pow(pt, 1.3) * 8.5 * sc;
            Vec3 tr = new Vec3(target.x + Math.sin((pt * 2.2) * 4) * 0.25 * sc, ty, target.z + Math.cos((pt * 2.2) * 4) * 0.25 * sc);
            orb(c, tr, 0.14 * sc * k, lerp(col1, col2, k), k * inv);
        }
        orb(c, soul, 0.24 * sc, 0xFFFFFFFF, inv);
    }

    private static void killFirework(Canvas c, Vec3 target, float age, float sc, int col1, int col2, long seed) {
        float launch = 0.55f;
        Vec3 burst = target.add(0, 4.2 * sc, 0);
        if (age < launch) {
            float t = age / launch;
            Vec3 rocket = target.lerp(burst, ease(t));
            orb(c, rocket, 0.12 * sc, 0xFFFFFFFF, 1f);
            for (int i = 1; i <= 6; i++) {
                Vec3 tr = target.lerp(burst, ease(Math.max(0f, t - i * 0.06f)));
                orb(c, tr, 0.07 * sc * (1 - i / 7f), col1, 0.7f * (1 - i / 7f));
            }
        } else {
            float exp = Math.clamp((age - launch) / 1.8f, 0f, 1f);
            float inv = 1f - exp;
            java.util.Random rnd = new java.util.Random(seed * 97L + 3);
            for (int i = 0; i < 36; i++) {
                double th = rnd.nextDouble() * Math.PI * 2;
                double ph = Math.acos(2 * rnd.nextDouble() - 1);
                double spd = (2.0 + rnd.nextDouble() * 3.0) * sc;
                double vx = Math.sin(ph) * Math.cos(th) * spd;
                double vy = Math.cos(ph) * spd;
                double vz = Math.sin(ph) * Math.sin(th) * spd;
                Vec3 p = burst.add(vx * exp, vy * exp - 2.6 * exp * exp, vz * exp);
                float[] s = project(p);
                if (s != null) {
                    int col = i % 2 == 0 ? col1 : col2;
                    float sz = Math.clamp(focal * 0.08f * sc / s[2], 2f, 16f) * inv;
                    drawParticle(c, 0, s[0], s[1], sz, age * 3 + i, fade(col, inv), 0.8f);
                }
            }
        }
    }

    // ==================== FIREFLY ====================
    private static final class Firefly {
        Vec3 pos;
        final Vec3 origin;
        final java.util.ArrayDeque<Vec3> trail = new java.util.ArrayDeque<>();
        final double phase, freqX, freqY, freqZ, ampX, ampY, ampZ;
        float age;
        final float life;
        final int seed;

        Firefly(Vec3 origin, float life, int seed) {
            this.origin = origin;
            this.pos = origin;
            this.life = life;
            this.seed = seed;
            this.phase = random.nextDouble() * Math.PI * 2;
            this.freqX = 0.55 + random.nextDouble() * 0.7;
            this.freqY = 0.75 + random.nextDouble() * 0.9;
            this.freqZ = 0.55 + random.nextDouble() * 0.7;
            this.ampX = 0.45 + random.nextDouble() * 0.65;
            this.ampY = 0.35 + random.nextDouble() * 0.55;
            this.ampZ = 0.45 + random.nextDouble() * 0.65;
        }
    }

    private static final java.util.ArrayList<Firefly> fireflies = new java.util.ArrayList<>();
    private static net.minecraft.world.level.Level fireflyLevel;

    private static void fireFlies(Canvas c, Minecraft mc, float pt, float dt, double time) {
        var m = Modules.FIRE_FLY;
        int want = m.getInt("count", 40);
        double radius = m.getFloat("radius", 8f);
        float sizeScale = m.getFloat("size", 100f) / 100f;
        double speed = m.getFloat("speed", 1.0f);
        int colMode = m.getInt("color", 0);
        boolean firstPerson = mc.options.getCameraType().isFirstPerson();

        if (fireflyLevel != mc.level) {
            fireflies.clear();
            fireflyLevel = mc.level;
        }
        Vec3 playerPos = mc.player.getPosition(pt);

        while (fireflies.size() < want) {
            double ang = random.nextDouble() * Math.PI * 2;
            double dist = 3.0 + random.nextDouble() * Math.max(0.5, radius - 3.0);
            double dy = -0.6 + random.nextDouble() * 4.4;
            Vec3 spawn = playerPos.add(Math.cos(ang) * dist, dy, Math.sin(ang) * dist);
            fireflies.add(new Firefly(spawn, 4.5f + random.nextFloat() * 4.5f, random.nextInt(1000)));
        }

        for (var it = fireflies.iterator(); it.hasNext(); ) {
            Firefly f = it.next();
            f.age += dt;
            if (f.age >= f.life || f.pos.distanceTo(playerPos) > radius + 5.0) {
                it.remove();
                continue;
            }
            double tt = time * speed + f.phase;
            Vec3 next = f.origin.add(
                    Math.sin(tt * f.freqX) * f.ampX,
                    f.age * 0.14 * speed + Math.sin(tt * f.freqY) * f.ampY,
                    Math.cos(tt * f.freqZ) * f.ampZ
            );
            f.pos = next;
            if (f.trail.isEmpty() || f.trail.peekLast().distanceTo(next) > 0.06) {
                f.trail.addLast(next);
                while (f.trail.size() > 4) f.trail.pollFirst();
            }

            // Never clutter the crosshair right in front of the first-person camera
            if (firstPerson && f.pos.distanceTo(eye) < 1.5) continue;
            if (!visible(mc, f.pos)) continue;

            float[] s = project(f.pos);
            if (s == null) continue;

            float lifeFade = Math.min(1f, Math.min(f.age / 0.8f, (f.life - f.age) / 1.0f));
            float twinkle = (float) (0.55 + 0.45 * Math.sin(time * (2.6 + (f.seed % 3) * 0.8) + f.phase));
            float a = Math.clamp(lifeFade * twinkle, 0f, 1f);

            int col = switch (colMode) {
                case 1 -> lerp(0xFFFFB830, 0xFFFFF090, (float) (0.5 + 0.5 * Math.sin(f.phase + time)));
                case 2 -> 0xFF000000 | java.awt.Color.HSBtoRGB((float) ((time * 0.15 + f.seed * 0.01) % 1.0), 0.78f, 1f);
                case 3 -> custom(m);
                default -> (f.seed % 2 == 0) ? Config.from() : Config.to();
            };

            // Short glowing motion trail (3-4 points)
            Vec3 prev = null;
            int idx = 0, total = f.trail.size();
            for (Vec3 tp : f.trail) {
                idx++;
                float k = (float) idx / Math.max(1, total);
                if (prev != null) {
                    float w = Math.clamp(focal * 0.015f * sizeScale / s[2], 0.8f, 2.8f) * k;
                    segment(c, prev, tp, w, fade(col, a * 0.36f * k));
                }
                prev = tp;
            }

            // Multi-layered NanoVG glow halo + bright white core
            float r = Math.clamp(focal * 0.065f * sizeScale / s[2], 2.2f, 18f);
            c.glow(s[0], s[1], r * 2.8f, fade(col, a * 0.28f));
            c.glow(s[0], s[1], r * 1.4f, fade(col, a * 0.65f));
            c.rect(s[0] - r * 0.38f, s[1] - r * 0.38f, r * 0.76f, r * 0.76f, r * 0.38f, fade(col, a * 0.95f));
            c.rect(s[0] - r * 0.20f, s[1] - r * 0.20f, r * 0.40f, r * 0.40f, r * 0.20f, fade(0xFFFFFFFF, a));
        }
    }
}

