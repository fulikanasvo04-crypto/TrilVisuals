package dev.tril.mixin;

import dev.tril.game.Game;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
public class CameraMixin {
    @Inject(method = "calculateFov(F)F", at = @At("RETURN"), cancellable = true)
    private void tril$zoom(float partialTick, CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(Game.applyFov(cir.getReturnValueF()));
    }
}
