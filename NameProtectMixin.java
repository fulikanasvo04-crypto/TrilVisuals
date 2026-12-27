package dev.tril.mixin;

import dev.tril.game.NameProtect;
import net.minecraft.util.StringDecomposer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** All vanilla text (chat, tab list, name tags, scoreboard) is decomposed here before drawing. */
@Mixin(StringDecomposer.class)
public class NameProtectMixin {
    @ModifyVariable(method = "iterateFormatted(Ljava/lang/String;ILnet/minecraft/network/chat/Style;Lnet/minecraft/network/chat/Style;Lnet/minecraft/util/FormattedCharSink;)Z",
            at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private static String tril$protectNames(String text) {
        return NameProtect.applySameLength(text);
    }
}
