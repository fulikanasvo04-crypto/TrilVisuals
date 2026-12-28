package dev.tril.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import dev.tril.modules.Modules;
import dev.tril.render.HitColor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(OverlayTexture.class)
public class OverlayTextureMixin {
    @Shadow @Final private DynamicTexture texture;

    @Inject(method = "setupOverlayColor", at = @At("HEAD"), require = 0)
    private void tril$customHitOverlay(CallbackInfo ci) {
        if (!Modules.CUSTOM_HIT_COLOR.enabled || texture == null) return;
        int packed = HitColor.currentArgb();
        if (!HitColor.dirty(packed)) return;
        NativeImage img = texture.getPixels();
        if (img == null) return;
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 16; x++) {
                img.setPixel(x, y, packed);
            }
        }
        texture.upload();
    }
}
