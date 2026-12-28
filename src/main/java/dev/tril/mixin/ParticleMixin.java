package dev.tril.mixin;

import dev.tril.game.CrystalFx;
import dev.tril.game.NoRender;
import dev.tril.game.Optimizer;
import dev.tril.modules.Modules;
import net.minecraft.client.particle.CritParticle;
import net.minecraft.client.particle.ExplodeParticle;
import net.minecraft.client.particle.HugeExplosionParticle;
import net.minecraft.client.particle.HugeExplosionSeedParticle;
import net.minecraft.client.particle.LargeSmokeParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.SmokeParticle;
import net.minecraft.client.particle.TotemParticle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Disables heavy vanilla particles while optionally keeping combat crit particles for PvP feedback. */
@Mixin(ParticleEngine.class)
public class ParticleMixin {
    @Inject(method = "add(Lnet/minecraft/client/particle/Particle;)V", at = @At("HEAD"), cancellable = true)
    private void tril$noParticles(Particle particle, CallbackInfo ci) {
        boolean hideCrystalSmoke = Modules.CRYSTAL_EFFECT.enabled && Modules.CRYSTAL_EFFECT.getBool("hideVanilla", true);
        boolean hideTotemVanilla = Modules.TOTEM_EFFECTS.enabled && Modules.TOTEM_EFFECTS.getBool("hideVanilla", true);
        if (NoRender.on("particles")
                || (NoRender.on("explosions") || hideCrystalSmoke)
                && (particle instanceof HugeExplosionParticle || particle instanceof HugeExplosionSeedParticle
                || particle instanceof ExplodeParticle)
                || (hideCrystalSmoke && CrystalFx.hasRecentBurst(900)
                && (particle instanceof LargeSmokeParticle || particle instanceof SmokeParticle))
                || (hideTotemVanilla && particle instanceof TotemParticle)) {
            ci.cancel();
            return;
        }
        if (!Optimizer.on("particles")) return;
        if (Optimizer.on("keep_crits") && particle instanceof CritParticle) return;
        ci.cancel();
    }
}
