package dev.tril.game;

import dev.tril.modules.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Tracks real HP loss on entities that the player personally attacked and
 * exposes floating damage numbers for {@code WorldFx} to render.
 */
public final class DamagePop {
    public record Pop(Vec3 pos, Vec3 vel, String text, boolean crit, long born, long lifeMs, int seed) {}

    private static final class Pending {
        final LivingEntity entity;
        final float hpBefore;
        final boolean crit;
        final long at;

        Pending(LivingEntity entity, float hpBefore, boolean crit, long at) {
            this.entity = entity;
            this.hpBefore = hpBefore;
            this.crit = crit;
            this.at = at;
        }
    }

    public static final List<Pop> pops = new ArrayList<>();
    private static final Map<Integer, Pending> pending = new HashMap<>();
    private static final Random RNG = new Random();

    private DamagePop() {}

    static void onAttack(LivingEntity entity, boolean crit) {
        if (!Modules.DAMAGE_POP.enabled || entity == null || !entity.isAlive()) return;
        float hp = entity.getHealth() + entity.getAbsorptionAmount();
        pending.put(entity.getId(), new Pending(entity, hp, crit, System.currentTimeMillis()));
        while (pending.size() > 8) {
            Iterator<Integer> it = pending.keySet().iterator();
            if (it.hasNext()) { it.next(); it.remove(); }
        }
    }

    static void clear() {
        pending.clear();
        pops.clear();
    }

    static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            clear();
            return;
        }
        long now = System.currentTimeMillis();
        long life = Math.max(400L, Modules.DAMAGE_POP.getInt("life", 950));
        pops.removeIf(p -> now - p.born > p.lifeMs);

        if (!Modules.DAMAGE_POP.enabled) {
            pending.clear();
            return;
        }

        Iterator<Map.Entry<Integer, Pending>> it = pending.entrySet().iterator();
        while (it.hasNext()) {
            Pending p = it.next().getValue();
            if (now - p.at > 750L || p.entity.level() != mc.level) {
                it.remove();
                continue;
            }
            Entity live = mc.level.getEntity(p.entity.getId());
            if (!(live instanceof LivingEntity target)) {
                it.remove();
                continue;
            }
            float cur = target.isDeadOrDying() ? 0f : target.getHealth() + target.getAbsorptionAmount();
            float dealt = p.hpBefore - cur;
            if (dealt > 0.05f) {
                spawn(target, dealt, p.crit, now, life);
                it.remove();
            }
        }
    }

    private static void spawn(LivingEntity target, float amount, boolean crit, long now, long life) {
        String text = format(amount);
        double spread = Math.max(0.25, target.getBbWidth() * 0.65);
        double jx = (RNG.nextDouble() - 0.5) * spread;
        double jz = (RNG.nextDouble() - 0.5) * spread;
        double jy = target.getBbHeight() * (0.72 + RNG.nextDouble() * 0.25);
        Vec3 pos = target.position().add(jx, jy, jz);
        Vec3 vel = new Vec3((RNG.nextDouble() - 0.5) * 0.7, crit ? 1.65 : 1.25, (RNG.nextDouble() - 0.5) * 0.7);
        pops.add(new Pop(pos, vel, text, crit, now, life, RNG.nextInt(10000)));
        while (pops.size() > 24) pops.removeFirst();
    }

    private static String format(float dmg) {
        if (Math.abs(dmg - Math.round(dmg)) < 0.08f) return "-" + Math.round(dmg);
        return String.format(Locale.ROOT, "-%.1f", dmg);
    }
}
