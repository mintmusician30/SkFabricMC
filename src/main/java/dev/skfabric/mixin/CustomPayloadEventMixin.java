package dev.skfabric.mixin;

import dev.skfabric.mc.SkriptMixinEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hook for ServerCommonPacketListenerImpl.handleCustomPayload (verified present in 26.3); require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.server.network.ServerCommonPacketListenerImpl.class)
public abstract class CustomPayloadEventMixin {
    @Inject(method = "handleCustomPayload", at = @At("HEAD"), require = 0)
    private void skfabric$payload(net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket packet, CallbackInfo ci) {
        SkriptMixinEvents.customPayload(this, packet.payload().type().id().toString());
    }
}
