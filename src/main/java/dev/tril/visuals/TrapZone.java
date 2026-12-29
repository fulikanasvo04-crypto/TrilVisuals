package dev.tril.visuals;

import dev.tril.config.Config;
import dev.tril.game.Game;
import dev.tril.modules.Module;
import dev.tril.modules.Modules;
import dev.tril.render.Canvas;
import dev.tril.render.VisualFx;
import dev.tril.ui.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/** Block aligned zone of a trap item; turns green when an enemy is inside. */
public final class TrapZone {
    private static final int READY = 0xFF39FF6A;
    private static final int[][] FACES = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};
    private static final int[][] EDGES = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
    private static float ready;

    public static void draw(Canvas c, Minecraft mc, float dt) {
        Module m = Modules.TRAP_ZONE;
        if (!m.enabled || mc.player == null || mc.level == null
                || !matches(m, mc.player.getMainHandItem()) && !matches(m, mc.player.getOffhandItem())) {
            ready = 0;
            return;
        }
        WorldDraw.update(c, mc);
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);

        LivingEntity center = mc.player;
        if (m.getInt("center", 0) == 1) {
            LivingEntity target = Game.target(mc);
            if (target != null && !isFriend(target)) center = target;
        }
        int size = m.getInt("size", 0) == 0 ? 3 : 5;
        Vec3 at = center.getPosition(pt);
        double x = Math.floor(at.x) - size / 2, y = Math.floor(at.y) - (size == 5 ? 1 : 0), z = Math.floor(at.z) - size / 2;
        AABB zone = new AABB(x, y, z, x + size, y + size, z + size);

        boolean inside = false;
        for (Player p : mc.level.players()) {
            if (p != mc.player && p.isAlive() && !p.isSpectator() && !isFriend(p) && zone.intersects(p.getBoundingBox())) {
                inside = true;
                break;
            }
        }
        ready += ((inside ? 1 : 0) - ready) * (1 - (float) Math.exp(-12 * dt));

        int from = VisualFx.lerp(Config.from(), READY, ready), to = VisualFx.lerp(Config.to(), READY, ready);
        Vec3[] v = new Vec3[8];
        for (int i = 0; i < 8; i++)
            v[i] = new Vec3((i & 1) == 0 ? zone.minX : zone.maxX, (i & 2) == 0 ? zone.minY : zone.maxY, (i & 4) == 0 ? zone.minZ : zone.maxZ);

        for (int[] f : FACES) WorldDraw.quad(c, VisualFx.fade(from, 0.05f + 0.04f * ready), v[f[0]], v[f[1]], v[f[2]], v[f[3]]);
        c.additive(true);
        for (int[] e : EDGES) WorldDraw.line(c, v[e[0]], v[e[1]], 1.6f, e[0] < 2 ? from : to, 0.9f);
        c.additive(false);

        if (inside) WorldDraw.badge(c, c.width / 2, c.height * 0.60f, Text.t("МОЖНО ЮЗАТЬ", "READY TO USE"), "", READY);
    }

    private static boolean isFriend(LivingEntity e) {
        return e instanceof Player && Config.data.friends.contains(e.getName().getString());
    }

    private static boolean matches(Module m, ItemStack stack) {
        if (stack.isEmpty()) return false;
        return switch (m.getInt("item", 0)) {
            case 0 -> stack.is(Items.NETHERITE_SCRAP);
            case 1 -> stack.getItem() instanceof BlockItem block && block.getBlock() instanceof AbstractSkullBlock;
            default -> {
                String query = m.getText("name", "").trim().toLowerCase(Locale.ROOT);
                yield !query.isEmpty() && stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(query);
            }
        };
    }
}
