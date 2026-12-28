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
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Disables heavy vanilla particles and culls off-screen/distant ones while optionally keeping combat crit particles. */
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
        boolean keepCrit = Optimizer.on("keep_crits") && particle instanceof CritParticle;
        if (Optimizer.on("particles")) {
            if (!keepCrit) {
                ci.cancel();
                return;
            }
        }
        // Frustum & distance culling for particles behind the player or far away
        if (Modules.OPTIMIZATION.enabled && !keepCrit && particle != null) {
            AABB bb = particle.getBoundingBox();
            if (bb != null && Optimizer.shouldCullParticle(
                    (bb.minX + bb.maxX) * 0.5,
                    (bb.minY + bb.maxY) * 0.5,
                    (bb.minZ + bb.maxZ) * 0.5)) {
                ci.cancel();
            }
        }
    }
}
