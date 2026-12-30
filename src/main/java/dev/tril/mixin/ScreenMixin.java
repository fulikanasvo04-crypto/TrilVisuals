package dev.tril.mixin;

import dev.tril.game.BetterMc;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public class ScreenMixin {
    @Shadow public int width;
    @Shadow public int height;
    @Unique private boolean tril$pushed;

    @Inject(method = "renderWithTooltipAndSubtitles", at = @At("HEAD"), require = 0)
    private void tril$pushScale(GuiGraphics g, int mx, int my, float pt, CallbackInfo ci) {
        tril$pushed = false;
        BetterMc.tickScreen(this);
        float s = BetterMc.screenScaleValue();
        if (Math.abs(s - 1f) < 0.002f) return;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(width * 0.5f, height * 0.5f);
        pose.scale(s, s);
        pose.translate(-width * 0.5f, -height * 0.5f);
        tril$pushed = true;
    }

    @Inject(method = "renderWithTooltipAndSubtitles", at = @At("RETURN"), require = 0)
    private void tril$popScale(GuiGraphics g, int mx, int my, float pt, CallbackInfo ci) {
        if (!tril$pushed) return;
        tril$pushed = false;
        g.pose().popMatrix();
    }
}
