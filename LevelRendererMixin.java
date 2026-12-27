package dev.tril.mixin;

import dev.tril.modules.Modules;
import dev.tril.render.SkyDome;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skips vanilla sky pass while SkyShaders is active, and suppresses vanilla black block outline while BlockOverlay is active. */
@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
    @Inject(method = "lambda$addSkyPass$0", at = @At("HEAD"), cancellable = true)
    private static void tril$noVanillaSky(CallbackInfo ci) {
        if (SkyDome.active()) ci.cancel();
    }

    @Inject(method = "renderHitOutline", at = @At("HEAD"), cancellable = true, require = 0)
    private void tril$noVanillaOutline(CallbackInfo ci) {
        if (Modules.BLOCK_OVERLAY.enabled) ci.cancel();
    }

    @Inject(method = "submitBlockOutline", at = @At("HEAD"), cancellable = true, require = 0)
    private void tril$noVanillaSubmitOutline(CallbackInfo ci) {
        if (Modules.BLOCK_OVERLAY.enabled) ci.cancel();
    }
}
