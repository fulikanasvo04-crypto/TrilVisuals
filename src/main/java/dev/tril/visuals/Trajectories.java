package dev.tril.visuals;

import dev.tril.config.Config;
import dev.tril.modules.Modules;
import dev.tril.render.Canvas;
import dev.tril.render.VisualFx;
import dev.tril.ui.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Predicted flight path of held and airborne ender pearls. */
public final class Trajectories {
    private static final double GRAVITY = 0.03, AIR_DRAG = 0.99, WATER_DRAG = 0.8, SPEED = 1.5;
    private static final int MAX_TICKS = 200;

    private record Path(List<Vec3> points, Direction.Axis face, double ticks) {}

    public static void draw(Canvas c, Minecraft mc) {
        if (!Modules.TRAJECTORIES.enabled || mc.player == null || mc.level == null) return;
        WorldDraw.update(c, mc);
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);

        List<LivingEntity> targets = new ArrayList<>();
        List<Entity> pearls = new ArrayList<>();
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity.getType().getDescriptionId().equals("entity.minecraft.ender_pearl")) pearls.add(entity);
            else if (entity instanceof LivingEntity living && living != mc.player && living.isAlive() && !living.isSpectator()) targets.add(living);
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

        if (!Modules.TRAJECTORIES.getBool("flying", true)) return;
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
            BlockHitResult block = mc.level.clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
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
        float width = Modules.TRAJECTORIES.getFloat("width", 2f);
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
        Vec3 a = path.face == Direction.Axis.X ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 b = path.face == Direction.Axis.Z ? new Vec3(0, 1, 0) : new Vec3(0, 0, 1);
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
}
