package dev.tril.mixin;

import dev.tril.render.HandShader;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @Inject(method = "renderItemInHand", at = @At("HEAD"))
    private void tril$beforeHand(CallbackInfo ci) {
        HandShader.prepare();
    }

    @Inject(method = "renderLevel", at = @At("TAIL"))
    private void tril$afterLevel(CallbackInfo ci) {
        HandShader.apply();
    }
}
