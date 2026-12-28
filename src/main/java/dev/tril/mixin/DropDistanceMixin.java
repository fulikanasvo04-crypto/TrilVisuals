package dev.tril.mixin;

import dev.tril.game.NoRender;
import dev.tril.game.Optimizer;
import dev.tril.modules.Modules;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Weak-PC culling for drops, falling blocks, non-hologram armor stands, and distant mobs.
 * Enemy players are NEVER culled here so PvP visibility stays at 100%.
 */
@Mixin(Entity.class)
public class DropDistanceMixin {
    @Inject(method = "shouldRenderAtSqrDistance", at = @At("HEAD"), cancellable = true)
    private void tril$entityOptimization(double squared, CallbackInfoReturnable<Boolean> cir) {
        Object self = this;
        if (self instanceof FallingBlockEntity && NoRender.on("falling")
                || self instanceof ItemEntity && NoRender.on("items")) {
            cir.setReturnValue(false);
            return;
        }
        if (!Modules.OPTIMIZATION.enabled) return;

        // Always keep enemy players visible at full render distance
        if (self instanceof Player) return;

        // Skip falling sand/gravel and decorative ArmorStands (keep hologram stands that have custom text)
        if (Optimizer.on("falling")) {
            if (self instanceof FallingBlockEntity) {
                cir.setReturnValue(false);
                return;
            }
            if (self instanceof ArmorStand stand && !stand.hasCustomName()) {
                cir.setReturnValue(false);
                return;
            }
        }

        if (self instanceof ItemEntity) {
            float limit = Modules.OPTIMIZATION.getFloat("drops", 32f);
            if (squared > limit * limit) cir.setReturnValue(false);
            return;
        }

        if (self instanceof Mob) {
            float limit = Modules.OPTIMIZATION.getFloat("entities", 48f);
            if (squared > limit * limit) cir.setReturnValue(false);
        }
    }
}
