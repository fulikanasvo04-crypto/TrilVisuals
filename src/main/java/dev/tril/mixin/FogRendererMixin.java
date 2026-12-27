package dev.tril.mixin;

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
        if (!SkyDome.active()) return;
        int c = SkyDome.horizon();
        cir.getReturnValue().color.set(((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f, cir.getReturnValue().color.w);
    }
}
