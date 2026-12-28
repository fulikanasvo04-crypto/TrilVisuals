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
    public record Pop(Vec3 pos, long born, boolean self, long seed, int entityId) {}

    public static final ArrayDeque<Pop> pops = new ArrayDeque<>();
    private static final Random RNG = new Random();
    private static long selfPopAt;

    private TotemFx() {}

    public static void onTotemPop(Entity entity) {
        if (!Modules.TOTEM_EFFECTS.enabled || entity == null) return;
        boolean self = entity == Minecraft.getInstance().player;
        long now = System.currentTimeMillis();
        pops.add(new Pop(entity.position().add(0, entity.getBbHeight() * 0.55, 0), now, self, RNG.nextLong(), entity.getId()));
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
        float age = (System.currentTimeMillis() - selfPopAt) / 1250f;
        if (age >= 1f) return;

        float strength = Modules.TOTEM_EFFECTS.getFloat("screenGlow", 65f) / 100f;
        if (strength <= 0.01f) return;

        float attack = Math.min(1f, age / 0.09f);
        float decay = (float) Math.pow(1f - age, 1.75);
        float env = attack * decay * strength;
        int col1 = color(0f);
        int col2 = color(1f);
        int colNow = color(age);
        float w = c.width, h = c.height;

        // Soft peripheral vignette pulse (keeps center crystal-clear for PvP)
        c.vignette(VisualFx.fade(colNow, 0.44f * env));

        // 4 smooth directional edge bloom gradients sweeping around the screen border
        float bandH = Math.max(46f, h * (0.14f + 0.08f * (1f - age)));
        float bandW = Math.max(46f, w * (0.11f + 0.07f * (1f - age)));
        int eTop = VisualFx.fade(col1, 0.34f * env);
        int eBot = VisualFx.fade(col2, 0.36f * env);
        int eSide = VisualFx.fade(colNow, 0.28f * env);
        int clear = colNow & 0x00FFFFFF;

        c.additive(true);
        // Top edge
        c.gradQuad(eTop, clear, 0, 0, w, 0, w, bandH, 0, bandH);
        // Bottom edge
        c.gradQuad(eBot, clear, 0, h, w, h, w, h - bandH, 0, h - bandH);
        // Left edge
        c.gradQuad(eSide, clear, 0, 0, 0, h, bandW, h, bandW, 0);
        // Right edge
        c.gradQuad(eSide, clear, w, 0, w, h, w - bandW, h, w - bandW, 0);

        // Soft corner optical blooms
        float cornerR = Math.min(w, h) * 0.42f;
        c.glow(0, 0, cornerR, VisualFx.fade(col1, 0.24f * env));
        c.glow(w, 0, cornerR, VisualFx.fade(col2, 0.24f * env));
        c.glow(0, h, cornerR, VisualFx.fade(col2, 0.24f * env));
        c.glow(w, h, cornerR, VisualFx.fade(col1, 0.24f * env));

        // Minimalist center emblem halo (compact & quick fade so it never distracts)
        float cx = w * 0.5f, cy = h * 0.44f;
        float popEase = VisualFx.easeOutBack(Math.min(1f, age * 3.0f));
        float ringR = 20f + VisualFx.easeOutCubic(age) * 86f;
        float iconFade = Math.min(1f, age * 8f) * (float) Math.pow(1f - age, 2.0) * strength;
        c.glow(cx, cy, 44f * popEase, VisualFx.fade(colNow, 0.38f * iconFade));
        c.ring(cx, cy, ringR, Math.max(0.8f, 2.6f * decay), VisualFx.fade(colNow, 0.65f * iconFade));
        c.ring(cx, cy, ringR * 0.72f, Math.max(0.6f, 1.4f * decay), VisualFx.fade(0xFFFFFFFF, 0.45f * iconFade));
        c.additive(false);

        if (iconFade > 0.02f) {
            c.alpha(Math.clamp(iconFade, 0f, 1f));
            c.totemIcon(cx, cy, 30f * Math.max(0.45f, popEase), col1, col2);
            c.alpha(1f);
        }
    }
}
