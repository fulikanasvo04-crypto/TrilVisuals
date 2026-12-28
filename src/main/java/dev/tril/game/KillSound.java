package dev.tril.game;

import dev.tril.modules.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** Plays a configurable UI kill feedback sound without requiring external audio assets. */
public final class KillSound {
    private KillSound() {}

    public static void play(boolean isPlayer) {
        if (!Modules.KILL_SOUND.enabled) return;
        if (Modules.KILL_SOUND.getBool("playersOnly", false) && !isPlayer) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getSoundManager() == null) return;

        SoundEvent event = switch (Modules.KILL_SOUND.getInt("sound", 0)) {
            case 1 -> SoundEvents.NOTE_BLOCK_BELL.value();
            case 2 -> SoundEvents.AMETHYST_BLOCK_CHIME;
            case 3 -> SoundEvents.TRIDENT_RETURN;
            case 4 -> SoundEvents.ANVIL_LAND;
            case 5 -> SoundEvents.GLASS_BREAK;
            default -> SoundEvents.EXPERIENCE_ORB_PICKUP;
        };
        float vol = Math.clamp(Modules.KILL_SOUND.getFloat("volume", 80f) / 100f, 0f, 1f);
        if (vol <= 0.001f) return;
        float pitch = Math.clamp(Modules.KILL_SOUND.getFloat("pitch", 1.15f), 0.5f, 2.0f);
        mc.getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, vol));
    }
}
