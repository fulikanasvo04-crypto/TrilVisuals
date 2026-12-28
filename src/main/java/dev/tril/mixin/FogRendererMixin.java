package dev.tril.mixin;

import dev.tril.game.NoRender;
import dev.tril.game.Optimizer;
import dev.tril.render.SkyDome;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
public class FogRendererMixin {
    @Inject(method = "setupFog", at = @At("RETURN"))
    private void tril$skyFog(CallbackInfoReturnable<FogData> cir) {
        FogData data = cir.getReturnValue();
        if (data == null) return;

        // Push world fog far away; sky and cloud distances stay vanilla
        if (Optimizer.on("fog") || NoRender.on("fog")) {
            data.environmentalStart = 10000f;
            data.environmentalEnd = 12000f;
            data.renderDistanceStart = 10000f;
            data.renderDistanceEnd = 12000f;
        }

        if (dev.tril.modules.Modules.CUSTOM_WORLD.enabled && dev.tril.modules.Modules.CUSTOM_WORLD.getBool("fog", true)) {
            var cw = dev.tril.modules.Modules.CUSTOM_WORLD;
            data.environmentalStart = cw.getFloat("fogStart", 28f);
            data.environmentalEnd = Math.max(data.environmentalStart + 8f, cw.getFloat("fogEnd", 128f));
            data.renderDistanceStart = data.environmentalStart;
            data.renderDistanceEnd = data.environmentalEnd;
        }
        // Tint fog to match SkyDome horizon when SkyShaders or CustomWorld is enabled
        if (SkyDome.tintFog()) {
            int c = SkyDome.horizon();
            data.color.set(((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f, data.color.w);
        }
    }
}
