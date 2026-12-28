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
 * Real item icons for TargetHUD card styles, using the same snapshot technique as ArmorHud.
 */
public final class TargetItems {
    static final float WIDTH = 190, HEIGHT = 88;
    private static final int TILE = 0xFF22242C;
    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND
    };

    static boolean active;
    private static LivingEntity target;
    private static float x, y, k, sourceX, sourceY, sourceK;
    private static float slotSize = 22, top = 59, startX = 10, gap = 5, radius = 5, handGap = 8;
    private static int tileColor = TILE;
    private static final boolean[] drawn = new boolean[SLOTS.length];
    private static boolean fresh;

    static void resetLayout() {
        layout(10, 59, 22, 5, 8, 5, TILE);
    }

    static void layout(float startXVal, float topVal, float slotVal, float gapVal, float handGapVal, float radiusVal, int tileArgb) {
        startX = startXVal;
        top = topVal;
        slotSize = slotVal;
        gap = gapVal;
        handGap = handGapVal;
        radius = radiusVal;
        tileColor = tileArgb;
    }

    private static float slotX(int i) {
        return startX + i * (slotSize + gap) + (i >= 4 ? handGap : 0);
    }

    static boolean needsSnapshot() { return fresh; }

    static void idle() { fresh = false; }

    static void slots(Canvas c) {
        for (int i = 0; i < SLOTS.length; i++) {
            c.rect(slotX(i), top, slotSize, slotSize, radius, tileColor);
        }
    }

    /** Draws rounded backing tiles only for slots that actually hold an item (used by Compact Card). */
    static void slotsPresent(Canvas c, LivingEntity entity) {
        if (entity == null) return;
        for (int i = 0; i < SLOTS.length; i++) {
            if (!entity.getItemBySlot(SLOTS[i]).isEmpty()) {
                c.rect(slotX(i), top, slotSize, slotSize, radius, tileColor);
                c.roundedOutline(slotX(i), top, slotSize, slotSize, radius, 0.75f, 0x26FFFFFF);
            }
        }
    }

    static void stamp(Canvas c, LivingEntity entity, float cardX, float cardY, float scale, float show) {
        target = entity;
        x = cardX;
        y = cardY;
        k = scale;
        active = show > 0.95f;
        if (fresh && active) {
            for (int i = 0; i < SLOTS.length; i++) {
                if (drawn[i]) {
                    c.stamp(sourceX + slotX(i) * sourceK, sourceY + top * sourceK, slotSize * sourceK,
                            x + slotX(i) * k, y + top * k, slotSize * k, radius * k);
                }
            }
        }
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
            pose.translate((x + slotX(i) * k) * toGui, (y + top * k) * toGui);
            pose.scale(slotSize * k * toGui / 20f, slotSize * k * toGui / 20f);
            graphics.fill(0, 0, 20, 20, tileColor);
            graphics.item(stack, 2, 2);
            pose.popMatrix();
        }
        fresh = true;
    }
}
