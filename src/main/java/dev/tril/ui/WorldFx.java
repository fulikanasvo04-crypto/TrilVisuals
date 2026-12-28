package dev.tril.ui;

import dev.tril.config.Config;
import dev.tril.game.CrystalFx;
import dev.tril.game.DamagePop;
import dev.tril.game.Game;
import dev.tril.game.Optimizer;
import dev.tril.game.TotemFx;
import dev.tril.modules.Module;
import dev.tril.modules.Modules;
import dev.tril.render.Canvas;
import dev.tril.render.ParticleFx;
import dev.tril.render.VisualFx;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class WorldFx {
    private static Vec3 eye;
    private static double eyeX, eyeY, eyeZ;
    private static final double[] fwd = new double[3];
    private static final double[] rgt = new double[3];
    private static final double[] up = new double[3];
    private static float focal, cx, cy;
    private static double spin;
    private static float spread;
    private static long spinTime;

    // Reusable zero-allocation projection & batching scratch buffers
    private static final float[] pA = new float[3];
    private static final float[] pB = new float[3];
    private static final float[] pC = new float[3];
    private static final float[] pD = new float[3];
    private static final float[] pE = new float[3];
    private static final float[] ringPts = new float[130]; // up to 65 2D points
    private static final float[] arcBuf = new float[130];
    private static final float[] segBuf = new float[192]; // up to 48 disconnected segments
    private static final float[] polyBuf = new float[8];
    private static final double[] boxX = new double[8], boxY = new double[8], boxZ = new double[8];
    private static final float[] cornerSX = new float[8], cornerSY = new float[8], cornerSZ = new float[8];
    private static final boolean[] cornerOk = new boolean[8];
    private static final boolean[] frontBuf = new boolean[6];
    private static final int[][] BOX_FACES = {{0, 2, 6, 4}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 1, 3, 2}, {4, 5, 7, 6}};
    private static final int[][] CONSTELLATION_EDGES = {
            {0, 2}, {0, 3}, {0, 4}, {0, 5}, {1, 2}, {1, 3}, {1, 4}, {1, 5},
            {2, 4}, {4, 3}, {3, 5}, {5, 2}, {0, 6}, {2, 6}, {4, 6}, {1, 7}, {3, 7}, {5, 7}
    };
    private static final double[][] CONSTELLATION_RAW = {
            {0, 1.18, 0}, {0, -1.18, 0},
            {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1},
            {0.82, 0.62, 0.82}, {-0.82, -0.62, -0.82}
    };
    private static final float[] constSX = new float[8], constSY = new float[8], constSZ = new float[8];
    private static final boolean[] constOk = new boolean[8];
    private static final double[] crownBX = new double[12], crownBY = new double[12], crownBZ = new double[12];
    private static final double[] crownPX = new double[6], crownPY = new double[6], crownPZ = new double[6];
    private static final double[][] ORBIT_CFG = {
            {Math.toRadians(28), 0.0, 1.00, 1.95, 0.0},
            {Math.toRadians(-36), Math.toRadians(62), 1.14, -1.55, Math.PI * 0.72},
            {Math.toRadians(62), Math.toRadians(-48), 0.90, 2.25, Math.PI * 1.42}
    };
    private static final double[] ATOM_TILTS = {Math.PI / 3, -Math.PI / 3, 0};
    private static final float[][] DIAMOND_CORNERS = {{-1, -1, 1, 0, 0, 1}, {1, -1, -1, 0, 0, 1}, {1, 1, -1, 0, 0, -1}, {-1, 1, 1, 0, 0, -1}};
    private static final float[][] RETICLE_CORNERS = {{-1, -1, 1, 1}, {1, -1, -1, 1}, {1, 1, -1, -1}, {-1, 1, 1, -1}};
    private static final long[] rngState = new long[1];
    private static Vec3[] trailBuf = new Vec3[64];

    // Precomputed unit-circle LUTs (zero per-frame trig for circles/waves)
    private static final double[] COS36 = new double[36], SIN36 = new double[36];
    private static final double[] COS48 = new double[49], SIN48 = new double[49];
    private static final double[] COS64 = new double[65], SIN64 = new double[65];

    static {
        for (int i = 0; i < 36; i++) {
            double a = i * (Math.PI * 2.0 / 36.0);
            COS36[i] = Math.cos(a);
            SIN36[i] = Math.sin(a);
        }
        for (int i = 0; i <= 48; i++) {
            double a = i * (Math.PI * 2.0 / 48.0);
            COS48[i] = Math.cos(a);
            SIN48[i] = Math.sin(a);
        }
        for (int i = 0; i <= 64; i++) {
            double a = i * (Math.PI * 2.0 / 64.0);
            COS64[i] = Math.cos(a);
            SIN64[i] = Math.sin(a);
        }
    }

    private static double nextRand(long[] s) {
        long z = (s[0] += 0x9E3779B97F4A7C15L);
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return ((z ^ (z >>> 31)) >>> 11) * (1.0 / (1L << 53));
    }

    private static int hsbToRgb(float hue, float sat, float bri) {
        int r = 0, g = 0, b = 0;
        if (sat == 0f) {
            r = g = b = (int) (bri * 255.0f + 0.5f);
        } else {
            float h = (hue - (float) Math.floor(hue)) * 6.0f;
            float f = h - (float) Math.floor(h);
            float p = bri * (1.0f - sat);
            float q = bri * (1.0f - sat * f);
            float t = bri * (1.0f - sat * (1.0f - f));
            switch ((int) h) {
                case 0 -> { r = (int) (bri * 255.0f + 0.5f); g = (int) (t * 255.0f + 0.5f); b = (int) (p * 255.0f + 0.5f); }
                case 1 -> { r = (int) (q * 255.0f + 0.5f); g = (int) (bri * 255.0f + 0.5f); b = (int) (p * 255.0f + 0.5f); }
                case 2 -> { r = (int) (p * 255.0f + 0.5f); g = (int) (bri * 255.0f + 0.5f); b = (int) (t * 255.0f + 0.5f); }
                case 3 -> { r = (int) (p * 255.0f + 0.5f); g = (int) (q * 255.0f + 0.5f); b = (int) (bri * 255.0f + 0.5f); }
                case 4 -> { r = (int) (t * 255.0f + 0.5f); g = (int) (p * 255.0f + 0.5f); b = (int) (bri * 255.0f + 0.5f); }
                case 5 -> { r = (int) (bri * 255.0f + 0.5f); g = (int) (p * 255.0f + 0.5f); b = (int) (q * 255.0f + 0.5f); }
            }
        }
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    static void overlay(Canvas c, Minecraft mc, float dt) {
        if (!Modules.FIRE_FLY.enabled && !fireflies.isEmpty()) fireflies.clear();
        if (!Modules.LUME.enabled && !sparks.isEmpty()) sparks.clear();

        boolean anyWorld = Modules.JUMP_CIRCLE.enabled || Modules.TRAIL.enabled || Modules.FIRE_FLY.enabled
                || Modules.KILL_EFFECT.enabled || Modules.CRYSTAL_EFFECT.enabled || Modules.TOTEM_EFFECTS.enabled
                || Modules.LUME.enabled || Modules.BLOCK_OVERLAY.enabled || Modules.HITBOX.enabled
                || Modules.TARGET_ESP.enabled || Modules.DAMAGE_POP.enabled || Modules.HIT_MARKER.enabled
                || Modules.CROSSHAIR.enabled;
        if (!anyWorld) return;

        Camera cam = mc.gameRenderer.mainCamera();
        eye = cam.position();
        eyeX = eye.x;
        eyeY = eye.y;
        eyeZ = eye.z;
        double y = Math.toRadians(cam.yRot()), p = Math.toRadians(cam.xRot());
        double cosP = Math.cos(p), sinY = Math.sin(y), cosY = Math.cos(y);
        fwd[0] = -sinY * cosP; fwd[1] = -Math.sin(p); fwd[2] = cosY * cosP;
        rgt[0] = -cosY; rgt[1] = 0.0; rgt[2] = -sinY;
        up[0] = rgt[1] * fwd[2] - rgt[2] * fwd[1];
        up[1] = rgt[2] * fwd[0] - rgt[0] * fwd[2];
        up[2] = rgt[0] * fwd[1] - rgt[1] * fwd[0];
        cx = c.width * 0.5f;
        cy = c.height * 0.5f;
        focal = (float) (cy / Math.tan(Math.toRadians(Game.fov) * 0.5));
        Optimizer.updateCamera(cam, Game.fov, c.width / Math.max(1f, c.height));
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        double time = (System.currentTimeMillis() % 1_000_000) / 1000.0;

        boolean opt = Modules.OPTIMIZATION.enabled;
        double maxDist = opt ? Math.max(16.0, Modules.OPTIMIZATION.getFloat("entities", 48f)) : 128.0;
        double maxDistSq = maxDist * maxDist;

        boolean anyAdditive = Modules.JUMP_CIRCLE.enabled || Modules.TRAIL.enabled || Modules.FIRE_FLY.enabled
                || Modules.KILL_EFFECT.enabled || Modules.CRYSTAL_EFFECT.enabled || Modules.TOTEM_EFFECTS.enabled
                || Modules.LUME.enabled || Modules.BLOCK_OVERLAY.enabled || Modules.HITBOX.enabled;
        if (anyAdditive) {
            c.additive(true);
            try {
                if (Modules.JUMP_CIRCLE.enabled) jumpCircles(c, time, opt, maxDistSq);
                if (Modules.TRAIL.enabled) trail(c, mc, pt, time);
                if (Modules.FIRE_FLY.enabled) fireFlies(c, mc, pt, dt, time, opt, maxDistSq);
                if (Modules.KILL_EFFECT.enabled) killEffects(c, time, opt, maxDistSq);
                if (Modules.CRYSTAL_EFFECT.enabled) crystalEffects(c, time, opt, maxDistSq);
                if (Modules.TOTEM_EFFECTS.enabled) totemWorldEffects(c, mc, pt, time, opt, maxDistSq);
                if (Modules.LUME.enabled) particles(c, mc, pt, dt, opt, maxDistSq);
                if (Modules.BLOCK_OVERLAY.enabled) blockOverlay(c, mc, time);
                if (Modules.HITBOX.enabled) hitboxes(c, mc, pt, time, opt, maxDistSq);
            } finally {
                c.additive(false);
            }
        }
        LivingEntity target = Modules.TARGET_ESP.enabled ? Game.target(mc) : null;
        if (target != null && mc.player.hasLineOfSight(target)) {
            c.additive(true);
            try { esp(c, target, pt); } finally { c.additive(false); }
        }
        if (Modules.DAMAGE_POP.enabled) damagePops(c, mc, time, opt, maxDistSq);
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
            case 1 -> hsbToRgb((float) ((time * 0.25 + f * 0.6) % 1.0), 0.75f, 1f);
            case 2 -> custom(m);
            default -> lerp(Config.to(), Config.from(), f); // from() at the player, to() at the tail
        };
    }

    private static void trail(Canvas c, Minecraft mc, float pt, double time) {
        var m = Modules.TRAIL;
        int mode = m.get("mode").index(), size = Game.trail.size();
        if (size < 2) return;
        float width = m.get("width").value;
        boolean firstPerson = mc.options.getCameraType().isFirstPerson();
        int endIndex = firstPerson ? Math.max(0, size - 4) : size - 1;
        double skip = firstPerson ? 0.75 : 0.0;
        double skipSq = skip * skip;
        Vec3 feet = mc.player.getPosition(pt);
        double fx = feet.x, fz = feet.z;
        if (trailBuf.length < size) trailBuf = new Vec3[Math.max(size, trailBuf.length * 2)];
        int n = 0;
        for (Vec3 v : Game.trail) trailBuf[n++] = v;

        for (int i = 0; i < endIndex && i + 1 < n; i++) {
            Vec3 a = trailBuf[i], b = trailBuf[i + 1];
            double dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z;
            double movedSq = dx * dx + dy * dy + dz * dz;
            if (movedSq < 0.0004 || movedSq > 36.0) continue;
            if (firstPerson) {
                double rx = b.x - fx, rz = b.z - fz;
                if (rx * rx + rz * rz < skipSq) continue;
            }
            float f = (float) (i + 1) / n;
            long id = Game.trailCount - n + i;

            if (mode == 2) { // Luminous ParticleFX wake (Stars, Orbs, Crystals)
                double seed = id * 2.399;
                for (int k = 0; k < 2; k++) {
                    double frac = k * 0.5;
                    double ax = a.x + dx * frac + Math.cos(seed + k * 3.1) * 0.20;
                    double ay = a.y + dy * frac + 0.14 + 0.14 * Math.sin(seed * 1.7 + time * 2.4 + k);
                    double az = a.z + dz * frac + Math.sin(seed + k * 3.1) * 0.20;
                    if (projectInto(ax, ay, az, pA)) {
                        int shape = switch (Math.floorMod((int) (id + k), 3)) {
                            case 0 -> ParticleFx.STAR;
                            case 1 -> ParticleFx.ORB;
                            default -> ParticleFx.CRYSTAL;
                        };
                        float sz = Math.clamp(focal * 0.022f * width / pA[2], 1.8f, 18f) * (0.35f + 0.65f * f);
                        ParticleFx.draw(c, shape, pA[0], pA[1], sz, (float) (time * 2.2 + seed), fade(trailColor(f, time), f * 0.92f), 0.9f);
                    }
                }
                continue;
            }
            if (mode == 3 && Math.floorMod(id, 4L) >= 2) continue;

            // Smooth Catmull-Rom curve through tick positions (primitive math, zero Vec3 alloc)
            Vec3 before = trailBuf[Math.max(0, i - 1)], after = trailBuf[Math.min(n - 1, i + 2)];
            double lx = a.x, ly = a.y, lz = a.z;
            int steps = mode == 4 ? 4 : 6;
            for (int k = 1; k <= steps; k++) {
                double t = k / (double) steps, t2 = t * t, t3 = t2 * t;
                double w0 = -0.5 * t3 + t2 - 0.5 * t;
                double w1 = 1.5 * t3 - 2.5 * t2 + 1.0;
                double w2 = -1.5 * t3 + 2.0 * t2 + 0.5 * t;
                double w3 = 0.5 * t3 - 0.5 * t2;
                double nx = before.x * w0 + a.x * w1 + b.x * w2 + after.x * w3;
                double ny = before.y * w0 + a.y * w1 + b.y * w2 + after.y * w3;
                double nz = before.z * w0 + a.z * w1 + b.z * w2 + after.z * w3;
                float g = (float) (i + t) / n;
                float gPrev = (float) (i + (k - 1) / (double) steps) / n;
                int col = trailColor(g, time);

                if (mode == 4) { // Silky vertical energy Ribbon
                    double ribH = 0.72 + width * 0.06;
                    if (projectInto(lx, ly, lz, pA) && projectInto(nx, ny, nz, pB)
                            && projectInto(nx, ny + ribH * g, nz, pC) && projectInto(lx, ly + ribH * gPrev, lz, pD)) {
                        c.gradQuad(fade(col, 0.34f * g), col & 0x00FFFFFF, pA[0], pA[1], pB[0], pB[1], pC[0], pC[1], pD[0], pD[1]);
                        VisualFx.glowLine(c, pA[0], pA[1], pB[0], pB[1], Math.max(1.2f, width * 0.32f), col, g * 0.92f);
                        c.line(Math.max(0.8f, width * 0.22f), fade(0xFFFFFFFF, 0.48f * g), pD[0], pD[1], pC[0], pC[1]);
                    }
                } else if (mode == 1) { // Crisp Laser Line
                    if (projectInto(lx, ly, lz, pA) && projectInto(nx, ny, nz, pB)) {
                        c.line(width * 1.4f, fade(col, 0.28f * g), pA[0], pA[1], pB[0], pB[1]);
                        c.line(width * 0.7f, fade(col, g), pA[0], pA[1], pB[0], pB[1]);
                        c.line(Math.max(0.6f, width * 0.26f), fade(0xFFFFFFFF, 0.78f * g), pA[0], pA[1], pB[0], pB[1]);
                    }
                } else { // Neon (0) & Glowing Dashed (3)
                    if (projectInto(lx, ly, lz, pA) && projectInto(nx, ny, nz, pB)) {
                        float w = width * (0.28f + 0.72f * g);
                        c.line(w * 3.8f, fade(col, 0.14f * g), pA[0], pA[1], pB[0], pB[1]);
                        c.line(w * 2.1f, fade(col, 0.32f * g), pA[0], pA[1], pB[0], pB[1]);
                        c.line(w, fade(col, 0.96f * g), pA[0], pA[1], pB[0], pB[1]);
                        c.line(Math.max(0.7f, w * 0.36f), fade(0xFFFFFFFF, 0.85f * g), pA[0], pA[1], pB[0], pB[1]);
                    }
                }
                lx = nx; ly = ny; lz = nz;
            }
            // Delicate drifting sparkles along the Neon trail
            if (mode == 0 && Math.floorMod(id, 3L) == 0) {
                if (projectInto(b.x, b.y + 0.12 + 0.10 * Math.sin(time * 3.0 + id), b.z, pA)) {
                    ParticleFx.draw(c, ParticleFx.STAR, pA[0], pA[1],
                            Math.clamp(focal * 0.015f * width / pA[2], 1.5f, 9f) * f, (float) (time * 3 + id), fade(trailColor(f, time), f * 0.8f), 0.9f);
                }
            }
        }
    }

    private static final class Spark {
        double x, y, z;
        double vx, vy, vz;
        final double cx, cy, cz;
        final boolean hasCenter;
        double angle, radius, spinSpeed;
        float age;
        final float life;
        final int color, seed;

        Spark(double x, double y, double z, double vx, double vy, double vz,
              boolean hasCenter, double cx, double cy, double cz,
              float life, int color, int seed) {
            this.x = x; this.y = y; this.z = z;
            this.vx = vx; this.vy = vy; this.vz = vz;
            this.hasCenter = hasCenter;
            this.cx = cx; this.cy = cy; this.cz = cz;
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

    private static void particles(Canvas c, Minecraft mc, float pt, float dt, boolean opt, double maxDistSq) {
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
                double fx, fy, fz;
                if (hit != null) {
                    Vec3 hp = hit.getPosition(pt);
                    fx = hp.x; fy = hp.y + hit.getBbHeight() * 0.58; fz = hp.z;
                } else {
                    Vec3 ep = mc.player.getEyePosition(pt);
                    Vec3 vv = mc.player.getViewVector(pt);
                    fx = ep.x + vv.x * 2.0; fy = ep.y + vv.y * 2.0; fz = ep.z + vv.z * 2.0;
                }
                for (int i = 0; i < count; i++) {
                    double a = random.nextDouble() * Math.PI * 2;
                    double elev = -0.25 + random.nextDouble() * 0.95;
                    double speed = 1.8 + random.nextDouble() * 3.8;
                    double ce = Math.cos(elev) * speed;
                    int col = ParticleFx.themeTint(colMode, i, time, customCol);
                    sparks.add(new Spark(fx, fy, fz, Math.cos(a) * ce, 0.8 + Math.sin(elev) * speed, Math.sin(a) * ce,
                            false, 0, 0, 0, 0.75f + random.nextFloat() * 0.65f, col, random.nextInt(9999)));
                }
            }
        }

        if (mode != 0 && mc.player.getDeltaMovement().horizontalDistance() > 0.005) {
            walkDebt += count * 0.85f * dt;
            if (walkDebt >= 1) {
                Vec3 base = mc.player.getPosition(pt);
                while (walkDebt >= 1) {
                    walkDebt--;
                    int seed = random.nextInt(9999);
                    int col = ParticleFx.themeTint(colMode, seed, time, customCol);
                    double cy0 = base.y + 0.15 + random.nextDouble() * 0.65;
                    double angle = random.nextDouble() * Math.PI * 2;
                    double radius = 0.55 + random.nextDouble() * 0.85;
                    Spark s = new Spark(base.x + Math.cos(angle) * radius, cy0, base.z + Math.sin(angle) * radius,
                            0, 0, 0, true, base.x, cy0, base.z, 1.15f + random.nextFloat() * 0.7f, col, seed);
                    s.angle = angle;
                    s.radius = radius;
                    sparks.add(s);
                }
            }
        }
        if (sparks.size() > 280) sparks.subList(0, sparks.size() - 280).clear();

        float drag = (float) Math.exp(-2.3 * dt);
        float gravity = (shape == ParticleFx.SNOWFLAKE || shape == ParticleFx.SAKURA) ? 1.15f : 3.9f;
        boolean swayShape = shape == ParticleFx.SNOWFLAKE || shape == ParticleFx.SAKURA;
        double orbitSpeed = shape == ParticleFx.SAKURA ? 1.5 : 2.3;
        int write = 0;
        int total = sparks.size();
        for (int i = 0; i < total; i++) {
            Spark s = sparks.get(i);
            s.age += dt;
            if (s.age >= s.life) continue;
            sparks.set(write++, s);
            if (!s.hasCenter) {
                double sway = swayShape ? Math.sin(time * 3.0 + s.seed) * 0.9 * dt : 0;
                s.vx *= drag;
                s.vy = s.vy * drag - gravity * dt;
                s.vz *= drag;
                s.x += s.vx * dt + sway;
                s.y += s.vy * dt;
                s.z += s.vz * dt - sway * 0.7;
            } else {
                s.angle += dt * orbitSpeed;
                double bob = Math.sin(time * 2.2 + s.seed) * 0.08;
                s.x = s.cx + Math.cos(s.angle) * s.radius;
                s.y = s.cy + s.age * 0.85 + bob;
                s.z = s.cz + Math.sin(s.angle) * s.radius;
            }
            if (opt && (!Optimizer.withinDistanceSq(s.x, s.y, s.z, maxDistSq) || !Optimizer.inFrustum(s.x, s.y, s.z, 2.0))) continue;
            // Project BEFORE raycasting so off-screen/behind-camera sparks never trigger mc.level.clip()
            if (!projectInto(s.x, s.y, s.z, pA)) continue;
            if (pA[0] < -48 || pA[0] > c.width + 48 || pA[1] < -48 || pA[1] > c.height + 48) continue;
            if (!visible(mc, s.x, s.y, s.z)) continue;

            float lifeFrac = s.age / s.life;
            float left = 1f - lifeFrac;
            float appear = Math.min(1f, s.age * 9f);
            float twinkle = (float) (0.76 + 0.24 * Math.sin(time * 8.0 + s.seed));
            float alpha = Math.clamp(Math.min(1f, left * 1.5f) * appear * twinkle, 0f, 1f);
            int col = colMode == 1 ? ParticleFx.themeTint(1, s.seed, time, customCol) : s.color;
            float sz = Math.clamp(focal * 0.085f * scale / pA[2], 2.2f, 24f * scale) * (0.45f + 0.55f * left) * appear;

            if (shape == ParticleFx.SPARK && !s.hasCenter) {
                if (projectInto(s.x - s.vx * 0.055, s.y - s.vy * 0.055, s.z - s.vz * 0.055, pB)) {
                    ParticleFx.streak(c, pB[0], pB[1], pA[0], pA[1], Math.max(1.2f, sz * 0.26f), fade(col, alpha), glow);
                    continue;
                }
            }
            ParticleFx.draw(c, shape, pA[0], pA[1], sz, (float) (s.age * s.spinSpeed + s.angle), fade(col, alpha), glow);
        }
        if (write < total) sparks.subList(write, total).clear();
    }

    private static boolean visible(Minecraft mc, double x, double y, double z) {
        return mc.level.clip(new ClipContext(eye, new Vec3(x, y, z), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() == HitResult.Type.MISS;
    }

    private static void esp(Canvas c, LivingEntity target, float pt) {
        var m = Modules.TARGET_ESP;
        long now = System.nanoTime();
        spin += Math.min((now - spinTime) / 1.0e9, 0.05) * m.get("speed").value;
        spinTime = now;
        float hurt = Game.hurt(target);
        float sc = m.get("size").value / 100f * (1 + 0.14f * hurt);
        boolean theme = m.get("color").index() == 0;
        int col1 = theme ? Config.from() : (0xFF000000 | (int) m.get("r").value << 16 | (int) m.get("g").value << 8 | (int) m.get("b").value);
        int col2 = theme ? Config.to() : col1;
        if (m.get("color").index() == 2) {
            float hue = (System.currentTimeMillis() % 4000) / 4000f;
            col1 = hsbToRgb(hue, 0.75f, 1f);
            col2 = hsbToRgb(hue + 0.22f, 0.75f, 1f);
        }
        if (hurt > 0) { col1 = lerp(col1, 0xFFFF1A35, hurt); col2 = lerp(col2, 0xFFFF1A35, hurt); }
        Vec3 base = target.getPosition(pt);
        double bx = base.x, by = base.y, bz = base.z;
        double h = target.getBbHeight(), rad = target.getBbWidth() * 0.85 * sc;
        switch (m.get("mode").index()) {
            case 0 -> {
                double wave = 0.5 + 0.46 * Math.sin(spin * 2.2), dir = Math.cos(spin * 2.2);
                for (int l = 6; l >= 0; l--) {
                    double yPos = Math.clamp(h * wave - dir * l * 0.045 * h, 0.05, h - 0.05);
                    circleXYZ(c, bx, by + yPos, bz, rad, l == 0 ? 2.6f : 1.8f, fade(lerp(col1, col2, (float) (yPos / h)), l == 0 ? 0.98f : 0.35f * (1f - l / 7f)));
                }
                double wy = by + h * wave;
                for (int i = 0; i < 24; i++) {
                    double a = i * Math.PI / 12 + spin * 1.5;
                    if (projectInto(bx + Math.cos(a) * rad, wy, bz + Math.sin(a) * rad, pA))
                        c.glow(pA[0], pA[1], Math.clamp(focal * 0.055f * sc / pA[2], 2f, 14f), fade(lerp(col1, col2, (float) ((Math.sin(a) + 1) * 0.5)), 0.55f));
                }
            }
            case 1 -> {
                for (int soul = 0; soul < 3; soul++) {
                    int sCol = soul % 2 == 0 ? col1 : col2;
                    for (int t = 14; t >= 0; t--) {
                        double a = spin * 2.4 + soul * Math.PI * 2 / 3 - t * 0.11;
                        if (projectInto(bx + Math.cos(a) * rad, by + h * 0.5 + Math.sin(a * 1.6 + soul * 2.1) * h * 0.34, bz + Math.sin(a) * rad, pA)) {
                            float k = 1f - t / 15f, rg = Math.clamp(focal * 0.11f * sc / pA[2], 2.5f, 34f) * (0.35f + 0.65f * k);
                            c.glow(pA[0], pA[1], rg, fade(sCol, 0.85f * k * k));
                            if (t == 0) c.glow(pA[0], pA[1], rg * 0.42f, fade(0xFFFFFFFF, 0.95f));
                        }
                    }
                }
            }
            case 3 -> chains(c, bx, by + h * 0.5, bz, h, target.getBbWidth() * 0.95 * sc, col1, col2);
            case 4 -> lightning(c, bx, by, bz, h, target.getBbWidth() * 0.8 * sc, col1, col2, hurt, m.get("speed").value);
            case 5 -> atom(c, bx, by + h * 0.5, bz, Math.max(rad * 1.3, h * 0.45 * sc), sc, col1, col2);
            case 6 -> helix(c, bx, by, bz, h, Math.max(rad, 0.4 * sc), sc, col1, col2);
            case 7 -> sigil(c, bx, by + 0.03, bz, Math.max(0.9 * sc, rad * 2), col1, col2, hurt);
            case 8 -> box(c, bx, by, bz, h, Math.max(rad, 0.4 * sc), sc, col1, col2, hurt);
            case 9 -> espWings(c, bx, by, bz, h, sc, col1, col2, hurt);
            case 10 -> espCrown(c, bx, by, bz, h, Math.max(rad, 0.42 * sc), sc, col1, col2, hurt);
            case 11 -> espSakura(c, bx, by, bz, h, Math.max(rad * 1.15, 0.55 * sc), sc, col1, col2, hurt);
            case 12 -> espGhosts(c, bx, by, bz, h, Math.max(rad * 1.15, 0.52 * sc), sc, col1, col2, hurt);
            case 13 -> espPortal(c, bx, by, bz, h, sc, col1, col2, hurt);
            case 14 -> espConstellation(c, bx, by, bz, h, Math.max(rad * 1.28, 0.65 * sc), sc, col1, col2, hurt);
            case 15 -> espVortex(c, bx, by, bz, h, Math.max(rad * 0.95, 0.48 * sc), sc, col1, col2, hurt);
            case 16 -> espOrbitals(c, bx, by, bz, h, Math.max(rad * 1.28, 0.68 * sc), sc, col1, col2, hurt);
            case 17 -> espReticle(c, bx, by, bz, h, Math.max(rad * 1.18, 0.60 * sc), sc, col1, col2, hurt);
            default -> {
                if (projectInto(bx, by + h * 0.52, bz, pA)) {
                    float sz = Math.clamp(focal * (float) h * 0.31f / pA[2], 16, 135) * sc * (1f + hurt * 0.18f);
                    float rot = (float) (Math.PI / 4 + spin), arm = sz * 0.48f, st = Math.max(2.4f, sz * 0.072f), gr = Math.max(7f, sz * 0.24f);
                    float cs = (float) Math.cos(rot), sn = (float) Math.sin(rot);
                    for (int idx = 0; idx < 4; idx++) {
                        float[] k = DIAMOND_CORNERS[idx];
                        int cc = lerp(col1, col2, idx / 3f);
                        float lx = k[0] * sz, ly = k[1] * sz, ex1 = lx + k[2] * arm, ey1 = ly + k[3] * arm, ex2 = lx + k[4] * arm, ey2 = ly + k[5] * arm;
                        float px = pA[0] + lx * cs - ly * sn, py = pA[1] + lx * sn + ly * cs;
                        float p1x = pA[0] + ex1 * cs - ey1 * sn, p1y = pA[1] + ex1 * sn + ey1 * cs;
                        float p2x = pA[0] + ex2 * cs - ey2 * sn, p2y = pA[1] + ex2 * sn + ey2 * cs;
                        c.glow(px, py, gr, fade(cc, 0.42f));
                        c.glow((px + p1x) * 0.5f, (py + p1y) * 0.5f, gr * 0.85f, fade(cc, 0.30f));
                        c.glow((px + p2x) * 0.5f, (py + p2y) * 0.5f, gr * 0.85f, fade(cc, 0.30f));
                        c.glow(p1x, p1y, gr * 0.65f, fade(cc, 0.25f));
                        c.glow(p2x, p2y, gr * 0.65f, fade(cc, 0.25f));
                        c.line(st * 2.4f, fade(cc, 0.24f), px, py, p1x, p1y);
                        c.line(st * 2.4f, fade(cc, 0.24f), px, py, p2x, p2y);
                        c.line(st, fade(cc, 0.98f), px, py, p1x, p1y);
                        c.line(st, fade(cc, 0.98f), px, py, p2x, p2y);
                        c.glow(px, py, st * 0.85f, fade(0xFFFFFFFF, 0.65f));
                        c.glow(p1x, p1y, st * 0.75f, fade(cc, 0.9f));
                        c.glow(p2x, p2y, st * 0.75f, fade(cc, 0.9f));
                    }
                }
            }
        }
    }

    /** Mode 9: Luminous breathing angel/energy wings floating around the target. */
    private static void espWings(Canvas c, double bx, double by, double bz, double h, float sc, int col1, int col2, float hurt) {
        double chestY = by + h * 0.60;
        double rLen = Math.hypot(rgt[0], rgt[2]);
        double rx = rLen > 1e-6 ? rgt[0] / rLen : 1.0, rz = rLen > 1e-6 ? rgt[2] / rLen : 0.0;
        double fLen = Math.hypot(fwd[0], fwd[2]);
        double fx = fLen > 1e-6 ? fwd[0] / fLen : 0.0, fz = fLen > 1e-6 ? fwd[2] / fLen : 1.0;
        double flap = 0.24 + 0.16 * Math.sin(spin * 2.2);
        double span = Math.max(0.85, h * 0.62) * sc * (1.0 + hurt * 0.14);

        for (int side = -1; side <= 1; side += 2) {
            double rootX = bx + fx * 0.18 + rx * (side * 0.12 * sc);
            double rootZ = bz + fz * 0.18 + rz * (side * 0.12 * sc);
            for (int f = 0; f < 6; f++) {
                double frac = f / 5.0;
                double reach = span * (1.05 - frac * 0.42);
                double lift = (0.48 - frac * 0.66) * h * 0.56 * sc;
                double back = 0.24 + flap * (0.45 + 0.55 * (1.0 - frac));
                int col = lerp(col1, col2, (float) frac);

                boolean ok = true;
                float depth = 1f;
                for (int k = 0; k < 6 && ok; k++) {
                    double t = k / 5.0;
                    double arch = Math.sin(t * Math.PI) * (0.20 + (1.0 - frac) * 0.18) * sc;
                    double px = rootX + rx * (side * reach * t) + fx * (back * t * t);
                    double py = chestY + lift * t + arch;
                    double pz = rootZ + rz * (side * reach * t) + fz * (back * t * t);
                    if (!projectInto(px, py, pz, pA)) ok = false;
                    else {
                        arcBuf[k * 2] = pA[0];
                        arcBuf[k * 2 + 1] = pA[1];
                        depth = pA[2];
                    }
                }
                if (!ok) continue;
                float alpha = (float) (0.94 - frac * 0.22);
                double w = (0.022 - frac * 0.008) * sc * (1.0 + hurt * 0.5);
                neonBuf(c, Math.max(0.008, w), col, alpha, arcBuf, 12, depth);
                float sz = Math.clamp(focal * 0.055f * sc / depth, 2.2f, 13f);
                ParticleFx.draw(c, ParticleFx.STAR, arcBuf[10], arcBuf[11], sz, (float) (spin * 2 + f), fade(lerp(col, 0xFFFFFFFF, 0.4f), alpha), 0.9f);
            }
            if (projectInto(rootX, chestY, rootZ, pA))
                c.glow(pA[0], pA[1], Math.clamp(focal * 0.16f * sc / pA[2], 6f, 38f), fade(col1, 0.36f + 0.22f * hurt));
        }
    }

    /** Mode 10: Floating royal crystal crown hovering above the target's head. */
    private static void espCrown(Canvas c, double bx, double by, double bz, double h, double r, float sc, int col1, int col2, float hurt) {
        double bob = Math.sin(spin * 2.1) * 0.07;
        double cy0 = by + h + 0.26 + bob;
        double rad = r * 0.95;
        double height = 0.34 * sc * (1.0 + hurt * 0.2);
        int points = 6;
        double turn = spin * 1.1;

        if (projectInto(bx, cy0 + height * 0.35, bz, pA))
            c.glow(pA[0], pA[1], Math.clamp(focal * 0.42f * sc / pA[2], 12f, 110f), fade(col1, 0.22f + 0.28f * hurt));

        circleXYZ(c, bx, cy0, bz, rad, Math.max(1.4f, 2.2f * sc), fade(col1, 0.88f));
        for (int i = 0; i < points * 2; i++) {
            double a = turn + i * Math.PI / points;
            crownBX[i] = bx + Math.cos(a) * rad;
            crownBY[i] = cy0;
            crownBZ[i] = bz + Math.sin(a) * rad;
        }
        for (int i = 0; i < points; i++) {
            double a = turn + i * (Math.PI * 2 / points);
            crownPX[i] = bx + Math.cos(a) * rad * 1.06;
            crownPY[i] = cy0 + height * (i % 2 == 0 ? 1.08 : 0.72);
            crownPZ[i] = bz + Math.sin(a) * rad * 1.06;
        }
        for (int i = 0; i < points; i++) {
            int li = Math.floorMod(i * 2 - 1, points * 2);
            int ri = (i * 2 + 1) % (points * 2);
            int col = lerp(col1, col2, i / (float) points);
            if (projectInto(crownBX[li], crownBY[li], crownBZ[li], pA)
                    && projectInto(crownPX[i], crownPY[i], crownPZ[i], pB)
                    && projectInto(crownBX[ri], crownBY[ri], crownBZ[ri], pC)) {
                c.fillPoly(fade(col, 0.24f + 0.16f * hurt), pA[0], pA[1], pB[0], pB[1], pC[0], pC[1]);
                VisualFx.glowPath(c, Math.max(1.1f, 1.8f * sc), col, 0.95f, pA[0], pA[1], pB[0], pB[1], pC[0], pC[1]);
                float sz = Math.clamp(focal * 0.06f * sc / pB[2], 2.5f, 15f) * (i % 2 == 0 ? 1.25f : 0.9f);
                ParticleFx.draw(c, ParticleFx.STAR, pB[0], pB[1], sz, (float) (spin * 2.5 + i), fade(lerp(col, 0xFFFFFFFF, 0.45f), 0.98f), 1.0f);
            }
        }
    }

    /** Mode 11: Ascending vortex of curved sakura petals and glowing blossom rings. */
    private static void espSakura(Canvas c, double bx, double by, double bz, double h, double r, float sc, int col1, int col2, float hurt) {
        int pink1 = hurt > 0.05f ? col1 : lerp(col1, 0xFFFF9BD0, 0.55f);
        int pink2 = hurt > 0.05f ? col2 : lerp(col2, 0xFFFFD6EC, 0.55f);
        for (int ring = 0; ring < 2; ring++) {
            double ry = ((spin * 0.28 + ring * 0.5) % 1.0) * h * 1.02;
            float fadeRing = (float) Math.sin((ry / (h * 1.02)) * Math.PI);
            circleXYZ(c, bx, by + ry, bz, r * (0.92 + ring * 0.14), Math.max(1.1f, 1.9f * sc), fade(lerp(pink1, pink2, ring * 0.5f), fadeRing * 0.72f));
        }
        int petals = 22;
        for (int i = 0; i < petals; i++) {
            double f = ((i / (double) petals) + spin * 0.18) % 1.0;
            double ang = f * Math.PI * 4.0 + i * 1.7 + spin * 0.85;
            double rad = r * (0.76 + 0.36 * Math.sin(i * 2.3 + spin * 0.8));
            double py = by + f * (h * 1.15);
            if (projectInto(bx + Math.cos(ang) * rad, py, bz + Math.sin(ang) * rad, pA)) {
                float alpha = (float) Math.min(1.0, Math.sin(f * Math.PI) * 1.6);
                int pc = hurt > 0.05f ? lerp(col1, col2, (float) f) : ParticleFx.sakuraTint(i);
                float sz = Math.clamp(focal * 0.088f * sc / pA[2], 3.0f, 19f) * (0.65f + 0.35f * alpha);
                ParticleFx.draw(c, ParticleFx.SAKURA, pA[0], pA[1], sz, (float) (spin * 3.0 + i), fade(pc, alpha * 0.95f), 0.85f);
            }
        }
    }

    /** Mode 12: Four ethereal comet ghosts weaving tilted figure-8 orbits with silky trails. */
    private static void espGhosts(Canvas c, double bx, double by, double bz, double h, double r, float sc, int col1, int col2, float hurt) {
        double midY = by + h * 0.52;
        int ghosts = 4;
        for (int g = 0; g < ghosts; g++) {
            int col = lerp(col1, col2, g / (float) (ghosts - 1));
            double phase = g * Math.PI * 0.5;
            double tilt = (g % 2 == 0 ? 0.58 : -0.58);
            boolean hasPrev = false;
            float px0 = 0, py0 = 0;
            int tailLen = 18;
            for (int t = tailLen; t >= 0; t--) {
                double a = spin * 2.35 + phase - t * 0.095;
                double lx = Math.cos(a) * r;
                double lz = Math.sin(a) * r;
                double ly = Math.sin(a * 2.0 + phase) * h * 0.28 + lx * tilt * 0.45;
                float k = 1f - t / (float) (tailLen + 1);
                boolean ok = projectInto(bx + lx, midY + ly, bz + lz, pA);
                if (ok && hasPrev) {
                    float w = Math.clamp(focal * 0.048f * sc / pA[2], 1.2f, 11f) * k;
                    c.line(w * 2.4f, fade(col, 0.20f * k * k), px0, py0, pA[0], pA[1]);
                    c.line(w, fade(col, 0.86f * k * k), px0, py0, pA[0], pA[1]);
                    c.line(Math.max(0.7f, w * 0.4f), fade(0xFFFFFFFF, 0.72f * k * k), px0, py0, pA[0], pA[1]);
                }
                if (ok && t == 0) {
                    float sz = Math.clamp(focal * 0.11f * sc / pA[2], 4f, 26f) * (1f + hurt * 0.25f);
                    ParticleFx.draw(c, ParticleFx.ORB, pA[0], pA[1], sz, 0f, fade(col, 0.98f), 1.25f);
                }
                hasPrev = ok;
                px0 = pA[0];
                py0 = pA[1];
            }
        }
    }

    /** Mode 13: Vertical spinning cyber-ring portal halo hovering behind the target. */
    private static void espPortal(Canvas c, double bx, double by, double bz, double h, float sc, int col1, int col2, float hurt) {
        if (!projectInto(bx, by + h * 0.54, bz, pA)) return;
        float sx = pA[0], sy = pA[1];
        float r = Math.clamp(focal * (float) h * 0.50f / pA[2], 18f, 175f) * sc * (1f + hurt * 0.16f);

        c.glow(sx, sy, r * 1.15f, fade(col1, 0.20f + 0.20f * hurt));
        c.glow(sx, sy, r * 0.55f, fade(col2, 0.22f));

        for (int i = 0; i < 3; i++) {
            float start = (float) (spin * 1.35 + i * Math.PI * 2 / 3.0);
            VisualFx.glowArc(c, sx, sy, r, start, (float) (Math.PI * 0.46), Math.max(1.6f, r * 0.036f), lerp(col1, col2, i / 2f), 0.92f);
        }
        for (int i = 0; i < 4; i++) {
            float start = (float) (-spin * 1.85 + i * Math.PI * 0.5);
            VisualFx.glowArc(c, sx, sy, r * 0.78f, start, (float) (Math.PI * 0.30), Math.max(1.2f, r * 0.025f), lerp(col2, col1, i / 3f), 0.85f);
        }
        // Batch major and minor dial ticks into 2 draw calls instead of 24
        int majorN = 0, minorN = 0;
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI * 2 / 24.0 + spin * 0.55;
            double ca = Math.cos(a), sa = Math.sin(a);
            float outR = r * 0.96f;
            if (i % 3 == 0) {
                float inR = r * 0.84f;
                int off = majorN++ * 4;
                segBuf[off] = sx + (float) ca * inR;
                segBuf[off + 1] = sy + (float) sa * inR;
                segBuf[off + 2] = sx + (float) ca * outR;
                segBuf[off + 3] = sy + (float) sa * outR;
            } else {
                float inR = r * 0.90f;
                int off = minorN++ * 4;
                arcBuf[off] = sx + (float) ca * inR;
                arcBuf[off + 1] = sy + (float) sa * inR;
                arcBuf[off + 2] = sx + (float) ca * outR;
                arcBuf[off + 3] = sy + (float) sa * outR;
            }
        }
        float tw = Math.max(0.8f, r * 0.015f);
        c.batchSegments(tw, fade(col1, 0.42f), arcBuf, minorN);
        c.batchSegments(tw, fade(col2, 0.82f), segBuf, majorN);
        VisualFx.glowRing(c, sx, sy, r * 0.58f, Math.max(0.9f, r * 0.018f), lerp(col1, col2, 0.5f), 0.55f);
    }

    /** Mode 14: Rotating 3D starfield constellation linked by optical laser filaments. */
    private static void espConstellation(Canvas c, double bx, double by, double bz, double h, double r, float sc, int col1, int col2, float hurt) {
        double midY = by + h * 0.52;
        double ry = spin * 0.95;
        double rx = Math.sin(spin * 0.55) * 0.42;
        double cy0 = Math.cos(ry), sy0 = Math.sin(ry), cx0 = Math.cos(rx), sx0 = Math.sin(rx);
        double yScale = h * 0.46 * sc * (1 + hurt * 0.14);

        for (int i = 0; i < CONSTELLATION_RAW.length; i++) {
            double x = CONSTELLATION_RAW[i][0] * r, y = CONSTELLATION_RAW[i][1] * yScale, z = CONSTELLATION_RAW[i][2] * r;
            double x1 = x * cy0 - z * sy0;
            double z1 = x * sy0 + z * cy0;
            double y2 = y * cx0 - z1 * sx0;
            double z2 = y * sx0 + z1 * cx0;
            if (projectInto(bx + x1, midY + y2, bz + z2, pA)) {
                constOk[i] = true;
                constSX[i] = pA[0]; constSY[i] = pA[1]; constSZ[i] = pA[2];
            } else {
                constOk[i] = false;
            }
        }
        float lw = Math.max(0.85f, 1.35f * sc);
        for (int e = 0; e < CONSTELLATION_EDGES.length; e++) {
            int i0 = CONSTELLATION_EDGES[e][0], i1 = CONSTELLATION_EDGES[e][1];
            if (constOk[i0] && constOk[i1]) {
                int col = lerp(col1, col2, e / (float) CONSTELLATION_EDGES.length);
                VisualFx.glowLine(c, constSX[i0], constSY[i0], constSX[i1], constSY[i1], lw, col, 0.78f);
            }
        }
        for (int i = 0; i < CONSTELLATION_RAW.length; i++) {
            if (!constOk[i]) continue;
            int col = i % 2 == 0 ? col1 : col2;
            float sz = Math.clamp(focal * 0.072f * sc / constSZ[i], 2.8f, 18f) * (i < 2 ? 1.3f : 1f);
            ParticleFx.draw(c, ParticleFx.STAR, constSX[i], constSY[i], sz, (float) (spin * 2.2 + i * 0.9), fade(lerp(col, 0xFFFFFFFF, 0.4f), 0.98f), 1.05f);
        }
    }

    /** Mode 15: Dynamic upward-spiraling neon vortex funnel with widening ribbons and glowing sparks. */
    private static void espVortex(Canvas c, double bx, double by, double bz, double h, double r, float sc, int col1, int col2, float hurt) {
        double height = h * 1.28 * (1.0 + hurt * 0.08);
        double rBase = r * 0.56;
        double rTop = r * 1.52;
        if (projectInto(bx, by + 0.05, bz, pA)) {
            c.glow(pA[0], pA[1], Math.clamp(focal * (float) rBase * 1.5f / pA[2], 10f, 115f),
                    fade(col1, 0.22f + 0.18f * hurt));
        }
        fillWorldCircleXYZ(c, bx, by + 0.03, bz, rBase * 1.12, fade(col1, 0.11f + 0.09f * hurt));

        int strands = 3;
        int segs = 34;
        for (int s = 0; s < strands; s++) {
            double phase = s * (Math.PI * 2.0 / strands);
            boolean hasPrev = false;
            float px0 = 0, py0 = 0;
            for (int i = 0; i <= segs; i++) {
                double t = i / (double) segs;
                double rad = rBase + (rTop - rBase) * Math.pow(t, 1.28);
                double wobble = 1.0 + 0.05 * Math.sin(t * 7.0 + spin * 2.4 + s);
                double ang = phase + t * Math.PI * 4.4 - spin * 2.65;
                boolean ok = projectInto(bx + Math.cos(ang) * rad * wobble, by + t * height, bz + Math.sin(ang) * rad * wobble, pA);
                if (ok && hasPrev) {
                    float fadeIn = (float) Math.min(1.0, t / 0.14);
                    float fadeOut = (float) Math.pow(1.0 - t, 1.25);
                    float alpha = Math.clamp(fadeIn * fadeOut * 1.28f, 0f, 1f);
                    if (alpha > 0.02f) {
                        int col = lerp(col1, col2, (float) ((t + s * 0.25) % 1.0));
                        float w = Math.clamp(focal * 0.026f * sc / pA[2], 0.9f, 5.2f) * (0.45f + 0.75f * (1f - (float) t * 0.55f));
                        c.line(w * 3.1f, fade(col, 0.18f * alpha), px0, py0, pA[0], pA[1]);
                        c.line(w * 1.1f, fade(col, 0.90f * alpha), px0, py0, pA[0], pA[1]);
                        c.line(Math.max(0.6f, w * 0.36f), fade(0xFFFFFFFF, 0.72f * alpha), px0, py0, pA[0], pA[1]);
                    }
                }
                hasPrev = ok;
                px0 = pA[0];
                py0 = pA[1];
            }
        }

        for (int ring = 0; ring < 2; ring++) {
            double t = (spin * 0.36 + ring * 0.5) % 1.0;
            double rad = rBase + (rTop - rBase) * Math.pow(t, 1.28);
            float alpha = (float) (Math.min(1.0, t / 0.15) * Math.pow(1.0 - t, 1.35));
            if (alpha > 0.03f) {
                int col = lerp(col1, col2, (float) t);
                double start = spin * 2.1 + ring * Math.PI;
                worldArcXYZ(c, bx, by + t * height, bz, rad, start, Math.PI * 1.55,
                        Math.max(0.9f, 1.65f * sc), fade(col, alpha * 0.68f), 28);
            }
        }

        int sparksCount = 36;
        for (int i = 0; i < sparksCount; i++) {
            double seed = i * 2.39996;
            double spd = 0.24 + (i % 5) * 0.055;
            double t = (i / (double) sparksCount + spin * spd) % 1.0;
            double wob = 0.86 + 0.26 * Math.sin(seed * 3.1);
            double rad = (rBase + (rTop - rBase) * Math.pow(t, 1.28)) * wob;
            double rate = 2.2 + (i % 3) * 0.45;
            double ang = seed + t * Math.PI * 5.2 - spin * rate;
            if (!projectInto(bx + Math.cos(ang) * rad, by + t * height, bz + Math.sin(ang) * rad, pA)) continue;
            float fadeIn = (float) Math.min(1.0, t / 0.12);
            float fadeOut = (float) Math.pow(1.0 - t, 1.35);
            float twinkle = (float) (0.72 + 0.28 * Math.sin(spin * 6.5 + seed * 2.0));
            float alpha = Math.clamp(fadeIn * fadeOut * twinkle * 1.15f, 0f, 1f);
            if (alpha <= 0.03f) continue;
            int col = lerp(col1, col2, (float) t);
            float sz = Math.clamp(focal * 0.052f * sc / pA[2], 1.8f, 12.5f) * (0.55f + 0.45f * (1f - (float) t));
            if (t > 0.02) {
                double tPrev = Math.max(0.0, t - 0.032);
                double radPrev = (rBase + (rTop - rBase) * Math.pow(tPrev, 1.28)) * wob;
                double angPrev = seed + tPrev * Math.PI * 5.2 - spin * rate;
                if (projectInto(bx + Math.cos(angPrev) * radPrev, by + tPrev * height, bz + Math.sin(angPrev) * radPrev, pB)) {
                    ParticleFx.streak(c, pB[0], pB[1], pA[0], pA[1], Math.max(0.9f, sz * 0.30f), fade(col, alpha * 0.90f), 0.9f);
                }
            }
            ParticleFx.draw(c, i % 4 == 0 ? ParticleFx.STAR : ParticleFx.ORB, pA[0], pA[1], sz,
                    (float) (spin * 3.2 + seed), fade(lerp(col, 0xFFFFFFFF, 0.28f), alpha), 0.95f);
        }
    }

    /** Mode 16: Three luminous energy spheres on distinct tilted 3D orbits with halos and gradient trails. */
    private static void espOrbitals(Canvas c, double bx, double by, double bz, double h, double r, float sc, int col1, int col2, float hurt) {
        double midY = by + h * 0.52;
        double precess = spin * 0.28;
        int tailSegs = 22;

        for (int o = 0; o < ORBIT_CFG.length; o++) {
            double[] cfg = ORBIT_CFG[o];
            double tilt = cfg[0];
            double yaw = cfg[1] + precess * (o == 1 ? -0.6 : 0.8);
            double rad = r * cfg[2] * (1.0 + hurt * 0.12);
            double spd = cfg[3];
            double phase = cfg[4];
            double ct = Math.cos(tilt), st = Math.sin(tilt);
            double cy0 = Math.cos(yaw), sy0 = Math.sin(yaw);
            int cHead = o == 0 ? col1 : (o == 1 ? col2 : lerp(col1, col2, 0.5f));
            int cTail = o == 0 ? col2 : (o == 1 ? col1 : lerp(col2, col1, 0.15f));

            // Batched 40-segment tilted orbital track (1 draw call instead of 40)
            float trackW = Math.max(0.75f, 1.05f * sc);
            int trackCol = fade(cHead, 0.19f + 0.10f * hurt);
            int runLen = 0;
            boolean closed = true;
            for (int i = 0; i <= 40; i++) {
                double a = i * (Math.PI / 20.0);
                double x = Math.cos(a) * rad, z = Math.sin(a) * rad;
                double oy = z * st, zt = z * ct;
                if (projectInto(bx + x * cy0 - zt * sy0, midY + oy, bz + x * sy0 + zt * cy0, pA)) {
                    ringPts[runLen++] = pA[0];
                    ringPts[runLen++] = pA[1];
                } else {
                    closed = false;
                    if (runLen >= 4) c.batchPolyline(trackW, trackCol, ringPts, runLen, false);
                    runLen = 0;
                }
            }
            if (runLen >= 4) c.batchPolyline(trackW, trackCol, ringPts, closed ? runLen - 2 : runLen, closed);

            // Smooth gradient comet trail behind the energy core
            double headAngle = spin * spd + phase;
            double dir = spd >= 0 ? 1.0 : -1.0;
            boolean hasPrev = false;
            float px0 = 0, py0 = 0;
            for (int t = tailSegs; t >= 0; t--) {
                double a = headAngle - dir * t * 0.105;
                double x = Math.cos(a) * rad, z = Math.sin(a) * rad;
                double oy = z * st, zt = z * ct;
                boolean ok = projectInto(bx + x * cy0 - zt * sy0, midY + oy, bz + x * sy0 + zt * cy0, pA);
                float k = 1f - t / (float) tailSegs;
                if (ok && hasPrev) {
                    int tc = lerp(cTail, cHead, k);
                    float w = Math.clamp(focal * 0.052f * sc / pA[2], 1.1f, 11f) * (0.18f + 0.82f * k);
                    float alpha = k * k;
                    c.line(w * 2.9f, fade(tc, 0.18f * alpha), px0, py0, pA[0], pA[1]);
                    c.line(w, fade(tc, 0.90f * alpha), px0, py0, pA[0], pA[1]);
                    c.line(Math.max(0.65f, w * 0.36f), fade(0xFFFFFFFF, 0.78f * alpha * k), px0, py0, pA[0], pA[1]);
                }
                hasPrev = ok;
                px0 = pA[0];
                py0 = pA[1];
            }

            // Luminous planet/energy core (headAngle is already in pA from t==0 when ok!)
            if (hasPrev) {
                float pulse = 1.0f + 0.10f * (float) Math.sin(spin * 4.2 + o * 2.1) + hurt * 0.28f;
                float coreR = Math.clamp(focal * 0.095f * sc / pA[2], 4.2f, 24f) * pulse;
                c.glow(pA[0], pA[1], coreR * 2.3f, fade(cHead, 0.42f + 0.20f * hurt));
                c.glow(pA[0], pA[1], coreR * 1.35f, fade(lerp(cHead, cTail, 0.35f), 0.52f));
                c.orbit(pA[0], pA[1], coreR * 1.05f, coreR * 0.48f, (float) (spin * 2.4 + o), 0f, (float) (Math.PI * 2),
                        Math.max(0.8f, coreR * 0.10f), fade(lerp(cHead, 0xFFFFFFFF, 0.45f), 0.65f));
                ParticleFx.draw(c, ParticleFx.ORB, pA[0], pA[1], coreR * 0.92f, 0f, fade(cHead, 0.98f), 1.15f);
                ParticleFx.draw(c, ParticleFx.STAR, pA[0], pA[1], coreR * 0.78f, (float) (spin * 2.2 + o * 1.1),
                        fade(0xFFFFFFFF, 0.82f), 0.85f);
            }
        }
    }

    /** Mode 17: Holographic 3D cyber lock reticle with counter-rotating segmented arcs, corner brackets and pulsing markers. */
    private static void espReticle(Canvas c, double bx, double by, double bz, double h, double r, float sc, int col1, int col2, float hurt) {
        double pulse = 0.5 + 0.5 * Math.sin(spin * 3.0);
        double breathe = 1.0 + 0.05 * Math.sin(spin * 2.4) + hurt * 0.12;
        double gy = by + 0.045;
        double gRad = r * breathe;

        if (projectInto(bx, gy, bz, pA)) {
            c.glow(pA[0], pA[1], Math.clamp(focal * (float) gRad * 1.25f / pA[2], 12f, 180f),
                    fade(col1, 0.18f + 0.22f * hurt));
        }
        fillWorldCircleXYZ(c, bx, gy, bz, gRad * 0.96, fade(col1, 0.08f + 0.06f * (float) pulse));

        float wMain = Math.max(1.2f, 2.0f * sc * (1f + hurt * 0.3f));
        for (int i = 0; i < 3; i++) {
            double start = spin * 1.15 + i * (Math.PI * 2.0 / 3.0);
            int col = lerp(col1, col2, i / 2f);
            if (fillWorldArcBuf(bx, gy, bz, gRad * 1.08, start, Math.PI * 0.44, 14)) {
                c.batchPolyline(wMain * 2.3f, fade(col, 0.22f), arcBuf, 30, false);
                c.batchPolyline(wMain, fade(col, 0.94f), arcBuf, 30, false);
                c.batchPolyline(Math.max(0.65f, wMain * 0.36f), fade(0xFFFFFFFF, 0.72f), arcBuf, 30, false);
            }
        }
        for (int i = 0; i < 4; i++) {
            double start = -spin * 1.65 + i * (Math.PI * 0.5);
            int col = lerp(col2, col1, i / 3f);
            if (fillWorldArcBuf(bx, gy, bz, gRad * 0.84, start, Math.PI * 0.29, 10)) {
                c.batchPolyline(wMain * 1.9f, fade(col, 0.18f), arcBuf, 22, false);
                c.batchPolyline(wMain * 0.82f, fade(col, 0.88f), arcBuf, 22, false);
            }
        }
        // Batch 24 calibration ticks into 2 draw calls (major + minor)
        int majN = 0, minN = 0;
        for (int i = 0; i < 24; i++) {
            double a = i * (Math.PI * 2.0 / 24.0) + spin * 0.45;
            double ca = Math.cos(a), sa = Math.sin(a);
            boolean major = i % 6 == 0;
            double inR = gRad * (major ? 0.66 : 0.74);
            double outR = gRad * (major ? 0.80 : 0.79);
            if (projectInto(bx + ca * inR, gy, bz + sa * inR, pA) && projectInto(bx + ca * outR, gy, bz + sa * outR, pB)) {
                if (major) {
                    int off = majN++ * 4;
                    segBuf[off] = pA[0]; segBuf[off + 1] = pA[1]; segBuf[off + 2] = pB[0]; segBuf[off + 3] = pB[1];
                } else {
                    int off = minN++ * 4;
                    arcBuf[off] = pA[0]; arcBuf[off + 1] = pA[1]; arcBuf[off + 2] = pB[0]; arcBuf[off + 3] = pB[1];
                }
            }
        }
        if (minN > 0) c.batchSegments(0.95f, fade(col1, 0.38f), arcBuf, minN);
        if (majN > 0) c.batchSegments(1.55f, fade(lerp(col2, 0xFFFFFFFF, 0.35f), (float) (0.72 + 0.28 * pulse)), segBuf, majN);

        for (int i = 0; i < 4; i++) {
            double a = -spin * 0.65 + i * (Math.PI * 0.5);
            double ca = Math.cos(a), sa = Math.sin(a);
            double mr = gRad * (1.20 + 0.05 * pulse);
            if (projectInto(bx + ca * mr, gy, bz + sa * mr, pA)) {
                int col = i % 2 == 0 ? col1 : col2;
                float sz = Math.clamp(focal * 0.058f * sc / pA[2], 2.6f, 13f) * (0.85f + 0.25f * (float) pulse);
                c.glow(pA[0], pA[1], sz * 2.1f, fade(col, 0.42f + 0.22f * hurt));
                polyBuf[0] = pA[0]; polyBuf[1] = pA[1] - sz;
                polyBuf[2] = pA[0] + sz * 0.72f; polyBuf[3] = pA[1];
                polyBuf[4] = pA[0]; polyBuf[5] = pA[1] + sz;
                polyBuf[6] = pA[0] - sz * 0.72f; polyBuf[7] = pA[1];
                c.fillPolyCount(fade(col, 0.94f), polyBuf, 8);
                float isz = sz * 0.46f;
                polyBuf[0] = pA[0]; polyBuf[1] = pA[1] - isz;
                polyBuf[2] = pA[0] + isz * 0.72f; polyBuf[3] = pA[1];
                polyBuf[4] = pA[0]; polyBuf[5] = pA[1] + isz;
                polyBuf[6] = pA[0] - isz * 0.72f; polyBuf[7] = pA[1];
                c.fillPolyCount(fade(0xFFFFFFFF, 0.92f), polyBuf, 8);
                ParticleFx.draw(c, ParticleFx.CRYSTAL, pA[0], pA[1], sz * 0.9f, (float) (spin * 1.8),
                        fade(lerp(col, 0xFFFFFFFF, 0.35f), 0.55f + 0.30f * (float) pulse), 0.75f);
            }
            segmentXYZ(c, bx + ca * (gRad * 1.11), gy, bz + sa * (gRad * 1.11),
                    bx + ca * (mr - 0.04), gy, bz + sa * (mr - 0.04), 1.1f, fade(i % 2 == 0 ? col1 : col2, 0.70f));
        }

        double torsoY = by + h * (0.52 + 0.08 * Math.sin(spin * 1.8));
        double tRad = gRad * 0.88;
        for (int i = 0; i < 2; i++) {
            worldArcXYZ(c, bx, torsoY, bz, tRad, -spin * 2.0 + i * Math.PI, Math.PI * 0.58, wMain * 0.75f, fade(lerp(col2, col1, i), 0.74f), 14);
        }

        if (projectInto(bx, by + h * 0.52, bz, pA)) {
            float halfW = Math.clamp(focal * (float) (r * 0.76) / pA[2], 12f, 140f) * (float) (1.0 + 0.03 * Math.sin(spin * 2.6) + hurt * 0.14);
            float halfH = Math.clamp(focal * (float) (h * 0.56 * sc) / pA[2], 16f, 190f) * (1f + hurt * 0.10f);
            float arm = Math.min(halfW, halfH) * 0.36f;
            float stroke = Math.max(1.5f, Math.min(halfW, halfH) * 0.055f);
            for (int i = 0; i < 4; i++) {
                float[] k = RETICLE_CORNERS[i];
                float bx0 = pA[0] + k[0] * halfW;
                float by0 = pA[1] + k[1] * halfH;
                float hx = bx0 + k[2] * arm;
                float vy = by0 + k[3] * arm;
                int col = lerp(col1, col2, i / 3f);
                c.glow(bx0, by0, stroke * 5.2f, fade(col, 0.34f + 0.24f * hurt));
                VisualFx.glowLine(c, bx0, by0, hx, by0, stroke, col, 0.96f);
                VisualFx.glowLine(c, bx0, by0, bx0, vy, stroke, col, 0.96f);
                float ox = bx0 + k[0] * (stroke * 2.4f);
                float oy = by0 + k[1] * (stroke * 2.4f);
                c.glow(ox, oy, stroke * (2.6f + (float) pulse * 1.1f), fade(lerp(col, 0xFFFFFFFF, 0.35f), 0.75f));
            }
        }
    }

    private static boolean fillWorldArcBuf(double cx3, double cy3, double cz3, double r, double startAngle, double sweep, int steps) {
        for (int i = 0; i <= steps; i++) {
            double a = startAngle + sweep * i / steps;
            if (!projectInto(cx3 + Math.cos(a) * r, cy3, cz3 + Math.sin(a) * r, pA)) return false;
            arcBuf[i * 2] = pA[0];
            arcBuf[i * 2 + 1] = pA[1];
        }
        return true;
    }

    private static void worldArcXYZ(Canvas c, double cx3, double cy3, double cz3, double r, double startAngle, double sweep, float w, int col, int steps) {
        if (steps < 2 || ((col >>> 24) & 0xFF) <= 2) return;
        if (fillWorldArcBuf(cx3, cy3, cz3, r, startAngle, sweep, steps)) {
            c.batchPolyline(w, col, arcBuf, (steps + 1) * 2, false);
        }
    }

    private static void neonBuf(Canvas c, double width, int col, float alpha, float[] xy, int floatCount, float depth) {
        float w = Math.clamp((float) (focal * width / depth), 0.8f, 5f);
        c.batchPolyline(w * 3.2f, fade(col, 0.2f * alpha), xy, floatCount, false);
        c.batchPolyline(w, fade(col, alpha), xy, floatCount, false);
    }

    private static void neonSeg(Canvas c, double width, int col, float alpha,
                                double ax, double ay, double az, double bx, double by, double bz) {
        if (!projectInto(ax, ay, az, pA) || !projectInto(bx, by, bz, pB)) return;
        float w = Math.clamp((float) (focal * width / pB[2]), 0.8f, 5f);
        c.line(w * 3.2f, fade(col, 0.2f * alpha), pA[0], pA[1], pB[0], pB[1]);
        c.line(w, fade(col, alpha), pA[0], pA[1], pB[0], pB[1]);
    }

    private static void orbXYZ(Canvas c, double ax, double ay, double az, double size, int col, float alpha) {
        if (!projectInto(ax, ay, az, pA)) return;
        float r = Math.clamp((float) (focal * size / pA[2]), 1.2f, 16f);
        c.glow(pA[0], pA[1], r * 3, fade(col, 0.65f * alpha));
        c.rect(pA[0] - r * 0.7f, pA[1] - r * 0.7f, r * 1.4f, r * 1.4f, r * 0.7f, fade(col, alpha));
        c.rect(pA[0] - r * 0.35f, pA[1] - r * 0.35f, r * 0.7f, r * 0.7f, r * 0.35f, fade(0xFFFFFFFF, alpha));
    }

    private static void atom(Canvas c, double mx, double my, double mz, double r, float sc, int col1, int col2) {
        double yaw = spin * 0.35;
        double cy0 = Math.cos(yaw), sy0 = Math.sin(yaw);
        for (int o = 0; o < 3; o++) {
            double tilt = ATOM_TILTS[o];
            double ct = Math.cos(tilt), st = Math.sin(tilt);
            int ringCol = fade(lerp(col1, col2, o / 2f), 0.25f);
            // Batched 40-segment orbital track (1 draw call instead of 40)
            int runLen = 0;
            boolean closed = true;
            for (int i = 0; i <= 40; i++) {
                double a = i * (Math.PI / 20.0);
                double x = Math.cos(a) * r, sa = Math.sin(a);
                double y = sa * st * r, z = sa * ct * r;
                if (projectInto(mx + x * cy0 - z * sy0, my + y, mz + x * sy0 + z * cy0, pA)) {
                    ringPts[runLen++] = pA[0];
                    ringPts[runLen++] = pA[1];
                } else {
                    closed = false;
                    if (runLen >= 4) c.batchPolyline(1f, ringCol, ringPts, runLen, false);
                    runLen = 0;
                }
            }
            if (runLen >= 4) c.batchPolyline(1f, ringCol, ringPts, closed ? runLen - 2 : runLen, closed);

            double head = spin * 2.6 + o * 2.1;
            for (int t = 14; t >= 1; t--) {
                float k = 1 - t / 15f;
                double a0 = head - t * 0.12, a1 = head - (t - 1) * 0.12;
                double x0 = Math.cos(a0) * r, sa0 = Math.sin(a0), y0 = sa0 * st * r, z0 = sa0 * ct * r;
                double x1 = Math.cos(a1) * r, sa1 = Math.sin(a1), y1 = sa1 * st * r, z1 = sa1 * ct * r;
                neonSeg(c, 0.022 * sc * k, lerp(col2, col1, k), k,
                        mx + x0 * cy0 - z0 * sy0, my + y0, mz + x0 * sy0 + z0 * cy0,
                        mx + x1 * cy0 - z1 * sy0, my + y1, mz + x1 * sy0 + z1 * cy0);
            }
            double xh = Math.cos(head) * r, sah = Math.sin(head), yh = sah * st * r, zh = sah * ct * r;
            orbXYZ(c, mx + xh * cy0 - zh * sy0, my + yh, mz + xh * sy0 + zh * cy0, 0.05 * sc, col1, 1);
        }
    }

    private static void helix(Canvas c, double bx, double by, double bz, double h, double r, float sc, int col1, int col2) {
        final int balls = 26;
        for (int strand = 0; strand < 2; strand++) {
            for (int i = 0; i < balls; i++) {
                double f = (i / (double) balls + spin * 0.12) % 1;
                double a = f * Math.PI * 4 + spin * 1.2 + strand * Math.PI;
                float alpha = (float) Math.min(1, Math.sin(f * Math.PI) * 2.2);
                int col = lerp(col1, col2, (float) (0.5 + 0.5 * Math.sin(f * Math.PI * 2 + spin + strand * Math.PI)));
                orbXYZ(c, bx + Math.cos(a) * r, by + f * h * 1.05, bz + Math.sin(a) * r, 0.03 * sc, col, alpha);
            }
        }
    }

    private static void sigil(Canvas c, double cx3, double cy3, double cz3, double r, int col1, int col2, float hurt) {
        double turn = spin * 0.6, width = 0.014 * (1 + hurt);
        if (projectInto(cx3, cy3, cz3, pA))
            c.glow(pA[0], pA[1], Math.clamp((float) (focal * r / pA[2]), 8f, 260f), fade(col1, 0.14f + 0.3f * hurt));

        for (int ri = 0; ri < 3; ri++) {
            double ring = ri == 0 ? r : (ri == 1 ? r * 0.86 : r * 0.4);
            for (int part = 0; part < 6; part++) {
                boolean ok = true;
                float depth = 1f;
                for (int i = 0; i <= 8 && ok; i++) {
                    double a = (part * 8 + i) * (Math.PI / 24.0) + turn;
                    if (!projectInto(cx3 + Math.cos(a) * ring, cy3, cz3 + Math.sin(a) * ring, pA)) ok = false;
                    else { arcBuf[i * 2] = pA[0]; arcBuf[i * 2 + 1] = pA[1]; depth = pA[2]; }
                }
                if (ok) neonBuf(c, width, lerp(col1, col2, 1 - Math.abs(part - 3) / 3f), 0.95f, arcBuf, 18, depth);
            }
        }
        // Batch all 36 radial divisions into a single draw call
        int segN = 0;
        for (int i = 0; i < 36; i++) {
            double a = i * (Math.PI / 18.0) + turn;
            double ca = Math.cos(a), sa = Math.sin(a);
            double ir = i % 3 == 0 ? r * 0.86 : r * 0.93;
            if (projectInto(cx3 + ca * ir, cy3, cz3 + sa * ir, pA) && projectInto(cx3 + ca * r, cy3, cz3 + sa * r, pB)) {
                int off = segN++ * 4;
                segBuf[off] = pA[0]; segBuf[off + 1] = pA[1]; segBuf[off + 2] = pB[0]; segBuf[off + 3] = pB[1];
            }
        }
        if (segN > 0) c.batchSegments(1.2f, fade(col2, 0.8f), segBuf, segN);

        double star = -spin * 0.9;
        double r86 = r * 0.86;
        for (int t = 0; t < 2; t++) {
            boolean ok = true;
            float depth = 1f;
            for (int i = 0; i <= 3 && ok; i++) {
                double a = star + t * Math.PI / 3 + i * Math.PI * 2 / 3;
                if (!projectInto(cx3 + Math.cos(a) * r86, cy3, cz3 + Math.sin(a) * r86, pA)) ok = false;
                else { arcBuf[i * 2] = pA[0]; arcBuf[i * 2 + 1] = pA[1]; depth = pA[2]; }
            }
            if (ok) neonBuf(c, width, t == 0 ? col1 : col2, 0.95f, arcBuf, 8, depth);
        }
        for (int i = 0; i < 6; i++) {
            double a = star + i * Math.PI / 3;
            orbXYZ(c, cx3 + Math.cos(a) * r86, cy3, cz3 + Math.sin(a) * r86, 0.03 * (1 + hurt), i % 2 == 0 ? col1 : col2, 1);
        }
    }

    private static void box(Canvas c, double bx, double by, double bz, double h, double r, float sc, int col1, int col2, float hurt) {
        double squeeze = 1 - 0.09 * (0.5 + 0.5 * Math.sin(spin * 2.5)), turn = spin * 1.1;
        double half = r * squeeze * 1.414, height = h * 1.08 * squeeze * (1 + 0.14 * hurt), bottom = by + (h - height) / 2;
        for (int i = 0; i < 8; i++) {
            double a = turn + (i % 4) * Math.PI / 2 + Math.PI / 4;
            boxX[i] = bx + Math.cos(a) * half;
            boxY[i] = bottom + (i < 4 ? 0 : height);
            boxZ[i] = bz + Math.sin(a) * half;
            cornerOk[i] = projectInto(boxX[i], boxY[i], boxZ[i], pA);
            cornerSX[i] = pA[0]; cornerSY[i] = pA[1]; cornerSZ[i] = pA[2];
        }
        double width = 0.012 * (1 + hurt);
        int midCol = lerp(col1, col2, 0.5f);
        for (int i = 0; i < 4; i++) {
            int next = (i + 1) % 4;
            if (cornerOk[i] && cornerOk[next]) {
                float w = Math.clamp((float) (focal * width / cornerSZ[next]), 0.8f, 5f);
                c.line(w * 3.2f, fade(col1, 0.19f), cornerSX[i], cornerSY[i], cornerSX[next], cornerSY[next]);
                c.line(w, fade(col1, 0.95f), cornerSX[i], cornerSY[i], cornerSX[next], cornerSY[next]);
            }
            if (cornerOk[i + 4] && cornerOk[next + 4]) {
                float w = Math.clamp((float) (focal * width / cornerSZ[next + 4]), 0.8f, 5f);
                c.line(w * 3.2f, fade(col2, 0.19f), cornerSX[i + 4], cornerSY[i + 4], cornerSX[next + 4], cornerSY[next + 4]);
                c.line(w, fade(col2, 0.95f), cornerSX[i + 4], cornerSY[i + 4], cornerSX[next + 4], cornerSY[next + 4]);
            }
            if (cornerOk[i] && cornerOk[i + 4]) {
                float w = Math.clamp((float) (focal * width / cornerSZ[i + 4]), 0.8f, 5f);
                c.line(w * 3.2f, fade(midCol, 0.19f), cornerSX[i], cornerSY[i], cornerSX[i + 4], cornerSY[i + 4]);
                c.line(w, fade(midCol, 0.95f), cornerSX[i], cornerSY[i], cornerSX[i + 4], cornerSY[i + 4]);
            }
        }
        double osz = 0.028 * sc * (1 + hurt);
        for (int i = 0; i < 8; i++) {
            if (!cornerOk[i]) continue;
            float rr = Math.clamp((float) (focal * osz / cornerSZ[i]), 1.2f, 16f);
            int cc = i < 4 ? col1 : col2;
            c.glow(cornerSX[i], cornerSY[i], rr * 3, fade(cc, 0.65f));
            c.rect(cornerSX[i] - rr * 0.7f, cornerSY[i] - rr * 0.7f, rr * 1.4f, rr * 1.4f, rr * 0.7f, fade(cc, 1f));
            c.rect(cornerSX[i] - rr * 0.35f, cornerSY[i] - rr * 0.35f, rr * 0.7f, rr * 0.7f, rr * 0.35f, 0xFFFFFFFF);
        }
    }

    /** Two crossing tilted loops of links; neighbouring links are turned by 90 degrees. */
    private static void chains(Canvas c, double mx, double my, double mz, double h, double r, int col1, int col2) {
        r = Math.max(r, 0.35);
        double tilt = h * 0.3;
        int links = Math.max(16, (int) (Math.PI * 2 * Math.hypot(r, tilt * 0.7) / 0.13));
        for (int chain = 0; chain < 2; chain++) {
            double side = chain == 0 ? 1 : -1;
            for (int i = 0; i < links; i++) {
                double a = Math.PI * 2 * i / links + spin * side;
                double ca = Math.cos(a), sa = Math.sin(a);
                double atX = mx + ca * r, atY = my + ca * tilt * side, atZ = mz + sa * r;
                double alX = -sa * r, alY = -sa * tilt * side, alZ = ca * r;
                double alLen = Math.sqrt(alX * alX + alY * alY + alZ * alZ);
                if (alLen > 1e-6) { alX /= alLen; alY /= alLen; alZ /= alLen; }
                double acX, acY, acZ;
                if ((i & 1) == 0) {
                    acX = ca; acY = 0; acZ = sa;
                } else {
                    // along x (ca, 0, sa)
                    acX = alY * sa;
                    acY = alZ * ca - alX * sa;
                    acZ = -alY * ca;
                    double acLen = Math.sqrt(acX * acX + acY * acY + acZ * acZ);
                    if (acLen > 1e-6) { acX /= acLen; acY /= acLen; acZ /= acLen; }
                }
                float depth = 1;
                boolean ok = true;
                for (int j = 0; j <= 10 && ok; j++) {
                    double u = Math.PI * 2 * j / 10;
                    double cu = Math.cos(u) * 0.09, su = Math.sin(u) * 0.045;
                    if (!projectInto(atX + alX * cu + acX * su, atY + alY * cu + acY * su, atZ + alZ * cu + acZ * su, pA)) ok = false;
                    else { arcBuf[j * 2] = pA[0]; arcBuf[j * 2 + 1] = pA[1]; depth = pA[2]; }
                }
                if (!ok) continue;
                int col = lerp(col1, col2, (float) ((sa + 1) * 0.5));
                float width = Math.clamp(focal * 0.018f / depth, 1f, 4f);
                c.batchPolyline(width * 3, fade(col, 0.22f), arcBuf, 22, true);
                c.batchPolyline(width, fade(col, 0.95f), arcBuf, 22, true);
            }
        }
    }

    /** Jagged bolts that are regenerated a few times per second. */
    private static void lightning(Canvas c, double bx, double by, double bz, double h, double r, int col1, int col2, float hurt, float speed) {
        long frame = System.currentTimeMillis() / (long) (140 / Math.max(0.5f, speed));
        int bolts = hurt > 0 ? 10 : 6;
        for (int b = 0; b < bolts; b++) {
            rngState[0] = frame * 31L + b * 7919L;
            double a = nextRand(rngState) * Math.PI * 2, turn = (nextRand(rngState) - 0.5) * 3;
            double y0 = nextRand(rngState) * h, y1 = nextRand(rngState) * h;
            float depth = 1;
            boolean ok = true;
            for (int i = 0; i <= 8 && ok; i++) {
                double t = i / 8.0, j = i == 0 || i == 8 ? 0 : 0.11;
                double ang = a + turn * t, rad = r + (nextRand(rngState) - 0.5) * j * 2;
                double py = by + y0 + (y1 - y0) * t + (nextRand(rngState) - 0.5) * j * 2;
                if (!projectInto(bx + Math.cos(ang) * rad, py, bz + Math.sin(ang) * rad, pA)) ok = false;
                else { arcBuf[i * 2] = pA[0]; arcBuf[i * 2 + 1] = pA[1]; depth = pA[2]; }
            }
            if (!ok) continue;
            int col = lerp(col1, col2, (float) b / bolts);
            float width = Math.clamp(focal * 0.014f / depth, 0.8f, 3.5f) * (1 + hurt);
            c.batchPolyline(width * 5, fade(col, 0.16f), arcBuf, 18, false);
            c.batchPolyline(width * 2.2f, fade(col, 0.6f), arcBuf, 18, false);
            c.batchPolyline(width * 0.8f, fade(0xFFFFFFFF, 0.95f), arcBuf, 18, false);
        }
    }

    /** Pre-computes and projects the 8 corners of an axis-aligned box with zero allocations. */
    private static void setupBoxCorners(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        for (int i = 0; i < 8; i++) {
            double x = (i & 1) == 0 ? minX : maxX;
            double y = (i & 2) == 0 ? minY : maxY;
            double z = (i & 4) == 0 ? minZ : maxZ;
            boxX[i] = x; boxY[i] = y; boxZ[i] = z;
            cornerOk[i] = projectInto(x, y, z, pA);
            cornerSX[i] = pA[0]; cornerSY[i] = pA[1]; cornerSZ[i] = pA[2];
        }
        frontBuf[0] = eyeX < minX; frontBuf[1] = eyeX > maxX;
        frontBuf[2] = eyeY < minY; frontBuf[3] = eyeY > maxY;
        frontBuf[4] = eyeZ < minZ; frontBuf[5] = eyeZ > maxZ;
    }

    /** Glowing optical custom hitboxes for visible entities. */
    private static void hitboxes(Canvas c, Minecraft mc, float pt, double time, boolean opt, double maxDistSq) {
        var m = Modules.HITBOX;
        int mode = m.getInt("mode", 0);
        int colMode = m.getInt("color", 0);
        float fill = m.getFloat("fill", 14f) / 100f;
        float width = m.getFloat("width", 1.8f);
        boolean eyeLine = m.getBool("eye", true);
        boolean hurtFlash = m.getBool("hurt", true);
        boolean showPlayers = m.get("players").on();
        boolean showMobs = m.get("mobs").on();
        double limitSq = Math.min(48.0 * 48.0, maxDistSq);

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity e) || e == mc.player || e.isInvisible() || !e.isAlive()) continue;
            boolean wanted = e instanceof Player ? showPlayers : e instanceof Mob && showMobs;
            if (!wanted) continue;
            Vec3 renderPos = e.getPosition(pt);
            double ex = renderPos.x, ey0 = renderPos.y, ez = renderPos.z;
            if (!Optimizer.withinDistanceSq(ex, ey0 + e.getBbHeight() * 0.5, ez, limitSq)) continue;
            if (opt && !Optimizer.inFrustum(ex, ey0 + e.getBbHeight() * 0.5, ez, Math.max(1.8, e.getBbHeight()))) continue;
            if (!mc.player.hasLineOfSight(e)) continue;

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

            AABB rawBox = e.getBoundingBox();
            Vec3 curPos = e.position();
            double ox = renderPos.x - curPos.x, oy = renderPos.y - curPos.y, oz = renderPos.z - curPos.z;
            double minX = rawBox.minX + ox, minY = rawBox.minY + oy, minZ = rawBox.minZ + oz;
            double maxX = rawBox.maxX + ox, maxY = rawBox.maxY + oy, maxZ = rawBox.maxZ + oz;
            setupBoxCorners(minX, minY, minZ, maxX, maxY, maxZ);

            if (fill > 0.005f) {
                float fa = fill * (mode == 3 ? 0.6f : 1f) * (1f + 0.65f * hurt);
                for (int f = 0; f < 6; f++) {
                    if (!frontBuf[f]) continue;
                    int[] fi = BOX_FACES[f];
                    if (!cornerOk[fi[0]] || !cornerOk[fi[1]] || !cornerOk[fi[2]] || !cornerOk[fi[3]]) continue;
                    polyBuf[0] = cornerSX[fi[0]]; polyBuf[1] = cornerSY[fi[0]];
                    polyBuf[2] = cornerSX[fi[1]]; polyBuf[3] = cornerSY[fi[1]];
                    polyBuf[4] = cornerSX[fi[2]]; polyBuf[5] = cornerSY[fi[2]];
                    polyBuf[6] = cornerSX[fi[3]]; polyBuf[7] = cornerSY[fi[3]];
                    int fc1 = fade(colBot, fa * 0.90f), fc2 = fade(colTop, fa * 0.55f);
                    if (f == 2) fc2 = fc1;
                    if (f == 3) fc1 = fc2;
                    c.polyCount(fc1, fc2, polyBuf, 8);
                }
            }

            // Collect all visible projected edges once into segBuf for batched passes
            if (mode == 1) { // Corners: tactical glowing L-brackets + faint frame
                for (int i = 0; i < 8; i++) {
                    for (int bit = 1; bit <= 4; bit <<= 1) {
                        if ((i & bit) != 0) continue;
                        int j = i | bit;
                        if (!cornerOk[i] || !cornerOk[j]) continue;
                        int ec = lerp(colBot, colTop, ((i & 2) != 0 && (j & 2) != 0) ? 1f : ((i & 2) != 0 || (j & 2) != 0) ? 0.5f : 0f);
                        c.line(Math.max(0.7f, width * 0.45f), fade(ec, 0.24f), cornerSX[i], cornerSY[i], cornerSX[j], cornerSY[j]);
                    }
                }
                double arm = 0.26;
                float bw = Math.max(1.1f, width * 0.95f);
                for (int i = 0; i < 8; i++) {
                    if (!cornerOk[i]) continue;
                    int ec = ((i & 2) != 0) ? colTop : colBot;
                    for (int bit = 1; bit <= 4; bit <<= 1) {
                        int j = i ^ bit;
                        double tx = boxX[i] + (boxX[j] - boxX[i]) * arm;
                        double ty = boxY[i] + (boxY[j] - boxY[i]) * arm;
                        double tz = boxZ[i] + (boxZ[j] - boxZ[i]) * arm;
                        if (projectInto(tx, ty, tz, pB))
                            VisualFx.glowLine(c, cornerSX[i], cornerSY[i], pB[0], pB[1], bw, ec, 0.95f);
                    }
                }
            } else if (mode == 3) { // Minimal
                for (int i = 0; i < 8; i++) {
                    for (int bit = 1; bit <= 4; bit <<= 1) {
                        if ((i & bit) != 0) continue;
                        int j = i | bit;
                        if (!cornerOk[i] || !cornerOk[j]) continue;
                        int ec = lerp(colBot, colTop, ((i & 2) != 0 && (j & 2) != 0) ? 1f : ((i & 2) != 0 || (j & 2) != 0) ? 0.5f : 0f);
                        c.line(width * 1.9f, fade(ec, 0.22f), cornerSX[i], cornerSY[i], cornerSX[j], cornerSY[j]);
                        c.line(Math.max(0.8f, width * 0.72f), fade(ec, 0.92f), cornerSX[i], cornerSY[i], cornerSX[j], cornerSY[j]);
                    }
                }
            } else { // Neon (0) & Hologram (2): colored edges + batched single white-hot core pass
                int whiteN = 0;
                float aOuter = 0.16f + 0.12f * hurt;
                for (int i = 0; i < 8; i++) {
                    for (int bit = 1; bit <= 4; bit <<= 1) {
                        if ((i & bit) != 0) continue;
                        int j = i | bit;
                        if (!cornerOk[i] || !cornerOk[j]) continue;
                        int ec = lerp(colBot, colTop, ((i & 2) != 0 && (j & 2) != 0) ? 1f : ((i & 2) != 0 || (j & 2) != 0) ? 0.5f : 0f);
                        c.line(width * 3.0f, fade(ec, aOuter), cornerSX[i], cornerSY[i], cornerSX[j], cornerSY[j]);
                        c.line(width * 1.6f, fade(ec, 0.44f), cornerSX[i], cornerSY[i], cornerSX[j], cornerSY[j]);
                        c.line(width * 0.85f, fade(ec, 0.96f), cornerSX[i], cornerSY[i], cornerSX[j], cornerSY[j]);
                        int off = whiteN++ * 4;
                        segBuf[off] = cornerSX[i]; segBuf[off + 1] = cornerSY[i];
                        segBuf[off + 2] = cornerSX[j]; segBuf[off + 3] = cornerSY[j];
                    }
                }
                if (whiteN > 0) c.batchSegments(Math.max(0.65f, width * 0.34f), fade(0xFFFFFFFF, 0.72f), segBuf, whiteN);

                if (mode == 2) {
                    double scanPhase = 0.5 + 0.5 * Math.sin(time * 2.4 + e.getId() * 0.7);
                    double sy = minY + (maxY - minY) * scanPhase;
                    int sc = lerp(colBot, colTop, (float) scanPhase);
                    boolean o0 = projectInto(minX, sy, minZ, pA);
                    boolean o1 = projectInto(maxX, sy, minZ, pB);
                    boolean o2 = projectInto(maxX, sy, maxZ, pC);
                    boolean o3 = projectInto(minX, sy, maxZ, pD);
                    float sw = Math.max(1.1f, width * 0.85f);
                    if (o0 && o1) VisualFx.glowLine(c, pA[0], pA[1], pB[0], pB[1], sw, sc, 0.92f);
                    if (o1 && o2) VisualFx.glowLine(c, pB[0], pB[1], pC[0], pC[1], sw, sc, 0.92f);
                    if (o2 && o3) VisualFx.glowLine(c, pC[0], pC[1], pD[0], pD[1], sw, sc, 0.92f);
                    if (o3 && o0) VisualFx.glowLine(c, pD[0], pD[1], pA[0], pA[1], sw, sc, 0.92f);
                }
            }

            if (eyeLine) {
                double eH = e.getEyeHeight();
                double ey = minY + eH;
                boolean o0 = projectInto(minX, ey, minZ, pA);
                boolean o1 = projectInto(maxX, ey, minZ, pB);
                boolean o2 = projectInto(maxX, ey, maxZ, pC);
                boolean o3 = projectInto(minX, ey, maxZ, pD);
                int eyeN = 0;
                if (o0 && o1) { int o = eyeN++ * 4; segBuf[o] = pA[0]; segBuf[o + 1] = pA[1]; segBuf[o + 2] = pB[0]; segBuf[o + 3] = pB[1]; }
                if (o1 && o2) { int o = eyeN++ * 4; segBuf[o] = pB[0]; segBuf[o + 1] = pB[1]; segBuf[o + 2] = pC[0]; segBuf[o + 3] = pC[1]; }
                if (o2 && o3) { int o = eyeN++ * 4; segBuf[o] = pC[0]; segBuf[o + 1] = pC[1]; segBuf[o + 2] = pD[0]; segBuf[o + 3] = pD[1]; }
                if (o3 && o0) { int o = eyeN++ * 4; segBuf[o] = pD[0]; segBuf[o + 1] = pD[1]; segBuf[o + 2] = pA[0]; segBuf[o + 3] = pA[1]; }
                if (eyeN > 0) c.batchSegments(Math.max(0.9f, width * 0.6f), fade(0xFFFF3B5C, 0.78f), segBuf, eyeN);

                Vec3 look = e.getViewVector(pt);
                if (projectInto(ex, ey0 + eH, ez, pA) && projectInto(ex + look.x * 0.85, ey0 + eH + look.y * 0.85, ez + look.z * 0.85, pB)) {
                    VisualFx.glowLine(c, pA[0], pA[1], pB[0], pB[1], Math.max(1.0f, width * 0.65f), 0xFF38BDF8, 0.90f);
                }
            }
        }
    }

    private static int custom(Module m) {
        return 0xFF000000 | (int) m.get("r").value << 16 | (int) m.get("g").value << 8 | (int) m.get("b").value;
    }

    // ==================== JUMP CIRCLE ====================
    private static void jumpCircles(Canvas c, double time, boolean opt, double maxDistSq) {
        var m = Modules.JUMP_CIRCLE;
        int mode = m.getInt("mode", 0);
        double radius = m.getFloat("radius", 1.8f);
        float width = m.getFloat("width", 3.5f);
        float life = 920f / m.getFloat("speed", 1f);
        boolean fill = m.getBool("fill", true);
        long now = System.currentTimeMillis();
        // Prune expired waves immediately
        while (!Game.waves.isEmpty() && (now - Game.waves.peekFirst().born()) >= life * 1.45f) {
            Game.waves.pollFirst();
        }
        for (Game.Wave w : Game.waves) {
            float age = (now - w.born()) / life;
            if (age < 0 || age >= 1.45f) continue;
            Vec3 at = w.at();
            double wx = at.x, wy = at.y, wz = at.z;
            if (opt && (!Optimizer.withinDistanceSq(wx, wy, wz, maxDistSq) || !Optimizer.inFrustum(wx, wy, wz, radius + 1.5))) continue;

            switch (mode) {
                case 1 -> { // Double Pulse
                    waveXYZ(c, wx, wy, wz, age, radius, width, time, fill);
                    waveXYZ(c, wx, wy + 0.025, wz, (age - 0.18f) / 1.15f, radius * 0.68, width * 0.78f, time + 0.5, fill);
                    ringSparksXYZ(c, wx, wy, wz, age, radius, 8, ParticleFx.ORB, time, w.born());
                }
                case 2 -> { // Nova Star
                    if (age >= 1.05f) continue;
                    float k = Math.min(1f, age);
                    float fadeOut = (float) Math.pow(1f - k, 1.35);
                    double r = 0.25 + (radius - 0.25) * easeOutCubic(k);
                    double turn = age * 1.9 + time * 0.6;
                    if (fill) fillWorldCircleXYZ(c, wx, wy, wz, r * 0.82, fade(waveColor(0.5f, time), fadeOut * 0.16f));
                    int pts = 16;
                    int whiteRun = 0;
                    boolean allOk = true;
                    for (int i = 0; i < pts; i++) {
                        double a = turn + i * Math.PI / 8.0;
                        double rr = (i & 1) == 0 ? r * 1.08 : r * 0.48;
                        if (projectInto(wx + Math.cos(a) * rr, wy + 0.02, wz + Math.sin(a) * rr, pA)) {
                            ringPts[i * 2] = pA[0];
                            ringPts[i * 2 + 1] = pA[1];
                            arcBuf[i] = pA[2];
                            whiteRun++;
                        } else {
                            allOk = false;
                            ringPts[i * 2] = Float.NaN;
                        }
                    }
                    if (whiteRun == 0) continue;
                    for (int i = 0; i < pts; i++) {
                        int j = (i + 1) % pts;
                        float x0 = ringPts[i * 2], y0 = ringPts[i * 2 + 1];
                        float x1 = ringPts[j * 2], y1 = ringPts[j * 2 + 1];
                        if (!Float.isNaN(x0)) {
                            int col = waveColor(i / (float) pts, time);
                            if (!Float.isNaN(x1)) {
                                c.line(width * 2.8f, fade(col, 0.24f * fadeOut), x0, y0, x1, y1);
                                c.line(width * 0.9f, fade(col, 0.92f * fadeOut), x0, y0, x1, y1);
                            }
                            if ((i & 1) == 0) {
                                ParticleFx.draw(c, ParticleFx.STAR, x0, y0,
                                        Math.clamp(focal * 0.08f / arcBuf[i], 2.5f, 16f) * fadeOut, (float) (age * 3 + i), fade(col, fadeOut), 0.9f);
                            }
                        }
                    }
                    if (allOk) c.batchPolyline(Math.max(0.8f, width * 0.35f), fade(0xFFFFFFFF, 0.75f * fadeOut), ringPts, pts * 2, true);
                }
                case 3 -> { // Sakura Petal Ring
                    if (age >= 1.15f) continue;
                    float k = Math.min(1f, age / 1.15f);
                    float fadeOut = 1f - k;
                    double r = 0.25 + (radius - 0.25) * easeOutCubic(k);
                    if (fill) fillWorldCircleXYZ(c, wx, wy, wz, r * 0.92, fade(0xFFFF9BD0, fadeOut * 0.14f));
                    waveXYZ(c, wx, wy, wz, k, radius, width * 0.85f, time, false);
                    for (int i = 0; i < 14; i++) {
                        double ang = i * (Math.PI * 2 / 14.0) + k * 2.2 + (w.born() % 7);
                        double pr = r * (0.65 + (i % 3) * 0.22);
                        double py = wy + k * (0.65 + (i % 4) * 0.22) + Math.sin(k * 6 + i) * 0.06;
                        if (projectInto(wx + Math.cos(ang) * pr, py, wz + Math.sin(ang) * pr, pA)) {
                            int pc = ParticleFx.sakuraTint(i);
                            float sz = Math.clamp(focal * 0.095f / pA[2], 2.5f, 15f) * (0.5f + 0.5f * fadeOut);
                            ParticleFx.draw(c, ParticleFx.SAKURA, pA[0], pA[1], sz, (float) (k * 4 + i), fade(pc, fadeOut * 0.95f), 0.75f);
                        }
                    }
                }
                case 4 -> { // Runic Sacred Circle
                    if (age >= 1.2f) continue;
                    float k = Math.min(1f, age / 1.2f);
                    float fadeOut = (float) Math.pow(1f - k, 1.2);
                    double r = 0.3 + (radius - 0.3) * easeOutCubic(k);
                    if (fill) fillWorldCircleXYZ(c, wx, wy, wz, r, fade(waveColor(0.25f, time), fadeOut * 0.16f));
                    waveXYZ(c, wx, wy, wz, k, radius, width * 0.95f, time, false);
                    circleXYZ(c, wx, wy + 0.02, wz, r * 0.78, Math.max(1.0f, width * 0.55f), fade(waveColor(0.75f, time), fadeOut * 0.8f));
                    for (int tri = 0; tri < 2; tri++) {
                        double off = (tri == 0 ? time * 0.9 + k * 1.4 : -time * 0.9 - k * 1.4) + tri * Math.PI;
                        boolean ok = true;
                        for (int i = 0; i < 3 && ok; i++) {
                            double a = off + i * Math.PI * 2 / 3.0;
                            if (!projectInto(wx + Math.cos(a) * r * 0.78, wy + 0.025, wz + Math.sin(a) * r * 0.78, pA)) ok = false;
                            else { polyBuf[i * 2] = pA[0]; polyBuf[i * 2 + 1] = pA[1]; }
                        }
                        if (ok) {
                            int col = waveColor(tri * 0.5f, time);
                            c.batchPolyline(width * 2.2f, fade(col, 0.22f * fadeOut), polyBuf, 6, true);
                            c.batchPolyline(Math.max(1.0f, width * 0.65f), fade(0xFFFFFFFF, 0.72f * fadeOut), polyBuf, 6, true);
                        }
                    }
                    for (int i = 0; i < 12; i++) {
                        double a = i * Math.PI / 6.0 + k * 0.8;
                        double ca = Math.cos(a), sa = Math.sin(a);
                        segmentXYZ(c, wx + ca * r * 0.82, wy + 0.02, wz + sa * r * 0.82,
                                wx + ca * r * 0.96, wy + 0.02, wz + sa * r * 0.96,
                                Math.max(1.0f, width * 0.55f), fade(waveColor(i / 12f, time), fadeOut * 0.85f));
                    }
                    ringSparksXYZ(c, wx, wy, wz, k, radius * 0.9, 6, ParticleFx.STAR, time, w.born());
                }
                default -> { // Neon Wave
                    if (age >= 1.05f) continue;
                    waveXYZ(c, wx, wy, wz, Math.min(1f, age), radius, width, time, fill);
                    for (int tail = 1; tail <= 3; tail++) {
                        float t = age - tail * 0.06f;
                        if (t > 0 && t < 1) {
                            double tr = 0.25 + (radius - 0.25) * easeOutCubic(t);
                            circleXYZ(c, wx, wy + 0.015 * tail, wz, tr, Math.max(0.8f, width * 0.55f),
                                    fade(waveColor(0.25f * tail, time), (1 - age) * (0.36f - tail * 0.07f)));
                        }
                    }
                    ringSparksXYZ(c, wx, wy, wz, age, radius, 10, ParticleFx.STAR, time, w.born());
                }
            }
        }
    }

    private static double easeOutCubic(float t) { double u = 1.0 - t; return 1.0 - u * u * u; }

    private static void fillWorldCircleXYZ(Canvas c, double cx3, double cy3, double cz3, double radius, int argb) {
        if (radius <= 0.05 || ((argb >>> 24) & 0xFF) <= 1) return;
        double py = cy3 + 0.015;
        for (int i = 0; i < 36; i++) {
            if (!projectInto(cx3 + COS36[i] * radius, py, cz3 + SIN36[i] * radius, pA)) return;
            ringPts[i * 2] = pA[0];
            ringPts[i * 2 + 1] = pA[1];
        }
        c.fillPolyCount(argb, ringPts, 72);
    }

    private static void ringSparksXYZ(Canvas c, double cx3, double cy3, double cz3, float age, double radius, int count, int shape, double time, long seed) {
        if (age <= 0 || age >= 1) return;
        float fadeOut = (float) Math.pow(1f - age, 1.4);
        double r = 0.25 + (radius - 0.25) * easeOutCubic(age);
        for (int i = 0; i < count; i++) {
            double ang = i * (Math.PI * 2 / count) + (seed % 11) * 0.5 + age * 1.1;
            double y = cy3 + age * (0.35 + (i % 3) * 0.22);
            if (projectInto(cx3 + Math.cos(ang) * r, y, cz3 + Math.sin(ang) * r, pA)) {
                int col = waveColor(i / (float) count, time);
                float sz = Math.clamp(focal * 0.065f / pA[2], 1.8f, 11f) * fadeOut;
                ParticleFx.draw(c, shape, pA[0], pA[1], sz, (float) (age * 4 + i), fade(col, fadeOut * 0.9f), 0.85f);
            }
        }
    }

    private static void waveXYZ(Canvas c, double cx3, double cy3, double cz3, float age, double radius, float width, double time, boolean fill) {
        if (age < 0 || age >= 1) return;
        float fadeOut = (float) Math.pow(1f - age, 1.25);
        double r = 0.25 + (radius - 0.25) * easeOutCubic(age);
        if (fill) {
            fillWorldCircleXYZ(c, cx3, cy3, cz3, r, fade(waveColor(0.5f, time), fadeOut * 0.14f));
            fillWorldCircleXYZ(c, cx3, cy3, cz3, r * 0.58, fade(waveColor(0.1f, time), fadeOut * 0.10f));
        }
        double py = cy3 + 0.018;
        int colMode = Modules.JUMP_CIRCLE.getInt("color", 0);
        // Project all 65 vertices once; if custom single color, batch ALL 3 passes into 3 draw calls!
        boolean allOk = true;
        int runLen = 0;
        for (int i = 0; i <= 64; i++) {
            if (projectInto(cx3 + COS64[i] * r, py, cz3 + SIN64[i] * r, pA)) {
                ringPts[i * 2] = pA[0];
                ringPts[i * 2 + 1] = pA[1];
                arcBuf[runLen++] = pA[0];
                arcBuf[runLen++] = pA[1];
            } else {
                allOk = false;
                ringPts[i * 2] = Float.NaN;
                if (runLen >= 4) {
                    c.batchPolyline(Math.max(0.8f, width * 0.55f), fade(0xFFFFFFFF, 0.82f * fadeOut), arcBuf, runLen, false);
                }
                runLen = 0;
            }
        }
        if (colMode == 2 && allOk) {
            int col = custom(Modules.JUMP_CIRCLE);
            c.batchPolyline(width * 3.4f, fade(col, 0.18f * fadeOut), ringPts, 128, true);
            c.batchPolyline(width * 1.4f, fade(col, 0.58f * fadeOut), ringPts, 128, true);
            c.batchPolyline(Math.max(0.8f, width * 0.55f), fade(0xFFFFFFFF, 0.82f * fadeOut), ringPts, 128, true);
            return;
        }
        float w1 = width * 3.4f, w2 = width * 1.4f;
        float a1 = 0.18f * fadeOut, a2 = 0.58f * fadeOut;
        for (int i = 1; i <= 64; i++) {
            float x0 = ringPts[(i - 1) * 2], y0 = ringPts[(i - 1) * 2 + 1];
            float x1 = ringPts[i * 2], y1 = ringPts[i * 2 + 1];
            if (Float.isNaN(x0) || Float.isNaN(x1)) continue;
            int col = waveColor(i / 64f, time);
            c.line(w1, fade(col, a1), x0, y0, x1, y1);
            c.line(w2, fade(col, a2), x0, y0, x1, y1);
        }
        // Single batched draw call for the uniform white-hot inner core
        if (allOk) c.batchPolyline(Math.max(0.8f, width * 0.55f), fade(0xFFFFFFFF, 0.82f * fadeOut), ringPts, 128, true);
        else if (runLen >= 4) c.batchPolyline(Math.max(0.8f, width * 0.55f), fade(0xFFFFFFFF, 0.82f * fadeOut), arcBuf, runLen, false);
    }

    private static int waveColor(float t, double time) {
        var m = Modules.JUMP_CIRCLE;
        return switch (m.getInt("color", 0)) {
            case 1 -> hsbToRgb((float) ((time * 0.3 + t) % 1.0), 0.78f, 1f);
            case 2 -> custom(m);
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
        if (t < 0.28f) {
            VisualFx.impactFlash(c, cx, cy, size * (0.8f + t * 1.4f), col, (1f - t / 0.28f) * 0.75f);
        }
        if (Game.crit) {
            VisualFx.glowRing(c, cx, cy, size * (0.55f + 1.85f * out), 1.4f, col, a * 0.52f);
            for (int i = 0; i < 4; i++) {
                double ang = i * Math.PI * 0.5 + out * 0.35;
                float d = size * (0.7f + 1.45f * out);
                ParticleFx.draw(c, ParticleFx.STAR, cx + (float) Math.cos(ang) * d, cy + (float) Math.sin(ang) * d,
                        Math.max(2f, size * 0.32f * a), (float) ang, fade(col, a * 0.9f), 0.9f);
            }
        }
        switch (m.get("mode").index()) {
            case 1 -> {
                float r = size * (0.45f + 1.65f * out);
                VisualFx.glowRing(c, cx, cy, r, 1.9f, col, a);
                if (t < 0.65f) VisualFx.glowRing(c, cx, cy, r * 0.62f, 1.1f, 0xFFFFFFFF, (1f - t / 0.65f) * 0.55f);
            }
            case 2 -> {
                c.glow(cx, cy, size * 1.6f, fade(col, a * 0.42f));
                for (int i = 0; i < 8; i++) {
                    double ang = i * Math.PI / 4 + 0.12 * out;
                    float len = size * (i % 2 == 0 ? 1.65f : 0.95f) * (0.62f + 0.62f * out);
                    VisualFx.flareTick(c, cx, cy, size * 0.14f, len, i % 2 == 0 ? 2.1f : 1.3f, ang, col, a);
                }
            }
            case 3 -> {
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
            default -> {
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
        else {
            LivingEntity t = Game.target(mc);
            if (t != null && mc.player.distanceTo(t) <= 3.6) col = lerp(col, 0xFFFFFFFF, 0.28f);
        }

        float wanted = 0;
        if (mode == 3) {
            wanted = (float) Math.min(8, mc.player.getDeltaMovement().horizontalDistance() * 22)
                    + (mc.player.onGround() ? 0 : 4) + 6 * mc.player.getAttackAnim(pt);
        }
        spread += (wanted - spread) * Math.min(1, dt * 14);
        float activeGap = gap + spread + hitPulse * 2.5f;

        c.additive(true);
        try {
            if (mode == 1) {
                float r = size + activeGap;
                c.ring(cx, cy, r, thick * 2.8f, fade(col, 0.16f + 0.16f * hitPulse));
            } else if (mode == 2) {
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
        if (mode == 4) {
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
        if (mode == 5) {
            float r = activeGap + size * 0.85f;
            polyBuf[0] = cx; polyBuf[1] = cy - r;
            polyBuf[2] = cx + r; polyBuf[3] = cy;
            polyBuf[4] = cx; polyBuf[5] = cy + r;
            polyBuf[6] = cx - r; polyBuf[7] = cy;
            if (outline) c.batchPolyline(thick + 2.0f, 0xA8000000, polyBuf, 8, true);
            c.batchPolyline(thick, col, polyBuf, 8, true);
            c.batchPolyline(Math.max(0.6f, thick * 0.45f), 0xCCFFFFFF, polyBuf, 8, true);
            if (dot) drawCenterDot(c, col, outline);
            if (showCd && charge < 1) arc(c, r + 4.5f, charge, 1.6f, col);
            return;
        }
        float near = activeGap, far = near + size;
        for (int i = 0; i < 4; i++) {
            float dx = i == 0 ? 1 : i == 1 ? -1 : 0, dy = i == 2 ? 1 : i == 3 ? -1 : 0;
            int off = i * 4;
            segBuf[off] = cx + dx * near; segBuf[off + 1] = cy + dy * near;
            segBuf[off + 2] = cx + dx * far; segBuf[off + 3] = cy + dy * far;
        }
        if (outline) c.batchSegments(thick + 2.0f, 0xAA000000, segBuf, 4);
        c.batchSegments(thick, col, segBuf, 4);
        c.batchSegments(Math.max(0.5f, thick * 0.35f), 0xCCFFFFFF, segBuf, 4);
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

    private static void arc(Canvas c, float r, float part, float width, int col) {
        rawArc(c, r, (float) (-Math.PI / 2), (float) (Math.PI * 2 * part), width, col);
    }

    private static void rawArc(Canvas c, float r, float start, float sweep, float width, int col) {
        int steps = Math.min(64, Math.max(3, (int) (Math.abs(sweep) * 14)));
        for (int i = 0; i <= steps; i++) {
            double a = start + sweep * i / steps;
            arcBuf[i * 2] = cx + (float) Math.cos(a) * r;
            arcBuf[i * 2 + 1] = cy + (float) Math.sin(a) * r;
        }
        c.batchPolyline(width, col, arcBuf, (steps + 1) * 2, false);
    }

    private static int lerp(int c1, int c2, float t) {
        t = Math.clamp(t, 0f, 1f);
        int r = (int) (((c1 >> 16) & 0xFF) + (((c2 >> 16) & 0xFF) - ((c1 >> 16) & 0xFF)) * t);
        int g = (int) (((c1 >> 8) & 0xFF) + (((c2 >> 8) & 0xFF) - ((c1 >> 8) & 0xFF)) * t);
        int b = (int) ((c1 & 0xFF) + ((c2 & 0xFF) - (c1 & 0xFF)) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int fade(int argb, float a) { return (int) (Math.clamp(a, 0, 1) * 255) << 24 | argb & 0xFFFFFF; }

    private static boolean projectInto(double wx, double wy, double wz, float[] out) {
        double x = wx - eyeX, y = wy - eyeY, z = wz - eyeZ;
        double d = x * fwd[0] + y * fwd[1] + z * fwd[2];
        if (d < 0.15) return false;
        double inv = focal / d;
        out[0] = (float) (cx + (x * rgt[0] + y * rgt[1] + z * rgt[2]) * inv);
        out[1] = (float) (cy - (x * up[0] + y * up[1] + z * up[2]) * inv);
        out[2] = (float) d;
        return true;
    }

    private static void segmentXYZ(Canvas c, double ax, double ay, double az, double bx, double by, double bz, float w, int col) {
        if (projectInto(ax, ay, az, pA) && projectInto(bx, by, bz, pB)) c.line(w, col, pA[0], pA[1], pB[0], pB[1]);
    }

    /** Batched 48-segment horizontal circle: emits 1 draw call when all vertices are in front of the camera. */
    private static void circleXYZ(Canvas c, double cx3, double cy3, double cz3, double r, float w, int col) {
        int runLen = 0;
        boolean closed = true;
        for (int i = 0; i <= 48; i++) {
            if (projectInto(cx3 + COS48[i] * r, cy3, cz3 + SIN48[i] * r, pA)) {
                ringPts[runLen++] = pA[0];
                ringPts[runLen++] = pA[1];
            } else {
                closed = false;
                if (runLen >= 4) c.batchPolyline(w, col, ringPts, runLen, false);
                runLen = 0;
            }
        }
        if (runLen >= 4) c.batchPolyline(w, col, ringPts, closed ? runLen - 2 : runLen, closed);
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
        setupBoxCorners(pos.getX() - pad, pos.getY() - pad, pos.getZ() - pad,
                pos.getX() + 1 + pad, pos.getY() + 1 + pad, pos.getZ() + 1 + pad);

        float pulseWave = mode == 4 ? (float) (0.55 + 0.45 * Math.sin(time * speed * 3.5)) : 1.0f;
        int colBot = baseA, colTop = baseB;
        if (mode == 3) {
            float h = (float) ((time * speed * 0.18) % 1.0);
            colBot = VisualFx.chroma(h, 0f, 0.85f, 1f);
            colTop = VisualFx.chroma(h, 0.25f, 0.85f, 1f);
        } else if (mode == 4) {
            float shift = (float) (0.5 + 0.5 * Math.sin(time * speed * 2.2));
            colBot = lerp(baseA, baseB, shift);
            colTop = lerp(baseB, 0xFFFFFFFF, 0.30f * pulseWave);
        } else if (mode == 5) {
            colBot = lerp(baseA, 0xFF38F9FF, 0.45f);
            colTop = lerp(baseB, 0xFF60A5FA, 0.45f);
        }

        int hitFace = switch (bhr.getDirection()) {
            case WEST -> 0;
            case EAST -> 1;
            case DOWN -> 2;
            case UP -> 3;
            case NORTH -> 4;
            case SOUTH -> 5;
        };

        if (mode != 0 && fill > 0.01f) {
            for (int f = 0; f < 6; f++) {
                if (!frontBuf[f]) continue;
                int[] fi = BOX_FACES[f];
                if (!cornerOk[fi[0]] || !cornerOk[fi[1]] || !cornerOk[fi[2]] || !cornerOk[fi[3]]) continue;
                polyBuf[0] = cornerSX[fi[0]]; polyBuf[1] = cornerSY[fi[0]];
                polyBuf[2] = cornerSX[fi[1]]; polyBuf[3] = cornerSY[fi[1]];
                polyBuf[4] = cornerSX[fi[2]]; polyBuf[5] = cornerSY[fi[2]];
                polyBuf[6] = cornerSX[fi[3]]; polyBuf[7] = cornerSY[fi[3]];
                float faceBoost = f == hitFace ? 1.35f : 0.85f;
                float fa = fill * faceBoost * (mode == 4 ? (0.65f + 0.55f * pulseWave) : 1.0f);
                if (mode >= 2) {
                    int fc1 = fade(colBot, fa * 0.85f), fc2 = fade(colTop, fa * 0.65f);
                    if (f == 2) fc2 = fc1;
                    if (f == 3) fc1 = fc2;
                    c.polyCount(fc1, fc2, polyBuf, 8);
                } else {
                    int fc = fade(baseA, fa * 0.8f);
                    c.polyCount(fc, fc, polyBuf, 8);
                }
            }
        }

        if (mode == 5) {
            float scanT = (float) ((time * speed * 0.7) % 1.0);
            int[] idx = BOX_FACES[hitFace];
            double ax = boxX[idx[0]] + (boxX[idx[3]] - boxX[idx[0]]) * scanT;
            double ay = boxY[idx[0]] + (boxY[idx[3]] - boxY[idx[0]]) * scanT;
            double az = boxZ[idx[0]] + (boxZ[idx[3]] - boxZ[idx[0]]) * scanT;
            double bx = boxX[idx[1]] + (boxX[idx[2]] - boxX[idx[1]]) * scanT;
            double by = boxY[idx[1]] + (boxY[idx[2]] - boxY[idx[1]]) * scanT;
            double bz = boxZ[idx[1]] + (boxZ[idx[2]] - boxZ[idx[1]]) * scanT;
            if (projectInto(ax, ay, az, pA) && projectInto(bx, by, bz, pB))
                VisualFx.glowLine(c, pA[0], pA[1], pB[0], pB[1], lineW * 1.1f, colBot, 0.92f);
            int scanN = 0;
            for (int r = 1; r <= 3; r++) {
                float u = r / 4f;
                double gx0 = boxX[idx[0]] + (boxX[idx[3]] - boxX[idx[0]]) * u;
                double gy0 = boxY[idx[0]] + (boxY[idx[3]] - boxY[idx[0]]) * u;
                double gz0 = boxZ[idx[0]] + (boxZ[idx[3]] - boxZ[idx[0]]) * u;
                double gx1 = boxX[idx[1]] + (boxX[idx[2]] - boxX[idx[1]]) * u;
                double gy1 = boxY[idx[1]] + (boxY[idx[2]] - boxY[idx[1]]) * u;
                double gz1 = boxZ[idx[1]] + (boxZ[idx[2]] - boxZ[idx[1]]) * u;
                if (projectInto(gx0, gy0, gz0, pA) && projectInto(gx1, gy1, gz1, pB)) {
                    int off = scanN++ * 4;
                    segBuf[off] = pA[0]; segBuf[off + 1] = pA[1]; segBuf[off + 2] = pB[0]; segBuf[off + 3] = pB[1];
                }
            }
            if (scanN > 0) c.batchSegments(0.9f, fade(colTop, 0.28f), segBuf, scanN);
        }

        float edgeAlpha = mode == 4 ? (0.72f + 0.28f * pulseWave) : 0.96f;
        int edgeN = 0;
        if (mode >= 2) {
            for (int i = 0; i < 8; i++) {
                for (int bit = 1; bit <= 4; bit <<= 1) {
                    if ((i & bit) != 0) continue;
                    int j = i | bit;
                    if (!cornerOk[i] || !cornerOk[j]) continue;
                    int edgeCol = lerp(colBot, colTop, ((i & 2) != 0 && (j & 2) != 0) ? 1f : ((i & 2) != 0 || (j & 2) != 0) ? 0.5f : 0f);
                    c.line(lineW * 3.0f, fade(edgeCol, 0.16f * edgeAlpha), cornerSX[i], cornerSY[i], cornerSX[j], cornerSY[j]);
                    c.line(lineW * 1.6f, fade(edgeCol, 0.42f * edgeAlpha), cornerSX[i], cornerSY[i], cornerSX[j], cornerSY[j]);
                    c.line(lineW * 0.85f, fade(edgeCol, edgeAlpha), cornerSX[i], cornerSY[i], cornerSX[j], cornerSY[j]);
                    int off = edgeN++ * 4;
                    segBuf[off] = cornerSX[i]; segBuf[off + 1] = cornerSY[i];
                    segBuf[off + 2] = cornerSX[j]; segBuf[off + 3] = cornerSY[j];
                }
            }
            if (edgeN > 0) c.batchSegments(Math.max(0.65f, lineW * 0.35f), fade(0xFFFFFFFF, 0.65f * edgeAlpha), segBuf, edgeN);
        } else {
            for (int i = 0; i < 8; i++) {
                for (int bit = 1; bit <= 4; bit <<= 1) {
                    if ((i & bit) != 0) continue;
                    int j = i | bit;
                    if (!cornerOk[i] || !cornerOk[j]) continue;
                    int off = edgeN++ * 4;
                    segBuf[off] = cornerSX[i]; segBuf[off + 1] = cornerSY[i];
                    segBuf[off + 2] = cornerSX[j]; segBuf[off + 3] = cornerSY[j];
                }
            }
            if (edgeN > 0) {
                c.batchSegments(lineW * 2.1f, fade(baseA, 0.22f), segBuf, edgeN);
                c.batchSegments(lineW, fade(baseA, edgeAlpha), segBuf, edgeN);
            }
        }

        if (brackets) {
            double arm = 0.22;
            float bw = Math.max(1.2f, lineW * 0.95f);
            for (int i = 0; i < 8; i++) {
                if (!cornerOk[i]) continue;
                int col = ((i & 2) != 0) ? colTop : colBot;
                for (int bit = 1; bit <= 4; bit <<= 1) {
                    int j = i ^ bit;
                    double tx = boxX[i] + (boxX[j] - boxX[i]) * arm;
                    double ty = boxY[i] + (boxY[j] - boxY[i]) * arm;
                    double tz = boxZ[i] + (boxZ[j] - boxZ[i]) * arm;
                    if (projectInto(tx, ty, tz, pB))
                        VisualFx.glowLine(c, cornerSX[i], cornerSY[i], pB[0], pB[1], bw, col, 0.92f);
                }
            }
        }
    }

    // ==================== KILL EFFECT (5 CINEMATIC MODES) ====================
    private static void killEffects(Canvas c, double time, boolean opt, double maxDistSq) {
        if (Game.killEvents.isEmpty()) return;
        var m = Modules.KILL_EFFECT;
        float sc = m.getFloat("scale", 105f) / 100f;
        long now = System.currentTimeMillis();
        while (!Game.killEvents.isEmpty() && (now - Game.killEvents.peekFirst().born()) > 3600L) {
            Game.killEvents.pollFirst();
        }
        for (Game.KillEvent ev : Game.killEvents) {
            float age = (now - ev.born()) / 1000f;
            if (age < 0 || age > 3.6f) continue;
            Vec3 p = ev.pos();
            if (opt && (!Optimizer.withinDistanceSq(p.x, p.y, p.z, maxDistSq) || !Optimizer.inFrustum(p.x, p.y + 2.0, p.z, 8.0 * sc))) continue;
            int col1, col2;
            switch (m.getInt("color", 0)) {
                case 1 -> {
                    float h = (float) ((time * 0.35 + ev.born() * 0.001) % 1.0);
                    col1 = hsbToRgb(h, 0.85f, 1f);
                    col2 = hsbToRgb((h + 0.22f) % 1f, 0.85f, 1f);
                }
                case 2 -> { col1 = custom(m); col2 = lerp(col1, 0xFFFFFFFF, 0.38f); }
                default -> { col1 = Config.from(); col2 = Config.to(); }
            }
            switch (ev.mode()) {
                case 1 -> killLightning(c, p.x, p.y, p.z, age, sc, col1, col2, ev.born());
                case 2 -> killAscension(c, p.x, p.y, p.z, age, sc, col1, col2);
                case 3 -> killFirework(c, p.x, p.y, p.z, age, sc, col1, col2, ev.born());
                case 4 -> killVortex(c, p.x, p.y, p.z, age, sc, col1, col2, ev.born());
                default -> killDrone(c, p.x, p.y, p.z, age, sc, col1, col2, ev.born());
            }
        }
    }

    private static void drawLightPillarXYZ(Canvas c, double bx, double by, double bz, double height, double halfW, int bottomCol, int topCol) {
        if (projectInto(bx - halfW, by, bz, pA) && projectInto(bx + halfW, by, bz, pB)
                && projectInto(bx - halfW, by + height, bz, pC) && projectInto(bx + halfW, by + height, bz, pD)) {
            c.gradQuad(bottomCol, topCol, pA[0], pA[1], pB[0], pB[1], pD[0], pD[1], pC[0], pC[1]);
        }
        if (projectInto(bx, by, bz - halfW, pA) && projectInto(bx, by, bz + halfW, pB)
                && projectInto(bx, by + height, bz - halfW, pC) && projectInto(bx, by + height, bz + halfW, pD)) {
            c.gradQuad(bottomCol, topCol, pA[0], pA[1], pB[0], pB[1], pD[0], pD[1], pC[0], pC[1]);
        }
    }

    private static void killDrone(Canvas c, double tx, double ty, double tz, float age, float sc, int col1, int col2, long seed) {
        double angle = (seed % 360) * Math.PI / 180.0;
        double sx = tx + Math.cos(angle) * 6.8 * sc, sy = ty + 9.8 * sc, sz = tz + Math.sin(angle) * 6.8 * sc;
        double kx = tx + Math.cos(angle) * 2.0 * sc, ky = ty + 7.6 * sc, kz = tz + Math.sin(angle) * 2.0 * sc;
        double ex = tx, ey = ty + 0.25, ez = tz;
        float diveDur = 1.08f;

        if (age < diveDur) {
            float t = Math.clamp(age / diveDur, 0f, 1f);
            float e = t * t * (0.35f + 0.65f * t);
            double u = 1.0 - e;
            double px = u * u * sx + 2 * u * e * kx + e * e * ex;
            double py = u * u * sy + 2 * u * e * ky + e * e * ey;
            double pz = u * u * sz + 2 * u * e * kz + e * e * ez;

            for (int i = 1; i <= 18; i++) {
                float tp = Math.max(0f, e - i * 0.028f), tq = Math.max(0f, e - (i - 1) * 0.028f);
                double up0 = 1.0 - tp, uq = 1.0 - tq;
                float k = 1f - i / 19f;
                neonSeg(c, 0.065 * sc * k, lerp(col2, 0xFFFF6A1A, k), 0.78f * k,
                        up0 * up0 * sx + 2 * up0 * tp * kx + tp * tp * ex,
                        up0 * up0 * sy + 2 * up0 * tp * ky + tp * tp * ey,
                        up0 * up0 * sz + 2 * up0 * tp * kz + tp * tp * ez,
                        uq * uq * sx + 2 * uq * tq * kx + tq * tq * ex,
                        uq * uq * sy + 2 * uq * tq * ky + tq * tq * ey,
                        uq * uq * sz + 2 * uq * tq * kz + tq * tq * ez);
            }

            float ea = Math.min(1f, e + 0.04f);
            double ua = 1.0 - ea;
            double dx = (ua * ua * sx + 2 * ua * ea * kx + ea * ea * ex) - px;
            double dy = (ua * ua * sy + 2 * ua * ea * ky + ea * ea * ey) - py;
            double dz = (ua * ua * sz + 2 * ua * ea * kz + ea * ea * ez) - pz;
            double dLen = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dLen > 1e-6) { dx /= dLen; dy /= dLen; dz /= dLen; }
            double sideX = -dz, sideZ = dx;
            double sLen = Math.hypot(sideX, sideZ);
            if (sLen < 1e-4) { sideX = 1; sideZ = 0; } else { sideX /= sLen; sideZ /= sLen; }
            double upX = -sideZ * dy, upY = sideZ * dx - sideX * dz, upZ = sideX * dy;
            double uLen = Math.sqrt(upX * upX + upY * upY + upZ * upZ);
            if (uLen > 1e-6) { upX /= uLen; upY /= uLen; upZ /= uLen; }

            segmentXYZ(c, px, py, pz, tx, ty + 0.05, tz, 1.4f, fade(0xFFFF2436, 0.28f + 0.45f * t));
            double lockR = (1.65 - 0.95 * t) * sc;
            fillWorldCircleXYZ(c, tx, ty, tz, lockR, fade(0xFFFF1E2E, 0.08f + 0.14f * t));
            circleXYZ(c, tx, ty + 0.04, tz, lockR, 2.2f, fade(0xFFFF2436, 0.45f + 0.5f * t));
            for (int i = 0; i < 4; i++) {
                double a = i * Math.PI / 2 + age * 2.5;
                double ca = Math.cos(a), sa = Math.sin(a);
                segmentXYZ(c, tx + ca * lockR * 0.7, ty + 0.045, tz + sa * lockR * 0.7,
                        tx + ca * lockR * 1.15, ty + 0.045, tz + sa * lockR * 1.15, 2.0f, fade(0xFFFF4D5A, 0.7f * t));
            }

            double armLen = 0.65 * sc;
            for (int i = 0; i < 4; i++) {
                double a = Math.PI / 4 + i * Math.PI / 2;
                double cd = Math.cos(a) * armLen, sd = Math.sin(a) * armLen;
                double tipX = px + dx * cd + sideX * sd;
                double tipY = py + dy * cd;
                double tipZ = pz + dz * cd + sideZ * sd;
                neonSeg(c, 0.05 * sc, col1, 0.85f, px, py, pz, tipX, tipY, tipZ);
                if (projectInto(tipX + upX * 0.04 * sc, tipY + upY * 0.04 * sc, tipZ + upZ * 0.04 * sc, pA)) {
                    float discR = Math.clamp(focal * 0.30f * sc / pA[2], 6f, 44f);
                    c.fillDisc(pA[0], pA[1], discR, discR * 0.38f, (float) (age * 20), fade(col2, 0.42f), col2 & 0x00FFFFFF);
                    c.ring(pA[0], pA[1], discR * 0.92f, 1.2f, fade(0xFFEAF2FF, 0.45f));
                }
                orbXYZ(c, tipX, tipY, tipZ, 0.05 * sc, 0xFFFFFFFF, 0.9f);
            }
            orbXYZ(c, px, py, pz, 0.16 * sc, col1, 0.9f);
            boolean ledOn = ((int) (age * 18)) % 2 == 0;
            orbXYZ(c, px + dx * 0.24 * sc + upX * 0.06 * sc, py + dy * 0.24 * sc + upY * 0.06 * sc,
                    pz + dz * 0.24 * sc + upZ * 0.06 * sc, 0.095 * sc, ledOn ? 0xFFFF1E2E : 0xFF6B0F1A, ledOn ? 1.0f : 0.45f);
        } else {
            float exp = Math.clamp((age - diveDur) / 1.55f, 0f, 1f);
            float inv = (float) Math.pow(1f - exp, 1.2);
            if (exp < 0.7f && projectInto(tx, ty + 0.35, tz, pA)) {
                float fk = 1f - exp / 0.7f;
                float fr = Math.clamp(focal * (3.1f * sc * (0.35f + exp)) / pA[2], 18f, 260f);
                c.glow(pA[0], pA[1], fr * 1.5f, fade(0xFFFF4500, 0.65f * fk * fk));
                c.glow(pA[0], pA[1], fr * 0.95f, fade(0xFFFFA530, 0.78f * fk));
                c.glow(pA[0], pA[1], fr * 0.50f, fade(0xFFFFFFFF, 0.98f * fk * fk));
            }
            drawLightPillarXYZ(c, tx, ty, tz, 4.8 * sc * (0.4 + exp * 0.6), 0.85 * sc * (0.5 + exp),
                    fade(0xFFFF7A20, 0.42f * inv * inv), 0x00FF7A20);
            double r1 = (0.35 + easeOutCubic(exp) * 4.4) * sc;
            fillWorldCircleXYZ(c, tx, ty, tz, r1, fade(0xFFFF5A1A, 0.22f * inv));
            circleXYZ(c, tx, ty + 0.05, tz, r1, 4.8f * inv + 1.0f, fade(0xFFFF7A1A, 0.92f * inv));
            circleXYZ(c, tx, ty + 0.09, tz, r1 * 0.72, 3.2f * inv + 0.8f, fade(col2, 0.9f * inv));

            rngState[0] = seed * 31L + 7;
            float tPrev = Math.max(0f, exp - 0.07f);
            for (int i = 0; i < 34; i++) {
                double a = nextRand(rngState) * Math.PI * 2;
                double spd = (1.8 + nextRand(rngState) * 4.8) * sc;
                double vy = (2.8 + nextRand(rngState) * 5.2) * sc;
                double ca = Math.cos(a), sa = Math.sin(a);
                double px = tx + ca * spd * exp * 1.25;
                double py = Math.max(ty + 0.06, ty + 0.28 + vy * exp - 5.0 * exp * exp);
                double pz = tz + sa * spd * exp * 1.25;
                int sparkCol = i % 3 == 0 ? 0xFFFFB038 : (i % 2 == 0 ? col1 : col2);
                if (!projectInto(px, py, pz, pA)) continue;
                if (i < 20) {
                    double qx = tx + ca * spd * tPrev * 1.25;
                    double qy = Math.max(ty + 0.06, ty + 0.28 + vy * tPrev - 5.0 * tPrev * tPrev);
                    double qz = tz + sa * spd * tPrev * 1.25;
                    if (projectInto(qx, qy, qz, pB)) {
                        ParticleFx.streak(c, pB[0], pB[1], pA[0], pA[1], Math.max(1.2f, 3.4f * inv), fade(sparkCol, inv), 0.9f);
                        continue;
                    }
                }
                float fsz = Math.clamp(focal * 0.095f * sc / pA[2], 2.2f, 18f) * inv;
                ParticleFx.draw(c, i % 2 == 0 ? ParticleFx.STAR : ParticleFx.ORB, pA[0], pA[1], fsz, age * 4 + i, fade(sparkCol, inv), 0.95f);
            }
        }
    }

    private static void killLightning(Canvas c, double tx, double ty, double tz, float age, float sc, int col1, int col2, long seed) {
        if (age > 1.15f) return;
        float inv = (float) Math.pow(1f - age / 1.15f, 1.3);
        drawLightPillarXYZ(c, tx, ty, tz, 14.0 * sc, 0.95 * sc * inv, fade(col1, 0.42f * inv * inv), col2 & 0x00FFFFFF);

        rngState[0] = ((long) (age * 16) * 1337L) ^ seed;
        int segs = 13;
        double lx = tx, ly = ty + 15.0 * sc, lz = tz;
        for (int i = 1; i <= segs; i++) {
            float t = (float) i / segs;
            double j = (i == segs) ? 0 : 0.62 * sc;
            double nx = tx + (nextRand(rngState) - 0.5) * j * 2;
            double ny = ty + (15.0 * (1f - t)) * sc;
            double nz = tz + (nextRand(rngState) - 0.5) * j * 2;
            neonSeg(c, 0.12 * sc * inv, lerp(col1, col2, t), inv, lx, ly, lz, nx, ny, nz);
            segmentXYZ(c, lx, ly, lz, nx, ny, nz, Math.max(1.4f, 3.6f * inv), fade(0xFFFFFFFF, inv));
            if (i >= 3 && i <= 9 && (i & 1) == 1) {
                double bx0 = nx, by0 = ny, bz0 = nz;
                double ang = nextRand(rngState) * Math.PI * 2;
                double ca = Math.cos(ang) * 0.85 * sc, sa = Math.sin(ang) * 0.85 * sc;
                for (int b = 0; b < 3; b++) {
                    double bnx = bx0 + ca + (nextRand(rngState) - 0.5) * 0.3;
                    double bny = by0 - (0.9 + nextRand(rngState) * 0.6) * sc;
                    double bnz = bz0 + sa + (nextRand(rngState) - 0.5) * 0.3;
                    neonSeg(c, 0.055 * sc * inv, col2, inv * 0.72f, bx0, by0, bz0, bnx, bny, bnz);
                    segmentXYZ(c, bx0, by0, bz0, bnx, bny, bnz, Math.max(0.8f, 1.5f * inv), fade(0xFFFFFFFF, inv * 0.65f));
                    bx0 = bnx; by0 = bny; bz0 = bnz;
                }
            }
            lx = nx; ly = ny; lz = nz;
        }
        if (projectInto(tx, ty + 0.25, tz, pA)) {
            float fr = Math.clamp(focal * 1.9f * sc / pA[2], 14f, 180f) * inv;
            c.glow(pA[0], pA[1], fr * 1.3f, fade(col1, 0.65f * inv));
            c.glow(pA[0], pA[1], fr * 0.55f, fade(0xFFFFFFFF, 0.95f * inv));
        }
        double ringR = (0.28 + easeOutCubic(1f - inv) * 3.4) * sc;
        fillWorldCircleXYZ(c, tx, ty, tz, ringR * 0.85, fade(col1, 0.16f * inv));
        circleXYZ(c, tx, ty + 0.05, tz, ringR, 4.0f * inv + 0.8f, fade(col2, inv));
        for (int i = 0; i < 16; i++) {
            double a = nextRand(rngState) * Math.PI * 2;
            double d = (0.5 + (1f - inv) * 2.8) * sc * (0.5 + nextRand(rngState) * 0.8);
            double py = ty + 0.12 + Math.sin(nextRand(rngState) * Math.PI) * 1.8 * sc * inv;
            if (projectInto(tx + Math.cos(a) * d, py, tz + Math.sin(a) * d, pA))
                ParticleFx.draw(c, ParticleFx.STAR, pA[0], pA[1],
                        Math.clamp(focal * 0.08f * sc / pA[2], 2f, 13f) * inv, age * 8 + i, fade(col2, inv), 0.95f);
        }
    }

    private static void killAscension(Canvas c, double tx, double ty, double tz, float age, float sc, int col1, int col2) {
        if (age > 2.4f) return;
        float t = age / 2.4f;
        float inv = (float) Math.pow(1f - t, 1.1);
        float enter = Math.min(1f, t * 5f);
        drawLightPillarXYZ(c, tx, ty, tz, 10.5 * sc * enter, (0.58 + 0.25 * (1f - t)) * sc,
                fade(col1, 0.36f * inv), col2 & 0x00FFFFFF);
        fillWorldCircleXYZ(c, tx, ty, tz, (1.1 + t * 1.8) * sc, fade(col1, 0.18f * inv));

        for (int i = 0; i < 3; i++) {
            float rt = (t * 1.45f - i * 0.24f);
            if (rt <= 0 || rt >= 1) continue;
            float rf = (float) Math.pow(1f - rt, 1.3);
            double ry = ty + 0.15 + rt * 7.8 * sc;
            double rr = (0.55 + easeOutCubic(rt) * 1.1) * sc;
            circleXYZ(c, tx, ry, tz, rr, 3.0f * rf + 0.8f, fade(lerp(col1, col2, i / 2f), rf));
        }

        double y = ty + 0.4 + Math.pow(t, 1.2) * 8.8 * sc;
        for (int i = 1; i <= 22; i++) {
            float pt = Math.max(0f, t - i * 0.017f);
            float k = 1f - i / 23f;
            double oy = ty + 0.4 + Math.pow(pt, 1.2) * 8.8 * sc;
            double ang = (pt * 2.4) * 4.5;
            if (projectInto(tx + Math.sin(ang) * 0.32 * sc, oy, tz + Math.cos(ang) * 0.32 * sc, pA))
                ParticleFx.draw(c, i % 3 == 0 ? ParticleFx.STAR : ParticleFx.ORB, pA[0], pA[1],
                        Math.clamp(focal * 0.11f * sc * k / pA[2], 2f, 16f), age * 3 + i, fade(lerp(col1, col2, k), k * inv), 0.9f);
        }
        if (projectInto(tx + Math.sin(age * 4.5) * 0.32 * sc, y, tz + Math.cos(age * 4.5) * 0.32 * sc, pA))
            ParticleFx.draw(c, ParticleFx.ORB, pA[0], pA[1],
                    Math.clamp(focal * 0.24f * sc / pA[2], 5f, 34f) * (0.6f + 0.4f * inv), age * 2, fade(0xFFFFFFFF, inv), 1.2f);
    }

    private static void killFirework(Canvas c, double tx, double ty, double tz, float age, float sc, int col1, int col2, long seed) {
        float launch = 0.52f;
        double by = ty + 4.4 * sc;
        if (age < launch) {
            float t = age / launch;
            double e1 = easeOutCubic(t), e0 = easeOutCubic(Math.max(0f, t - 0.16f));
            double ry = ty + (by - ty) * e1, ry0 = ty + (by - ty) * e0;
            if (projectInto(tx, ry0, tz, pA) && projectInto(tx, ry, tz, pB))
                ParticleFx.streak(c, pA[0], pA[1], pB[0], pB[1], 3.2f, fade(col1, 0.95f), 1.0f);
            orbXYZ(c, tx, ry, tz, 0.14 * sc, 0xFFFFFFFF, 1f);
        } else {
            float exp = Math.clamp((age - launch) / 2.0f, 0f, 1f);
            float inv = (float) Math.pow(1f - exp, 1.25);
            if (exp < 0.35f && projectInto(tx, by, tz, pA)) {
                float fk = 1f - exp / 0.35f;
                float fr = Math.clamp(focal * 2.1f * sc / pA[2], 16f, 220f);
                c.glow(pA[0], pA[1], fr, fade(col1, 0.65f * fk));
                c.glow(pA[0], pA[1], fr * 0.45f, fade(0xFFFFFFFF, 0.95f * fk));
            }
            rngState[0] = seed * 97L + 3;
            double ePrev = Math.max(0.0, exp - 0.08);
            for (int i = 0; i < 42; i++) {
                double th = nextRand(rngState) * Math.PI * 2;
                double ph = Math.acos(2 * nextRand(rngState) - 1);
                double spd = (2.2 + nextRand(rngState) * 3.4) * sc;
                double sp = Math.sin(ph) * spd;
                double vx = sp * Math.cos(th), vy = Math.cos(ph) * spd, vz = sp * Math.sin(th);
                if (!projectInto(tx + vx * exp, by + vy * exp - 2.4 * exp * exp, tz + vz * exp, pA)) continue;
                if (!projectInto(tx + vx * ePrev, by + vy * ePrev - 2.4 * ePrev * ePrev, tz + vz * ePrev, pB)) continue;
                int col = i % 3 == 0 ? 0xFFFFE59A : (i % 2 == 0 ? col1 : col2);
                float twinkle = exp > 0.55f ? (float) (0.55 + 0.45 * Math.sin(age * 22 + i * 3.7)) : 1f;
                ParticleFx.streak(c, pB[0], pB[1], pA[0], pA[1], Math.max(1.0f, 2.5f * inv), fade(col, inv * twinkle), 0.8f);
                float sz = Math.clamp(focal * 0.075f * sc / pA[2], 1.8f, 13f) * inv * twinkle;
                ParticleFx.draw(c, i % 4 == 0 ? ParticleFx.STAR : ParticleFx.ORB, pA[0], pA[1], sz, age * 4 + i, fade(col, inv * twinkle), 0.85f);
            }
        }
    }

    private static void killVortex(Canvas c, double tx, double ty, double tz, float age, float sc, int col1, int col2, long seed) {
        if (age > 2.2f) return;
        float t = age / 2.2f;
        double cy0 = ty + 1.05 * sc;
        if (t < 0.65f) {
            float p = t / 0.65f;
            float alpha = Math.min(1f, p * 2.5f);
            double coreR = (0.28 + 0.48 * p) * sc;
            if (projectInto(tx, cy0, tz, pA)) {
                float cr = Math.clamp(focal * (float) coreR / pA[2], 8f, 110f);
                c.glow(pA[0], pA[1], cr * 1.9f, fade(col2, 0.55f * alpha));
                c.fillDisc(pA[0], pA[1], cr * 0.72f, cr * 0.72f, 0, fade(0xFFFFFFFF, 0.92f * alpha), col1 & 0x00FFFFFF);
                c.ring(pA[0], pA[1], cr * 1.25f, 2.4f, fade(col1, 0.85f * alpha));
            }
            rngState[0] = seed * 53L + 11;
            for (int i = 0; i < 28; i++) {
                double a0 = nextRand(rngState) * Math.PI * 2 + p * (4.5 + (i % 3));
                double dist = (2.8 * (1f - p * 0.88f) + 0.2) * sc;
                double yOff = (nextRand(rngState) - 0.5) * 2.2 * sc * (1f - p * 0.75f);
                if (projectInto(tx + Math.cos(a0) * dist, cy0 + yOff, tz + Math.sin(a0) * dist, pA)) {
                    int col = i % 2 == 0 ? col1 : col2;
                    ParticleFx.draw(c, i % 3 == 0 ? ParticleFx.CRYSTAL : ParticleFx.STAR, pA[0], pA[1],
                            Math.clamp(focal * 0.085f * sc / pA[2], 2f, 14f) * alpha, (float) (a0 * 2), fade(col, alpha), 0.9f);
                }
            }
            fillWorldCircleXYZ(c, tx, ty, tz, (1.8 * (1f - p * 0.5)) * sc, fade(col2, 0.14f * alpha));
        } else {
            float e = (t - 0.65f) / 0.35f;
            float inv = (float) Math.pow(1f - e, 1.3);
            double r = (0.35 + easeOutCubic(e) * 4.2) * sc;
            fillWorldCircleXYZ(c, tx, ty, tz, r, fade(col1, 0.20f * inv));
            circleXYZ(c, tx, ty + 0.06, tz, r, 4.5f * inv + 0.8f, fade(col2, inv));
            circleXYZ(c, tx, cy0, tz, r * 0.65, 3.0f * inv + 0.6f, fade(0xFFFFFFFF, inv * 0.8f));
            rngState[0] = seed * 71L + 5;
            for (int i = 0; i < 24; i++) {
                double th = nextRand(rngState) * Math.PI * 2;
                double yOff = (nextRand(rngState) - 0.5) * 1.8 * sc;
                if (projectInto(tx + Math.cos(th) * r * 0.95, cy0 + yOff * (0.4 + e), tz + Math.sin(th) * r * 0.95, pA))
                    ParticleFx.draw(c, ParticleFx.ORB, pA[0], pA[1],
                            Math.clamp(focal * 0.095f * sc / pA[2], 2.2f, 16f) * inv, age * 5 + i, fade(i % 2 == 0 ? col1 : col2, inv), 1.0f);
            }
        }
    }

    // ==================== FIREFLY ====================
    private static final class Firefly {
        double x, y, z;
        final double ox, oy, oz;
        final double[] tx = new double[4], ty = new double[4], tz = new double[4];
        int tHead, tCount;
        final double phase, freqX, freqY, freqZ, ampX, ampY, ampZ;
        float age;
        final float life;
        final int seed;

        Firefly(double ox, double oy, double oz, float life, int seed) {
            this.ox = ox; this.oy = oy; this.oz = oz;
            this.x = ox; this.y = oy; this.z = oz;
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

        void pushTrail(double nx, double ny, double nz) {
            if (tCount > 0) {
                int last = (tHead + tCount - 1) & 3;
                double dx = nx - tx[last], dy = ny - ty[last], dz = nz - tz[last];
                if (dx * dx + dy * dy + dz * dz <= 0.0036) return;
            }
            if (tCount < 4) {
                int slot = (tHead + tCount) & 3;
                tx[slot] = nx; ty[slot] = ny; tz[slot] = nz;
                tCount++;
            } else {
                tx[tHead] = nx; ty[tHead] = ny; tz[tHead] = nz;
                tHead = (tHead + 1) & 3;
            }
        }
    }

    private static final java.util.ArrayList<Firefly> fireflies = new java.util.ArrayList<>();
    private static net.minecraft.world.level.Level fireflyLevel;

    private static void fireFlies(Canvas c, Minecraft mc, float pt, float dt, double time, boolean opt, double maxDistSq) {
        var m = Modules.FIRE_FLY;
        int want = m.getInt("count", 40);
        double radius = m.getFloat("radius", 8f);
        double despawnSq = (radius + 5.0) * (radius + 5.0);
        float sizeScale = m.getFloat("size", 100f) / 100f;
        double speed = m.getFloat("speed", 1.0f);
        int colMode = m.getInt("color", 0);
        int customCol = colMode == 3 ? custom(m) : 0;
        boolean firstPerson = mc.options.getCameraType().isFirstPerson();

        if (fireflyLevel != mc.level) {
            fireflies.clear();
            fireflyLevel = mc.level;
        }
        Vec3 playerPos = mc.player.getPosition(pt);
        double ppx = playerPos.x, ppy = playerPos.y, ppz = playerPos.z;

        while (fireflies.size() < want) {
            double ang = random.nextDouble() * Math.PI * 2;
            double dist = 3.0 + random.nextDouble() * Math.max(0.5, radius - 3.0);
            double dy = -0.6 + random.nextDouble() * 4.4;
            fireflies.add(new Firefly(ppx + Math.cos(ang) * dist, ppy + dy, ppz + Math.sin(ang) * dist,
                    4.5f + random.nextFloat() * 4.5f, random.nextInt(1000)));
        }

        int write = 0;
        int total = fireflies.size();
        for (int i = 0; i < total; i++) {
            Firefly f = fireflies.get(i);
            f.age += dt;
            if (f.age >= f.life) continue;
            double tt = time * speed + f.phase;
            double nx = f.ox + Math.sin(tt * f.freqX) * f.ampX;
            double ny = f.oy + f.age * 0.14 * speed + Math.sin(tt * f.freqY) * f.ampY;
            double nz = f.oz + Math.cos(tt * f.freqZ) * f.ampZ;
            double rdx = nx - ppx, rdy = ny - ppy, rdz = nz - ppz;
            if (rdx * rdx + rdy * rdy + rdz * rdz > despawnSq) continue;
            f.x = nx; f.y = ny; f.z = nz;
            f.pushTrail(nx, ny, nz);
            fireflies.set(write++, f);

            if (firstPerson) {
                double ex = nx - eyeX, ey = ny - eyeY, ez = nz - eyeZ;
                if (ex * ex + ey * ey + ez * ez < 2.25) continue;
            }
            if (opt && (!Optimizer.withinDistanceSq(nx, ny, nz, maxDistSq) || !Optimizer.inFrustum(nx, ny, nz, 1.8))) continue;
            // Project BEFORE raycasting so off-screen fireflies never call mc.level.clip()
            if (!projectInto(nx, ny, nz, pA)) continue;
            if (pA[0] < -48 || pA[0] > c.width + 48 || pA[1] < -48 || pA[1] > c.height + 48) continue;
            if (!visible(mc, nx, ny, nz)) continue;

            float lifeFade = Math.min(1f, Math.min(f.age / 0.8f, (f.life - f.age) / 1.0f));
            float twinkle = (float) (0.55 + 0.45 * Math.sin(time * (2.6 + (f.seed % 3) * 0.8) + f.phase));
            float a = Math.clamp(lifeFade * twinkle, 0f, 1f);

            int col = switch (colMode) {
                case 1 -> lerp(0xFFFFB830, 0xFFFFF090, (float) (0.5 + 0.5 * Math.sin(f.phase + time)));
                case 2 -> hsbToRgb((float) ((time * 0.15 + f.seed * 0.01) % 1.0), 0.78f, 1f);
                case 3 -> customCol;
                default -> (f.seed & 1) == 0 ? Config.from() : Config.to();
            };

            int tc = f.tCount;
            if (tc >= 2) {
                float baseW = Math.clamp(focal * 0.015f * sizeScale / pA[2], 0.8f, 2.8f);
                int s0 = f.tHead & 3;
                boolean hasPrev = projectInto(f.tx[s0], f.ty[s0], f.tz[s0], pB);
                float px0 = pB[0], py0 = pB[1];
                for (int idx = 1; idx < tc; idx++) {
                    int sl = (f.tHead + idx) & 3;
                    boolean ok = projectInto(f.tx[sl], f.ty[sl], f.tz[sl], pC);
                    if (hasPrev && ok) {
                        float k = (float) (idx + 1) / tc;
                        c.line(baseW * k, fade(col, a * 0.36f * k), px0, py0, pC[0], pC[1]);
                    }
                    hasPrev = ok;
                    px0 = pC[0]; py0 = pC[1];
                }
            }

            float r = Math.clamp(focal * 0.072f * sizeScale / pA[2], 2.4f, 19f);
            ParticleFx.draw(c, ParticleFx.ORB, pA[0], pA[1], r, (float) (time + f.phase), fade(col, a), 1.05f);
        }
        if (write < total) fireflies.subList(write, total).clear();
    }

    private static void damagePops(Canvas c, Minecraft mc, double time, boolean opt, double maxDistSq) {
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

            Vec3 bp = pop.pos(), bv = pop.vel();
            double px = bp.x + bv.x * ageSec;
            double py = bp.y + bv.y * ageSec - 0.95 * ageSec * ageSec;
            double pz = bp.z + bv.z * ageSec;
            if (opt && (!Optimizer.withinDistanceSq(px, py, pz, maxDistSq) || !Optimizer.inFrustum(px, py, pz, 2.0))) continue;
            if (!projectInto(px, py, pz, pA)) continue;
            if (!visible(mc, px, py, pz)) continue;

            float popIn = VisualFx.easeOutBack(Math.min(1f, t * 4.5f));
            float fadeOut = t < 0.65f ? 1f : (1f - (t - 0.65f) / 0.35f);
            float alpha = Math.clamp(fadeOut * fadeOut * 1.15f, 0f, 1f);
            float fontSize = Math.clamp(focal * 0.046f * scale / Math.max(1.2f, pA[2]), 10.5f, 24f * scale)
                    * (pop.crit() ? 1.18f : 1f) * Math.max(0.25f, popIn);

            int col = switch (colMode) {
                case 0 -> pop.crit() ? VisualFx.lerp(Config.to(), 0xFFFFE066, 0.45f) : Config.accent();
                case 2 -> pop.crit() ? VisualFx.lerp(customCol, 0xFFFFE066, 0.4f) : customCol;
                default -> pop.crit() ? 0xFFFFC840 : 0xFFFF6B7A;
            };

            String txt = pop.text();
            float tw = c.textWidth(txt, fontSize, true);
            float tx = pA[0] - tw * 0.5f;
            float ty = pA[1];

            if (pop.crit() && style != 2) {
                c.additive(true);
                ParticleFx.draw(c, ParticleFx.STAR, pA[0], ty, fontSize * 1.05f, (float) (time * 3 + pop.seed()), fade(col, alpha * 0.38f), 0.7f);
                c.additive(false);
            }
            if (style == 0) {
                c.glowText(txt, tx, ty, fontSize, true, fade(0xFFFFFFFF, alpha), fade(col, alpha * 0.92f), pop.crit() ? 7f : 5f);
                c.text(txt, tx, ty, fontSize, true, fade(VisualFx.lerp(col, 0xFFFFFFFF, 0.35f), alpha));
            } else if (style == 1) {
                c.text(txt, tx + 1f, ty + 1f, fontSize, true, fade(0xFF000000, alpha * 0.7f));
                c.text(txt, tx, ty, fontSize, true, fade(col, alpha));
            } else {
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
                c.glowText(tag, pA[0] - cw * 0.5f, ty - fontSize * 0.72f, cs, true, fade(0xFFFFE57F, alpha), fade(0xFFFF7A00, alpha * 0.8f), 4f);
            }
        }
    }

    private static int crystalColor(int cMode, int seed, double time, int customCol) {
        return switch (cMode) {
            case 1 -> hsbToRgb((float) ((time * 0.28 + seed * 0.06) % 1.0), 0.78f, 1f);
            case 2 -> lerp(customCol, 0xFFFFFFFF, (float) (0.08 + 0.14 * Math.sin(seed * 1.9 + time * 1.4)));
            default -> lerp(Config.from(), Config.to(), (float) (0.5 + 0.5 * Math.sin(seed * 1.7 + time * 0.9)));
        };
    }

    private static void crystalEffects(Canvas c, double time, boolean opt, double maxDistSq) {
        if (CrystalFx.bursts.isEmpty()) return;
        var m = Modules.CRYSTAL_EFFECT;
        float life = Math.max(250f, m.getFloat("duration", 950f));
        float size = m.getFloat("size", 100f) / 100f;
        int count = m.getInt("particles", 28);
        float glow = m.getFloat("glow", 100f) / 100f;
        int cMode = m.getInt("color", 0);
        int custom = custom(m);
        long now = System.currentTimeMillis();
        while (!CrystalFx.bursts.isEmpty() && (now - CrystalFx.bursts.peekFirst().born()) >= life) {
            CrystalFx.bursts.pollFirst();
        }

        for (var b : CrystalFx.bursts) {
            float age = (now - b.born()) / life;
            if (age < 0 || age >= 1f) continue;
            Vec3 bp = b.pos();
            double bx = bp.x, by = bp.y, bz = bp.z;
            if (opt && (!Optimizer.withinDistanceSq(bx, by, bz, maxDistSq) || !Optimizer.inFrustum(bx, by, bz, b.radius() * size * 2.0 + 2.5))) continue;

            float ease = VisualFx.easeOutCubic(age);
            float easeSlow = VisualFx.easeOutQuart(age);
            float alpha = (float) Math.pow(1f - age, 1.38);
            int seed = (int) (b.seed() & 31);
            int col1 = crystalColor(cMode, seed, time, custom);
            int col2 = cMode == 2 ? lerp(custom, 0xFFFFFFFF, 0.35f) : crystalColor(cMode, seed + 6, time + 0.35, custom);

            double r1 = (0.45 + ease * b.radius() * 1.45) * size;
            double r2 = (0.25 + easeSlow * b.radius() * 1.02) * size;
            double gy = by + 0.06;
            fillWorldCircleXYZ(c, bx, gy, bz, r1 * 0.92, fade(col1, alpha * 0.16f * Math.min(1.2f, glow)));

            float w1 = Math.max(1.2f, 4.4f * alpha * size);
            circleXYZ(c, bx, gy, bz, r1, w1 * 2.5f, fade(col1, alpha * 0.24f * glow));
            circleXYZ(c, bx, gy, bz, r1, w1, fade(col1, alpha * 0.92f * glow));
            circleXYZ(c, bx, gy, bz, r1, Math.max(0.7f, w1 * 0.35f), fade(0xFFFFFFFF, alpha * 0.78f));

            float w2 = Math.max(0.9f, 2.6f * alpha * size);
            double gy2 = gy + 0.10 + ease * 0.22;
            circleXYZ(c, bx, gy2, bz, r2, w2 * 2.2f, fade(col2, alpha * 0.22f * glow));
            circleXYZ(c, bx, gy2, bz, r2, w2, fade(col2, alpha * 0.80f * glow));

            double tilt = ((b.seed() % 7) - 3) * 0.18 + 0.36;
            double yaw = (b.seed() & 255) * 0.025 + age * 0.55;
            double ct = Math.cos(tilt), st = Math.sin(tilt), cy0 = Math.cos(yaw), sy0 = Math.sin(yaw);
            double rTilt = (0.35 + ease * b.radius() * 1.15) * size;
            boolean hasPrev = false;
            float px0 = 0, py0 = 0;
            float tiltW = Math.max(0.9f, 2.2f * alpha);
            for (int k = 0; k <= 32; k++) {
                double a = k * (Math.PI * 2.0 / 32.0);
                double x = Math.cos(a) * rTilt, z = Math.sin(a) * rTilt;
                double y = z * st, zt = z * ct;
                boolean ok = projectInto(bx + x * cy0 - zt * sy0, by + y + 0.35, bz + x * sy0 + zt * cy0, pA);
                if (ok && hasPrev) {
                    c.line(tiltW, fade(lerp(col1, col2, k / 32f), alpha * 0.62f * glow), px0, py0, pA[0], pA[1]);
                }
                hasPrev = ok;
                px0 = pA[0]; py0 = pA[1];
            }

            if (projectInto(bx, by + 0.35, bz, pA)) {
                float flashEnv = (float) Math.pow(1f - age, 2.4);
                float flashR = Math.clamp(focal * (0.95f + ease * 1.35f) * size / pA[2], 14f, 190f);
                c.glow(pA[0], pA[1], flashR * 1.45f, fade(col1, 0.42f * flashEnv * glow));
                c.glow(pA[0], pA[1], flashR * 0.72f, fade(0xFFFFFFFF, 0.68f * flashEnv));
            }
            drawLightPillarXYZ(c, bx, by - 0.45, bz, (3.4 + ease * 6.8) * size, 0.52 * size * (1f - age * 0.65f),
                    fade(col1, alpha * 0.46f * glow), fade(col2, 0f));

            double ePrev = Math.max(0.0, ease - 0.11);
            for (int i = 0; i < count; i++) {
                double ang = b.seed() * 0.001 + i * (Math.PI * 2.0 / count) * 1.618;
                double elev = Math.sin(i * 2.31 + b.seed()) * 0.72 + 0.14;
                double speed = (2.4 + (i % 5) * 0.92) * size;
                double dist = speed * ease, dPrev = speed * ePrev;
                double ca = Math.cos(ang) * Math.cos(elev), sa = Math.sin(ang) * Math.cos(elev), se = Math.sin(elev);
                if (!projectInto(bx + ca * dist, by + se * dist + ease * 0.85 - age * age * 1.65, bz + sa * dist, pA)) continue;
                float twinkle = (float) (0.76 + 0.24 * Math.sin(time * 18.0 + i * 2.7));
                float sz = Math.clamp(focal * 0.088f * size / Math.max(1.0f, pA[2]), 2.2f, 18f) * alpha * twinkle;
                int tint = (i & 1) == 0 ? col1 : col2;
                if (projectInto(bx + ca * dPrev, by + se * dPrev + ePrev * 0.85 - age * age * 1.45, bz + sa * dPrev, pB)) {
                    ParticleFx.streak(c, pB[0], pB[1], pA[0], pA[1], Math.max(1.0f, sz * 0.30f), fade(tint, alpha * 0.92f), glow);
                }
                int shape = (i % 3 == 0) ? ParticleFx.CRYSTAL : (i % 3 == 1 ? ParticleFx.STAR : ParticleFx.ORB);
                ParticleFx.draw(c, shape, pA[0], pA[1], sz, (float) (time * 3.2 + i), fade(lerp(tint, 0xFFFFFFFF, 0.25f), alpha * twinkle), glow);
            }
        }
    }

    private static void totemWorldEffects(Canvas c, Minecraft mc, float pt, double time, boolean opt, double maxDistSq) {
        if (TotemFx.pops.isEmpty()) return;
        var m = Modules.TOTEM_EFFECTS;
        int count = m.getInt("particles", 34);
        float size = m.getFloat("size", 100f) / 100f;
        long now = System.currentTimeMillis();
        while (!TotemFx.pops.isEmpty() && (now - TotemFx.pops.peekFirst().born()) >= 1550L) {
            TotemFx.pops.pollFirst();
        }
        int col1 = TotemFx.color(0f);
        int col2 = TotemFx.color(1f);

        for (var pop : TotemFx.pops) {
            float age = (now - pop.born()) / 1550f;
            if (age < 0 || age >= 1f) continue;
            Vec3 center = pop.pos();
            double cx3 = center.x, cy3 = center.y, cz3 = center.z;
            if (mc.level != null) {
                Entity live = mc.level.getEntity(pop.entityId());
                if (live != null && live.isAlive()) {
                    Vec3 lp = live.getPosition(pt);
                    cx3 = lp.x; cy3 = lp.y + live.getBbHeight() * 0.52; cz3 = lp.z;
                }
            }
            if (opt && (!Optimizer.withinDistanceSq(cx3, cy3, cz3, maxDistSq) || !Optimizer.inFrustum(cx3, cy3, cz3, 3.0 * size + 1.5))) continue;

            float ease = VisualFx.easeOutCubic(age);
            float alpha = (float) Math.pow(1f - age, 1.42);
            double r1 = (0.38 + ease * 2.25) * size;
            double r2 = (0.28 + ease * 1.60) * size;
            float wRing = Math.max(1.0f, 3.2f * alpha * size);
            double y1 = cy3 - 0.55 + ease * 0.95;
            circleXYZ(c, cx3, y1, cz3, r1, wRing * 2.2f, fade(col1, alpha * 0.22f));
            circleXYZ(c, cx3, y1, cz3, r1, wRing, fade(col1, alpha * 0.92f));
            circleXYZ(c, cx3, cy3 + 0.35 - ease * 0.35, cz3, r2, Math.max(0.8f, wRing * 0.72f), fade(col2, alpha * 0.78f));

            drawLightPillarXYZ(c, cx3, cy3 - 1.0, cz3, 4.4 * size * (0.45 + ease * 0.65), 0.42 * size * alpha,
                    fade(col1, alpha * 0.40f), fade(col2, 0f));

            for (int i = 0; i < count; i++) {
                double frac = i / (double) Math.max(1, count);
                double ang = frac * Math.PI * 2.0 + time * 2.1 + age * 2.6 + pop.seed() * 0.001;
                double rad = (0.36 + ease * (1.05 + (i % 4) * 0.42)) * size;
                double yy = cy3 + (frac - 0.38) * 2.1 + ease * 1.65 - age * age * 0.85;
                if (!projectInto(cx3 + Math.cos(ang) * rad, yy, cz3 + Math.sin(ang) * rad, pA)) continue;
                float twinkle = (float) (0.72 + 0.28 * Math.sin(time * 14.0 + i * 2.1));
                float sz = Math.clamp(focal * 0.075f * size / Math.max(1.0f, pA[2]), 2.0f, 15f) * alpha * twinkle;
                int tint = (i & 1) == 0 ? col1 : col2;
                if (i % 3 == 0) {
                    double angPrev = ang - 0.14;
                    double radPrev = Math.max(0.2, rad - 0.09 * size);
                    if (projectInto(cx3 + Math.cos(angPrev) * radPrev, yy - 0.08, cz3 + Math.sin(angPrev) * radPrev, pB)) {
                        ParticleFx.streak(c, pB[0], pB[1], pA[0], pA[1], Math.max(0.9f, sz * 0.26f), fade(tint, alpha * 0.85f), 0.9f);
                    }
                }
                int shape = switch (i % 3) {
                    case 0 -> ParticleFx.STAR;
                    case 1 -> ParticleFx.ORB;
                    default -> ParticleFx.CRYSTAL;
                };
                ParticleFx.draw(c, shape, pA[0], pA[1], sz, (float) (time * 2.6 + i),
                        fade(lerp(tint, 0xFFFFFFFF, 0.25f), alpha * twinkle), 1.0f);
            }
        }
    }
}
