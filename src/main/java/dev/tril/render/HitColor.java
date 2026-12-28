package dev.tril.render;

import dev.tril.config.Config;
import dev.tril.game.Game;
import dev.tril.modules.Modules;

/** Computes custom entity hit overlay color with smooth fade. */
public final class HitColor {
    public static final int VANILLA_ARGB = 0xB2FF0000;
    private static int lastPacked = VANILLA_ARGB;

    private HitColor() {}

    public static int currentArgb() {
        if (!Modules.CUSTOM_HIT_COLOR.enabled) return VANILLA_ARGB;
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
                float smooth = k * k * (3f - 2f * k);
                alpha *= 0.30f + 0.70f * smooth;
                bright *= 0.90f + 0.25f * smooth;
            }
        }

        int r = Math.clamp(Math.round(((base >> 16) & 255) * bright), 0, 255);
        int g = Math.clamp(Math.round(((base >> 8) & 255) * bright), 0, 255);
        int b = Math.clamp(Math.round((base & 255) * bright), 0, 255);
        int a = Math.clamp(Math.round(alpha * 255f), 0, 255);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static boolean dirty(int next) {
        if (next == lastPacked) return false;
        lastPacked = next;
        return true;
    }
}
