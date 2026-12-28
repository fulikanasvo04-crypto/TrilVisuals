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
            float density = Math.clamp(cw.getFloat("fogDensity", 42f) / 100f, 0.05f, 1.0f);
            float start = cw.getFloat("fogStart", 28f);
            float end = Math.max(start + 8f, cw.getFloat("fogEnd", 128f));
            float range = Math.max(8f, end - start) * (1.35f - density * 0.72f);
            data.environmentalStart = start * (1.20f - density * 0.45f);
            data.environmentalEnd = data.environmentalStart + range;
            data.renderDistanceStart = data.environmentalStart;
            data.renderDistanceEnd = data.environmentalEnd;
        }
        // Tint fog to match SkyDome horizon when SkyShaders or CustomWorld is enabled
        if (SkyDome.tintFog()) {
            int c = SkyDome.horizon();
            float r = ((c >> 16) & 255) / 255f;
            float g = ((c >> 8) & 255) / 255f;
            float b = (c & 255) / 255f;
            float blend = dev.tril.modules.Modules.CUSTOM_WORLD.enabled
                    ? Math.clamp(0.45f + 0.55f * (dev.tril.modules.Modules.CUSTOM_WORLD.getFloat("fogDensity", 42f) / 100f), 0f, 1f)
                    : 1f;
            data.color.set(
                    data.color.x + (r - data.color.x) * blend,
                    data.color.y + (g - data.color.y) * blend,
                    data.color.z + (b - data.color.z) * blend,
                    data.color.w);
        }
    }
}
