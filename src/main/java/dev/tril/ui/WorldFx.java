package dev.tril.ui;

import dev.tril.config.Config;
import dev.tril.game.CrystalFx;
import dev.tril.game.DamagePop;
import dev.tril.game.TotemFx;
import dev.tril.game.Game;
import dev.tril.modules.Module;
import dev.tril.modules.Modules;
import dev.tril.render.Canvas;
import dev.tril.render.ParticleFx;
import dev.tril.render.VisualFx;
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

        c.additive(true);
        try {
            if (Modules.JUMP_CIRCLE.enabled) jumpCircles(c, time);
            if (Modules.TRAIL.enabled) trail(c, mc, pt, time);
            if (Modules.FIRE_FLY.enabled) fireFlies(c, mc, pt, dt, time);
            else fireflies.clear();
            if (Modules.KILL_EFFECT.enabled) killEffects(c, time);
            if (Modules.CRYSTAL_EFFECT.enabled) crystalEffects(c, time);
            if (Modules.TOTEM_EFFECTS.enabled) totemWorldEffects(c, mc, pt, time);
            if (Modules.LUME.enabled) particles(c, mc, pt, dt);
            else sparks.clear();
            if (Modules.BLOCK_OVERLAY.enabled) blockOverlay(c, mc, time);
            if (Modules.HITBOX.enabled) hitboxes(c, mc, pt, time);
        } finally {
            c.additive(false);
        }
        LivingEntity target = Game.target(mc);
        if (Modules.TARGET_ESP.enabled && target != null && mc.player.hasLineOfSight(target)) {
            c.additive(true);
            try { esp(c, target, pt); } finally { c.additive(false); }
        }
        if (Modules.DAMAGE_POP.enabled) damagePops(c, mc, time);
        if (Modules.HIT_MARKER.enabled) {
            c.additive(true);
            try { hitMarker(c); } finally { c.additive(false); }
        }
        if (Modules.CROSSHAIR.enabled && mc.options.getCameraType().isFirstPerson()) crosshair(c, mc, pt, dt);
        if (Modules.TOTEM_EFFECTS.enabled) TotemFx.drawScreen(c);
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
        int endIndex = firstPerson ? Math.max(0, size - 4) : size - 1;
        double skip = firstPerson ? 0.75 : 0.0;
        Vec3 feet = mc.player.getPosition(pt);
        Vec3[] p = Game.trail.toArray(new Vec3[0]);
        for (int i = 0; i < endIndex && i + 1 < size; i++) {
            Vec3 a = p[i], b = p[i + 1];
            double moved = a.distanceTo(b);
            if (moved < 0.02 || moved > 6) continue;
            if (firstPerson && Math.hypot(b.x - feet.x, b.z - feet.z) < skip) continue;
            float f = (float) (i + 1) / size;
            long id = Game.trailCount - size + i;

            if (mode == 2) { // Luminous ParticleFX wake (Stars, Orbs, Crystals)
                double seed = id * 2.399;
                for (int k = 0; k < 2; k++) {
                    Vec3 at = a.lerp(b, k * 0.5).add(
                            Math.cos(seed + k * 3.1) * 0.20,
                            0.14 + 0.14 * Math.sin(seed * 1.7 + time * 2.4 + k),
                            Math.sin(seed + k * 3.1) * 0.20);
                    float[] s = project(at);
                    if (s != null) {
                        int shape = switch (Math.floorMod((int) (id + k), 3)) {
                            case 0 -> ParticleFx.STAR;
                            case 1 -> ParticleFx.ORB;
                            default -> ParticleFx.CRYSTAL;
                        };
                        float sz = Math.clamp(focal * 0.022f * width / s[2], 1.8f, 18f) * (0.35f + 0.65f * f);
                        ParticleFx.draw(c, shape, s[0], s[1], sz, (float) (time * 2.2 + seed), fade(trailColor(f, time), f * 0.92f), 0.9f);
                    }
                }
                continue;
            }
            if (mode == 3 && Math.floorMod(id, 4L) >= 2) continue;

            // Smooth 6-step Catmull-Rom curve through tick positions
            Vec3 before = p[Math.max(0, i - 1)], after = p[Math.min(size - 1, i + 2)];
            Vec3 last = a;
            int steps = mode == 4 ? 4 : 6;
            for (int k = 1; k <= steps; k++) {
                double t = k / (double) steps, t2 = t * t, t3 = t2 * t;
                Vec3 next = before.scale(-0.5 * t3 + t2 - 0.5 * t).add(a.scale(1.5 * t3 - 2.5 * t2 + 1))
                        .add(b.scale(-1.5 * t3 + 2 * t2 + 0.5 * t)).add(after.scale(0.5 * t3 - 0.5 * t2));
                float g = (float) (i + t) / size;
                float gPrev = (float) (i + (k - 1) / (double) steps) / size;
                int col = trailColor(g, time);

                if (mode == 4) { // Silky vertical energy Ribbon
                    double ribH = 0.72 + width * 0.06;
                    Vec3 aTop = last.add(0, ribH * gPrev, 0);
                    Vec3 bTop = next.add(0, ribH * g, 0);
                    float[] s0 = project(last), s1 = project(next), t0 = project(bTop), t1 = project(aTop);
                    if (s0 != null && s1 != null && t0 != null && t1 != null) {
                        c.gradQuad(fade(col, 0.34f * g), col & 0x00FFFFFF, s0[0], s0[1], s1[0], s1[1], t0[0], t0[1], t1[0], t1[1]);
                        VisualFx.glowLine(c, s0[0], s0[1], s1[0], s1[1], Math.max(1.2f, width * 0.32f), col, g * 0.92f);
                        c.line(Math.max(0.8f, width * 0.22f), fade(0xFFFFFFFF, 0.48f * g), t1[0], t1[1], t0[0], t0[1]);
                    }
                } else if (mode == 1) { // Crisp Laser Line
                    float[] s0 = project(last), s1 = project(next);
                    if (s0 != null && s1 != null) {
                        c.line(width * 1.4f, fade(col, 0.28f * g), s0[0], s0[1], s1[0], s1[1]);
                        c.line(width * 0.7f, fade(col, g), s0[0], s0[1], s1[0], s1[1]);
                        c.line(Math.max(0.6f, width * 0.26f), fade(0xFFFFFFFF, 0.78f * g), s0[0], s0[1], s1[0], s1[1]);
                    }
                } else { // Neon (0) & Glowing Dashed (3)
                    float[] s0 = project(last), s1 = project(next);
                    if (s0 != null && s1 != null) {
                        float w = width * (0.28f + 0.72f * g);
                        c.line(w * 3.8f, fade(col, 0.14f * g), s0[0], s0[1], s1[0], s1[1]);
                        c.line(w * 2.1f, fade(col, 0.32f * g), s0[0], s0[1], s1[0], s1[1]);
                        c.line(w, fade(col, 0.96f * g), s0[0], s0[1], s1[0], s1[1]);
                        c.line(Math.max(0.7f, w * 0.36f), fade(0xFFFFFFFF, 0.85f * g), s0[0], s0[1], s1[0], s1[1]);
                    }
                }
                last = next;
            }
            // Delicate drifting sparkles along the Neon trail
            if (mode == 0 && Math.floorMod(id, 3L) == 0) {
                float[] sp = project(b.add(0, 0.12 + 0.10 * Math.sin(time * 3.0 + id), 0));
                if (sp != null) {
                    ParticleFx.draw(c, ParticleFx.STAR, sp[0], sp[1],
                            Math.clamp(focal * 0.015f * width / sp[2], 1.5f, 9f) * f, (float) (time * 3 + id), fade(trailColor(f, time), f * 0.8f), 0.9f);
                }
            }
        }
    }

    private static final class Spark {
        Vec3 pos, prevPos, velocity;
        final Vec3 center; // null for hit bursts
        double angle, radius, spinSpeed;
        float age;
        final float life;
        final int color, seed;

        Spark(Vec3 pos, Vec3 velocity, Vec3 center, float life, int color, int seed) {
            this.pos = pos;
            this.prevPos = pos;
            this.velocity = velocity;
            this.center = center;
            this.life = life;
            this.color = color;
            this.seed = seed;
            this.spinSpeed = 1.6 + random.nextDouble() * 2.4;
        }
    }

    private static final java.util.ArrayList<Spark> sparks = new java.util.ArrayList<>();
    private static final java.util.Random random = new java.util.Random();
    private static long seenHit;
    private static float walkDebt;
    private static net.minecraft.world.level.Level sparkLevel;

    private static void particles(Canvas c, Minecraft mc, float pt, float dt) {
        var m = Modules.LUME;
        int mode = m.getInt("mode", 0);
        int shape = m.getInt("shape", 0);
        int colMode = m.getInt("color", 0);
        int count = m.getInt("count", 28);
        float scale = m.getFloat("size", 110f) / 100f;
        float glow = m.getFloat("glow", 85f) / 100f;
        int customCol = custom(m);
        double time = (System.currentTimeMillis() % 1_000_000) / 1000.0;
        if (sparkLevel != mc.level) {
            sparks.clear();
            sparkLevel = mc.level;
        }

        if (Game.lastHit != seenHit) {
            seenHit = Game.lastHit;
            if (mode != 1 && System.currentTimeMillis() - seenHit < 500) {
                LivingEntity hit = Game.attacked() != null ? Game.attacked() : Game.target(mc);
                Vec3 from = hit != null ? hit.getPosition(pt).add(0, hit.getBbHeight() * 0.58, 0)
                        : mc.player.getEyePosition(pt).add(mc.player.getViewVector(pt).scale(2));
                for (int i = 0; i < count; i++) {
                    double a = random.nextDouble() * Math.PI * 2;
                    double elev = -0.25 + random.nextDouble() * 0.95;
                    double speed = 1.8 + random.nextDouble() * 3.8;
                    Vec3 velocity = new Vec3(Math.cos(a) * Math.cos(elev) * speed,
                            0.8 + Math.sin(elev) * speed,
                            Math.sin(a) * Math.cos(elev) * speed);
                    int col = ParticleFx.themeTint(colMode, i, time, customCol);
                    sparks.add(new Spark(from, velocity, null, 0.75f + random.nextFloat() * 0.65f, col, random.nextInt(9999)));
                }
            }
        }

        if (mode != 0 && mc.player.getDeltaMovement().horizontalDistance() > 0.005) {
            walkDebt += count * 0.85f * dt;
            while (walkDebt >= 1) {
                walkDebt--;
                Vec3 base = mc.player.getPosition(pt);
                int seed = random.nextInt(9999);
                int col = ParticleFx.themeTint(colMode, seed, time, customCol);
                Spark s = new Spark(base, Vec3.ZERO, base.add(0, 0.15 + random.nextDouble() * 0.65, 0),
                        1.15f + random.nextFloat() * 0.7f, col, seed);
                s.angle = random.nextDouble() * Math.PI * 2;
                s.radius = 0.55 + random.nextDouble() * 0.85;
                s.pos = s.center.add(Math.cos(s.angle) * s.radius, 0, Math.sin(s.angle) * s.radius);
                s.prevPos = s.pos;
                sparks.add(s);
            }
        }
        while (sparks.size() > 280) sparks.removeFirst();

        float drag = (float) Math.exp(-2.3 * dt);
        float gravity = (shape == ParticleFx.SNOWFLAKE || shape == ParticleFx.SAKURA) ? 1.15f : 3.9f;
        for (var it = sparks.iterator(); it.hasNext(); ) {
            Spark s = it.next();
            s.age += dt;
            if (s.age >= s.life) {
                it.remove();
                continue;
            }
            s.prevPos = s.pos;
            if (s.center == null) {
                double sway = (shape == ParticleFx.SNOWFLAKE || shape == ParticleFx.SAKURA)
                        ? Math.sin(time * 3.0 + s.seed) * 0.9 * dt : 0;
                s.velocity = new Vec3(s.velocity.x * drag, s.velocity.y * drag - gravity * dt, s.velocity.z * drag);
                s.pos = s.pos.add(s.velocity.scale(dt)).add(sway, 0, -sway * 0.7);
            } else {
                s.angle += dt * (shape == ParticleFx.SAKURA ? 1.5 : 2.3);
                double bob = Math.sin(time * 2.2 + s.seed) * 0.08;
                s.pos = s.center.add(Math.cos(s.angle) * s.radius, s.age * 0.85 + bob, Math.sin(s.angle) * s.radius);
            }
            if (!visible(mc, s.pos)) continue;
            float[] at = project(s.pos);
            if (at == null) continue;
            float lifeFrac = s.age / s.life;
            float left = 1f - lifeFrac;
            float appear = Math.min(1f, s.age * 9f);
            float twinkle = (float) (0.76 + 0.24 * Math.sin(time * 8.0 + s.seed));
            float alpha = Math.clamp(Math.min(1f, left * 1.5f) * appear * twinkle, 0f, 1f);
            int col = colMode == 1 ? ParticleFx.themeTint(1, s.seed, time, customCol) : s.color;
            float sz = Math.clamp(focal * 0.085f * scale / at[2], 2.2f, 24f * scale) * (0.45f + 0.55f * left) * appear;

            if (shape == ParticleFx.SPARK && s.center == null) {
                // Velocity-stretched glowing comet streak for juicy hit sparks
                Vec3 tail = s.pos.subtract(s.velocity.scale(0.055));
                float[] tp = project(tail);
                if (tp != null) {
                    ParticleFx.streak(c, tp[0], tp[1], at[0], at[1], Math.max(1.2f, sz * 0.26f), fade(col, alpha), glow);
                    continue;
                }
            }
            drawParticle(c, shape, at[0], at[1], sz, s.age * s.spinSpeed + s.angle, fade(col, alpha), glow);
        }
    }

    private static boolean visible(Minecraft mc, Vec3 pos) {
        return mc.level.clip(new ClipContext(eye, pos, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() == HitResult.Type.MISS;
    }

    private static void drawParticle(Canvas c, int shape, float x, float y, float sz, double rot, int col, float glow) {
        ParticleFx.draw(c, shape, x, y, sz, (float) rot, col, glow);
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
            case 9 -> espWings(c, base, h, sc, col1, col2, hurt);
            case 10 -> espCrown(c, base, h, Math.max(rad, 0.42 * sc), sc, col1, col2, hurt);
            case 11 -> espSakura(c, base, h, Math.max(rad * 1.15, 0.55 * sc), sc, col1, col2, hurt);
            case 12 -> espGhosts(c, base, h, Math.max(rad * 1.15, 0.52 * sc), sc, col1, col2, hurt);
            case 13 -> espPortal(c, base, h, sc, col1, col2, hurt);
            case 14 -> espConstellation(c, base, h, Math.max(rad * 1.28, 0.65 * sc), sc, col1, col2, hurt);
            case 15 -> espVortex(c, base, h, Math.max(rad * 0.95, 0.48 * sc), sc, col1, col2, hurt);
            case 16 -> espOrbitals(c, base, h, Math.max(rad * 1.28, 0.68 * sc), sc, col1, col2, hurt);
            case 17 -> espReticle(c, base, h, Math.max(rad * 1.18, 0.60 * sc), sc, col1, col2, hurt);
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

    /** Mode 9: Luminous breathing angel/energy wings floating around the target. */
    private static void espWings(Canvas c, Vec3 base, double h, float sc, int col1, int col2, float hurt) {
        Vec3 chest = base.add(0, h * 0.60, 0);
        Vec3 camR = new Vec3(rgt[0], 0, rgt[2]).normalize();
        Vec3 camF = new Vec3(fwd[0], 0, fwd[2]).normalize();
        double flap = 0.24 + 0.16 * Math.sin(spin * 2.2);
        double span = Math.max(0.85, h * 0.62) * sc * (1.0 + hurt * 0.14);

        for (int side = -1; side <= 1; side += 2) {
            Vec3 root = chest.add(camF.scale(0.18)).add(camR.scale(side * 0.12 * sc));
            // Layered curved feather plumes
            for (int f = 0; f < 6; f++) {
                double frac = f / 5.0;
                double reach = span * (1.05 - frac * 0.42);
                double lift = (0.48 - frac * 0.66) * h * 0.56 * sc;
                double back = 0.24 + flap * (0.45 + 0.55 * (1.0 - frac));
                int col = lerp(col1, col2, (float) frac);

                Vec3[] curve = new Vec3[6];
                for (int k = 0; k < 6; k++) {
                    double t = k / 5.0;
                    double arch = Math.sin(t * Math.PI) * (0.20 + (1.0 - frac) * 0.18) * sc;
                    curve[k] = root
                            .add(camR.scale(side * reach * t))
                            .add(camF.scale(back * t * t))
                            .add(0, lift * t + arch, 0);
                }
                float alpha = (float) (0.94 - frac * 0.22);
                double w = (0.022 - frac * 0.008) * sc * (1.0 + hurt * 0.5);
                neon(c, Math.max(0.008, w), col, alpha, curve);
                float[] tip = project(curve[5]);
                if (tip != null) {
                    float sz = Math.clamp(focal * 0.055f * sc / tip[2], 2.2f, 13f);
                    ParticleFx.draw(c, ParticleFx.STAR, tip[0], tip[1], sz, (float) (spin * 2 + f), fade(lerp(col, 0xFFFFFFFF, 0.4f), alpha), 0.9f);
                }
            }
            // Bright spine ridge connecting root to highest feather
            float[] sRoot = project(root);
            if (sRoot != null) c.glow(sRoot[0], sRoot[1], Math.clamp(focal * 0.16f * sc / sRoot[2], 6f, 38f), fade(col1, 0.36f + 0.22f * hurt));
        }
    }

    /** Mode 10: Floating royal crystal crown hovering above the target's head. */
    private static void espCrown(Canvas c, Vec3 base, double h, double r, float sc, int col1, int col2, float hurt) {
        double bob = Math.sin(spin * 2.1) * 0.07;
        Vec3 center = base.add(0, h + 0.26 + bob, 0);
        double rad = r * 0.95;
        double height = 0.34 * sc * (1.0 + hurt * 0.2);
        int points = 6;
        double turn = spin * 1.1;

        float[] mid = project(center.add(0, height * 0.35, 0));
        if (mid != null) c.glow(mid[0], mid[1], Math.clamp(focal * 0.42f * sc / mid[2], 12f, 110f), fade(col1, 0.22f + 0.28f * hurt));

        circle(c, center, rad, Math.max(1.4f, 2.2f * sc), fade(col1, 0.88f));
        Vec3[] bases = new Vec3[points * 2];
        Vec3[] peaks = new Vec3[points];
        for (int i = 0; i < points * 2; i++) {
            double a = turn + i * Math.PI / points;
            bases[i] = onGround(center, rad, a);
        }
        for (int i = 0; i < points; i++) {
            double a = turn + i * (Math.PI * 2 / points);
            peaks[i] = onGround(center, rad * 1.06, a).add(0, height * (i % 2 == 0 ? 1.08 : 0.72), 0);
        }
        for (int i = 0; i < points; i++) {
            Vec3 left = bases[Math.floorMod(i * 2 - 1, points * 2)];
            Vec3 right = bases[(i * 2 + 1) % (points * 2)];
            int col = lerp(col1, col2, i / (float) points);
            float[] sl = project(left), sp = project(peaks[i]), sr = project(right);
            if (sl != null && sp != null && sr != null) {
                c.fillPoly(fade(col, 0.24f + 0.16f * hurt), sl[0], sl[1], sp[0], sp[1], sr[0], sr[1]);
                VisualFx.glowPath(c, Math.max(1.1f, 1.8f * sc), col, 0.95f, sl[0], sl[1], sp[0], sp[1], sr[0], sr[1]);
                float sz = Math.clamp(focal * 0.06f * sc / sp[2], 2.5f, 15f) * (i % 2 == 0 ? 1.25f : 0.9f);
                ParticleFx.draw(c, ParticleFx.STAR, sp[0], sp[1], sz, (float) (spin * 2.5 + i), fade(lerp(col, 0xFFFFFFFF, 0.45f), 0.98f), 1.0f);
            }
        }
    }

    /** Mode 11: Ascending vortex of curved sakura petals and glowing blossom rings. */
    private static void espSakura(Canvas c, Vec3 base, double h, double r, float sc, int col1, int col2, float hurt) {
        int pink1 = hurt > 0.05f ? col1 : lerp(col1, 0xFFFF9BD0, 0.55f);
        int pink2 = hurt > 0.05f ? col2 : lerp(col2, 0xFFFFD6EC, 0.55f);
        // Two gentle drifting blossom rings
        for (int ring = 0; ring < 2; ring++) {
            double ry = ((spin * 0.28 + ring * 0.5) % 1.0) * h * 1.02;
            float fadeRing = (float) Math.sin((ry / (h * 1.02)) * Math.PI);
            circle(c, base.add(0, ry, 0), r * (0.92 + ring * 0.14), Math.max(1.1f, 1.9f * sc), fade(lerp(pink1, pink2, ring * 0.5f), fadeRing * 0.72f));
        }
        // Swirling sakura petals rising around the target
        int petals = 22;
        for (int i = 0; i < petals; i++) {
            double f = ((i / (double) petals) + spin * 0.18) % 1.0;
            double ang = f * Math.PI * 4.0 + i * 1.7 + spin * 0.85;
            double rad = r * (0.76 + 0.36 * Math.sin(i * 2.3 + spin * 0.8));
            double py = f * (h * 1.15);
            Vec3 pos = base.add(Math.cos(ang) * rad, py, Math.sin(ang) * rad);
            float[] s = project(pos);
            if (s != null) {
                float alpha = (float) Math.min(1.0, Math.sin(f * Math.PI) * 1.6);
                int pc = hurt > 0.05f ? lerp(col1, col2, (float) f) : ParticleFx.sakuraTint(i);
                float sz = Math.clamp(focal * 0.088f * sc / s[2], 3.0f, 19f) * (0.65f + 0.35f * alpha);
                ParticleFx.draw(c, ParticleFx.SAKURA, s[0], s[1], sz, (float) (spin * 3.0 + i), fade(pc, alpha * 0.95f), 0.85f);
            }
        }
    }

    /** Mode 12: Four ethereal comet ghosts weaving tilted figure-8 orbits with silky trails. */
    private static void espGhosts(Canvas c, Vec3 base, double h, double r, float sc, int col1, int col2, float hurt) {
        Vec3 mid = base.add(0, h * 0.52, 0);
        int ghosts = 4;
        for (int g = 0; g < ghosts; g++) {
            int col = lerp(col1, col2, g / (float) (ghosts - 1));
            double phase = g * Math.PI * 0.5;
            double tilt = (g % 2 == 0 ? 0.58 : -0.58);
            Vec3 prev = null;
            int tailLen = 18;
            for (int t = tailLen; t >= 0; t--) {
                double a = spin * 2.35 + phase - t * 0.095;
                double lx = Math.cos(a) * r;
                double lz = Math.sin(a) * r;
                double ly = Math.sin(a * 2.0 + phase) * h * 0.28 + lx * tilt * 0.45;
                Vec3 pos = mid.add(lx, ly, lz);
                float k = 1f - t / (float) (tailLen + 1);
                if (prev != null) {
                    float[] s0 = project(prev), s1 = project(pos);
                    if (s0 != null && s1 != null) {
                        float w = Math.clamp(focal * 0.048f * sc / s1[2], 1.2f, 11f) * k;
                        c.line(w * 2.4f, fade(col, 0.20f * k * k), s0[0], s0[1], s1[0], s1[1]);
                        c.line(w, fade(col, 0.86f * k * k), s0[0], s0[1], s1[0], s1[1]);
                        c.line(Math.max(0.7f, w * 0.4f), fade(0xFFFFFFFF, 0.72f * k * k), s0[0], s0[1], s1[0], s1[1]);
                    }
                }
                if (t == 0) {
                    float[] s = project(pos);
                    if (s != null) {
                        float sz = Math.clamp(focal * 0.11f * sc / s[2], 4f, 26f) * (1f + hurt * 0.25f);
                        ParticleFx.draw(c, ParticleFx.ORB, s[0], s[1], sz, 0f, fade(col, 0.98f), 1.25f);
                    }
                }
                prev = pos;
            }
        }
    }

    /** Mode 13: Vertical spinning cyber-ring portal halo hovering behind the target. */
    private static void espPortal(Canvas c, Vec3 base, double h, float sc, int col1, int col2, float hurt) {
        Vec3 center = base.add(0, h * 0.54, 0);
        float[] s = project(center);
        if (s == null) return;
        float r = Math.clamp(focal * (float) h * 0.50f / s[2], 18f, 175f) * sc * (1f + hurt * 0.16f);

        c.glow(s[0], s[1], r * 1.15f, fade(col1, 0.20f + 0.20f * hurt));
        c.glow(s[0], s[1], r * 0.55f, fade(col2, 0.22f));

        // Counter-rotating segmented outer energy arcs
        for (int i = 0; i < 3; i++) {
            float start = (float) (spin * 1.35 + i * Math.PI * 2 / 3.0);
            VisualFx.glowArc(c, s[0], s[1], r, start, (float) (Math.PI * 0.46), Math.max(1.6f, r * 0.036f), lerp(col1, col2, i / 2f), 0.92f);
        }
        for (int i = 0; i < 4; i++) {
            float start = (float) (-spin * 1.85 + i * Math.PI * 0.5);
            VisualFx.glowArc(c, s[0], s[1], r * 0.78f, start, (float) (Math.PI * 0.30), Math.max(1.2f, r * 0.025f), lerp(col2, col1, i / 3f), 0.85f);
        }
        // Subtle radial dial ticks
        int ticks = 24;
        for (int i = 0; i < ticks; i++) {
            double a = i * Math.PI * 2 / ticks + spin * 0.55;
            float inR = r * (i % 3 == 0 ? 0.84f : 0.90f);
            float outR = r * 0.96f;
            float x0 = s[0] + (float) Math.cos(a) * inR, y0 = s[1] + (float) Math.sin(a) * inR;
            float x1 = s[0] + (float) Math.cos(a) * outR, y1 = s[1] + (float) Math.sin(a) * outR;
            c.line(Math.max(0.8f, r * 0.015f), fade(i % 3 == 0 ? col2 : col1, i % 3 == 0 ? 0.82f : 0.42f), x0, y0, x1, y1);
        }
        VisualFx.glowRing(c, s[0], s[1], r * 0.58f, Math.max(0.9f, r * 0.018f), lerp(col1, col2, 0.5f), 0.55f);
    }

    /** Mode 14: Rotating 3D starfield constellation linked by optical laser filaments. */
    private static void espConstellation(Canvas c, Vec3 base, double h, double r, float sc, int col1, int col2, float hurt) {
        Vec3 mid = base.add(0, h * 0.52, 0);
        double ry = spin * 0.95;
        double rx = Math.sin(spin * 0.55) * 0.42;
        double cy = Math.cos(ry), sy = Math.sin(ry), cx = Math.cos(rx), sx = Math.sin(rx);

        // 8 vertices forming a sleek elongated crystal octahedron + dual equatorial orbiters
        double[][] raw = {
                {0, 1.18, 0}, {0, -1.18, 0},
                {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1},
                {0.82, 0.62, 0.82}, {-0.82, -0.62, -0.82}
        };
        int[][] edges = {
                {0,2},{0,3},{0,4},{0,5},{1,2},{1,3},{1,4},{1,5},
                {2,4},{4,3},{3,5},{5,2},{0,6},{2,6},{4,6},{1,7},{3,7},{5,7}
        };
        Vec3[] pts = new Vec3[raw.length];
        float[][] scr = new float[raw.length][];
        for (int i = 0; i < raw.length; i++) {
            double x = raw[i][0] * r, y = raw[i][1] * h * 0.46 * sc * (1 + hurt * 0.14), z = raw[i][2] * r;
            double x1 = x * cy - z * sy;
            double z1 = x * sy + z * cy;
            double y2 = y * cx - z1 * sx;
            double z2 = y * sx + z1 * cx;
            pts[i] = mid.add(x1, y2, z2);
            scr[i] = project(pts[i]);
        }
        for (int e = 0; e < edges.length; e++) {
            float[] a = scr[edges[e][0]], b = scr[edges[e][1]];
            if (a != null && b != null) {
                int col = lerp(col1, col2, e / (float) edges.length);
                VisualFx.glowLine(c, a[0], a[1], b[0], b[1], Math.max(0.85f, 1.35f * sc), col, 0.78f);
            }
        }
        for (int i = 0; i < scr.length; i++) {
            if (scr[i] == null) continue;
            int col = i % 2 == 0 ? col1 : col2;
            float sz = Math.clamp(focal * 0.072f * sc / scr[i][2], 2.8f, 18f) * (i < 2 ? 1.3f : 1f);
            ParticleFx.draw(c, ParticleFx.STAR, scr[i][0], scr[i][1], sz, (float) (spin * 2.2 + i * 0.9), fade(lerp(col, 0xFFFFFFFF, 0.4f), 0.98f), 1.05f);
        }
    }

    /** Mode 15: Dynamic upward-spiraling neon vortex funnel with widening ribbons and glowing sparks. */
    private static void espVortex(Canvas c, Vec3 base, double h, double r, float sc, int col1, int col2, float hurt) {
        double height = h * 1.28 * (1.0 + hurt * 0.08);
        double rBase = r * 0.56;
        double rTop = r * 1.52;
        float[] baseScr = project(base.add(0, 0.05, 0));
        if (baseScr != null) {
            c.glow(baseScr[0], baseScr[1], Math.clamp(focal * (float) rBase * 1.5f / baseScr[2], 10f, 115f),
                    fade(col1, 0.22f + 0.18f * hurt));
        }
        fillWorldCircle(c, base.add(0, 0.03, 0), rBase * 1.12, fade(col1, 0.11f + 0.09f * hurt));

        // 3 thin neon energy ribbons spiraling bottom-to-top and widening smoothly
        int strands = 3;
        int segs = 34;
        for (int s = 0; s < strands; s++) {
            double phase = s * (Math.PI * 2.0 / strands);
            Vec3 prev = null;
            for (int i = 0; i <= segs; i++) {
                double t = i / (double) segs;
                double rad = rBase + (rTop - rBase) * Math.pow(t, 1.28);
                double wobble = 1.0 + 0.05 * Math.sin(t * 7.0 + spin * 2.4 + s);
                double ang = phase + t * Math.PI * 4.4 - spin * 2.65;
                Vec3 pos = base.add(Math.cos(ang) * rad * wobble, t * height, Math.sin(ang) * rad * wobble);
                if (prev != null) {
                    float[] s0 = project(prev), s1 = project(pos);
                    if (s0 != null && s1 != null) {
                        float fadeIn = (float) Math.min(1.0, t / 0.14);
                        float fadeOut = (float) Math.pow(1.0 - t, 1.25);
                        float alpha = Math.clamp(fadeIn * fadeOut * 1.28f, 0f, 1f);
                        if (alpha > 0.02f) {
                            int col = lerp(col1, col2, (float) ((t + s * 0.25) % 1.0));
                            float w = Math.clamp(focal * 0.026f * sc / s1[2], 0.9f, 5.2f) * (0.45f + 0.75f * (1f - (float) t * 0.55f));
                            c.line(w * 3.1f, fade(col, 0.18f * alpha), s0[0], s0[1], s1[0], s1[1]);
                            c.line(w * 1.1f, fade(col, 0.90f * alpha), s0[0], s0[1], s1[0], s1[1]);
                            c.line(Math.max(0.6f, w * 0.36f), fade(0xFFFFFFFF, 0.72f * alpha), s0[0], s0[1], s1[0], s1[1]);
                        }
                    }
                }
                prev = pos;
            }
        }

        // 2 delicate ascending vortex contour rings widening with the funnel
        for (int ring = 0; ring < 2; ring++) {
            double t = (spin * 0.36 + ring * 0.5) % 1.0;
            double rad = rBase + (rTop - rBase) * Math.pow(t, 1.28);
            float alpha = (float) (Math.min(1.0, t / 0.15) * Math.pow(1.0 - t, 1.35));
            if (alpha > 0.03f) {
                int col = lerp(col1, col2, (float) t);
                double start = spin * 2.1 + ring * Math.PI;
                worldArc(c, base.add(0, t * height, 0), rad, start, Math.PI * 1.55,
                        Math.max(0.9f, 1.65f * sc), fade(col, alpha * 0.68f), 28);
            }
        }

        // 36 glowing upward-spiraling sparks with comet streaks and top fade-out
        int sparksCount = 36;
        for (int i = 0; i < sparksCount; i++) {
            double seed = i * 2.39996;
            double spd = 0.24 + (i % 5) * 0.055;
            double t = (i / (double) sparksCount + spin * spd) % 1.0;
            double rad = (rBase + (rTop - rBase) * Math.pow(t, 1.28)) * (0.86 + 0.26 * Math.sin(seed * 3.1));
            double ang = seed + t * Math.PI * 5.2 - spin * (2.2 + (i % 3) * 0.45);
            double py = t * height;
            double dt = 0.032;
            double tPrev = Math.max(0.0, t - dt);
            double radPrev = (rBase + (rTop - rBase) * Math.pow(tPrev, 1.28)) * (0.86 + 0.26 * Math.sin(seed * 3.1));
            double angPrev = seed + tPrev * Math.PI * 5.2 - spin * (2.2 + (i % 3) * 0.45);
            Vec3 pos = base.add(Math.cos(ang) * rad, py, Math.sin(ang) * rad);
            Vec3 prev = base.add(Math.cos(angPrev) * radPrev, tPrev * height, Math.sin(angPrev) * radPrev);
            float[] sp = project(pos);
            if (sp == null) continue;
            float fadeIn = (float) Math.min(1.0, t / 0.12);
            float fadeOut = (float) Math.pow(1.0 - t, 1.35);
            float twinkle = (float) (0.72 + 0.28 * Math.sin(spin * 6.5 + seed * 2.0));
            float alpha = Math.clamp(fadeIn * fadeOut * twinkle * 1.15f, 0f, 1f);
            if (alpha <= 0.03f) continue;
            int col = lerp(col1, col2, (float) t);
            float sz = Math.clamp(focal * 0.052f * sc / sp[2], 1.8f, 12.5f) * (0.55f + 0.45f * (1f - (float) t));
            float[] tp = project(prev);
            if (tp != null && t > 0.02) {
                ParticleFx.streak(c, tp[0], tp[1], sp[0], sp[1], Math.max(0.9f, sz * 0.30f), fade(col, alpha * 0.90f), 0.9f);
            }
            ParticleFx.draw(c, i % 4 == 0 ? ParticleFx.STAR : ParticleFx.ORB, sp[0], sp[1], sz,
                    (float) (spin * 3.2 + seed), fade(lerp(col, 0xFFFFFFFF, 0.28f), alpha), 0.95f);
        }
    }

    /** Mode 16: Three luminous energy spheres on distinct tilted 3D orbits with halos and gradient trails. */
    private static void espOrbitals(Canvas c, Vec3 base, double h, double r, float sc, int col1, int col2, float hurt) {
        Vec3 mid = base.add(0, h * 0.52, 0);
        double[][] orbits = {
                // {tiltX, yawOffset, radiusMult, speedMult, phaseOffset}
                {Math.toRadians(28), 0.0, 1.00, 1.95, 0.0},
                {Math.toRadians(-36), Math.toRadians(62), 1.14, -1.55, Math.PI * 0.72},
                {Math.toRadians(62), Math.toRadians(-48), 0.90, 2.25, Math.PI * 1.42}
        };
        double precess = spin * 0.28;
        int tailSegs = 22;

        for (int o = 0; o < orbits.length; o++) {
            double tilt = orbits[o][0];
            double yaw = orbits[o][1] + precess * (o == 1 ? -0.6 : 0.8);
            double rad = r * orbits[o][2] * (1.0 + hurt * 0.12);
            double spd = orbits[o][3];
            double phase = orbits[o][4];
            double ct = Math.cos(tilt), st = Math.sin(tilt);
            double cy = Math.cos(yaw), sy = Math.sin(yaw);
            int cHead = o == 0 ? col1 : (o == 1 ? col2 : lerp(col1, col2, 0.5f));
            int cTail = o == 0 ? col2 : (o == 1 ? col1 : lerp(col2, col1, 0.15f));

            java.util.function.DoubleFunction<Vec3> pointAt = a -> {
                double x = Math.cos(a) * rad;
                double z = Math.sin(a) * rad;
                double y = z * st;
                double zt = z * ct;
                return mid.add(x * cy - zt * sy, y, x * sy + zt * cy);
            };

            // Faint tilted orbital track for clean 3D depth perception
            Vec3 trackPrev = pointAt.apply(0);
            for (int i = 1; i <= 40; i++) {
                Vec3 trackNext = pointAt.apply(i * Math.PI / 20.0);
                segment(c, trackPrev, trackNext, Math.max(0.75f, 1.05f * sc), fade(cHead, 0.19f + 0.10f * hurt));
                trackPrev = trackNext;
            }

            // Smooth gradient comet trail behind the energy core
            double headAngle = spin * spd + phase;
            double dir = spd >= 0 ? 1.0 : -1.0;
            Vec3 prev = null;
            for (int t = tailSegs; t >= 0; t--) {
                double a = headAngle - dir * t * 0.105;
                Vec3 pos = pointAt.apply(a);
                float k = 1f - t / (float) tailSegs;
                if (prev != null) {
                    float[] s0 = project(prev), s1 = project(pos);
                    if (s0 != null && s1 != null) {
                        int tc = lerp(cTail, cHead, k);
                        float w = Math.clamp(focal * 0.052f * sc / s1[2], 1.1f, 11f) * (0.18f + 0.82f * k);
                        float alpha = k * k;
                        c.line(w * 2.9f, fade(tc, 0.18f * alpha), s0[0], s0[1], s1[0], s1[1]);
                        c.line(w, fade(tc, 0.90f * alpha), s0[0], s0[1], s1[0], s1[1]);
                        c.line(Math.max(0.65f, w * 0.36f), fade(0xFFFFFFFF, 0.78f * alpha * k), s0[0], s0[1], s1[0], s1[1]);
                    }
                }
                prev = pos;
            }

            // Luminous planet/energy core with soft outer halo, mini-ring, and crisp star glint
            Vec3 corePos = pointAt.apply(headAngle);
            float[] sp = project(corePos);
            if (sp != null) {
                float pulse = 1.0f + 0.10f * (float) Math.sin(spin * 4.2 + o * 2.1) + hurt * 0.28f;
                float coreR = Math.clamp(focal * 0.095f * sc / sp[2], 4.2f, 24f) * pulse;
                c.glow(sp[0], sp[1], coreR * 2.3f, fade(cHead, 0.42f + 0.20f * hurt));
                c.glow(sp[0], sp[1], coreR * 1.35f, fade(lerp(cHead, cTail, 0.35f), 0.52f));
                c.orbit(sp[0], sp[1], coreR * 1.05f, coreR * 0.48f, (float) (spin * 2.4 + o), 0f, (float) (Math.PI * 2),
                        Math.max(0.8f, coreR * 0.10f), fade(lerp(cHead, 0xFFFFFFFF, 0.45f), 0.65f));
                ParticleFx.draw(c, ParticleFx.ORB, sp[0], sp[1], coreR * 0.92f, 0f, fade(cHead, 0.98f), 1.15f);
                ParticleFx.draw(c, ParticleFx.STAR, sp[0], sp[1], coreR * 0.78f, (float) (spin * 2.2 + o * 1.1),
                        fade(0xFFFFFFFF, 0.82f), 0.85f);
            }
        }
    }

    /** Mode 17: Holographic 3D cyber lock reticle with counter-rotating segmented arcs, corner brackets and pulsing markers. */
    private static void espReticle(Canvas c, Vec3 base, double h, double r, float sc, int col1, int col2, float hurt) {
        double pulse = 0.5 + 0.5 * Math.sin(spin * 3.0);
        double breathe = 1.0 + 0.05 * Math.sin(spin * 2.4) + hurt * 0.12;
        Vec3 ground = base.add(0, 0.045, 0);
        double gRad = r * breathe;

        // Ambient holographic base disc
        float[] gm = project(ground);
        if (gm != null) {
            c.glow(gm[0], gm[1], Math.clamp(focal * (float) gRad * 1.25f / gm[2], 12f, 180f),
                    fade(col1, 0.18f + 0.22f * hurt));
        }
        fillWorldCircle(c, ground, gRad * 0.96, fade(col1, 0.08f + 0.06f * (float) pulse));

        // Ground counter-rotating segmented arcs (3 outer clockwise, 4 inner counter-clockwise)
        float wMain = Math.max(1.2f, 2.0f * sc * (1f + hurt * 0.3f));
        for (int i = 0; i < 3; i++) {
            double start = spin * 1.15 + i * (Math.PI * 2.0 / 3.0);
            int col = lerp(col1, col2, i / 2f);
            worldArc(c, ground, gRad * 1.08, start, Math.PI * 0.44, wMain * 2.3f, fade(col, 0.22f), 14);
            worldArc(c, ground, gRad * 1.08, start, Math.PI * 0.44, wMain, fade(col, 0.94f), 14);
            worldArc(c, ground, gRad * 1.08, start, Math.PI * 0.44, Math.max(0.65f, wMain * 0.36f), fade(0xFFFFFFFF, 0.72f), 14);
        }
        for (int i = 0; i < 4; i++) {
            double start = -spin * 1.65 + i * (Math.PI * 0.5);
            int col = lerp(col2, col1, i / 3f);
            worldArc(c, ground, gRad * 0.84, start, Math.PI * 0.29, wMain * 1.9f, fade(col, 0.18f), 10);
            worldArc(c, ground, gRad * 0.84, start, Math.PI * 0.29, wMain * 0.82f, fade(col, 0.88f), 10);
        }
        // Subtle radial calibration ticks
        for (int i = 0; i < 24; i++) {
            double a = i * (Math.PI * 2.0 / 24.0) + spin * 0.45;
            boolean major = i % 6 == 0;
            double inR = gRad * (major ? 0.66 : 0.74);
            double outR = gRad * (major ? 0.80 : 0.79);
            int col = major ? lerp(col2, 0xFFFFFFFF, 0.35f) : col1;
            float alpha = major ? (float) (0.72 + 0.28 * pulse) : 0.38f;
            segment(c, onGround(ground, inR, a), onGround(ground, outR, a), major ? 1.55f : 0.95f, fade(col, alpha));
        }
        // 4 pulsing diamond target lock markers on the ground reticle
        for (int i = 0; i < 4; i++) {
            double a = -spin * 0.65 + i * (Math.PI * 0.5);
            double mr = gRad * (1.20 + 0.05 * pulse);
            Vec3 mp = onGround(ground, mr, a);
            float[] sp = project(mp);
            if (sp != null) {
                int col = i % 2 == 0 ? col1 : col2;
                float sz = Math.clamp(focal * 0.058f * sc / sp[2], 2.6f, 13f) * (0.85f + 0.25f * (float) pulse);
                c.glow(sp[0], sp[1], sz * 2.1f, fade(col, 0.42f + 0.22f * hurt));
                c.fillPoly(fade(col, 0.94f),
                        sp[0], sp[1] - sz,
                        sp[0] + sz * 0.72f, sp[1],
                        sp[0], sp[1] + sz,
                        sp[0] - sz * 0.72f, sp[1]);
                float isz = sz * 0.46f;
                c.fillPoly(fade(0xFFFFFFFF, 0.92f),
                        sp[0], sp[1] - isz,
                        sp[0] + isz * 0.72f, sp[1],
                        sp[0], sp[1] + isz,
                        sp[0] - isz * 0.72f, sp[1]);
                ParticleFx.draw(c, ParticleFx.CRYSTAL, sp[0], sp[1], sz * 0.9f, (float) (spin * 1.8),
                        fade(lerp(col, 0xFFFFFFFF, 0.35f), 0.55f + 0.30f * (float) pulse), 0.75f);
            }
            // Inward pointer line toward the ground ring
            segment(c, onGround(ground, gRad * 1.11, a), onGround(ground, mr - 0.04, a), 1.1f, fade(i % 2 == 0 ? col1 : col2, 0.70f));
        }

        // Mid-torso floating counter-rotating holographic ring
        double midY = h * (0.52 + 0.08 * Math.sin(spin * 1.8));
        Vec3 torso = base.add(0, midY, 0);
        double tRad = gRad * 0.88;
        for (int i = 0; i < 2; i++) {
            double start = -spin * 2.0 + i * Math.PI;
            worldArc(c, torso, tRad, start, Math.PI * 0.58, wMain * 0.75f, fade(lerp(col2, col1, i), 0.74f), 14);
        }

        // Camera-facing 3D cyber lock corner brackets around the target silhouette
        float[] centerScr = project(base.add(0, h * 0.52, 0));
        if (centerScr != null) {
            float halfW = Math.clamp(focal * (float) (r * 0.76) / centerScr[2], 12f, 140f) * (float) (1.0 + 0.03 * Math.sin(spin * 2.6) + hurt * 0.14);
            float halfH = Math.clamp(focal * (float) (h * 0.56 * sc) / centerScr[2], 16f, 190f) * (1f + hurt * 0.10f);
            float arm = Math.min(halfW, halfH) * 0.36f;
            float stroke = Math.max(1.5f, Math.min(halfW, halfH) * 0.055f);
            float[][] corners = {
                    {-1, -1, 1, 1},
                    {1, -1, -1, 1},
                    {1, 1, -1, -1},
                    {-1, 1, 1, -1}
            };
            for (int i = 0; i < 4; i++) {
                float[] k = corners[i];
                float bx = centerScr[0] + k[0] * halfW;
                float by = centerScr[1] + k[1] * halfH;
                float hx = bx + k[2] * arm;
                float vy = by + k[3] * arm;
                int col = lerp(col1, col2, i / 3f);
                c.glow(bx, by, stroke * 5.2f, fade(col, 0.34f + 0.24f * hurt));
                VisualFx.glowLine(c, bx, by, hx, by, stroke, col, 0.96f);
                VisualFx.glowLine(c, bx, by, bx, vy, stroke, col, 0.96f);
                // Small pulsing notch outside each bracket corner
                float ox = bx + k[0] * (stroke * 2.4f);
                float oy = by + k[1] * (stroke * 2.4f);
                c.glow(ox, oy, stroke * (2.6f + (float) pulse * 1.1f), fade(lerp(col, 0xFFFFFFFF, 0.35f), 0.75f));
            }
        }
    }

    /** Draws a horizontal circular arc in world space centered at {@code ctr}. */
    private static void worldArc(Canvas c, Vec3 ctr, double r, double startAngle, double sweep, float w, int col, int steps) {
        if (steps < 2 || ((col >>> 24) & 0xFF) <= 2) return;
        float[] pts = new float[(steps + 1) * 2];
        for (int i = 0; i <= steps; i++) {
            double a = startAngle + sweep * i / steps;
            float[] s = project(onGround(ctr, r, a));
            if (s == null) return;
            pts[i * 2] = s[0];
            pts[i * 2 + 1] = s[1];
        }
        c.line(w, col, pts);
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

    /** Glowing optical custom hitboxes for visible entities. */
    private static void hitboxes(Canvas c, Minecraft mc, float pt, double time) {
        var m = Modules.HITBOX;
        int mode = m.getInt("mode", 0);
        int colMode = m.getInt("color", 0);
        float fill = m.getFloat("fill", 14f) / 100f;
        float width = m.getFloat("width", 1.8f);
        boolean eyeLine = m.getBool("eye", true);
        boolean hurtFlash = m.getBool("hurt", true);
        boolean showPlayers = m.get("players").on();
        boolean showMobs = m.get("mobs").on();

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity e) || e == mc.player || e.isInvisible() || !e.isAlive()) continue;
            boolean wanted = e instanceof Player ? showPlayers : e instanceof Mob && showMobs;
            if (!wanted || mc.player.distanceTo(e) > 48 || !mc.player.hasLineOfSight(e)) continue;

            float hurt = hurtFlash ? Game.hurt(e) : 0f;
            int colBot, colTop;
            switch (colMode) {
                case 1 -> {
                    float h = (float) ((time * 0.25 + e.getId() * 0.08) % 1.0);
                    colBot = VisualFx.chroma(h, 0f, 0.85f, 1f);
                    colTop = VisualFx.chroma(h, 0.22f, 0.85f, 1f);
                }
                case 2 -> {
                    colBot = custom(m);
                    colTop = lerp(colBot, 0xFFFFFFFF, 0.35f);
                }
                default -> {
                    colBot = Config.from();
                    colTop = Config.to();
                }
            }
            if (hurt > 0f) {
                colBot = lerp(colBot, 0xFFFF1E38, hurt);
                colTop = lerp(colTop, 0xFFFF6B7A, hurt);
            }

            Vec3 renderPos = e.getPosition(pt);
            AABB box = e.getBoundingBox().move(renderPos.subtract(e.position()));
            Vec3[] v = new Vec3[8];
            for (int i = 0; i < 8; i++)
                v[i] = new Vec3((i & 1) == 0 ? box.minX : box.maxX, (i & 2) == 0 ? box.minY : box.maxY, (i & 4) == 0 ? box.minZ : box.maxZ);

            // Soft vertical gradient fill on camera-facing sides only
            if (fill > 0.005f) {
                float fa = fill * (mode == 3 ? 0.6f : 1f) * (1f + 0.65f * hurt);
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
                    int fc1 = fade(colBot, fa * 0.90f), fc2 = fade(colTop, fa * 0.55f);
                    if (f == 2) fc2 = fc1;
                    if (f == 3) fc1 = fc2;
                    c.poly(fc1, fc2, pts);
                }
            }

            // Box wireframe by style
            if (mode == 1) { // Corners: tactical glowing L-brackets + faint frame
                for (int i = 0; i < 8; i++) {
                    for (int bit = 1; bit <= 4; bit <<= 1) {
                        if ((i & bit) != 0) continue;
                        int j = i | bit;
                        int ec = lerp(colBot, colTop, ((i & 2) != 0 && (j & 2) != 0) ? 1f : ((i & 2) != 0 || (j & 2) != 0) ? 0.5f : 0f);
                        segment(c, v[i], v[j], Math.max(0.7f, width * 0.45f), fade(ec, 0.24f));
                    }
                }
                double arm = 0.26;
                for (int i = 0; i < 8; i++) {
                    int ec = ((i & 2) != 0) ? colTop : colBot;
                    for (int bit = 1; bit <= 4; bit <<= 1) {
                        int j = i ^ bit;
                        float[] s0 = project(v[i]), s1 = project(v[i].lerp(v[j], arm));
                        if (s0 != null && s1 != null) VisualFx.glowLine(c, s0[0], s0[1], s1[0], s1[1], Math.max(1.1f, width * 0.95f), ec, 0.95f);
                    }
                }
            } else if (mode == 3) { // Minimal: crisp razor outline with delicate bloom
                for (int i = 0; i < 8; i++) {
                    for (int bit = 1; bit <= 4; bit <<= 1) {
                        if ((i & bit) != 0) continue;
                        int j = i | bit;
                        int ec = lerp(colBot, colTop, ((i & 2) != 0 && (j & 2) != 0) ? 1f : ((i & 2) != 0 || (j & 2) != 0) ? 0.5f : 0f);
                        segment(c, v[i], v[j], width * 1.9f, fade(ec, 0.22f));
                        segment(c, v[i], v[j], Math.max(0.8f, width * 0.72f), fade(ec, 0.92f));
                    }
                }
            } else { // Neon (0) & Hologram (2): triple-pass optical edges with white-hot core
                for (int i = 0; i < 8; i++) {
                    for (int bit = 1; bit <= 4; bit <<= 1) {
                        if ((i & bit) != 0) continue;
                        int j = i | bit;
                        int ec = lerp(colBot, colTop, ((i & 2) != 0 && (j & 2) != 0) ? 1f : ((i & 2) != 0 || (j & 2) != 0) ? 0.5f : 0f);
                        segment(c, v[i], v[j], width * 3.0f, fade(ec, 0.16f + 0.12f * hurt));
                        segment(c, v[i], v[j], width * 1.6f, fade(ec, 0.44f));
                        segment(c, v[i], v[j], width * 0.85f, fade(ec, 0.96f));
                        segment(c, v[i], v[j], Math.max(0.65f, width * 0.34f), fade(0xFFFFFFFF, 0.72f));
                    }
                }
                if (mode == 2) { // Animated horizontal Hologram scanline ring sweeping up & down
                    double scanPhase = 0.5 + 0.5 * Math.sin(time * 2.4 + e.getId() * 0.7);
                    double sy = box.minY + (box.maxY - box.minY) * scanPhase;
                    Vec3[] ring = {
                            new Vec3(box.minX, sy, box.minZ),
                            new Vec3(box.maxX, sy, box.minZ),
                            new Vec3(box.maxX, sy, box.maxZ),
                            new Vec3(box.minX, sy, box.maxZ)
                    };
                    int sc = lerp(colBot, colTop, (float) scanPhase);
                    for (int k = 0; k < 4; k++) {
                        float[] s0 = project(ring[k]), s1 = project(ring[(k + 1) % 4]);
                        if (s0 != null && s1 != null) VisualFx.glowLine(c, s0[0], s0[1], s1[0], s1[1], Math.max(1.1f, width * 0.85f), sc, 0.92f);
                    }
                }
            }

            // Crisp eye-height frame + forward look direction vector
            if (eyeLine) {
                double ey = box.minY + e.getEyeHeight();
                Vec3[] er = {
                        new Vec3(box.minX, ey, box.minZ),
                        new Vec3(box.maxX, ey, box.minZ),
                        new Vec3(box.maxX, ey, box.maxZ),
                        new Vec3(box.minX, ey, box.maxZ)
                };
                for (int k = 0; k < 4; k++) {
                    segment(c, er[k], er[(k + 1) % 4], Math.max(0.9f, width * 0.6f), fade(0xFFFF3B5C, 0.78f));
                }
                Vec3 eyePos = renderPos.add(0, e.getEyeHeight(), 0);
                Vec3 lookTip = eyePos.add(e.getViewVector(pt).scale(0.85));
                float[] s0 = project(eyePos), s1 = project(lookTip);
                if (s0 != null && s1 != null) {
                    VisualFx.glowLine(c, s0[0], s0[1], s1[0], s1[1], Math.max(1.0f, width * 0.65f), 0xFF38BDF8, 0.90f);
                }
            }
        }
    }

    private static int custom(Module m) {
        return 0xFF000000 | (int) m.get("r").value << 16 | (int) m.get("g").value << 8 | (int) m.get("b").value;
    }

    // ==================== JUMP CIRCLE ====================
    private static void jumpCircles(Canvas c, double time) {
        var m = Modules.JUMP_CIRCLE;
        int mode = m.getInt("mode", 0);
        double radius = m.getFloat("radius", 1.8f);
        float width = m.getFloat("width", 3.5f);
        float life = 920f / m.getFloat("speed", 1f);
        boolean fill = m.getBool("fill", true);
        long now = System.currentTimeMillis();
        for (Game.Wave w : Game.waves) {
            float age = (now - w.born()) / life;
            if (age < 0 || age >= 1.45f) continue;
            switch (mode) {
                case 1 -> { // Double Pulse
                    wave(c, w.at(), age, radius, width, time, fill);
                    wave(c, w.at().add(0, 0.025, 0), (age - 0.18f) / 1.15f, radius * 0.68, width * 0.78f, time + 0.5, fill);
                    ringSparks(c, w.at(), age, radius, 8, ParticleFx.ORB, time, w.born());
                }
                case 2 -> { // Nova Star
                    if (age >= 1.05f) continue;
                    float k = Math.min(1f, age);
                    float fadeOut = (float) Math.pow(1f - k, 1.35);
                    double r = 0.25 + (radius - 0.25) * easeOutCubic(k);
                    double turn = age * 1.9 + time * 0.6;
                    if (fill) fillWorldCircle(c, w.at(), r * 0.82, fade(waveColor(0.5f, time), fadeOut * 0.16f));
                    int pts = 16; // 8-point radiant nova
                    Vec3[] star = new Vec3[pts];
                    for (int i = 0; i < pts; i++) {
                        double a = turn + i * Math.PI / 8.0;
                        double rr = i % 2 == 0 ? r * 1.08 : r * 0.48;
                        star[i] = w.at().add(Math.cos(a) * rr, 0.02, Math.sin(a) * rr);
                    }
                    for (int i = 0; i < pts; i++) {
                        int col = waveColor(i / (float) pts, time);
                        segment(c, star[i], star[(i + 1) % pts], width * 2.8f, fade(col, 0.24f * fadeOut));
                        segment(c, star[i], star[(i + 1) % pts], width * 0.9f, fade(col, 0.92f * fadeOut));
                        segment(c, star[i], star[(i + 1) % pts], Math.max(0.8f, width * 0.35f), fade(0xFFFFFFFF, 0.75f * fadeOut));
                        if (i % 2 == 0) {
                            float[] tip = project(star[i]);
                            if (tip != null) ParticleFx.draw(c, ParticleFx.STAR, tip[0], tip[1],
                                    Math.clamp(focal * 0.08f / tip[2], 2.5f, 16f) * fadeOut, (float) (age * 3 + i), fade(col, fadeOut), 0.9f);
                        }
                    }
                }
                case 3 -> { // Sakura Petal Ring
                    if (age >= 1.15f) continue;
                    float k = Math.min(1f, age / 1.15f);
                    float fadeOut = 1f - k;
                    double r = 0.25 + (radius - 0.25) * easeOutCubic(k);
                    if (fill) fillWorldCircle(c, w.at(), r * 0.92, fade(0xFFFF9BD0, fadeOut * 0.14f));
                    wave(c, w.at(), k, radius, width * 0.85f, time, false);
                    for (int i = 0; i < 14; i++) {
                        double ang = i * (Math.PI * 2 / 14.0) + k * 2.2 + (w.born() % 7);
                        double pr = r * (0.65 + (i % 3) * 0.22);
                        double py = k * (0.65 + (i % 4) * 0.22) + Math.sin(k * 6 + i) * 0.06;
                        float[] sp = project(w.at().add(Math.cos(ang) * pr, py, Math.sin(ang) * pr));
                        if (sp != null) {
                            int pc = ParticleFx.sakuraTint(i);
                            float sz = Math.clamp(focal * 0.095f / sp[2], 2.5f, 15f) * (0.5f + 0.5f * fadeOut);
                            ParticleFx.draw(c, ParticleFx.SAKURA, sp[0], sp[1], sz, (float) (k * 4 + i), fade(pc, fadeOut * 0.95f), 0.75f);
                        }
                    }
                }
                case 4 -> { // Runic Sacred Circle
                    if (age >= 1.2f) continue;
                    float k = Math.min(1f, age / 1.2f);
                    float fadeOut = (float) Math.pow(1f - k, 1.2);
                    double r = 0.3 + (radius - 0.3) * easeOutCubic(k);
                    if (fill) fillWorldCircle(c, w.at(), r, fade(waveColor(0.25f, time), fadeOut * 0.16f));
                    wave(c, w.at(), k, radius, width * 0.95f, time, false);
                    circle(c, w.at().add(0, 0.02, 0), r * 0.78, Math.max(1.0f, width * 0.55f), fade(waveColor(0.75f, time), fadeOut * 0.8f));
                    // Rotating hexagram (2 counter-oriented inscribed triangles)
                    for (int tri = 0; tri < 2; tri++) {
                        double off = (tri == 0 ? time * 0.9 + k * 1.4 : -time * 0.9 - k * 1.4) + tri * Math.PI;
                        Vec3[] v = new Vec3[3];
                        for (int i = 0; i < 3; i++) {
                            double a = off + i * Math.PI * 2 / 3.0;
                            v[i] = w.at().add(Math.cos(a) * r * 0.78, 0.025, Math.sin(a) * r * 0.78);
                        }
                        int col = waveColor(tri * 0.5f, time);
                        for (int i = 0; i < 3; i++) {
                            segment(c, v[i], v[(i + 1) % 3], width * 2.2f, fade(col, 0.22f * fadeOut));
                            segment(c, v[i], v[(i + 1) % 3], Math.max(1.0f, width * 0.65f), fade(0xFFFFFFFF, 0.72f * fadeOut));
                        }
                    }
                    // Glowing rune notches around perimeter
                    for (int i = 0; i < 12; i++) {
                        double a = i * Math.PI / 6.0 + k * 0.8;
                        Vec3 inner = w.at().add(Math.cos(a) * r * 0.82, 0.02, Math.sin(a) * r * 0.82);
                        Vec3 outer = w.at().add(Math.cos(a) * r * 0.96, 0.02, Math.sin(a) * r * 0.96);
                        segment(c, inner, outer, Math.max(1.0f, width * 0.55f), fade(waveColor(i / 12f, time), fadeOut * 0.85f));
                    }
                    ringSparks(c, w.at(), k, radius * 0.9, 6, ParticleFx.STAR, time, w.born());
                }
                default -> { // Neon Wave (upgraded)
                    if (age >= 1.05f) continue;
                    wave(c, w.at(), Math.min(1f, age), radius, width, time, fill);
                    for (int tail = 1; tail <= 3; tail++) {
                        float t = age - tail * 0.06f;
                        if (t > 0 && t < 1) {
                            double tr = 0.25 + (radius - 0.25) * easeOutCubic(t);
                            circle(c, w.at().add(0, 0.015 * tail, 0), tr, Math.max(0.8f, width * 0.55f),
                                    fade(waveColor(0.25f * tail, time), (1 - age) * (0.36f - tail * 0.07f)));
                        }
                    }
                    ringSparks(c, w.at(), age, radius, 10, ParticleFx.STAR, time, w.born());
                }
            }
        }
    }

    private static double ease(float t) { return 1 - (1 - t) * (1 - t); }
    private static double easeOutCubic(float t) { double u = 1.0 - t; return 1.0 - u * u * u; }

    private static void fillWorldCircle(Canvas c, Vec3 at, double radius, int argb) {
        if (radius <= 0.05 || ((argb >>> 24) & 0xFF) <= 1) return;
        int segs = 36;
        float[] pts = new float[segs * 2];
        int valid = 0;
        for (int i = 0; i < segs; i++) {
            double a = i * Math.PI * 2 / segs;
            float[] s = project(at.add(Math.cos(a) * radius, 0.015, Math.sin(a) * radius));
            if (s == null) return;
            pts[valid++] = s[0];
            pts[valid++] = s[1];
        }
        c.fillPoly(argb, pts);
    }

    private static void ringSparks(Canvas c, Vec3 at, float age, double radius, int count, int shape, double time, long seed) {
        if (age <= 0 || age >= 1) return;
        float fadeOut = (float) Math.pow(1f - age, 1.4);
        double r = 0.25 + (radius - 0.25) * easeOutCubic(age);
        for (int i = 0; i < count; i++) {
            double ang = i * (Math.PI * 2 / count) + (seed % 11) * 0.5 + age * 1.1;
            double y = age * (0.35 + (i % 3) * 0.22);
            float[] s = project(at.add(Math.cos(ang) * r, y, Math.sin(ang) * r));
            if (s != null) {
                int col = waveColor(i / (float) count, time);
                float sz = Math.clamp(focal * 0.065f / s[2], 1.8f, 11f) * fadeOut;
                ParticleFx.draw(c, shape, s[0], s[1], sz, (float) (age * 4 + i), fade(col, fadeOut * 0.9f), 0.85f);
            }
        }
    }

    private static void wave(Canvas c, Vec3 at, float age, double radius, float width, double time, boolean fill) {
        if (age < 0 || age >= 1) return;
        float fadeOut = (float) Math.pow(1f - age, 1.25);
        double r = 0.25 + (radius - 0.25) * easeOutCubic(age);
        if (fill) {
            fillWorldCircle(c, at, r, fade(waveColor(0.5f, time), fadeOut * 0.14f));
            fillWorldCircle(c, at, r * 0.58, fade(waveColor(0.1f, time), fadeOut * 0.10f));
        }
        int segs = 64;
        Vec3 last = at.add(r, 0.018, 0);
        for (int i = 1; i <= segs; i++) {
            double a = i * Math.PI * 2 / segs;
            Vec3 next = at.add(Math.cos(a) * r, 0.018, Math.sin(a) * r);
            int col = waveColor(i / (float) segs, time);
            segment(c, last, next, width * 3.4f, fade(col, 0.18f * fadeOut));
            segment(c, last, next, width * 1.4f, fade(col, 0.58f * fadeOut));
            segment(c, last, next, Math.max(0.8f, width * 0.55f), fade(0xFFFFFFFF, 0.82f * fadeOut));
            last = next;
        }
    }

    private static int waveColor(float t, double time) {
        var m = Modules.JUMP_CIRCLE;
        return switch (m.getInt("color", 0)) {
            case 1 -> 0xFF000000 | java.awt.Color.HSBtoRGB((float) ((time * 0.3 + t) % 1.0), 0.78f, 1f);
            case 2 -> custom(m);
            // there and back, so the gradient has no seam on a closed ring
            default -> lerp(Config.from(), Config.to(), 1 - Math.abs(t * 2 - 1));
        };
    }

    private static void hitMarker(Canvas c) {
        var m = Modules.HIT_MARKER;
        float t = (System.currentTimeMillis() - Game.lastHit) / m.get("time").value;
        if (t < 0 || t >= 1) return;
        float size = m.get("size").value;
        float out = VisualFx.easeOutCubic(t);
        float a = (float) Math.pow(1f - t, 1.25);
        int col = switch (m.get("color").index()) {
            case 1 -> 0xFFFFFFFF;
            case 2 -> Game.crit ? 0xFFFF2B45 : 0xFFFFFFFF;
            case 3 -> custom(m);
            default -> Config.to();
        };
        if (t < 0.28f) { // Crisp impact flash on contact frame
            VisualFx.impactFlash(c, cx, cy, size * (0.8f + t * 1.4f), col, (1f - t / 0.28f) * 0.75f);
        }
        if (Game.crit) { // Expanding crit shockwave ring + tiny radiant sparks
            VisualFx.glowRing(c, cx, cy, size * (0.55f + 1.85f * out), 1.4f, col, a * 0.52f);
            for (int i = 0; i < 4; i++) {
                double ang = i * Math.PI * 0.5 + out * 0.35;
                float d = size * (0.7f + 1.45f * out);
                ParticleFx.draw(c, ParticleFx.STAR, cx + (float) Math.cos(ang) * d, cy + (float) Math.sin(ang) * d,
                        Math.max(2f, size * 0.32f * a), (float) ang, fade(col, a * 0.9f), 0.9f);
            }
        }
        switch (m.get("mode").index()) {
            case 1 -> { // Optical Shockwave Ring
                float r = size * (0.45f + 1.65f * out);
                VisualFx.glowRing(c, cx, cy, r, 1.9f, col, a);
                if (t < 0.65f) VisualFx.glowRing(c, cx, cy, r * 0.62f, 1.1f, 0xFFFFFFFF, (1f - t / 0.65f) * 0.55f);
            }
            case 2 -> { // Radiant 8-point Star Flare
                c.glow(cx, cy, size * 1.6f, fade(col, a * 0.42f));
                for (int i = 0; i < 8; i++) {
                    double ang = i * Math.PI / 4 + 0.12 * out;
                    float len = size * (i % 2 == 0 ? 1.65f : 0.95f) * (0.62f + 0.62f * out);
                    VisualFx.flareTick(c, cx, cy, size * 0.14f, len, i % 2 == 0 ? 2.1f : 1.3f, ang, col, a);
                }
            }
            case 3 -> { // Rotating Optical Diamond Brackets
                float half = size * (0.55f + 0.85f * out);
                float arm = half * 0.46f;
                float rot = (float) (Math.PI / 4 + out * 0.18);
                float cs = (float) Math.cos(rot), sn = (float) Math.sin(rot);
                for (int i = 0; i < 4; i++) {
                    double ca = i * Math.PI / 2;
                    float lx = (float) (Math.cos(ca) - Math.sin(ca)) * half;
                    float ly = (float) (Math.cos(ca) + Math.sin(ca)) * half;
                    float bx = cx + lx * cs - ly * sn, by = cy + lx * sn + ly * cs;
                    float sx = (float) Math.cos(ca + Math.PI * 0.75) * arm;
                    float sy = (float) Math.sin(ca + Math.PI * 0.75) * arm;
                    float rx = cx + (lx + sx) * cs - (ly + sy) * sn, ry = cy + (lx + sx) * sn + (ly + sy) * cs;
                    VisualFx.glowLine(c, bx, by, rx, ry, 1.8f, col, a);
                }
            }
            default -> { // Classic Razor-Sharp Optical X
                float near = size * 0.36f + size * 0.56f * out;
                float far = near + size * 0.72f;
                for (int i = 0; i < 4; i++) {
                    double ang = Math.PI * 0.25 + i * Math.PI * 0.5;
                    VisualFx.flareTick(c, cx, cy, near, far, 2.0f, ang, col, a);
                }
            }
        }
    }

    private static void crosshair(Canvas c, Minecraft mc, float pt, float dt) {
        var m = Modules.CROSSHAIR;
        int mode = m.get("mode").index();
        float size = m.v(), gap = m.get("gap").value, thick = m.get("thick").value;
        boolean outline = m.get("outline").on();
        boolean dot = m.getBool("dot", true);
        boolean showCd = m.get("cooldown").on();
        int col = switch (m.get("color").index()) {
            case 1 -> 0xFFFFFFFF;
            case 2 -> custom(m);
            default -> Config.to();
        };
        float charge = mc.player.getAttackStrengthScale(pt);
        float hitAge = (System.currentTimeMillis() - Game.lastHit) / 220f;
        float hitPulse = (hitAge >= 0 && hitAge < 1) ? (1f - VisualFx.easeOutCubic(hitAge)) : 0f;
        if (hitPulse > 0f && Game.crit) col = lerp(col, 0xFFFF3652, hitPulse * 0.85f);
        else if (Game.target(mc) != null && mc.player.distanceTo(Game.target(mc)) <= 3.6) col = lerp(col, 0xFFFFFFFF, 0.28f);

        float wanted = 0;
        if (mode == 3) {
            wanted = (float) Math.min(8, mc.player.getDeltaMovement().horizontalDistance() * 22)
                    + (mc.player.onGround() ? 0 : 4) + 6 * mc.player.getAttackAnim(pt);
        }
        spread += (wanted - spread) * Math.min(1, dt * 14);
        float activeGap = gap + spread + hitPulse * 2.5f;

        c.additive(true);
        try {
            if (mode == 1) { // Glowing Circle + radial cooldown arc
                float r = size + activeGap;
                c.ring(cx, cy, r, thick * 2.8f, fade(col, 0.16f + 0.16f * hitPulse));
            } else if (mode == 2) { // Optical Bokeh Dot
                float r = Math.max(1.4f, size * 0.36f) + hitPulse * 1.1f;
                c.glow(cx, cy, r * 5.2f, fade(col, 0.45f + 0.25f * hitPulse));
            } else {
                c.glow(cx, cy, Math.max(10f, (activeGap + size) * 1.35f), fade(col, 0.10f + 0.18f * hitPulse));
            }
        } finally {
            c.additive(false);
        }

        if (mode == 1) {
            float r = size + activeGap;
            if (outline) c.ring(cx, cy, r, thick + 2.0f, 0xA8000000);
            boolean charging = showCd && charge < 1;
            c.ring(cx, cy, r, thick, charging ? fade(col, 0.28f) : col);
            if (charging) arc(c, r, charge, thick + 0.5f, col);
            if (dot) drawCenterDot(c, col, outline);
            return;
        }
        if (mode == 2) {
            float r = Math.max(1.4f, size * 0.36f) + hitPulse * 1.1f;
            if (outline) c.ring(cx, cy, r + 0.7f, 1.3f, 0xB0000000);
            c.rect(cx - r, cy - r, r * 2, r * 2, r, col);
            c.rect(cx - r * 0.45f, cy - r * 0.45f, r * 0.9f, r * 0.9f, r * 0.45f, 0xFFFFFFFF);
            if (showCd && charge < 1) arc(c, r + 5.5f, charge, 1.8f, col);
            return;
        }
        if (mode == 4) { // Sleek Tactical Brackets (left & right curved parentheses)
            float r = activeGap + size * 0.9f;
            float span = 0.65f;
            if (outline) {
                rawArc(c, r, (float) (Math.PI - span), span * 2, thick + 2f, 0xA8000000);
                rawArc(c, r, -span, span * 2, thick + 2f, 0xA8000000);
            }
            rawArc(c, r, (float) (Math.PI - span), span * 2, thick, col);
            rawArc(c, r, -span, span * 2, thick, col);
            if (dot) drawCenterDot(c, col, outline);
            if (showCd && charge < 1) arc(c, r + 4.5f, charge, 1.6f, col);
            return;
        }
        if (mode == 5) { // Hollow Optical Diamond
            float r = activeGap + size * 0.85f;
            float[] d = {cx, cy - r, cx + r, cy, cx, cy + r, cx - r, cy, cx, cy - r};
            if (outline) c.line(thick + 2.0f, 0xA8000000, d);
            c.line(thick, col, d);
            c.line(Math.max(0.6f, thick * 0.45f), 0xCCFFFFFF, d);
            if (dot) drawCenterDot(c, col, outline);
            if (showCd && charge < 1) arc(c, r + 4.5f, charge, 1.6f, col);
            return;
        }
        // Cross (0) & Dynamic (3) with optical glow tips
        float near = activeGap, far = near + size;
        for (int i = 0; i < 4; i++) {
            float dx = i == 0 ? 1 : i == 1 ? -1 : 0, dy = i == 2 ? 1 : i == 3 ? -1 : 0;
            if (outline) c.line(thick + 2.0f, 0xAA000000, cx + dx * near, cy + dy * near, cx + dx * far, cy + dy * far);
            c.line(thick, col, cx + dx * near, cy + dy * near, cx + dx * far, cy + dy * far);
            c.line(Math.max(0.5f, thick * 0.35f), 0xCCFFFFFF, cx + dx * near, cy + dy * near, cx + dx * far, cy + dy * far);
        }
        if (dot) drawCenterDot(c, col, outline);
        if (showCd && charge < 1) {
            float y = cy + activeGap + size + 6;
            c.rect(cx - 10, y, 20, 3.0f, 1.5f, 0xA8000000);
            c.gradient(cx - 9.5f, y + 0.5f, Math.max(1f, 19 * charge), 2.0f, 1.0f, Config.from(), col);
        }
    }

    private static void drawCenterDot(Canvas c, int col, boolean outline) {
        if (outline) c.rect(cx - 2.0f, cy - 2.0f, 4.0f, 4.0f, 2.0f, 0xB8000000);
        c.rect(cx - 1.15f, cy - 1.15f, 2.3f, 2.3f, 1.15f, 0xFFFFFFFF);
        c.glow(cx, cy, 4.5f, fade(col, 0.45f));
    }

    /** Clockwise from 12 o'clock. */
    private static void arc(Canvas c, float r, float part, float width, int col) {
        rawArc(c, r, (float) (-Math.PI / 2), (float) (Math.PI * 2 * part), width, col);
    }

    private static void rawArc(Canvas c, float r, float start, float sweep, float width, int col) {
        int steps = Math.max(3, (int) (Math.abs(sweep) * 14));
        float[] p = new float[(steps + 1) * 2];
        for (int i = 0; i <= steps; i++) {
            double a = start + sweep * i / steps;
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
        boolean brackets = m.getBool("brackets", true);
        boolean isCustom = m.getInt("color", 0) == 1;
        int baseA = isCustom ? custom(m) : Config.from();
        int baseB = isCustom ? lerp(baseA, 0xFFFFFFFF, 0.35f) : Config.to();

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
            colBot = VisualFx.chroma(h, 0f, 0.85f, 1f);
            colTop = VisualFx.chroma(h, 0.25f, 0.85f, 1f);
        } else if (mode == 4) { // Shader: Pulse
            float shift = (float) (0.5 + 0.5 * Math.sin(time * speed * 2.2));
            colBot = lerp(baseA, baseB, shift);
            colTop = lerp(baseB, 0xFFFFFFFF, 0.30f * pulseWave);
        } else if (mode == 5) { // Shader: Hologram
            colBot = lerp(baseA, 0xFF38F9FF, 0.45f);
            colTop = lerp(baseB, 0xFF60A5FA, 0.45f);
        }

        // Targeted face index matches bhr.getDirection()
        int hitFace = switch (bhr.getDirection()) {
            case WEST -> 0;
            case EAST -> 1;
            case DOWN -> 2;
            case UP -> 3;
            case NORTH -> 4;
            case SOUTH -> 5;
        };

        boolean[] front = {eye.x < box.minX, eye.x > box.maxX, eye.y < box.minY, eye.y > box.maxY, eye.z < box.minZ, eye.z > box.maxZ};
        int[][] faces = {{0, 2, 6, 4}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 1, 3, 2}, {4, 5, 7, 6}};

        if (mode != 0 && fill > 0.01f) {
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
                float faceBoost = f == hitFace ? 1.35f : 0.85f;
                float fa = fill * faceBoost * (mode == 4 ? (0.65f + 0.55f * pulseWave) : 1.0f);
                if (mode >= 2) {
                    int fc1 = fade(colBot, fa * 0.85f), fc2 = fade(colTop, fa * 0.65f);
                    if (f == 2) fc2 = fc1;
                    if (f == 3) fc1 = fc2;
                    c.poly(fc1, fc2, pts);
                } else {
                    int fc = fade(baseA, fa * 0.8f);
                    c.poly(fc, fc, pts);
                }
            }
        }

        // Animated Hologram scanline sweep across the targeted face
        if (mode == 5) {
            float scanT = (float) ((time * speed * 0.7) % 1.0);
            int[] idx = faces[hitFace];
            Vec3 a0 = v[idx[0]].lerp(v[idx[3]], scanT);
            Vec3 b0 = v[idx[1]].lerp(v[idx[2]], scanT);
            float[] sa = project(a0), sb = project(b0);
            if (sa != null && sb != null) VisualFx.glowLine(c, sa[0], sa[1], sb[0], sb[1], lineW * 1.1f, colBot, 0.92f);
            // Secondary subtle scan grid
            for (int r = 1; r <= 3; r++) {
                float u = r / 4f;
                segment(c, v[idx[0]].lerp(v[idx[3]], u), v[idx[1]].lerp(v[idx[2]], u), 0.9f, fade(colTop, 0.28f));
            }
        }

        // Triple-pass glowing edges
        for (int i = 0; i < 8; i++) {
            for (int bit = 1; bit <= 4; bit <<= 1) {
                if ((i & bit) != 0) continue;
                int j = i | bit;
                int edgeCol = mode >= 2
                        ? lerp(colBot, colTop, ((i & 2) != 0 && (j & 2) != 0) ? 1f : ((i & 2) != 0 || (j & 2) != 0) ? 0.5f : 0f)
                        : baseA;
                float edgeAlpha = mode == 4 ? (0.72f + 0.28f * pulseWave) : 0.96f;
                if (mode >= 2) {
                    segment(c, v[i], v[j], lineW * 3.0f, fade(edgeCol, 0.16f * edgeAlpha));
                    segment(c, v[i], v[j], lineW * 1.6f, fade(edgeCol, 0.42f * edgeAlpha));
                    segment(c, v[i], v[j], lineW * 0.85f, fade(edgeCol, edgeAlpha));
                    segment(c, v[i], v[j], Math.max(0.65f, lineW * 0.35f), fade(0xFFFFFFFF, 0.65f * edgeAlpha));
                } else {
                    segment(c, v[i], v[j], lineW * 2.1f, fade(edgeCol, 0.22f));
                    segment(c, v[i], v[j], lineW, fade(edgeCol, edgeAlpha));
                }
            }
        }

        // Razor-sharp glowing L-shaped corner brackets around every vertex
        if (brackets) {
            double arm = 0.22;
            for (int i = 0; i < 8; i++) {
                int col = ((i & 2) != 0) ? colTop : colBot;
                for (int bit = 1; bit <= 4; bit <<= 1) {
                    int j = i ^ bit;
                    Vec3 tip = v[i].lerp(v[j], arm);
                    float[] s0 = project(v[i]), s1 = project(tip);
                    if (s0 != null && s1 != null) {
                        VisualFx.glowLine(c, s0[0], s0[1], s1[0], s1[1], Math.max(1.2f, lineW * 0.95f), col, 0.92f);
                    }
                }
            }
        }
    }

    // ==================== KILL EFFECT (5 CINEMATIC MODES) ====================
    private static void killEffects(Canvas c, double time) {
        if (Game.killEvents.isEmpty()) return;
        var m = Modules.KILL_EFFECT;
        float sc = m.getFloat("scale", 105f) / 100f;
        long now = System.currentTimeMillis();
        for (Game.KillEvent ev : Game.killEvents) {
            float age = (now - ev.born()) / 1000f;
            if (age < 0 || age > 3.6f) continue;
            int col1, col2;
            switch (m.getInt("color", 0)) {
                case 1 -> {
                    float h = (float) ((time * 0.35 + ev.born() * 0.001) % 1.0);
                    col1 = 0xFF000000 | java.awt.Color.HSBtoRGB(h, 0.85f, 1f);
                    col2 = 0xFF000000 | java.awt.Color.HSBtoRGB((h + 0.22f) % 1f, 0.85f, 1f);
                }
                case 2 -> { col1 = custom(m); col2 = lerp(col1, 0xFFFFFFFF, 0.38f); }
                default -> { col1 = Config.from(); col2 = Config.to(); }
            }
            switch (ev.mode()) {
                case 1 -> killLightning(c, ev.pos(), age, sc, col1, col2, ev.born());
                case 2 -> killAscension(c, ev.pos(), age, sc, col1, col2);
                case 3 -> killFirework(c, ev.pos(), age, sc, col1, col2, ev.born());
                case 4 -> killVortex(c, ev.pos(), age, sc, col1, col2, ev.born());
                default -> killDrone(c, ev.pos(), age, sc, col1, col2, ev.born());
            }
        }
    }

    private static void drawLightPillar(Canvas c, Vec3 base, double height, double halfW, int bottomCol, int topCol) {
        float[] bl = project(base.add(-halfW, 0, 0)), br = project(base.add(halfW, 0, 0));
        float[] tl = project(base.add(-halfW, height, 0)), tr = project(base.add(halfW, height, 0));
        if (bl != null && br != null && tl != null && tr != null) {
            c.gradQuad(bottomCol, topCol, bl[0], bl[1], br[0], br[1], tr[0], tr[1], tl[0], tl[1]);
        }
        float[] bl2 = project(base.add(0, 0, -halfW)), br2 = project(base.add(0, 0, halfW));
        float[] tl2 = project(base.add(0, height, -halfW)), tr2 = project(base.add(0, height, halfW));
        if (bl2 != null && br2 != null && tl2 != null && tr2 != null) {
            c.gradQuad(bottomCol, topCol, bl2[0], bl2[1], br2[0], br2[1], tr2[0], tr2[1], tl2[0], tl2[1]);
        }
    }

    private static void killDrone(Canvas c, Vec3 target, float age, float sc, int col1, int col2, long seed) {
        double angle = (seed % 360) * Math.PI / 180.0;
        Vec3 start = target.add(Math.cos(angle) * 6.8 * sc, 9.8 * sc, Math.sin(angle) * 6.8 * sc);
        Vec3 ctrl = target.add(Math.cos(angle) * 2.0 * sc, 7.6 * sc, Math.sin(angle) * 2.0 * sc);
        float diveDur = 1.08f;

        if (age < diveDur) {
            float t = Math.clamp(age / diveDur, 0f, 1f);
            float e = t * t * (0.35f + 0.65f * t);
            Vec3 pos = quadBezier(start, ctrl, target.add(0, 0.25, 0), e);
            // Smooth glowing jet trail
            for (int i = 1; i <= 18; i++) {
                float tp = Math.max(0f, e - i * 0.028f);
                float tq = Math.max(0f, e - (i - 1) * 0.028f);
                float k = 1f - i / 19f;
                Vec3 p0 = quadBezier(start, ctrl, target.add(0, 0.25, 0), tp);
                Vec3 p1 = quadBezier(start, ctrl, target.add(0, 0.25, 0), tq);
                neon(c, 0.065 * sc * k, lerp(col2, 0xFFFF6A1A, k), 0.78f * k, p0, p1);
            }

            Vec3 ahead = quadBezier(start, ctrl, target.add(0, 0.25, 0), Math.min(1f, e + 0.04f));
            Vec3 dir = ahead.subtract(pos).normalize();
            Vec3 side = new Vec3(-dir.z, 0, dir.x);
            side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
            Vec3 upVec = side.cross(dir).normalize();

            // Red targeting laser cone onto ground
            segment(c, pos, target.add(0, 0.05, 0), 1.4f, fade(0xFFFF2436, 0.28f + 0.45f * t));
            double lockR = (1.65 - 0.95 * t) * sc;
            fillWorldCircle(c, target, lockR, fade(0xFFFF1E2E, 0.08f + 0.14f * t));
            circle(c, target.add(0, 0.04, 0), lockR, 2.2f, fade(0xFFFF2436, 0.45f + 0.5f * t));
            for (int i = 0; i < 4; i++) {
                double a = i * Math.PI / 2 + age * 2.5;
                segment(c, target.add(Math.cos(a) * lockR * 0.7, 0.045, Math.sin(a) * lockR * 0.7),
                        target.add(Math.cos(a) * lockR * 1.15, 0.045, Math.sin(a) * lockR * 1.15), 2.0f, fade(0xFFFF4D5A, 0.7f * t));
            }

            // Sleek quadcopter body + blurred spinning rotor discs
            double armLen = 0.65 * sc;
            for (int i = 0; i < 4; i++) {
                double a = Math.PI / 4 + i * Math.PI / 2;
                Vec3 tip = pos.add(dir.scale(Math.cos(a) * armLen)).add(side.scale(Math.sin(a) * armLen));
                neon(c, 0.05 * sc, col1, 0.85f, pos, tip);
                float[] tp = project(tip.add(upVec.scale(0.04 * sc)));
                if (tp != null) {
                    float discR = Math.clamp(focal * 0.30f * sc / tp[2], 6f, 44f);
                    c.fillDisc(tp[0], tp[1], discR, discR * 0.38f, (float) (age * 20), fade(col2, 0.42f), col2 & 0x00FFFFFF);
                    c.ring(tp[0], tp[1], discR * 0.92f, 1.2f, fade(0xFFEAF2FF, 0.45f));
                }
                orb(c, tip, 0.05 * sc, 0xFFFFFFFF, 0.9f);
            }
            orb(c, pos, 0.16 * sc, col1, 0.9f);
            boolean ledOn = ((int) (age * 18)) % 2 == 0;
            Vec3 nose = pos.add(dir.scale(0.24 * sc)).add(upVec.scale(0.06 * sc));
            orb(c, nose, 0.095 * sc, ledOn ? 0xFFFF1E2E : 0xFF6B0F1A, ledOn ? 1.0f : 0.45f);
        } else {
            // Multi-stage fiery-neon detonation
            float exp = Math.clamp((age - diveDur) / 1.55f, 0f, 1f);
            float inv = (float) Math.pow(1f - exp, 1.2);
            Vec3 boom = target.add(0, 0.35, 0);
            float[] center = project(boom);
            if (center != null && exp < 0.7f) {
                float fk = 1f - exp / 0.7f;
                float fr = Math.clamp(focal * (3.1f * sc * (0.35f + exp)) / center[2], 18f, 260f);
                c.glow(center[0], center[1], fr * 1.5f, fade(0xFFFF4500, 0.65f * fk * fk));
                c.glow(center[0], center[1], fr * 0.95f, fade(0xFFFFA530, 0.78f * fk));
                c.glow(center[0], center[1], fr * 0.50f, fade(0xFFFFFFFF, 0.98f * fk * fk));
            }
            // Radiant shock column + dual ground shockwaves
            drawLightPillar(c, target, 4.8 * sc * (0.4 + exp * 0.6), 0.85 * sc * (0.5 + exp),
                    fade(0xFFFF7A20, 0.42f * inv * inv), 0x00FF7A20);
            double r1 = (0.35 + easeOutCubic(exp) * 4.4) * sc;
            fillWorldCircle(c, target, r1, fade(0xFFFF5A1A, 0.22f * inv));
            circle(c, target.add(0, 0.05, 0), r1, 4.8f * inv + 1.0f, fade(0xFFFF7A1A, 0.92f * inv));
            circle(c, target.add(0, 0.09, 0), r1 * 0.72, 3.2f * inv + 0.8f, fade(col2, 0.9f * inv));

            // Velocity-stretched glowing sparks & rising embers
            java.util.Random rnd = new java.util.Random(seed * 31L + 7);
            for (int i = 0; i < 34; i++) {
                double a = rnd.nextDouble() * Math.PI * 2;
                double spd = (1.8 + rnd.nextDouble() * 4.8) * sc;
                double vy = (2.8 + rnd.nextDouble() * 5.2) * sc;
                double px = target.x + Math.cos(a) * spd * exp * 1.25;
                double py = Math.max(target.y + 0.06, target.y + 0.28 + vy * exp - 5.0 * exp * exp);
                double pz = target.z + Math.sin(a) * spd * exp * 1.25;
                float tPrev = Math.max(0f, exp - 0.07f);
                double qx = target.x + Math.cos(a) * spd * tPrev * 1.25;
                double qy = Math.max(target.y + 0.06, target.y + 0.28 + vy * tPrev - 5.0 * tPrev * tPrev);
                double qz = target.z + Math.sin(a) * spd * tPrev * 1.25;
                float[] s = project(new Vec3(px, py, pz));
                float[] t0 = project(new Vec3(qx, qy, qz));
                int sparkCol = i % 3 == 0 ? 0xFFFFB038 : (i % 2 == 0 ? col1 : col2);
                if (s != null && t0 != null && i < 20) {
                    ParticleFx.streak(c, t0[0], t0[1], s[0], s[1], Math.max(1.2f, 3.4f * inv), fade(sparkCol, inv), 0.9f);
                } else if (s != null) {
                    float sz = Math.clamp(focal * 0.095f * sc / s[2], 2.2f, 18f) * inv;
                    ParticleFx.draw(c, i % 2 == 0 ? ParticleFx.STAR : ParticleFx.ORB, s[0], s[1], sz, age * 4 + i, fade(sparkCol, inv), 0.95f);
                }
            }
        }
    }

    private static Vec3 quadBezier(Vec3 p0, Vec3 p1, Vec3 p2, float t) {
        double u = 1.0 - t;
        return p0.scale(u * u).add(p1.scale(2 * u * t)).add(p2.scale(t * t));
    }

    private static void killLightning(Canvas c, Vec3 target, float age, float sc, int col1, int col2, long seed) {
        if (age > 1.15f) return;
        float inv = (float) Math.pow(1f - age / 1.15f, 1.3);
        // Bright sky light pillar flash
        drawLightPillar(c, target, 14.0 * sc, 0.95 * sc * inv, fade(col1, 0.42f * inv * inv), col2 & 0x00FFFFFF);

        java.util.Random rnd = new java.util.Random(((long) (age * 16) * 1337L) ^ seed);
        int segs = 13;
        Vec3 last = target.add(0, 15.0 * sc, 0);
        for (int i = 1; i <= segs; i++) {
            float t = (float) i / segs;
            double j = (i == segs) ? 0 : 0.62 * sc;
            Vec3 next = target.add((rnd.nextDouble() - 0.5) * j * 2, (15.0 * (1f - t)) * sc, (rnd.nextDouble() - 0.5) * j * 2);
            neon(c, 0.12 * sc * inv, lerp(col1, col2, t), inv, last, next);
            segment(c, last, next, Math.max(1.4f, 3.6f * inv), fade(0xFFFFFFFF, inv));
            // Forked secondary lightning branches
            if (i >= 3 && i <= 9 && i % 2 == 1) {
                Vec3 bp = next;
                double ang = rnd.nextDouble() * Math.PI * 2;
                for (int b = 0; b < 3; b++) {
                    Vec3 bn = bp.add(Math.cos(ang) * 0.85 * sc + (rnd.nextDouble() - 0.5) * 0.3,
                            -(0.9 + rnd.nextDouble() * 0.6) * sc,
                            Math.sin(ang) * 0.85 * sc + (rnd.nextDouble() - 0.5) * 0.3);
                    neon(c, 0.055 * sc * inv, col2, inv * 0.72f, bp, bn);
                    segment(c, bp, bn, Math.max(0.8f, 1.5f * inv), fade(0xFFFFFFFF, inv * 0.65f));
                    bp = bn;
                }
            }
            last = next;
        }
        // Impact bloom + scorch shockwave + electric sparks
        float[] hitPt = project(target.add(0, 0.25, 0));
        if (hitPt != null) {
            float fr = Math.clamp(focal * 1.9f * sc / hitPt[2], 14f, 180f) * inv;
            c.glow(hitPt[0], hitPt[1], fr * 1.3f, fade(col1, 0.65f * inv));
            c.glow(hitPt[0], hitPt[1], fr * 0.55f, fade(0xFFFFFFFF, 0.95f * inv));
        }
        double ringR = (0.28 + easeOutCubic(1f - inv) * 3.4) * sc;
        fillWorldCircle(c, target, ringR * 0.85, fade(col1, 0.16f * inv));
        circle(c, target.add(0, 0.05, 0), ringR, 4.0f * inv + 0.8f, fade(col2, inv));
        for (int i = 0; i < 16; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            double d = (0.5 + (1f - inv) * 2.8) * sc * (0.5 + rnd.nextDouble() * 0.8);
            double py = target.y + 0.12 + Math.sin(rnd.nextDouble() * Math.PI) * 1.8 * sc * inv;
            float[] sp = project(new Vec3(target.x + Math.cos(a) * d, py, target.z + Math.sin(a) * d));
            if (sp != null) ParticleFx.draw(c, ParticleFx.STAR, sp[0], sp[1],
                    Math.clamp(focal * 0.08f * sc / sp[2], 2f, 13f) * inv, age * 8 + i, fade(col2, inv), 0.95f);
        }
    }

    private static void killAscension(Canvas c, Vec3 target, float age, float sc, int col1, int col2) {
        if (age > 2.4f) return;
        float t = age / 2.4f;
        float inv = (float) Math.pow(1f - t, 1.1);
        float enter = Math.min(1f, t * 5f);
        // Radiant ascending light column
        drawLightPillar(c, target, 10.5 * sc * enter, (0.58 + 0.25 * (1f - t)) * sc,
                fade(col1, 0.36f * inv), col2 & 0x00FFFFFF);
        fillWorldCircle(c, target, (1.1 + t * 1.8) * sc, fade(col1, 0.18f * inv));

        // 3 ascending halo rings pulsing upward
        for (int i = 0; i < 3; i++) {
            float rt = (t * 1.45f - i * 0.24f);
            if (rt <= 0 || rt >= 1) continue;
            float rf = (float) Math.pow(1f - rt, 1.3);
            double ry = target.y + 0.15 + rt * 7.8 * sc;
            double rr = (0.55 + easeOutCubic(rt) * 1.1) * sc;
            circle(c, new Vec3(target.x, ry, target.z), rr, 3.0f * rf + 0.8f, fade(lerp(col1, col2, i / 2f), rf));
        }

        // Spiraling star ribbon + glowing soul orb
        double y = target.y + 0.4 + Math.pow(t, 1.2) * 8.8 * sc;
        Vec3 soul = new Vec3(target.x + Math.sin(age * 4.5) * 0.32 * sc, y, target.z + Math.cos(age * 4.5) * 0.32 * sc);
        for (int i = 1; i <= 22; i++) {
            float pt = Math.max(0f, t - i * 0.017f);
            float k = 1f - i / 23f;
            double ty = target.y + 0.4 + Math.pow(pt, 1.2) * 8.8 * sc;
            Vec3 tr = new Vec3(target.x + Math.sin((pt * 2.4) * 4.5) * 0.32 * sc, ty, target.z + Math.cos((pt * 2.4) * 4.5) * 0.32 * sc);
            float[] sp = project(tr);
            if (sp != null) ParticleFx.draw(c, i % 3 == 0 ? ParticleFx.STAR : ParticleFx.ORB, sp[0], sp[1],
                    Math.clamp(focal * 0.11f * sc * k / sp[2], 2f, 16f), age * 3 + i, fade(lerp(col1, col2, k), k * inv), 0.9f);
        }
        float[] spSoul = project(soul);
        if (spSoul != null) ParticleFx.draw(c, ParticleFx.ORB, spSoul[0], spSoul[1],
                Math.clamp(focal * 0.24f * sc / spSoul[2], 5f, 34f) * (0.6f + 0.4f * inv), age * 2, fade(0xFFFFFFFF, inv), 1.2f);
    }

    private static void killFirework(Canvas c, Vec3 target, float age, float sc, int col1, int col2, long seed) {
        float launch = 0.52f;
        Vec3 burst = target.add(0, 4.4 * sc, 0);
        if (age < launch) {
            float t = age / launch;
            Vec3 rocket = target.lerp(burst, easeOutCubic(t));
            Vec3 prev = target.lerp(burst, easeOutCubic(Math.max(0f, t - 0.16f)));
            float[] s0 = project(prev), s1 = project(rocket);
            if (s0 != null && s1 != null) ParticleFx.streak(c, s0[0], s0[1], s1[0], s1[1], 3.2f, fade(col1, 0.95f), 1.0f);
            orb(c, rocket, 0.14 * sc, 0xFFFFFFFF, 1f);
        } else {
            float exp = Math.clamp((age - launch) / 2.0f, 0f, 1f);
            float inv = (float) Math.pow(1f - exp, 1.25);
            float[] bc = project(burst);
            if (bc != null && exp < 0.35f) {
                float fk = 1f - exp / 0.35f;
                float fr = Math.clamp(focal * 2.1f * sc / bc[2], 16f, 220f);
                c.glow(bc[0], bc[1], fr, fade(col1, 0.65f * fk));
                c.glow(bc[0], bc[1], fr * 0.45f, fade(0xFFFFFFFF, 0.95f * fk));
            }
            java.util.Random rnd = new java.util.Random(seed * 97L + 3);
            for (int i = 0; i < 42; i++) {
                double th = rnd.nextDouble() * Math.PI * 2;
                double ph = Math.acos(2 * rnd.nextDouble() - 1);
                double spd = (2.2 + rnd.nextDouble() * 3.4) * sc;
                double vx = Math.sin(ph) * Math.cos(th) * spd;
                double vy = Math.cos(ph) * spd;
                double vz = Math.sin(ph) * Math.sin(th) * spd;
                double ePrev = Math.max(0.0, exp - 0.08);
                Vec3 p = burst.add(vx * exp, vy * exp - 2.4 * exp * exp, vz * exp);
                Vec3 q = burst.add(vx * ePrev, vy * ePrev - 2.4 * ePrev * ePrev, vz * ePrev);
                float[] s = project(p), t0 = project(q);
                int col = i % 3 == 0 ? 0xFFFFE59A : (i % 2 == 0 ? col1 : col2);
                float twinkle = exp > 0.55f ? (float) (0.55 + 0.45 * Math.sin(age * 22 + i * 3.7)) : 1f;
                if (s != null && t0 != null) {
                    ParticleFx.streak(c, t0[0], t0[1], s[0], s[1], Math.max(1.0f, 2.5f * inv), fade(col, inv * twinkle), 0.8f);
                    float sz = Math.clamp(focal * 0.075f * sc / s[2], 1.8f, 13f) * inv * twinkle;
                    ParticleFx.draw(c, i % 4 == 0 ? ParticleFx.STAR : ParticleFx.ORB, s[0], s[1], sz, age * 4 + i, fade(col, inv * twinkle), 0.85f);
                }
            }
        }
    }

    private static void killVortex(Canvas c, Vec3 target, float age, float sc, int col1, int col2, long seed) {
        if (age > 2.2f) return;
        float t = age / 2.2f;
        Vec3 center = target.add(0, 1.05 * sc, 0);
        if (t < 0.65f) {
            float p = t / 0.65f;
            float alpha = Math.min(1f, p * 2.5f);
            double coreR = (0.28 + 0.48 * p) * sc;
            float[] sc0 = project(center);
            if (sc0 != null) {
                float cr = Math.clamp(focal * (float) coreR / sc0[2], 8f, 110f);
                c.glow(sc0[0], sc0[1], cr * 1.9f, fade(col2, 0.55f * alpha));
                c.fillDisc(sc0[0], sc0[1], cr * 0.72f, cr * 0.72f, 0, fade(0xFFFFFFFF, 0.92f * alpha), col1 & 0x00FFFFFF);
                c.ring(sc0[0], sc0[1], cr * 1.25f, 2.4f, fade(col1, 0.85f * alpha));
            }
            // Swirling inward stars
            java.util.Random rnd = new java.util.Random(seed * 53L + 11);
            for (int i = 0; i < 28; i++) {
                double a0 = rnd.nextDouble() * Math.PI * 2 + p * (4.5 + (i % 3));
                double dist = (2.8 * (1f - p * 0.88f) + 0.2) * sc;
                double yOff = (rnd.nextDouble() - 0.5) * 2.2 * sc * (1f - p * 0.75f);
                Vec3 pt = center.add(Math.cos(a0) * dist, yOff, Math.sin(a0) * dist);
                float[] sp = project(pt);
                if (sp != null) {
                    int col = i % 2 == 0 ? col1 : col2;
                    ParticleFx.draw(c, i % 3 == 0 ? ParticleFx.CRYSTAL : ParticleFx.STAR, sp[0], sp[1],
                            Math.clamp(focal * 0.085f * sc / sp[2], 2f, 14f) * alpha, (float) (a0 * 2), fade(col, alpha), 0.9f);
                }
            }
            fillWorldCircle(c, target, (1.8 * (1f - p * 0.5)) * sc, fade(col2, 0.14f * alpha));
        } else {
            // Clean shockwave release burst
            float e = (t - 0.65f) / 0.35f;
            float inv = (float) Math.pow(1f - e, 1.3);
            double r = (0.35 + easeOutCubic(e) * 4.2) * sc;
            fillWorldCircle(c, target, r, fade(col1, 0.20f * inv));
            circle(c, target.add(0, 0.06, 0), r, 4.5f * inv + 0.8f, fade(col2, inv));
            circle(c, center, r * 0.65, 3.0f * inv + 0.6f, fade(0xFFFFFFFF, inv * 0.8f));
            java.util.Random rnd = new java.util.Random(seed * 71L + 5);
            for (int i = 0; i < 24; i++) {
                double th = rnd.nextDouble() * Math.PI * 2;
                double yOff = (rnd.nextDouble() - 0.5) * 1.8 * sc;
                Vec3 pt = center.add(Math.cos(th) * r * 0.95, yOff * (0.4 + e), Math.sin(th) * r * 0.95);
                float[] sp = project(pt);
                if (sp != null) ParticleFx.draw(c, ParticleFx.ORB, sp[0], sp[1],
                        Math.clamp(focal * 0.095f * sc / sp[2], 2.2f, 16f) * inv, age * 5 + i, fade(i % 2 == 0 ? col1 : col2, inv), 1.0f);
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

            // Additive bokeh firefly glow + bright white core
            float r = Math.clamp(focal * 0.072f * sizeScale / s[2], 2.4f, 19f);
            ParticleFx.draw(c, ParticleFx.ORB, s[0], s[1], r, (float) (time + f.phase), fade(col, a), 1.05f);
        }
    }

    private static void damagePops(Canvas c, Minecraft mc, double time) {
        if (DamagePop.pops.isEmpty()) return;
        var m = Modules.DAMAGE_POP;
        int style = m.getInt("style", 0);
        int colMode = m.getInt("color", 1);
        float scale = m.getFloat("scale", 100f) / 100f;
        boolean showCritTag = m.getBool("crits", true);
        int customCol = custom(m);
        long now = System.currentTimeMillis();

        for (DamagePop.Pop pop : DamagePop.pops) {
            float ageSec = (now - pop.born()) / 1000f;
            float t = Math.clamp((now - pop.born()) / (float) pop.lifeMs(), 0f, 1f);
            if (t >= 1f) continue;

            Vec3 p = pop.pos().add(
                    pop.vel().x * ageSec,
                    pop.vel().y * ageSec - 0.95 * ageSec * ageSec,
                    pop.vel().z * ageSec
            );
            if (!visible(mc, p)) continue;
            float[] s = project(p);
            if (s == null) continue;

            float popIn = VisualFx.easeOutBack(Math.min(1f, t * 4.5f));
            float fadeOut = t < 0.65f ? 1f : (1f - (t - 0.65f) / 0.35f);
            float alpha = Math.clamp(fadeOut * fadeOut * 1.15f, 0f, 1f);
            float fontSize = Math.clamp(focal * 0.046f * scale / Math.max(1.2f, s[2]), 10.5f, 24f * scale)
                    * (pop.crit() ? 1.18f : 1f) * Math.max(0.25f, popIn);

            int col = switch (colMode) {
                case 0 -> pop.crit() ? VisualFx.lerp(Config.to(), 0xFFFFE066, 0.45f) : Config.accent();
                case 2 -> pop.crit() ? VisualFx.lerp(customCol, 0xFFFFE066, 0.4f) : customCol;
                default -> pop.crit() ? 0xFFFFC840 : 0xFFFF6B7A; // crisp PvP damage palette
            };

            String txt = pop.text();
            float tw = c.textWidth(txt, fontSize, true);
            float tx = s[0] - tw * 0.5f;
            float ty = s[1];

            if (pop.crit() && style != 2) {
                c.additive(true);
                ParticleFx.draw(c, ParticleFx.STAR, s[0], ty, fontSize * 1.05f, (float) (time * 3 + pop.seed()), fade(col, alpha * 0.38f), 0.7f);
                c.additive(false);
            }
            if (style == 0) { // Neon glow
                c.glowText(txt, tx, ty, fontSize, true, fade(0xFFFFFFFF, alpha), fade(col, alpha * 0.92f), pop.crit() ? 7f : 5f);
                c.text(txt, tx, ty, fontSize, true, fade(VisualFx.lerp(col, 0xFFFFFFFF, 0.35f), alpha));
            } else if (style == 1) { // Clean crisp shadow
                c.text(txt, tx + 1f, ty + 1f, fontSize, true, fade(0xFF000000, alpha * 0.7f));
                c.text(txt, tx, ty, fontSize, true, fade(col, alpha));
            } else { // Retro outline
                c.text(txt, tx - 1f, ty, fontSize, true, fade(0xFF000000, alpha * 0.85f));
                c.text(txt, tx + 1f, ty, fontSize, true, fade(0xFF000000, alpha * 0.85f));
                c.text(txt, tx, ty - 1f, fontSize, true, fade(0xFF000000, alpha * 0.85f));
                c.text(txt, tx, ty + 1f, fontSize, true, fade(0xFF000000, alpha * 0.85f));
                c.text(txt, tx, ty, fontSize, true, fade(col, alpha));
            }
            if (pop.crit() && showCritTag) {
                float cs = Math.max(7.5f, fontSize * 0.44f);
                String tag = "CRIT!";
                float cw = c.textWidth(tag, cs, true);
                c.glowText(tag, s[0] - cw * 0.5f, ty - fontSize * 0.72f, cs, true, fade(0xFFFFE57F, alpha), fade(0xFFFF7A00, alpha * 0.8f), 4f);
            }
        }
    }

    private static int crystalColor(int cMode, int seed, double time, int customCol) {
        return switch (cMode) {
            case 1 -> 0xFF000000 | java.awt.Color.HSBtoRGB((float) ((time * 0.28 + seed * 0.06) % 1.0), 0.78f, 1f);
            case 2 -> lerp(customCol, 0xFFFFFFFF, (float) (0.08 + 0.14 * Math.sin(seed * 1.9 + time * 1.4)));
            default -> lerp(Config.from(), Config.to(), (float) (0.5 + 0.5 * Math.sin(seed * 1.7 + time * 0.9)));
        };
    }

    private static void crystalEffects(Canvas c, double time) {
        var m = Modules.CRYSTAL_EFFECT;
        float life = Math.max(250f, m.getFloat("duration", 950f));
        float size = m.getFloat("size", 100f) / 100f;
        int count = m.getInt("particles", 28);
        float glow = m.getFloat("glow", 100f) / 100f;
        int cMode = m.getInt("color", 0);
        int custom = custom(m);
        long now = System.currentTimeMillis();

        for (var b : CrystalFx.bursts) {
            float age = (now - b.born()) / life;
            if (age < 0 || age >= 1f) continue;
            float ease = VisualFx.easeOutCubic(age);
            float easeSlow = VisualFx.easeOutQuart(age);
            float alpha = (float) Math.pow(1f - age, 1.38);
            int seed = (int) (b.seed() & 31);
            int col1 = crystalColor(cMode, seed, time, custom);
            int col2 = cMode == 2 ? lerp(custom, 0xFFFFFFFF, 0.35f) : crystalColor(cMode, seed + 6, time + 0.35, custom);

            // Soft expanding ground flash + dual layered neon shockwaves
            double r1 = (0.45 + ease * b.radius() * 1.45) * size;
            double r2 = (0.25 + easeSlow * b.radius() * 1.02) * size;
            Vec3 ground = b.pos().add(0, 0.06, 0);
            fillWorldCircle(c, ground, r1 * 0.92, fade(col1, alpha * 0.16f * Math.min(1.2f, glow)));

            float w1 = Math.max(1.2f, 4.4f * alpha * size);
            circle(c, ground, r1, w1 * 2.5f, fade(col1, alpha * 0.24f * glow));
            circle(c, ground, r1, w1, fade(col1, alpha * 0.92f * glow));
            circle(c, ground, r1, Math.max(0.7f, w1 * 0.35f), fade(0xFFFFFFFF, alpha * 0.78f));

            float w2 = Math.max(0.9f, 2.6f * alpha * size);
            circle(c, ground.add(0, 0.10 + ease * 0.22, 0), r2, w2 * 2.2f, fade(col2, alpha * 0.22f * glow));
            circle(c, ground.add(0, 0.10 + ease * 0.22, 0), r2, w2, fade(col2, alpha * 0.80f * glow));

            // Tilted 3D plasma shock ring for volumetric depth
            double tilt = ((b.seed() % 7) - 3) * 0.18 + 0.36;
            double yaw = (b.seed() & 255) * 0.025 + age * 0.55;
            double ct = Math.cos(tilt), st = Math.sin(tilt), cy = Math.cos(yaw), sy = Math.sin(yaw);
            double rTilt = (0.35 + ease * b.radius() * 1.15) * size;
            Vec3 prevRing = null;
            for (int k = 0; k <= 32; k++) {
                double a = k * (Math.PI * 2.0 / 32.0);
                double x = Math.cos(a) * rTilt, z = Math.sin(a) * rTilt;
                double y = z * st, zt = z * ct;
                Vec3 pt = b.pos().add(x * cy - zt * sy, y + 0.35, x * sy + zt * cy);
                if (prevRing != null) {
                    segment(c, prevRing, pt, Math.max(0.9f, 2.2f * alpha), fade(lerp(col1, col2, k / 32f), alpha * 0.62f * glow));
                }
                prevRing = pt;
            }

            // Centered additive optical burst flash (properly scaled in screen pixels)
            float[] cScr = project(b.pos().add(0, 0.35, 0));
            if (cScr != null) {
                float flashEnv = (float) Math.pow(1f - age, 2.4);
                float flashR = Math.clamp(focal * (0.95f + ease * 1.35f) * size / cScr[2], 14f, 190f);
                c.glow(cScr[0], cScr[1], flashR * 1.45f, fade(col1, 0.42f * flashEnv * glow));
                c.glow(cScr[0], cScr[1], flashR * 0.72f, fade(0xFFFFFFFF, 0.68f * flashEnv));
            }
            drawLightPillar(c, b.pos().add(0, -0.45, 0), (3.4 + ease * 6.8) * size, 0.52 * size * (1f - age * 0.65f),
                    fade(col1, alpha * 0.46f * glow), fade(col2, 0f));

            // 3D bursting glowing crystal shards & comet sparks with velocity streaks
            for (int i = 0; i < count; i++) {
                double ang = b.seed() * 0.001 + i * (Math.PI * 2.0 / count) * 1.618;
                double elev = Math.sin(i * 2.31 + b.seed()) * 0.72 + 0.14;
                double speed = (2.4 + (i % 5) * 0.92) * size;
                double dist = speed * ease;
                double ePrev = Math.max(0.0, ease - 0.11);
                double dPrev = speed * ePrev;
                Vec3 p = b.pos().add(
                        Math.cos(ang) * Math.cos(elev) * dist,
                        Math.sin(elev) * dist + ease * 0.85 - age * age * 1.65,
                        Math.sin(ang) * Math.cos(elev) * dist
                );
                Vec3 q = b.pos().add(
                        Math.cos(ang) * Math.cos(elev) * dPrev,
                        Math.sin(elev) * dPrev + ePrev * 0.85 - age * age * 1.45,
                        Math.sin(ang) * Math.cos(elev) * dPrev
                );
                float[] s = project(p);
                if (s == null) continue;
                float twinkle = (float) (0.76 + 0.24 * Math.sin(time * 18.0 + i * 2.7));
                float sz = (float) Math.clamp(focal * 0.088f * size / Math.max(1.0f, s[2]), 2.2f, 18f) * alpha * twinkle;
                int tint = (i % 2 == 0) ? col1 : col2;
                float[] tp = project(q);
                if (tp != null) {
                    ParticleFx.streak(c, tp[0], tp[1], s[0], s[1], Math.max(1.0f, sz * 0.30f), fade(tint, alpha * 0.92f), glow);
                }
                int shape = (i % 3 == 0) ? ParticleFx.CRYSTAL : (i % 3 == 1 ? ParticleFx.STAR : ParticleFx.ORB);
                ParticleFx.draw(c, shape, s[0], s[1], sz, (float) (time * 3.2 + i), fade(lerp(tint, 0xFFFFFFFF, 0.25f), alpha * twinkle), glow);
            }
        }
    }

    private static void totemWorldEffects(Canvas c, Minecraft mc, float pt, double time) {
        var m = Modules.TOTEM_EFFECTS;
        int count = m.getInt("particles", 34);
        float size = m.getFloat("size", 100f) / 100f;
        long now = System.currentTimeMillis();

        for (var pop : TotemFx.pops) {
            float age = (now - pop.born()) / 1550f;
            if (age < 0 || age >= 1f) continue;
            float ease = VisualFx.easeOutCubic(age);
            float alpha = (float) Math.pow(1f - age, 1.42);
            int col1 = TotemFx.color(0f);
            int col2 = TotemFx.color(1f);

            // Follow the live player entity so particles stay wrapped around them while moving
            Vec3 center = pop.pos();
            if (mc.level != null) {
                Entity live = mc.level.getEntity(pop.entityId());
                if (live != null && live.isAlive()) {
                    center = live.getPosition(pt).add(0, live.getBbHeight() * 0.52, 0);
                }
            }

            // Double counter-rotating expanding 3D energy halos
            double r1 = (0.38 + ease * 2.25) * size;
            double r2 = (0.28 + ease * 1.60) * size;
            float wRing = Math.max(1.0f, 3.2f * alpha * size);
            circle(c, center.add(0, -0.55 + ease * 0.95, 0), r1, wRing * 2.2f, fade(col1, alpha * 0.22f));
            circle(c, center.add(0, -0.55 + ease * 0.95, 0), r1, wRing, fade(col1, alpha * 0.92f));
            circle(c, center.add(0, 0.35 - ease * 0.35, 0), r2, Math.max(0.8f, wRing * 0.72f), fade(col2, alpha * 0.78f));

            drawLightPillar(c, center.add(0, -1.0, 0), 4.4 * size * (0.45 + ease * 0.65), 0.42 * size * alpha,
                    fade(col1, alpha * 0.40f), fade(col2, 0f));

            // Swirling luminous 3D particles & comet streaks surrounding the entity
            for (int i = 0; i < count; i++) {
                double frac = i / (double) Math.max(1, count);
                double ang = frac * Math.PI * 2.0 + time * 2.1 + age * 2.6 + pop.seed() * 0.001;
                double rad = (0.36 + ease * (1.05 + (i % 4) * 0.42)) * size;
                double yy = (frac - 0.38) * 2.1 + ease * 1.65 - age * age * 0.85;
                double angPrev = ang - 0.14;
                double radPrev = Math.max(0.2, rad - 0.09 * size);
                Vec3 p = center.add(Math.cos(ang) * rad, yy, Math.sin(ang) * rad);
                Vec3 q = center.add(Math.cos(angPrev) * radPrev, yy - 0.08, Math.sin(angPrev) * radPrev);
                float[] s = project(p);
                if (s == null) continue;
                float twinkle = (float) (0.72 + 0.28 * Math.sin(time * 14.0 + i * 2.1));
                float sz = (float) Math.clamp(focal * 0.075f * size / Math.max(1.0f, s[2]), 2.0f, 15f) * alpha * twinkle;
                int tint = i % 2 == 0 ? col1 : col2;
                float[] tp = project(q);
                if (tp != null && i % 3 == 0) {
                    ParticleFx.streak(c, tp[0], tp[1], s[0], s[1], Math.max(0.9f, sz * 0.26f), fade(tint, alpha * 0.85f), 0.9f);
                }
                int shape = switch (i % 3) {
                    case 0 -> ParticleFx.STAR;
                    case 1 -> ParticleFx.ORB;
                    default -> ParticleFx.CRYSTAL;
                };
                ParticleFx.draw(c, shape, s[0], s[1], sz, (float) (time * 2.6 + i),
                        fade(lerp(tint, 0xFFFFFFFF, 0.25f), alpha * twinkle), 1.0f);
            }
        }
    }
}
