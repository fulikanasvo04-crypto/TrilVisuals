package dev.tril.mixin;

import dev.tril.modules.Modules;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public class AspectRatioMixin {
    @Inject(method = "getProjectionMatrix", at = @At("RETURN"), cancellable = true, require = 0)
    private void tril$aspectRatio(float fov, CallbackInfoReturnable<Matrix4f> cir) {
        if (!Modules.ASPECT_RATIO.enabled) return;
        Matrix4f mat = cir.getReturnValue();
        if (mat == null || Math.abs(mat.m33()) > 0.001f) return;
        if (Math.abs(mat.m00()) < 0.0001f || Math.abs(mat.m11()) < 0.0001f) return;
        float target = Math.clamp(Modules.ASPECT_RATIO.getFloat("ratio", 1.33f), 0.5f, 3.0f);
        float baseAspect = mat.m11() / mat.m00();
        Matrix4f out = new Matrix4f(mat);
        out.m00(out.m00() * (baseAspect / target));
        cir.setReturnValue(out);
    }
}
