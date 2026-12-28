package dev.tril.game;

import dev.tril.config.Config;
import dev.tril.modules.Modules;
import dev.tril.render.Canvas;
import dev.tril.render.VisualFx;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Random;

/** Tracks totem pop events and draws the sleek screen-space pulse. */
public final class TotemFx {
    public record Pop(Vec3 pos, long born, boolean self, long seed) {}

    public static final ArrayDeque<Pop> pops = new ArrayDeque<>();
    private static final Random RNG = new Random();
    private static long selfPopAt;

    private TotemFx() {}

    public static void onTotemPop(Entity entity) {
        if (!Modules.TOTEM_EFFECTS.enabled || entity == null) return;
        boolean self = entity == Minecraft.getInstance().player;
        long now = System.currentTimeMillis();
        pops.add(new Pop(entity.position().add(0, entity.getBbHeight() * 0.55, 0), now, self, RNG.nextLong()));
        while (pops.size() > 6) pops.poll();
        if (self) selfPopAt = now;
    }

    public static void tick() {
        long now = System.currentTimeMillis();
        pops.removeIf(p -> now - p.born > 1700);
    }

    public static void clear() { pops.clear(); selfPopAt = 0; }

    public static int color(float t) {
        var m = Modules.TOTEM_EFFECTS;
        return switch (m.getInt("color", 0)) {
            case 1 -> VisualFx.lerp(0xFFFFD84A, 0xFF34F5B2, t);
            case 2 -> 0xFF000000 | (m.getInt("r", 255) << 16) | (m.getInt("g", 100) << 8) | m.getInt("b", 40);
            default -> VisualFx.lerp(Config.from(), Config.to(), t);
        };
    }

    public static void drawScreen(Canvas c) {
        if (!Modules.TOTEM_EFFECTS.enabled || selfPopAt == 0) return;
        float age = (System.currentTimeMillis() - selfPopAt) / 1100f;
        if (age >= 1f) return;

        float strength = Modules.TOTEM_EFFECTS.getFloat("screenGlow", 65f) / 100f;
        if (strength <= 0.01f) return;

        float fade = (float) Math.pow(1f - age, 1.8);
        int col = color(age);
        c.vignette(VisualFx.fade(col, 0.58f * strength * fade));

        float cx = c.width * 0.5f, cy = c.height * 0.44f;
        float scale = 0.65f + (float) (1.0 - Math.pow(1.0 - Math.min(1f, age * 2.2f), 3)) * 0.55f;
        c.additive(true);
        c.glow(cx, cy, 48 * scale, VisualFx.fade(col, 0.45f * strength * fade));
        c.ring(cx, cy, 24 + age * 72, Math.max(0.8f, 2.8f * fade), VisualFx.fade(col, 0.7f * fade));
        c.additive(false);

        c.alpha(fade * strength);
        c.totemIcon(cx, cy, 34 * scale, color(0f), color(1f));
        c.alpha(1);
    }
}
