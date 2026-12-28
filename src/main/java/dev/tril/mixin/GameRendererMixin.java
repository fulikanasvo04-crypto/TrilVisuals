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
        dev.tril.render.WorldShader.apply();
        HandShader.apply();
    }

    @Inject(method = "displayItemActivation", at = @At("HEAD"), cancellable = true, require = 0)
    private void tril$noVanillaTotem(CallbackInfo ci) {
        if (dev.tril.modules.Modules.TOTEM_EFFECTS.enabled
                && dev.tril.modules.Modules.TOTEM_EFFECTS.getBool("hideVanilla", true)) {
            ci.cancel();
        }
    }
}
