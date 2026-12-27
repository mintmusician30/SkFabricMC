package dev.skfabric.mixin;

import dev.skfabric.mc.McProducers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marks container closes that come from the client's close packet (ServerGamePacketListenerImpl#handleContainerClose(ServerboundContainerClosePacket)V, checked with javap). */
@Mixin(net.minecraft.server.network.ServerGamePacketListenerImpl.class)
public abstract class ClosePacketReasonMixin {
    @Inject(method = "handleContainerClose", at = @At("HEAD"), require = 0)
    private void skfabric$closeBegin(net.minecraft.network.protocol.game.ServerboundContainerClosePacket packet, CallbackInfo ci) { McProducers.closeBegin("player"); }
    @Inject(method = "handleContainerClose", at = @At("RETURN"), require = 0)
    private void skfabric$closeEnd(net.minecraft.network.protocol.game.ServerboundContainerClosePacket packet, CallbackInfo ci) { McProducers.closeEnd("player"); }
}
