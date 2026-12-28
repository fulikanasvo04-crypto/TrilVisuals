package dev.tril.ui;

import dev.tril.modules.Modules;
import dev.tril.render.Canvas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * Real item icons for TargetHUD, using the same technique as ArmorHud: the game draws the items
 * on slot tiles in its GUI pass, and the overlay copies those tiles back on top of its own panel.
 */
public final class TargetItems {
    static final float WIDTH = 190, HEIGHT = 88;
    private static final float SLOT = 22, TOP = 59;
    private static final int TILE = 0xFF22242C;
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};

    /** True while the card is fully visible. */
    static boolean active;
    private static LivingEntity target;
    private static float x, y, k, sourceX, sourceY, sourceK;
    private static final boolean[] drawn = new boolean[SLOTS.length];
    private static boolean fresh;

    private static float slotX(int i) { return 10 + i * 27 + (i >= 4 ? 13 : 0); }

    static boolean needsSnapshot() { return fresh; }

    /** Called by card styles without item slots, so no more frame snapshots are requested. */
    static void idle() { fresh = false; }

    static void slots(Canvas c) {
        for (int i = 0; i < SLOTS.length; i++) c.rect(slotX(i), TOP, SLOT, SLOT, 5, TILE);
    }

    /** Called by the overlay after the card, in absolute overlay units. */
    static void stamp(Canvas c, LivingEntity entity, float cardX, float cardY, float scale, float show) {
        target = entity;
        x = cardX;
        y = cardY;
        k = scale;
        active = show > 0.95f;
        if (fresh && active)
            for (int i = 0; i < SLOTS.length; i++)
                if (drawn[i])
                    c.stamp(sourceX + slotX(i) * sourceK, sourceY + TOP * sourceK, SLOT * sourceK,
                            x + slotX(i) * k, y + TOP * k, SLOT * k, 5 * k);
        fresh = false;
    }

    public static void hudPass(GuiGraphicsExtractor graphics) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() == null) extract(graphics, mc);
    }

    public static void editorPass(GuiGraphicsExtractor graphics) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() instanceof ChatScreen || mc.gui.screen() instanceof ClickScreen) extract(graphics, mc);
    }

    private static void extract(GuiGraphicsExtractor graphics, Minecraft mc) {
        if (!active || !Modules.TARGET_HUD.enabled || !Overlay.healthy() || mc.player == null || target == null) return;
        float toGui = Overlay.scale() / mc.getWindow().getGuiScale();
        sourceX = x;
        sourceY = y;
        sourceK = k;
        var pose = graphics.pose();
        for (int i = 0; i < SLOTS.length; i++) {
            ItemStack stack = target.getItemBySlot(SLOTS[i]);
            drawn[i] = !stack.isEmpty();
            if (!drawn[i]) continue;
            pose.pushMatrix();
            pose.translate((x + slotX(i) * k) * toGui, (y + TOP * k) * toGui);
            pose.scale(SLOT * k * toGui / 20f, SLOT * k * toGui / 20f);
            graphics.fill(0, 0, 20, 20, TILE);
            graphics.item(stack, 2, 2);
            pose.popMatrix();
        }
        fresh = true;
    }
}
