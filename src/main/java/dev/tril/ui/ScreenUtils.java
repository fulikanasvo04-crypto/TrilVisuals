package dev.tril.ui;

import dev.tril.config.Config;
import dev.tril.game.Fullbright;
import dev.tril.game.Game;
import dev.tril.game.SessionStats;
import dev.tril.modules.Modules;
import dev.tril.render.Canvas;
import dev.tril.render.VisualFx;
import net.minecraft.client.Minecraft;

import java.util.List;

/**
 * Renders the legitimate visual/QoL utility overlays:
 * {@code Ambience}, {@code SpeedLines}, {@code HitFlash}, {@code Compass}, and {@code SessionStats}.
 */
final class ScreenUtils {
    private static float smoothSpeed;
    private static long seenHit;
    private static int lastHurtTime;
    private static float hitFlash, critFlash, hurtFlash;

    private ScreenUtils() {}

    static void drawBack(Canvas c, Minecraft mc, float dt, boolean inGame) {
        if (!inGame || mc.player == null) return;
        if (Fullbright.screenBoost()) {
            float a = Fullbright.boostAlpha();
            if (a > 0.005f) c.rect(0, 0, c.width, c.height, 0, VisualFx.fade(0xFFF6FAFF, a));
        }
        if (Modules.AMBIENCE.enabled) ambience(c);
        if (Modules.SPEED_LINES.enabled) speedLines(c, mc, dt);
        if (Modules.HIT_FLASH.enabled) hitFlashOverlay(c, mc, dt);
    }

    static void drawFront(Canvas c, Minecraft mc, float dt, boolean editable, boolean inGame) {
        if (mc.player == null) return;
        if (inGame && Modules.COMPASS.enabled) compass(c, mc);
        if (Modules.SESSION_STATS.enabled && Modules.SESSION_STATS.getBool("hud", true)) {
            sessionCard(c, dt, editable);
        }
    }

    private static void ambience(Canvas c) {
        var m = Modules.AMBIENCE;
        int mode = m.getInt("mode", 0);
        float strength = m.getFloat("strength", 18f) / 100f;
        float vig = m.getFloat("vignette", 28f) / 100f;

        int tint, edge;
        switch (mode) {
            case 1 -> { tint = 0x1A2B6D; edge = 0x05081A; } // Cyber Night
            case 2 -> { tint = 0xFF8CC8; edge = 0x3B1030; } // Sakura Dream
            case 3 -> { tint = 0x67E8F9; edge = 0x082032; } // Crystal Ice
            case 4 -> { tint = 0xB8894E; edge = 0x24160A; } // Vintage
            case 5 -> {
                tint = ((m.getInt("r", 255) & 0xFF) << 16) | ((m.getInt("g", 160) & 0xFF) << 8) | (m.getInt("b", 120) & 0xFF);
                edge = 0x090A10;
            }
            default -> { tint = 0xFF9E44; edge = 0x2E1106; } // Warm Sunset
        }
        if (strength > 0.005f) c.rect(0, 0, c.width, c.height, 0, VisualFx.fade(0xFF000000 | tint, strength));
        if (vig > 0.005f) c.vignette(VisualFx.fade(0xFF000000 | edge, vig));
    }

    private static void speedLines(Canvas c, Minecraft mc, float dt) {
        var m = Modules.SPEED_LINES;
        var p = mc.player;
        double dx = p.getX() - p.xo;
        double dy = p.getY() - p.yo;
        double dz = p.getZ() - p.zo;
        float instant = (float) (Math.sqrt(dx * dx + dy * dy + dz * dz) * 20.0);
        smoothSpeed += (instant - smoothSpeed) * (1f - (float) Math.exp(-8f * dt));

        float minSpd = m.getFloat("minSpeed", 7.0f);
        float intensity = Math.clamp((smoothSpeed - minSpd) / 11f, 0f, 1f);
        if (intensity <= 0.02f) return;

        float baseAlpha = (m.getFloat("alpha", 55f) / 100f) * intensity;
        int density = m.getInt("density", 26);
        int colMode = m.getInt("color", 1);
        double time = (System.currentTimeMillis() % 1_000_000) / 1000.0;
        float cx = c.width * 0.5f, cy = c.height * 0.5f;
        float maxR = (float) Math.hypot(cx, cy) * 1.06f;
        int custom = 0xFF000000 | ((m.getInt("r", 255) & 0xFF) << 16) | ((m.getInt("g", 255) & 0xFF) << 8) | (m.getInt("b", 255) & 0xFF);

        c.additive(true);
        try {
            for (int i = 0; i < density; i++) {
                float hash = frac((float) Math.sin(i * 127.1 + 311.7) * 43758.5453f);
                float hash2 = frac((float) Math.sin(i * 269.5 + 183.3) * 19532.11f);
                double ang = (i * (Math.PI * 2.0 / density)) + (hash - 0.5) * 0.24;
                float cycle = frac((float) (time * (2.6 + hash2 * 2.2) + hash));
                float outer = maxR * (1.02f - cycle * 0.14f);
                float len = maxR * (0.14f + 0.22f * hash2) * (0.55f + 0.55f * intensity);
                float inner = Math.max(Math.min(cx, cy) * 0.62f, outer - len);
                if (outer <= inner + 2f) continue;

                float pulse = (float) Math.sin(cycle * Math.PI);
                float a = baseAlpha * (0.35f + 0.65f * pulse);
                if (a <= 0.01f) continue;

                int col = switch (colMode) {
                    case 0 -> 0xFFFFFFFF;
                    case 2 -> VisualFx.chroma(time * 0.35, i / (float) density, 0.72f, 1f);
                    case 3 -> custom;
                    default -> VisualFx.lerp(Config.from(), Config.to(), hash);
                };
                float cos = (float) Math.cos(ang), sin = (float) Math.sin(ang);
                float x0 = cx + cos * inner, y0 = cy + sin * inner;
                float x1 = cx + cos * outer, y1 = cy + sin * outer;
                float w = 1.0f + 1.4f * hash2;
                c.line(w * 2.4f, VisualFx.fade(col, a * 0.25f), x0, y0, x1, y1);
                c.line(w, VisualFx.fade(0xFFFFFFFF, a * 0.72f), x0 + (x1 - x0) * 0.25f, y0 + (y1 - y0) * 0.25f, x1, y1);
            }
        } finally {
            c.additive(false);
        }
    }

    private static void hitFlashOverlay(Canvas c, Minecraft mc, float dt) {
        var m = Modules.HIT_FLASH;
        float strength = m.getFloat("strength", 45f) / 100f;
        long now = System.currentTimeMillis();

        if (Game.lastHit != seenHit) {
            seenHit = Game.lastHit;
            if (now - seenHit < 300L) {
                if (Game.crit && m.getBool("onCrit", true)) critFlash = 1f;
                else if (m.getBool("onHit", true)) hitFlash = 1f;
            }
        }
        int curHurt = mc.player.hurtTime;
        if (curHurt > lastHurtTime && m.getBool("onHurt", true)) hurtFlash = 1f;
        lastHurtTime = curHurt;

        float decay = (float) Math.exp(-7.5 * dt);
        hitFlash *= decay;
        critFlash *= (float) Math.exp(-5.8 * dt);
        hurtFlash *= (float) Math.exp(-6.2 * dt);

        int custom = 0xFF000000 | ((m.getInt("r", 120) & 0xFF) << 16) | ((m.getInt("g", 220) & 0xFF) << 8) | (m.getInt("b", 255) & 0xFF);
        int baseCol = m.getInt("color", 0) == 1 ? custom : Config.accent();

        if (hitFlash > 0.02f) c.vignette(VisualFx.fade(baseCol, hitFlash * strength * 0.55f));
        if (critFlash > 0.02f) c.vignette(VisualFx.fade(0xFFFFB830, critFlash * strength * 0.72f));
        if (hurtFlash > 0.02f) c.vignette(VisualFx.fade(0xFFE01E37, hurtFlash * strength * 0.85f));
    }

    private static void compass(Canvas c, Minecraft mc) {
        var m = Modules.COMPASS;
        float w = m.getFloat("width", 280f);
        float y = m.getFloat("y", 10f);
        float alpha = m.getFloat("alpha", 82f) / 100f;
        boolean showDeg = m.getBool("deg", true);
        float h = 26f;
        float x = Math.round((c.width - w) * 0.5f);
        float cx = x + w * 0.5f;

        c.alpha(alpha);
        c.glassPanel(x, y, w, h, 9f, 0xCC101218, Config.from(), Config.to());

        float yaw = mc.player.getYRot();
        float spanDeg = 180f;
        float pxPerDeg = (w - 18f) / spanDeg;

        c.clip(x + 6f, y + 1f, w - 12f, h - 2f);
        for (int deg = 0; deg < 360; deg += 15) {
            float diff = wrap180(deg - yaw);
            if (Math.abs(diff) > spanDeg * 0.54f) continue;
            float sx = cx + diff * pxPerDeg;
            float falloff = Math.clamp(1f - Math.abs(diff) / (spanDeg * 0.52f), 0f, 1f);
            float f = falloff * falloff;
            int norm = deg;
            String label = switch (norm) {
                case 0 -> "S";
                case 45 -> "SW";
                case 90 -> "W";
                case 135 -> "NW";
                case 180 -> "N";
                case 225 -> "NE";
                case 270 -> "E";
                case 315 -> "SE";
                default -> null;
            };
            if (label != null) {
                boolean major = norm % 90 == 0;
                int col = norm == 180 ? 0xFFFF5E7E : (major ? 0xFFFFFFFF : Canvas.MUTED);
                c.line(major ? 1.4f : 1.0f, VisualFx.fade(major ? Config.accent() : 0xFFFFFFFF, f * (major ? 0.85f : 0.45f)),
                        sx, y + h - (major ? 7f : 5f), sx, y + h - 2f);
                c.centered(label, sx, y + h * 0.44f, major ? 11f : 9.2f, major, VisualFx.fade(col, f));
            } else {
                c.line(0.9f, VisualFx.fade(0xFFFFFFFF, f * 0.28f), sx, y + h - 4f, sx, y + h - 2f);
            }
        }
        c.unclip();

        // Center glowing marker needle
        c.line(1.6f, VisualFx.fade(Config.accent(), 0.95f), cx, y + 1f, cx, y + h - 1f);
        c.poly(Config.from(), Config.to(), cx - 4f, y - 0.5f, cx + 4f, y - 0.5f, cx, y + 4.5f);

        if (showDeg) {
            int degNorm = Math.floorMod(Math.round(yaw), 360);
            String degTxt = degNorm + "°";
            float dw = c.textWidth(degTxt, 9f, true) + 10f;
            float dx = cx - dw * 0.5f, dy = y + h + 3f;
            c.rect(dx, dy, dw, 14f, 4.5f, 0xCC101218);
            c.gradientBorder(dx, dy, dw, 14f, 4.5f, 0.8f, Config.from(), Config.to());
            c.centered(degTxt, cx, dy + 7.2f, 9f, true, Canvas.TEXT);
        }
        c.alpha(1f);
    }

    private static void sessionCard(Canvas c, float dt, boolean editable) {
        var m = Modules.SESSION_STATS;
        float k = m.getFloat("size", 100f) / 100f;
        float w = 152f;
        List<String[]> rows = List.of(
                new String[]{Text.t("Время", "Time"), SessionStats.playtime()},
                new String[]{Text.t("Убийства / Смерти", "Kills / Deaths"), SessionStats.kills + " / " + SessionStats.deaths},
                new String[]{Text.t("Удары (криты)", "Hits (crits)"), SessionStats.hits + " (" + SessionStats.crits + ")"},
                new String[]{Text.t("Серия (лучшая)", "Streak (best)"), SessionStats.streak + " (" + SessionStats.bestStreak + ")"}
        );
        float h = 34f + rows.size() * 15f;
        float[] p = Hud.place(c, "SessionStats", 8f, 52f, w * k, h * k, dt, editable);
        c.push(p[0], p[1], k);
        c.panel(0, 0, w, h);
        c.icon("clock", 10, 8, 12, Config.accent());
        c.text(Text.t("Сессия", "Session"), 28, 14.5f, 11.5f, true, Canvas.TEXT);
        c.rect(10, 26, w - 20, 1, 0, Canvas.OUTLINE);
        for (int i = 0; i < rows.size(); i++) {
            String[] r = rows.get(i);
            float ry = 39f + i * 15f;
            c.text(r[0], 10, ry, 9.8f, false, Canvas.MUTED);
            c.text(r[1], w - 10 - c.textWidth(r[1], 9.8f, true), ry, 9.8f, true, Config.accent());
        }
        c.pop();
    }

    private static float frac(float v) { return v - (float) Math.floor(v); }

    private static float wrap180(float deg) {
        float d = (deg + 180f) % 360f;
        if (d < 0f) d += 360f;
        return d - 180f;
    }
}
