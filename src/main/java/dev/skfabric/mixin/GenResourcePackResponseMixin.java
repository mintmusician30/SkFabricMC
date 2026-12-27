package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** `resource pack response` (record 527): ServerCommonPacketListenerImpl#handleResourcePackResponse(ServerboundResourcePackPacket). */
@Mixin(targets = "net.minecraft.server.network.ServerCommonPacketListenerImpl")
public abstract class GenResourcePackResponseMixin {
    @Inject(method = "handleResourcePackResponse", at = @At("HEAD"), require = 0)
    private void skfabric$pack(net.minecraft.network.protocol.common.ServerboundResourcePackPacket packet, CallbackInfo ci) {
        Object p = (Object) this instanceof ServerGamePacketListenerImpl g ? g.getPlayer() : null;
        if (p instanceof net.minecraft.server.level.ServerPlayer sp) dev.skfabric.mc.SkriptRuntimeBehaviorParity.onResourcePackResponse(sp, packet.action().name());
        if (p != null) McHooks.fire("resource pack response", p, "state", packet.action().name());
    }
}
