package dev.tril;

import dev.tril.config.Config;
import dev.tril.modules.Module;
import dev.tril.modules.Modules;
import dev.tril.render.Canvas;
import dev.tril.render.VisualFx;
import dev.tril.ui.Hud;
import dev.tril.ui.Overlay;
import dev.tril.ui.Text;
import dev.tril.visuals.WorldDraw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** FunTime helper: consumable binds, pearl trajectory, item zones and cooldowns. */
public final class FtHelper {
    private enum Kind {
        DUST("dust", "явная пыль", Items.SUGAR, "Явная пыль", "Revealing dust"),
        DISORIENT("disorient", "дезориентаци", Items.ENDER_EYE, "Дезориентация", "Disorientation"),
        TRAP("trap", "трапка", Items.NETHERITE_SCRAP, "Трапка", "Trap"),
        PLAST("plast", "пласт", Items.DRIED_KELP, "Пласт", "Layer"),
        PEARL(null, "эндер-перл", Items.ENDER_PEARL, "Перл", "Pearl");

        final String bind, query, ru, en;
        final Item item;

        Kind(String bind, String query, Item item, String ru, String en) {
            this.bind = bind;
            this.query = query;
            this.item = item;
            this.ru = ru;
            this.en = en;
        }

        boolean matches(ItemStack stack) {
            return !stack.isEmpty() && (stack.is(item) || named(stack));
        }

        boolean named(ItemStack stack) {
            return !stack.isEmpty() && clean(stack.getHoverName().getString()).toLowerCase(Locale.ROOT).contains(query);
        }
    }

    private enum State { IDLE, USE, RESTORE }

    private record Path(List<Vec3> points, Direction.Axis face, double ticks) {}

    private static final Kind[] KINDS = Kind.values();
    private static final double GRAVITY = 0.03, AIR_DRAG = 0.99, WATER_DRAG = 0.8, SPEED = 1.5;
    private static final int MAX_TICKS = 200;
    private static final int READY = 0xFF39FF6A;
    private static final float TILE = 22, GAP = 6;
    private static final int TILE_COLOR = 0xFF22242C;
    private static final int[][] FACES = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};
    private static final int[][] EDGES = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
    private static final Vec3 X = new Vec3(1, 0, 0), Z = new Vec3(0, 0, 1);

    private static final boolean[] wasDown = new boolean[KINDS.length];
    private static Kind requested, using;
    private static State state = State.IDLE;
    private static int slot, previous, swapSlot = -1, wait;

    private static final ItemStack[] icons = new ItemStack[KINDS.length];
    private static final boolean[] drawn = new boolean[KINDS.length];
    private static final float[] iconX = new float[KINDS.length], iconY = new float[KINDS.length];
    private static final float[] lastPct = new float[KINDS.length], total = new float[KINDS.length];
    private static final long[] lastTime = new long[KINDS.length];
    private static boolean fresh;
    private static float trapReady, zoneActive;

    private FtHelper() {}

    static String clean(String text) {
        return text.replaceAll("§.", "").trim();
    }

    static boolean keyDown(Minecraft mc, int code) {
        if (code <= 0 || mc.getWindow() == null) return false;
        long window = mc.getWindow().handle();
        return code <= GLFW.GLFW_MOUSE_BUTTON_LAST
                ? GLFW.glfwGetMouseButton(window, code) == GLFW.GLFW_PRESS
                : GLFW.glfwGetKey(window, code) == GLFW.GLFW_PRESS;
    }

    // ── binds ──────────────────────────────────────────────────────────────

    public static void poll(Minecraft mc) {
        Module m = Modules.FT_HELPER;
        for (Kind kind : KINDS) {
            if (kind.bind == null) continue;
            boolean down = keyDown(mc, m.get(kind.bind).index());
            if (down && !wasDown[kind.ordinal()] && m.enabled && mc.player != null && mc.gui.screen() == null)
                requested = kind;
            wasDown[kind.ordinal()] = down;
        }
    }

    public static void tick(Minecraft mc) {
        poll(mc);
        if (mc.player == null || mc.gameMode == null || !mc.player.isAlive()) {
            state = State.IDLE;
            swapSlot = -1;
            requested = null;
            return;
        }
        if (requested != null) {
            if (state == State.IDLE) start(mc, requested);
            requested = null;
        }
        if (state == State.IDLE || wait-- > 0) return;

        var inventory = mc.player.getInventory();
        if (state == State.USE) {
            if (mc.gui.screen() == null && inventory.getSelectedSlot() == slot && using.matches(inventory.getItem(slot))) {
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                say(Text.t("Использована ", "Used ") + Text.t(using.ru, using.en));
            }
            state = State.RESTORE;
            wait = Modules.FT_HELPER.getInt("back", 1) - 1;
            return;
        }
        if (swapSlot >= 0) {
            // the swap back needs the player inventory menu; wait while a container is open
            if (mc.player.containerMenu != mc.player.inventoryMenu) return;
            swap(mc, swapSlot, slot);
            swapSlot = -1;
        } else if (inventory.getSelectedSlot() == slot) {
            inventory.setSelectedSlot(previous);
        }
        state = State.IDLE;
    }

    private static int find(Minecraft mc, Kind kind) {
        var inventory = mc.player.getInventory();
        // a renamed server item wins over a plain vanilla one
        for (int i = 0; i < 36; i++) if (kind.named(inventory.getItem(i))) return i;
        for (int i = 0; i < 36; i++) if (kind.matches(inventory.getItem(i))) return i;
        return -1;
    }

    private static void start(Minecraft mc, Kind kind) {
        if (mc.gui.screen() != null || mc.player.containerMenu != mc.player.inventoryMenu) return;
        int found = find(mc, kind);
        if (found < 0) {
            say(Text.t("Нет предмета!", "No item!"));
            return;
        }
        var inventory = mc.player.getInventory();
        if (mc.player.getCooldowns().getCooldownPercent(inventory.getItem(found), 0) > 0) {
            say(Text.t(kind.ru, kind.en) + Text.t(": перезарядка", ": on cooldown"));
            return;
        }
        previous = inventory.getSelectedSlot();
        if (found < 9) {
            slot = found;
            swapSlot = -1;
            inventory.setSelectedSlot(found);
        } else {
            if (!mc.player.inventoryMenu.getCarried().isEmpty()) return;
            slot = previous;
            swapSlot = found;
            swap(mc, found, slot);
        }
        using = kind;
        state = State.USE;
        wait = 0;
    }

    private static void swap(Minecraft mc, int inventorySlot, int hotbarSlot) {
        mc.gameMode.handleContainerInput(mc.player.inventoryMenu.containerId, inventorySlot, hotbarSlot,
                ContainerInput.SWAP, mc.player);
    }

    private static void say(String text) {
        if (Modules.FT_HELPER.getBool("notify", true)) Hud.notify(text);
    }

    // ── world and HUD ──────────────────────────────────────────────────────

    public static void draw(Canvas c, Minecraft mc, float dt) {
        Module m = Modules.FT_HELPER;
        if (!m.enabled || mc.player == null || mc.level == null) {
            fresh = false;
            return;
        }
        WorldDraw.update(c, mc);
        if (m.getBool("trajectory", true)) trajectories(c, mc);
        if (m.getBool("trapzone", true)) trapZone(c, mc, dt);
        if (m.getBool("disozone", true)) actionZone(c, mc, dt);
        if (m.getBool("cooldowns", true)) cooldowns(c, mc);
        else fresh = false;
    }

    private static boolean holding(Minecraft mc, Kind first, Kind second) {
        ItemStack main = mc.player.getMainHandItem(), off = mc.player.getOffhandItem();
        return first.matches(main) || first.matches(off) || second.matches(main) || second.matches(off);
    }

    private static boolean enemy(Minecraft mc, Player p) {
        return p != mc.player && p.isAlive() && !p.isSpectator()
                && !Config.data.friends.contains(p.getName().getString());
    }

    private static void trapZone(Canvas c, Minecraft mc, float dt) {
        if (!holding(mc, Kind.TRAP, Kind.PLAST)) {
            trapReady = 0;
            return;
        }
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        int size = Modules.FT_HELPER.getInt("size", 0) == 0 ? 3 : 5;
        Vec3 at = mc.player.getPosition(pt);
        double x = Math.floor(at.x) - size / 2, y = Math.floor(at.y) - (size == 5 ? 1 : 0), z = Math.floor(at.z) - size / 2;
        AABB zone = new AABB(x, y, z, x + size, y + size, z + size);

        boolean inside = false;
        for (Player p : mc.level.players()) {
            if (enemy(mc, p) && zone.intersects(p.getBoundingBox())) {
                inside = true;
                break;
            }
        }
        trapReady += ((inside ? 1 : 0) - trapReady) * (1 - (float) Math.exp(-12 * dt));

        int from = VisualFx.lerp(Config.from(), READY, trapReady), to = VisualFx.lerp(Config.to(), READY, trapReady);
        Vec3[] v = new Vec3[8];
        for (int i = 0; i < 8; i++)
            v[i] = new Vec3((i & 1) == 0 ? zone.minX : zone.maxX, (i & 2) == 0 ? zone.minY : zone.maxY,
                    (i & 4) == 0 ? zone.minZ : zone.maxZ);

        for (int[] f : FACES)
            WorldDraw.quad(c, VisualFx.fade(from, 0.05f + 0.04f * trapReady), v[f[0]], v[f[1]], v[f[2]], v[f[3]]);
        c.additive(true);
        for (int[] e : EDGES) WorldDraw.line(c, v[e[0]], v[e[1]], 1.6f, e[0] < 2 ? from : to, 0.9f);
        c.additive(false);

        if (inside) WorldDraw.badge(c, c.width / 2, c.height * 0.60f, Text.t("МОЖНО ЮЗАТЬ", "READY TO USE"), "", READY);
    }

    private static void actionZone(Canvas c, Minecraft mc, float dt) {
        if (!holding(mc, Kind.DISORIENT, Kind.DUST)) {
            zoneActive = 0;
            return;
        }
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        double radius = Modules.FT_HELPER.getFloat("radius", 10);
        Vec3 feet = mc.player.getPosition(pt);

        int count = 0;
        for (Player p : mc.level.players())
            if (enemy(mc, p) && p.getPosition(pt).distanceTo(feet) <= radius) count++;
        zoneActive += ((count == 0 ? 0 : 1) - zoneActive) * (1 - (float) Math.exp(-10 * dt));

        double time = (System.currentTimeMillis() % 1_000_000) / 1000.0;
        float pulse = (float) (0.5 + 0.5 * Math.sin(time * (3 + 3 * zoneActive)));
        int bright = VisualFx.lerp(Config.accent(), 0xFFFF3B6B, zoneActive);
        int from = VisualFx.lerp(Config.from(), bright, zoneActive), to = VisualFx.lerp(Config.to(), bright, zoneActive);
        float alpha = 0.6f + 0.25f * zoneActive + 0.15f * pulse;
        Vec3 ground = feet.add(0, 0.08, 0);

        c.additive(true);
        WorldDraw.circle(c, ground, X, Z, radius, 1.8f + 1.2f * zoneActive + 0.6f * pulse, to, alpha);
        float wave = (float) ((time * 0.7) % 1.0);
        WorldDraw.circle(c, ground, X, Z, radius * wave, 1.2f, from, 0.55f * (1 - wave));
        c.additive(false);

        if (count > 0)
            WorldDraw.badge(c, c.width / 2, c.height * 0.66f, Text.t("В ЗОНЕ ДЕЙСТВИЯ", "IN RANGE"),
                    Text.t("Целей: ", "Targets: ") + count, bright);
    }

    private static void trajectories(Canvas c, Minecraft mc) {
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        List<LivingEntity> targets = new ArrayList<>();
        List<Entity> pearls = new ArrayList<>();
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity.getType().getDescriptionId().equals("entity.minecraft.ender_pearl")) pearls.add(entity);
            else if (entity instanceof LivingEntity living && living != mc.player && living.isAlive()
                    && !living.isSpectator()) targets.add(living);
        }

        boolean main = mc.player.getMainHandItem().is(Items.ENDER_PEARL);
        if (main || mc.player.getOffhandItem().is(Items.ENDER_PEARL)) {
            Vec3 start = mc.player.getEyePosition(pt).add(0, -0.1, 0);
            Vec3 look = mc.player.getViewVector(pt);
            Vec3 motion = new Vec3(mc.player.getX() - mc.player.xOld,
                    mc.player.onGround() ? 0 : mc.player.getY() - mc.player.yOld,
                    mc.player.getZ() - mc.player.zOld);
            Path path = simulate(mc, start, look.scale(SPEED).add(motion), targets);
            // shift the first points towards the hand, so the line does not start inside the crosshair
            Vec3 side = new Vec3(-look.z, 0, look.x).normalize().scale(main ? 0.25 : -0.25).add(0, -0.15, 0);
            for (int i = 0; i < Math.min(8, path.points.size() - 1); i++)
                path.points.set(i, path.points.get(i).add(side.scale(1 - i / 8.0)));
            render(c, path);
        }

        for (Entity pearl : pearls) {
            Vec3 velocity = pearl.getDeltaMovement();
            if (velocity.lengthSqr() > 0.001) render(c, simulate(mc, pearl.getPosition(pt), velocity, targets));
        }
    }

    private static Path simulate(Minecraft mc, Vec3 pos, Vec3 velocity, List<LivingEntity> targets) {
        List<Vec3> points = new ArrayList<>();
        points.add(pos);
        for (int tick = 0; tick < MAX_TICKS; tick++) {
            boolean water = mc.level.getFluidState(BlockPos.containing(pos)).is(FluidTags.WATER);
            velocity = velocity.add(0, -GRAVITY, 0).scale(water ? WATER_DRAG : AIR_DRAG);
            Vec3 next = pos.add(velocity);
            BlockHitResult block = mc.level.clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, mc.player));
            Vec3 hit = null;
            Direction.Axis face = Direction.Axis.Y;
            if (block.getType() != HitResult.Type.MISS) {
                hit = block.getLocation();
                face = block.getDirection().getAxis();
            }
            for (LivingEntity target : targets) {
                Optional<Vec3> at = target.getBoundingBox().inflate(0.3).clip(pos, next);
                if (at.isPresent() && (hit == null || pos.distanceToSqr(at.get()) < pos.distanceToSqr(hit))) {
                    hit = at.get();
                    face = Direction.Axis.Y;
                }
            }
            if (hit != null) {
                points.add(hit);
                return new Path(points, face, tick + pos.distanceTo(hit) / Math.max(1.0e-6, velocity.length()));
            }
            points.add(next);
            pos = next;
            if (pos.y < mc.level.getMinY() - 16) break;
        }
        return new Path(points, null, 0);
    }

    private static void render(Canvas c, Path path) {
        int last = path.points.size() - 1;
        float width = Modules.FT_HELPER.getFloat("width", 2f);
        c.additive(true);
        for (int i = 0; i < last; i += 4) {
            int color = VisualFx.lerp(Config.from(), Config.to(), i / (float) last);
            WorldDraw.path(c, path.points, i, Math.min(last, i + 4), width, color, 0.9f);
        }
        if (path.face == null) {
            c.additive(false);
            return;
        }
        Vec3 end = path.points.get(last);
        Vec3 a = path.face == Direction.Axis.X ? new Vec3(0, 1, 0) : X;
        Vec3 b = path.face == Direction.Axis.Z ? new Vec3(0, 1, 0) : Z;
        float pulse = (float) (0.5 + 0.5 * Math.sin(System.nanoTime() / 2.0e8));
        WorldDraw.circle(c, end, a, b, 0.55 + 0.08 * pulse, width, Config.to(), 0.95f);
        WorldDraw.circle(c, end, a, b, 0.25, width * 0.7f, Config.from(), 0.8f);
        c.additive(false);

        float[] screen = WorldDraw.project(end.add(0, 0.45, 0));
        if (screen == null) return;
        String time = String.format(Locale.ROOT, "%.1f %s", path.ticks / 20.0, Text.t("с", "s"));
        float w = c.textWidth(time, 10, true) + 14;
        c.rect(screen[0] - w / 2, screen[1] - 18, w, 16, 6, Canvas.GRAPHITE);
        c.roundedOutline(screen[0] - w / 2, screen[1] - 18, w, 16, 6, 1, Config.accent());
        c.centered(time, screen[0], screen[1] - 9.5f, 10, true, Canvas.TEXT);
    }

    // ── cooldown widget ────────────────────────────────────────────────────

    public static boolean needsSnapshot() { return fresh; }

    /** Item icons are drawn by the GUI layer; the overlay copies them back on top of its card. */
    public static void hudPass(GuiGraphicsExtractor graphics) {
        Minecraft mc = Minecraft.getInstance();
        Module m = Modules.FT_HELPER;
        fresh = false;
        if (!m.enabled || !m.getBool("cooldowns", true) || !Overlay.healthy() || mc.player == null
                || mc.gui.screen() != null) return;
        // overlay units -> GUI units
        float scale = Math.max(1, Math.min(mc.getWindow().getHeight() / 540f, mc.getWindow().getWidth() / 800f));
        float toGui = scale / mc.getWindow().getGuiScale();
        var pose = graphics.pose();
        for (int i = 0; i < KINDS.length; i++) {
            drawn[i] = icons[i] != null;
            if (!drawn[i]) continue;
            pose.pushMatrix();
            pose.translate(iconX[i] * toGui, iconY[i] * toGui);
            pose.scale(TILE * toGui / 20f, TILE * toGui / 20f);
            graphics.fill(0, 0, 20, 20, TILE_COLOR);
            graphics.item(icons[i], 2, 2);
            pose.popMatrix();
            fresh = true;
        }
    }

    private static void cooldowns(Canvas c, Minecraft mc) {
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        long now = System.currentTimeMillis();
        float[] pct = new float[KINDS.length];
        int shown = 0;
        for (int i = 0; i < KINDS.length; i++) {
            int found = find(mc, KINDS[i]);
            ItemStack stack = found >= 0 ? mc.player.getInventory().getItem(found) : mc.player.getOffhandItem();
            pct[i] = KINDS[i].matches(stack) ? mc.player.getCooldowns().getCooldownPercent(stack, partial) : 0;
            if (pct[i] > 0.001f) {
                icons[i] = stack.copy();
                shown++;
            } else {
                icons[i] = null;
                lastTime[i] = 0;
                total[i] = 0;
            }
        }
        if (shown == 0) return;

        float w = shown * (TILE + GAP) + GAP, h = TILE + GAP * 2 + 11;
        float x = 8, y = c.height * 0.5f - h / 2;
        c.panel(x, y, w, h);
        float tx = x + GAP;
        for (int i = 0; i < KINDS.length; i++) {
            if (icons[i] == null) continue;
            float ty = y + GAP;
            c.rect(tx, ty, TILE, TILE, 5, TILE_COLOR);
            if (fresh && drawn[i]) c.stamp(iconX[i], iconY[i], TILE, tx, ty, TILE, 5);
            iconX[i] = tx;
            iconY[i] = ty;
            c.rect(tx, ty + TILE - 2, TILE * pct[i], 2, 1, Config.accent());
            float seconds = seconds(i, pct[i], now);
            String text = seconds > 0 ? String.format(Locale.ROOT, seconds < 10 ? "%.1f" : "%.0f", seconds) : "…";
            c.centered(text, tx + TILE / 2, ty + TILE + 7, 9, true, Canvas.TEXT);
            tx += TILE + GAP;
        }
    }

    /** The client only gets a fraction, so the duration is estimated from how fast it drops. */
    private static float seconds(int i, float pct, long now) {
        if (lastTime[i] == 0 || pct > lastPct[i] + 0.05f) {
            lastPct[i] = pct;
            lastTime[i] = now;
            total[i] = 0;
        }
        float passed = (now - lastTime[i]) / 1000f, dropped = lastPct[i] - pct;
        if (passed >= 0.2f && dropped > 0.002f) {
            float estimate = passed / dropped;
            total[i] = total[i] <= 0 ? estimate : total[i] * 0.8f + estimate * 0.2f;
            lastPct[i] = pct;
            lastTime[i] = now;
        }
        return total[i] > 0 ? pct * total[i] : 0;
    }
}
