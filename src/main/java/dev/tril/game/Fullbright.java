package dev.tril.game;

import dev.tril.modules.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/**
 * Client-side Fullbright using a silent infinite Night Vision effect
 * (no particles, no HUD icon, no flicker) so it works across 26.2,
 * Sodium, and shaders without fragile LightTexture mixins.
 */
public final class Fullbright {
    private static boolean appliedByUs;

    private Fullbright() {}

    public static boolean isSilent(MobEffectInstance e) {
        return appliedByUs && e != null && e.getEffect() == MobEffects.NIGHT_VISION && e.isInfiniteDuration();
    }

    public static boolean screenBoost() {
        return Modules.FULLBRIGHT.enabled && Modules.FULLBRIGHT.getInt("mode", 0) == 1;
    }

    public static float boostAlpha() {
        return Modules.FULLBRIGHT.getFloat("boost", 14f) / 100f;
    }

    static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            appliedByUs = false;
            return;
        }
        MobEffectInstance existing = mc.player.getEffect(MobEffects.NIGHT_VISION);
        if (Modules.FULLBRIGHT.enabled) {
            if (existing == null) {
                mc.player.addEffect(new MobEffectInstance(
                        MobEffects.NIGHT_VISION,
                        MobEffectInstance.INFINITE_DURATION,
                        0,
                        false, // ambient
                        false, // visible particles
                        false  // showIcon
                ));
                appliedByUs = true;
            }
        } else if (appliedByUs) {
            if (existing != null && existing.isInfiniteDuration()) {
                mc.player.removeEffect(MobEffects.NIGHT_VISION);
            }
            appliedByUs = false;
        }
    }
}
