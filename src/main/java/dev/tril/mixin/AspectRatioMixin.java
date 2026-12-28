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
        if (mat == null) return;
        float target = Modules.ASPECT_RATIO.getFloat("ratio", 1.33f);
        float baseAspect = mat.m11() / Math.max(0.0001f, mat.m00());
        mat.m00(mat.m00() * (baseAspect / target));
        cir.setReturnValue(mat);
    }
}
