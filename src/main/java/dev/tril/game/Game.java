package dev.tril.game;

import dev.tril.account.Accounts;
import dev.tril.config.Config;
import dev.tril.mixin.MinecraftAccessor;
import dev.tril.render.EnchantGlint;
import net.minecraft.world.item.BlockItem;
import dev.tril.modules.Modules;
import dev.tril.ui.ClickScreen;
import dev.tril.ui.Hud;
import dev.tril.ui.MenuScreen;
import dev.tril.ui.Overlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

/** Per-tick game logic and the state the renderers read. */
public final class Game {
    public record Wave(Vec3 at, long born) {}
    public record KillEvent(Vec3 pos, long born, int mode) {}

    public static final ArrayDeque<Wave> waves = new ArrayDeque<>();
    public static final ArrayDeque<Vec3> trail = new ArrayDeque<>();
    public static final ArrayDeque<KillEvent> killEvents = new ArrayDeque<>();
    public static final Item[] BIND_ITEMS = {Items.NETHERITE_SCRAP, Items.ENDER_PEARL, Items.FIREWORK_ROCKET};
    private static final String[] CLASSIC_KILL = {"gg", "gf", "wp", "gg wp"};
    private static final String[] FLEX_KILL = {
            "easy", "ez clap", "sit down", "outplayed", "better luck next time",
            "too slow", "try harder", "skill diff", "dropped", "clean combo"
    };
    private static final Random RNG = new Random();
    private static String lastKillText = "";

    public static float fov = 70;
    /** Total number of trail points ever added; gives every point a stable id. */
    public static long trailCount;
    public static long lastHit;
    public static boolean crit;
    private static LivingEntity attacked;
    private static float zoom = 1;
    private static long zoomTime, lastKillMessage;
    private static boolean onGround, accountRestored;
    private static final Set<Integer> held = new HashSet<>();

    private static boolean down(Minecraft mc, int key) {
        return GLFW.glfwGetKey(mc.getWindow().handle(), key) == GLFW.GLFW_PRESS;
    }

    private static boolean pressed(int code, boolean down) {
        if (!down) {
            held.remove(code);
            return false;
        }
        return held.add(code);
    }

    /** Red flash strength 0..1: the entity we hit, or any entity in its hurt animation. */
    public static float hurt(LivingEntity e) {
        float own = e == attacked ? 1f - (System.currentTimeMillis() - lastHit) / 500f : 0f;
        return Math.clamp(Math.max(own, e.hurtTime / 10f), 0f, 1f);
    }

    public static LivingEntity attacked() { return attacked; }

    public static void attack(LivingEntity entity) {
        var p = Minecraft.getInstance().player;
        crit = p != null && p.getAttackStrengthScale(0.5f) > 0.9f && p.fallDistance > 0 && !p.onGround()
                && !p.onClimbable() && !p.isInWater() && !p.isPassenger() && !p.isSprinting();
        attacked = entity;
        lastHit = System.currentTimeMillis();
        DamagePop.onAttack(entity, crit);
        SessionStats.onAttack(crit);
    }

    /** Entity under the crosshair, or the one hit within the last three seconds. */
    public static LivingEntity target(Minecraft mc) {
        if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity living && !living.isInvisible()) return living;
        boolean recent = attacked != null && attacked.isAlive() && attacked.level() == mc.level && System.currentTimeMillis() - lastHit < 3000;
        return recent ? attacked : null;
    }

    public static int count(Minecraft mc, Item item) {
        var inventory = mc.player.getInventory();
        int total = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++)
            if (inventory.getItem(i).is(item)) total += inventory.getItem(i).getCount();
        return total;
    }

    /** Called from the camera mixin: applies smooth zoom and remembers the field of view. */
    public static float applyFov(float base) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        float dt = Math.min((now - zoomTime) / 1.0e9f, 0.05f);
        zoomTime = now;
        boolean zooming = Modules.ZOOM.enabled && mc.gui.screen() == null && down(mc, GLFW.GLFW_KEY_C);
        zoom += ((zooming ? Modules.ZOOM.v() : 1) - zoom) * (1 - (float) Math.exp(-14 * dt));
        fov = base / zoom;
        return fov;
    }

    public static void tick(Minecraft mc) {
        Actions.run();
        Optimizer.tick(mc);
        AutoRespawn.tick(mc);
        DeathCoords.tick(mc);
        var screen = mc.gui.screen();
        if (screen instanceof TitleScreen && Overlay.healthy()) {
            if (!accountRestored && !Config.data.account.isEmpty()) Accounts.use(Config.data.account);
            accountRestored = true;
            mc.gui.setScreen(new MenuScreen());
        } else if (screen instanceof MenuScreen && !Overlay.healthy()) {
            mc.gui.setScreen(new TitleScreen());
        }
        boolean shift = pressed(GLFW.GLFW_KEY_RIGHT_SHIFT, down(mc, GLFW.GLFW_KEY_RIGHT_SHIFT));
        if (mc.player == null || mc.level == null) {
            trail.clear();
            waves.clear();
            killEvents.clear();
            DamagePop.clear();
            CrystalFx.clear();
            TotemFx.clear();
            SessionStats.tick(mc);
            Freelook.tick(mc);
            Fullbright.tick(mc);
            attacked = null;
            return;
        }
        if (shift && mc.gui.screen() == null) mc.gui.setScreen(new ClickScreen());
        boolean free = mc.gui.screen() == null;

        AutoCommand.tick(mc);
        AutoSpec.tick(mc);
        AutoSwap.tick(mc);
        ChestFarm.tick(mc);
        CrystalFx.tick();
        TotemFx.tick();
        EnchantGlint.update();
        if (Modules.FAST_PLACE.enabled && free) {
            boolean isBlock = mc.player.getMainHandItem().getItem() instanceof BlockItem
                    || mc.player.getOffhandItem().getItem() instanceof BlockItem;
            if (!Modules.FAST_PLACE.getBool("blocksOnly", true) || isBlock) {
                ((MinecraftAccessor) mc).tril$setRightClickDelay(Modules.FAST_PLACE.getInt("delay", 0));
            }
        }
        QuickCoords.tick(mc);
        DamagePop.tick(mc);
        SessionStats.tick(mc);
        Freelook.tick(mc);
        Fullbright.tick(mc);
        ElytraSwap.tick(mc);
        MiddleClickPearl.tick(mc);

        if (Modules.SPRINT.enabled && free && mc.options.keyUp.isDown()) mc.options.keySprint.setDown(true);

        if (onGround && !mc.player.onGround() && mc.player.getDeltaMovement().y > 0)
            waves.add(new Wave(new Vec3(mc.player.xo, mc.player.yo + 0.02, mc.player.zo), System.currentTimeMillis()));
        onGround = mc.player.onGround();
        while (waves.size() > 8) waves.poll();

        trail.add(mc.player.position().add(0, 0.15, 0));
        trailCount++;
        while (trail.size() > (int) Modules.TRAIL.v()) trail.poll();

        long now = System.currentTimeMillis();
        killEvents.removeIf(e -> now - e.born > 3600);

        int[] keys = {GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_V};
        for (int i = 0; i < keys.length; i++) {
            if (!pressed(keys[i], down(mc, keys[i])) || !free || !Modules.BINDS.enabled) continue;
            for (int slot = 0; slot < 9; slot++)
                if (mc.player.getInventory().getItem(slot).is(BIND_ITEMS[i])) {
                    mc.player.getInventory().setSelectedSlot(slot);
                    break;
                }
        }

        boolean middle = GLFW.glfwGetMouseButton(mc.getWindow().handle(), GLFW.GLFW_MOUSE_BUTTON_MIDDLE) == GLFW.GLFW_PRESS;
        boolean shared = Modules.PEARL.enabled && Modules.PEARL.get("bind").index() == GLFW.GLFW_MOUSE_BUTTON_MIDDLE;
        if (pressed(-2, middle) && free && Modules.FRIENDS.enabled && (!shared || MiddleClickPearl.friendClick(mc))
                && target(mc) instanceof Player friend) {
            String name = friend.getName().getString();
            boolean added = Config.data.friends.add(name);
            if (!added) Config.data.friends.remove(name);
            Hud.notify((added ? "+ " : "- ") + NameProtect.apply(name));
            Config.save();
        }

        if (attacked != null && attacked.isDeadOrDying()) {
            boolean recentHit = now - lastHit < 4000;
            if (recentHit) { SessionStats.onKill(attacked instanceof Player); KillSound.play(attacked instanceof Player); }
            if (recentHit && Modules.KILL_EFFECT.enabled) {
                killEvents.add(new KillEvent(attacked.position(), now, Modules.KILL_EFFECT.getInt("mode", 0)));
                while (killEvents.size() > 6) killEvents.poll();
            }
            if (recentHit && Modules.KILL_MESSAGE.enabled && attacked instanceof Player targetPlayer && now - lastKillMessage > 3500) {
                String victim = targetPlayer.getName().getString();
                boolean isFriend = Config.data.friends.contains(victim);
                if (!(Modules.KILL_MESSAGE.getBool("no_friends", true) && isFriend)) {
                    String msg = buildKillMessage(victim);
                    if (!msg.isEmpty()) {
                        mc.player.connection.sendChat(msg);
                        lastKillMessage = now;
                    }
                }
            }
            attacked = null;
        }
    }

    private static String buildKillMessage(String victimName) {
        int mode = Modules.KILL_MESSAGE.getInt("mode", 0);
        if (mode == 2) {
            String template = Modules.KILL_MESSAGE.getText("custom", "gg {name}! | TrilVisuals").trim();
            return template.replace("{name}", victimName);
        }
        String[] pool = mode == 1 ? FLEX_KILL : CLASSIC_KILL;
        String chosen = pool[RNG.nextInt(pool.length)];
        if (pool.length > 1 && chosen.equals(lastKillText)) {
            chosen = pool[(RNG.nextInt(pool.length - 1) + 1 + java.util.Arrays.asList(pool).indexOf(chosen)) % pool.length];
        }
        lastKillText = chosen;
        return chosen;
    }
}
