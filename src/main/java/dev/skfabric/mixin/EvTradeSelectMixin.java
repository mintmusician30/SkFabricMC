package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import dev.skfabric.mc.Mc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names verified with javap against 26.3; not run in game. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class EvTradeSelectMixin {
    @Inject(method = "handleSelectTrade", at = @At("HEAD"), require = 0)
    private void skfabric$trade(net.minecraft.network.protocol.game.ServerboundSelectTradePacket pkt, CallbackInfo ci) {
        McHooks.fire("trade select", ((ServerGamePacketListenerImpl) (Object) this).player, "trade-index", (double) pkt.getItem());
    }
}
