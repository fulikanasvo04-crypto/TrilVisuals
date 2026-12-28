package dev.tril.ui;

import dev.tril.config.Config;
import dev.tril.game.Fullbright;
import dev.tril.game.Game;
import dev.tril.game.NameProtect;
import dev.tril.modules.Module;
import dev.tril.modules.Modules;
import dev.tril.render.Canvas;
import dev.tril.render.Spring;
import com.mojang.blaze3d.opengl.GlTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.packs.PackResources;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class Hud {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final Map<String, Spring[]> springs = new HashMap<>();
    private static final Spring[] keys = {new Spring(0), new Spring(0), new Spring(0), new Spring(0)};
    private static final ArrayDeque<Long> leftClicks = new ArrayDeque<>(), rightClicks = new ArrayDeque<>();
    private static String dragging;
    private static float grabX, grabY;
    private static final Spring health = new Spring(1), healthTrail = new Spring(1), targetShow = new Spring(0), totemBounce = new Spring(1);
    private static int lastTotemCount = -1;
    private static LivingEntity shownTarget;
    private static final Map<Integer, Integer> faces = new HashMap<>();
    private static final ArrayDeque<Toast> toasts = new ArrayDeque<>();
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final List<Player> nearbyBuf = new ArrayList<>();
    private static final List<String> nearbyRows = new ArrayList<>();
    private static final List<Effect> potionRows = new ArrayList<>();
    private static final List<String> wmIcons = new ArrayList<>();
    private static final List<String> wmValues = new ArrayList<>();
    private static final float[] placeOut = new float[2];
    private static final String[] KEY_LABELS = {"W", "A", "S", "D"};
    private static final int[] KEY_CODES = {GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_D};
    private static final float[][] KEY_AT = {{35, 0}, {0, 35}, {35, 35}, {70, 35}};
    private static final String[] BIND_ICONS = {"trap", "pearl", "rocket"};
    private static final String[] BIND_KEYS = {"Z", "X", "V"};
    private static final String[] SIDES = {"+Z", "-X", "-Z", "+X"};
    private static final float[] ZERO_POS = {0, 0};
    private static long lastPackCheckMs;
    private static int cachedMinute = -1;
    private static String cachedTimeStr = "00:00";
    private static int infoLastX = Integer.MIN_VALUE, infoLastY, infoLastZ, infoLastDir, infoLastSpd10;
    private static String cachedInfoStr = "";

    private record Toast(String text, long until, Spring slide) {}

    private interface Body { void draw(); }

    /** True when at least one active HUD widget uses the shared Gaussian blur texture. */
    static boolean needsBlur(boolean editable) {
        if (Modules.WATERMARK.enabled || Modules.KEYCAPS.enabled || Modules.NEARBY.enabled
                || Modules.POTIONS.enabled || Modules.COOLDOWNS.enabled || Modules.BINDS.enabled
                || Modules.ARMOR.enabled || Modules.INFO.enabled || Modules.TOTEM_BAR.enabled) return true;
        if (Modules.TARGET_HUD.enabled && (shownTarget != null || editable)) return true;
        if (Modules.NOTIFY.enabled && (!toasts.isEmpty() || editable)) return true;
        return Modules.SESSION_STATS.enabled && Modules.SESSION_STATS.getBool("hud", true);
    }

    public static void notify(String text) {
        toasts.add(new Toast(text, System.currentTimeMillis() + 2500, new Spring(0)));
        while (toasts.size() > 4) toasts.poll();
    }

    static void draw(Canvas c, Minecraft mc, float dt, boolean editable, boolean inGame) {
        if (!Input.left || !editable) dragging = null;
        TargetItems.active = false;
        if (inGame && Input.leftClick) leftClicks.add(System.nanoTime());
        if (inGame && Input.rightClick) rightClicks.add(System.nanoTime());

        ScreenUtils.drawBack(c, mc, dt, inGame);
        if (Modules.LOW_HP.enabled && mc.player.getHealth() <= Modules.LOW_HP.v()) {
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
        if (Modules.ARMOR.enabled) ArmorHud.draw(c, mc, dt, editable);
        if (Modules.INFO.enabled) info(c, mc, dt, editable);
        if (Modules.TOTEM_BAR.enabled) totemBar(c, mc, dt, editable);
        if (Modules.COOLDOWN_TIMER.enabled && inGame) CooldownHud.drawHotbar(c, mc);
        ScreenUtils.drawFront(c, mc, dt, editable, inGame);
        if (Modules.NOTIFY.enabled) toasts(c, dt, editable);
    }

    /** Places a draggable, scalable widget; body draws in local coordinates. */
    private static void widget(Canvas c, Module m, float dx, float dy, float w, float h, float dt, boolean editable, Body body) {
        float k = m.v() / 100f;
        float[] p = place(c, m.name, dx, dy, w * k, h * k, dt, editable);
        c.push(p[0], p[1], k);
        body.draw();
        c.pop();
    }

    /** Card with a header and one line per row. */
    private static void card(Canvas c, String icon, String title, float w, List<String> rows, String empty) {
        float h = 34 + Math.max(1, rows.size()) * 15;
        c.panel(0, 0, w, h);
        c.icon(icon, 10, 8, 12, Config.accent());
        c.text(title, 28, 14.5f, 11.5f, true, Canvas.TEXT);
        c.rect(10, 26, w - 20, 1, 0, Canvas.OUTLINE);
        if (rows.isEmpty()) c.text(empty, 10, 39, 10, false, Canvas.MUTED);
        for (int i = 0; i < rows.size(); i++) {
            String[] parts = rows.get(i).split("\t");
            c.text(parts[0], 10, 39 + i * 15, 10, false, Canvas.TEXT);
            c.text(parts[1], w - 10 - c.textWidth(parts[1], 10, true), 39 + i * 15, 10, true, Config.accent());
        }
    }

    private static void nearby(Canvas c, Minecraft mc, float dt, boolean editable) {
        // Only players in line of sight: the list never reveals anyone behind walls.
        nearbyBuf.clear();
        for (Player p : mc.level.players()) {
            if (p != mc.player && !p.isInvisible() && mc.player.hasLineOfSight(p)) {
                nearbyBuf.add(p);
            }
        }
        if (nearbyBuf.size() > 1) {
            nearbyBuf.sort(Comparator.comparingDouble(mc.player::distanceToSqr));
        }
        nearbyRows.clear();
        int lim = Math.min(6, nearbyBuf.size());
        for (int i = 0; i < lim; i++) {
            Player p = nearbyBuf.get(i);
            String name = p.getName().getString();
            String prefix = (Modules.FRIENDS.enabled && Config.data.friends.contains(name)) ? "★ " : "";
            nearbyRows.add(prefix + NameProtect.apply(name) + "\t" + (int) mc.player.distanceTo(p) + "m");
        }
        int total = nearbyBuf.size();
        widget(c, Modules.NEARBY, c.width - 160, 8, 152, 34 + Math.max(1, nearbyRows.size()) * 15, dt, editable, () -> {
            card(c, "people", Text.t("Рядом", "Nearby"), 152, nearbyRows, Text.t("Никого нет", "Nobody"));
            c.text(Integer.toString(total), 138, 14.5f, 11, true, Config.accent());
        });
    }

    private record Effect(int icon, String name, String time, boolean harmful, boolean infinite, int ticks) {}

    private static final Map<Identifier, Integer> effectIcons = new HashMap<>();
    private static List<PackResources> iconPacks = List.of();

    /** NanoVG image of textures/mob_effect/<id>.png, loaded once; 0 if there is none. */
    private static int effectIcon(Canvas c, Minecraft mc, MobEffectInstance e) {
        Identifier key = BuiltInRegistries.MOB_EFFECT.getKey(e.getEffect().value());
        if (key == null) return 0;
        Integer cached = effectIcons.get(key);
        if (cached != null) return cached;
        int image = 0;
        var file = mc.getResourceManager().getResource(Identifier.fromNamespaceAndPath(key.getNamespace(), "textures/mob_effect/" + key.getPath() + ".png"));
        if (file.isPresent()) {
            try (InputStream in = file.get().open()) {
                image = c.loadImage(in.readAllBytes());
            } catch (IOException ex) {
                System.err.println("[TrilVisuals] Effect icon not loaded: " + ex);
            }
        }
        effectIcons.put(key, image);
        return image;
    }

    private static void potions(Canvas c, Minecraft mc, float dt, boolean editable) {
        // Throttle pack-reload check (2Hz instead of allocating listPacks().toList() every frame)
        long nowMs = System.currentTimeMillis();
        if (nowMs - lastPackCheckMs > 500L) {
            lastPackCheckMs = nowMs;
            List<PackResources> packs = mc.getResourceManager().listPacks().toList();
            if (!packs.equals(iconPacks)) {
                effectIcons.values().forEach(image -> { if (image != 0) c.deleteImage(image); });
                effectIcons.clear();
                iconPacks = packs;
            }
        }

        potionRows.clear();
        float needed = 152;
        for (MobEffectInstance e : mc.player.getActiveEffects()) {
            if (Fullbright.isSilent(e)) continue;
            if (potionRows.size() == 6) break;
            int sec = e.getDuration() / 20;
            String time = e.isInfiniteDuration() ? "∞" : (sec / 60) + ":" + (sec % 60 < 10 ? "0" : "") + (sec % 60);
            String level = e.getAmplifier() > 0 ? " " + (e.getAmplifier() + 1) : "";
            String name = e.getEffect().value().getDisplayName().getString() + level;
            potionRows.add(new Effect(effectIcon(c, mc, e), name, time, e.getEffect().value().getCategory() == MobEffectCategory.HARMFUL,
                    e.isInfiniteDuration(), e.getDuration()));
            needed = Math.max(needed, 50 + c.textWidth(name, 10, false) + c.textWidth(time, 10, true));
        }

        float w = (float) Math.ceil(needed), h = 34 + Math.max(1, potionRows.size()) * 17;
        widget(c, Modules.POTIONS, c.width - w - 8, 78, w, h, dt, editable, () -> {
            c.panel(0, 0, w, h);
            c.icon("flask", 10, 8, 12, Config.accent());
            c.text(Text.t("Эффекты", "Effects"), 28, 14.5f, 11.5f, true, Canvas.TEXT);
            c.rect(10, 26, w - 20, 1, 0, Canvas.OUTLINE);
            if (potionRows.isEmpty()) c.text(Text.t("Нет эффектов", "No effects"), 10, 40, 10, false, Canvas.MUTED);
            float y = 40;
            for (Effect e : potionRows) {
                if (e.icon != 0) c.image(e.icon, 10, y - 6.5f, 13);
                else c.rect(13, y - 3.5f, 7, 7, 3.5f, Config.to());
                c.text(e.name, 28, y + 0.5f, 10, false, e.harmful ? 0xFFFF9C9C : Canvas.TEXT);
                int color = e.harmful ? 0xFFFF6B6B : Config.to();
                if (!e.infinite && e.ticks < 200) {
                    double wave = 0.5 + 0.5 * Math.sin(nowMs / 130.0);
                    color = (int) (90 + 165 * wave) << 24 | 0xFF3B3B;
                }
                c.text(e.time, w - 10 - c.textWidth(e.time, 10, true), y + 0.5f, 10, true, color);
                y += 17;
            }
        });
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
            c.icon("timer", 10, 8, 12, Config.accent());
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
            c.nearest(glId);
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
        if (t.level() != mc.level || (t != mc.player && t.isInvisible())) return;
        health.target = Math.clamp(t.getHealth() / t.getMaxHealth(), 0, 1);
        float hp = health.update(dt, 10);

        healthTrail.target = Math.max(hp, Math.min(healthTrail.target, 1f));
        if (healthTrail.value < hp) healthTrail.value = hp;
        float hpLag = healthTrail.update(dt, 3.2f);
        int tMode = Modules.TARGET_HUD.get("mode").index();
        if (tMode == 1) { targetCircle(c, mc, t, hp, show, dt, editable); return; }
        if (tMode == 2) { targetGlass(c, mc, t, hp, hpLag, show, dt, editable); return; }
        if (tMode == 3) { targetNeon(c, mc, t, hp, hpLag, show, dt, editable); return; }
        if (tMode == 4) { targetCompactCard(c, mc, t, hp, hpLag, show, dt, editable); return; }
        if (tMode == 5) { targetModernGlass(c, mc, t, hp, hpLag, show, dt, editable); return; }
        TargetItems.resetLayout();

        float k = Modules.TARGET_HUD.v() / 100f;
        float[] p = place(c, Modules.TARGET_HUD.name, c.width / 2 + 24, c.height / 2 + 20, TargetItems.WIDTH * k, TargetItems.HEIGHT * k, dt, editable);
        float x = Math.round(p[0]), y = Math.round(p[1]);
        c.push(x, y, k);
        c.alpha(show);
        float w = TargetItems.WIDTH;
        c.panel(0, 0, w, TargetItems.HEIGHT);
        float hurt = Game.hurt(t);
        if (hurt > 0.05f) c.glow(31, 31, 34, ((int) (140 * hurt) << 24) | 0xFF1E1E);
        c.gradient(8, 8, 46, 46, 8, Config.from(), Config.to());
        String name = t.getName().getString();
        int image = face(c, mc, t);
        if (image != 0) c.face(image, 10, 10, 42);
        else c.centered(NameProtect.apply(name).substring(0, Math.min(1, name.length())), 31, 32, 20, true, 0xFFFFFFFF);
        if (hurt > 0.05f) c.rect(8, 8, 46, 46, 8, ((int) (150 * hurt) << 24) | 0xFF1818);

        // badge: friend first, otherwise compare effective health
        String badge = "";
        int badgeColor = 0;
        if (t instanceof Player && Config.data.friends.contains(name)) {
            badge = "FRIEND";
            badgeColor = 0xFF38BDF8;
        } else if (t != mc.player) {
            float diff = mc.player.getHealth() + mc.player.getAbsorptionAmount() - t.getHealth() - t.getAbsorptionAmount();
            badge = diff > 0.05f ? "WIN" : diff < -0.05f ? "LOSE" : "DRAW";
            badgeColor = diff > 0.05f ? 0xFF22C55E : diff < -0.05f ? 0xFFEF4444 : 0xFF8B8F9C;
        }
        float bw = badge.isEmpty() ? 0 : c.textWidth(badge, 8.5f, true) + 10;
        if (bw > 0) {
            c.rect(w - 8 - bw, 9, bw, 13, 4, badgeColor);
            c.centered(badge, w - 8 - bw / 2, 15.8f, 8.5f, true, 0xFFFFFFFF);
        }
        String cut = NameProtect.apply(name);
        while (!cut.isEmpty() && c.textWidth(cut, 11.5f, true) > w - 76 - bw) cut = cut.substring(0, cut.length() - 1);
        c.text(cut, 62, 16, 11.5f, true, Canvas.TEXT);

        String value = String.format(Locale.ROOT, "%.1f HP", t.getHealth());
        c.text(value, 62, 31, 10.5f, true, Config.accent());
        if (t.getAbsorptionAmount() > 0)
            c.text(String.format(Locale.ROOT, "+%.1f", t.getAbsorptionAmount()), 66 + c.textWidth(value, 10.5f, true), 31, 10.5f, true, 0xFFFFD84A);
        String distance = String.format(Locale.ROOT, "%.1f м", mc.player.distanceTo(t));
        if (Config.data.english) distance = distance.replace("м", "m");
        c.text(distance, w - 8 - c.textWidth(distance, 9.5f, false), 31, 9.5f, false, Canvas.MUTED);

        float bar = w - 70;
        c.rect(62, 42, bar, 6, 3, Canvas.OUTLINE);
        c.gradient(62, 42, Math.max(6, bar * hp), 6, 3, Config.from(), Config.to());
        if (t.getAbsorptionAmount() > 0) c.rect(62, 42, Math.min(bar, bar * t.getAbsorptionAmount() / t.getMaxHealth()), 2, 1, 0xFFFFD84A);
        TargetItems.slots(c);
        c.alpha(1);
        c.pop();
        TargetItems.stamp(c, t, x, y, k, show);
    }

    /** Compact "Circle" style: round head inside a health ring. */
    private static void targetCircle(Canvas c, Minecraft mc, LivingEntity t, float hp, float show, float dt, boolean editable) {
        TargetItems.idle();
        String name = t.getName().getString();
        String shownName = NameProtect.apply(name);
        String value = String.format(Locale.ROOT, "%.1f HP", t.getHealth() + t.getAbsorptionAmount());
        String distance = String.format(Locale.ROOT, "%.1f %s", mc.player.distanceTo(t), Config.data.english ? "m" : "м");

        float w = 148, h = 48;
        float k = Modules.TARGET_HUD.v() / 100f;
        float[] p = place(c, Modules.TARGET_HUD.name, c.width / 2 + 24, c.height / 2 + 20, w * k, h * k, dt, editable);
        c.push(Math.round(p[0]), Math.round(p[1]), k);
        c.alpha(show);
        c.rect(0, 0, w, h, h / 2, 0xD2101218);

        float hurt = Game.hurt(t);
        if (hurt > 0.05f) c.glow(24, 24, 26, ((int) (140 * hurt) << 24) | 0xFF1E1E);
        c.ring(24, 24, 19.5f, 3, Canvas.OUTLINE);
        float start = (float) (-Math.PI / 2);
        if (hp > 0.005f) c.orbit(24, 24, 19.5f, 19.5f, 0, start, start + (float) (Math.PI * 2) * hp, 3, Config.accent());

        int image = face(c, mc, t);
        if (image != 0) c.faceCircle(image, 24, 24, 16);
        else {
            c.rect(8, 8, 32, 32, 16, Config.from());
            c.centered(shownName.substring(0, Math.min(1, shownName.length())), 24, 25, 15, true, Config.onAccent());
        }

        boolean friend = t instanceof Player && Config.data.friends.contains(name);
        String cut = shownName;
        while (!cut.isEmpty() && c.textWidth(cut, 11, true) > w - 66) cut = cut.substring(0, cut.length() - 1);
        c.text(cut, 52, 17, 11, true, friend ? 0xFF38BDF8 : Canvas.TEXT);
        c.text(value, 52, 32, 10, true, t.getAbsorptionAmount() > 0 ? 0xFFFFD84A : Config.accent());
        c.text(distance, w - 14 - c.textWidth(distance, 9, false), 32, 9, false, Canvas.MUTED);
        c.alpha(1);
        c.pop();
    }

    private static void binds(Canvas c, Minecraft mc, float dt, boolean editable) {
        widget(c, Modules.BINDS, c.width / 2 - 58, c.height / 2 + 100, 116, 36, dt, editable, () -> {
            for (int i = 0; i < 3; i++) {
                float x = i * 40;
                int count = Game.count(mc, Game.BIND_ITEMS[i]);
                c.panel(x, 0, 36, 36);
                c.icon(BIND_ICONS[i], x + 10, 9, 16, count > 0 ? Config.accent() : Canvas.MUTED);
                if (count > 0) c.text(Integer.toString(count), x + 5, 9, 8.5f, true, Canvas.TEXT);
                c.rect(x + 23, 23, 12, 12, 3, Canvas.OUTLINE);
                c.centered(BIND_KEYS[i], x + 29, 29.5f, 8.5f, true, Canvas.TEXT);
            }
        });
    }

    private static void info(Canvas c, Minecraft mc, float dt, boolean editable) {
        var p = mc.player;
        int ix = (int) Math.floor(p.getX()), iy = (int) Math.floor(p.getY()), iz = (int) Math.floor(p.getZ());
        int dir = Math.floorMod(Math.round(p.getYRot() / 90f), 4);
        double speed = Math.hypot(p.getX() - p.xo, p.getZ() - p.zo) * 20;
        int spd10 = (int) Math.round(speed * 10.0);
        if (ix != infoLastX || iy != infoLastY || iz != infoLastZ || dir != infoLastDir || spd10 != infoLastSpd10) {
            infoLastX = ix; infoLastY = iy; infoLastZ = iz; infoLastDir = dir; infoLastSpd10 = spd10;
            cachedInfoStr = String.format(Locale.ROOT, "XYZ %d %d %d  |  %s  |  %.1f b/s", ix, iy, iz, SIDES[dir], spd10 * 0.1);
        }
        String text = cachedInfoStr;
        float w = c.textWidth(text, 10.5f, false) + 34;
        widget(c, Modules.INFO, 8, c.height - 30, w, 24, dt, editable, () -> {
            c.panel(0, 0, w, 24);
            c.icon("globe", 9, 6.5f, 11, Config.accent());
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
                c.icon("bolt", (1 - a) * 40 + 9, y + 7, 12, Config.accent());
                c.text(t.text, (1 - a) * 40 + 28, y + 13.5f, 10, false, Canvas.TEXT);
                y -= 28;
            }
            c.alpha(1);
        });
    }

    /** Returns the animated on-screen position and handles dragging. */
    static float[] place(Canvas c, String id, float dx, float dy, float w, float h, float dt, boolean editable) {
        float[] p = Config.data.positions.computeIfAbsent(id, k -> new float[]{dx, dy});
        if (editable && !ClickGui.covers() && Input.leftClick && dragging == null && Input.over(p[0], p[1], w, h)) {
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
        placeOut[0] = s[0].update(dt, 22);
        placeOut[1] = s[1].update(dt, 22);
        return placeOut;
    }

    private static void watermark(Canvas c, Minecraft mc, float dt, boolean editable) {
        var m = Modules.WATERMARK;
        var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
        wmIcons.clear();
        wmValues.clear();
        if (m.getBool("nick", true)) {
            wmIcons.add("user");
            wmValues.add(NameProtect.apply(mc.getUser().getName()));
        }
        if (m.getBool("fps", true)) {
            wmIcons.add("bolt");
            wmValues.add(mc.getFps() + " FPS");
        }
        if (m.getBool("ping", true)) {
            wmIcons.add("globe");
            wmValues.add((info == null ? 0 : info.getLatency()) + " ms");
        }
        if (m.getBool("time", true)) {
            wmIcons.add("clock");
            LocalTime now = LocalTime.now();
            int minute = now.getHour() * 60 + now.getMinute();
            if (minute != cachedMinute) {
                cachedMinute = minute;
                cachedTimeStr = now.format(TIME);
            }
            wmValues.add(cachedTimeStr);
        }
        if (m.getBool("ip", false)) {
            var server = mc.getCurrentServer();
            wmIcons.add("globe");
            wmValues.add(server != null && server.ip != null && !server.ip.isEmpty() ? server.ip : Text.t("Одиночная", "Singleplayer"));
        }

        String brand = "TrilVisuals";
        float brandW = 14 + 14 + c.textWidth(brand, 11.5f, true) + 12;
        float w = brandW + (wmValues.isEmpty() ? 6 : 8);
        for (int i = 0; i < wmValues.size(); i++) w += c.textWidth(wmValues.get(i), 10.5f, true) + 27;

        float k = m.v() / 100f;
        float[] at = place(c, "WaterMark", 8, 8, w * k, 30 * k, dt, editable);
        c.push(at[0], at[1], k);

        // Dark glass plate with 1px theme gradient border
        c.glassPanel(0, 0, w, 30, 10, 0xD2101218, Config.from(), Config.to());

        // Left gradient capsule with crystal icon & glowing TrilVisuals name
        c.gradient(3, 3, brandW - 3, 24, 7.5f, Config.from(), Config.to());
        c.rect(4, 4, brandW - 5, 22, 6.5f, 0xC8101218);
        c.crystal(14.5f, 15f, 12.5f, Config.from(), Config.to());
        c.glowText(brand, 25.5f, 15.5f, 11.5f, true, 0xFFFFFFFF, (0x88 << 24) | (Config.to() & 0xFFFFFF), 4.5f);

        float x = brandW + 8;
        for (int i = 0; i < wmValues.size(); i++) {
            String val = wmValues.get(i);
            c.rect(i > 0 ? x - 7 : x - 6, 8, 1, 14, 0, i > 0 ? 0x2EFFFFFF : 0x40FFFFFF);
            c.icon(wmIcons.get(i), x, 10, 10, Config.accent());
            c.text(val, x + 13.5f, 15.5f, 10.5f, true, Canvas.TEXT);
            x += c.textWidth(val, 10.5f, true) + 27;
        }
        c.pop();
    }

    private static void keycaps(Canvas c, Minecraft mc, float dt) {
        float[] p = ZERO_POS;
        for (int i = 0; i < 4; i++) {
            boolean down = mc.gui.screen() == null && GLFW.glfwGetKey(mc.getWindow().handle(), KEY_CODES[i]) == GLFW.GLFW_PRESS;
            key(c, p[0] + KEY_AT[i][0], p[1] + KEY_AT[i][1], 32, KEY_LABELS[i], keys[i], down, dt, 12);
        }
        long cutoff = System.nanoTime() - 1_000_000_000L;
        while (!leftClicks.isEmpty() && leftClicks.peekFirst() < cutoff) leftClicks.pollFirst();
        while (!rightClicks.isEmpty() && rightClicks.peekFirst() < cutoff) rightClicks.pollFirst();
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

    /** Style 3 (Modern Glass): blurred glass panel, spring HP + ghost trail, real armor icons. */
    private static void targetGlass(Canvas c, Minecraft mc, LivingEntity t, float hp, float hpLag, float show, float dt, boolean editable) {
        float w = 198, h = 82;
        float k = Modules.TARGET_HUD.v() / 100f;
        float[] p = place(c, Modules.TARGET_HUD.name, c.width / 2 + 24, c.height / 2 + 20, w * k, h * k, dt, editable);
        float x = Math.round(p[0]), y = Math.round(p[1]);
        TargetItems.layout(10, 54, 20, 4, 8, 6, 0xCC181B24);

        c.push(x, y, k);
        c.alpha(show);
        c.glassPanel(0, 0, w, h, 14, 0xB811141C, 0x45FFFFFF, 0x16FFFFFF);
        c.gradient(12, 1, w - 24, 1.5f, 1, 0x40FFFFFF, 0x05FFFFFF);

        float hurt = Game.hurt(t);
        if (hurt > 0.04f) c.glow(30, 28, 30, ((int) (130 * hurt) << 24) | 0xFF2848);

        c.gradient(9, 9, 38, 38, 12, Config.from(), Config.to());
        String name = t.getName().getString();
        String shownName = NameProtect.apply(name);
        int img = face(c, mc, t);
        if (img != 0) c.face(img, 10.5f, 10.5f, 35);
        else c.centered(shownName.substring(0, Math.min(1, shownName.length())), 28, 28, 16, true, Config.onAccent());
        if (hurt > 0.04f) c.rect(9, 9, 38, 38, 12, ((int) (110 * hurt) << 24) | 0xFF2030);

        boolean friend = t instanceof Player && Config.data.friends.contains(name);
        String dist = String.format(Locale.ROOT, "%.1f%s", mc.player.distanceTo(t), Config.data.english ? "m" : "м");
        float dw = c.textWidth(dist, 9, false) + 10;
        c.rect(w - 10 - dw, 10, dw, 14, 7, 0x26FFFFFF);
        c.centered(dist, w - 10 - dw / 2, 17.5f, 9, true, 0xFFD9E2EC);

        String cut = shownName;
        while (!cut.isEmpty() && c.textWidth(cut, 11.5f, true) > w - 68 - dw) cut = cut.substring(0, cut.length() - 1);
        c.text(cut, 54, 17, 11.5f, true, friend ? 0xFF38BDF8 : 0xFFF8FAFC);

        float abs = t.getAbsorptionAmount();
        String hpText = String.format(Locale.ROOT, "%.1f", t.getHealth());
        c.text(hpText, 54, 30.5f, 10, true, Config.accent());
        float hpW = c.textWidth(hpText, 10, true);
        c.text("HP", 57 + hpW, 30.5f, 8.5f, true, Canvas.MUTED);
        if (abs > 0.05f) {
            c.text(String.format(Locale.ROOT, "+%.1f", abs), 76 + hpW, 30.5f, 9.5f, true, 0xFFFFD84A);
        }

        float barX = 54, barY = 39.5f, barW = w - 64, barH = 6.5f;
        c.rect(barX, barY, barW, barH, 3.25f, 0x35FFFFFF);
        if (hpLag > hp + 0.005f) c.rect(barX, barY, Math.max(barH, barW * hpLag), barH, 3.25f, 0x80FFFFFF);
        if (hp > 0.005f) c.gradient(barX, barY, Math.max(barH, barW * hp), barH, 3.25f, Config.from(), Config.to());
        if (abs > 0.05f) c.rect(barX, barY, Math.min(barW, barW * abs / t.getMaxHealth()), 2.2f, 1.1f, 0xFFFFD84A);

        TargetItems.slots(c);
        c.roundedOutline(0, 0, w, h, 14, 1f, 0x38FFFFFF);
        c.alpha(1);
        c.pop();
        TargetItems.stamp(c, t, x, y, k, show);
    }

    /** Style 4 (Neon / Minimal): soft neon glow, gradient text, glowing progress bar, real armor icons. */
    private static void targetNeon(Canvas c, Minecraft mc, LivingEntity t, float hp, float hpLag, float show, float dt, boolean editable) {
        float w = 186, h = 76;
        float k = Modules.TARGET_HUD.v() / 100f;
        float[] p = place(c, Modules.TARGET_HUD.name, c.width / 2 + 24, c.height / 2 + 20, w * k, h * k, dt, editable);
        float x = Math.round(p[0]), y = Math.round(p[1]);
        TargetItems.layout(12, 49, 18, 4, 8, 5, 0xD80A0C12);

        double pulse = 0.55 + 0.45 * Math.sin(System.currentTimeMillis() / 360.0);
        int c1 = Config.from(), c2 = Config.to();
        int neonGlow = ((int) (65 + 45 * pulse) << 24) | (c2 & 0xFFFFFF);

        c.push(x, y, k);
        c.alpha(show);
        c.glow(w * 0.25f, h * 0.5f, 44, ((int) (40 * pulse) << 24) | (c1 & 0xFFFFFF));
        c.glow(w * 0.78f, h * 0.5f, 42, ((int) (40 * pulse) << 24) | (c2 & 0xFFFFFF));
        c.glassPanel(0, 0, w, h, 10, 0xE60A0B10, c1, c2);
        c.gradientBorder(0, 0, w, h, 10, 1.35f, c1, c2);
        c.gradient(4, 10, 2.5f, h - 20, 1.25f, c1, c2);

        float hurt = Game.hurt(t);
        String name = t.getName().getString();
        String shownName = NameProtect.apply(name);
        boolean friend = t instanceof Player && Config.data.friends.contains(name);

        int img = face(c, mc, t);
        if (img != 0) c.faceCircle(img, 28, 25, 13.5f);
        else {
            c.rect(14.5f, 11.5f, 27, 27, 13.5f, c1);
            c.centered(shownName.substring(0, Math.min(1, shownName.length())), 28, 25.5f, 13, true, Config.onAccent());
        }
        c.ring(28, 25, 15, 1.5f, hurt > 0.05f ? (((int) (220 * hurt) << 24) | 0xFF2848) : (0xCC000000 | (c2 & 0xFFFFFF)));

        String cut = shownName;
        String pct = Math.round(hp * 100) + "%";
        float pw = c.textWidth(pct, 10.5f, true);
        while (!cut.isEmpty() && c.textWidth(cut, 11.5f, true) > w - 62 - pw) cut = cut.substring(0, cut.length() - 1);
        if (friend) c.glowText(cut, 48, 17, 11.5f, true, 0xFF7DD3FC, 0x6638BDF8, 4f);
        else c.glowGradientText(cut, 48, 17, 11.5f, true, c1, c2, neonGlow, 4.5f);

        c.gradientText(pct, w - 12 - pw, 17, 10.5f, true, c2, 0xFFFFFFFF);

        String hpInfo = String.format(Locale.ROOT, "%.1f / %.0f HP", t.getHealth() + t.getAbsorptionAmount(), t.getMaxHealth());
        c.text(hpInfo, 48, 29, 8.8f, false, 0xFFB8C0CC);

        float bx = 48, by = 37, bw = w - 60, bh = 4f;
        c.rect(bx, by, bw, bh, 2, 0xFF1A1E2B);
        if (hpLag > hp + 0.005f) c.rect(bx, by, Math.max(bh, bw * hpLag), bh, 2, 0x66FFFFFF);
        float fillW = Math.max(bh, bw * hp);
        if (hp > 0.005f) {
            c.gradient(bx, by, fillW, bh, 2, c1, c2);
            c.glow(bx + fillW, by + bh * 0.5f, 8.5f, neonGlow);
            c.rect(bx + fillW - 2f, by - 0.8f, 4f, bh + 1.6f, 2f, 0xFFFFFFFF);
        }

        TargetItems.slots(c);
        c.alpha(1);
        c.pop();
        TargetItems.stamp(c, t, x, y, k, show);
    }

    /**
     * Style 5 (Compact Card): compact dark translucent rounded card with rounded player head on the left,
     * white Montserrat nickname, "HP: 20.0" readout, spring-animated rounded health bar at the bottom,
     * and real armor + hand item icons in a single row directly ABOVE the card's upper-left edge.
     */
    private static void targetCompactCard(Canvas c, Minecraft mc, LivingEntity t, float hp, float hpLag, float show, float dt, boolean editable) {
        float w = 156, h = 50;
        float k = Modules.TARGET_HUD.v() / 100f;
        float[] p = place(c, Modules.TARGET_HUD.name, c.width / 2 + 24, c.height / 2 + 20, w * k, h * k, dt, editable);
        float x = Math.round(p[0]);
        // Keep room above the card so the external item row never clips off the top screen edge
        float y = Math.round(Math.max(23f * k, p[1]));

        // Single row of real armor + hand items positioned outside, directly above the upper-left corner
        TargetItems.layout(1f, -21f, 17f, 3f, 5f, 4.5f, 0xCC0D1018);

        c.push(x, y, k);
        c.alpha(show);

        // Compact dark translucent rounded card
        c.rect(0, 1.5f, w, h, 10f, 0x45000000);
        c.rect(0, 0, w, h, 10f, 0xD20E1119);
        c.roundedOutline(0, 0, w, h, 10f, 0.9f, 0x24FFFFFF);

        float hurt = Game.hurt(t);
        if (hurt > 0.04f) {
            c.glow(25f, h * 0.5f, 26f, ((int) (130 * hurt) << 24) | 0xFF2840);
        }

        // Left rounded square player head
        float headX = 7f, headY = 7f, headS = 36f, headR = 7.5f;
        c.rect(headX, headY, headS, headS, headR, 0xFF1A1E2B);
        String name = t.getName().getString();
        String shownName = NameProtect.apply(name);
        int img = face(c, mc, t);
        if (img != 0) {
            c.face(img, headX, headY, headS, headR);
        } else {
            c.gradient(headX, headY, headS, headS, headR, Config.from(), Config.to());
            c.centered(shownName.substring(0, Math.min(1, shownName.length())),
                    headX + headS * 0.5f, headY + headS * 0.5f + 1f, 15f, true, 0xFFFFFFFF);
        }
        if (hurt > 0.04f) {
            c.rect(headX, headY, headS, headS, headR, ((int) (125 * hurt) << 24) | 0xFF2030);
        }
        c.roundedOutline(headX, headY, headS, headS, headR, 0.85f, 0x2EFFFFFF);

        // Right side: white Montserrat nickname on top, "HP: 20.0" below, spring HP bar at the bottom
        float textX = headX + headS + 9f;
        float textMaxW = w - textX - 9f;
        boolean friend = t instanceof Player && Config.data.friends.contains(name);
        String cut = shownName;
        while (!cut.isEmpty() && c.textWidth(cut, 10.8f, true) > textMaxW) {
            cut = cut.substring(0, cut.length() - 1);
        }
        c.text(cut, textX, 14.5f, 10.8f, true, friend ? 0xFF7DD3FC : 0xFFFFFFFF);

        float abs = t.getAbsorptionAmount();
        String hpLabel = Text.t("HP: ", "HP: ");
        String hpNum = String.format(Locale.ROOT, "%.1f", t.getHealth());
        c.text(hpLabel, textX, 27.5f, 8.8f, false, 0xFFB0B8C7);
        float labelW = c.textWidth(hpLabel, 8.8f, false);
        c.text(hpNum, textX + labelW, 27.5f, 9.0f, true, 0xFFFFFFFF);
        if (abs > 0.05f) {
            float numW = c.textWidth(hpNum, 9.0f, true);
            c.text(String.format(Locale.ROOT, " +%.1f", abs), textX + labelW + numW, 27.5f, 8.5f, true, 0xFFFFD84A);
        }

        // Bottom rounded spring-animated health bar with subtle damage trail
        float barX = textX, barY = 37f, barW = textMaxW, barH = 5.5f, barR = barH * 0.5f;
        c.rect(barX, barY, barW, barH, barR, 0x2EFFFFFF);
        if (hpLag > hp + 0.005f) {
            c.rect(barX, barY, Math.max(barH, barW * hpLag), barH, barR, 0x70FFFFFF);
        }
        if (hp > 0.005f) {
            c.gradient(barX, barY, Math.max(barH, barW * hp), barH, barR, Config.from(), Config.to());
        }
        if (abs > 0.05f) {
            c.rect(barX, barY, Math.min(barW, barW * abs / t.getMaxHealth()), 2f, 1f, 0xFFFFD84A);
        }

        // Backing tiles for equipped armor/hand icons above the top-left corner
        TargetItems.slotsPresent(c, t);
        c.alpha(1);
        c.pop();
        TargetItems.stamp(c, t, x, y, k, show);
    }

    /**
     * Style 6 (Modern Glass+): blurred frosted glass card (via Blur.java), soft breathing neon border & halo,
     * gradient Montserrat nickname & HP readout, spring-animated glowing HP bar, and real armor/hand icons.
     */
    private static void targetModernGlass(Canvas c, Minecraft mc, LivingEntity t, float hp, float hpLag, float show, float dt, boolean editable) {
        float w = 198, h = 80;
        float k = Modules.TARGET_HUD.v() / 100f;
        float[] p = place(c, Modules.TARGET_HUD.name, c.width / 2 + 24, c.height / 2 + 20, w * k, h * k, dt, editable);
        float x = Math.round(p[0]), y = Math.round(p[1]);
        TargetItems.layout(10, 52, 19, 4, 8, 5.5f, 0xA8131826);

        int c1 = Config.from();
        int c2 = Config.to();
        double pulse = 0.60 + 0.40 * Math.sin(System.currentTimeMillis() / 420.0);
        int softGlow = ((int) (46 + 28 * pulse) << 24) | (c2 & 0xFFFFFF);
        int borderFrom = ((int) (175 + 45 * pulse) << 24) | (c1 & 0xFFFFFF);
        int borderTo = ((int) (165 + 45 * pulse) << 24) | (c2 & 0xFFFFFF);

        c.push(x, y, k);
        c.alpha(show);

        // Soft ambient neon bloom behind the frosted glass card
        c.glow(w * 0.22f, h * 0.46f, 44f, ((int) (34 * pulse) << 24) | (c1 & 0xFFFFFF));
        c.glow(w * 0.80f, h * 0.54f, 42f, ((int) (34 * pulse) << 24) | (c2 & 0xFFFFFF));

        // Real Gaussian-blurred glass surface + soft neon gradient outline
        c.glassPanel(0, 0, w, h, 13f, 0x9C0F131E, borderFrom, borderTo);
        c.gradient(14, 1f, w - 28, 1.2f, 0.6f, 0x55FFFFFF, 0x06FFFFFF);
        c.gradientBorder(0.75f, 0.75f, w - 1.5f, h - 1.5f, 12.25f, 1.15f, borderFrom, borderTo);

        float hurt = Game.hurt(t);
        if (hurt > 0.04f) {
            c.glow(29f, 27f, 28f, ((int) (140 * hurt) << 24) | 0xFF2848);
        }

        // Player head inside a rounded neon frame
        float headX = 10f, headY = 9f, headS = 36f, headR = 9f;
        c.gradient(headX - 1.5f, headY - 1.5f, headS + 3f, headS + 3f, headR + 1.2f, c1, c2);
        String name = t.getName().getString();
        String shownName = NameProtect.apply(name);
        int img = face(c, mc, t);
        if (img != 0) {
            c.face(img, headX, headY, headS, headR);
        } else {
            c.rect(headX, headY, headS, headS, headR, 0xFF171B27);
            c.centered(shownName.substring(0, Math.min(1, shownName.length())),
                    headX + headS * 0.5f, headY + headS * 0.5f + 1f, 15f, true, 0xFFFFFFFF);
        }
        if (hurt > 0.04f) {
            c.rect(headX, headY, headS, headS, headR, ((int) (120 * hurt) << 24) | 0xFF2030);
        }

        // Top-right frosted distance pill
        String dist = String.format(Locale.ROOT, "%.1f%s", mc.player.distanceTo(t), Config.data.english ? "m" : "м");
        float dw = c.textWidth(dist, 8.2f, true) + 10f;
        c.rect(w - 10f - dw, 10f, dw, 13.5f, 6.75f, 0x26FFFFFF);
        c.centered(dist, w - 10f - dw * 0.5f, 17f, 8.2f, true, 0xFFE6EDF7);

        // Gradient Montserrat nickname
        boolean friend = t instanceof Player && Config.data.friends.contains(name);
        float textX = 55f;
        String cut = shownName;
        while (!cut.isEmpty() && c.textWidth(cut, 11.4f, true) > w - textX - 16f - dw) {
            cut = cut.substring(0, cut.length() - 1);
        }
        if (friend) {
            c.glowText(cut, textX, 16.5f, 11.4f, true, 0xFF7DD3FC, 0x6638BDF8, 3.8f);
        } else {
            c.glowGradientText(cut, textX, 16.5f, 11.4f, true, 0xFFFFFFFF, c2, softGlow, 3.6f);
        }

        // Gradient HP readout + percentage
        float abs = t.getAbsorptionAmount();
        String hpText = String.format(Locale.ROOT, "%.1f HP", t.getHealth());
        c.gradientText(hpText, textX, 29.5f, 9.6f, true, c1, c2);
        if (abs > 0.05f) {
            float hpW = c.textWidth(hpText, 9.6f, true);
            c.text(String.format(Locale.ROOT, " +%.1f", abs), textX + hpW, 29.5f, 8.8f, true, 0xFFFFD84A);
        }
        String pct = Math.round(hp * 100f) + "%";
        float pw = c.textWidth(pct, 8.8f, true);
        c.text(pct, w - 10f - pw, 29.5f, 8.8f, true, 0xFFD0DBE9);

        // Smooth spring health indicator with lag ghost trail & glowing tip
        float barX = textX, barY = 39f, barW = w - textX - 10f, barH = 6f, barR = 3f;
        c.rect(barX, barY, barW, barH, barR, 0x30FFFFFF);
        if (hpLag > hp + 0.005f) {
            c.rect(barX, barY, Math.max(barH, barW * hpLag), barH, barR, 0x7AFFFFFF);
        }
        if (hp > 0.005f) {
            float fillW = Math.max(barH, barW * hp);
            c.gradient(barX, barY, fillW, barH, barR, c1, c2);
            c.glow(barX + fillW, barY + barH * 0.5f, 8f, softGlow);
            c.rect(barX + fillW - 1.8f, barY - 0.6f, 3.6f, barH + 1.2f, 1.8f, 0xFFFFFFFF);
        }
        if (abs > 0.05f) {
            c.rect(barX, barY, Math.min(barW, barW * abs / t.getMaxHealth()), 2f, 1f, 0xFFFFD84A);
        }

        TargetItems.slots(c);
        c.alpha(1);
        c.pop();
        TargetItems.stamp(c, t, x, y, k, show);
    }

    /** Modern frosted-glass NanoVG totem counter widget with detailed golden-emerald vector icon. */
    private static void totemBar(Canvas c, Minecraft mc, float dt, boolean editable) {
        var m = Modules.TOTEM_BAR;
        int count = Game.count(mc, Items.TOTEM_OF_UNDYING);
        if (count == 0 && m.getBool("hideZero", false) && !editable) return;
        if (lastTotemCount != -1 && lastTotemCount != count) {
            totemBounce.value = count < lastTotemCount ? 1.32f : 1.20f;
        }
        lastTotemCount = count;
        totemBounce.target = 1f;
        float bounce = totemBounce.update(dt, 14f);

        boolean empty = count == 0;
        boolean low = count == 1 && m.getBool("pulse", true);
        double wave = 0.5 + 0.5 * Math.sin(System.currentTimeMillis() / (empty ? 320.0 : 170.0));

        String caption = Text.t("ТОТЕМЫ", "TOTEMS");
        String numStr = Integer.toString(count);
        float numW = c.textWidth(numStr, 14f, true);
        float capW = c.textWidth(caption, 6.8f, true);
        float textBlockW = Math.max(numW + 10f, capW + 4f);
        float w = 38f + textBlockW + 14f;
        float h = 34f;
        float k = m.v() / 100f;
        float guiPx = (float) mc.getWindow().getGuiScale() / Overlay.scale();
        float defaultY = c.height - 56f * guiPx - h * k;
        float[] p = place(c, m.name, (c.width - w * k) * 0.5f, Math.max(12f, defaultY), w * k, h * k, dt, editable);

        int c1 = empty ? 0xFFFF334B : (low ? 0xFFFF3B4E : Config.from());
        int c2 = empty ? 0xFF991B2C : (low ? 0xFFFF9A3D : Config.to());
        int bgFill = empty ? 0xD2180C11 : 0xCC0D1119;

        c.push(p[0] + w * k * 0.5f, p[1] + h * k * 0.5f, k);
        float ox = -w * 0.5f, oy = -h * 0.5f;

        // Soft ambient outer alert glow when empty (0) or dangerously low (1)
        if (empty) {
            c.glow(0, 0, w * 0.62f + (float) (6 * wave), ((int) (46 + 34 * wave) << 24) | 0xFF2B42);
        } else if (low) {
            c.glow(0, 0, w * 0.64f + (float) (9 * wave), ((int) (68 + 52 * wave) << 24) | 0xFF3347);
        } else {
            c.glow(0, 0, w * 0.55f, (0x24 << 24) | (c1 & 0xFFFFFF));
        }

        // Frosted blurred glass card + crisp thin theme gradient border + subtle top specular inner highlight
        c.glassPanel(ox, oy, w, h, 10.5f, bgFill, c1, c2);
        c.gradientBorder(ox, oy, w, h, 10.5f, 1.1f, c1, c2);
        c.rect(ox + 10f, oy + 1f, w - 20f, 1f, 0.5f, empty ? 0x35FF6B7A : 0x38FFFFFF);

        // Left icon socket with soft radial inner glow and detailed golden-emerald vector totem
        float sockX = ox + 5f, sockY = oy + 5f, sockS = 24f;
        c.rect(sockX, sockY, sockS, sockS, 7.5f, empty ? 0x44FF2D46 : 0x26FFFFFF);
        c.roundedOutline(sockX, sockY, sockS, sockS, 7.5f, 0.75f, empty ? 0x55FF4D63 : 0x2DFFFFFF);
        c.glow(sockX + sockS * 0.5f, sockY + sockS * 0.5f, 14f,
                ((empty ? 0x44 : 0x36) << 24) | ((empty ? 0xFF2D46 : 0xFFD452) & 0xFFFFFF));
        c.push(sockX + sockS * 0.5f, sockY + sockS * 0.5f, 0.94f + (bounce - 1f) * 0.45f);
        c.totemIcon(0, 0, 17f, empty ? 0xFFFF4255 : c1, empty ? 0xFF991B2C : c2);
        c.pop();

        // Right column: small tracking header + spring-pulsed numeric count
        float tx = sockX + sockS + 8.5f;
        c.text(caption, tx, oy + 9.8f, 6.5f, true, empty ? 0xCCFF8FA0 : 0x99CBD5E1);

        c.push(tx + numW * 0.5f, oy + 20.5f, bounce);
        int textCol = empty ? 0xFFFF8898 : 0xFFFFFFFF;
        int glowCol = empty ? (0x99FF2B42) : ((0xAA << 24) | (c2 & 0xFFFFFF));
        c.glowText(numStr, -numW * 0.5f, 0f, 14f, true, textCol, glowCol, 4.5f);
        c.pop();

        // Minimalist bottom stock bar (fills up to 6 totems)
        float barX = tx, barY = oy + h - 5.2f, barW = w - (tx - ox) - 8f, barH = 2.0f;
        c.rect(barX, barY, barW, barH, 1f, 0x26FFFFFF);
        if (!empty) {
            float frac = Math.clamp(count / 6f, 0.14f, 1f);
            c.gradient(barX, barY, Math.max(barH, barW * frac), barH, 1f, c1, c2);
        } else {
            c.rect(barX, barY, barW * (0.28f + 0.16f * (float) wave), barH, 1f, 0x88FF334B);
        }

        c.pop();
    }
}
