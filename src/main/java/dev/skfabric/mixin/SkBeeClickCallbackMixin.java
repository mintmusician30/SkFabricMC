package dev.skfabric.mixin;

import dev.skfabric.mc.SkBeeCallbacks;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs a component click-callback section when the client sends its custom click action back. */
@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class SkBeeClickCallbackMixin {
    @Inject(method = "handleCustomClickAction", at = @At("HEAD"), require = 0)
    private void skfabric$clickCallback(ServerboundCustomClickActionPacket pkt, CallbackInfo ci) {
        if (!((Object) this instanceof ServerGamePacketListenerImpl g)) return;
        ServerPlayer p = g.player;
        if (p != null) SkBeeCallbacks.onCustomClick(p, pkt.id());
    }
}
