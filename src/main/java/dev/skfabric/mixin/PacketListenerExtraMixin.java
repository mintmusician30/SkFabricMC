package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hook for net.minecraft.server.network.ServerGamePacketListenerImpl. UNVERIFIED against 26.3 sources; require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.server.network.ServerGamePacketListenerImpl.class)
public abstract class PacketListenerExtraMixin {
    @Shadow public net.minecraft.server.level.ServerPlayer player;
    @Inject(method = "handlePlayerAction", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$handlePlayerAction101(net.minecraft.network.protocol.game.ServerboundPlayerActionPacket packet, CallbackInfo ci) {
        net.minecraft.server.network.ServerGamePacketListenerImpl self = (net.minecraft.server.network.ServerGamePacketListenerImpl) (Object) this;
        if (McExtra.onPlayerAction(this.player, packet)) ci.cancel();
    }
    @Inject(method = "handleSetCarriedItem", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$handleSetCarriedItem19(net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket packet, CallbackInfo ci) {
        net.minecraft.server.network.ServerGamePacketListenerImpl self = (net.minecraft.server.network.ServerGamePacketListenerImpl) (Object) this;
        if (McExtra.onHeldSlot(this.player, packet.getSlot())) ci.cancel();
    }
    @Inject(method = "handleSignUpdate", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$handleSignUpdate606(net.minecraft.network.protocol.game.ServerboundSignUpdatePacket packet, CallbackInfo ci) {
        net.minecraft.server.network.ServerGamePacketListenerImpl self = (net.minecraft.server.network.ServerGamePacketListenerImpl) (Object) this;
        if (McExtra.onSign(this.player, packet.pos(), packet.lines().toArray(new String[0]))) ci.cancel();
    }
}
