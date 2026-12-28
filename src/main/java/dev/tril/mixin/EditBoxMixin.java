package dev.tril.mixin;

import dev.tril.game.CommandHider;
import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(EditBox.class)
public abstract class EditBoxMixin {
    @Shadow public abstract String getValue();

    @ModifyArg(
            method = "extractWidgetRenderState",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)V"),
            index = 1,
            require = 0
    )
    private String tril$hideCommand(String shown) {
        String raw = getValue();
        if (raw == null || !raw.startsWith("/")) return shown;
        return CommandHider.maskSegment(raw, shown);
    }
}
