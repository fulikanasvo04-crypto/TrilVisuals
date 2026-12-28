package dev.tril.game;

import dev.tril.modules.Modules;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Random;

/** Tracks end crystal explosion bursts for WorldFx. */
public final class CrystalFx {
    public record Burst(Vec3 pos, long born, float radius, long seed) {}

    public static final ArrayDeque<Burst> bursts = new ArrayDeque<>();
    private static final Random RNG = new Random();

    private CrystalFx() {}

    public static void onExplosion(double x, double y, double z, float radius) {
        if (!Modules.CRYSTAL_EFFECT.enabled) return;
        bursts.add(new Burst(new Vec3(x, y, z), System.currentTimeMillis(), Math.max(2f, radius), RNG.nextLong()));
        while (bursts.size() > 8) bursts.poll();
    }

    public static void tick() {
        long life = (long) Modules.CRYSTAL_EFFECT.getFloat("duration", 950f);
        long now = System.currentTimeMillis();
        bursts.removeIf(b -> now - b.born > life + 120);
    }

    public static void clear() { bursts.clear(); }
}
