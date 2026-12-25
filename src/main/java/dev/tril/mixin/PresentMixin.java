package dev.tril.mixin;

import dev.tril.ui.Overlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the overlay onto the window right after the game frame is blitted there (OpenGL backend only). */
@Mixin(targets = "com.mojang.blaze3d.opengl.GlCommandEncoder")
public class PresentMixin {
    @Inject(method = "presentTexture", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lcom/mojang/blaze3d/opengl/DirectStateAccess;blitFrameBuffers(IIIIIIIIIIII)V"))
    private void tril$overlay(CallbackInfo ci) {
        Overlay.frame();
    }
}
