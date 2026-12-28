package dev.tril.mixin;

import dev.tril.game.NoRender;
import dev.tril.game.Optimizer;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WeatherEffectRenderer.class)
public class WeatherMixin {
    @Inject(method = "render(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/renderer/state/level/WeatherRenderState;)V", at = @At("HEAD"), cancellable = true)
    private void tril$noWeather(Vec3 camera, WeatherRenderState state, CallbackInfo ci) {
        if (Optimizer.on("weather") || NoRender.on("weather")) ci.cancel();
    }
}
