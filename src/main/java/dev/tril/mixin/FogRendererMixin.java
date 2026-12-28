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

import java.lang.reflect.Field;

@Mixin(FogRenderer.class)
public class FogRendererMixin {
    private static Field[] distanceFields;
    private static boolean fieldsChecked;

    @Inject(method = "setupFog", at = @At("RETURN"))
    private void tril$skyFog(CallbackInfoReturnable<FogData> cir) {
        FogData data = cir.getReturnValue();
        if (data == null) return;

        // Disable distant vanilla fog when Optimization -> No Fog is active
        if (Optimizer.on("fog") || NoRender.on("fog")) {
            if (!fieldsChecked) {
                fieldsChecked = true;
                try {
                    java.util.List<Field> found = new java.util.ArrayList<>();
                    for (Field f : FogData.class.getDeclaredFields()) {
                        if (f.getType() == float.class) {
                            String n = f.getName().toLowerCase();
                            if (n.contains("start") || n.contains("end")) {
                                f.setAccessible(true);
                                found.add(f);
                            }
                        }
                    }
                    distanceFields = found.toArray(new Field[0]);
                } catch (Throwable ignored) {
                    distanceFields = new Field[0];
                }
            }
            if (distanceFields != null) {
                for (Field f : distanceFields) {
                    try {
                        float val = f.getName().toLowerCase().contains("start") ? 10000f : 12000f;
                        f.setFloat(data, val);
                    } catch (Throwable ignored) {}
                }
            }
        }

        // Tint fog to match SkyDome horizon when SkyShaders is enabled with horizon fog tint
        if (SkyDome.tintFog()) {
            int c = SkyDome.horizon();
            data.color.set(((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f, data.color.w);
        }
    }
}
