package dev.tril.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.tril.game.NoRender;
import dev.tril.game.Optimizer;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public class FireMixin {
    @Inject(method = "submitFire", at = @At("HEAD"), cancellable = true)
    private static void tril$noFire(PoseStack pose, SubmitNodeCollector collector, TextureAtlasSprite sprite, CallbackInfo ci) {
        if (Optimizer.on("fire") || NoRender.on("fire")) ci.cancel();
    }
}
