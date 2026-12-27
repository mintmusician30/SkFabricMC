package dev.skfabric.mixin;

import dev.skfabric.mc.SkBeeCallbacks;
import net.minecraft.network.protocol.cookie.ServerboundCookieResponsePacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Delivers a requested client cookie to the waiting SkBee-style section body. */
@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class SkBeeCookieResponseMixin {
    @Inject(method = "handleCookieResponse", at = @At("HEAD"), require = 0)
    private void skfabric$cookieResponse(ServerboundCookieResponsePacket pkt, CallbackInfo ci) {
        SkBeeCallbacks.onCookieResponse((ServerCommonPacketListenerImpl) (Object) this, pkt.key(), pkt.payload());
    }
}
