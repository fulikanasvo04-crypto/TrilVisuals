package dev.tril.render;

import dev.tril.config.Config;
import dev.tril.game.Game;
import dev.tril.modules.Modules;

/** Computes custom entity hit overlay color with smooth fade. */
public final class HitColor {
    private static int lastPacked = -1;

    private HitColor() {}

    public static int currentArgb() {
        if (!Modules.CUSTOM_HIT_COLOR.enabled) return 0xB2FF0000;
        var m = Modules.CUSTOM_HIT_COLOR;
        int base = switch (m.getInt("color", 0)) {
            case 1 -> 0xFFFF2442;
            case 2 -> Geo.rgb(m.getFloat("r", 255), m.getFloat("g", 100), m.getFloat("b", 40));
            default -> Geo.lerp(Config.from(), Config.to(), 0.5f);
        };
        float bright = m.getFloat("bright", 100f) / 100f;
        float alpha = m.getFloat("alpha", 65f) / 100f;

        if (m.getBool("fade", true)) {
            long elapsed = System.currentTimeMillis() - Game.lastHit;
            float fadeMs = Math.max(100f, m.getFloat("fadeMs", 420f));
            if (elapsed >= 0 && elapsed < fadeMs) {
                float k = 1f - elapsed / fadeMs;
                alpha *= 0.35f + 0.65f * k * k;
            }
        }

        int r = Math.min(255, Math.round(((base >> 16) & 255) * bright));
        int g = Math.min(255, Math.round(((base >> 8) & 255) * bright));
        int b = Math.min(255, Math.round((base & 255) * bright));
        int a = Math.clamp(Math.round(alpha * 255f), 0, 255);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static boolean dirty(int next) {
        if (next == lastPacked) return false;
        lastPacked = next;
        return true;
    }
}
