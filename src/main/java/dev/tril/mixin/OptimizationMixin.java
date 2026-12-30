package dev.tril.mixin;

import dev.tril.game.NoRender;
import dev.tril.game.Optimizer;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Removes distracting fire, underwater, portal/nausea and in-block screen overlays for FPS and PvP clarity. */
@Mixin(ScreenEffectRenderer.class)
public abstract class OptimizationMixin {

    @Inject(method = "renderFire", at = @At("HEAD"), cancellable = true, require = 0)
    private static void tril$noFireOverlay(CallbackInfo ci) {
        if (Optimizer.on("fire") || NoRender.on("fire")) ci.cancel();
    }

    @Inject(method = "renderWater", at = @At("HEAD"), cancellable = true, require = 0)
    private static void tril$noWaterOverlay(CallbackInfo ci) {
        if (Optimizer.on("fire")) ci.cancel();
    }

    @Inject(method = "renderTex", at = @At("HEAD"), cancellable = true, require = 0)
    private static void tril$noBlockOverlay(CallbackInfo ci) {
        if (Optimizer.on("fire")) ci.cancel();
    }
}
