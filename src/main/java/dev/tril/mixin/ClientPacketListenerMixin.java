package dev.tril.mixin;

import dev.tril.game.CrystalFx;
import dev.tril.game.TotemFx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public class ClientPacketListenerMixin {
    @Inject(method = "handleEntityEvent", at = @At("TAIL"), require = 0)
    private void tril$onTotem(ClientboundEntityEventPacket packet, CallbackInfo ci) {
        if (packet.getEventId() != (byte) 35) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity e = packet.getEntity(mc.level);
        if (e != null) TotemFx.onTotemPop(e);
    }

    @Inject(method = "handleExplosion", at = @At("HEAD"), require = 0)
    private void tril$onExplosion(ClientboundExplodePacket packet, CallbackInfo ci) {
        var center = packet.center();
        CrystalFx.onExplosion(center.x, center.y, center.z, 4.0f);
    }
}
