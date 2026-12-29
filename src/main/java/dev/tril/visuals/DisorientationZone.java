package dev.tril.visuals;

import dev.tril.config.Config;
import dev.tril.modules.Module;
import dev.tril.modules.Modules;
import dev.tril.render.Canvas;
import dev.tril.render.VisualFx;
import dev.tril.ui.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Pulsing radius of a disorientation item with the list of enemies inside it. */
public final class DisorientationZone {
    private static final Vec3 X = new Vec3(1, 0, 0), Y = new Vec3(0, 1, 0), Z = new Vec3(0, 0, 1);
    private static float active;

    public static void draw(Canvas c, Minecraft mc, float dt) {
        Module m = Modules.DISORIENTATION_ZONE;
        if (!m.enabled || mc.player == null || mc.level == null
                || !matches(m, mc.player.getMainHandItem()) && !matches(m, mc.player.getOffhandItem())) {
            active = 0;
            return;
        }
        WorldDraw.update(c, mc);
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        double radius = m.getFloat("radius", 10);
        Vec3 feet = mc.player.getPosition(pt);

        List<String> names = new ArrayList<>();
        for (Player p : mc.level.players()) {
            if (p == mc.player || !p.isAlive() || p.isSpectator()) continue;
            String name = p.getName().getString();
            if (!Config.data.friends.contains(name) && p.getPosition(pt).distanceTo(feet) <= radius) names.add(name);
        }
        active += ((names.isEmpty() ? 0 : 1) - active) * (1 - (float) Math.exp(-10 * dt));

        double time = (System.currentTimeMillis() % 1_000_000) / 1000.0;
        float pulse = (float) (0.5 + 0.5 * Math.sin(time * (3 + 3 * active)));
        int bright = VisualFx.lerp(Config.accent(), 0xFFFF3B6B, active);
        int from = VisualFx.lerp(Config.from(), bright, active), to = VisualFx.lerp(Config.to(), bright, active);
        float alpha = 0.6f + 0.25f * active + 0.15f * pulse;
        Vec3 ground = feet.add(0, 0.08, 0);

        c.additive(true);
        WorldDraw.circle(c, ground, X, Z, radius, 1.8f + 1.2f * active, to, alpha);
        float wave = (float) ((time * 0.7) % 1.0);
        WorldDraw.circle(c, ground, X, Z, radius * wave, 1.2f, from, 0.55f * (1 - wave));
        if (m.getBool("sphere", true)) {
            WorldDraw.circle(c, feet, X, Y, radius, 0.8f, from, 0.25f + 0.15f * pulse);
            WorldDraw.circle(c, feet, Z, Y, radius, 0.8f, from, 0.25f + 0.15f * pulse);
        }
        c.additive(false);

        if (names.isEmpty()) return;
        String list = String.join(", ", names.subList(0, Math.min(4, names.size())));
        if (names.size() > 4) list += " +" + (names.size() - 4);
        WorldDraw.badge(c, c.width / 2, c.height * 0.66f,
                Text.t("В ЗОНЕ ДЕЗОРИЕНТАЦИИ: ", "IN DISORIENTATION ZONE: ") + names.size(), list, bright);
    }

    private static boolean matches(Module m, ItemStack stack) {
        if (stack.isEmpty()) return false;
        return switch (m.getInt("item", 0)) {
            case 0 -> stack.is(Items.ENDER_EYE);
            case 1 -> stack.is(Items.FIREWORK_ROCKET);
            case 2 -> stack.has(DataComponents.JUKEBOX_PLAYABLE);
            default -> {
                String query = m.getText("name", "").trim().toLowerCase(Locale.ROOT);
                yield !query.isEmpty() && stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(query);
            }
        };
    }
}
