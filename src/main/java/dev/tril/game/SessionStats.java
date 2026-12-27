package dev.tril.game;

import dev.tril.modules.Modules;
import dev.tril.ui.Hud;
import dev.tril.ui.Text;
import net.minecraft.client.Minecraft;

/**
 * Tracks non-invasive session combat & playtime stats (kills, hits, crits, deaths,
 * killstreak) and shows optional milestone toasts via {@link Hud#notify(String)}.
 */
public final class SessionStats {
    public static long startedAt = System.currentTimeMillis();
    public static int hits, crits, kills, deaths, streak, bestStreak;
    private static int multiCount;
    private static long lastKillAt;
    private static boolean wasDead, inWorld;

    private SessionStats() {}

    static void onAttack(boolean crit) {
        hits++;
        if (crit) crits++;
    }

    static void onKill(boolean isPlayer) {
        kills++;
        streak++;
        if (streak > bestStreak) bestStreak = streak;
        long now = System.currentTimeMillis();
        if (now - lastKillAt <= 12_000L) multiCount++;
        else multiCount = 1;
        lastKillAt = now;

        if (Modules.SESSION_STATS.enabled && Modules.SESSION_STATS.getBool("toasts", true)) {
            String msg = null;
            if (isPlayer) {
                if (multiCount == 2) msg = Text.t("ДВОЙНОЕ УБИЙСТВО! ×2", "DOUBLE KILL! ×2");
                else if (multiCount == 3) msg = Text.t("ТРОЙНОЕ УБИЙСТВО! ×3", "TRIPLE KILL! ×3");
                else if (multiCount == 4) msg = Text.t("КВАДРО УБИЙСТВО! ×4", "QUADRA KILL! ×4");
                else if (multiCount >= 5) msg = Text.t("МЕГА УБИЙСТВО! ×" + multiCount, "RAMPAGE! ×" + multiCount);
                else if (streak >= 5 && streak % 5 == 0) msg = Text.t("Серия побед: " + streak + "!", "Killstreak: " + streak + "!");
            }
            if (msg != null) Hud.notify(msg);
        }
    }

    static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            if (inWorld) {
                reset();
                inWorld = false;
            }
            return;
        }
        if (!inWorld) {
            inWorld = true;
            startedAt = System.currentTimeMillis();
        }
        boolean dead = mc.player.isDeadOrDying();
        if (dead && !wasDead) {
            deaths++;
            streak = 0;
            multiCount = 0;
        }
        wasDead = dead;
    }

    public static String playtime() {
        long sec = Math.max(0L, (System.currentTimeMillis() - startedAt) / 1000L);
        long h = sec / 3600L;
        long m = (sec % 3600L) / 60L;
        long s = sec % 60L;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%02d:%02d", m, s);
    }

    public static void reset() {
        startedAt = System.currentTimeMillis();
        hits = 0;
        crits = 0;
        kills = 0;
        deaths = 0;
        streak = 0;
        bestStreak = 0;
        multiCount = 0;
        lastKillAt = 0L;
        wasDead = false;
    }
}
