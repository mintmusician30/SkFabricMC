package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hook for net.minecraft.server.network.ServerStatusPacketListenerImpl. UNVERIFIED against 26.3 sources; require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.server.network.ServerStatusPacketListenerImpl.class)
public abstract class StatusPingMixin {
    @Inject(method = "handleStatusRequest", at = @At("HEAD"), require = 0)
    private void skfabric$handleStatusRequest958(net.minecraft.network.protocol.status.ServerboundStatusRequestPacket packet, CallbackInfo ci) {
        net.minecraft.server.network.ServerStatusPacketListenerImpl self = (net.minecraft.server.network.ServerStatusPacketListenerImpl) (Object) this;
        McExtra.onPing();
    }
}
