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

        // Tint fog to match SkyDome horizon when SkyShaders is enabled with horizon fog tint
        if (SkyDome.tintFog()) {
            int c = SkyDome.horizon();
            data.color.set(((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f, data.color.w);
        }
    }
}
