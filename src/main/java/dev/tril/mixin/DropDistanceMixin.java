package dev.tril.mixin;

import dev.tril.modules.Modules;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public class DropDistanceMixin {
    @Inject(method = "shouldRenderAtSqrDistance", at = @At("HEAD"), cancellable = true)
    private void tril$dropDistance(double squared, CallbackInfoReturnable<Boolean> cir) {
        if (!Modules.OPTIMIZATION.enabled || !((Object) this instanceof ItemEntity)) return;
        float limit = Modules.OPTIMIZATION.get("drops").value;
        if (squared > limit * limit) cir.setReturnValue(false);
    }
}
