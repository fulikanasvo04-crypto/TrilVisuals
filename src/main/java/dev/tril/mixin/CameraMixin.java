package dev.tril.mixin;

import dev.tril.game.Freelook;
import dev.tril.game.Game;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
public class CameraMixin {
    @Inject(method = "calculateFov(F)F", at = @At("RETURN"), cancellable = true)
    private void tril$zoom(float partialTick, CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(Game.applyFov(cir.getReturnValueF()));
    }

    @ModifyVariable(method = "setRotation", at = @At("HEAD"), ordinal = 0, argsOnly = true, require = 0)
    private float tril$freelookYaw(float yRot) {
        return Freelook.active() ? Freelook.yaw() : dev.tril.game.BetterMc.smoothCameraYaw(yRot);
    }

    @ModifyVariable(method = "setRotation", at = @At("HEAD"), ordinal = 1, argsOnly = true, require = 0)
    private float tril$freelookPitch(float xRot) {
        return Freelook.active() ? Freelook.pitch() : dev.tril.game.BetterMc.smoothCameraPitch(xRot);
    }
}

