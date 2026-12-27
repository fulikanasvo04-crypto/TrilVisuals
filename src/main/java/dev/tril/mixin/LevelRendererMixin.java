package dev.tril.mixin;

import dev.tril.render.SkyDome;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skips the whole vanilla sky pass (disc, sun, moon, stars) while SkyShaders draws its dome. */
@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
    @Inject(method = "lambda$addSkyPass$0", at = @At("HEAD"), cancellable = true)
    private static void tril$noVanillaSky(CallbackInfo ci) {
        if (SkyDome.active()) ci.cancel();
    }
}
