package dev.tril.ui;

import dev.tril.config.Config;
import dev.tril.modules.Modules;
import dev.tril.render.Canvas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Armor and hands as real item icons. The NanoVG overlay is drawn after the game frame, so it would cover
 * anything the game draws. Therefore the game draws each item on an opaque slot tile during its GUI pass,
 * and the overlay copies that tile from the frame back on top of its own panel.
 */
public final class ArmorHud {
    private static final int COUNT = 6;
    private static final float SLOT = 24, GAP = 3, PAD = 6, WIDTH = PAD * 2 + COUNT * SLOT + (COUNT - 1) * GAP, HEIGHT = 46;
    private static final int TILE = 0xFF22242C;
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    // layout in overlay units, set by the overlay pass and used by the next GUI pass
    private static float x, y, k;
    // where the items really are in the current frame
    private static float sourceX, sourceY, sourceK;
    private static final boolean[] drawn = new boolean[COUNT];
    private static boolean fresh;

    /** GUI pass while playing (no screen open). */
    public static void hudPass(GuiGraphicsExtractor graphics) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() == null) extract(graphics, mc, false);
    }

    /** GUI pass on top of the HUD editors (chat and ClickGUI), so the screen background does not dim the items. */
    public static void editorPass(GuiGraphicsExtractor graphics) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() instanceof ChatScreen || mc.gui.screen() instanceof ClickScreen) extract(graphics, mc, true);
    }

    static boolean needsSnapshot() { return fresh; }

    private static ItemStack[] stacks(Minecraft mc, boolean preview) {
        ItemStack[] stacks = new ItemStack[COUNT];
        for (int i = 0; i < 4; i++) stacks[i] = mc.player.getItemBySlot(ARMOR[i]);
        stacks[4] = mc.player.getMainHandItem();
        stacks[5] = mc.player.getOffhandItem();
        if (!preview) return stacks;
        ItemStack[] sample = {new ItemStack(Items.DIAMOND_HELMET), new ItemStack(Items.DIAMOND_CHESTPLATE), new ItemStack(Items.DIAMOND_LEGGINGS),
                new ItemStack(Items.DIAMOND_BOOTS), new ItemStack(Items.ENDER_PEARL, 16), new ItemStack(Items.TOTEM_OF_UNDYING)};
        sample[1].setDamageValue(sample[1].getMaxDamage() / 2);
        sample[3].setDamageValue(sample[3].getMaxDamage() * 5 / 6);
        for (int i = 0; i < COUNT; i++) if (stacks[i].isEmpty()) stacks[i] = sample[i];
        return stacks;
    }

    private static void extract(GuiGraphicsExtractor graphics, Minecraft mc, boolean preview) {
        if (!Modules.ARMOR.enabled || !Overlay.healthy() || mc.player == null || k == 0) return;
        ItemStack[] stacks = stacks(mc, preview);
        float toGui = Overlay.scale() / mc.getWindow().getGuiScale(); // overlay units -> GUI units
        sourceX = x;
        sourceY = y;
        sourceK = k;
        var pose = graphics.pose();
        for (int i = 0; i < COUNT; i++) {
            drawn[i] = !stacks[i].isEmpty();
            if (!drawn[i]) continue;
            pose.pushMatrix();
            pose.translate((x + slotX(i) * k) * toGui, (y + PAD * k) * toGui);
            pose.scale(SLOT * k * toGui / 20f, SLOT * k * toGui / 20f); // tile is 20 units, item 16
            graphics.fill(0, 0, 20, 20, TILE);
            graphics.item(stacks[i], 2, 2);
            pose.popMatrix();
        }
        fresh = true;
    }

    private static float slotX(int i) { return PAD + i * (SLOT + GAP); }

    static void draw(Canvas c, Minecraft mc, float dt, boolean editable) {
        k = Modules.ARMOR.v() / 100f;
        float[] p = Hud.place(c, Modules.ARMOR.name, 8, c.height - 140, WIDTH * k, HEIGHT * k, dt, editable);
        x = p[0];
        y = p[1];

        c.push(x, y, k);
        c.panel(0, 0, WIDTH, HEIGHT);
        for (int i = 0; i < COUNT; i++) c.rect(slotX(i), PAD, SLOT, SLOT, 5, TILE);
        c.pop();

        ItemStack[] stacks = stacks(mc, editable);
        for (int i = 0; i < COUNT; i++) {
            float sx = x + slotX(i) * k, sy = y + PAD * k, size = SLOT * k;
            if (fresh && drawn[i])
                c.stamp(sourceX + slotX(i) * sourceK, sourceY + PAD * sourceK, SLOT * sourceK, sx, sy, size, 5 * k);
            ItemStack stack = stacks[i];
            if (stack.isEmpty()) continue;
            if (stack.isDamageableItem()) {
                float left = Math.clamp(1 - (float) stack.getDamageValue() / stack.getMaxDamage(), 0, 1);
                int color = wear(left);
                c.rect(sx + 2 * k, sy + size + k, size - 4 * k, 2.5f * k, k, Canvas.OUTLINE);
                c.rect(sx + 2 * k, sy + size + k, (size - 4 * k) * left, 2.5f * k, k, color);
                c.centered(Math.round(left * 100) + "%", sx + size / 2, sy + size + 9.5f * k, 8 * k, true, color);
            } else if (i >= 4 && stack.getMaxStackSize() > 1) {
                String count = Integer.toString(stack.getCount());
                float w = c.textWidth(count, 9 * k, true) + 5 * k;
                c.rect(sx + size - w + 2 * k, sy + size - 7 * k, w, 11 * k, 3 * k, Config.from());
                c.centered(count, sx + size - w / 2 + 2 * k, sy + size - 1.2f * k, 9 * k, true, 0xFFFFFFFF);
            }
        }
        fresh = false;
    }

    /** Green, then yellow, then red. */
    private static int wear(float left) {
        int red = left > 0.5f ? (int) (60 + 195 * (1 - left) * 2) : 255;
        int green = left > 0.5f ? 215 : (int) (60 + 155 * left * 2);
        return 0xFF000000 | red << 16 | green << 8 | 70;
    }
}
