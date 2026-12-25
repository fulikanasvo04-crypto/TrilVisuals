package dev.tril.ui;

import dev.tril.config.Config;
import dev.tril.game.Game;
import dev.tril.modules.Module;
import dev.tril.modules.Modules;
import dev.tril.render.Canvas;
import dev.tril.render.Spring;
import com.mojang.blaze3d.opengl.GlTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Hud {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final Map<String, Spring[]> springs = new HashMap<>();
    private static final Spring[] keys = {new Spring(0), new Spring(0), new Spring(0), new Spring(0)};
    private static final ArrayDeque<Long> leftClicks = new ArrayDeque<>(), rightClicks = new ArrayDeque<>();
    private static String dragging;
    private static float grabX, grabY;
    private static final Spring health = new Spring(1), targetShow = new Spring(0);
    private static LivingEntity shownTarget;
    private static final Map<Integer, Integer> faces = new HashMap<>();
    private static final ArrayDeque<Toast> toasts = new ArrayDeque<>();
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private record Toast(String text, long until, Spring slide) {}

    private interface Body { void draw(); }

    public static void notify(String text) {
        toasts.add(new Toast(text, System.currentTimeMillis() + 2500, new Spring(0)));
        while (toasts.size() > 4) toasts.poll();
    }

    static void draw(Canvas c, Minecraft mc, float dt, boolean editable, boolean inGame) {
        if (!Input.left || !editable) dragging = null;
        if (inGame && Input.leftClick) leftClicks.add(System.nanoTime());
        if (inGame && Input.rightClick) rightClicks.add(System.nanoTime());

        if (Modules.LOW_HP.enabled && mc.player.getHealth() <= Modules.LOW_HP.value) {
            float pulse = 0.6f + 0.4f * (float) Math.sin(System.nanoTime() / 2.0e8);
            c.vignette((int) (150 * pulse) << 24 | 0xC01818);
        }
        if (inGame) WorldFx.overlay(c, mc, dt);
        if (Modules.WATERMARK.enabled) watermark(c, mc, dt, editable);
        if (Modules.KEYCAPS.enabled) widget(c, Modules.KEYCAPS, c.width - 110, c.height - 110, 102, 100, dt, editable, () -> keycaps(c, mc, dt));
        if (Modules.TARGET_HUD.enabled) target(c, mc, dt, editable);
        if (Modules.NEARBY.enabled) nearby(c, mc, dt, editable);
        if (Modules.POTIONS.enabled) potions(c, mc, dt, editable);
        if (Modules.COOLDOWNS.enabled) cooldowns(c, mc, dt, editable);
        if (Modules.BINDS.enabled) binds(c, mc, dt, editable);
        if (Modules.ARMOR.enabled) armor(c, mc, dt, editable);
        if (Modules.INFO.enabled) info(c, mc, dt, editable);
        if (Modules.NOTIFY.enabled) toasts(c, dt, editable);
    }

    /** Places a draggable, scalable widget; body draws in local coordinates. */
    private static void widget(Canvas c, Module m, float dx, float dy, float w, float h, float dt, boolean editable, Body body) {
        float k = m.value / 100f;
        float[] p = place(c, m.name, dx, dy, w * k, h * k, dt, editable);
        c.push(p[0], p[1], k);
        body.draw();
        c.pop();
    }

    /** Card with a header and one line per row. */
    private static void card(Canvas c, String icon, String title, float w, List<String> rows, String empty) {
        float h = 34 + Math.max(1, rows.size()) * 15;
        c.panel(0, 0, w, h);
        c.icon(icon, 10, 8, 12, Config.to());
        c.text(title, 28, 14.5f, 11.5f, true, Canvas.TEXT);
        c.rect(10, 26, w - 20, 1, 0, Canvas.OUTLINE);
        if (rows.isEmpty()) c.text(empty, 10, 39, 10, false, Canvas.MUTED);
        for (int i = 0; i < rows.size(); i++) {
            String[] parts = rows.get(i).split("\t");
            c.text(parts[0], 10, 39 + i * 15, 10, false, Canvas.TEXT);
            c.text(parts[1], w - 10 - c.textWidth(parts[1], 10, true), 39 + i * 15, 10, true, Config.to());
        }
    }

    private static void nearby(Canvas c, Minecraft mc, float dt, boolean editable) {
        // Only players in line of sight: the list never reveals anyone behind walls.
        List<Player> players = new ArrayList<>(mc.level.players());
        players.removeIf(p -> p == mc.player || p.isInvisible() || !mc.player.hasLineOfSight(p));
        players.sort(Comparator.comparingDouble(mc.player::distanceTo));
        List<String> rows = players.stream().limit(6).map(p -> {
            String name = p.getName().getString();
            return (Modules.FRIENDS.enabled && Config.data.friends.contains(name) ? "★ " : "") + name + "\t" + (int) mc.player.distanceTo(p) + "m";
        }).toList();
        widget(c, Modules.NEARBY, c.width - 160, 8, 152, 34 + Math.max(1, rows.size()) * 15, dt, editable, () -> {
            card(c, "people", Text.t("Рядом", "Nearby"), 152, rows, Text.t("Никого нет", "Nobody"));
            c.text(Integer.toString(players.size()), 138, 14.5f, 11, true, Config.to());
        });
    }

    private static void potions(Canvas c, Minecraft mc, float dt, boolean editable) {
        List<String> rows = new ArrayList<>();
        for (MobEffectInstance e : mc.player.getActiveEffects()) {
            if (rows.size() == 6) break;
            int sec = e.getDuration() / 20;
            String time = e.isInfiniteDuration() ? "∞" : String.format("%d:%02d", sec / 60, sec % 60);
            String level = e.getAmplifier() > 0 ? " " + (e.getAmplifier() + 1) : "";
            rows.add(e.getEffect().value().getDisplayName().getString() + level + "\t" + time);
        }
        widget(c, Modules.POTIONS, c.width - 160, 78, 152, 34 + Math.max(1, rows.size()) * 15, dt, editable,
                () -> card(c, "flask", Text.t("Эффекты", "Effects"), 152, rows, Text.t("Нет эффектов", "No effects")));
    }

    private static void cooldowns(Canvas c, Minecraft mc, float dt, boolean editable) {
        Map<String, Float> active = new java.util.LinkedHashMap<>();
        var inventory = mc.player.getInventory();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        for (int i = 0; i < inventory.getContainerSize() && active.size() < 5; i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty()) continue;
            float left = mc.player.getCooldowns().getCooldownPercent(stack, partial);
            if (left > 0) active.put(stack.getHoverName().getString(), left);
        }
        float h = 34 + Math.max(1, active.size()) * 20;
        widget(c, Modules.COOLDOWNS, c.width - 160, 160, 152, h, dt, editable, () -> {
            c.panel(0, 0, 152, h);
            c.icon("timer", 10, 8, 12, Config.to());
            c.text(Text.t("Кулдауны", "Cooldowns"), 28, 14.5f, 11.5f, true, Canvas.TEXT);
            if (active.isEmpty()) c.text(Text.t("Всё готово", "All ready"), 10, 40, 10, false, Canvas.MUTED);
            float y = 32;
            for (var e : active.entrySet()) {
                c.text(e.getKey(), 10, y + 6, 9.5f, false, Canvas.TEXT);
                c.rect(10, y + 13, 132, 3, 1.5f, Canvas.OUTLINE);
                c.gradient(10, y + 13, Math.max(3, 132 * e.getValue()), 3, 1.5f, Config.from(), Config.to());
                y += 20;
            }
        });
    }

    private static int face(Canvas c, Minecraft mc, LivingEntity entity) {
        if (!(entity instanceof AbstractClientPlayer player)) return 0;
        Identifier id = player.getSkin().body().texturePath();
        if (mc.getTextureManager().getTexture(id).getTexture() instanceof GlTexture texture) {
            int glId = texture.glId();
            Integer image = faces.get(glId);
            if (image == null) faces.put(glId, image = c.wrapTexture(glId, 64, 64));
            return image;
        }
        return 0;
    }

    private static void target(Canvas c, Minecraft mc, float dt, boolean editable) {
        LivingEntity found = Game.target(mc);
        if (found == null && editable) found = mc.player; // preview while arranging the HUD
        targetShow.target = found != null ? 1 : 0;
        float show = targetShow.update(dt, 16);
        if (found != null) shownTarget = found;
        if (shownTarget == null || show < 0.02f) return;
        LivingEntity t = shownTarget;
        health.target = Math.clamp(t.getHealth() / t.getMaxHealth(), 0, 1);
        float hp = health.update(dt, 10);
        widget(c, Modules.TARGET_HUD, c.width / 2 + 24, c.height / 2 + 20, 180, 62, dt, editable, () -> {
            c.alpha(show);
            c.panel(0, 0, 180, 62);
            c.gradient(8, 8, 46, 46, 8, Config.from(), Config.to());
            int image = face(c, mc, t);
            String name = t.getName().getString();
            if (image != 0) c.face(image, 10, 10, 42);
            else c.centered(name.substring(0, Math.min(1, name.length())), 31, 32, 20, true, 0xFFFFFFFF);
            String value = String.format("%.1f", t.getHealth());
            float vw = c.textWidth(value, 12, true);
            String cut = name;
            while (!cut.isEmpty() && c.textWidth(cut, 11.5f, true) > 104 - vw) cut = cut.substring(0, cut.length() - 1);
            c.text(cut, 62, 16, 11.5f, true, Canvas.TEXT);
            c.text(value, 170 - vw, 16, 12, true, Config.to());
            c.rect(62, 27, 108, 6, 3, Canvas.OUTLINE);
            c.gradient(62, 27, Math.max(6, 108 * hp), 6, 3, Config.from(), Config.to());
            if (t.getAbsorptionAmount() > 0) c.rect(62, 27, Math.min(108, 108 * t.getAbsorptionAmount() / t.getMaxHealth()), 2, 1, 0xFFFFE066);
            float x = 62;
            for (EquipmentSlot slot : ARMOR) {
                if (t.getItemBySlot(slot).isEmpty()) continue;
                c.icon("shield", x, 41, 11, Config.to());
                x += 14;
            }
            if (!t.getMainHandItem().isEmpty()) { c.icon("tool", x, 41, 11, Canvas.TEXT); x += 14; }
            if (x == 62) c.text(Text.t("Без снаряжения", "No equipment"), 62, 47, 9.5f, false, Canvas.MUTED);
            if (t.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) c.icon("bolt", 157, 41, 11, 0xFF5EE08A);
            c.alpha(1);
        });
    }

    private static void binds(Canvas c, Minecraft mc, float dt, boolean editable) {
        String[] icons = {"trap", "pearl", "rocket"}, keys = {"Z", "X", "V"};
        widget(c, Modules.BINDS, c.width / 2 - 58, c.height / 2 + 100, 116, 36, dt, editable, () -> {
            for (int i = 0; i < 3; i++) {
                float x = i * 40;
                int count = Game.count(mc, Game.BIND_ITEMS[i]);
                c.panel(x, 0, 36, 36);
                c.icon(icons[i], x + 10, 9, 16, count > 0 ? Config.to() : Canvas.MUTED);
                if (count > 0) c.text(Integer.toString(count), x + 5, 9, 8.5f, true, Canvas.TEXT);
                c.rect(x + 23, 23, 12, 12, 3, Canvas.OUTLINE);
                c.centered(keys[i], x + 29, 29.5f, 8.5f, true, Canvas.TEXT);
            }
        });
    }

    private static void armor(Canvas c, Minecraft mc, float dt, boolean editable) {
        List<String> rows = new ArrayList<>();
        List<ItemStack> stacks = new ArrayList<>();
        for (EquipmentSlot slot : ARMOR) stacks.add(mc.player.getItemBySlot(slot));
        stacks.add(mc.player.getMainHandItem());
        stacks.add(mc.player.getOffhandItem());
        for (ItemStack s : stacks) {
            if (s.isEmpty()) continue;
            String state = s.isDamageableItem() ? (100 * (s.getMaxDamage() - s.getDamageValue()) / s.getMaxDamage()) + "%" : "x" + s.getCount();
            String name = s.getHoverName().getString();
            rows.add((name.length() > 20 ? name.substring(0, 19) + "…" : name) + "\t" + state);
        }
        widget(c, Modules.ARMOR, 8, c.height - 140, 162, 34 + Math.max(1, rows.size()) * 15, dt, editable,
                () -> card(c, "shield", Text.t("Броня", "Armor"), 162, rows, Text.t("Пусто", "Empty")));
    }

    private static void info(Canvas c, Minecraft mc, float dt, boolean editable) {
        var p = mc.player;
        double speed = Math.hypot(p.getX() - p.xo, p.getZ() - p.zo) * 20;
        String[] sides = {"+Z", "-X", "-Z", "+X"};
        String text = String.format("XYZ %d %d %d  |  %s  |  %.1f b/s", (int) Math.floor(p.getX()), (int) Math.floor(p.getY()),
                (int) Math.floor(p.getZ()), sides[Math.floorMod(Math.round(p.getYRot() / 90f), 4)], speed);
        float w = c.textWidth(text, 10.5f, false) + 34;
        widget(c, Modules.INFO, 8, c.height - 30, w, 24, dt, editable, () -> {
            c.panel(0, 0, w, 24);
            c.icon("globe", 9, 6.5f, 11, Config.to());
            c.text(text, 26, 12.5f, 10.5f, false, Canvas.TEXT);
        });
    }

    private static void toasts(Canvas c, float dt, boolean editable) {
        long now = System.currentTimeMillis();
        toasts.removeIf(t -> t.until < now - 300);
        if (toasts.isEmpty() && !editable) return;
        widget(c, Modules.NOTIFY, c.width - 190, c.height - 230, 182, 112, dt, editable, () -> {
            float y = 84;
            for (Toast t : toasts) {
                t.slide.target = t.until > now ? 1 : 0;
                float a = t.slide.update(dt, 14);
                c.alpha(a);
                c.panel((1 - a) * 40, y, 182, 26);
                c.icon("bolt", (1 - a) * 40 + 9, y + 7, 12, Config.to());
                c.text(t.text, (1 - a) * 40 + 28, y + 13.5f, 10, false, Canvas.TEXT);
                y -= 28;
            }
            c.alpha(1);
        });
    }

    /** Returns the animated on-screen position and handles dragging. */
    private static float[] place(Canvas c, String id, float dx, float dy, float w, float h, float dt, boolean editable) {
        float[] p = Config.data.positions.computeIfAbsent(id, k -> new float[]{dx, dy});
        if (editable && Input.leftClick && dragging == null && Input.over(p[0], p[1], w, h)) {
            dragging = id;
            grabX = Input.x - p[0];
            grabY = Input.y - p[1];
        }
        if (id.equals(dragging)) {
            p[0] = Input.x - grabX;
            p[1] = Input.y - grabY;
        }
        p[0] = Math.clamp(p[0], 0, Math.max(0, c.width - w));
        p[1] = Math.clamp(p[1], 0, Math.max(0, c.height - h));
        Spring[] s = springs.computeIfAbsent(id, k -> new Spring[]{new Spring(p[0]), new Spring(p[1])});
        s[0].target = p[0];
        s[1].target = p[1];
        return new float[]{s[0].update(dt, 22), s[1].update(dt, 22)};
    }

    private static void watermark(Canvas c, Minecraft mc, float dt, boolean editable) {
        var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
        String[] parts = {"TRIL", mc.getUser().getName(), mc.getFps() + " FPS",
                (info == null ? 0 : info.getLatency()) + " ms", LocalTime.now().format(TIME)};
        float w = 8;
        for (String s : parts) w += c.textWidth(s, 11, true) + 27;
        float k = Modules.WATERMARK.value / 100f;
        float[] at = place(c, "WaterMark", 8, 8, w * k, 28 * k, dt, editable);
        c.push(at[0], at[1], k);
        float[] p = {0, 0};
        c.panel(p[0], p[1], w, 28);
        float x = p[0] + 10;
        for (int i = 0; i < parts.length; i++) {
            if (i == 0) c.poly(Config.from(), Config.to(), x, p[1] + 19, x + 4.5f, p[1] + 9, x + 9, p[1] + 19);
            else c.icon(new String[]{"user", "bolt", "globe", "clock"}[i - 1], x, p[1] + 9, 10, Config.to());
            c.text(parts[i], x + 13, p[1] + 14.5f, 11, true, i == 0 ? Config.to() : Canvas.TEXT);
            x += c.textWidth(parts[i], 11, true) + 27;
            if (i < parts.length - 1) c.rect(x - 8, p[1] + 7, 1, 14, 0, Canvas.OUTLINE);
        }
        c.pop();
    }

    private static void keycaps(Canvas c, Minecraft mc, float dt) {
        float[] p = {0, 0};
        int[] codes = {GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_D};
        String[] labels = {"W", "A", "S", "D"};
        float[][] at = {{35, 0}, {0, 35}, {35, 35}, {70, 35}};
        for (int i = 0; i < 4; i++) {
            boolean down = mc.gui.screen() == null && GLFW.glfwGetKey(mc.getWindow().handle(), codes[i]) == GLFW.GLFW_PRESS;
            key(c, p[0] + at[i][0], p[1] + at[i][1], 32, labels[i], keys[i], down, dt, 12);
        }
        long cutoff = System.nanoTime() - 1_000_000_000L;
        leftClicks.removeIf(t -> t < cutoff);
        rightClicks.removeIf(t -> t < cutoff);
        for (int i = 0; i < 2; i++) {
            float x = p[0] + i * 52.5f;
            c.panel(x, p[1] + 72, 49.5f, 28);
            boolean down = mc.gui.screen() == null && (i == 0 ? Input.left : Input.right);
            if (down) c.gradient(x, p[1] + 72, 49.5f, 28, 11, Config.from(), Config.to());
            c.centered((i == 0 ? leftClicks : rightClicks).size() + " cps", x + 24.75f, p[1] + 86.5f, 10, true, Canvas.TEXT);
        }
    }

    private static void key(Canvas c, float x, float y, float size, String label, Spring s, boolean down, float dt, float font) {
        s.target = down ? 1 : 0;
        c.panel(x, y, size, size);
        c.alpha(s.update(dt, 30));
        c.gradient(x, y, size, size, 11, Config.from(), Config.to());
        c.alpha(1);
        c.centered(label, x + size / 2, y + size / 2 + 0.5f, font, true, Canvas.TEXT);
    }
}
