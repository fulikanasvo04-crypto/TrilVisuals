package dev.tril.mixin;

import dev.tril.game.Freelook;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Camera.class)
public class CameraMixin {
    @ModifyVariable(method = "setRotation", at = @At("HEAD"), ordinal = 0, argsOnly = true, require = 0)
    private float tril$freelookYaw(float yRot) {
        return Freelook.active() ? Freelook.yaw() : dev.tril.game.BetterMc.smoothCameraYaw(yRot);
    }

    @ModifyVariable(method = "setRotation", at = @At("HEAD"), ordinal = 1, argsOnly = true, require = 0)
    private float tril$freelookPitch(float xRot) {
        return Freelook.active() ? Freelook.pitch() : dev.tril.game.BetterMc.smoothCameraPitch(xRot);
    }
}

