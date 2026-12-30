package dev.tril.mixin;

import dev.tril.game.NoRender;
import dev.tril.game.Optimizer;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WeatherEffectRenderer.class)
public class WeatherMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void tril$noWeather(CallbackInfo ci) {
        if (Optimizer.on("weather") || NoRender.on("weather")) ci.cancel();
    }
}
