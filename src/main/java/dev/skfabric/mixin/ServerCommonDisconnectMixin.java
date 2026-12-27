package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fires the "kick" event when the server disconnects a play-phase connection (disconnect(Component) delegates here). */
@Mixin(net.minecraft.server.network.ServerCommonPacketListenerImpl.class)
public abstract class ServerCommonDisconnectMixin {
    @Inject(method = "disconnect(Lnet/minecraft/network/DisconnectionDetails;)V", at = @At("HEAD"), require = 0)
    private void skfabric$disconnect(net.minecraft.network.DisconnectionDetails details, CallbackInfo ci) {
        if ((Object) this instanceof net.minecraft.server.network.ServerGamePacketListenerImpl game) McExtra.onKick(game.player);
    }
}
