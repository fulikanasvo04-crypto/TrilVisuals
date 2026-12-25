package dev.tril.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.tril.modules.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public abstract class OptimizationMixin {

    @Inject(method = "renderFire", at = @At("HEAD"), cancellable = true)
    private static void tril$noFireOverlay(Minecraft mc, PoseStack poseStack, MultiBufferSource buffer, CallbackInfo ci) {
        if (Modules.OPTIMIZATION.enabled && Modules.OPTIMIZATION.getBool("fire", true)) {
            ci.cancel();
        }
    }
}
