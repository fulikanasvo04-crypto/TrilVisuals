package dev.tril.ui;

import dev.tril.config.Config;
import dev.tril.modules.Modules;
import dev.tril.render.Canvas;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Modern 2D cooldown indicator (seconds + circular/linear progress) over hotbar slots. */
public final class CooldownHud {
    private static final class Track {
        float lastPct;
        long lastTime;
        float totalSec;
    }

    private static final Map<Identifier, Track> tracks = new HashMap<>();

    private CooldownHud() {}

    static void drawHotbar(Canvas c, Minecraft mc) {
        if (mc.player == null) return;
        var m = Modules.COOLDOWN_TIMER;
        int style = m.getInt("style", 2);
        float fontSize = m.getFloat("fontSize", 7.8f);
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        float g = (float) mc.getWindow().getGuiScale() / Overlay.scale();

        float startX = c.width * 0.5f - 90f * g;
        float slotY = c.height - 20f * g;
        float slotS = 16f * g;
        float step = 20f * g;

        long now = System.currentTimeMillis();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (stack.isEmpty()) continue;
            float pct = mc.player.getCooldowns().getCooldownPercent(stack, partial);
            Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (pct <= 0.001f) {
                tracks.remove(id);
                continue;
            }
            float sec = estimateSeconds(id, pct, now);
            drawSlotOverlay(c, startX + i * step + 2f * g, slotY, slotS, pct, sec, style, fontSize);
        }
    }

    public static void drawSlotOverlay(Canvas c, float x, float y, float size, float pct, float sec, int style, float fontSize) {
        int col = pickColor(pct);
        float r = Math.max(2.6f, size * 0.22f);
        c.rect(x, y, size, size, r, 0xBC0A0D16);
        c.roundedOutline(x, y, size, size, r, 0.85f, (0x55 << 24) | (col & 0xFFFFFF));

        float cx = x + size * 0.5f;
        float cy = y + size * 0.5f;

        if (style == 0 || style == 2) {
            float rad = size * 0.35f;
            float start = (float) (-Math.PI * 0.5);
            float end = start + (float) (Math.PI * 2.0 * pct);
            float stroke = Math.max(1.3f, size * 0.082f);
            c.ring(cx, cy, rad, Math.max(1.1f, size * 0.07f), 0x2CFFFFFF);
            c.arc(cx, cy, rad, start, end, stroke * 1.9f, (0x38 << 24) | (col & 0xFFFFFF));
            c.arc(cx, cy, rad, start, end, stroke, col);
            // Tiny luminous head dot at active progress tip
            float hx = cx + (float) Math.cos(end) * rad;
            float hy = cy + (float) Math.sin(end) * rad;
            c.glow(hx, hy, stroke * 2.0f, (0xAA << 24) | (col & 0xFFFFFF));
        }
        if (style == 1 || style == 2) {
            float bw = size - 2.6f;
            float bh = Math.max(2.0f, size * 0.10f);
            float bx = x + 1.3f;
            float by = y + size - bh - 1.3f;
            float fillW = Math.max(bh, bw * pct);
            c.rect(bx, by, bw, bh, bh * 0.5f, 0x2EFFFFFF);
            c.rect(bx, by, fillW, bh, bh * 0.5f, col);
            c.glow(bx + fillW, by + bh * 0.5f, bh * 1.8f, (0x66 << 24) | (col & 0xFFFFFF));
        }

        if (sec > 0.05f) {
            String txt = sec >= 10f ? String.format(Locale.ROOT, "%.0f", sec) : String.format(Locale.ROOT, "%.1f", sec);
            float ty = cy + (style == 1 ? -1.1f : 0.1f);
            c.glowText(txt, cx - c.textWidth(txt, fontSize, true) * 0.5f, ty,
                    fontSize, true, 0xFFFFFFFF, (0xB0 << 24) | (col & 0xFFFFFF), 3.4f);
        }
    }

    private static float estimateSeconds(Identifier id, float pct, long now) {
        Track t = tracks.computeIfAbsent(id, k -> new Track());
        if (t.lastTime == 0 || pct > t.lastPct + 0.05f) {
            t.lastPct = pct;
            t.lastTime = now;
            t.totalSec = 0;
            return 0;
        }
        float dt = (now - t.lastTime) / 1000f;
        float dp = t.lastPct - pct;
        if (dt >= 0.04f && dp > 0.002f) {
            float est = dt / dp;
            t.totalSec = t.totalSec <= 0 ? est : (t.totalSec * 0.78f + est * 0.22f);
            t.lastPct = pct;
            t.lastTime = now;
        }
        return t.totalSec > 0 ? pct * t.totalSec : 0;
    }

    private static int pickColor(float pct) {
        var m = Modules.COOLDOWN_TIMER;
        return switch (m.getInt("color", 0)) {
            case 1 -> 0xFFFFFFFF;
            case 2 -> pct > 0.5f ? 0xFFFF5E6C : (pct > 0.2f ? 0xFFFFC845 : 0xFF34D399);
            case 3 -> 0xFF000000 | (m.getInt("r", 255) << 16) | (m.getInt("g", 100) << 8) | m.getInt("b", 40);
            default -> Config.accent();
        };
    }
}
