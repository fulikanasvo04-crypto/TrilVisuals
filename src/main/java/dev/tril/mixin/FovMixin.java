package dev.tril.mixin;

import dev.tril.game.Game;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public class FovMixin {
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void tril$zoom(CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(Game.applyFov(cir.getReturnValueF()));
    }
}
